package com.goyo.app.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioLevelTest {
    @Test
    fun `무음은 바닥값`() {
        assertEquals(AudioLevel.FLOOR_DB, AudioLevel.rmsDbfs(ShortArray(1600)), 0f)
    }

    @Test
    fun `최대 진폭 사각파는 0dBFS 근처`() {
        val s = ShortArray(1600) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        assertEquals(0f, AudioLevel.rmsDbfs(s), 0.01f)
    }

    @Test
    fun `진폭 절반이면 약 -6dB`() {
        val s = ShortArray(1600) { if (it % 2 == 0) 16384 else -16384 }
        assertEquals(-6.02f, AudioLevel.rmsDbfs(s), 0.05f)
    }
}
