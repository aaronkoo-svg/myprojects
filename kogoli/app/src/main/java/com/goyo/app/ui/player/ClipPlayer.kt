package com.goyo.app.ui.player

import android.media.AudioAttributes
import android.media.MediaPlayer
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.NightRepository
import com.goyo.app.ui.Labels
import com.goyo.app.util.Formats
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
    /** 그 밤 소리 중 몇 번째인지(0부터), 전체 개수 */
    val index: Int = 0,
    val count: Int = 0,
) {
    val active: Boolean get() = clip != null
    val hasPrevious: Boolean get() = index > 0
    val hasNext: Boolean get() = index < count - 1
}

/**
 * 코골이 클립 재생(기기 안 파일만). 그 밤의 소리 목록(시각 순)을 함께 받아 이전·다음으로 오갈 수 있습니다.
 */
@Singleton
class ClipPlayer @Inject constructor(
    private val repository: NightRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) {
    private val scope = MainScope()
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var queue: List<ClipEntity> = emptyList()
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /**
     * [clip]을 재생하거나(같은 소리면 일시정지/다시 재생) [queue]를 이전·다음 목록으로 씁니다.
     * [queue]는 그 밤의 들을 수 있는 소리 전체.
     */
    fun toggle(clip: ClipEntity, queue: List<ClipEntity>) {
        this.queue = queue.sortedBy { it.startAt }.ifEmpty { listOf(clip) }
        val cur = _state.value
        val p = player
        if (cur.clip?.id == clip.id && p != null) {
            togglePause()
            return
        }
        play(clip)
    }

    /** 미니 플레이어의 재생/일시정지 */
    fun togglePause() {
        val p = player ?: return
        val cur = _state.value
        if (p.isPlaying) {
            p.pause()
            _state.value = cur.copy(playing = false)
        } else {
            p.start()
            _state.value = cur.copy(playing = true)
            tick()
        }
    }

    fun next() = step(+1)

    fun previous() = step(-1)

    private fun step(delta: Int) {
        val i = _state.value.index + delta
        queue.getOrNull(i)?.let { play(it) }
    }

    private fun play(clip: ClipEntity) {
        release()
        val file = repository.clipFile(clip)
        val index = queue.indexOfFirst { it.id == clip.id }.coerceAtLeast(0)
        val title = "${Formats.clock(clip.startAt + 3_000)} · ${Labels.intensity(context, clip.intensity)}"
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
        _state.value = PlayerState(clip, true, 0, mp.duration.toLong(), title, index, queue.size)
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
        queue = emptyList()
        _state.value = PlayerState()
    }

    private fun release() {
        ticker?.cancel()
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }
}
