package com.goyo.app.ui

import android.content.Context
import com.goyo.app.R
import com.goyo.app.data.MeasureMode
import com.goyo.app.util.Formats
import com.goyo.detector.Intensity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** 화면 문구 도우미. 문구는 res/values(한국어)·values-en(영어) */
object Labels {
    fun modeShort(c: Context, mode: MeasureMode) = c.getString(
        when (mode) {
            MeasureMode.SCHEDULED -> R.string.mode_scheduled
            MeasureMode.ON_SNORE -> R.string.mode_on_snore
        },
    )

    fun repeat(c: Context, days: Set<DayOfWeek>): String = when {
        days.size == 7 -> c.getString(R.string.repeat_every_day)
        days.isEmpty() -> c.getString(R.string.repeat_none)
        days == setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY) -> c.getString(R.string.repeat_weekdays)
        days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> c.getString(R.string.repeat_weekend)
        else -> DayOfWeek.entries.filter { it in days }.joinToString("·") { dayShort(it) }
    }

    fun dayShort(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.getDefault())

    fun sensitivity(c: Context, s: com.goyo.detector.Sensitivity) = c.getString(
        when (s) {
            com.goyo.detector.Sensitivity.HIGH -> R.string.sensitivity_high
            com.goyo.detector.Sensitivity.NORMAL -> R.string.sensitivity_normal
            com.goyo.detector.Sensitivity.LOW -> R.string.sensitivity_low
        },
    )

    fun intensity(c: Context, i: Intensity) = c.getString(
        when (i) {
            Intensity.LOW -> R.string.intensity_low
            Intensity.MID -> R.string.intensity_mid
            Intensity.HIGH -> R.string.intensity_high
        },
    )

    /** 12월 4일 목요일 / Thursday, Dec 4 */
    fun dateLong(d: LocalDate): String =
        if (Formats.korean) "${d.monthValue}월 ${d.dayOfMonth}일 ${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)}"
        else DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()).format(d)

    /** 12월 4일 / Dec 4 */
    fun dateShort(d: LocalDate): String =
        if (Formats.korean) "${d.monthValue}월 ${d.dayOfMonth}일"
        else DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()).format(d)

    /** 목요일 / Thursday */
    fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())

    /** 6:50 */
    fun hoursMinutes(minutes: Double): String {
        val m = minutes.toLong().coerceAtLeast(0)
        return "%d:%02d".format(m / 60, m % 60)
    }

    /** 6시간 50분 / 6 h 50 min */
    fun hoursMinutesText(c: Context, minutes: Double): String {
        val m = minutes.toLong().coerceAtLeast(0)
        return if (m >= 60) c.resources.getQuantityString(R.plurals.hours_minutes, (m / 60).toInt(), (m / 60).toInt(), (m % 60).toInt())
        else c.resources.getQuantityString(R.plurals.minutes_only, m.toInt(), m.toInt())
    }

    /** 10초 / 1:20 */
    fun clipLengthText(c: Context, ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0).toInt()
        return if (s < 60) c.resources.getQuantityString(R.plurals.seconds_count, s, s) else clipLength(ms)
    }

    /** 0:10 */
    fun clipLength(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    /** 리포트 태그 기본값(기록에는 고른 그 언어의 글자로 저장) */
    fun defaultTags(c: Context) = listOf(R.string.tag_drank, R.string.tag_tired, R.string.tag_stuffy, R.string.tag_side, R.string.tag_late).map(c::getString)
}
