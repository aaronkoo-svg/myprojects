package com.goyo.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 합성한 밤 소리를 WAV 파일로 쓰고 다시 읽어 파이프라인 전체를 돌립니다.
 * YAMNet 대신 주파수로 판단하는 가짜 분류기를 씁니다(80Hz = 코골이, 1kHz = 말소리).
 * 실제 정확도(정밀도·재현율 85%)는 실기기에서 실제 녹음으로 따로 평가해야 합니다.
 */
class PipelineWavTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sr = 16_000

    /** 주파수 성분 비율로 점수를 매기는 가짜 분류기 */
    private class ToneClassifier : SoundClassifier {
        var calls = 0
        override fun classify(window: FloatArray): Scores {
            calls++
            val total = window.sumOf { (it * it).toDouble() } / window.size
            if (total <= 0) return Scores(0f, 0f)
            val snore = goertzel(window, 80.0) / total
            val speech = goertzel(window, 1000.0) / total
            return Scores(
                snoring = if (snore > 0.2) 0.9f else 0.05f,
                speech = if (speech > 0.2) 0.8f else 0.02f,
            )
        }

        private fun goertzel(x: FloatArray, freq: Double): Double {
            val w = 2 * PI * freq / 16_000
            val c = 2 * cos(w)
            var s1 = 0.0
            var s2 = 0.0
            for (v in x) {
                val s = v + c * s1 - s2
                s2 = s1
                s1 = s
            }
            val power = s1 * s1 + s2 * s2 - c * s1 * s2
            return 2 * power / (x.size.toDouble() * x.size)
        }
    }

    private fun synthNight(seconds: Int): ShortArray {
        val rnd = Random(42)
        val buf = DoubleArray(seconds * sr) { (rnd.nextDouble() * 2 - 1) * 0.0017 } // 약 -60dBFS 배경
        fun tone(startS: Double, lenS: Double, freq: Double, amp: Double) {
            val a = (startS * sr).toInt()
            val n = (lenS * sr).toInt()
            for (i in 0 until n) {
                val env = sin(PI * i / n) // 부드럽게 커졌다 작아짐
                buf[a + i] += amp * env * sin(2 * PI * freq * i / sr)
            }
        }
        // 흩어진 코골이 2번(구간 시작 조건 미달)
        tone(8.0, 1.5, 80.0, 0.03)
        tone(12.0, 1.5, 80.0, 0.03)
        // 문 닫는 소리: 큰 잡음
        for (i in 0 until sr / 4) buf[30 * sr + i] += (rnd.nextDouble() * 2 - 1) * 0.3
        // 60초부터 4초 간격 코골이 15번: 앞 8번은 중간, 뒤 7번은 큼. 10번째에는 말소리가 섞임
        for (k in 0 until 15) {
            val start = 60.0 + 4 * k
            tone(start, 1.5, 80.0, if (k < 8) 0.012 else 0.12) // 배경 대비 약 18dB, 약 38dB
            if (k == 9) tone(start, 1.5, 1000.0, 0.1)
        }
        // 190초: 말소리만
        tone(190.0, 1.5, 1000.0, 0.05)
        return ShortArray(buf.size) { (buf[it].coerceIn(-1.0, 1.0) * 32767).toInt().toShort() }
    }

    @Test
    fun `합성한 밤 WAV에서 코골이 구간을 찾고 잡음과 말소리를 거름`() {
        val file = tmp.newFile("night.wav")
        Wav.write(file, sr, synthNight(200))
        val audio = Wav.read(file)
        assertEquals(sr, audio.sampleRate)

        val classifier = ToneClassifier()
        val pipeline = DetectionPipeline(classifier)
        pipeline.reset(0)
        val steps = mutableListOf<PipelineStep>()
        // 0.1초씩 넣어 실제 녹음처럼
        val chunk = 1600
        var i = 0
        while (i < audio.samples.size) {
            val n = minOf(chunk, audio.samples.size - i)
            steps += pipeline.push(audio.samples.copyOfRange(i, i + n), n)
            i += n
        }
        val outputs = steps.flatMap { it.outputs } + pipeline.flush()

        val started = outputs.filterIsInstance<DetectorOutput.SectionStarted>()
        assertEquals(1, started.size)
        assertTrue("구간 시작 ${started[0].atMs}", started[0].atMs in 59_000..61_000)

        val confirmed = outputs.filterIsInstance<DetectorOutput.SnoreConfirmed>().map { it.event }
        assertEquals(15, confirmed.size)
        assertTrue(confirmed.all { it.startMs >= 59_000 })
        assertEquals(List(8) { Intensity.MID } + List(7) { Intensity.HIGH }, confirmed.map { it.intensity })
        assertEquals(listOf(9), confirmed.indices.filter { confirmed[it].speechInside })

        assertEquals(1, outputs.filterIsInstance<DetectorOutput.SectionEnded>().size)

        val windows = steps.map { it.window }
        assertTrue("말소리 창", windows.any { it.startMs in 189_000..191_000 && it.isSpeech && !it.isSnore })
        assertFalse("문소리는 코골이 아님", windows.any { it.startMs in 29_000..31_000 && it.isSnore })
        assertTrue("조용한 창은 AI를 부르지 않음: ${classifier.calls}/${windows.size}", classifier.calls < windows.size / 3)
    }
}
