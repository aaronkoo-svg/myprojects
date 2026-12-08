package com.goyo.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data class E(val i: Intensity, val db: Float)

class SnoreDetectorTest {
    private val hop = 480L

    private fun win(t: Long, snore: Boolean, db: Float = -40f, speech: Boolean = false, bg: Float = -60f) = WindowResult(
        startMs = t, endMs = t + 975, db = db, backgroundDb = bg, classified = true,
        snoring = if (snore) 0.8f else 0.05f, speech = if (speech) 0.7f else 0f,
        isSnore = snore, isSpeech = speech,
    )

    /** [bursts]: 코골이 시작 시각(ms) 목록. 각 3창 길이. [endMs]까지 창을 흘림 */
    private fun run(det: SnoreDetector, bursts: List<Long>, endMs: Long, db: (Long) -> Float = { -40f }): List<DetectorOutput> {
        val out = mutableListOf<DetectorOutput>()
        var t = 0L
        while (t < endMs) {
            val snore = bursts.any { t >= it && t < it + 3 * hop }
            out += det.onWindow(win(t, snore, db(t)))
            t += hop
        }
        return out
    }

    @Test
    fun `연속 창은 코골이 1회로 병합`() {
        val det = SnoreDetector()
        val out = run(det, listOf(1_000), 5_000)
        val cands = out.filterIsInstance<DetectorOutput.CandidateFinished>()
        assertEquals(1, cands.size)
        assertEquals(1_440L, cands[0].event.startMs) // 480ms 간격 창 중 1000ms 이후 첫 창
    }

    @Test
    fun `30초 안에 3회면 구간 시작하고 3회 모두 확정`() {
        val det = SnoreDetector()
        val out = run(det, listOf(1_000, 10_000, 20_000), 25_000)
        assertEquals(1, out.filterIsInstance<DetectorOutput.SectionStarted>().size)
        assertEquals(3, out.filterIsInstance<DetectorOutput.SnoreConfirmed>().size)
        assertTrue(det.inSection)
    }

    @Test
    fun `30초 넘게 흩어진 3회는 확정하지 않음`() {
        val det = SnoreDetector()
        val out = run(det, listOf(1_000, 20_000, 40_000), 50_000)
        assertEquals(0, out.filterIsInstance<DetectorOutput.SnoreConfirmed>().size)
        assertFalse(det.inSection)
    }

    @Test
    fun `구간 안에서는 바로 확정, 60초 조용하면 구간 끝`() {
        val det = SnoreDetector()
        val out = run(det, listOf(1_000, 5_000, 9_000, 50_000), 140_000)
        assertEquals(4, out.filterIsInstance<DetectorOutput.SnoreConfirmed>().size)
        val ended = out.filterIsInstance<DetectorOutput.SectionEnded>()
        assertEquals(1, ended.size)
        assertFalse(det.inSection)
        // 구간이 끝난 뒤 다시 1회는 확정 안 됨
        val more = run(SnoreDetector(), listOf(200_000), 210_000)
        assertEquals(0, more.filterIsInstance<DetectorOutput.SnoreConfirmed>().size)
    }

    @Test
    fun `강도는 배경 대비 12dB, 24dB 기준`() {
        assertEquals(Intensity.LOW, intensityFor(11.9f))
        assertEquals(Intensity.MID, intensityFor(12f))
        assertEquals(Intensity.MID, intensityFor(23.9f))
        assertEquals(Intensity.HIGH, intensityFor(24f))
    }

    @Test
    fun `가장 큰 창으로 강도를 정함`() {
        val det = SnoreDetector()
        val out = run(det, listOf(1_000, 5_000, 9_000), 15_000) { t -> if (t in 5_000..6_500) -30f else -45f }
        val events = out.filterIsInstance<DetectorOutput.SnoreConfirmed>().map { it.event }
        assertEquals(listOf(Intensity.MID, Intensity.HIGH, Intensity.MID), events.map { it.intensity })
    }

    @Test
    fun `코골이 창에 말소리가 섞이면 표시`() {
        val det = SnoreDetector()
        det.onWindow(win(0, snore = true))
        det.onWindow(win(480, snore = true, speech = true))
        val out = det.onWindow(win(960, snore = false))
        val c = out.filterIsInstance<DetectorOutput.CandidateFinished>().single()
        assertTrue(c.event.speechInside)
    }

    @Test
    fun `밤이 끝나면 진행 중인 후보와 구간을 닫음`() {
        val det = SnoreDetector()
        run(det, listOf(1_000, 5_000, 9_000), 12_000)
        det.onWindow(win(12_000, snore = true))
        det.onWindow(win(12_480, snore = true))
        val out = det.flush()
        assertEquals(1, out.filterIsInstance<DetectorOutput.SnoreConfirmed>().size)
        assertEquals(1, out.filterIsInstance<DetectorOutput.SectionEnded>().size)
    }

    @Test
    fun `대표 소리는 강도 높은 순 3개`() {
        val picked = pickRepresentatives(
            listOf(E(Intensity.LOW, -20f), E(Intensity.HIGH, -30f), E(Intensity.MID, -25f), E(Intensity.HIGH, -28f)),
            { it.i }, { it.db },
        )
        assertEquals(listOf(E(Intensity.HIGH, -28f), E(Intensity.HIGH, -30f), E(Intensity.MID, -25f)), picked)
    }

    @Test
    fun `클립은 시작 3초 전부터 10초`() {
        val e = SnoreEvent(10_000, 11_500, -30f, -60f, Intensity.HIGH, 0.9f, false)
        val r = e.clipRange()
        assertEquals(7_000L, r.first)
        assertEquals(16_999L, r.last)
    }

    // 창 하나(약 1초)만 걸린 짧은 소리는 코골이로 세지 않음
    @Test
    fun tooShortSoundIsIgnored() {
        val det = SnoreDetector()
        val out = mutableListOf<DetectorOutput>()
        var t = 0L
        while (t < 30_000) {
            val snore = listOf(1_000L, 6_000L, 11_000L, 16_000L).any { t >= it && t < it + hop } // 창 하나씩
            out += det.onWindow(win(t, snore))
            t += hop
        }
        assertEquals(0, out.filterIsInstance<DetectorOutput.CandidateFinished>().size)
        assertEquals(0, out.filterIsInstance<DetectorOutput.SnoreConfirmed>().size)
        // 민감하게는 짧은 것도 셈
        val high = SnoreDetector(DetectorConfig.of(Sensitivity.HIGH))
        t = 0L
        var n = 0
        while (t < 30_000) {
            val snore = listOf(1_000L, 6_000L, 11_000L, 16_000L).any { t >= it && t < it + hop }
            n += high.onWindow(win(t, snore)).count { it is DetectorOutput.CandidateFinished }
            t += hop
        }
        assertEquals(4, n)
    }
}
