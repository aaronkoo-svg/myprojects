package com.goyo.app.audio

import com.goyo.detector.DetectorConfig
import com.goyo.detector.SnoreEvent
import com.goyo.detector.WindowResult
import com.goyo.detector.clipRange

/**
 * 코골이 후보마다 클립 범위(시작 3초 전부터 10초)의 소리를 메모리에 떠 두었다가,
 * 확정되면 저장할 것으로 넘깁니다. 확정되지 않거나 말소리가 섞이면 버립니다.
 * 저장은 1분 칸마다 가장 큰 소리 하나만 합니다(밤 전체를 저장하지 않음).
 * 오디오 시각은 [StreamRing]의 기준 시각을 씁니다. 서비스 작업 스레드에서만 호출합니다.
 */
class ClipCollector(
    private val ring: StreamRing,
    private val config: DetectorConfig = DetectorConfig.DEFAULT,
) {
    class Pending(val event: SnoreEvent, val range: LongRange) {
        var pcm: ShortArray? = null
        var confirmed = false
        var eventId: Long = 0
    }

    /** 저장할 준비가 된 클립 */
    data class Ready(val event: SnoreEvent, val eventId: Long, val startMs: Long, val pcm: ShortArray)

    /** 확정됐지만 클립을 만들지 못한 코골이. [speech]면 말소리가 섞여서, 아니면 소리를 놓쳐서 */
    data class Dropped(val eventId: Long, val speech: Boolean)

    class PollResult(val ready: List<Ready>, val dropped: List<Dropped>)

    private val pending = ArrayList<Pending>()
    /** 최근 말소리 창(1분) */
    private val speechWindows = ArrayDeque<LongRange>()
    private var lastWindowEnd = 0L

    fun onWindow(w: WindowResult) {
        lastWindowEnd = w.endMs
        if (w.isSpeech) speechWindows.addLast(w.startMs..w.endMs)
        while (speechWindows.isNotEmpty() && speechWindows.first().last < w.endMs - 60_000) speechWindows.removeFirst()
    }

    fun onCandidate(event: SnoreEvent) {
        if (pending.any { it.event.startMs == event.startMs }) return
        pending += Pending(event, event.clipRange(config))
    }

    fun onConfirmed(event: SnoreEvent, eventId: Long) {
        val p = pending.firstOrNull { it.event.startMs == event.startMs } ?: Pending(event, event.clipRange(config)).also { pending += it }
        p.confirmed = true
        p.eventId = eventId
    }

    /** 오디오가 들어올 때마다. 저장할 클립과 만들지 못한 클립을 돌려줍니다. */
    fun poll(): PollResult {
        val latest = ring.latestMs()
        val ready = mutableListOf<Ready>()
        val dropped = mutableListOf<Dropped>()
        val it = pending.iterator()
        while (it.hasNext()) {
            val p = it.next()
            if (p.pcm == null && p.range.last < latest) {
                p.pcm = ring.extract(p.range.first, p.range.last + 1)
                if (p.pcm == null) {
                    it.remove() // 링버퍼에서 이미 지나감
                    if (p.confirmed) dropped += Dropped(p.eventId, speech = false)
                    continue
                }
            }
            val hasPcm = p.pcm != null
            if (p.confirmed && hasPcm && lastWindowEnd >= p.range.last) {
                it.remove()
                if (speechWindows.none { s -> s.first <= p.range.last && s.last >= p.range.first } && !p.event.speechInside) {
                    ready += Ready(p.event, p.eventId, p.range.first, p.pcm!!)
                } else {
                    dropped += Dropped(p.eventId, speech = true)
                }
            } else if (!p.confirmed && latest - p.event.endMs > config.triggerWindowMs + config.clipLengthMs) {
                it.remove() // 확정되지 않음
            }
        }
        return PollResult(ready, dropped)
    }

    fun clear() = pending.clear()
}

/** 시각을 아는 링버퍼. 샘플 수로 시각을 계산하고, 끊기면 [reset]합니다. */
class StreamRing(seconds: Int, private val sampleRate: Int) {
    private val ring = RingBuffer(sampleRate * seconds)
    private var anchorMs = 0L
    private var samples = 0L

    fun reset(atMs: Long) {
        anchorMs = atMs
        samples = 0
        ring.clear()
    }

    fun write(buf: ShortArray, count: Int) {
        ring.write(buf, count)
        samples += count
    }

    fun latestMs(): Long = anchorMs + samples * 1000 / sampleRate

    /** [fromMs, toMs) 구간. 링버퍼에 다 없으면 null */
    fun extract(fromMs: Long, toMs: Long): ShortArray? {
        val latest = latestMs()
        val snap = ring.snapshot()
        val firstMs = latest - snap.size * 1000L / sampleRate
        if (fromMs < firstMs || toMs > latest) return null
        val from = ((fromMs - firstMs) * sampleRate / 1000).toInt().coerceIn(0, snap.size)
        val to = ((toMs - firstMs) * sampleRate / 1000).toInt().coerceIn(from, snap.size)
        return snap.copyOfRange(from, to)
    }
}
