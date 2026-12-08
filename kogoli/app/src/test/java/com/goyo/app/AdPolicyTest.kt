package com.goyo.app

import com.goyo.app.ads.AdPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {
    private val h = 3_600_000L
    private val noon = 12

    @Test
    fun noAdOnFirstLaunch() = assertFalse(AdPolicy.canShow(1, false, 0, 10 * h, false, noon))

    @Test
    fun showsFromSecondLaunch() = assertTrue(AdPolicy.canShow(2, false, 0, 10 * h, false, noon))

    @Test
    fun atMostOnceEveryTwoHours() {
        assertFalse(AdPolicy.canShow(5, false, 10 * h, 11 * h, false, noon))
        assertTrue(AdPolicy.canShow(5, false, 10 * h, 12 * h, false, noon))
    }

    @Test
    fun noAdsAfterRemovingThem() {
        assertFalse(AdPolicy.canShow(5, true, 0, 10 * h, false, noon))
        assertFalse(AdPolicy.canShowNative(true, noon))
    }

    @Test
    fun noAdWhileMeasuringScreenVisible() = assertFalse(AdPolicy.canShow(5, false, 0, 10 * h, true, noon))

    @Test
    fun noAdsAtNight() {
        for (hour in listOf(21, 23, 0, 3, 5)) {
            assertFalse("${hour}시", AdPolicy.canShow(5, false, 0, 10 * h, false, hour))
            assertFalse("${hour}시", AdPolicy.canShowNative(false, hour))
        }
        assertTrue(AdPolicy.canShow(5, false, 0, 10 * h, false, 6))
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
