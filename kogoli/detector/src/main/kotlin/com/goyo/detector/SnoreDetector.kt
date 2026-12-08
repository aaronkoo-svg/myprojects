package com.goyo.detector

/**
 * 창 결과를 받아 코골이 후보를 병합하고, 반복 패턴으로 확정합니다.
 * - 후보: Snoring ≥ 0.3인 연속 창을 1회로 병합
 * - 구간 밖: 30초 안에 후보 3회 이상이면 구간 시작, 그 3회를 확정
 * - 구간 안: 후보마다 바로 확정
 * - 60초 동안 후보가 없으면 구간 끝
 */
class SnoreDetector(private val config: DetectorConfig = DetectorConfig.DEFAULT) {

    private class Building(
        val start: Long,
        var end: Long,
        var peakDb: Float,
        var backgroundAtPeak: Float,
        var maxSnore: Float,
        var speech: Boolean,
    )

    private var current: Building? = null
    private val pending = ArrayDeque<SnoreEvent>()
    private var lastEventEnd: Long = 0

    var inSection: Boolean = false
        private set
    var confirmedCount: Int = 0
        private set

    fun onWindow(w: WindowResult): List<DetectorOutput> {
        val out = mutableListOf<DetectorOutput>()
        if (w.isSnore) {
            val b = current
            if (b == null) {
                current = Building(w.startMs, w.endMs, w.db, w.backgroundDb, w.snoring, w.isSpeech)
            } else {
                b.end = w.endMs
                if (w.db > b.peakDb) {
                    b.peakDb = w.db
                    b.backgroundAtPeak = w.backgroundDb
                }
                if (w.snoring > b.maxSnore) b.maxSnore = w.snoring
                b.speech = b.speech || w.isSpeech
            }
        } else {
            finishCandidate(out)
        }
        if (inSection && current == null && w.startMs - lastEventEnd > config.sectionEndQuietMs) {
            inSection = false
            out += DetectorOutput.SectionEnded(lastEventEnd)
        }
        return out
    }

    /** 밤이 끝날 때 */
    fun flush(): List<DetectorOutput> {
        val out = mutableListOf<DetectorOutput>()
        finishCandidate(out)
        if (inSection) {
            inSection = false
            out += DetectorOutput.SectionEnded(lastEventEnd)
        }
        pending.clear()
        return out
    }

    /** 측정을 새로 시작할 때(대기 → 측정). 구간·후보·횟수를 모두 비웁니다. */
    fun clear() {
        current = null
        pending.clear()
        inSection = false
        confirmedCount = 0
        lastEventEnd = 0
    }

    /** 녹음이 끊겼다 다시 시작될 때. 걸쳐 있던 후보는 버립니다. */
    fun resetCandidates() {
        current = null
        pending.clear()
    }

    private fun finishCandidate(out: MutableList<DetectorOutput>) {
        val b = current ?: return
        current = null
        // 너무 짧은 소리(창 하나)는 코골이로 세지 않음
        if (b.end - b.start < config.minSnoreMs) return
        val event = SnoreEvent(
            startMs = b.start,
            endMs = b.end,
            peakDb = b.peakDb,
            backgroundDb = b.backgroundAtPeak,
            intensity = intensityFor(b.peakDb - b.backgroundAtPeak, config),
            maxSnoreScore = b.maxSnore,
            speechInside = b.speech,
        )
        out += DetectorOutput.CandidateFinished(event)
        if (inSection) {
            confirm(event, out)
            return
        }
        pending.addLast(event)
        while (pending.isNotEmpty() && event.startMs - pending.first().startMs > config.triggerWindowMs) {
            pending.removeFirst()
        }
        if (pending.size >= config.triggerCount) {
            inSection = true
            out += DetectorOutput.SectionStarted(pending.first().startMs)
            pending.forEach { confirm(it, out) }
            pending.clear()
        }
    }

    private fun confirm(event: SnoreEvent, out: MutableList<DetectorOutput>) {
        confirmedCount++
        lastEventEnd = maxOf(lastEventEnd, event.endMs)
        out += DetectorOutput.SnoreConfirmed(event)
    }
}
