package com.goyo.app.ui

import com.goyo.app.ui.home.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class EarlyStartTest {
    private val bed = LocalTime.of(23, 30)
    private val wake = LocalTime.of(7, 0)

    @Test
    fun minutesUntilBedtime() {
        assertEquals(30L, HomeViewModel.minutesUntilBed(LocalTime.of(23, 0), bed, wake))
        assertEquals(9 * 60 + 30L, HomeViewModel.minutesUntilBed(LocalTime.of(14, 0), bed, wake)) // 낮에 켜면 묻기
        assertEquals(0L, HomeViewModel.minutesUntilBed(LocalTime.of(1, 0), bed, wake)) // 측정 시간 안
        assertEquals(16 * 60 + 30L, HomeViewModel.minutesUntilBed(LocalTime.of(7, 0), bed, wake))
    }
}
