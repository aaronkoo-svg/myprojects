package com.goyo.app.debug

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.NightRepository
import com.goyo.app.data.NightTimes
import com.goyo.app.data.SessionWithInterruptions
import com.goyo.app.data.SettingsRepository
import com.goyo.app.service.MeasureStatus
import com.goyo.app.service.MeasureStatusHolder
import com.goyo.app.service.NightPlan
import com.goyo.app.service.NightPlanner
import com.goyo.app.service.RecordingService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

@HiltViewModel
class NightDebugViewModel @Inject constructor(
    @ApplicationContext private val app: Context,
    statusHolder: MeasureStatusHolder,
    private val settings: SettingsRepository,
    repository: NightRepository,
    private val logs: NightLogStore,
    ads: com.goyo.app.ads.AdsManager,
) : ViewModel() {
    /** 광고 상태(측정 켜기 광고가 왜 안 뜨는지 확인용) */
    val adStatus: StateFlow<String> = ads.status

    val status: StateFlow<MeasureStatus> = statusHolder.status

    val times: StateFlow<NightTimes> =
        settings.times.stateIn(viewModelScope, SharingStarted.Eagerly, NightTimes())

    val sessions: StateFlow<List<SessionWithInterruptions>> =
        repository.recent(10).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _logTail = MutableStateFlow("")
    val logTail: StateFlow<String> = _logTail.asStateFlow()

    fun setBed(time: LocalTime) = viewModelScope.launch { settings.setBed(time) }

    fun setWake(time: LocalTime) = viewModelScope.launch { settings.setWake(time) }

    fun startTonight() {
        val t = times.value
        if (t.bed == t.wake) return
        RecordingService.start(app, NightPlanner.plan(ZonedDateTime.now(), t.bed, t.wake), MeasureMode.SCHEDULED)
    }

    /** 빠른 시험: 지금 측정을 시작하고 [minutes]분 뒤 자동 종료 */
    fun startQuickTest(minutes: Long = 2) {
        val now = Instant.now()
        RecordingService.start(app, NightPlan(now, now.plusSeconds(minutes * 60)), MeasureMode.SCHEDULED)
    }

    fun stop() = RecordingService.stop(app)

    fun refreshLog(fileName: String?) = viewModelScope.launch {
        _logTail.value = if (fileName.isNullOrEmpty()) "" else withContext(Dispatchers.IO) { logs.tail(fileName) }
    }

    fun logFile(name: String) = logs.file(name)
}
