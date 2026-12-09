package com.goyo.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * 배터리 제한(절전 최적화). 제한이 걸려 있으면 폰이 취침 알림(정확하지 않은 알람)을 앱을 열 때까지 미룸(실기기 확인).
 * 밤새 녹음하는 앱이라 제외를 요청합니다. Play 콘솔에 사용 이유를 적어야 함(PRD 출시 체크리스트).
 */
object BatteryLimits {
    fun isLimited(context: Context): Boolean =
        !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** "백그라운드에서 항상 실행되도록 허용할까요?" 시스템 창 */
    @android.annotation.SuppressLint("BatteryLife")
    fun requestIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

    /** 시스템 창을 못 띄우면 앱 정보(배터리 → 제한 없음) */
    fun open(context: Context) {
        runCatching { context.startActivity(requestIntent(context)) }.onFailure {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }
}
