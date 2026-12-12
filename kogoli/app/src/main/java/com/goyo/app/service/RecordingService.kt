package com.goyo.app.service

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
import com.goyo.app.audio.AudioCapture
import com.goyo.app.audio.AudioLevel
import com.goyo.app.audio.ClipCollector
import com.goyo.app.audio.ClipEncoder
import com.goyo.app.audio.LevelMeter
import com.goyo.app.audio.StreamRing
import com.goyo.app.audio.YamnetClassifier
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.ClipStatus
import com.goyo.app.data.EndReason
import com.goyo.app.data.InterruptionCause
import com.goyo.app.data.InterruptionEntity
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.NightRepository
import com.goyo.app.data.SessionDao
import com.goyo.app.data.SessionEntity
import com.goyo.app.data.SettingsRepository
import com.goyo.app.data.SnoreEventEntity
import com.goyo.app.debug.DeviceSnapshot
import com.goyo.app.debug.NightLogStore
import com.goyo.app.util.Formats
import com.goyo.detector.DetectionPipeline
import com.goyo.detector.DetectorConfig
import com.goyo.detector.DetectorOutput
import com.goyo.detector.PipelineStep
import com.goyo.detector.Scores
import com.goyo.detector.SoundClassifier
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

/**
 * 마이크 포그라운드 서비스. IDLE → STANDBY → MEASURING ↔ SNORING → FINISHED.
 * - 앱 화면에서만 시작합니다(Android 14+는 백그라운드에서 마이크 서비스를 새로 시작할 수 없음).
 * - 시스템이 죽이면 다시 살리지 않습니다(START_NOT_STICKY). 다음 실행 때 끊긴 구간으로 기록합니다.
 * - 기상 시각에 서비스 안의 타이머로 스스로 끝납니다. 정확한 알람 권한은 쓰지 않습니다.
 * - 소리는 메모리에서만 분석하고, 확정된 코골이 클립(말소리 없는 것)만 앱 전용 폴더에 저장합니다.
 */
@AndroidEntryPoint
class RecordingService : LifecycleService(), AudioCapture.Listener {

    @Inject lateinit var dao: SessionDao
    @Inject lateinit var statusHolder: MeasureStatusHolder
    @Inject lateinit var logs: NightLogStore
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var repository: NightRepository

