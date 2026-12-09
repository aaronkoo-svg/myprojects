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
    private val settingsRepository: SettingsRepository,
    statusHolder: MeasureStatusHolder,
    repository: NightRepository,
    private val controller: NightController,
    private val ads: com.goyo.app.ads.AdsManager,
) : ViewModel() {
    init {
        ads.preloadMeasureStartAd()
    }
    val settings: StateFlow<Settings?> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val status: StateFlow<MeasureStatus> = statusHolder.status

    /** 끝난 밤(최신순) */
    val nights: StateFlow<List<Night>?> = repository.finished(NightRepository.SCAN_LIMIT)
        // 짧은 측정(시험·멈춤)을 거른 다음에 자름: 짧은 게 많이 쌓여도 어젯밤이 빠지지 않게
        .map { list -> list.map { NightRepository.toNight(it) }.filter { !it.summary.tooShort }.take(30) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun hasMic() = controller.hasMicPermission()

    fun markBatteryAsked() = viewModelScope.launch { settingsRepository.setLastBatteryAsk(System.currentTimeMillis()) }

    /** 측정을 켜고, [측정 시작] 광고를 보여 준 뒤 측정 화면으로 */
    fun start(activity: android.app.Activity?, onStarted: () -> Unit) = viewModelScope.launch {
        if (!controller.startTonight()) return@launch
        if (activity == null) onStarted() else ads.showOnMeasureStart(activity, onStarted)
    }

    companion object Wait {
        /** 알림 권한을 이번 실행에서 이미 물었는지(앱을 열 때 한 번만) */
        @Volatile var notificationAsked = false
        /** 권한 창을 사용자가 직접 눌러 띄웠는지(거절이 굳었으면 설정으로 보냄) */
        @Volatile var notificationAskFromTap = false

        /** 측정 시작까지 이보다 많이 남았으면 켜기 전에 한 번 묻습니다(마이크를 오래 켜 두게 되니까) */
        const val CONFIRM_IF_WAIT_MIN = 120L

        /** 충전 중이 아니고 배터리가 이보다 낮으면 측정 시작 전에 알림(%) */
        const val LOW_BATTERY = 30

        /** 지금 켜면 측정 시작(정한 시간부터: 취침 시각)까지 남은 분. 측정 시간 안이면 0 */
        fun minutesUntilBed(now: java.time.LocalTime, bed: java.time.LocalTime, wake: java.time.LocalTime): Long {
            if (com.goyo.app.ui.home.isWithin(now, bed, wake)) return 0
            val diff = java.time.Duration.between(now, bed).toMinutes()
            return if (diff < 0) diff + 24 * 60 else diff
        }
    }

    object Week {
        /** 오늘까지 7일. 같은 날짜에 여러 밤이면 최신 것 */
        fun week(nights: List<Night>, today: LocalDate = LocalDate.now()): List<WeekDay> =
            (6 downTo 0).map { back ->
                val d = today.minusDays(back.toLong())
                WeekDay(d, nights.firstOrNull { it.date == d }?.summary?.score, back == 0, back == 1)
            }
    }
}
