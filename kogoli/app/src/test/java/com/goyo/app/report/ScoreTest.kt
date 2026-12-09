package com.goyo.app.report

import com.goyo.detector.Intensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreTest {
    private val min = 60_000L

    @Test
    fun `PRD 예시 437분 중 약 10 중 20 강 8분이면 72점`() {
        assertEquals(72, Score.compute(437.0, low = 10, mid = 20, high = 8))
    }

    @Test
    fun `코골이 없으면 100점`() {
        assertEquals(100, Score.compute(420.0, 0, 0, 0))
    }

    // 코골이가 많아도 완만하게 줄고 쉽게 0점이 되지 않음(밤의 1/3을 중간 세기로 → 27점)
    @Test
    fun gentleCurve() {
        assertEquals(31, Score.compute(100.0, 0, 0, 20)) // 가중 비율 0.6
        assertEquals(27, Score.compute(536.0, 0, 181, 0)) // 181분 × 2 / 536 = 0.68
        assertEquals(0, Score.compute(100.0, 0, 0, 100)) // 밤 내내 큰 코골이(가중 비율 3)
        assertTrue(Score.compute(100.0, 0, 0, 10)!! > Score.compute(100.0, 0, 0, 20)!!)
    }

    @Test
    fun `기준 60분 미만이면 점수 없음`() {
        assertNull(Score.compute(59.9, 0, 0, 0))
        assertEquals(100, Score.compute(60.0, 0, 0, 0))
    }

    private fun minutesOf(start: Long, count: Int, intensity: Intensity, idStart: Long) =
        List(count) { i -> EventIn(idStart + i, start + i * min + 5_000, start + i * min + 7_000, intensity, -30f) }

    @Test
    fun `이벤트를 1분 칸으로 세어 같은 72점이 나옴`() {
        val start = 1_000_000_000L
        val end = start + 437 * min
        val events = minutesOf(start, 10, Intensity.LOW, 0) +
            minutesOf(start + 100 * min, 20, Intensity.MID, 100) +
            minutesOf(start + 200 * min, 8, Intensity.HIGH, 200)
        val s = NightCalc.summarize(start, end, events, emptyList())
        assertEquals(38, s.snoreMinutes)
        assertEquals(72, s.score)
        assertEquals(9, s.ratioPercent)
    }

    @Test
    fun `같은 1분 칸에서는 가장 센 강도로 셈`() {
        val start = 0L
        val events = listOf(
            EventIn(1, 1_000, 2_000, Intensity.LOW, -40f),
            EventIn(2, 30_000, 31_000, Intensity.HIGH, -20f),
        )
        val s = NightCalc.summarize(start, 120 * min, events, emptyList())
        assertEquals(1, s.snoreMinutes)
        assertEquals(1, s.highMinutes)
        assertEquals(30_000L, s.loudestAt)
    }

    @Test
    fun `끊긴 시간은 기준 분에서 뺌`() {
        val s = NightCalc.summarize(0, 440 * min, emptyList(), listOf(150 * min to 180 * min))
        assertEquals(410.0, s.baseMinutes, 0.001)
        assertEquals(30.0, s.interruptedMinutes, 0.001)
        assertTrue(s.quiet)
        assertEquals(100, s.score)
    }

    @Test
    fun `짧은 밤은 점수 없음`() {
        val s = NightCalc.summarize(0, 50 * min, emptyList(), emptyList())
        assertTrue(s.tooShort)
        assertFalse(s.quiet)
    }

    @Test
    fun `타임라인 칸에 강도와 끊김 표시`() {
        val bins = NightCalc.timeline(
            0, 60 * min,
            listOf(EventIn(1, 5 * min, 5 * min + 2_000, Intensity.MID, -30f)),
            listOf(30 * min to 40 * min),
            bins = 6,
        )
        assertEquals(Intensity.MID, bins[0].intensity)
        assertEquals(null, bins[1].intensity)
        assertTrue(bins[3].interrupted)
        assertFalse(bins[2].interrupted)
    }
}
