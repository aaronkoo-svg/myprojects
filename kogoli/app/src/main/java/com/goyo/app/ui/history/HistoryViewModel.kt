package com.goyo.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goyo.app.data.Night
import com.goyo.app.data.NightRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class TagCompare(val tag: String, val withAvg: Int, val withoutAvg: Int, val nights: Int)

data class HistoryUi(
    val days: Int,
    /** 기간 안의 밤(오래된 것부터) */
    val nights: List<Night>,
    val average: Int?,
    val best: Night?,
    val compare: TagCompare?,
)

@HiltViewModel
class HistoryViewModel @Inject constructor(repository: NightRepository) : ViewModel() {
    val range = MutableStateFlow(30)

    val ui: StateFlow<HistoryUi?> = combine(repository.finished(120), range) { list, days ->
        build(list.map { NightRepository.toNight(it) }, days)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        const val MIN_TAG_NIGHTS = 3

        fun build(all: List<Night>, days: Int, today: LocalDate = LocalDate.now()): HistoryUi {
            val from = today.minusDays(days.toLong())
            val nights = all.filter { it.date >= from && it.summary.score != null }.sortedBy { it.session.startedAt }
            val scores = nights.mapNotNull { it.summary.score }
            return HistoryUi(
                days = days,
                nights = nights,
                average = if (scores.isEmpty()) null else scores.average().toInt(),
                best = nights.maxByOrNull { it.summary.score ?: -1 },
                compare = compareTags(nights),
            )
        }

        /** 태그가 3밤 이상인 것 중 가장 많은 태그: 그 태그 밤 평균 vs 그 외 평균 */
        fun compareTags(nights: List<Night>): TagCompare? {
            val counts = nights.flatMap { n -> n.detail.tags.map { it.tag } }.groupingBy { it }.eachCount()
            val (tag, count) = counts.filter { it.value >= MIN_TAG_NIGHTS }.maxByOrNull { it.value } ?: return null
            val with = nights.filter { n -> n.detail.tags.any { it.tag == tag } }.mapNotNull { it.summary.score }
            val without = nights.filter { n -> n.detail.tags.none { it.tag == tag } }.mapNotNull { it.summary.score }
            if (with.isEmpty() || without.isEmpty()) return null
            return TagCompare(tag, with.average().toInt(), without.average().toInt(), count)
        }

        fun tagNightLabel(tag: String): String = when (tag) {
            "술 마심" -> "술 마신 밤"
            "피곤함" -> "피곤한 밤"
            "코막힘" -> "코가 막힌 밤"
            "옆으로 잠" -> "옆으로 잔 밤"
            "늦게 잠" -> "늦게 잔 밤"
            else -> "'$tag' 밤"
        }
    }
}
