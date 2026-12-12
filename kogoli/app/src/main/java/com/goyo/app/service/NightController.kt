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
        // 단, 멈춘 조각이 1시간보다 짧으면("기록되지 않아요"라고 알린 측정) 잇지 않고 새로 시작
        // (잠깐 켰다 끈 뒤 몇 시간 지나 다시 켜면 그 사이가 통째로 끊김이 되던 문제)
        val stopped = if (NightPlanner.offerRestartAfterStop(plan, System.currentTimeMillis())) {
            dao.stoppedSessionOf(plan.bedAt.toEpochMilli(), plan.wakeAt.toEpochMilli())
                ?.takeIf { s -> dao.detailOnce(s.id)?.let { !com.goyo.app.data.NightRepository.toNight(it).summary.tooShort } == true }
        } else null
        // 측정 방식은 하나: 취침 시각부터, 그 전에 코골이가 들리면 그때부터(서비스가 판단)
        RecordingService.start(context, plan, MeasureMode.SCHEDULED, stopped?.id ?: 0L)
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

    /**
     * 취침·기상 시간을 바꿨을 때: 켜 둔 측정이 새 시간으로 보면 아직 취침 전이면 끔
     * (홈이 "오늘 밤 아직 안 켰어요"로 돌아가고, 다시 [측정 시작]을 누르면 새 시간으로 켜짐).
     * 이미 새 측정 시간 안이면 켜 둔 채 새 시간(측정 화면·알림·자동 종료 시각)으로 바꿈.
     */
    fun onTimesChanged(bed: java.time.LocalTime, wake: java.time.LocalTime) {
        if (!status.status.value.phase.isRunning) return
        if (bed == wake) return
        if (!com.goyo.app.ui.home.isWithin(java.time.LocalTime.now(), bed, wake)) RecordingService.stop(context)
        // 새 측정 시간 안이면 그대로 두고 새 시간(대기→측정 시각, 자동 종료 시각)을 서비스에 알림
        else RecordingService.updateTimes(context, NightPlanner.plan(ZonedDateTime.now(), bed, wake))
    }

}
