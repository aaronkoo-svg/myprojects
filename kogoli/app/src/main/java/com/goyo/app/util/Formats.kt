package com.goyo.app.util

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 시각·날짜 형식. 한국어는 시안대로 24시간제(23:30~07:00).
 * 다른 언어는 폰의 12/24시간 설정을 따름([use24h], MainActivity가 채움): 11:30 PM–7:00 AM
 */
object Formats {
    /** 폰이 24시간제인지(한국어가 아닐 때만 씀) */
    @Volatile var use24h: Boolean = true

    val korean: Boolean get() = Locale.getDefault().language == "ko"
    private val twentyFour: Boolean get() = korean || use24h

    /** 12시간제(AM/PM)로 보이는지: 글자가 길어지니 큰 글씨를 줄일 때 씀 */
    val twelveHour: Boolean get() = !twentyFour

    private val hhmm = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val stamp = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT)
    private val fileStamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.ROOT)

    private fun twelve() = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun clock(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        clock(Instant.ofEpochMilli(epochMs).atZone(zone).toLocalTime())

    fun clock(t: LocalTime): String = if (twentyFour) hhmm.format(t) else twelve().format(t)

    /** 큰 시계(측정 화면): 12시간제면 AM/PM 없이 3:58 */
    fun clockBig(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalTime()
        return if (twentyFour) hhmm.format(t) else DateTimeFormatter.ofPattern("h:mm", Locale.US).format(t)
    }

    /** 큰 시계 옆 초: 07 */
    fun seconds(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "%02d".format(Instant.ofEpochMilli(epochMs).atZone(zone).second)

    /** 시간 범위. 한국어는 물결표·공백 없음(23:30~07:00), 영어는 en dash */
    fun range(startMs: Long, endMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "${clock(startMs, zone)}${if (korean) "~" else "–"}${clock(endMs, zone)}"

    fun range(start: LocalTime, end: LocalTime): String = "${clock(start)}${if (korean) "~" else "–"}${clock(end)}"

    fun stamp(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        stamp.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    fun fileStamp(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        fileStamp.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** 경과 시간: 1:12 (시:분) */
    fun elapsed(ms: Long): String {
        val totalMin = (ms.coerceAtLeast(0) / 60_000)
        return "%d:%02d".format(totalMin / 60, totalMin % 60)
    }
}
