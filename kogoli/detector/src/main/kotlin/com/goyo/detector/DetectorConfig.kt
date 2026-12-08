package com.goyo.detector

/**
 * 감지 임계값을 모두 여기 모읍니다(PRD 5장). 모두 실측으로 조정할 초기값입니다.
 * 값을 바꾸면 docs/PRD.md 5장도 같이 고치세요.
 */
/** 코골이 감도: HIGH(민감하게, 작은 코골이도) · NORMAL(보통) · LOW(엄격하게, 숨소리 오탐 적게) */
enum class Sensitivity { HIGH, NORMAL, LOW }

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

    /** Snoring 점수가 이 이상인 연속 창을 코골이 1회로 병합(감도 "보통") */
    val snoreThreshold: Float = 0.5f,
    /** Speech 점수가 이 이상이면 그 클립 폐기 */
    val speechThreshold: Float = 0.5f,

    /**
     * 다른 소리 거르기 1: 아래 소리 중 하나라도 Snoring보다 점수가 높으면 코골이로 보지 않음.
     * (기침·웃음·말소리·TV 등. 실제 녹음 평가에서 코골이 창을 하나도 잃지 않음)
     */
    val otherSoundClasses: List<String> = DEFAULT_OTHER_SOUNDS,
    /**
     * 다른 소리 거르기 2: Breathing 점수가 Snoring보다 이만큼 넘게 높으면 숨소리로 보고 거름.
     * YAMNet에서 Snoring은 Breathing의 하위 분류라 코골이에도 Breathing 점수가 같이 높게 나옵니다.
     * 그래서 "더 높으면 거름"이 아니라 차이로 봅니다(감도 "보통" 0.1).
     */
    val breathingMargin: Float = 0.1f,

    /**
     * 이보다 짧은 후보(연속 코골이 창의 길이)는 버림. 창 하나(약 0.96초)만 걸린 소리는 숨소리·뒤척임 같은
     * 짧은 소리가 많아서, 기본은 창 두 개 이상(약 1.4초)만 코골이로 봄. 0이면 거르지 않음.
     */
    val minSnoreMs: Long = 1_200L,

    /** 30초 안에 3회 이상이면 코골이 구간 시작 */
    val triggerCount: Int = 3,
    val triggerWindowMs: Long = 30_000L,
    /** 60초 동안 코골이가 없으면 구간 끝 */
    val sectionEndQuietMs: Long = 60_000L,

    /** 강도: 배경 대비 12dB 미만 약, 12~24dB 중, 24dB 이상 강 */
    val intensityMidDb: Float = 12f,
    val intensityHighDb: Float = 24f,

    /**
     * 학습 모델. 있으면 창마다 코골이 판정을 이 모델로 합니다(게이트·30초 안 반복 규칙은 그대로).
     * 없으면 위의 점수 기준과 다른 소리·숨소리 거르기를 씁니다.
     */
    val model: SnoreModel? = null,
    /** 모델 판정 기준 확률(감도 반영) */
    val modelThreshold: Float = model?.threshold ?: 0.5f,

    /** 클립: 시작 3초 전부터 10초 */
    val clipPreMs: Long = 3_000L,
    val clipLengthMs: Long = 10_000L,
    /** 밤마다 대표 소리 개수 */
    val representativeCount: Int = 3,
) {
    val hopMs: Long get() = hopSamples * 1000L / sampleRate
    val windowMs: Long get() = windowSamples * 1000L / sampleRate

    companion object {
        /** YAMNet 클래스 이름(표시 이름) */
        const val SNORING = "Snoring"
        const val SPEECH = "Speech"
        const val BREATHING = "Breathing"

        val DEFAULT_OTHER_SOUNDS = listOf(
            SPEECH, "Whispering", "Laughter", "Crying, sobbing", "Baby cry, infant cry",
            "Sigh", "Groan", "Grunt", "Wheeze", "Gasp", "Pant",
            "Cough", "Throat clearing", "Sneeze", "Sniff", "Hiccup",
            "Dog", "Rain", "Knock", "Vacuum cleaner", "Typing", "Tick-tock", "Walk, footsteps",
            // 실제 녹음으로 시험하지 못한 생활 소음(TV를 켜 두는 경우)
            "Music", "Television", "Radio",
        )

        val DEFAULT = DetectorConfig()

        /**
         * 감도별 설정. 실제 녹음(ESC-50)으로 만든 밤, 떼어 둔 녹음 기준 30초 칸 정밀도(재현율은 모두 100%):
         * 민감하게 91.9%, 보통 97.1%, 엄격하게 100%(보통·엄격하게는 1.2초·1.7초보다 짧은 소리를 거름). 엄격할수록 작은 코골이를 놓칠 수 있습니다.
         */
        fun of(sensitivity: Sensitivity, model: SnoreModel? = null): DetectorConfig {
            val base = when (sensitivity) {
                Sensitivity.HIGH -> DetectorConfig(snoreThreshold = 0.3f, breathingMargin = 0.15f, triggerCount = 3, minSnoreMs = 0L)
                Sensitivity.NORMAL -> DEFAULT
                Sensitivity.LOW -> DetectorConfig(snoreThreshold = 0.6f, breathingMargin = 0.05f, triggerCount = 4, minSnoreMs = 1_700L)
            }
            return if (model == null) base else base.copy(model = model, modelThreshold = model.thresholdFor(sensitivity))
        }
    }
}
