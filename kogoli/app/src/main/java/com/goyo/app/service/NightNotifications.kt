package com.goyo.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.goyo.app.MainActivity
import com.goyo.app.R
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.Night
import com.goyo.app.util.Formats

/** 진행 중 알림, 취침 알림, 아침 알림, 멈춤 알림. 문구는 시안 04-notifications 기준 */
object NightNotifications {
    const val CHANNEL_STATUS = "measure_status"
    const val CHANNEL_BEDTIME = "bedtime"
    const val CHANNEL_RESULT = "night_result"
    const val ID_ONGOING = 1
    const val ID_RESULT = 2
    const val ID_BEDTIME = 3

    private const val ACCENT = 0xFFC4B0FF.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BEDTIME, context.getString(R.string.channel_bedtime), NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULT, context.getString(R.string.channel_result), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    fun ongoing(context: Context, status: MeasureStatus, nowMs: Long): Notification {
        val measuring = status.phase.isMeasuring
        val elapsed = Formats.elapsed(nowMs - (status.measureStartedAt ?: nowMs))
        val (title, text) = if (!measuring) {
            context.getString(R.string.notif_standby_title) to when (status.mode) {
                MeasureMode.SCHEDULED -> context.getString(R.string.notif_standby_text, Formats.clock(status.bedAt))
                MeasureMode.ON_SNORE -> context.getString(R.string.notif_standby_text_on_snore)
            }
        } else {
            context.getString(R.string.notif_measuring_title) to
                context.getString(R.string.notif_measuring_text, elapsed, status.snoreCount)
        }
        val b = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_goyo)
            .setColor(ACCENT)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context, MainActivity.ACTION_OPEN_MEASURE))
            .addAction(0, context.getString(R.string.notif_action_stop), RecordingService.stopIntent(context))
        if (measuring) {
            // Android 16 이상: Live Update. 상태표시줄 칩 "측정 중 1:12"
            b.setRequestPromotedOngoing(true)
            b.setShortCriticalText(context.getString(R.string.notif_chip, elapsed))
        }
        return b.build()
    }

    fun postBedtime(context: Context) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_BEDTIME)
            .setSmallIcon(R.drawable.ic_stat_goyo)
            .setColor(ACCENT)
            .setContentTitle(context.getString(R.string.notif_bedtime_title))
            .setContentText(context.getString(R.string.notif_bedtime_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(context, MainActivity.ACTION_START_TONIGHT))
            .build()
        notifySafely(context, ID_BEDTIME, n)
    }

    fun postMorning(context: Context, night: Night) {
        val s = night.summary
        val (title, text) = when {
            s.tooShort -> context.getString(R.string.notif_morning_short_title) to context.getString(R.string.notif_morning_short_text)
            s.quiet -> context.getString(R.string.notif_morning_title, s.score) to context.getString(R.string.notif_morning_quiet_text)
            else -> context.getString(R.string.notif_morning_title, s.score) to context.getString(R.string.notif_morning_text, s.snoreMinutes)
        }
        post(context, ID_RESULT, title, text, openApp(context, MainActivity.ACTION_OPEN_REPORT, night.id))
    }

    fun postStopped(context: Context, sessionId: Long, plan: NightPlan, mode: MeasureMode) {
        if (!canNotify(context)) return
        val restart = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_RESTART)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_SESSION_ID, sessionId)
            .putExtra(MainActivity.EXTRA_BED_AT, plan.bedAt.toEpochMilli())
            .putExtra(MainActivity.EXTRA_WAKE_AT, plan.wakeAt.toEpochMilli())
            .putExtra(MainActivity.EXTRA_MODE, mode.name)
        val restartPi = PendingIntent.getActivity(
            context, 5, restart, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_goyo)
            .setColor(ACCENT)
            .setContentTitle(context.getString(R.string.notif_stopped_title))
            .setContentText(context.getString(R.string.notif_stopped_text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context, MainActivity.ACTION_OPEN_HOME))
            .addAction(0, context.getString(R.string.notif_action_restart), restartPi)
            .build()
        notifySafely(context, ID_RESULT, n)
    }

    private fun post(context: Context, id: Int, title: String, text: String, intent: PendingIntent) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_stat_goyo)
            .setColor(ACCENT)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        notifySafely(context, id, n)
    }

    /** 알림 권한을 확인하고 보냅니다. 그 사이 권한이 거둬져도 앱이 죽지 않게 */
    private fun notifySafely(context: Context, id: Int, n: Notification) {
        if (!canNotify(context)) return
        try {
            if (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(id, n)
            }
        } catch (_: SecurityException) {
        }
    }

    /** 취침 알림을 보낼 수 있는지: 권한, 앱 알림, 취침 알림 채널 모두 켜져 있어야 함 */
    fun bedtimeAllowed(context: Context): Boolean {
        if (!canNotify(context)) return false
        val nm = androidx.core.app.NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return false
        val ch = nm.getNotificationChannelCompat(CHANNEL_BEDTIME)
        return ch == null || ch.importance != androidx.core.app.NotificationManagerCompat.IMPORTANCE_NONE
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openApp(context: Context, action: String, sessionId: Long = 0): PendingIntent = PendingIntent.getActivity(
        context,
        action.hashCode() + sessionId.toInt(),
        Intent(context, MainActivity::class.java)
            .setAction(action)
            .putExtra(MainActivity.EXTRA_SESSION_ID, sessionId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
