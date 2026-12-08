package com.goyo.app.service

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightPlannerTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val bed = LocalTime.of(23, 30)
    private val wake = LocalTime.of(7, 0)

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, zone: ZoneId = seoul) =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone)

    @Test
    fun `저녁 취침 전이면 오늘 밤 23시30분부터 내일 7시까지 대기`() {
        val now = at(2026, 12, 4, 22, 58)
        val plan = NightPlanner.plan(now, bed, wake)
        assertEquals(at(2026, 12, 4, 23, 30).toInstant(), plan.bedAt)
        assertEquals(at(2026, 12, 5, 7, 0).toInstant(), plan.wakeAt)
        assertEquals(MeasurePhase.STANDBY, NightPlanner.phaseAt(plan, now.toInstant().toEpochMilli()))
    }

    @Test
    fun `자정 넘어 켜면 바로 측정하고 오늘 7시에 끝남`() {
        val now = at(2026, 12, 5, 0, 47)
        val plan = NightPlanner.plan(now, bed, wake)
        assertEquals(at(2026, 12, 4, 23, 30).toInstant(), plan.bedAt)
        assertEquals(at(2026, 12, 5, 7, 0).toInstant(), plan.wakeAt)
        assertEquals(MeasurePhase.MEASURING, NightPlanner.phaseAt(plan, now.toInstant().toEpochMilli()))
    }

    @Test
    fun `기상 시각이 지난 아침에 켜면 다음 밤 계획`() {
        val now = at(2026, 12, 5, 8, 0)
        val plan = NightPlanner.plan(now, bed, wake)
        assertEquals(at(2026, 12, 5, 23, 30).toInstant(), plan.bedAt)
        assertEquals(at(2026, 12, 6, 7, 0).toInstant(), plan.wakeAt)
    }

    @Test
    fun `기상 시각 정각에 켜면 다음 밤`() {
        val now = at(2026, 12, 5, 7, 0)
        val plan = NightPlanner.plan(now, bed, wake)
        assertEquals(at(2026, 12, 6, 7, 0).toInstant(), plan.wakeAt)
    }

    @Test
    fun `자정 넘어 자는 사람 01시~09시`() {
        val now = at(2026, 12, 4, 23, 0)
        val plan = NightPlanner.plan(now, LocalTime.of(1, 0), LocalTime.of(9, 0))
        assertEquals(at(2026, 12, 5, 1, 0).toInstant(), plan.bedAt)
        assertEquals(at(2026, 12, 5, 9, 0).toInstant(), plan.wakeAt)
        assertEquals(MeasurePhase.STANDBY, NightPlanner.phaseAt(plan, now.toInstant().toEpochMilli()))
    }

    @Test
    fun `기상 시각이 지나면 FINISHED`() {
        val plan = NightPlanner.plan(at(2026, 12, 4, 22, 0), bed, wake)
        assertEquals(MeasurePhase.FINISHED, NightPlanner.phaseAt(plan, at(2026, 12, 5, 7, 0).toInstant().toEpochMilli()))
    }

    @Test
    fun `서머타임 지역에서도 벽시계 기준 시각을 지킴`() {
        // 미국 동부: 2026-03-08 02:00에 시계가 03:00으로 넘어감. 그 밤은 6.5시간
        val ny = ZoneId.of("America/New_York")
        val plan = NightPlanner.plan(at(2026, 3, 7, 22, 0, ny), bed, wake)
        assertEquals(at(2026, 3, 7, 23, 30, ny).toInstant(), plan.bedAt)
        assertEquals(at(2026, 3, 8, 7, 0, ny).toInstant(), plan.wakeAt)
        assertEquals(6.5 * 3600_000, (plan.wakeAt.toEpochMilli() - plan.bedAt.toEpochMilli()).toDouble(), 0.0)
    }

    @Test
    fun restartNotificationOnlyInsideMeasuringTime() {
        val plan = NightPlanner.plan(at(2026, 12, 4, 22, 0), bed, wake) // 23:30~07:00
        fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()
        assertEquals(false, NightPlanner.offerRestartAfterStop(plan, ms(at(2026, 12, 4, 22, 40)))) // 취침 전 대기 중
        assertEquals(true, NightPlanner.offerRestartAfterStop(plan, ms(at(2026, 12, 5, 2, 0)))) // 한밤
        assertEquals(false, NightPlanner.offerRestartAfterStop(plan, ms(at(2026, 12, 5, 7, 0)))) // 기상 시각
    }
}
