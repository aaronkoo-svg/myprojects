package com.goyo.app.service

import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/** 하룻밤 측정 계획: 이 시각부터 측정하고, 이 시각에 끝냅니다. */
data class NightPlan(val bedAt: Instant, val wakeAt: Instant) {
    init {
        require(bedAt < wakeAt) { "bedAt must be before wakeAt" }
    }
}

object NightPlanner {

    /**
     * 지금 시각과 취침·기상 시간으로 오늘 밤 계획을 만듭니다.
     * 기상 시각은 지금 이후 가장 가까운 시각, 취침 시각은 그 바로 앞의 시각입니다.
     * 이미 취침 시각이 지났으면 bedAt은 과거이고, 서비스는 바로 측정을 시작합니다.
     */
    fun plan(now: ZonedDateTime, bed: LocalTime, wake: LocalTime): NightPlan {
        require(bed != wake) { "bed and wake must differ" }
        val zone = now.zone
        var wakeDate = now.toLocalDate()
        var wakeAt = wakeDate.atTime(wake).atZone(zone)
        if (!wakeAt.isAfter(now)) {
            wakeDate = wakeDate.plusDays(1)
            wakeAt = wakeDate.atTime(wake).atZone(zone)
        }
        val bedDate = if (bed < wake) wakeDate else wakeDate.minusDays(1)
        val bedAt = bedDate.atTime(bed).atZone(zone)
        return NightPlan(bedAt.toInstant(), wakeAt.toInstant())
    }

    /** 측정 시간(취침~기상) 안에 멈췄을 때만 "다시 시작" 알림을 보냅니다. 낮 시험·취침 전 대기에서 끈 건 알리지 않음 */
    fun offerRestartAfterStop(plan: NightPlan, nowMs: Long): Boolean =
        nowMs >= plan.bedAt.toEpochMilli() && nowMs < plan.wakeAt.toEpochMilli()

    fun phaseAt(plan: NightPlan, nowMs: Long): MeasurePhase = when {
        nowMs < plan.bedAt.toEpochMilli() -> MeasurePhase.STANDBY
        nowMs < plan.wakeAt.toEpochMilli() -> MeasurePhase.MEASURING
        else -> MeasurePhase.FINISHED
    }
}
