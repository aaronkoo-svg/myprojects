package com.goyo.detector

/**
 * 분류기 점수. YAMNet 521개 클래스 중 필요한 것만 씁니다.
 * [breathing]: Breathing 점수, [other]: 다른 소리([DetectorConfig.otherSoundClasses]) 중 가장 높은 점수
 */
data class Scores(
    val snoring: Float,
    val speech: Float,
    val breathing: Float = 0f,
    val other: Float = 0f,
    /** 학습 모델에 넣을 클래스별 점수(이름 → 점수). 모델이 없으면 비어 있어도 됨 */
    val classes: Map<String, Float> = emptyMap(),
)

/** 0.96초 창 하나를 분류합니다. 입력은 -1..1 범위 float, 길이는 windowSamples */
fun interface SoundClassifier {
    fun classify(window: FloatArray): Scores
}

enum class Intensity { LOW, MID, HIGH }

fun intensityFor(deltaDb: Float, config: DetectorConfig = DetectorConfig.DEFAULT): Intensity = when {
    deltaDb >= config.intensityHighDb -> Intensity.HIGH
    deltaDb >= config.intensityMidDb -> Intensity.MID
    else -> Intensity.LOW
}

/** 코골이 1회(연속 창 병합). 시각은 ms */
data class SnoreEvent(
    val startMs: Long,
    val endMs: Long,
    val peakDb: Float,
    val backgroundDb: Float,
    val intensity: Intensity,
    val maxSnoreScore: Float,
    /** 이 코골이 창들 안에서 말소리 점수가 높았는지 */
    val speechInside: Boolean,
) {
    val durationMs: Long get() = endMs - startMs
}

/** 창 하나의 결과 */
data class WindowResult(
    val startMs: Long,
    val endMs: Long,
    val db: Float,
    val backgroundDb: Float,
    /** 게이트를 넘어 AI가 분류했는지 */
    val classified: Boolean,
    val snoring: Float,
    val speech: Float,
    val isSnore: Boolean,
    val isSpeech: Boolean,
    /** Snoring 점수는 넘었지만 다른 소리로 보고 거른 창 */
    val filtered: Boolean = false,
    val breathing: Float = 0f,
    /** 다른 소리 중 가장 높은 점수 */
    val other: Float = 0f,
    /** 학습 모델을 쓰면 그 코골이 확률 */
    val modelProbability: Float? = null,
)

sealed interface DetectorOutput {
    /** 후보 1회가 끝남(아직 확정 아님). 클립을 미리 떠 둘 때 씁니다. */
    data class CandidateFinished(val event: SnoreEvent) : DetectorOutput

    /** 코골이로 확정 */
    data class SnoreConfirmed(val event: SnoreEvent) : DetectorOutput

    /** 30초 안에 3회 → 코골이 구간 시작. [atMs]는 첫 후보 시작 */
    data class SectionStarted(val atMs: Long) : DetectorOutput

    /** 60초 동안 없음 → 구간 끝. [atMs]는 마지막 코골이 끝 */
    data class SectionEnded(val atMs: Long) : DetectorOutput
}

data class PipelineStep(val window: WindowResult, val outputs: List<DetectorOutput>)

/** 클립 범위: 시작 3초 전부터 10초 */
fun SnoreEvent.clipRange(config: DetectorConfig = DetectorConfig.DEFAULT): LongRange {
    val start = startMs - config.clipPreMs
    return start until start + config.clipLengthMs
}

/** 밤마다 대표 소리: 강도 높은 순, 같으면 더 큰 소리 순 */
fun <T> pickRepresentatives(
    items: List<T>,
    intensity: (T) -> Intensity,
    peakDb: (T) -> Float,
    count: Int = DetectorConfig.DEFAULT.representativeCount,
): List<T> = items.sortedWith(compareByDescending<T> { intensity(it).ordinal }.thenByDescending { peakDb(it) }).take(count)
