package com.goyo.app.ui.soundcheck

import androidx.lifecycle.ViewModel
import com.goyo.app.audio.LiveListener
import com.goyo.app.audio.LiveState
import com.goyo.app.service.MeasureStatusHolder
import com.goyo.app.service.NightController
import com.goyo.app.service.isRunning
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class SoundCheckViewModel @Inject constructor(
    private val listener: LiveListener,
    private val controller: NightController,
    private val status: MeasureStatusHolder,
) : ViewModel() {
    val state: StateFlow<LiveState> = listener.state

    /** 밤 측정이 켜져 있으면 마이크를 같이 쓰지 않습니다 */
    fun measuringNow(): Boolean = status.status.value.phase.isRunning

    fun hasMic(): Boolean = controller.hasMicPermission()

    fun start() {
        if (!measuringNow() && hasMic()) listener.start()
    }

    fun stop() = listener.stop()

    override fun onCleared() = listener.stop()
}
