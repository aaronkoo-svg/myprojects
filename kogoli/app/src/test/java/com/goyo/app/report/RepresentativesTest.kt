package com.goyo.app.report

import org.junit.Assert.assertEquals
import org.junit.Test

class RepresentativesTest {
    private val min = 60_000L

    @Test
    fun loudestIsAlwaysFirst() {
        // 예전에는 강도(배경 대비)를 먼저 봐서, 시끄러운 배경 속 가장 큰 소리가 빠질 수 있었음
        val events = listOf(
            Representatives.Item(1, 10 * min, -40f),
            Representatives.Item(2, 20 * min, -25f), // 가장 큼
            Representatives.Item(3, 30 * min, -35f),
            Representatives.Item(4, 40 * min, -45f),
        )
        assertEquals(listOf(2L, 3L, 1L), Representatives.pick(events).map { it.eventId })
    }

    @Test
    fun oneLoudestPerMinute() {
        val events = listOf(
            Representatives.Item(1, 10 * min, -30f),
            Representatives.Item(2, 10 * min + 5_000, -28f),
            Representatives.Item(3, 10 * min + 9_000, -29f),
            Representatives.Item(4, 50 * min, -40f),
        )
        assertEquals(listOf(2L, 4L), Representatives.pick(events).map { it.eventId })
    }
}
