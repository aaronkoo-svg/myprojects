package com.goyo.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

/**
 * 실제 녹음으로 만든 밤 WAV를 앱의 감지 파이프라인(게이트 → 분류 → 병합 → 30초 3회 규칙)에 그대로 넣어
 * 30초 칸 단위 정밀도·재현율을 잽니다(PRD 3장: 각 85% 이상).
 *
 * 분류 점수는 같은 yamnet.tflite로 미리 계산한 값을 재생합니다(JVM에서는 MediaPipe를 못 돌려서).
 * 녹음 파일은 저장소에 넣지 않습니다. 폴더가 없으면 건너뜁니다.
 * 실행: GOYO_EVAL_DIR=폴더 ./gradlew :detector:test --tests '*RealNightEvalTest*'
 * 폴더: night.wav(16kHz), night_scores.csv(창 앞 24샘플,snoring,speech,breathing,other), night_truth.csv(칸,정답)
 */
class RealNightEvalTest {

    data class Result(val tp: Int, val fp: Int, val fn: Int, val tn: Int, val fpBy: Map<String, Int>, val events: Int, val missing: Int, val gatePercent: Int) {
        val precision: Double get() = tp.toDouble() / maxOf(1, tp + fp)
        val recall: Double get() = tp.toDouble() / maxOf(1, tp + fn)
        operator fun plus(o: Result) = Result(
            tp + o.tp, fp + o.fp, fn + o.fn, tn + o.tn,
            (fpBy.keys + o.fpBy.keys).associateWith { (fpBy[it] ?: 0) + (o.fpBy[it] ?: 0) },
            events + o.events, missing + o.missing, (gatePercent + o.gatePercent) / 2,
        )
    }

    private fun nights(): List<File> {
        val root = File(System.getProperty("goyo.eval.dir").orEmpty())
        if (File(root, "night.wav").exists()) return listOf(root)
        return root.listFiles()?.filter { File(it, "night.wav").exists() }?.sortedBy { it.name } ?: emptyList()
    }

    /** 밤 하나를 앱의 파이프라인에 넣고 30초 칸으로 채점. 코골이 1회는 가운데 시각이 속한 칸에 셉니다. */
    private fun evaluate(dir: File, config: DetectorConfig): Result {
        val audio = Wav.read(File(dir, "night.wav"))
        val scores = HashMap<String, Scores>()
        File(dir, "night_scores.csv").forEachLine { line ->
            val p = line.split(",")
            scores[p[0]] = Scores(p[1].toFloat(), p[2].toFloat(), p.getOrNull(3)?.toFloat() ?: 0f, p.getOrNull(4)?.toFloat() ?: 0f)
        }
        var missing = 0
        var calls = 0
        val classifier = SoundClassifier { w ->
            calls++
            val key = (0 until 24).joinToString(" ") { (w[it] * 32768f).roundToInt().toString() }
            scores[key] ?: Scores(0f, 0f).also { missing++ }
        }
        val pipeline = DetectionPipeline(classifier, config)
        pipeline.reset(0)
        val outputs = mutableListOf<DetectorOutput>()
        var windows = 0
        var i = 0
        while (i < audio.samples.size) {
            val n = minOf(1600, audio.samples.size - i)
            for (step in pipeline.push(audio.samples.copyOfRange(i, i + n), n)) {
                windows++
                outputs += step.outputs
            }
            i += n
        }
        outputs += pipeline.flush()
        val truth = File(dir, "night_truth.csv").readLines().map { it.split(",")[1] }
        val predicted = BooleanArray(truth.size)
        val events = outputs.filterIsInstance<DetectorOutput.SnoreConfirmed>().map { it.event }
        for (e in events) {
            val k = ((e.startMs + e.endMs) / 2 / SEGMENT_MS).toInt()
            if (k < truth.size) predicted[k] = true
        }
        var tp = 0; var fp = 0; var fn = 0; var tn = 0
        val fpBy = HashMap<String, Int>()
        truth.forEachIndexed { k, label ->
            val actual = label == "snoring"
            when {
                actual && predicted[k] -> tp++
                actual -> fn++
                predicted[k] -> { fp++; fpBy.merge(label, 1, Int::plus) }
                else -> tn++
            }
        }
        return Result(tp, fp, fn, tn, fpBy, events.size, missing, calls * 100 / maxOf(1, windows))
    }

