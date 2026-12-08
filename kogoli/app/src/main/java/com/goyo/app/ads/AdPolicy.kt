package com.goyo.app.ads

/**
 * 광고 규칙(PRD 9장)
 * - [측정 켜기]를 누르면 언제든(밤에도, 간격 없이) 전면 광고: 측정을 먼저 켜고 광고, 그다음 측정 화면
 * - 그 밖의 광고는 밤(21시~6시)에 띄우지 않음
 * - 앱 오프닝 광고: 첫 실행에는 없음, 2시간에 한 번까지, 측정 화면이 떠 있으면 없음
 * - 리포트 카드 광고(네이티브): 낮에만
 * - 광고 제거를 샀으면 모두 없음
 * - 광고 제거 제안: 기록이 3밤 쌓인 뒤 리포트에서 한 번만
 */
object AdPolicy {
    const val MIN_INTERVAL_MS = 2 * 3_600_000L
    const val NIGHT_FROM_HOUR = 21
    const val NIGHT_UNTIL_HOUR = 6
    const val PAYWALL_AFTER_NIGHTS = 3

    fun isNight(hour: Int): Boolean = hour >= NIGHT_FROM_HOUR || hour < NIGHT_UNTIL_HOUR

    fun canShow(launchCount: Int, adsRemoved: Boolean, lastShownAt: Long, nowMs: Long, measuringScreenVisible: Boolean, hour: Int): Boolean =
        launchCount > 1 && !adsRemoved && !measuringScreenVisible && !isNight(hour) && nowMs - lastShownAt >= MIN_INTERVAL_MS

    /** [측정 켜기]를 눌렀을 때: 광고 제거를 안 샀으면 언제든 */
    fun canShowOnMeasureStart(adsRemoved: Boolean): Boolean = !adsRemoved

    fun canShowNative(adsRemoved: Boolean, hour: Int): Boolean = !adsRemoved && !isNight(hour)

    fun shouldOfferPaywall(nights: Int, adsRemoved: Boolean, alreadyOffered: Boolean): Boolean =
        nights >= PAYWALL_AFTER_NIGHTS && !adsRemoved && !alreadyOffered
}
