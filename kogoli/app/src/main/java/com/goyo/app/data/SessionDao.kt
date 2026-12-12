package com.goyo.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun session(id: Long): SessionEntity?

    @Query("UPDATE session SET audioSource = :source WHERE id = :id")
    suspend fun setAudioSource(id: Long, source: String)

    @Query("UPDATE session SET bedAt = :bedAt, wakeAt = :wakeAt WHERE id = :id")
    suspend fun updateTimes(id: Long, bedAt: Long, wakeAt: Long)

    @Query("UPDATE session SET lastHeartbeatAt = :at WHERE id = :id")
    suspend fun heartbeat(id: Long, at: Long)

    @Query("UPDATE session SET measureStartedAt = :at WHERE id = :id AND measureStartedAt IS NULL")
    suspend fun markMeasuring(id: Long, at: Long)

    @Query("UPDATE session SET endedAt = :at, endReason = :reason, lastHeartbeatAt = :at WHERE id = :id")
    suspend fun finish(id: Long, at: Long, reason: EndReason)

    @Query("UPDATE session SET endedAt = NULL, endReason = NULL, lastHeartbeatAt = :at WHERE id = :id")
    suspend fun reopen(id: Long, at: Long)

    /** 같은 밤(취침·기상 시각이 같음)에 멈추기로 끝난 측정 중 가장 최근 것 */
    @Query("SELECT * FROM session WHERE bedAt = :bedAt AND wakeAt = :wakeAt AND endReason = 'USER_STOP' ORDER BY startedAt DESC LIMIT 1")
    suspend fun stoppedSessionOf(bedAt: Long, wakeAt: Long): SessionEntity?

    @Query("SELECT * FROM session WHERE endedAt IS NULL AND startedAt < :before")
    suspend fun openSessionsStartedBefore(before: Long): List<SessionEntity>

    @Transaction
    @Query("SELECT * FROM session ORDER BY startedAt DESC LIMIT :limit")
    fun recentWithInterruptions(limit: Int): Flow<List<SessionWithInterruptions>>

    @Transaction
    @Query("SELECT * FROM session WHERE endedAt IS NOT NULL ORDER BY startedAt DESC LIMIT :limit")
    fun finishedDetails(limit: Int): Flow<List<SessionDetail>>

    @Transaction
    @Query("SELECT * FROM session WHERE id = :id")
    fun detail(id: Long): Flow<SessionDetail?>

    @Transaction
    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun detailOnce(id: Long): SessionDetail?

    // ---- 끊긴 구간 ----
    @Insert
    suspend fun insertInterruption(interruption: InterruptionEntity): Long

    @Query("UPDATE interruption SET endAt = :endAt WHERE id = :id")
    suspend fun setInterruptionEnd(id: Long, endAt: Long?)

    @Query("UPDATE interruption SET endAt = :endAt WHERE sessionId = :sessionId AND endAt IS NULL")
    suspend fun closeOpenInterruptions(sessionId: Long, endAt: Long): Int

    @Query("SELECT COUNT(*) FROM interruption WHERE sessionId = :sessionId")
    suspend fun interruptionCount(sessionId: Long): Int

    // ---- 코골이 ----
    @Insert
    suspend fun insertEvent(event: SnoreEventEntity): Long

    @Query("SELECT COUNT(*) FROM snore_event WHERE sessionId = :sessionId AND notSnore = 0")
    suspend fun eventCount(sessionId: Long): Int

    @Query("UPDATE snore_event SET clipStatus = :status WHERE id = :id")
    suspend fun setClipStatus(id: Long, status: ClipStatus)

    @Query("UPDATE snore_event SET clipStatus = 'MISSED' WHERE sessionId = :sessionId AND clipStatus = 'PENDING'")
    suspend fun markPendingClipsMissed(sessionId: Long)

    @Query("DELETE FROM session WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM clip WHERE sessionId = :sessionId")
    suspend fun clipsOf(sessionId: Long): List<ClipEntity>

    @Transaction
    @Query("SELECT * FROM session WHERE endedAt IS NOT NULL AND wakeAt < :before")
    suspend fun finishedBefore(before: Long): List<SessionDetail>

    @Query("UPDATE snore_event SET notSnore = :notSnore, userLabel = CASE WHEN :notSnore THEN 'NOT_SNORE' ELSE userLabel END WHERE id = :id")
    suspend fun setNotSnore(id: Long, notSnore: Boolean)

    /** 라벨을 달거나(null이면) 지웁니다. 코골이 아님이면 점수에서도 뺍니다. */
    @Query("UPDATE snore_event SET userLabel = :label, notSnore = COALESCE(:label = 'NOT_SNORE', 0) WHERE id = :id")
    suspend fun setLabel(id: Long, label: SnoreLabel?)

    @Query("SELECT COUNT(*) FROM snore_event e JOIN clip c ON c.eventId = e.id WHERE e.userLabel IS NOT NULL")
    fun labeledClipCount(): Flow<Int>

    @Transaction
    @Query("SELECT * FROM session WHERE id IN (SELECT DISTINCT e.sessionId FROM snore_event e JOIN clip c ON c.eventId = e.id WHERE e.userLabel IS NOT NULL)")
    suspend fun sessionsWithLabels(): List<SessionDetail>

    // ---- 클립 ----
    @Insert
    suspend fun insertClip(clip: ClipEntity): Long

    @Query("DELETE FROM clip WHERE id = :id")
    suspend fun deleteClip(id: Long)

    @Query("SELECT * FROM clip WHERE createdAt < :before")
    suspend fun clipsCreatedBefore(before: Long): List<ClipEntity>

    @Query("SELECT * FROM clip")
    suspend fun allClips(): List<ClipEntity>

    @Query("DELETE FROM clip")
    suspend fun deleteAllClips()

    // ---- 태그 ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTag(tag: NightTagEntity)

    @Query("DELETE FROM night_tag WHERE sessionId = :sessionId AND tag = :tag")
    suspend fun removeTag(sessionId: Long, tag: String)
}
