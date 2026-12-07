package com.goyo.app.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.goyo.app.R
import com.goyo.app.audio.AudioCapture
import com.goyo.app.audio.AudioLevel
import com.goyo.app.audio.LevelMeter
import com.goyo.app.audio.RingBuffer
import com.goyo.app.data.EndReason
import com.goyo.app.data.InterruptionCause
import com.goyo.app.data.InterruptionEntity
import com.goyo.app.data.SessionDao
import com.goyo.app.data.SessionEntity
import com.goyo.app.debug.DeviceSnapshot
import com.goyo.app.debug.NightLogStore
import com.goyo.app.util.Formats
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

/**
 * 마이크 포그라운드 서비스. IDLE → STANDBY → MEASURING → FINISHED.
 * - 앱 화면에서만 시작합니다(Android 14+는 백그라운드에서 마이크 서비스를 새로 시작할 수 없음).
 * - 시스템이 죽이면 다시 살리지 않습니다(START_NOT_STICKY). 대신 다음 실행 때 끊긴 구간으로 기록합니다.
 * - 기상 시각에 서비스 안의 타이머로 스스로 끝납니다. 정확한 알람 권한은 쓰지 않습니다.
 * - 소리는 메모리 링버퍼(15초)에만 두고 저장하지 않습니다. 클립 저장은 2단계 이후.
 */
@AndroidEntryPoint
class RecordingService : LifecycleService(), AudioCapture.Listener {

    @Inject lateinit var dao: SessionDao
    @Inject lateinit var statusHolder: MeasureStatusHolder
    @Inject lateinit var logs: NightLogStore

