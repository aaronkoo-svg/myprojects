package com.goyo.app.report

import com.goyo.detector.Intensity
import kotlin.math.roundToInt

/**
 * 점수 상수(PRD 6장). 바꾸면 PRD 6장도 같이 고치세요.
 */
object ScoreConfig {
    const val WEIGHT_LOW = 1
    const val WEIGHT_MID = 2
    const val WEIGHT_HIGH = 3
    /**
     * 점수 곡선의 기울기: 점수 = 100 × e^(−K × 가중 비율).
     * 예전 직선식(가중 비율 0.6에서 0점)은 코골이가 밤의 1/3쯤이면 0점이 돼 너무 가혹했음.
     * 72점 예시(가중 비율 0.169)는 그대로 나오게 K = 1.94
     */
    const val CURVE_K = 1.94
    /** 기준 분이 이보다 짧으면 점수 대신 "측정 시간이 짧아요" */
    const val MIN_BASE_MINUTES = 60.0
    /** 커버 그림: 80 이상 달, 50~79 구름, 49 이하 구름+번개(35·20 기준으로 1~3개) */
    const val MOON_FROM = 80
    const val CLOUD_FROM = 50
}

object Score {
    /**
     * 가중 분 = 약×1 + 중×2 + 강×3, 가중 비율 = 가중 분 ÷ 기준 분,
     * 점수 = round(100 × e^(−1.94 × 가중 비율)). 기준 분 60분 미만이면 null.
     * 코골이가 늘수록 점수가 완만하게 줄고 0점에는 거의 닿지 않음
     */
    fun compute(baseMinutes: Double, low: Int, mid: Int, high: Int): Int? {
        if (baseMinutes < ScoreConfig.MIN_BASE_MINUTES) return null
        val weighted = low * ScoreConfig.WEIGHT_LOW + mid * ScoreConfig.WEIGHT_MID + high * ScoreConfig.WEIGHT_HIGH
        val ratio = weighted / baseMinutes
        return (100 * kotlin.math.exp(-ScoreConfig.CURVE_K * ratio)).roundToInt()
    }
}

/** 리포트 계산 입력 */
data class EventIn(val id: Long, val startMs: Long, val endMs: Long, val intensity: Intensity, val peakDb: Float)

data class NightSummary(
    /** 점수 기준 구간 */
    val baseStartMs: Long,
    val baseEndMs: Long,
    /** 기준 분(끊긴 시간 제외) */
    val baseMinutes: Double,
    val interruptedMinutes: Double,
    val snoreMinutes: Int,
    val lowMinutes: Int,
    val midMinutes: Int,
    val highMinutes: Int,
    /** null이면 기준 시간이 짧음 */
    val score: Int?,
    val ratioPercent: Int,
    val loudestAt: Long?,
    val eventCount: Int,
) {
    val tooShort: Boolean get() = score == null
    val quiet: Boolean get() = eventCount == 0 && !tooShort
}

object NightCalc {

    /** 코골이 하나가 걸친 1분 칸들(측정 시작 기준). 측정 화면의 "코골이 ○분"도 같은 규칙으로 셈 */
    fun minuteSlots(baseStartMs: Long, startMs: Long, endMs: Long): LongRange {
        val first = (maxOf(startMs, baseStartMs) - baseStartMs) / 60_000
        val last = (endMs - 1 - baseStartMs) / 60_000
        return first..maxOf(first, last)
    }

    /**
     * 코골이 분: 코골이가 걸친 1분 칸 수. 칸마다 가장 센 강도로 셉니다.
     * 예: 437분 중 약 10·중 20·강 8분 → 72점
     */
    fun summarize(
        baseStartMs: Long,
        baseEndMs: Long,
        events: List<EventIn>,
        interruptions: List<Pair<Long, Long>>,
    ): NightSummary {
        val span = (baseEndMs - baseStartMs).coerceAtLeast(0)
        val interrupted = interruptions.sumOf { (s, e) ->
            (minOf(e, baseEndMs) - maxOf(s, baseStartMs)).coerceAtLeast(0)
        }
        val baseMinutes = (span - interrupted) / 60_000.0

        val inRange = events.filter { it.endMs > baseStartMs && it.startMs < baseEndMs }
        val perMinute = HashMap<Long, Intensity>()
        for (e in inRange) {
            for (m in minuteSlots(baseStartMs, e.startMs, minOf(e.endMs, baseEndMs))) {
                val prev = perMinute[m]
                if (prev == null || e.intensity > prev) perMinute[m] = e.intensity
            }
        }
        val low = perMinute.values.count { it == Intensity.LOW }
        val mid = perMinute.values.count { it == Intensity.MID }
        val high = perMinute.values.count { it == Intensity.HIGH }
        val snore = low + mid + high
        val score = Score.compute(baseMinutes, low, mid, high)
        return NightSummary(
            baseStartMs = baseStartMs,
            baseEndMs = baseEndMs,
            baseMinutes = baseMinutes,
            interruptedMinutes = interrupted / 60_000.0,
            snoreMinutes = snore,
            lowMinutes = low,
            midMinutes = mid,
            highMinutes = high,
            score = score,
            ratioPercent = if (baseMinutes > 0) (snore * 100 / baseMinutes).let { kotlin.math.round(it).toInt() } else 0,
            loudestAt = inRange.maxByOrNull { it.peakDb }?.startMs,
            eventCount = inRange.size,
        )
    }

    /**
     * 밤 전체 타임라인 막대. [bins]개 칸마다 가장 센 강도(없으면 null), 끊긴 칸 표시.
     */
    data class Bin(val startMs: Long, val endMs: Long, val intensity: Intensity?, val interrupted: Boolean, val peakDb: Float?)

    fun timeline(
        startMs: Long,
        endMs: Long,
        events: List<EventIn>,
        interruptions: List<Pair<Long, Long>>,
        bins: Int = 60,
    ): List<Bin> {
        if (endMs <= startMs || bins <= 0) return emptyList()
        val width = (endMs - startMs).toDouble() / bins
        return List(bins) { i ->
            val s = startMs + (i * width).toLong()
            val e = startMs + ((i + 1) * width).toLong()
            val hits = events.filter { it.endMs > s && it.startMs < e }
            val cut = interruptions.any { (a, b) -> b > s && a < e && (minOf(b, e) - maxOf(a, s)) >= (e - s) / 2 }
            Bin(s, e, hits.maxOfOrNull { it.intensity }, cut, hits.maxOfOrNull { it.peakDb })
        }
    }
}

/** 타임라인 막대의 강도별 불투명도(tokens.json snoreIntensityOpacity) */
fun SnoreOpacityFor(intensity: Intensity?): Float = when (intensity) {
    null -> 0.18f
    Intensity.LOW -> 0.45f
    Intensity.MID -> 0.70f
    Intensity.HIGH -> 1.0f
}
