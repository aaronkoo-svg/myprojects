package com.goyo.app.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formats {
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm", Locale.KOREA)
    private val dateKo = DateTimeFormatter.ofPattern("M월 d일 E요일", Locale.KOREA)
    private val stamp = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.KOREA)
    private val fileStamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.KOREA)

    fun clock(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        hhmm.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** 시간 범위는 물결표, 공백 없음: 23:30~07:00 */
    fun range(startMs: Long, endMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "${clock(startMs, zone)}~${clock(endMs, zone)}"

    fun date(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dateKo.format(Instant.ofEpochMilli(epochMs).atZone(zone))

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
