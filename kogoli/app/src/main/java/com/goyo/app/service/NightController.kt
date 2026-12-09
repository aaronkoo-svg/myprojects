package com.goyo.app.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** 화면에서 측정을 켜고 끄는 곳. 반드시 앱 화면이 떠 있을 때(포그라운드) 부릅니다. */
@Singleton
class NightController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val status: MeasureStatusHolder,
    private val dao: com.goyo.app.data.SessionDao,
) {
    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** 오늘 밤 측정 시작. 마이크 권한이 없으면 false */
    suspend fun startTonight(): Boolean {
        if (!hasMicPermission()) return false
        if (status.status.value.phase.isRunning) return true
        val s = settings.current()
        if (s.times.bed == s.times.wake) return false
        val plan = NightPlanner.plan(ZonedDateTime.now(), s.times.bed, s.times.wake)
        // 측정 시간 안에 멈췄다가 다시 켜면 같은 밤으로 이어서 기록(기록이 둘로 나뉘지 않게)
        val stopped = if (NightPlanner.offerRestartAfterStop(plan, System.currentTimeMillis())) {
            dao.stoppedSessionOf(plan.bedAt.toEpochMilli(), plan.wakeAt.toEpochMilli())
        } else null
        RecordingService.start(context, plan, stopped?.mode ?: s.mode, stopped?.id ?: 0L)
        return true
    }

    /** 멈춘 측정을 같은 밤으로 다시 시작 */
    fun resume(sessionId: Long, bedAt: Long, wakeAt: Long, mode: MeasureMode): Boolean {
        if (!hasMicPermission() || System.currentTimeMillis() >= wakeAt) return false
        if (status.status.value.phase.isRunning) return true
        RecordingService.start(context, NightPlan(Instant.ofEpochMilli(bedAt), Instant.ofEpochMilli(wakeAt)), mode, sessionId)
        return true
    }

    fun stop() = RecordingService.stop(context)

    /** 대기 중(정한 시간 방식)이면 지금부터 측정 */
    fun measureNow() = RecordingService.measureNow(context)
}
