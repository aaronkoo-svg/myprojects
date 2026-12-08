package com.goyo.detector

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * PCM을 받아 0.96초 창을 0.48초 간격으로 잘라 게이트 → 분류 → 감지기로 넘깁니다.
 * 시각은 [reset]에 준 기준 시각 + 샘플 수로 계산합니다.
 */
class DetectionPipeline(
    private val classifier: SoundClassifier,
    private val config: DetectorConfig = DetectorConfig.DEFAULT,
) {
    val gate = NoiseGate(config)
    val detector = SnoreDetector(config)

    private val ring = ShortArray(config.windowSamples)
    private var writePos = 0
    private var filled = 0
    private var sinceHop = 0
    private var anchorMs = 0L
    private var samplesSinceAnchor = 0L
    private val window = FloatArray(config.windowSamples)

    /** 처음 시작하거나 녹음이 끊겼다 다시 들어올 때. 배경 소음 기록은 유지합니다. */
    fun reset(atMs: Long) {
        anchorMs = atMs
        samplesSinceAnchor = 0
        filled = 0
        writePos = 0
        sinceHop = config.hopSamples
        detector.resetCandidates()
    }

    fun push(samples: ShortArray, count: Int = samples.size): List<PipelineStep> {
        var steps: MutableList<PipelineStep>? = null
        for (i in 0 until count) {
            ring[writePos] = samples[i]
            writePos = (writePos + 1) % ring.size
            if (filled < ring.size) filled++
            sinceHop++
            samplesSinceAnchor++
            if (filled == ring.size && sinceHop >= config.hopSamples) {
                sinceHop = 0
                val step = processWindow()
                if (steps == null) steps = mutableListOf()
                steps.add(step)
            }
        }
        return steps ?: emptyList()
    }

    fun flush(): List<DetectorOutput> = detector.flush()

    private fun processWindow(): PipelineStep {
        var sum = 0.0
        for (i in 0 until ring.size) {
            val s = ring[(writePos + i) % ring.size]
            window[i] = s / 32768f
            sum += s.toDouble() * s
        }
        val db = dbfs(sum / ring.size)
        val endMs = anchorMs + samplesSinceAnchor * 1000 / config.sampleRate
        val startMs = endMs - config.windowMs
        val g = gate.evaluate(startMs, db)
        val scores = if (g.pass) classifier.classify(window) else null
        val model = config.model
        val probability = if (scores != null && model != null && scores.classes.isNotEmpty()) model.probability(scores.classes) else null
        val overThreshold: Boolean
        val otherSound: Boolean
        if (probability != null) {
            // 학습 모델: 확률이 기준 이상이면 코골이. 코골이 점수는 넘었는데 모델이 아니라고 하면 "거름"으로 표시
            overThreshold = scores!!.snoring >= config.snoreThreshold || probability >= config.modelThreshold
            otherSound = probability < config.modelThreshold
        } else {
            overThreshold = scores != null && scores.snoring >= config.snoreThreshold
            otherSound = scores != null && (
                scores.other > scores.snoring || scores.breathing - scores.snoring > config.breathingMargin
                )
        }
        val w = WindowResult(
            startMs = startMs,
            endMs = endMs,
            db = db,
            backgroundDb = g.backgroundDb,
            classified = scores != null,
            snoring = scores?.snoring ?: 0f,
            speech = scores?.speech ?: 0f,
            isSnore = overThreshold && !otherSound,
            isSpeech = scores != null && scores.speech >= config.speechThreshold,
            filtered = overThreshold && otherSound,
            breathing = scores?.breathing ?: 0f,
            other = scores?.other ?: 0f,
            modelProbability = probability,
        )
        return PipelineStep(w, detector.onWindow(w))
    }

    companion object {
        const val FLOOR_DB = -120f

        fun dbfs(meanSquare: Double): Float {
            val rms = sqrt(meanSquare) / 32768.0
            return if (rms <= 0) FLOOR_DB else maxOf(FLOOR_DB, (20 * log10(rms)).toFloat())
        }
    }
}
