package com.goyo.app.service

/** 끊긴 구간. 시각은 호출하는 쪽이 넘긴 단조 시계(ms) 기준입니다. */
data class Gap(val start: Long, val end: Long)

/**
 * 소리가 들어온 시각을 받아 끊긴 구간을 찾습니다.
 * 마지막 소리에서 [thresholdMs]가 지나도 다음 소리가 없으면 끊김이 시작된 것으로 보고,
 * 끊김 시작은 마지막 소리 시각으로 잡습니다. Android 의존성이 없어 단위 테스트합니다.
 */
class GapTracker(private val thresholdMs: Long = NightConfig.GAP_THRESHOLD_MS) {
    private var lastAudioAt: Long? = null
    private var openStart: Long? = null

    val isOpen: Boolean get() = openStart != null

    /** 녹음을 시작한 시각. 첫 소리가 안 들어와도 여기서부터 잽니다. */
    fun begin(atMs: Long) {
        lastAudioAt = atMs
        openStart = null
    }

    /** 소리가 들어왔을 때. 열려 있던 끊김이 있으면 닫아서 돌려줍니다. */
    fun onAudio(atMs: Long): Gap? {
        lastAudioAt = atMs
        val start = openStart ?: return null
        openStart = null
        return Gap(start, atMs)
    }

    /** 주기적으로 호출. 끊김이 새로 열리면 그 시작 시각을 돌려줍니다. */
    fun onTick(atMs: Long): Long? {
        val last = lastAudioAt ?: return null
        if (openStart == null && atMs - last > thresholdMs) {
            openStart = last
            return last
        }
        return null
    }

    /** 측정을 끝낼 때. 열려 있던 끊김을 지금 시각으로 닫습니다. */
    fun close(atMs: Long): Gap? {
        val start = openStart ?: return null
        openStart = null
        return Gap(start, atMs)
    }
}

/** 새 끊김이 직전 끊김과 가까우면 하나로 합칠지 */
fun shouldMergeGap(previousEnd: Long?, newStart: Long, mergeMs: Long = NightConfig.GAP_MERGE_MS): Boolean =
    previousEnd != null && newStart - previousEnd < mergeMs
