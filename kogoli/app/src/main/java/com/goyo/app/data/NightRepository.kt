package com.goyo.app.data

import android.content.Context
import com.goyo.app.debug.NightLogStore
import com.goyo.app.report.EventIn
import com.goyo.app.report.NightCalc
import com.goyo.app.report.NightSummary
import com.goyo.app.service.NightConfig
import com.goyo.app.util.Formats
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 리포트·기록 화면에서 쓰는 하룻밤 */
data class Night(
    val detail: SessionDetail,
    val summary: NightSummary,
    val date: LocalDate,
) {
    val session: SessionEntity get() = detail.session
    val id: Long get() = session.id
}

@Singleton
class NightRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: SessionDao,
    private val logs: NightLogStore,
) {
    val clipsDir: File get() = File(context.filesDir, "clips").apply { mkdirs() }

    fun recent(limit: Int = 10): Flow<List<SessionWithInterruptions>> = dao.recentWithInterruptions(limit)

    fun finished(limit: Int = 60): Flow<List<SessionDetail>> = dao.finishedDetails(limit)

    fun detail(id: Long): Flow<SessionDetail?> = dao.detail(id)

    suspend fun detailOnce(id: Long): SessionDetail? = dao.detailOnce(id)

    fun clipFile(clip: ClipEntity): File = File(clipsDir, clip.fileName)

    suspend fun setNotSnore(eventId: Long, notSnore: Boolean) = dao.setNotSnore(eventId, notSnore)

    suspend fun setLabel(eventId: Long, label: SnoreLabel?) = dao.setLabel(eventId, label)

    suspend fun addTag(sessionId: Long, tag: String) = dao.addTag(NightTagEntity(sessionId, tag))

    suspend fun removeTag(sessionId: Long, tag: String) = dao.removeTag(sessionId, tag)

    /** 보관 기간이 지난 클립 파일과 기록을 지웁니다. 0일이면 모두 지웁니다. */
    suspend fun cleanupClips(retentionDays: Int, nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val old = if (retentionDays <= 0) dao.allClips() else dao.clipsCreatedBefore(nowMs - TimeUnit.DAYS.toMillis(retentionDays.toLong()))
        old.forEach {
            clipFile(it).delete()
            dao.deleteClip(it.id)
        }
        // 기록 없이 남은 파일 정리
        val known = dao.allClips().map { it.fileName }.toSet()
        clipsDir.listFiles()?.filter { it.name !in known }?.forEach { it.delete() }
    }

    /** 밤 기록 하나를 지웁니다(코골이·클립·태그 포함) */
    suspend fun deleteNight(sessionId: Long) = withContext(Dispatchers.IO) {
        dao.clipsOf(sessionId).forEach { clipFile(it).delete() }
        dao.deleteSession(sessionId)
    }

    /**
     * 1시간보다 짧은 밤은 기록에 남기지 않습니다. 기상 시각이 지나 더는 이어서 측정할 수 없는 것만 지웁니다
     * (멈추기 → 다시 시작으로 이어질 수 있어서 그 전에는 두어요).
     */
    suspend fun purgeShortNights(nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        for (d in dao.finishedBefore(nowMs)) {
            if (toNight(d, nowMs).summary.tooShort) {
                d.clips.forEach { clipFile(it).delete() }
                dao.deleteSession(d.session.id)
            }
        }
    }

    suspend fun deleteAllClips() = withContext(Dispatchers.IO) {
        dao.deleteAllClips()
        clipsDir.listFiles()?.forEach { it.delete() }
    }

    /**
     * 이전 프로세스에서 시작했는데 끝나지 않은 측정을 닫습니다.
     * 마지막 기록(heartbeat)부터 지금(기상 시각을 넘으면 기상 시각)까지를 끊긴 구간으로 남깁니다.
     */
    suspend fun recoverOrphans(processStartMs: Long, nowMs: Long) {
        for (s in dao.openSessionsStartedBefore(processStartMs)) {
            val end = minOf(nowMs, s.wakeAt).coerceAtLeast(s.lastHeartbeatAt)
            val closed = dao.closeOpenInterruptions(s.id, end)
            if (closed == 0 && end - s.lastHeartbeatAt > NightConfig.GAP_THRESHOLD_MS) {
                dao.insertInterruption(
                    InterruptionEntity(
                        sessionId = s.id,
                        startAt = s.lastHeartbeatAt,
                        endAt = end,
                        cause = InterruptionCause.PROCESS_DEATH,
                    ),
                )
            }
            dao.finish(s.id, end, EndReason.KILLED)
            if (s.logFile.isNotEmpty()) {
                logs.appendRaw(
                    s.logFile,
                    "${Formats.stamp(nowMs)} 복구: 서비스가 정리되지 못하고 사라졌어요. " +
                        "끊긴 구간 ${Formats.range(s.lastHeartbeatAt, end)}",
                )
            }
        }
    }

    companion object {
        fun toNight(d: SessionDetail, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Night {
            val s = d.session
            val end = s.endedAt ?: nowMs
            val start = s.measureStartedAt ?: s.startedAt
            val events = d.events.filter { !it.notSnore }.map { EventIn(it.id, it.startAt, it.endAt, it.intensity, it.peakDb) }
            val gaps = d.interruptions.map { it.startAt to (it.endAt ?: end) }
            return Night(d, NightCalc.summarize(start, end, events, gaps), nightDate(start, zone))
        }

        /** 화면이 읽어 오는 끝난 측정 수. 짧은 측정을 거르기 전이라 넉넉히 */
        const val SCAN_LIMIT = 400

        /** 밤의 날짜: 12시간을 빼서 자정을 넘긴 밤도 전날로 */
        fun nightDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
            Instant.ofEpochMilli(epochMs - 12 * 3_600_000L).atZone(zone).toLocalDate()
    }
}
