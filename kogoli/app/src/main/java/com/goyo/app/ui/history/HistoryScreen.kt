package com.goyo.app.ui.history

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.goyo.app.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.data.Night
import com.goyo.app.ui.Labels
import com.goyo.app.ui.components.Divider
import com.goyo.app.ui.components.PillButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.SmallCover
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType

/** 06 기록 */
@Composable
fun HistoryScreen(onOpenReport: (Long) -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val type = LocalGoyoType.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(GoyoColor.Black).verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(horizontal = ScreenPadding),
    ) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.history_title), style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.3f), color = GoyoColor.Text, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            com.goyo.app.ui.components.SegmentedChoice(
                listOf(pluralStringResource(R.plurals.history_range_days, 7, 7), pluralStringResource(R.plurals.history_range_days, 30, 30)),
                selected = if (range == 7) 0 else 1,
                onSelect = { vm.range.value = if (it == 0) 7 else 30 },
            )
        }
        val u = ui ?: return@Column
        Spacer(Modifier.height(24.dp))
        if (u.nights.isEmpty()) {
            Text(stringResource(R.string.home_empty_title), style = type.section, color = GoyoColor.Text)
            Text(stringResource(R.string.history_empty_text), style = type.body, color = GoyoColor.Text2)
            return@Column
        }
        Text(stringResource(R.string.history_avg, u.days), style = type.body, color = GoyoColor.Text2)
        Row(verticalAlignment = Alignment.Bottom) {
            // 단위는 숫자 바로 옆, 같은 글자 밑선에
            Row(Modifier.weight(1f)) {
                Text("${u.average}", style = type.displayTitle.copy(fontSize = type.displayTitle.fontSize * 1.25f, lineHeight = type.displayTitle.lineHeight * 1.2f), color = GoyoColor.Accent, modifier = Modifier.alignByBaseline())
                Text(stringResource(R.string.unit_points), style = type.section, color = GoyoColor.Text2, modifier = Modifier.padding(start = 4.dp).alignByBaseline())
            }
            u.best?.let { b ->
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 12.dp)) {
                    Text(stringResource(R.string.history_best), style = type.bodySmall, color = GoyoColor.Text2)
                    Text(stringResource(R.string.history_best_value, Labels.dateShort(b.date), b.summary.score ?: 0), style = type.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = GoyoColor.Accent)
                }
            }
        }
        u.compare?.let { c ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(
                    // 차이가 3점보다 작으면 "큰 차이 없어요"
                    if (kotlin.math.abs(c.withAvg - c.withoutAvg) < 3) R.string.history_compare_same else R.string.history_compare,
                    tagNightLabel(androidx.compose.ui.platform.LocalContext.current, c.tag), c.withAvg, c.withoutAvg),
                style = type.body.copy(fontWeight = FontWeight.SemiBold),
                color = GoyoColor.Text,
            )
        }
        Spacer(Modifier.height(20.dp))
        ScoreBars(u.nights, u.average ?: 0, u.best)
        Spacer(Modifier.height(8.dp))
        // 날짜는 첫 막대와 마지막 막대 아래에(밤이 7개보다 적으면 막대가 왼쪽에만 있어서 오른쪽 끝에 두면 엉뚱해 보임)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val slot = maxWidth / maxOf(u.nights.size, 7)
            Row(Modifier.width(maxOf(slot * u.nights.size, minOf(160.dp, maxWidth))), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Labels.dateShort(u.nights.first().date), style = type.caption, color = GoyoColor.Text2)
                if (u.nights.size > 1) Text(Labels.dateShort(u.nights.last().date), style = type.caption, color = GoyoColor.Text2)
            }
        }
        Spacer(Modifier.height(20.dp))
        Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
        u.nights.asReversed().forEach { n ->
            NightRow(n, n.id == u.best?.id) { onOpenReport(n.id) }
            Divider()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ScoreBars(nights: List<Night>, average: Int, best: Night?) {
    val chartDesc = stringResource(R.string.history_chart_desc, average, nights.joinToString { "${Labels.dateShort(it.date)} ${it.summary.score}" })
    val latest = nights.lastOrNull()
    Canvas(
        Modifier.fillMaxWidth().height(190.dp).semantics {
            contentDescription = chartDesc
        },
    ) {
        val n = nights.size
        val slot = size.width / maxOf(n, 7)
        val bw = slot * 0.74f
        fun y(score: Int) = size.height * (1 - score / 100f)
        nights.forEachIndexed { i, night ->
            val score = night.summary.score ?: 0
            val hot = night.id == latest?.id || night.id == best?.id
            val top = y(maxOf(score, 4))
            // 모서리 둥글림 없이 각진 막대
            drawRect(
                if (hot) GoyoColor.Accent else GoyoColor.Accent35,
                Offset(i * slot + (slot - bw) / 2, top),
                Size(bw, size.height - top),
            )
        }
        val ay = y(average)
        drawLine(
            GoyoColor.Text2, Offset(0f, ay), Offset(size.width, ay), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        )
    }
}

@Composable
private fun NightRow(night: Night, best: Boolean, onClick: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallCover(s.score, size = 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(Labels.dateLong(night.date), style = type.section, color = GoyoColor.Text)
            Text(stringResource(R.string.history_snore_min, s.snoreMinutes), style = type.bodySmall, color = GoyoColor.Text2)
        }
        Row {
            Text("${s.score}", style = type.numberMedium, color = if (best) GoyoColor.Accent else GoyoColor.Text, modifier = Modifier.alignByBaseline())
            Text(stringResource(R.string.unit_points), style = type.bodySmall, color = GoyoColor.Text2, modifier = Modifier.padding(start = 3.dp).alignByBaseline())
        }
    }
}

/** 태그 비교 줄의 앞부분: 술 마신 밤 / Nights after drinking. 기본 태그가 아니면 '태그' 밤 */
internal fun tagNightLabel(c: android.content.Context, tag: String): String {
    val pairs = listOf(
        R.string.tag_drank to R.string.tagnight_drank,
        R.string.tag_tired to R.string.tagnight_tired,
        R.string.tag_stuffy to R.string.tagnight_stuffy,
        R.string.tag_side to R.string.tagnight_side,
        R.string.tag_late to R.string.tagnight_late,
    )
    val hit = pairs.firstOrNull { c.getString(it.first) == tag }
    return if (hit != null) c.getString(hit.second) else c.getString(R.string.tagnight_other, tag)
}
