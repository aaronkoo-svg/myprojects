package com.goyo.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Query("UPDATE session SET audioSource = :source WHERE id = :id")
    suspend fun setAudioSource(id: Long, source: String)

    @Query("UPDATE session SET lastHeartbeatAt = :at WHERE id = :id")
    suspend fun heartbeat(id: Long, at: Long)

    @Query("UPDATE session SET measureStartedAt = :at WHERE id = :id AND measureStartedAt IS NULL")
    suspend fun markMeasuring(id: Long, at: Long)

    @Query("UPDATE session SET endedAt = :at, endReason = :reason, lastHeartbeatAt = :at WHERE id = :id")
    suspend fun finish(id: Long, at: Long, reason: EndReason)

    @Query("SELECT * FROM session WHERE endedAt IS NULL AND startedAt < :before")
    suspend fun openSessionsStartedBefore(before: Long): List<SessionEntity>

    @Transaction
    @Query("SELECT * FROM session ORDER BY startedAt DESC LIMIT :limit")
    fun recentWithInterruptions(limit: Int): Flow<List<SessionWithInterruptions>>

    @Insert
    suspend fun insertInterruption(interruption: InterruptionEntity): Long

    @Query("UPDATE interruption SET endAt = :endAt WHERE id = :id")
    suspend fun setInterruptionEnd(id: Long, endAt: Long?)

    @Query("UPDATE interruption SET endAt = :endAt WHERE sessionId = :sessionId AND endAt IS NULL")
    suspend fun closeOpenInterruptions(sessionId: Long, endAt: Long): Int

    @Query("SELECT COUNT(*) FROM interruption WHERE sessionId = :sessionId")
    suspend fun interruptionCount(sessionId: Long): Int
}
