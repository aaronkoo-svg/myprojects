package com.goyo.app.audio

/** 최근 [capacity]개 샘플만 메모리에 담아 두는 버퍼. 파일로 저장하지 않습니다. */
class RingBuffer(val capacity: Int) {
    private val data = ShortArray(capacity)
    private var writePos = 0
    private var filled = 0

    @Synchronized
    fun write(src: ShortArray, count: Int = src.size) {
        var offset = 0
        var remaining = count
        if (remaining > capacity) {
            offset = remaining - capacity
            remaining = capacity
        }
        while (remaining > 0) {
            val n = minOf(remaining, capacity - writePos)
            System.arraycopy(src, offset, data, writePos, n)
            writePos = (writePos + n) % capacity
            offset += n
            remaining -= n
        }
        filled = minOf(capacity, filled + count)
    }

    /** 오래된 것부터 차례대로 복사해 돌려줍니다. */
    @Synchronized
    fun snapshot(): ShortArray {
        val out = ShortArray(filled)
        val start = (writePos - filled + capacity) % capacity
        val first = minOf(filled, capacity - start)
        System.arraycopy(data, start, out, 0, first)
        System.arraycopy(data, 0, out, first, filled - first)
        return out
    }

    @Synchronized
    fun size(): Int = filled

    @Synchronized
    fun clear() {
        writePos = 0
        filled = 0
    }
}
