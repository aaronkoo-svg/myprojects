package com.goyo.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnoreModelTest {
    private val model = SnoreModel("t", listOf("Snoring", "Breathing"), listOf(6f, -4f), -1f, 0.6f)

    @Test
    fun parseRoundTrip() {
        val parsed = SnoreModel.parse(model.toText())
        assertEquals(model, parsed)
        // 이름에 쉼표가 있어도 마지막 쉼표로 가름
        val m = SnoreModel.parse("threshold=0.5\nbias=0\nfeature=Baby cry, infant cry,1.5\n")
        assertEquals(listOf("Baby cry, infant cry"), m.features)
    }

    @Test
    fun snoringUpBreathingDown() {
        val snore = model.probability(mapOf("Snoring" to 0.9f, "Breathing" to 0.9f))
        val breath = model.probability(mapOf("Snoring" to 0.4f, "Breathing" to 0.9f))
        assertTrue("$snore > $breath", snore > 0.6f && breath < 0.6f)
    }

    @Test
    fun pipelineUsesModelWhenClassesGiven() {
        val loud = ShortArray(16_000 * 40) { i -> if ((i / 16_000) % 4 == 0 && i > 16_000 * 8) (8000 * kotlin.math.sin(i * 0.05)).toInt().toShort() else (i % 7 - 3).toShort() }
        fun confirmed(classes: Map<String, Float>, snoring: Float): Int {
            val p = DetectionPipeline({ Scores(snoring, 0f, classes = classes) }, DetectorConfig.of(Sensitivity.NORMAL, model))
            p.reset(0)
            return (p.push(loud).flatMap { it.outputs } + p.flush()).count { it is DetectorOutput.SnoreConfirmed }
        }
        // 규칙만 보면 코골이(0.9)지만 모델은 숨소리로 봄
        assertEquals(0, confirmed(mapOf("Snoring" to 0.4f, "Breathing" to 0.95f), snoring = 0.9f))
        assertTrue(confirmed(mapOf("Snoring" to 0.95f, "Breathing" to 0.9f), snoring = 0.95f) > 0)
    }
}
