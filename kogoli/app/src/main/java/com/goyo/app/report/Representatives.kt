package com.goyo.app.report

/**
 * 대표 소리(큰 소리 순). "가장 큰 소리"와 같은 기준(최대 음량 peakDb)으로 고르므로
 * 가장 큰 소리가 항상 1위입니다. 같은 1분 안에서는 가장 큰 것 하나만(클립도 1분에 하나라서).
 * 클립이 없는 코골이도 순위에 넣고, 화면에서 왜 소리가 없는지 보여 줍니다.
 */
object Representatives {
    data class Item(val eventId: Long, val startMs: Long, val peakDb: Float)

    fun pick(events: List<Item>, count: Int = 3): List<Item> =
        events.groupBy { it.startMs / 60_000 }
            .map { (_, inMinute) -> inMinute.maxBy { it.peakDb } }
            .sortedByDescending { it.peakDb }
            .take(count)
}
