package com.goyo.detector

/**
 * 감지 임계값을 모두 여기 모읍니다(PRD 5장). 모두 실측으로 조정할 초기값입니다.
 * 값을 바꾸면 docs/PRD.md 5장도 같이 고치세요.
 */
data class DetectorConfig(
    /** 입력: 16kHz 모노 */
    val sampleRate: Int = 16_000,
    /** YAMNet 입력 창: 15600샘플(약 0.96초) */
    val windowSamples: Int = 15_600,
    /** 창 간격: 0.48초 */
    val hopSamples: Int = 7_680,

    /** 소음 게이트: 최근 5분 음량의 하위 20%를 배경 소음으로 */
    val gateHistoryMs: Long = 5 * 60_000L,
    val gatePercentile: Double = 0.20,
    /** 배경보다 이만큼 큰 창만 AI에 전달 */
    val gateMarginDb: Float = 6f,
    /** 배경을 잡기 위해 필요한 최소 창 수(약 5초) */
    val gateMinHistory: Int = 10,

    /** Snoring 점수가 이 이상인 연속 창을 코골이 1회로 병합 */
    val snoreThreshold: Float = 0.3f,
    /** Speech 점수가 이 이상이면 그 클립 폐기 */
    val speechThreshold: Float = 0.5f,

    /** 30초 안에 3회 이상이면 코골이 구간 시작 */
    val triggerCount: Int = 3,
    val triggerWindowMs: Long = 30_000L,
    /** 60초 동안 코골이가 없으면 구간 끝 */
    val sectionEndQuietMs: Long = 60_000L,

    /** 강도: 배경 대비 12dB 미만 약, 12~24dB 중, 24dB 이상 강 */
    val intensityMidDb: Float = 12f,
    val intensityHighDb: Float = 24f,

    /** 클립: 시작 3초 전부터 10초 */
    val clipPreMs: Long = 3_000L,
    val clipLengthMs: Long = 10_000L,
    /** 밤마다 대표 소리 개수 */
    val representativeCount: Int = 3,
) {
    val hopMs: Long get() = hopSamples * 1000L / sampleRate
    val windowMs: Long get() = windowSamples * 1000L / sampleRate

    companion object {
        val DEFAULT = DetectorConfig()
    }
}
