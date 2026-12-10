package com.goyo.app.ui.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.Settings
import com.goyo.app.data.SettingsRepository
import com.goyo.app.service.BedtimeScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

/** 온보딩 3단계와 [바꾸기] 화면이 같이 씁니다. 바꿀 때마다 취침 알림을 다시 예약 */
@HiltViewModel
class SetupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val controller: com.goyo.app.service.NightController,
) : ViewModel() {
    val state: StateFlow<Settings?> = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setBed(t: LocalTime) = edit { settings.setBed(t); settings.current().times.let { controller.onTimesChanged(it.bed, it.wake) } }
    fun setWake(t: LocalTime) = edit { settings.setWake(t); settings.current().times.let { controller.onTimesChanged(it.bed, it.wake) } }
    fun setMode(m: MeasureMode) = edit { settings.setMode(m) }
    fun setRepeat(days: Set<java.time.DayOfWeek>) = edit { settings.setRepeatDays(days) }

    fun finishOnboarding(onDone: () -> Unit) = viewModelScope.launch {
        settings.setOnboardingDone()
        BedtimeScheduler.schedule(context, settings.current())
        onDone()
    }

    private fun edit(block: suspend () -> Unit) = viewModelScope.launch {
        block()
        BedtimeScheduler.schedule(context, settings.current())
    }
}
