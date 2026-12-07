package com.goyo.app.ads

/**
 * 앱 오프닝 광고 규칙(PRD 9장)
 * - 첫 실행에는 보여주지 않음
 * - 4시간에 한 번까지
 * - 광고 제거를 샀으면 안 보여줌
 * - 측정 화면이 떠 있는 동안 새로 띄우지 않음
 */
object AdPolicy {
    const val MIN_INTERVAL_MS = 4 * 3_600_000L

    fun canShow(launchCount: Int, adsRemoved: Boolean, lastShownAt: Long, nowMs: Long, measuringScreenVisible: Boolean): Boolean =
        launchCount > 1 && !adsRemoved && !measuringScreenVisible && nowMs - lastShownAt >= MIN_INTERVAL_MS
}
