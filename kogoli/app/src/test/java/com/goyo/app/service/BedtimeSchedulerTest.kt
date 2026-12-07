package com.goyo.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BedtimeSchedulerTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val bed = LocalTime.of(23, 30)

    @Test
    fun `매일이면 오늘 밤`() {
        val now = ZonedDateTime.of(2026, 12, 4, 20, 0, 0, 0, zone) // 금
        assertEquals(ZonedDateTime.of(2026, 12, 4, 23, 30, 0, 0, zone), BedtimeScheduler.nextBedtime(now, bed, DayOfWeek.entries.toSet()))
    }

    @Test
    fun `취침 시각이 지났으면 내일`() {
        val now = ZonedDateTime.of(2026, 12, 4, 23, 31, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 12, 5, 23, 30, 0, 0, zone), BedtimeScheduler.nextBedtime(now, bed, DayOfWeek.entries.toSet()))
    }

    @Test
    fun `평일만이면 금요일 밤 다음은 일요일 밤`() {
        // 취침 시각 기준 요일: 일~목 밤(다음 날이 평일)
        val days = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)
        val now = ZonedDateTime.of(2026, 12, 4, 23, 40, 0, 0, zone) // 금
        assertEquals(ZonedDateTime.of(2026, 12, 6, 23, 30, 0, 0, zone), BedtimeScheduler.nextBedtime(now, bed, days))
    }

    @Test
    fun `요일이 없으면 예약 안 함`() {
        assertNull(BedtimeScheduler.nextBedtime(ZonedDateTime.now(zone), bed, emptySet()))
    }
}
