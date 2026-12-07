package com.goyo.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.data.Night
import com.goyo.app.data.NightRepository
import com.goyo.app.data.Settings
import com.goyo.app.data.SettingsRepository
import com.goyo.app.service.MeasureStatus
import com.goyo.app.service.MeasureStatusHolder
import com.goyo.app.service.NightController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class WeekDay(val date: LocalDate, val score: Int?, val isToday: Boolean, val isYesterday: Boolean)

@HiltViewModel
class HomeViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    statusHolder: MeasureStatusHolder,
    repository: NightRepository,
    private val controller: NightController,
) : ViewModel() {
    val settings: StateFlow<Settings?> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val status: StateFlow<MeasureStatus> = statusHolder.status

    /** 끝난 밤(최신순) */
    val nights: StateFlow<List<Night>?> = repository.finished(30)
        .map { list -> list.map { NightRepository.toNight(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun hasMic() = controller.hasMicPermission()

    fun start(onStarted: () -> Unit) = viewModelScope.launch {
        if (controller.startTonight()) onStarted()
    }

    companion object {
        /** 오늘까지 7일. 같은 날짜에 여러 밤이면 최신 것 */
        fun week(nights: List<Night>, today: LocalDate = LocalDate.now()): List<WeekDay> =
            (6 downTo 0).map { back ->
                val d = today.minusDays(back.toLong())
                WeekDay(d, nights.firstOrNull { it.date == d }?.summary?.score, back == 0, back == 1)
            }
    }
}
