package com.goyo.app.ui.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.NightRepository
import com.goyo.app.data.SnoreEventEntity
import com.goyo.app.data.SnoreLabel
import com.goyo.app.ui.Labels
import com.goyo.app.ui.player.ClipPlayer
import com.goyo.app.ui.player.PlayerState
import com.goyo.app.util.Formats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SoundItem(val clip: ClipEntity, val event: SnoreEventEntity?)

data class SoundsUi(val dateLabel: String, val items: List<SoundItem>) {
    val labeled: Int get() = items.count { it.event?.userLabel != null }
}

/** 그 밤에 저장된 소리 전체: 들어 보고 코골이 맞음/아님 표시(라벨) */
@HiltViewModel
class SoundsViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: NightRepository,
    private val player: ClipPlayer,
) : ViewModel() {
    private val sessionId: Long = savedState.get<Long>("id") ?: 0L

    val ui: StateFlow<SoundsUi?> = repository.detail(sessionId).map { d ->
        d ?: return@map null
        val night = NightRepository.toNight(d)
        SoundsUi(
            dateLabel = Labels.dateLong(night.date),
            items = d.clips.filter { repository.clipFile(it).exists() }
                .sortedBy { it.startAt }
                .map { c -> SoundItem(c, d.events.firstOrNull { it.id == c.eventId }) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playerState: StateFlow<PlayerState> = player.state

    fun play(item: SoundItem, dateLabel: String) =
        player.toggle(item.clip, "${Formats.clock(item.clip.startAt + 3_000)} · ${Labels.intensity(item.clip.intensity)}", dateLabel)

    /** 같은 라벨을 다시 누르면 지웁니다 */
    fun label(item: SoundItem, label: SnoreLabel) = viewModelScope.launch {
        val e = item.event ?: return@launch
        repository.setLabel(e.id, if (e.userLabel == label) null else label)
    }
}
