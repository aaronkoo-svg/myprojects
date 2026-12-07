package com.goyo.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.goyo.detector.Intensity

enum class EndReason {
    /** 기상 시각에 자동 종료 */
    WAKE_TIME,
    /** 사용자가 멈추기를 누름(다시 시작하면 같은 밤으로 이어짐) */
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
    /** 멈추기를 눌렀다가 다시 시작함 */
    USER_PAUSED,
}

/** 측정 방식: 정한 시간부터 / 코골이가 들리면 */
enum class MeasureMode { SCHEDULED, ON_SNORE }

/** 하룻밤 측정. 시각은 모두 epoch ms */
@Entity(tableName = "session")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val bedAt: Long,
    val wakeAt: Long,
    val mode: MeasureMode = MeasureMode.SCHEDULED,
    /** 점수 기준 시작: 정한 시간부터면 측정 시작, 코골이가 들리면 첫 코골이 */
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
    foreignKeys = [ForeignKey(SessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId")],
)
data class InterruptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val startAt: Long,
    val endAt: Long?,
    val cause: InterruptionCause,
)

/** 확정된 코골이 1회 */
@Entity(
    tableName = "snore_event",
    foreignKeys = [ForeignKey(SessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId")],
)
data class SnoreEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val startAt: Long,
    val endAt: Long,
    val intensity: Intensity,
    val peakDb: Float,
    val backgroundDb: Float,
    /** 사용자가 "코골이 아님"으로 신고 */
    val notSnore: Boolean = false,
)

/** 저장한 코골이 클립(m4a, 앱 전용 폴더 clips/) */
@Entity(
    tableName = "clip",
    foreignKeys = [ForeignKey(SessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId"), Index("eventId")],
)
data class ClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val eventId: Long,
    val startAt: Long,
    val durationMs: Long,
    val fileName: String,
    val intensity: Intensity,
    val peakDb: Float,
    val createdAt: Long,
)

/** 어젯밤 태그 */
@Entity(
    tableName = "night_tag",
    primaryKeys = ["sessionId", "tag"],
    foreignKeys = [ForeignKey(SessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
data class NightTagEntity(val sessionId: Long, val tag: String)

data class SessionWithInterruptions(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val interruptions: List<InterruptionEntity>,
)

data class SessionDetail(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val interruptions: List<InterruptionEntity>,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val events: List<SnoreEventEntity>,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val clips: List<ClipEntity>,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val tags: List<NightTagEntity>,
)
