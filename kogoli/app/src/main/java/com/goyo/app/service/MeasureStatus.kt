package com.goyo.app.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 서비스 상태. SNORING은 2단계(감지기)에서 씁니다. */
enum class MeasurePhase { IDLE, STANDBY, MEASURING, SNORING, FINISHED }

data class MeasureStatus(
    val phase: MeasurePhase = MeasurePhase.IDLE,
    val sessionId: Long? = null,
    val bedAt: Long = 0,
    val wakeAt: Long = 0,
    val measureStartedAt: Long? = null,
    val snoreCount: Int = 0,
    /** 최근 0.1초 음량(dBFS) */
    val levelDb: Float? = null,
    /** 지금 소리가 끊긴 상태인지 */
    val audioGap: Boolean = false,
    val interruptions: Int = 0,
    val audioSource: String? = null,
)

/** 서비스가 쓰고 화면이 읽는 현재 상태. 같은 프로세스 안에서만 유효합니다. */
@Singleton
class MeasureStatusHolder @Inject constructor() {
    private val _status = MutableStateFlow(MeasureStatus())
    val status: StateFlow<MeasureStatus> = _status.asStateFlow()

    fun set(value: MeasureStatus) {
        _status.value = value
    }

    fun update(block: (MeasureStatus) -> MeasureStatus) {
        _status.value = block(_status.value)
    }
}
