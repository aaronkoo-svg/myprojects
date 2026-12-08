package com.goyo.detector

import kotlin.math.exp

/**
 * 사용자 라벨(코골이 맞음/아님)과 공개 데이터로 학습한 작은 분류기.
 * YAMNet 클래스 점수 몇 개를 넣어 코골이 확률을 냅니다(로지스틱 회귀).
 * 학습은 tools/train/train.py, 결과는 app/src/main/assets/snore_model.txt
 *
 * 파일 형식(한 줄에 하나):
 *   version=2026-12-08
 *   threshold=0.6
 *   bias=-2.1
 *   feature=Snoring,4.2
 */
data class SnoreModel(
    val version: String,
    val features: List<String>,
    val weights: List<Float>,
    val bias: Float,
    /** 이 확률 이상이면 코골이 창(감도 "보통") */
    val threshold: Float,
) {
    init {
        require(features.size == weights.size) { "features and weights differ in size" }
    }

    fun probability(classes: Map<String, Float>): Float {
        var z = bias.toDouble()
        for (i in features.indices) z += weights[i] * (classes[features[i]] ?: 0f)
        return (1.0 / (1.0 + exp(-z))).toFloat()
    }

    /** 감도에 따라 기준 확률을 옮깁니다 */
    fun thresholdFor(sensitivity: Sensitivity): Float = when (sensitivity) {
        Sensitivity.HIGH -> (threshold - 0.15f).coerceAtLeast(0.05f)
        Sensitivity.NORMAL -> threshold
        Sensitivity.LOW -> (threshold + 0.15f).coerceAtMost(0.95f)
    }

    fun toText(): String = buildString {
        appendLine("version=$version")
        appendLine("threshold=$threshold")
        appendLine("bias=$bias")
        features.forEachIndexed { i, f -> appendLine("feature=$f,${weights[i]}") }
    }

    companion object {
        fun parse(text: String): SnoreModel {
            var version = ""
            var threshold = 0.5f
            var bias = 0f
            val features = mutableListOf<String>()
            val weights = mutableListOf<Float>()
            for (raw in text.lines()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val (key, value) = line.split("=", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                when (key) {
                    "version" -> version = value
                    "threshold" -> threshold = value.toFloat()
                    "bias" -> bias = value.toFloat()
                    "feature" -> {
                        val cut = value.lastIndexOf(',')
                        features += value.substring(0, cut)
                        weights += value.substring(cut + 1).toFloat()
                    }
                }
            }
            return SnoreModel(version, features, weights, bias, threshold)
        }
    }
}
