package com.goyo.app

import com.goyo.app.ads.AdPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {
    private val noon = 12

    @Test
    fun noAdsAfterRemovingThem() {
        assertFalse(AdPolicy.canShowOnMeasureStart(true))
        assertFalse(AdPolicy.canShowNative(true, noon))
    }

    @Test
    fun noReportCardAdAtNight() {
        for (hour in listOf(21, 23, 0, 3, 5)) assertFalse("${hour}시", AdPolicy.canShowNative(false, hour))
        assertTrue(AdPolicy.canShowNative(false, 6))
        assertTrue(AdPolicy.canShowNative(false, 20))
    }

    @Test
    fun measureStartAdAnytimeUnlessRemoved() {
        assertTrue(AdPolicy.canShowOnMeasureStart(false))
        assertFalse(AdPolicy.canShowOnMeasureStart(true))
    }

    @Test
    fun paywallOfferedOnceAfterThreeNights() {
        assertFalse(AdPolicy.shouldOfferPaywall(2, false, false))
        assertTrue(AdPolicy.shouldOfferPaywall(3, false, false))
        assertFalse(AdPolicy.shouldOfferPaywall(5, false, true))
        assertFalse(AdPolicy.shouldOfferPaywall(5, true, false))
    }
}
