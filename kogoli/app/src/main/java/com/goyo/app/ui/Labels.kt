package com.goyo.app.ui

import com.goyo.app.data.MeasureMode
import com.goyo.detector.Intensity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** 화면 문구 도우미 */
object Labels {
    fun modeShort(mode: MeasureMode) = when (mode) {
        MeasureMode.SCHEDULED -> "정한 시간부터"
        MeasureMode.ON_SNORE -> "코골이가 들리면"
    }

    fun repeat(days: Set<DayOfWeek>): String = when {
        days.size == 7 -> "매일"
        days.isEmpty() -> "알림 없음"
        days == setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY) -> "월~금"
        days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "주말"
        else -> DayOfWeek.entries.filter { it in days }.joinToString("·") { dayShort(it) }
    }

    fun dayShort(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.KOREAN)

    fun sensitivity(s: com.goyo.detector.Sensitivity) = when (s) {
        com.goyo.detector.Sensitivity.HIGH -> "민감하게"
        com.goyo.detector.Sensitivity.NORMAL -> "보통"
        com.goyo.detector.Sensitivity.LOW -> "엄격하게"
    }

    fun intensity(i: Intensity) = when (i) {
        Intensity.LOW -> "약"
        Intensity.MID -> "중"
        Intensity.HIGH -> "강"
    }

    /** 12월 4일 목요일 */
    fun dateLong(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일 ${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)}"

    /** 12월 4일 */
    fun dateShort(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일"

    /** 목요일 */
    fun weekday(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)

    /** 6:50 */
    fun hoursMinutes(minutes: Double): String {
        val m = minutes.toLong().coerceAtLeast(0)
        return "%d:%02d".format(m / 60, m % 60)
    }

    /** 6시간 50분 */
    fun hoursMinutesKo(minutes: Double): String {
        val m = minutes.toLong().coerceAtLeast(0)
        return if (m >= 60) "${m / 60}시간 ${m % 60}분" else "${m}분"
    }

    /** 0:10 */
    fun clipLength(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    val DEFAULT_TAGS = listOf("술 마심", "피곤함", "코막힘", "옆으로 잠", "늦게 잠")
}