    private fun describe(r: Result) =
        "칸 맞힘 ${r.tp} 잘못 잡음 ${r.fp} 놓침 ${r.fn} 조용 ${r.tn} | 정밀도 %.1f%% 재현율 %.1f%% | 잘못 잡은 칸 ${r.fpBy}"
            .format(r.precision * 100, r.recall * 100)

    // 실제 녹음으로 만든 밤에서 30초 칸 정밀도와 재현율(함수 이름은 영문: 안의 람다 클래스 파일 이름 때문)
    @Test
    fun realNightPrecisionRecall() {
        val list = nights()
        assumeTrue("GOYO_EVAL_DIR 없음: 건너뜀", list.isNotEmpty())
        val results = list.map { it.name to evaluate(it, DetectorConfig.DEFAULT) }
        val total = results.map { it.second }.reduce(Result::plus)
        val report = buildString {
            appendLine("현재 설정(Snoring ≥ ${DetectorConfig.DEFAULT.snoreThreshold}, 30초 안에 ${DetectorConfig.DEFAULT.triggerCount}회)")
            results.forEach { (name, r) -> appendLine("  $name: 코골이 ${r.events}번, AI 분류 ${r.gatePercent}% | ${describe(r)}") }
            appendLine("  합계: ${describe(total)}")
        }
        println(report)
        File(list.first().parentFile, "report.txt").writeText(report)
        assertEquals("점수 표에 없는 창", 0, total.missing)
        assertTrue("정밀도 85% 미만\n$report", total.precision >= 0.85)
        assertTrue("재현율 85% 미만\n$report", total.recall >= 0.85)
    }

    /** 임계값을 바꿔 가며 비교(GOYO_EVAL_SWEEP=1일 때만) */
    @Test
    fun thresholdSweep() {
        val list = nights()
        assumeTrue(list.isNotEmpty() && System.getProperty("goyo.eval.sweep") == "1")
        val report = buildString {
            val off = DetectorConfig(otherSoundClasses = emptyList(), breathingMargin = 1f)
            val r0 = list.map { evaluate(it, off) }.reduce(Result::plus)
            appendLine("거르기 없음: ${describe(r0)}")
            for (minMs in listOf(0L, 1_200L, 1_700L, 2_200L)) {
                val c = DetectorConfig(minSnoreMs = minMs)
                val r = list.map { evaluate(it, c) }.reduce(Result::plus)
                appendLine("최소 길이 ${minMs}ms(보통): ${describe(r)}")
            }
            for (sens in Sensitivity.entries) {
                val r = list.map { evaluate(it, DetectorConfig.of(sens)) }.reduce(Result::plus)
                appendLine("감도 $sens: ${describe(r)}")
            }
            for (count in listOf(3, 4)) for (th in listOf(0.3f, 0.4f, 0.5f, 0.6f)) for (m in listOf(0.15f, 0.1f, 0.05f)) {
                val c = DetectorConfig(snoreThreshold = th, breathingMargin = m, triggerCount = count)
                val r = list.map { evaluate(it, c) }.reduce(Result::plus)
                appendLine("코골이 ≥ $th, 숨소리 차이 ≤ $m, 30초 ${count}회: ${describe(r)}")
            }
        }
        println(report)
        File(list.first().parentFile, "sweep.txt").writeText(report)
    }

    private companion object {
        const val SEGMENT_MS = 30_000L
    }
}
