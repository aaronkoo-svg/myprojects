package com.goyo.app

import android.app.Application
import com.goyo.app.data.NightRepository
import com.goyo.app.data.SettingsRepository
import com.goyo.app.debug.NightLogStore
import com.goyo.app.service.BedtimeScheduler
import com.goyo.app.service.NightNotifications
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GoyoApp : Application() {

    @Inject lateinit var nightRepository: NightRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var logs: NightLogStore

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val processStart = System.currentTimeMillis()
        NightNotifications.createChannels(this)
        appScope.launch {
            // 지난 프로세스에서 끝나지 못한 측정을 끊긴 구간과 함께 닫습니다.
            nightRepository.recoverOrphans(processStart, System.currentTimeMillis())
            val s = settings.current()
            nightRepository.cleanupClips(s.retentionDays)
            nightRepository.purgeShortNights()
            logs.deleteOld()
            BedtimeScheduler.schedule(this@GoyoApp, s)
        }
    }
}