    /** 서비스 루프·감지·종료 처리를 한 줄로 세워 경쟁을 없앱니다. */
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "goyo-night") }.asCoroutineDispatcher()

    @Volatile private var plan: NightPlan? = null
    private var mode = MeasureMode.SCHEDULED
    private var sessionId: Long = 0
    private var logName: String = ""
    private var loopJob: Job? = null
    private var detectJob: Job? = null
    private var capture: AudioCapture? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var finished = false

    // 오디오 스레드가 쓰고 작업 스레드가 읽는 값
    private val chunks = Channel<ShortArray>(Channel.UNLIMITED)
    private val meter = LevelMeter()
    private val lastAudioElapsed = AtomicLong(0)
    private val samplesTotal = AtomicLong(0)
    private val needStreamReset = AtomicBoolean(true)
    @Volatile private var lastSilenced = false

    // 작업 스레드에서만 쓰는 값
    private var config = DetectorConfig.DEFAULT
    private var pipeline: DetectionPipeline? = null
    private var classifier: YamnetClassifier? = null
    private val streamRing = StreamRing(NightConfig.RING_SECONDS, NightConfig.SAMPLE_RATE)
    private val clips = ClipCollector(streamRing, DetectorConfig.DEFAULT) // 클립 길이·확정 대기 시간은 감도와 무관
    private val clipJobs = mutableListOf<Job>()
    private val clipByMinute = HashMap<Long, ClipEntity>()
    private var retentionDays = 7
    private var lowStorageLogged = false
    private val levels = ArrayDeque<LevelBar>()
    private val debugWindows = ArrayDeque<WindowInfo>()
    private val gaps = GapTracker()
    private var openGapId: Long? = null
    private var lastClosedGap: Pair<Long, Long>? = null // id, endAt
    private var interruptionCount = 0
    private var snoreCount = 0
    /** 코골이가 걸친 1분 칸(측정 시작 기준) */
    private val snoreSlots = HashSet<Long>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val bedAt = intent.getLongExtra(EXTRA_BED_AT, 0)
                val wakeAt = intent.getLongExtra(EXTRA_WAKE_AT, 0)
                val m = intent.getStringExtra(EXTRA_MODE)?.let { runCatching { MeasureMode.valueOf(it) }.getOrNull() }
                    ?: MeasureMode.SCHEDULED
                val resume = intent.getLongExtra(EXTRA_RESUME_SESSION, 0)
                start(NightPlan(Instant.ofEpochMilli(bedAt), Instant.ofEpochMilli(wakeAt)), m, resume)
            }
            ACTION_STOP -> {
                if (plan == null) stopSelf() else lifecycleScope.launch(worker) { finish(EndReason.USER_STOP) }
            }
            ACTION_UPDATE_TIMES -> {
                val bedAt = intent.getLongExtra(EXTRA_BED_AT, 0)
                val wakeAt = intent.getLongExtra(EXTRA_WAKE_AT, 0)
                if (plan == null) stopSelf() else if (bedAt < wakeAt) updatePlan(NightPlan(Instant.ofEpochMilli(bedAt), Instant.ofEpochMilli(wakeAt)))
            }
            else -> if (plan == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun initialPhase(p: NightPlan, m: MeasureMode, now: Long): MeasurePhase = when (m) {
        MeasureMode.ON_SNORE -> MeasurePhase.STANDBY
        MeasureMode.SCHEDULED -> NightPlanner.phaseAt(p, now).let { if (it == MeasurePhase.FINISHED) MeasurePhase.STANDBY else it }
    }

    private fun start(newPlan: NightPlan, newMode: MeasureMode, resumeSessionId: Long) {
        if (plan != null) return // 이미 켜져 있으면 무시
        plan = newPlan
        mode = newMode
        val now = System.currentTimeMillis()
        val phase = initialPhase(newPlan, newMode, now)
        val initial = MeasureStatus(
            phase = phase,
            mode = newMode,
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
        NotificationManagerCompat.from(this).cancel(NightNotifications.ID_RESULT)

        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "goyo:night").apply {
            setReferenceCounted(false)
            acquire((newPlan.wakeAt.toEpochMilli() - now).coerceAtLeast(0) + NightConfig.WAKELOCK_MARGIN_MS)
        }

        loopJob = lifecycleScope.launch(worker) { run(newPlan, initial, resumeSessionId) }
    }

    /** 켜 둔 채 취침·기상 시간을 바꾸면: 대기→측정 시각, 자동 종료 시각, 화면·알림을 새 시간으로 */
    private fun updatePlan(newPlan: NightPlan) {
        plan = newPlan
        val now = System.currentTimeMillis()
        statusHolder.update { it.copy(bedAt = newPlan.bedAt.toEpochMilli(), wakeAt = newPlan.wakeAt.toEpochMilli()) }
        wakeLock?.acquire((newPlan.wakeAt.toEpochMilli() - now).coerceAtLeast(0) + NightConfig.WAKELOCK_MARGIN_MS)
        lifecycleScope.launch(worker) {
            if (sessionId != 0L) dao.updateTimes(sessionId, newPlan.bedAt.toEpochMilli(), newPlan.wakeAt.toEpochMilli())
            log("측정 시간 바뀜: ${Formats.range(newPlan.bedAt.toEpochMilli(), newPlan.wakeAt.toEpochMilli())}")
        }
        notifyOngoing(now)
    }

    private suspend fun run(startPlan: NightPlan, initial: MeasureStatus, resumeSessionId: Long) {
        val now = System.currentTimeMillis()
        val st = settings.current()
        retentionDays = st.retentionDays
        config = DetectorConfig.of(st.sensitivity, com.goyo.app.audio.SnoreModels.load(this))
        statusHolder.update {
            it.copy(
                debug = it.debug.copy(
                    snoreThreshold = config.snoreThreshold,
                    breathingMargin = config.breathingMargin,
                    speechThreshold = config.speechThreshold,
                    triggerCount = config.triggerCount,
                ),
            )
        }
        val resumed = if (resumeSessionId != 0L) dao.session(resumeSessionId) else null
        if (resumed != null) {
            sessionId = resumed.id
            logName = resumed.logFile.ifEmpty { logs.newFileName(now) }
            val stoppedAt = resumed.endedAt ?: resumed.lastHeartbeatAt
            dao.reopen(sessionId, now)
            if (now - stoppedAt > NightConfig.GAP_THRESHOLD_MS) {
                dao.insertInterruption(InterruptionEntity(sessionId = sessionId, startAt = stoppedAt, endAt = now, cause = InterruptionCause.USER_PAUSED))
            }
            interruptionCount = dao.interruptionCount(sessionId)
            snoreCount = dao.eventCount(sessionId)
            resumed.measureStartedAt?.let { base ->
                dao.detailOnce(sessionId)?.events?.filter { !it.notSnore }?.forEach { ev ->
                    snoreSlots += com.goyo.app.report.NightCalc.minuteSlots(base, ev.startAt, ev.endAt)
                }
            }
            val measuredFrom = resumed.measureStartedAt
            statusHolder.update {
                it.copy(
                    sessionId = sessionId,
                    snoreCount = snoreCount,
                    snoreMinutes = snoreSlots.size,
                    interruptions = interruptionCount,
                    measureStartedAt = measuredFrom ?: it.measureStartedAt,
                    // 코골이가 들리면 방식에서 이미 측정이 시작된 밤이면 측정 상태로 이어서
                    phase = if (measuredFrom != null) MeasurePhase.MEASURING else it.phase,
                )
            }
            if (measuredFrom == null && initial.measureStartedAt != null) dao.markMeasuring(sessionId, initial.measureStartedAt)
            log("다시 시작 #$sessionId (멈춘 시각 ${Formats.clock(stoppedAt)})")
        } else {
            logName = logs.newFileName(now)
            sessionId = dao.insert(
                SessionEntity(
                    startedAt = now,
                    bedAt = initial.bedAt,
                    wakeAt = initial.wakeAt,
                    mode = mode,
                    measureStartedAt = initial.measureStartedAt,
                    lastHeartbeatAt = now,
                    logFile = logName,
                ),
            )
            statusHolder.update { it.copy(sessionId = sessionId) }
            log("측정 켜짐 #$sessionId: 측정 시간 ${Formats.range(initial.bedAt, initial.wakeAt)}, 방식 $mode, 상태 ${initial.phase}")
        }
        log(DeviceSnapshot.header(this))
        log(DeviceSnapshot.line(this))
        log("감지: 감도 ${st.sensitivity}, " + (config.model?.let { "학습 모델 ${it.version}(기준 ${config.modelThreshold})" } ?: "규칙(코골이 ≥ ${config.snoreThreshold}, 숨소리 차이 ≤ ${config.breathingMargin})"))

        // AI 모델
        try {
            classifier = YamnetClassifier.create(this, config)
        } catch (e: Throwable) {
            log("AI 모델을 불러오지 못했어요: $e")
            statusHolder.update { it.copy(classifierReady = false) }
        }
        val c = classifier
        pipeline = DetectionPipeline(c ?: SoundClassifier { Scores(0f, 0f) }, config)

        val startElapsed = SystemClock.elapsedRealtime()
        lastAudioElapsed.set(startElapsed)
        gaps.begin(startElapsed)
        needStreamReset.set(true)
        detectJob = lifecycleScope.launch(worker) { detectLoop() }
        capture = AudioCapture(this, this).also { it.start() }

        var lastHeartbeat = startElapsed
        var lastLogLine = startElapsed
        var lastNotify = startElapsed
        var samplesAtLastLine = 0L
        var seenAudio = startElapsed
        var sourceSaved = false

        while (coroutineContext.isActive) {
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
                gaps.onAudio(la)?.let { gap ->
                    closeGap(toWall(gap.end, wall, elapsed))
                    needStreamReset.set(true)
                }
            }
            gaps.onTick(elapsed)?.let { start -> openGap(toWall(start, wall, elapsed)) }

            // 상태 전환(벽시계 기준이라 잠든 사이 시계가 바뀌어도 따라감). 켜 둔 채 시간을 바꾸면 새 계획을 따름
            val plan = this.plan ?: startPlan
            if (wall >= plan.wakeAt.toEpochMilli()) {
                finish(EndReason.WAKE_TIME)
                return
            }
            if (mode == MeasureMode.SCHEDULED && statusHolder.status.value.phase == MeasurePhase.STANDBY &&
                wall >= plan.bedAt.toEpochMilli()
            ) {
                beginMeasuring(wall, "대기 → 측정(취침 시각)")
                notifyNow = true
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
                val st = statusHolder.status.value
                log(
                    "${st.phase} 샘플 $got/$expected (${if (expected > 0) got * 100 / expected else 0}%) " +
                        "음량 평균 %.1f 최대 %.1f 배경 %s dBFS 코골이 ${st.snoreCount}번 끊김중=${gaps.isOpen} "
                            .format(stats.avgDb, stats.maxDb, st.backgroundDb?.let { "%.1f".format(it) } ?: "-") +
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

    private suspend fun beginMeasuring(atMs: Long, reason: String) {
        dao.markMeasuring(sessionId, atMs)
        pipeline?.detector?.clear()
        clips.clear()
        statusHolder.update { it.copy(phase = MeasurePhase.MEASURING, measureStartedAt = it.measureStartedAt ?: atMs) }
        log(reason)
    }

    // ---- 감지 ----

    private suspend fun detectLoop() {
        for (chunk in chunks) {
            val p = pipeline ?: continue
            if (needStreamReset.getAndSet(false)) {
                val anchor = System.currentTimeMillis() - chunk.size * 1000L / NightConfig.SAMPLE_RATE
                p.reset(anchor)
                streamRing.reset(anchor)
                clips.clear()
            }
            streamRing.write(chunk, chunk.size)
            for (step in p.push(chunk)) handleStep(step)
            handlePoll(clips.poll())
        }
    }

    private suspend fun handleStep(step: PipelineStep) {
        val w = step.window
        clips.onWindow(w)
        val bg = w.backgroundDb.takeUnless { it.isNaN() }
        // 레벨 막대: -70dBFS → 0, -20dBFS → 1
        levels.addLast(LevelBar(((w.db + 70f) / 50f).coerceIn(0f, 1f), w.isSnore))
        while (levels.size > NightConfig.LEVEL_BARS) levels.removeFirst()
        debugWindows.addLast(
            WindowInfo(w.startMs, w.db, w.classified, w.snoring, w.breathing, w.other, w.speech, w.isSnore, w.filtered, w.isSpeech),
        )
        while (debugWindows.size > DEBUG_WINDOWS) debugWindows.removeFirst()
        statusHolder.update {
            it.copy(
                backgroundDb = bg ?: it.backgroundDb,
                levels = levels.toList(),
                debug = it.debug.copy(
                    windows = debugWindows.toList(),
                    total = it.debug.total + 1,
                    classified = it.debug.classified + if (w.classified) 1 else 0,
                    filtered = it.debug.filtered + if (w.filtered) 1 else 0,
                    inSection = pipeline?.detector?.inSection == true,
                ),
            )
        }
        handleOutputs(step.outputs)
    }

    private suspend fun handleOutputs(outputs: List<DetectorOutput>) {
        for (o in outputs) {
            val phase = statusHolder.status.value.phase
            when (o) {
                is DetectorOutput.CandidateFinished -> {
                    if (phase.isMeasuring || phase == MeasurePhase.STANDBY) clips.onCandidate(o.event)
                    noteDebug(o.event, confirmed = false)
                }
                is DetectorOutput.SectionStarted -> {
                    // 대기 중(취침 시각 전)이라도 코골이 구간이 시작되면 일찍 잠든 것: 그때부터 측정
                    if (phase == MeasurePhase.STANDBY) {
                        dao.markMeasuring(sessionId, o.atMs)
                        statusHolder.update { it.copy(measureStartedAt = it.measureStartedAt ?: o.atMs) }
                        log("대기 → 측정(첫 코골이 ${Formats.clock(o.atMs)})")
                    }
                    if (statusHolder.status.value.phase != MeasurePhase.FINISHED) {
                        statusHolder.update { it.copy(phase = MeasurePhase.SNORING) }
                        log("코골이 구간 시작 ${Formats.clock(o.atMs)}")
                        notifyOngoing(System.currentTimeMillis())
                    }
                }
                is DetectorOutput.SnoreConfirmed -> {
                    noteDebug(o.event, confirmed = true)
                    if (statusHolder.status.value.phase.isMeasuring) recordEvent(o.event)
                }
                is DetectorOutput.SectionEnded -> if (statusHolder.status.value.phase == MeasurePhase.SNORING) {
                    statusHolder.update { it.copy(phase = MeasurePhase.MEASURING) }
                    log("코골이 구간 끝 ${Formats.clock(o.atMs)}")
                }
            }
        }
    }

    private suspend fun recordEvent(event: com.goyo.detector.SnoreEvent) {
        val e = event
        val id = dao.insertEvent(
            SnoreEventEntity(
                sessionId = sessionId,
                startAt = e.startMs,
                endAt = e.endMs,
                intensity = e.intensity,
                peakDb = e.peakDb,
                backgroundDb = e.backgroundDb,
                clipStatus = if (retentionDays <= 0) ClipStatus.OFF else ClipStatus.PENDING,
            ),
        )
        snoreCount++
        val base = statusHolder.status.value.measureStartedAt ?: e.startMs
        snoreSlots += com.goyo.app.report.NightCalc.minuteSlots(base, e.startMs, e.endMs)
        statusHolder.update { it.copy(snoreCount = snoreCount, snoreMinutes = snoreSlots.size) }
        clips.onConfirmed(e, id)
    }

    /** 시험 화면용 최근 감지 목록. 후보는 확정되면 같은 항목을 확정으로 바꿉니다. */
    private fun noteDebug(e: com.goyo.detector.SnoreEvent, confirmed: Boolean) {
        statusHolder.update { st ->
            val d = st.debug
            val others = d.recent.filterNot { it.atMs == e.startMs }
            val item = DetectedSnore(e.startMs, e.intensity, confirmed, e.peakDb, e.backgroundDb)
            st.copy(
                debug = d.copy(
                    recent = (listOf(item) + others).sortedByDescending { it.atMs }.take(DEBUG_EVENTS),
                    candidates = d.candidates + if (confirmed) 0 else 1,
                    confirmed = d.confirmed + if (confirmed) 1 else 0,
                ),
            )
        }
    }

    private suspend fun handlePoll(result: ClipCollector.PollResult) {
        for (ready in result.ready) saveClip(ready)
        for (d in result.dropped) {
            if (d.eventId != 0L) dao.setClipStatus(d.eventId, if (d.speech) ClipStatus.SPEECH else ClipStatus.MISSED)
        }
    }

    private suspend fun saveClip(r: ClipCollector.Ready) {
        if (retentionDays <= 0) return
        val dir = repository.clipsDir
        if (dir.usableSpace < NightConfig.MIN_FREE_BYTES) {
            if (!lowStorageLogged) log("저장 공간 부족: 클립 저장을 멈추고 점수는 계속 기록해요")
            lowStorageLogged = true
            dao.setClipStatus(r.eventId, ClipStatus.LOW_STORAGE)
            return
        }
        val minute = r.event.startMs / 60_000
        val existing = clipByMinute[minute]
        if (existing != null && existing.peakDb >= r.event.peakDb) {
            dao.setClipStatus(r.eventId, ClipStatus.LOUDER_KEPT)
            return
        }
        val file = File(dir, "clip-$sessionId-${r.event.startMs}.m4a")
        val job = lifecycleScope.launch(Dispatchers.IO) {
            val ok = runCatching { ClipEncoder.encode(r.pcm, NightConfig.SAMPLE_RATE, file) }
                .onFailure { log("클립 저장 실패: $it") }
                .isSuccess
            if (!ok) {
                withContext(worker) { dao.setClipStatus(r.eventId, ClipStatus.MISSED) }
                return@launch
            }
            withContext(worker) {
                val clip = ClipEntity(
                    sessionId = sessionId,
                    eventId = r.eventId,
                    startAt = r.startMs,
                    durationMs = r.pcm.size * 1000L / NightConfig.SAMPLE_RATE,
                    fileName = file.name,
                    intensity = r.event.intensity,
                    peakDb = r.event.peakDb,
                    createdAt = System.currentTimeMillis(),
                )
                val id = dao.insertClip(clip)
                dao.setClipStatus(r.eventId, ClipStatus.SAVED)
                clipByMinute[minute]?.let { old ->
                    dao.deleteClip(old.id)
                    dao.setClipStatus(old.eventId, ClipStatus.LOUDER_KEPT)
                    File(dir, old.fileName).delete()
                }
                clipByMinute[minute] = clip.copy(id = id)
            }
        }
        clipJobs += job
        clipJobs.removeAll { it.isCompleted }
    }

    // ---- 끊긴 구간 ----

    /** 단조 시계 시각을 벽시계 시각으로 */
    private fun toWall(elapsedAt: Long, wallNow: Long, elapsedNow: Long): Long = wallNow - (elapsedNow - elapsedAt)

    private suspend fun openGap(startWall: Long) {
        val cause = if (lastSilenced) InterruptionCause.MIC_SILENCED else InterruptionCause.AUDIO_STALL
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

    // ---- 종료 ----

    private suspend fun finish(reason: EndReason) {
        if (finished) return
        finished = true
        val wall = System.currentTimeMillis()
        loopJob?.takeIf { it != coroutineContext[Job] }?.cancel()
        capture?.stop()
        capture = null
        chunks.close()
        detectJob?.join()
        pipeline?.let { handleOutputs(it.flush()) }
        handlePoll(clips.poll())
        withTimeoutOrNull(15_000) { clipJobs.joinAll() }
        if (sessionId != 0L) dao.markPendingClipsMissed(sessionId)
        classifier?.close()

        val status = statusHolder.status.value
        if (sessionId != 0L) {
            gaps.close(SystemClock.elapsedRealtime())?.let { closeGap(wall) }
            dao.closeOpenInterruptions(sessionId, wall)
            // 코골이가 한 번도 없던 "코골이가 들리면" 밤: 듣던 시간 전체를 기준으로
            dao.markMeasuring(sessionId, dao.session(sessionId)?.startedAt ?: wall)
            dao.finish(sessionId, wall, reason)
        }
        val night = if (sessionId != 0L) dao.detailOnce(sessionId)?.let { NightRepository.toNight(it, wall) } else null
        val short = night?.summary?.tooShort ?: true
        val beforeStart = short && status.phase == MeasurePhase.STANDBY && mode == MeasureMode.SCHEDULED
        // 취침 시각 전에 끈 측정은 담긴 게 없으니 바로 지움(낮에 켰다 끈 시험이 쌓여 어젯밤 기록을 가리지 않게)
        if (beforeStart && sessionId != 0L && night?.detail?.events.isNullOrEmpty()) dao.deleteSession(sessionId)
        log("측정 끝 ($reason): 코골이 ${snoreCount}번, 끊김 ${interruptionCount}번${if (short) ", 1시간보다 짧아 기록하지 않음" else ""}")
        statusHolder.set(
            status.copy(phase = MeasurePhase.FINISHED, levelDb = null, audioGap = false, levels = emptyList(), finishedShort = short, finishedBeforeStart = beforeStart),
        )

        when (reason) {
            // 1시간보다 짧은 밤은 기록에 남기지 않으니 아침 알림도 보내지 않습니다
            EndReason.WAKE_TIME -> if (night != null && !short) NightNotifications.postMorning(this, night)
            EndReason.USER_STOP -> plan?.let { p ->
                // 1시간보다 짧은 조각은 다시 켜도 잇지 않으니 "이어서 기록해요" 알림도 없음
                if (!short && NightPlanner.offerRestartAfterStop(p, wall)) NightNotifications.postStopped(this, sessionId, p, mode)
            }
            else -> Unit
        }

        wakeLock?.takeIf { it.isHeld }?.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notifyOngoing(now: Long) {
        if (finished || !NotificationManagerCompat.from(this).areNotificationsEnabled()) return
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

    override fun onAudio(buffer: ShortArray, count: Int, silenced: Boolean) {
        lastSilenced = silenced
        samplesTotal.addAndGet(count.toLong())
        meter.add(AudioLevel.rmsDbfs(buffer, count))
        if (!silenced) {
            lastAudioElapsed.set(SystemClock.elapsedRealtime())
            chunks.trySend(buffer.copyOf(count))
        }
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
        private const val DEBUG_WINDOWS = 40
        private const val DEBUG_EVENTS = 12
        const val ACTION_START = "com.goyo.app.action.START"
        const val ACTION_STOP = "com.goyo.app.action.STOP"
        const val ACTION_UPDATE_TIMES = "com.goyo.app.action.UPDATE_TIMES"

        private const val EXTRA_BED_AT = "bed_at"
        private const val EXTRA_WAKE_AT = "wake_at"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_RESUME_SESSION = "resume_session"

        /** 앱 화면(포그라운드)에서만 부르세요. 마이크 권한이 있어야 합니다. */
        fun start(context: Context, plan: NightPlan, mode: MeasureMode, resumeSessionId: Long = 0) {
            val intent = Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_BED_AT, plan.bedAt.toEpochMilli())
                .putExtra(EXTRA_WAKE_AT, plan.wakeAt.toEpochMilli())
                .putExtra(EXTRA_MODE, mode.name)
                .putExtra(EXTRA_RESUME_SESSION, resumeSessionId)
            ContextCompat.startForegroundService(context, intent)
        }

        /** 켜져 있을 때만 새 측정 시간을 알립니다(꺼져 있으면 서비스가 바로 멈춤) */
        fun updateTimes(context: Context, plan: NightPlan) {
            context.startService(
                Intent(context, RecordingService::class.java)
                    .setAction(ACTION_UPDATE_TIMES)
                    .putExtra(EXTRA_BED_AT, plan.bedAt.toEpochMilli())
                    .putExtra(EXTRA_WAKE_AT, plan.wakeAt.toEpochMilli()),
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }

        fun stopIntent(context: Context): android.app.PendingIntent = android.app.PendingIntent.getService(
            context,
            1,
            Intent(context, RecordingService::class.java).setAction(ACTION_STOP),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
