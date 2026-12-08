package com.goyo.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoiseGateTest {
    @Test
    fun `배경을 잡기 전에는 통과시키지 않음`() {
        val g = NoiseGate()
        repeat(9) { assertFalse(g.evaluate(it * 480L, -20f).pass) }
    }

    @Test
    fun `배경보다 6dB 이상 큰 창만 통과`() {
        val g = NoiseGate()
        repeat(20) { g.evaluate(it * 480L, -60f) }
        assertFalse(g.evaluate(20 * 480L, -55f).pass)
        assertTrue(g.evaluate(21 * 480L, -54f).pass)
        assertEquals(-60f, g.backgroundDb, 0.01f)
    }

    @Test
    fun `배경은 하위 20퍼센트라 큰 소리가 섞여도 흔들리지 않음`() {
        val g = NoiseGate()
        repeat(100) { i -> g.evaluate(i * 480L, if (i % 3 == 0) -30f else -60f) }
        assertEquals(-60f, g.backgroundDb, 0.01f)
    }

    @Test
    fun `5분 지난 기록은 버림`() {
        val g = NoiseGate()
        repeat(50) { g.evaluate(it * 480L, -70f) }
        val later = 6 * 60_000L
        repeat(50) { g.evaluate(later + it * 480L, -40f) }
        assertEquals(-40f, g.backgroundDb, 0.01f)
    }
}
