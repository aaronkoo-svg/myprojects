package com.goyo.app.ui.measure

import androidx.lifecycle.ViewModel
import com.goyo.app.service.MeasureStatus
import com.goyo.app.service.MeasureStatusHolder
import com.goyo.app.service.NightController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class MeasureViewModel @Inject constructor(
    statusHolder: MeasureStatusHolder,
    private val controller: NightController,
) : ViewModel() {
    val status: StateFlow<MeasureStatus> = statusHolder.status
    fun stop() = controller.stop()
}
