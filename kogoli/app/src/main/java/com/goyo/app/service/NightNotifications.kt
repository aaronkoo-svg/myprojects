package com.goyo.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.goyo.app.MainActivity
import com.goyo.app.R
import com.goyo.app.util.Formats

/** 진행 중 알림과 결과 알림. 문구는 시안 04-notifications 기준 */
object NightNotifications {
    const val CHANNEL_STATUS = "measure_status"
    const val CHANNEL_RESULT = "night_result"
    const val ID_ONGOING = 1
    const val ID_RESULT = 2

    private const val ACCENT = 0xFFC4B0FF.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                context.getString(R.string.channel_status),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RESULT,
                context.getString(R.string.channel_result),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    fun ongoing(context: Context, status: MeasureStatus, nowMs: Long): Notification {
        val (title, text) = when (status.phase) {
            MeasurePhase.STANDBY -> context.getString(R.string.notif_standby_title) to
                context.getString(R.string.notif_standby_text, Formats.clock(status.bedAt))
            else -> {
                val elapsed = Formats.elapsed(nowMs - (status.measureStartedAt ?: nowMs))
                context.getString(R.string.notif_measuring_title) to
                    context.getString(R.string.notif_measuring_text, elapsed, status.snoreCount)
            }
        }
        return NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_goyo)
            .setColor(ACCENT)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.notif_action_stop), RecordingService.stopIntent(context))
            .build()
    }

    fun postResult(context: Context, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val n = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_stat_goyo)
            .setColor(ACCENT)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(ID_RESULT, n)
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
