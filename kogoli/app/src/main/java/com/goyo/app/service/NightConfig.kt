package com.goyo.app.service

/**
 * 밤샘 녹음 서비스의 상수. 실기기 시험으로 조정하는 값은 모두 여기에 둡니다.
 * (감지 임계값은 2단계에서 detector 모듈의 상수 한 곳에 모읍니다)
 */
object NightConfig {
    /** 녹음 형식: 16kHz, 모노, PCM 16bit (PRD 5장) */
    const val SAMPLE_RATE = 16_000

    /** 한 번에 읽는 양: 0.1초 */
    const val READ_CHUNK_SAMPLES = SAMPLE_RATE / 10

    /** 배경 소음이 이보다 크면 대기 화면에 "주변이 시끄러워요" */
    const val NOISY_BACKGROUND_DB = -50f

    /** 남은 저장 공간이 이보다 적으면 클립 저장만 멈춤(점수는 계속 기록) */
    const val MIN_FREE_BYTES = 100L * 1024 * 1024

    /** 측정 화면 소리 레벨 막대 개수 */
    const val LEVEL_BARS = 32

    /** 메모리 링버퍼 길이(초) */
    const val RING_SECONDS = 15

    /** 소리가 이만큼 들어오지 않으면 끊긴 구간으로 봅니다 */
    const val GAP_THRESHOLD_MS = 5_000L

    /** 끊긴 구간 사이가 이보다 짧으면 하나로 합칩니다 */
    const val GAP_MERGE_MS = 60_000L

    /** 서비스 루프 간격 */
    const val TICK_MS = 1_000L

    /** "아직 녹음 중" 기록 간격. 앱이 죽으면 마지막 기록부터 끊긴 것으로 봅니다 */
    const val HEARTBEAT_MS = 30_000L

    /** 디버그 로그 한 줄 간격 */
    const val LOG_LINE_MS = 60_000L

    /** 녹음 오류 뒤 다시 여는 대기 시간(최대) */
    const val AUDIO_RETRY_MAX_MS = 10_000L

    /** 기상 시각이 지나도 루프가 늦게 돌 수 있어 웨이크락에 더하는 여유 */
    const val WAKELOCK_MARGIN_MS = 10 * 60_000L

    /** 로그 파일 보관 기간 */
    const val LOG_KEEP_DAYS = 7L
}
