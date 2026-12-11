package com.goyo.app.service

import com.goyo.app.data.MeasureMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 서비스 상태: IDLE → STANDBY → MEASURING ↔ SNORING → FINISHED */
enum class MeasurePhase { IDLE, STANDBY, MEASURING, SNORING, FINISHED }

val MeasurePhase.isRunning: Boolean
    get() = this == MeasurePhase.STANDBY || this == MeasurePhase.MEASURING || this == MeasurePhase.SNORING

val MeasurePhase.isMeasuring: Boolean
    get() = this == MeasurePhase.MEASURING || this == MeasurePhase.SNORING

/** 시험 화면용: 창 하나의 판정 */
data class WindowInfo(
    val atMs: Long,
    val db: Float,
    /** 게이트를 넘어 AI가 분류했는지(아니면 조용해서 건너뜀) */
    val classified: Boolean,
    val snoring: Float,
    val breathing: Float,
    val other: Float,
    val speech: Float,
    /** 코골이 창으로 셈 */
    val isSnore: Boolean,
    /** 코골이 점수는 넘었지만 다른 소리·숨소리로 거름 */
    val filtered: Boolean,
    val isSpeech: Boolean,
)

/** 시험 화면용: 감지된 코골이 1회 */
data class DetectedSnore(val atMs: Long, val intensity: com.goyo.detector.Intensity, val confirmed: Boolean, val peakDb: Float, val backgroundDb: Float)

/** 시험 화면용 감지 통계 */
data class DetectionDebug(
    val windows: List<WindowInfo> = emptyList(),
    val total: Int = 0,
    val classified: Int = 0,
    val filtered: Int = 0,
    val candidates: Int = 0,
    val confirmed: Int = 0,
    val recent: List<DetectedSnore> = emptyList(),
    /** 코골이 구간 안인지(30초 안에 3회 이상) */
    val inSection: Boolean = false,
    /** 지금 쓰는 감도의 기준값 */
    val snoreThreshold: Float = com.goyo.detector.DetectorConfig.DEFAULT.snoreThreshold,
    val breathingMargin: Float = com.goyo.detector.DetectorConfig.DEFAULT.breathingMargin,
    val speechThreshold: Float = com.goyo.detector.DetectorConfig.DEFAULT.speechThreshold,
    val triggerCount: Int = com.goyo.detector.DetectorConfig.DEFAULT.triggerCount,
)

/** 측정 화면 소리 레벨 막대 하나 */
data class LevelBar(val level: Float, val snore: Boolean)

data class MeasureStatus(
    val phase: MeasurePhase = MeasurePhase.IDLE,
    val mode: MeasureMode = MeasureMode.SCHEDULED,
    val sessionId: Long? = null,
    val bedAt: Long = 0,
    val wakeAt: Long = 0,
    val measureStartedAt: Long? = null,
    val snoreCount: Int = 0,
    /** 코골이가 있었던 1분 칸 수(리포트의 "코골이 ○분"과 같은 셈) */
    val snoreMinutes: Int = 0,
    /** 최근 0.1초 음량(dBFS) */
    val levelDb: Float? = null,
    /** 배경 소음(dBFS). 아직 모르면 null */
    val backgroundDb: Float? = null,
    /** 지금 소리가 끊긴 상태인지 */
    val audioGap: Boolean = false,
    val interruptions: Int = 0,
    val audioSource: String? = null,
    /** 최근 창들의 레벨(0..1)과 코골이 여부 */
    val levels: List<LevelBar> = emptyList(),
    /** AI 모델을 못 불러왔으면 false */
    val classifierReady: Boolean = true,
    /** 개발용 시험 화면에서 보는 감지 정보 */
    val debug: DetectionDebug = DetectionDebug(),
    /** 끝난 밤이 1시간보다 짧아 기록에 남기지 않음 */
    val finishedShort: Boolean = false,
    /** 정한 시간 방식에서 취침 시각(측정 시작) 전에 꺼서 측정 자체가 없었음 */
    val finishedBeforeStart: Boolean = false,
) {
    val noisy: Boolean get() = (backgroundDb ?: -100f) > NightConfig.NOISY_BACKGROUND_DB
}

/** 서비스가 쓰고 화면이 읽는 현재 상태. 같은 프로세스 안에서만 유효합니다. */
@Singleton
class MeasureStatusHolder @Inject constructor() {
    private val _status = MutableStateFlow(MeasureStatus())
    val status: StateFlow<MeasureStatus> = _status.asStateFlow()

    fun set(value: MeasureStatus) {
        _status.value = value
    }

    fun update(block: (MeasureStatus) -> MeasureStatus) {
        _status.value = block(_status.value)
    }
}
