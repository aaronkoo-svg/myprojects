package com.goyo.app.debug

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/** 밤샘 로그에 함께 적는 기기 상태 */
object DeviceSnapshot {
    fun header(context: Context): String {
        val pm = context.getSystemService(PowerManager::class.java)
        return "기기 ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}(API ${Build.VERSION.SDK_INT}), " +
            "절전 예외=${pm.isIgnoringBatteryOptimizations(context.packageName)}"
    }

    fun line(context: Context): String {
        val pm = context.getSystemService(PowerManager::class.java)
        val bm = context.getSystemService(BatteryManager::class.java)
        val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val thermal = if (Build.VERSION.SDK_INT >= 29) pm.currentThermalStatus.toString() else "-"
        return "배터리=$battery% 충전=${bm.isCharging} 절전모드=${pm.isPowerSaveMode} " +
            "도즈=${pm.isDeviceIdleMode} 화면=${pm.isInteractive} 발열=$thermal"
    }
}
