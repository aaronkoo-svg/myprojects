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
 * 취침 알림 예약. 정확한 알람 권한 없이 취침 10분 전에 울리게 알람 두 개를 겁니다.
 * - 정확하지 않은 알람(set·setAndAllowWhileIdle)은 남은 시간의 75%까지 늦게 울 수 있어서
 *   낮에 예약하면 몇 시간 늦습니다(실기기에서 알림이 안 오다가 앱을 열면 옴).
 * - 그래서 ① setWindow(취침 10분 전, 10분 창): 깨어 있는 폰에서는 창 안에 울림
 *   ② setAndAllowWhileIdle "다가가기" 알람: 남은 시간의 1/1.75 뒤에 울려 다시 예약을 반복,
 *   늦게 울어도 목표를 넘지 않고 깊은 절전(Doze)에서도 울림. 둘 중 먼저 울린 쪽이 알림을 보냄.
 * - 한 밤에 알림은 한 번: 보낸 취침 시각을 저장해 두고 다시 예약할 때 건너뜁니다.
 * - 30분 넘게 늦게 울리면(깊은 절전 등) 알림을 보내지 않습니다. 새벽에 깨우지 않게.
 */
object BedtimeScheduler {
    const val LEAD_MS = 10 * 60_000L
    const val MAX_LATE_MS = 30 * 60_000L
    private const val ACTION_BEDTIME = "com.goyo.app.action.BEDTIME"
    /** setWindow 창(Android 12부터 정확한 알람 권한 없이는 최소 10분) */
    const val WINDOW_MS = 10 * 60_000L
    /** 이만큼 남으면 다가가기를 멈추고 목표 시각에 바로 */
    const val APPROACH_DIRECT_MS = 2 * 60_000L

    /**
     * 다가가기 알람 시각. 정확하지 않은 알람은 (예약 시각 - 지금)의 75%까지 늦을 수 있으니
     * 지금 + 남은 시간 / 1.75에 걸면 가장 늦게 울어도 목표를 넘지 않습니다.
     */
    fun approachAt(nowMs: Long, targetMs: Long): Long {
        val left = targetMs - nowMs
        return if (left <= APPROACH_DIRECT_MS) targetMs else nowMs + (left / 1.75).toLong()
    }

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
        val pi = pending(context, 0)
        val approach = pending(context, 1)
        am.cancel(pi)
        am.cancel(approach)
        if (!settings.onboardingDone) return
        val r = nextReminder(now, settings.times.bed, settings.repeatDays, settings.lastBedtimeReminder)
        if (r == null) {
            log(context, "예약 없음(반복 요일 없음)")
            return
        }
        val nowMs = now.toInstant().toEpochMilli()
        am.setWindow(AlarmManager.RTC_WAKEUP, r.triggerAtMs, WINDOW_MS, pi)
        val a = approachAt(nowMs, r.triggerAtMs)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a, approach)
        log(context, "예약: 알림 ${com.goyo.app.util.Formats.stamp(r.triggerAtMs)}, 다음 점검 ${com.goyo.app.util.Formats.stamp(a)}")
    }

    /** 알림을 못 보내고 30분 넘게 지나 버린 취침 시각(최근 6시간 안). 없으면 null */
    fun missedBedtime(now: ZonedDateTime, bed: LocalTime, days: Set<DayOfWeek>, notifiedBedAtMs: Long): ZonedDateTime? {
        val prev = nextBedtime(now.minusHours(6), bed, days) ?: return null
        val p = prev.toInstant().toEpochMilli()
        val n = now.toInstant().toEpochMilli()
        return prev.takeIf { n > p + MAX_LATE_MS && p != notifiedBedAtMs }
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

    private fun pending(context: Context, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        code,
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
                val missed = BedtimeScheduler.missedBedtime(now, s.times.bed, s.repeatDays, s.lastBedtimeReminder)
                if (target != null && target.toInstant().toEpochMilli() == s.lastBedtimeReminder) {
                    // 다른 알람이 이미 보냄
                } else if (target != null) {
                    settings.setLastBedtimeReminder(target.toInstant().toEpochMilli())
                    when {
                        status.status.value.phase.isRunning -> BedtimeScheduler.log(context, "알람 울림: 이미 측정 중이라 알림 생략")
                        !NightNotifications.bedtimeAllowed(context) -> BedtimeScheduler.log(context, "알람 울림: 알림이 꺼져 있어 못 보냄")
                        else -> {
                            NightNotifications.postBedtime(context)
                            BedtimeScheduler.log(context, "알람 울림: 취침 알림 보냄")
                        }
                    }
                } else if (missed != null) {
                    // 30분 넘게 늦게 울림: 새벽에 깨우지 않게 보내지 않고, 이 밤은 넘김
                    settings.setLastBedtimeReminder(missed.toInstant().toEpochMilli())
                    BedtimeScheduler.log(context, "알람이 늦게 울림(${com.goyo.app.util.Formats.stamp(missed.toInstant().toEpochMilli())} 취침): 알림 생략")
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
