package com.goyo.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.goyo.app.data.Settings
import com.goyo.app.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * 취침 알림 예약. 취침 10분 전에 울리도록 AlarmManager.setAndAllowWhileIdle을 씁니다.
 * - 정확한 알람 권한은 쓰지 않습니다(몇 분 늦을 수 있음).
 * - setWindow와 달리 폰이 깊은 절전(Doze)이어도 울립니다.
 * - 한 밤에 알림은 한 번: 보낸 취침 시각을 저장해 두고 다시 예약할 때 건너뜁니다.
 * - 30분 넘게 늦게 울리면(깊은 절전 등) 알림을 보내지 않습니다. 새벽에 깨우지 않게.
 */
object BedtimeScheduler {
    const val LEAD_MS = 10 * 60_000L
    const val MAX_LATE_MS = 30 * 60_000L
    private const val ACTION_BEDTIME = "com.goyo.app.action.BEDTIME"

    data class Reminder(val bedAt: ZonedDateTime, val triggerAtMs: Long)

    /** 다음 취침 시각(반복 요일 안에서, [now] 이후). 없으면 null */
    fun nextBedtime(now: ZonedDateTime, bed: LocalTime, days: Set<DayOfWeek>): ZonedDateTime? {
        if (days.isEmpty()) return null
        for (i in 0..7) {
            val date = now.toLocalDate().plusDays(i.toLong())
            if (date.dayOfWeek !in days) continue
            val at = date.atTime(bed).atZone(now.zone)
            if (at.isAfter(now)) return at
        }
        return null
    }

    /** 다음에 보낼 알림. 이미 알림을 보낸 취침 시각([notifiedBedAtMs])은 건너뜁니다. */
    fun nextReminder(now: ZonedDateTime, bed: LocalTime, days: Set<DayOfWeek>, notifiedBedAtMs: Long): Reminder? {
        var ref = now
        repeat(8) {
            val next = nextBedtime(ref, bed, days) ?: return null
            val bedMs = next.toInstant().toEpochMilli()
            if (bedMs != notifiedBedAtMs) {
                return Reminder(next, maxOf(now.toInstant().toEpochMilli(), bedMs - LEAD_MS))
            }
            ref = next
        }
        return null
    }

    /** 알람이 울렸을 때 어느 밤의 알림인지. 30분 넘게 늦었거나 엉뚱한 때면 null */
    fun targetOfFire(now: ZonedDateTime, bed: LocalTime, days: Set<DayOfWeek>): ZonedDateTime? {
        val target = nextBedtime(now.minusNanos(MAX_LATE_MS * 1_000_000), bed, days) ?: return null
        val t = target.toInstant().toEpochMilli()
        val n = now.toInstant().toEpochMilli()
        return target.takeIf { n >= t - LEAD_MS - 60_000 && n <= t + MAX_LATE_MS }
    }

    fun schedule(context: Context, settings: Settings, now: ZonedDateTime = ZonedDateTime.now()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context)
        am.cancel(pi)
        if (!settings.onboardingDone) return
        val r = nextReminder(now, settings.times.bed, settings.repeatDays, settings.lastBedtimeReminder)
        if (r == null) {
            log(context, "예약 없음(반복 요일 없음)")
            return
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.triggerAtMs, pi)
        log(context, "다음 알림 예약: ${com.goyo.app.util.Formats.stamp(r.triggerAtMs)} (취침 ${com.goyo.app.util.Formats.stamp(r.bedAt.toInstant().toEpochMilli())})")
    }

    /** 다음 알림 시각(개발용 화면). 없으면 null */
    fun nextTriggerAt(settings: Settings, now: ZonedDateTime = ZonedDateTime.now()): Long? =
        if (!settings.onboardingDone) null
        else nextReminder(now, settings.times.bed, settings.repeatDays, settings.lastBedtimeReminder)?.triggerAtMs

    const val LOG_FILE = "reminders.log"

    /** 취침 알림이 제대로 오는지 실기기에서 확인할 수 있게 남기는 기록(files/logs/reminders.log) */
    fun log(context: Context, message: String) {
        runCatching {
            val dir = java.io.File(context.filesDir, "logs").apply { mkdirs() }
            java.io.File(dir, LOG_FILE).appendText("${com.goyo.app.util.Formats.stamp(System.currentTimeMillis())} $message\n")
        }
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, BedtimeReceiver::class.java).setAction(ACTION_BEDTIME),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** 취침 알림. 이미 측정이 켜져 있으면 알림 없이 서비스가 알아서 측정을 시작합니다. */
@AndroidEntryPoint
class BedtimeReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var status: MeasureStatusHolder

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val s = settings.current()
                val now = ZonedDateTime.now()
                val target = BedtimeScheduler.targetOfFire(now, s.times.bed, s.repeatDays)
                if (target != null) {
                    settings.setLastBedtimeReminder(target.toInstant().toEpochMilli())
                    when {
                        status.status.value.phase.isRunning -> BedtimeScheduler.log(context, "알람 울림: 이미 측정 중이라 알림 생략")
                        !NightNotifications.bedtimeAllowed(context) -> BedtimeScheduler.log(context, "알람 울림: 알림이 꺼져 있어 못 보냄")
                        else -> {
                            NightNotifications.postBedtime(context)
                            BedtimeScheduler.log(context, "알람 울림: 취침 알림 보냄")
                        }
                    }
                } else {
                    BedtimeScheduler.log(context, "알람 울림: 취침 시각과 너무 떨어져(30분 넘게 늦음 등) 알림 생략")
                }
                // 다음 회차(이번 밤은 위에서 저장해 건너뜀)
                BedtimeScheduler.schedule(context, settings.current(), now)
            } finally {
                result.finish()
            }
        }
    }
}

/** 재부팅·시간 변경·앱 업데이트 뒤 취침 알림을 다시 예약 */
@AndroidEntryPoint
class RescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                BedtimeScheduler.schedule(context, settings.current())
            } finally {
                result.finish()
            }
        }
    }
}
