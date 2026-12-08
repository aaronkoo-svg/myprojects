package com.goyo.app.ads

/**
 * 광고 규칙(PRD 9장)
 * - [측정 시작]을 누르면 언제든(밤에도, 간격 없이) 전면 광고: 측정을 먼저 켜고 광고, 그다음 측정 화면
 * - 광고는 이것과 리포트 카드 광고 두 가지뿐(앱 오프닝 광고 없음)
 * - 리포트 카드 광고(네이티브): 낮에만
 * - 광고 제거를 샀으면 모두 없음
 * - 광고 제거 제안: 기록이 3밤 쌓인 뒤 리포트에서 한 번만
 */
object AdPolicy {
    const val NIGHT_FROM_HOUR = 21
    const val NIGHT_UNTIL_HOUR = 6
    const val PAYWALL_AFTER_NIGHTS = 3

    fun isNight(hour: Int): Boolean = hour >= NIGHT_FROM_HOUR || hour < NIGHT_UNTIL_HOUR

    /** [측정 시작]을 눌렀을 때: 광고 제거를 안 샀으면 언제든 */
    fun canShowOnMeasureStart(adsRemoved: Boolean): Boolean = !adsRemoved

    fun canShowNative(adsRemoved: Boolean, hour: Int): Boolean = !adsRemoved && !isNight(hour)

    fun shouldOfferPaywall(nights: Int, adsRemoved: Boolean, alreadyOffered: Boolean): Boolean =
        nights >= PAYWALL_AFTER_NIGHTS && !adsRemoved && !alreadyOffered
}
