package com.goyo.app.audio

import kotlin.math.log10
import kotlin.math.sqrt

object AudioLevel {
    const val FLOOR_DB = -120f

    /** RMS 음량(dBFS). 무음이면 [FLOOR_DB] */
    fun rmsDbfs(samples: ShortArray, count: Int = samples.size): Float {
        if (count <= 0) return FLOOR_DB
        var sum = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sum += s * s
        }
        val rms = sqrt(sum / count) / 32768.0
        if (rms <= 0.0) return FLOOR_DB
        return maxOf(FLOOR_DB, (20 * log10(rms)).toFloat())
    }
}

/** 오디오 스레드에서 쌓고, 서비스 루프에서 1분 단위로 꺼내 보는 음량 통계 */
class LevelMeter {
    data class Stats(val count: Int, val avgDb: Float, val maxDb: Float)

    @Volatile var latestDb: Float? = null
        private set
    private var sum = 0.0
    private var count = 0
    private var max = AudioLevel.FLOOR_DB

    @Synchronized
    fun add(db: Float) {
        latestDb = db
        sum += db
        count++
        if (db > max) max = db
    }

    @Synchronized
    fun take(): Stats {
        val s = Stats(count, if (count == 0) AudioLevel.FLOOR_DB else (sum / count).toFloat(), max)
        sum = 0.0
        count = 0
        max = AudioLevel.FLOOR_DB
        return s
    }
}
