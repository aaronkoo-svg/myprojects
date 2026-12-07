package com.goyo.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class EndReason {
    /** 기상 시각에 자동 종료 */
    WAKE_TIME,
    /** 사용자가 멈추기를 누름 */
    USER_STOP,
    /** 서비스가 정리되지 못하고 사라짐(앱 강제 종료, 제조사 절전 등). 다음 실행 때 복구하며 기록 */
    KILLED,
    /** 포그라운드 서비스를 시작하지 못함 등 */
    ERROR,
}

enum class InterruptionCause {
    /** 소리가 들어오지 않음(녹음 오류, 멈춤) */
    AUDIO_STALL,
    /** 다른 앱이 마이크를 써서 시스템이 이 앱 녹음을 무음 처리함(Android 10+) */
    MIC_SILENCED,
    /** 앱 프로세스가 사라짐. 마지막 기록부터 복구 시각까지 */
    PROCESS_DEATH,
}

/** 하룻밤 측정. 시각은 모두 epoch ms */
@Entity(tableName = "session")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val bedAt: Long,
    val wakeAt: Long,
    val measureStartedAt: Long? = null,
    val endedAt: Long? = null,
    val endReason: EndReason? = null,
    val lastHeartbeatAt: Long,
    val audioSource: String = "",
    /** filesDir/logs 안의 파일 이름 */
    val logFile: String = "",
)

/** 측정이 끊긴 구간. endAt이 null이면 아직 끊겨 있음 */
@Entity(
    tableName = "interruption",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class InterruptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val startAt: Long,
    val endAt: Long?,
    val cause: InterruptionCause,
)

data class SessionWithInterruptions(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val interruptions: List<InterruptionEntity>,
)
