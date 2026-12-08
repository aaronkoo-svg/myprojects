package com.goyo.app

import com.goyo.app.ads.AdPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {
    private val h = 3_600_000L

    @Test
    fun `첫 실행에는 광고 없음`() = assertFalse(AdPolicy.canShow(1, false, 0, 10 * h, false))

    @Test
    fun `두 번째 실행부터 보여줌`() = assertTrue(AdPolicy.canShow(2, false, 0, 10 * h, false))

    @Test
    fun `4시간에 한 번까지`() {
        assertFalse(AdPolicy.canShow(5, false, 10 * h, 13 * h, false))
        assertTrue(AdPolicy.canShow(5, false, 10 * h, 14 * h, false))
    }

    @Test
    fun `광고 제거를 샀으면 없음`() = assertFalse(AdPolicy.canShow(5, true, 0, 10 * h, false))

    @Test
    fun `측정 화면이 떠 있으면 없음`() = assertFalse(AdPolicy.canShow(5, false, 0, 10 * h, true))
}
