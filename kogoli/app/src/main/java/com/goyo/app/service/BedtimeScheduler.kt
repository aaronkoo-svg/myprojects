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
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * 취침 알림 예약. AlarmManager.setWindow(10분 창)를 쓰고 정확한 알람 권한은 쓰지 않습니다.
 * 창은 취침 시각 10분 전부터 취침 시각까지입니다.
 */
object BedtimeScheduler {
    const val WINDOW_MS = 10 * 60_000L
    private const val ACTION_BEDTIME = "com.goyo.app.action.BEDTIME"

    /** 다음 취침 시각(반복 요일 안에서). 없으면 null. 순수 계산이라 단위 테스트합니다. */
    fun nextBedtime(now: ZonedDateTime, bed: LocalTime, days: Set<DayOfWeek>): ZonedDateTime? {
        if (days.isEmpty()) return null
        for (i in 0..7) {
            val date = now.toLocalDate().plusDays(i.toLong())
            if (date.dayOfWeek !in days) continue
            val at = date.atTime(bed).atZone(now.zone)
            // 창이 아직 남아 있으면 이번 회차
            if (at.isAfter(now)) return at
        }
        return null
    }

    fun schedule(context: Context, settings: Settings, now: ZonedDateTime = ZonedDateTime.now()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context)
        am.cancel(pi)
        if (!settings.onboardingDone) return
        val next = nextBedtime(now, settings.times.bed, settings.repeatDays) ?: return
        val windowStart = maxOf(now.toInstant().toEpochMilli(), next.toInstant().toEpochMilli() - WINDOW_MS)
        am.setWindow(AlarmManager.RTC_WAKEUP, windowStart, WINDOW_MS, pi)
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, BedtimeReceiver::class.java).setAction(ACTION_BEDTIME),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun describe(at: Long): String = Instant.ofEpochMilli(at).toString()
}

/** 취침 알림. 이미 대기 중이면 알림 없이 서비스가 알아서 측정을 시작합니다. */
@AndroidEntryPoint
class BedtimeReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var status: MeasureStatusHolder

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                if (!status.status.value.phase.isRunning) NightNotifications.postBedtime(context)
                // 다음 회차: 1분 뒤 기준으로 계산해 이번 회차를 건너뜀
                BedtimeScheduler.schedule(context, settings.current(), ZonedDateTime.now().plusMinutes(1))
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
