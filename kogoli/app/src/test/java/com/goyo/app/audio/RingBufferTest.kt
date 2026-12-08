package com.goyo.app.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class RingBufferTest {
    private fun shorts(vararg v: Int) = ShortArray(v.size) { v[it].toShort() }

    @Test
    fun `채우기 전에는 들어온 만큼만`() {
        val r = RingBuffer(5)
        r.write(shorts(1, 2, 3))
        assertArrayEquals(shorts(1, 2, 3), r.snapshot())
    }

    @Test
    fun `넘치면 오래된 것부터 버리고 순서 유지`() {
        val r = RingBuffer(5)
        r.write(shorts(1, 2, 3))
        r.write(shorts(4, 5, 6, 7))
        assertArrayEquals(shorts(3, 4, 5, 6, 7), r.snapshot())
        assertEquals(5, r.size())
    }

    @Test
    fun `용량보다 큰 덩어리는 끝부분만`() {
        val r = RingBuffer(3)
        r.write(shorts(1, 2, 3, 4, 5, 6, 7), 7)
        assertArrayEquals(shorts(5, 6, 7), r.snapshot())
    }

    @Test
    fun `count만큼만 씀`() {
        val r = RingBuffer(4)
        r.write(shorts(9, 8, 7, 6), 2)
        assertArrayEquals(shorts(9, 8), r.snapshot())
    }

    @Test
    fun `15초 버퍼 크기`() {
        assertEquals(240_000, RingBuffer(16_000 * 15).capacity)
    }
}
