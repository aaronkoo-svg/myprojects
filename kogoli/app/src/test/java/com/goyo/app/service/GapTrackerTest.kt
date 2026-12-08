package com.goyo.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GapTrackerTest {

    @Test
    fun `소리가 계속 들어오면 끊김 없음`() {
        val t = GapTracker(thresholdMs = 5_000)
        t.begin(0)
        for (ms in 100L..60_000L step 100) {
            assertNull(t.onAudio(ms))
            assertNull(t.onTick(ms))
        }
        assertFalse(t.isOpen)
    }

    @Test
    fun `5초 넘게 소리가 없으면 마지막 소리 시각부터 끊김`() {
        val t = GapTracker(thresholdMs = 5_000)
        t.begin(0)
        t.onAudio(1_000)
        assertNull(t.onTick(6_000)) // 정확히 5초는 아직
        assertEquals(1_000L, t.onTick(6_001))
        assertTrue(t.isOpen)
        assertNull(t.onTick(7_000)) // 이미 열려 있으면 다시 알리지 않음
        assertEquals(Gap(1_000, 40_000), t.onAudio(40_000))
        assertFalse(t.isOpen)
    }

    @Test
    fun `녹음 시작 뒤 첫 소리가 안 오면 시작 시각부터 끊김`() {
        val t = GapTracker(thresholdMs = 5_000)
        t.begin(10_000)
        assertEquals(10_000L, t.onTick(15_500))
    }

    @Test
    fun `끝낼 때 열린 끊김을 닫음`() {
        val t = GapTracker(thresholdMs = 5_000)
        t.begin(0)
        t.onTick(10_000)
        assertEquals(Gap(0, 20_000), t.close(20_000))
        assertNull(t.close(21_000))
    }

    @Test
    fun `직전 끊김과 1분 안이면 합침`() {
        assertTrue(shouldMergeGap(previousEnd = 100_000, newStart = 150_000, mergeMs = 60_000))
        assertFalse(shouldMergeGap(previousEnd = 100_000, newStart = 160_000, mergeMs = 60_000))
        assertFalse(shouldMergeGap(previousEnd = null, newStart = 1, mergeMs = 60_000))
    }
}
