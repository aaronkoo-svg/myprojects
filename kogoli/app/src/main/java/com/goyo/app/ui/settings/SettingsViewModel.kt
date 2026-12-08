package com.goyo.app.ui.settings

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.ads.BillingManager
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.NightRepository
import com.goyo.app.data.Settings
import com.goyo.app.data.SettingsRepository
import com.goyo.app.service.BedtimeScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val repository: NightRepository,
    private val billing: BillingManager,
) : ViewModel() {
    val state: StateFlow<Settings?> = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val billingState: StateFlow<BillingManager.State> = billing.state

    fun setBed(t: LocalTime) = edit { settings.setBed(t) }
    fun setWake(t: LocalTime) = edit { settings.setWake(t) }
    fun setMode(m: MeasureMode) = edit { settings.setMode(m) }
    fun setRepeat(days: Set<DayOfWeek>) = edit { settings.setRepeatDays(days) }
    fun setSensitivity(level: com.goyo.detector.Sensitivity) = viewModelScope.launch { settings.setSensitivity(level) }

    fun setRetention(days: Int) = viewModelScope.launch {
        settings.setRetentionDays(days)
        repository.cleanupClips(days)
    }

    fun deleteAllRecordings() = viewModelScope.launch { repository.deleteAllClips() }

    fun purchase(activity: Activity) = billing.purchase(activity)
    fun restore() = billing.refresh(userAction = true)
    fun refreshBilling() = billing.connect()
    fun consumeMessage() = billing.consumeMessage()

    private fun edit(block: suspend () -> Unit) = viewModelScope.launch {
        block()
        BedtimeScheduler.schedule(context, settings.current())
    }
}
