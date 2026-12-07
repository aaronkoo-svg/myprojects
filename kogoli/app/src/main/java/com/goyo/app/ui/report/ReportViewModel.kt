package com.goyo.app.ui.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.Night
import com.goyo.app.data.NightRepository
import com.goyo.app.data.SettingsRepository
import com.goyo.app.ui.Labels
import com.goyo.app.ui.player.ClipPlayer
import com.goyo.app.ui.player.PlayerState
import com.goyo.app.util.Formats
import com.goyo.detector.pickRepresentatives
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReportUi(
    val night: Night,
    /** 바로 앞 밤과의 점수 차(없으면 null) */
    val delta: Int?,
    val representatives: List<ClipEntity>,
    val tags: List<String>,
    val selectedTags: Set<String>,
)

@HiltViewModel
class ReportViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: NightRepository,
    private val settings: SettingsRepository,
    private val player: ClipPlayer,
) : ViewModel() {
    val sessionId: Long = savedState.get<Long>("id") ?: 0L

    val ui: StateFlow<ReportUi?> = combine(
        repository.detail(sessionId),
        repository.finished(60),
        settings.settings.map { it.customTags },
    ) { detail, all, custom ->
        detail ?: return@combine null
        val night = NightRepository.toNight(detail)
        val previous = all.map { NightRepository.toNight(it) }
            .filter { it.session.startedAt < night.session.startedAt && it.summary.score != null }
            .maxByOrNull { it.session.startedAt }
        val score = night.summary.score
        val notSnore = detail.events.filter { it.notSnore }.map { it.id }.toSet()
        val reps = if (night.summary.quiet) emptyList() else pickRepresentatives(
            detail.clips.filter { it.eventId !in notSnore && repository.clipFile(it).exists() },
            { it.intensity },
            { it.peakDb },
        )
        ReportUi(
            night = night,
            delta = if (score != null && previous?.summary?.score != null) score - previous.summary.score else null,
            representatives = reps,
            tags = (Labels.DEFAULT_TAGS + custom.sorted()).distinct(),
            selectedTags = detail.tags.map { it.tag }.toSet(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playerState: StateFlow<PlayerState> = player.state

    fun toggleTag(tag: String, selected: Boolean) = viewModelScope.launch {
        if (selected) repository.removeTag(sessionId, tag) else repository.addTag(sessionId, tag)
    }

    fun addCustomTag(tag: String) = viewModelScope.launch {
        val t = tag.trim().take(12)
        if (t.isEmpty()) return@launch
        settings.addCustomTag(t)
        repository.addTag(sessionId, t)
    }

    fun play(clip: ClipEntity, dateLabel: String) =
        player.toggle(clip, "${Formats.clock(clip.startAt + 3_000)} · ${Labels.intensity(clip.intensity)}", dateLabel)

    fun reportNotSnore(clip: ClipEntity) = viewModelScope.launch {
        if (playerState.value.clip?.id == clip.id) player.stop()
        repository.setNotSnore(clip.eventId, true)
    }
}
