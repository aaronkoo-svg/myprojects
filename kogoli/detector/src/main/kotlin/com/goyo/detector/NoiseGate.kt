package com.goyo.detector

/**
 * 최근 5분 음량의 하위 20%를 배경 소음으로 잡고, 배경보다 6dB 이상 큰 창만 통과시킵니다.
 */
class NoiseGate(private val config: DetectorConfig = DetectorConfig.DEFAULT) {
    private val times = ArrayDeque<Long>()
    private val levels = ArrayDeque<Float>()

    data class Result(val backgroundDb: Float, val pass: Boolean)

    /** 배경을 아직 못 잡았으면 NaN */
    var backgroundDb: Float = Float.NaN
        private set

    fun evaluate(tMs: Long, db: Float): Result {
        while (times.isNotEmpty() && tMs - times.first() > config.gateHistoryMs) {
            times.removeFirst()
            levels.removeFirst()
        }
        val ready = levels.size >= config.gateMinHistory
        if (levels.isNotEmpty()) backgroundDb = percentile(levels, config.gatePercentile)
        val pass = ready && db >= backgroundDb + config.gateMarginDb
        times.addLast(tMs)
        levels.addLast(db)
        return Result(if (levels.size == 1) db else backgroundDb, pass)
    }

    fun reset() {
        times.clear()
        levels.clear()
        backgroundDb = Float.NaN
    }

    companion object {
        fun percentile(values: Collection<Float>, p: Double): Float {
            val sorted = values.sorted()
            val idx = ((sorted.size - 1) * p).toInt().coerceIn(0, sorted.size - 1)
            return sorted[idx]
        }
    }
}
