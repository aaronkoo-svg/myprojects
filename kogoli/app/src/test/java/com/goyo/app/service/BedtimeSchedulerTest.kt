package com.goyo.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BedtimeSchedulerTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val bed = LocalTime.of(23, 30)
    private val every = DayOfWeek.entries.toSet()
    private fun at(d: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone)
    private fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()

    @Test
    fun `매일이면 오늘 밤`() {
        assertEquals(at(4, 23, 30), BedtimeScheduler.nextBedtime(at(4, 20, 0), bed, every))
    }

    @Test
    fun `취침 시각이 지났으면 내일`() {
        assertEquals(at(5, 23, 30), BedtimeScheduler.nextBedtime(at(4, 23, 31), bed, every))
    }

    @Test
    fun `평일만이면 금요일 밤 다음은 일요일 밤`() {
        val days = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)
        assertEquals(at(6, 23, 30), BedtimeScheduler.nextBedtime(at(4, 23, 40), bed, days)) // 4일은 금요일
    }

    @Test
    fun `요일이 없으면 예약 안 함`() {
        assertNull(BedtimeScheduler.nextReminder(at(4, 20, 0), bed, emptySet(), 0))
    }

    @Test
    fun `알림은 취침 10분 전`() {
        val r = BedtimeScheduler.nextReminder(at(4, 20, 0), bed, every, 0)!!
        assertEquals(ms(at(4, 23, 20)), r.triggerAtMs)
    }

    @Test
    fun `10분 전을 지났는데 아직 안 보냈으면 바로`() {
        val r = BedtimeScheduler.nextReminder(at(4, 23, 25), bed, every, 0)!!
        assertEquals(ms(at(4, 23, 25)), r.triggerAtMs)
    }

    @Test
    fun `알림을 보낸 밤은 건너뛰고 내일로 - 같은 밤에 두 번 안 옴`() {
        // 23:20에 알림을 보낸 뒤 앱을 열거나 다시 예약해도
        val r = BedtimeScheduler.nextReminder(at(4, 23, 21), bed, every, ms(at(4, 23, 30)))!!
        assertEquals(at(5, 23, 30), r.bedAt)
        assertEquals(ms(at(5, 23, 20)), r.triggerAtMs)
    }

    @Test
    fun `울린 알람이 어느 밤 것인지`() {
        assertEquals(at(4, 23, 30), BedtimeScheduler.targetOfFire(at(4, 23, 20), bed, every))
        assertEquals(at(4, 23, 30), BedtimeScheduler.targetOfFire(at(4, 23, 55), bed, every)) // 25분 늦음
    }

    @Test
    fun `30분 넘게 늦게 울리면 보내지 않음 - 새벽에 깨우지 않게`() {
        assertNull(BedtimeScheduler.targetOfFire(at(5, 0, 5), bed, every))
        assertNull(BedtimeScheduler.targetOfFire(at(5, 3, 0), bed, every))
    }

    @Test
    fun `반복 요일이 아닌 밤에 울리면 보내지 않음`() {
        val weekdays = setOf(DayOfWeek.MONDAY)
        assertNull(BedtimeScheduler.targetOfFire(at(4, 23, 20), bed, weekdays))
    }

    /** 정확하지 않은 알람은 (예약 - 지금)의 75%까지 늦을 수 있음: 다가가기 알람은 가장 늦게 울어도 목표 전 */
    @Test
    fun approachNeverOvershootsTarget() {
        val target = ms(at(4, 23, 20))
        var now = ms(at(4, 12, 0))
        var hops = 0
        while (now < target) {
            val a = BedtimeScheduler.approachAt(now, target)
            val latest = a + ((a - now) * 0.75).toLong()
            if (a == target) {
                assertTrue("마지막은 2분 이내 지연", latest - target <= 90_000)
                break
            }
            assertTrue("가장 늦어도 목표 전", latest <= target)
            now = latest // 가장 나쁜 경우로 다음 회차
            hops++
        }
        assertTrue("하루에 몇 번 안 깨움: $hops", hops in 1..30)
    }

    @Test
    fun missedBedtimeAfterThirtyMinutes() {
        assertNull(BedtimeScheduler.missedBedtime(at(4, 23, 50), bed, every, 0))
        assertEquals(at(4, 23, 30), BedtimeScheduler.missedBedtime(at(5, 1, 0), bed, every, 0))
        assertNull(BedtimeScheduler.missedBedtime(at(5, 1, 0), bed, every, ms(at(4, 23, 30))))
    }
}
