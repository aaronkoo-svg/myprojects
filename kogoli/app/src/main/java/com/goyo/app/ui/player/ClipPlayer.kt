package com.goyo.app.ui.player

import android.media.AudioAttributes
import android.media.MediaPlayer
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.NightRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class PlayerState(
    val clip: ClipEntity? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val title: String = "",
    val subtitle: String = "",
) {
    val active: Boolean get() = clip != null
}

/** 코골이 클립 재생(기기 안 파일만) */
@Singleton
class ClipPlayer @Inject constructor(private val repository: NightRepository) {
    private val scope = MainScope()
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    fun toggle(clip: ClipEntity, title: String, subtitle: String) {
        val cur = _state.value
        val p = player
        if (cur.clip?.id == clip.id && p != null) {
            if (p.isPlaying) {
                p.pause()
                _state.value = cur.copy(playing = false)
            } else {
                p.start()
                _state.value = cur.copy(playing = true)
                tick()
            }
            return
        }
        play(clip, title, subtitle)
    }

    private fun play(clip: ClipEntity, title: String, subtitle: String) {
        release()
        val file = repository.clipFile(clip)
        if (!file.exists()) {
            _state.value = PlayerState()
            return
        }
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(file.absolutePath)
            mp.prepare()
        } catch (e: Exception) {
            mp.release()
            _state.value = PlayerState()
            return
        }
        mp.setOnCompletionListener {
            _state.value = _state.value.copy(playing = false, positionMs = _state.value.durationMs)
        }
        player = mp
        mp.start()
        _state.value = PlayerState(clip, true, 0, mp.duration.toLong(), title, subtitle)
        tick()
    }

    private fun tick() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = player ?: break
                runCatching { _state.value = _state.value.copy(positionMs = p.currentPosition.toLong(), playing = p.isPlaying) }
                if (!_state.value.playing) break
                delay(200)
            }
        }
    }

    fun stop() {
        release()
        _state.value = PlayerState()
    }

    private fun release() {
        ticker?.cancel()
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }
}
