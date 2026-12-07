package com.goyo.app.ui.history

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
import androidx.compose.ui.geometry.CornerRadius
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
            Text("기록", style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.3f), color = GoyoColor.Text, modifier = Modifier.weight(1f))
            Row(Modifier.border(1.5.dp, GoyoColor.Accent, CircleShape).padding(4.dp)) {
                PillButton("7일", { vm.range.value = 7 }, color = GoyoColor.Accent, selected = range == 7)
                PillButton("30일", { vm.range.value = 30 }, color = GoyoColor.Accent, selected = range == 30)
            }
        }
        val u = ui ?: return@Column
        Spacer(Modifier.height(24.dp))
        if (u.nights.isEmpty()) {
            Text("아직 기록이 없어요", style = type.section, color = GoyoColor.Text)
            Text("오늘 밤 측정하면 아침에 첫 기록이 생겨요", style = type.body, color = GoyoColor.Text2)
            return@Column
        }
        Text("${u.days}일 평균", style = type.body, color = GoyoColor.Text2)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${u.average}", style = type.displayTitle.copy(fontSize = type.displayTitle.fontSize * 1.25f, lineHeight = type.displayTitle.lineHeight * 1.2f), color = GoyoColor.Accent)
            Text("점", style = type.section, color = GoyoColor.Text2, modifier = Modifier.padding(start = 6.dp, bottom = 14.dp).weight(1f))
            u.best?.let { b ->
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 12.dp)) {
                    Text("가장 조용한 밤", style = type.bodySmall, color = GoyoColor.Text2)
                    Text("${Labels.dateShort(b.date)} · ${b.summary.score}점", style = type.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = GoyoColor.Accent)
                }
            }
        }
        u.compare?.let { c ->
            Spacer(Modifier.height(8.dp))
            Text(
                "${HistoryViewModel.tagNightLabel(c.tag)} 평균 ${c.withAvg}점 · 그 외 ${c.withoutAvg}점",
                style = type.body.copy(fontWeight = FontWeight.SemiBold),
                color = GoyoColor.Text,
            )
        }
        Spacer(Modifier.height(20.dp))
        ScoreBars(u.nights, u.average ?: 0, u.best)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Labels.dateShort(u.nights.first().date), style = type.caption, color = GoyoColor.Text2)
            Text(Labels.dateShort(u.nights.last().date), style = type.caption, color = GoyoColor.Text2)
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
    val latest = nights.lastOrNull()
    Canvas(
        Modifier.fillMaxWidth().height(190.dp).semantics {
            contentDescription = "점수 그래프, 평균 ${average}점. " + nights.joinToString { "${Labels.dateShort(it.date)} ${it.summary.score}점" }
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
            drawRoundRect(
                if (hot) GoyoColor.Accent else GoyoColor.Accent35,
                Offset(i * slot + (slot - bw) / 2, top),
                Size(bw, size.height - top),
                CornerRadius(2.dp.toPx()),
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
            Text("코골이 ${s.snoreMinutes}분", style = type.bodySmall, color = GoyoColor.Text2)
        }
        Text("${s.score}", style = type.numberMedium, color = if (best) GoyoColor.Accent else GoyoColor.Text)
        Text("점", style = type.label, color = GoyoColor.Text2, modifier = Modifier.padding(start = 2.dp, top = 10.dp))
    }
}
