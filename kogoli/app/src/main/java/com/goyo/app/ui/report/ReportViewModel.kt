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
import com.goyo.app.data.SnoreEventEntity
import com.goyo.app.report.Representatives
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 대표 소리 한 줄. 소리를 저장하지 못한 코골이도 순위에 넣고 이유를 보여 줍니다. */
data class Rep(val event: SnoreEventEntity, val clip: ClipEntity?)

data class ReportUi(
    val night: Night,
    /** 바로 앞 밤과의 점수 차(없으면 null) */
    val delta: Int?,
    /** 바로 앞 밤이 어제인지(아니면 "지난 기록보다") */
    val deltaFromYesterday: Boolean,
    val representatives: List<Rep>,
    /** 들을 수 있는 클립(파일이 남아 있고 코골이 아님 신고하지 않은 것) */
    val playableClips: List<ClipEntity>,
    val tags: List<String>,
    val selectedTags: Set<String>,
    /** 이 밤 소리가 지워지는 날(보관 기간). 소리가 없거나 보관 안 함이면 null */
    val keepUntil: java.time.LocalDate? = null,
)

@HiltViewModel
class ReportViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: NightRepository,
    private val settings: SettingsRepository,
    private val player: ClipPlayer,
    private val ads: com.goyo.app.ads.AdsManager,
    private val billing: com.goyo.app.ads.BillingManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {
    /** 리포트 카드 광고: 광고 제거를 안 샀고 낮일 때만 */
    val showNativeAd: StateFlow<Boolean> = settings.settings
        .map { com.goyo.app.ads.AdPolicy.canShowNative(it.adsRemoved, java.time.LocalTime.now().hour) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun loadNativeAd(onLoaded: (com.google.android.gms.ads.nativead.NativeAd) -> Unit) = ads.loadNative(onLoaded)

    /** 광고 제거 제안(기록이 3밤 쌓인 뒤 리포트에서 한 번만) */
    private val _offerPaywall = kotlinx.coroutines.flow.MutableStateFlow(false)
    val offerPaywall: StateFlow<Boolean> = _offerPaywall
    val billingState = billing.state

    init {
        viewModelScope.launch {
            val s = settings.current()
            val nights = repository.finished(60).first().count { !NightRepository.toNight(it).summary.tooShort }
            if (com.goyo.app.ads.AdPolicy.shouldOfferPaywall(nights, s.adsRemoved, s.paywallOffered)) {
                // 한 번만: 실제로 보여 줄 때(리포트를 끝까지 봤을 때) 보여 준 것으로 저장
                billing.connect()
                _offerPaywall.value = true
            }
        }
    }

    fun markPaywallShown() = viewModelScope.launch { settings.setPaywallOffered() }

    fun dismissPaywall() {
        _offerPaywall.value = false
    }

    fun purchase(activity: android.app.Activity) = billing.purchase(activity)
    fun restore() = billing.refresh(userAction = true)

    val sessionId: Long = savedState.get<Long>("id") ?: 0L

    val ui: StateFlow<ReportUi?> = combine(
        repository.detail(sessionId),
        repository.finished(60),
        settings.settings,
    ) { detail, all, s ->
        val custom = s.customTags
        detail ?: return@combine null
        val night = NightRepository.toNight(detail)
        val previous = all.map { NightRepository.toNight(it) }
            .filter { it.session.startedAt < night.session.startedAt && it.summary.score != null }
            .maxByOrNull { it.session.startedAt }
        val score = night.summary.score
        val notSnore = detail.events.filter { it.notSnore }.map { it.id }.toSet()
        val playable = detail.clips.filter { it.eventId !in notSnore && repository.clipFile(it).exists() }
        val events = detail.events.filter { !it.notSnore }
        // "가장 큰 소리"와 같은 기준(최대 음량)이라 가장 큰 소리가 항상 1위
        val reps = Representatives.pick(events.map { Representatives.Item(it.id, it.startAt, it.peakDb) }).map { item ->
            val e = events.first { it.id == item.eventId }
            val minute = e.startAt / 60_000
            Rep(e, playable.firstOrNull { it.eventId == e.id } ?: playable.firstOrNull { (it.startAt + 3_000) / 60_000 == minute })
        }
        ReportUi(
            night = night,
            delta = if (score != null && previous?.summary?.score != null) score - previous.summary.score else null,
            deltaFromYesterday = previous != null && previous.date == night.date.minusDays(1),
            representatives = reps,
            playableClips = playable,
            tags = (Labels.defaultTags(context) + custom.sorted()).distinct(),
            selectedTags = detail.tags.map { it.tag }.toSet(),
            // 클립은 만든 때부터 보관 기간이 지나면 앱을 열 때 지워짐: 가장 먼저 지워질 날
            keepUntil = playable.minOfOrNull { it.createdAt }?.takeIf { s.retentionDays > 0 }?.let {
                java.time.Instant.ofEpochMilli(it + java.util.concurrent.TimeUnit.DAYS.toMillis(s.retentionDays.toLong()))
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            },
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

    /** 그 밤의 들을 수 있는 소리 전체를 이전·다음 목록으로 */
    fun play(clip: ClipEntity) = player.toggle(clip, ui.value?.playableClips.orEmpty())

    fun reportNotSnore(rep: Rep) = viewModelScope.launch {
        if (rep.clip != null && playerState.value.clip?.id == rep.clip.id) player.stop()
        repository.setNotSnore(rep.event.id, true)
    }

    fun deleteNight(onDone: () -> Unit) = viewModelScope.launch {
        if (playerState.value.clip?.sessionId == sessionId) player.stop()
        repository.deleteNight(sessionId)
        onDone()
    }
}
