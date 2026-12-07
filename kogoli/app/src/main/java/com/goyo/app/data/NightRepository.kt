package com.goyo.app.data

import com.goyo.app.debug.NightLogStore
import com.goyo.app.service.NightConfig
import com.goyo.app.util.Formats
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NightRepository @Inject constructor(
    private val dao: SessionDao,
    private val logs: NightLogStore,
) {
    fun recent(limit: Int = 10): Flow<List<SessionWithInterruptions>> = dao.recentWithInterruptions(limit)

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
}
