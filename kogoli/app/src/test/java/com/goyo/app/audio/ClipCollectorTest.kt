package com.goyo.app.audio

import com.goyo.detector.Intensity
import com.goyo.detector.SnoreEvent
import com.goyo.detector.WindowResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipCollectorTest {
    private val sr = 16_000

    private fun feed(ring: StreamRing, seconds: Int) {
        val chunk = ShortArray(sr / 10) { 100 }
        repeat(seconds * 10) { ring.write(chunk, chunk.size) }
    }

    private fun window(t: Long, speech: Boolean = false) =
        WindowResult(t, t + 975, -40f, -60f, true, 0f, if (speech) 0.9f else 0f, false, speech)

    private val event = SnoreEvent(10_000, 11_500, -30f, -60f, Intensity.HIGH, 0.9f, false)

    @Test
    fun `링버퍼에서 시각으로 구간을 꺼냄`() {
        val ring = StreamRing(15, sr)
        ring.reset(0)
        feed(ring, 20)
        assertEquals(20_000L, ring.latestMs())
        assertEquals(sr * 10, ring.extract(7_000, 17_000)!!.size)
        assertNull("15초보다 오래된 구간", ring.extract(1_000, 11_000))
    }

    @Test
    fun `확정되고 말소리가 없으면 클립을 내줌`() {
        val ring = StreamRing(15, sr)
        ring.reset(0)
        val c = ClipCollector(ring)
        feed(ring, 12)
        c.onCandidate(event)
        c.onConfirmed(event, eventId = 7)
        assertTrue(c.poll().ready.isEmpty()) // 아직 클립 끝(17초)까지 소리가 없음
        feed(ring, 6)
        c.onWindow(window(17_200))
        val ready = c.poll().ready
        assertEquals(1, ready.size)
        assertEquals(7L, ready[0].eventId)
        assertEquals(7_000L, ready[0].startMs)
    }

    @Test
    fun `클립 범위에 말소리가 있으면 버림`() {
        val ring = StreamRing(15, sr)
        ring.reset(0)
        val c = ClipCollector(ring)
        feed(ring, 12)
        c.onCandidate(event)
        c.onWindow(window(12_000, speech = true))
        feed(ring, 6)
        c.onConfirmed(event, 1)
        c.onWindow(window(17_200))
        val r = c.poll()
        assertTrue(r.ready.isEmpty())
        assertEquals(listOf(ClipCollector.Dropped(1, speech = true)), r.dropped)
    }

    @Test
    fun `늦게 확정돼도 미리 떠 둔 소리로 저장`() {
        val ring = StreamRing(15, sr)
        ring.reset(0)
        val c = ClipCollector(ring)
        feed(ring, 18)
        c.onCandidate(event)
        c.onWindow(window(17_500))
        c.poll() // 이때 소리를 떠 둠
        feed(ring, 20) // 링버퍼에서는 이미 지나감
        c.onConfirmed(event, 3)
        val ready = c.poll().ready
        assertNotNull(ready.singleOrNull())
    }
}