    /** 서비스 루프와 종료 처리를 한 줄로 세워 경쟁을 없앱니다. */
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "goyo-night") }.asCoroutineDispatcher()

    private var plan: NightPlan? = null
    private var sessionId: Long = 0
    private var logName: String = ""
    private var loopJob: Job? = null
    private var capture: AudioCapture? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var finished = false

    // 오디오 스레드가 쓰고 루프가 읽는 값
    private val ring = RingBuffer(NightConfig.SAMPLE_RATE * NightConfig.RING_SECONDS)
    private val meter = LevelMeter()
    private val lastAudioElapsed = AtomicLong(0)
    private val samplesTotal = AtomicLong(0)

    // 루프 스레드에서만 쓰는 값
    private val gaps = GapTracker()
    private var openGapId: Long? = null
    private var lastClosedGap: Pair<Long, Long>? = null // id, endAt
    private var interruptionCount = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val bedAt = intent.getLongExtra(EXTRA_BED_AT, 0)
                val wakeAt = intent.getLongExtra(EXTRA_WAKE_AT, 0)
                start(NightPlan(Instant.ofEpochMilli(bedAt), Instant.ofEpochMilli(wakeAt)))
            }
            ACTION_STOP -> {
                if (plan == null) {
                    stopSelf()
                } else {
                    lifecycleScope.launch(worker) { finish(EndReason.USER_STOP) }
                }
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start(newPlan: NightPlan) {
        if (plan != null) return // 이미 측정 중이면 무시
        plan = newPlan
        val now = System.currentTimeMillis()
        val phase = NightPlanner.phaseAt(newPlan, now).let { if (it == MeasurePhase.FINISHED) MeasurePhase.STANDBY else it }
        val initial = MeasureStatus(
            phase = phase,
            bedAt = newPlan.bedAt.toEpochMilli(),
            wakeAt = newPlan.wakeAt.toEpochMilli(),
            measureStartedAt = if (phase == MeasurePhase.MEASURING) now else null,
        )
        statusHolder.set(initial)

        // 5초 안에 포그라운드로 올려야 합니다.
        try {
            ServiceCompat.startForeground(
                this,
                NightNotifications.ID_ONGOING,
                NightNotifications.ongoing(this, initial, now),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        } catch (e: Exception) {
            logs.appendNow("service-errors.log", "포그라운드 시작 실패: $e")
            statusHolder.set(MeasureStatus())
            plan = null
            stopSelf()
            return
        }

        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "goyo:night").apply {
            setReferenceCounted(false)
            acquire((newPlan.wakeAt.toEpochMilli() - now).coerceAtLeast(0) + NightConfig.WAKELOCK_MARGIN_MS)
        }

        loopJob = lifecycleScope.launch(worker) { run(newPlan, initial) }
    }

    private suspend fun run(plan: NightPlan, initial: MeasureStatus) {
        val now = System.currentTimeMillis()
        logName = logs.newFileName(now)
        sessionId = dao.insert(
            SessionEntity(
                startedAt = now,
                bedAt = initial.bedAt,
                wakeAt = initial.wakeAt,
                measureStartedAt = initial.measureStartedAt,
                lastHeartbeatAt = now,
                logFile = logName,
            ),
        )
        statusHolder.update { it.copy(sessionId = sessionId) }
        log("측정 켜짐 #$sessionId: 측정 시간 ${Formats.range(initial.bedAt, initial.wakeAt)}, 상태 ${initial.phase}")
        log(DeviceSnapshot.header(this))
        log(DeviceSnapshot.line(this))

        val startElapsed = SystemClock.elapsedRealtime()
        lastAudioElapsed.set(startElapsed)
        gaps.begin(startElapsed)
        capture = AudioCapture(this, this).also { it.start() }

        var lastHeartbeat = startElapsed
        var lastLogLine = startElapsed
        var lastNotify = startElapsed
        var samplesAtLastLine = 0L
        var seenAudio = startElapsed
        var sourceSaved = false

        while (currentCoroutineContextActive()) {
            val wall = System.currentTimeMillis()
            val elapsed = SystemClock.elapsedRealtime()
            var notifyNow = false

            if (!sourceSaved) {
                capture?.sourceName?.takeIf { it.isNotEmpty() }?.let {
                    dao.setAudioSource(sessionId, it)
                    statusHolder.update { s -> s.copy(audioSource = it) }
                    sourceSaved = true
                }
            }

            // 끊김 판정
            val la = lastAudioElapsed.get()
            if (la > seenAudio) {
                seenAudio = la
                gaps.onAudio(la)?.let { gap -> closeGap(toWall(gap.end, wall, elapsed)) }
            }
            gaps.onTick(elapsed)?.let { start -> openGap(toWall(start, wall, elapsed), elapsed) }

            // 상태 전환(벽시계 기준이라 잠든 사이 시계가 바뀌어도 따라감)
            when (NightPlanner.phaseAt(plan, wall)) {
                MeasurePhase.MEASURING -> if (statusHolder.status.value.phase == MeasurePhase.STANDBY) {
                    dao.markMeasuring(sessionId, wall)
                    statusHolder.update { it.copy(phase = MeasurePhase.MEASURING, measureStartedAt = wall) }
                    log("대기 → 측정")
                    notifyNow = true
                }
                MeasurePhase.FINISHED -> {
                    finish(EndReason.WAKE_TIME)
                    return
                }
                else -> Unit
            }

            statusHolder.update {
                it.copy(levelDb = meter.latestDb, audioGap = gaps.isOpen, interruptions = interruptionCount)
            }

            if (elapsed - lastHeartbeat >= NightConfig.HEARTBEAT_MS) {
                dao.heartbeat(sessionId, wall)
                lastHeartbeat = elapsed
            }
            if (elapsed - lastLogLine >= NightConfig.LOG_LINE_MS) {
                val total = samplesTotal.get()
                val got = total - samplesAtLastLine
                val expected = NightConfig.SAMPLE_RATE * (elapsed - lastLogLine) / 1000
                val stats = meter.take()
                log(
                    "${statusHolder.status.value.phase} 샘플 $got/$expected " +
                        "(${if (expected > 0) got * 100 / expected else 0}%) " +
                        "음량 평균 %.1f 최대 %.1f dBFS 끊김중=${gaps.isOpen} ".format(stats.avgDb, stats.maxDb) +
                        DeviceSnapshot.line(this),
                )
                samplesAtLastLine = total
                lastLogLine = elapsed
            }
            if (notifyNow || elapsed - lastNotify >= 60_000) {
                notifyOngoing(wall)
                lastNotify = elapsed
            }

            delay(NightConfig.TICK_MS)
        }
    }

    private suspend fun currentCoroutineContextActive(): Boolean = kotlin.coroutines.coroutineContext.isActive

    /** 단조 시계 시각을 벽시계 시각으로 */
    private fun toWall(elapsedAt: Long, wallNow: Long, elapsedNow: Long): Long = wallNow - (elapsedNow - elapsedAt)

    private suspend fun openGap(startWall: Long, elapsedNow: Long) {
        val cause = if (Build.VERSION.SDK_INT >= 29 && lastSilenced) InterruptionCause.MIC_SILENCED else InterruptionCause.AUDIO_STALL
        val prev = lastClosedGap
        if (prev != null && shouldMergeGap(prev.second, startWall)) {
            dao.setInterruptionEnd(prev.first, null)
            openGapId = prev.first
            log("소리 다시 끊김(직전 끊김과 합침): $cause")
        } else {
            openGapId = dao.insertInterruption(
                InterruptionEntity(sessionId = sessionId, startAt = startWall, endAt = null, cause = cause),
            )
            interruptionCount++
            log("소리 끊김 시작 ${Formats.clock(startWall)}: $cause")
        }
    }

    private suspend fun closeGap(endWall: Long) {
        val id = openGapId ?: return
        dao.setInterruptionEnd(id, endWall)
        lastClosedGap = id to endWall
        openGapId = null
        log("소리 다시 들어옴 ${Formats.clock(endWall)}")
    }

    private suspend fun finish(reason: EndReason) {
        if (finished) return
        finished = true
        val wall = System.currentTimeMillis()
        loopJob?.takeIf { it != kotlin.coroutines.coroutineContext[Job] }?.cancel()
        capture?.stop()
        capture = null
        if (sessionId != 0L) {
            gaps.close(SystemClock.elapsedRealtime())?.let { closeGap(wall) }
            dao.closeOpenInterruptions(sessionId, wall)
            dao.finish(sessionId, wall, reason)
        }
        val status = statusHolder.status.value
        val measured = status.measureStartedAt?.let { wall - it } ?: 0
        log("측정 끝 ($reason): 측정 ${Formats.elapsed(measured)}, 끊김 ${interruptionCount}번")
        statusHolder.set(status.copy(phase = MeasurePhase.FINISHED, levelDb = null, audioGap = false))

        when (reason) {
            EndReason.WAKE_TIME -> NightNotifications.postResult(
                this,
                getString(R.string.notif_finished_title),
                getString(R.string.notif_finished_text, Formats.elapsed(measured), interruptionCount),
            )
            EndReason.USER_STOP -> NightNotifications.postResult(
                this,
                getString(R.string.notif_stopped_title),
                getString(R.string.notif_stopped_text),
            )
            else -> Unit
        }

        wakeLock?.takeIf { it.isHeld }?.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notifyOngoing(now: Long) {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        try {
            NotificationManagerCompat.from(this)
                .notify(NightNotifications.ID_ONGOING, NightNotifications.ongoing(this, statusHolder.status.value, now))
        } catch (_: SecurityException) {
        }
    }

    private fun log(message: String) {
        if (logName.isNotEmpty()) logs.append(logName, message)
    }

    // ---- AudioCapture.Listener (오디오 스레드) ----

    @Volatile private var lastSilenced = false

    override fun onAudio(buffer: ShortArray, count: Int, silenced: Boolean) {
        lastSilenced = silenced
        ring.write(buffer, count)
        samplesTotal.addAndGet(count.toLong())
        meter.add(AudioLevel.rmsDbfs(buffer, count))
        if (!silenced) lastAudioElapsed.set(SystemClock.elapsedRealtime())
    }

    override fun onEvent(message: String) = log(message)

    override fun onDestroy() {
        if (!finished && plan != null) {
            // 정리되지 못하고 사라지는 경우. 세션은 열어 두고 다음 실행 때 끊긴 구간으로 복구합니다.
            capture?.stop()
            if (logName.isNotEmpty()) logs.appendNow(logName, "서비스가 측정 도중 정리됨(onDestroy)")
            if (sessionId != 0L) {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(1_000) { dao.heartbeat(sessionId, System.currentTimeMillis()) }
                }
            }
            statusHolder.set(MeasureStatus())
        }
        wakeLock?.takeIf { it.isHeld }?.release()
        worker.close()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.goyo.app.action.START"
        const val ACTION_STOP = "com.goyo.app.action.STOP"
        private const val EXTRA_BED_AT = "bed_at"
        private const val EXTRA_WAKE_AT = "wake_at"

        /** 앱 화면(포그라운드)에서만 부르세요. 마이크 권한이 있어야 합니다. */
        fun start(context: Context, plan: NightPlan) {
            val intent = Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_BED_AT, plan.bedAt.toEpochMilli())
                .putExtra(EXTRA_WAKE_AT, plan.wakeAt.toEpochMilli())
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }

        fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
