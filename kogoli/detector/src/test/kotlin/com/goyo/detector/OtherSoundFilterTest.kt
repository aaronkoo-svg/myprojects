package com.goyo.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** 다른 소리 거르기: 분류 점수만 바꿔 같은 소리를 넣고 판정을 비교 */
class OtherSoundFilterTest {
    /** 4초마다 1.5초씩 큰 소리 10번(조용한 배경 위) */
    private fun bursts(): ShortArray {
        val sr = 16_000
        val rnd = Random(1)
        val x = DoubleArray(60 * sr) { (rnd.nextDouble() * 2 - 1) * 0.0017 }
        for (k in 0 until 10) {
            val a = (10 + 4 * k) * sr
            for (i in 0 until (1.5 * sr).toInt()) x[a + i] += 0.05 * sin(PI * i / (1.5 * sr)) * sin(2 * PI * 120 * i / sr)
        }
        return ShortArray(x.size) { (x[it] * 32767).toInt().toShort() }
    }

    private fun run(scores: Scores): Pair<Int, Int> {
        val p = DetectionPipeline({ scores })
        p.reset(0)
        val steps = p.push(bursts())
        val out = steps.flatMap { it.outputs } + p.flush()
        return out.count { it is DetectorOutput.SnoreConfirmed } to steps.count { it.window.filtered }
    }

    @Test
    fun snoringKeptWhenBreathingIsCloseToSnoring() {
        // 실제 코골이: Breathing이 Snoring과 비슷하게 같이 높음
        val (confirmed, filtered) = run(Scores(snoring = 0.9f, speech = 0f, breathing = 0.95f, other = 0.1f))
        assertEquals(10, confirmed)
        assertEquals(0, filtered)
    }

    @Test
    fun breathingFilteredWhenFarAboveSnoring() {
        // 숨소리: Breathing이 Snoring보다 0.15 넘게 높음
        val (confirmed, filtered) = run(Scores(snoring = 0.5f, speech = 0f, breathing = 0.85f))
        assertEquals(0, confirmed)
        assertTrue(filtered > 0)
    }

    @Test
    fun otherSoundLouderThanSnoringFiltered() {
        // 기침·TV 등: 다른 소리 점수가 Snoring보다 높음
        val (confirmed, _) = run(Scores(snoring = 0.6f, speech = 0f, breathing = 0.2f, other = 0.7f))
        assertEquals(0, confirmed)
    }

    @Test
    fun sensitivityLevels() {
        // 숨소리 0.7, 코골이 0.6: 민감하게(차이 ≤0.15)는 코골이로 셈, 엄격하게(≤0.05)는 거름
        val s = Scores(snoring = 0.6f, speech = 0f, breathing = 0.7f)
        fun confirmed(level: Sensitivity): Int {
            val p = DetectionPipeline({ s }, DetectorConfig.of(level))
            p.reset(0)
            return (p.push(bursts()).flatMap { it.outputs } + p.flush()).count { it is DetectorOutput.SnoreConfirmed }
        }
        assertEquals(10, confirmed(Sensitivity.HIGH))
        assertEquals(10, confirmed(Sensitivity.NORMAL))
        assertEquals(0, confirmed(Sensitivity.LOW))
    }

    @Test
    fun filterCanBeTurnedOff() {
        val p = DetectionPipeline({ Scores(0.5f, 0f, breathing = 0.85f) }, DetectorConfig(otherSoundClasses = emptyList(), breathingMargin = 1f))
        p.reset(0)
        val out = p.push(bursts()).flatMap { it.outputs } + p.flush()
        assertEquals(10, out.count { it is DetectorOutput.SnoreConfirmed })
    }
}
