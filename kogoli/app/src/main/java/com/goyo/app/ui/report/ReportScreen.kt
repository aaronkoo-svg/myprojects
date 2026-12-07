package com.goyo.app.ui.report

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.data.ClipEntity
import com.goyo.app.data.InterruptionCause
import com.goyo.app.data.Night
import com.goyo.app.report.NightCalc
import com.goyo.app.report.SnoreOpacityFor
import com.goyo.app.ui.Labels
import com.goyo.app.ui.components.ArtShape
import com.goyo.app.ui.components.DiamondSign
import com.goyo.app.ui.components.Divider
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.Icon
import com.goyo.app.ui.components.IconButton
import com.goyo.app.ui.components.PlayButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.StatColumn
import com.goyo.app.ui.components.TagChip
import com.goyo.app.ui.components.drawHalftone
import com.goyo.app.ui.components.toShape
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.app.ui.theme.nightArtFor
import com.goyo.app.util.Formats

/** 05 아침 리포트, 05a 측정 끊긴 밤 */
@Composable
fun ReportScreen(onBack: () -> Unit, vm: ReportViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val u = ui ?: return
    val night = u.night
    val s = night.summary
    val type = LocalGoyoType.current
    val context = LocalContext.current
    val dateLabel = Labels.dateLong(night.date)
    var reportClip by remember { mutableStateOf<ClipEntity?>(null) }
    var addingTag by remember { mutableStateOf(false) }

    val start = s.baseStartMs
    val end = s.baseEndMs
    val events = night.detail.events.filter { !it.notSnore }.map { com.goyo.app.report.EventIn(it.id, it.startAt, it.endAt, it.intensity, it.peakDb) }
    val gaps = night.detail.interruptions.map { it.startAt to (it.endAt ?: end) }
    val bins = NightCalc.timeline(start, end, events, gaps, bins = 60)
    val interrupted = s.interruptedMinutes >= 1.0
    val playingAt = player.clip?.takeIf { it.sessionId == night.id }?.let { it.startAt + 3_000 + player.positionMs.coerceAtMost(7_000) }

    fun playNear(t: Long) {
        val clip = night.detail.clips
            .filter { c -> night.detail.events.none { it.id == c.eventId && it.notSnore } }
            .minByOrNull { kotlin.math.abs(it.startAt + 3_000 - t) }
        if (clip != null && kotlin.math.abs(clip.startAt + 3_000 - t) < 5 * 60_000) vm.play(clip, dateLabel)
    }

    Column(Modifier.fillMaxSize().background(GoyoColor.Black).verticalScroll(rememberScrollState())) {
        if (!interrupted) {
            Cover(night, bins, u.representatives, onBack)
            ScoreBlock(s.score, s.quiet, u.delta)
            Column(Modifier.padding(horizontal = ScreenPadding)) {
                Spacer(Modifier.height(28.dp))
                Row(Modifier.fillMaxWidth()) {
                    StatColumn("코골이", "${s.snoreMinutes}", "분", Modifier.weight(1f))
                    StatColumn("밤의 비율", "${s.ratioPercent}", "%", Modifier.weight(1f))
                    StatColumn("가장 큰 소리", s.loudestAt?.let { Formats.clock(it) } ?: "-", null, Modifier.weight(1f), valueColor = GoyoColor.Accent)
                }
            }
        } else {
            InterruptedHeader(night, onBack)
            Column(Modifier.padding(horizontal = ScreenPadding)) {
                Spacer(Modifier.height(24.dp))
                InterruptedCard(night) { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        }

        Column(Modifier.padding(horizontal = ScreenPadding)) {
            Spacer(Modifier.height(36.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("밤 전체", style = type.section.copy(fontSize = type.section.fontSize * 1.2f), color = GoyoColor.Text, modifier = Modifier.weight(1f))
                if (night.detail.clips.isNotEmpty()) Text("밝은 구간을 눌러 들어보세요", style = type.caption, color = GoyoColor.Text2)
            }
            Spacer(Modifier.height(16.dp))
            Timeline(bins, start, end, playingAt, onTap = ::playNear)

            if (interrupted) {
                Spacer(Modifier.height(28.dp))
                Row(Modifier.fillMaxWidth()) {
                    StatColumn("코골이", "${s.snoreMinutes}", "분", Modifier.weight(1f))
                    StatColumn("측정된 시간", Labels.hoursMinutes(s.baseMinutes), null, Modifier.weight(1f))
                    StatColumn("끊긴 시간", "${s.interruptedMinutes.toInt()}", "분", Modifier.weight(1f), valueColor = GoyoColor.Accent)
                }
            }

            Spacer(Modifier.height(32.dp))
            TagCard(u.tags, u.selectedTags, onToggle = vm::toggleTag, onAdd = { addingTag = true })

            if (u.representatives.isNotEmpty()) {
                Spacer(Modifier.height(32.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("대표 소리", style = type.section.copy(fontSize = type.section.fontSize * 1.2f), color = GoyoColor.Text, modifier = Modifier.weight(1f))
                    Text("큰 소리 순", style = type.caption, color = GoyoColor.Text2)
                }
                Spacer(Modifier.height(8.dp))
                u.representatives.forEachIndexed { i, clip ->
                    RepresentativeRow(
                        rank = i + 1,
                        clip = clip,
                        playing = player.clip?.id == clip.id && player.playing,
                        onPlay = { vm.play(clip, dateLabel) },
                        onLongPress = { reportClip = clip },
                    )
                    Divider()
                }
                Text("길게 누르면 코골이가 아닌 소리를 뺄 수 있어요", style = type.caption, color = GoyoColor.Text2, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    reportClip?.let { clip ->
        AlertDialog(
            onDismissRequest = { reportClip = null },
            confirmButton = { TextButton({ vm.reportNotSnore(clip); reportClip = null }) { Text("코골이 아님", color = GoyoColor.Accent) } },
            dismissButton = { TextButton({ reportClip = null }) { Text("취소", color = GoyoColor.Text2) } },
            title = { Text("코골이가 아니었나요?", style = type.section, color = GoyoColor.Text) },
            text = { Text("${Formats.clock(clip.startAt + 3_000)} 소리를 코골이 기록에서 빼고 점수를 다시 계산해요.", style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
    }
    if (addingTag) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingTag = false },
            confirmButton = { TextButton({ vm.addCustomTag(text); addingTag = false }) { Text("추가", color = GoyoColor.Accent) } },
            dismissButton = { TextButton({ addingTag = false }) { Text("취소", color = GoyoColor.Text2) } },
            title = { Text("태그 직접 추가", style = type.section, color = GoyoColor.Text) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(12) },
                    singleLine = true,
                    placeholder = { Text("예: 운동함", color = GoyoColor.Text2) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoyoColor.Accent,
                        cursorColor = GoyoColor.Accent,
                        focusedTextColor = GoyoColor.Text,
                        unfocusedTextColor = GoyoColor.Text,
                    ),
                )
            },
            containerColor = GoyoColor.Surface,
        )
    }
}

@Composable
private fun Cover(night: Night, bins: List<NightCalc.Bin>, reps: List<ClipEntity>, onBack: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    Column(Modifier.fillMaxWidth().background(GoyoColor.Accent).statusBarsPadding().padding(horizontal = ScreenPadding)) {
        Spacer(Modifier.height(8.dp))
        IconButton(GoyoIcon.BACK, "뒤로", GoyoColor.Black, onBack, Modifier.padding(start = 0.dp))
        Text(Labels.dateShort(night.date), style = type.displayTitle, color = GoyoColor.Black)
        Text(
            "${Labels.weekday(night.date)} 밤 · ${Formats.range(s.baseStartMs, s.baseEndMs)}",
            style = type.section.copy(fontWeight = FontWeight.Bold),
            color = GoyoColor.Black,
        )
        // 그날 파형 + 망점 그림 + 큰 소리 순서 번호
        val repBins = reps.mapIndexed { i, c -> i + 1 to bins.indexOfFirst { b -> c.startAt + 3_000 in b.startMs until b.endMs } }
        Box(Modifier.fillMaxWidth().height(230.dp).semantics { contentDescription = "밤 파형과 커버 그림" }) {
            Canvas(Modifier.fillMaxSize()) {
                val art = if (s.score != null) nightArtFor(s.score).toShape() else ArtShape.CLOUD
                val artW = size.width * 0.27f
                drawHalftone(art, Rect(Offset(size.width / 2 - artW / 2, 10.dp.toPx()), Size(artW, artW)))
                val baseY = size.height - 12.dp.toPx()
                val maxH = size.height * 0.36f
                val w = size.width / bins.size
                bins.forEachIndexed { i, b ->
                    val h = barHeight(b) * maxH
                    drawRect(GoyoColor.Black, Offset(i * w + w * 0.2f, baseY - h), Size(w * 0.6f, h))
                }
            }
            repBins.forEach { (rank, idx) ->
                if (idx >= 0) {
                    val frac = (idx + 0.5f) / bins.size
                    val h = barHeight(bins[idx])
                    Text(
                        "$rank",
                        style = type.section.copy(fontSize = type.section.fontSize * 1.3f),
                        color = GoyoColor.Black,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = (12 + h * 83 + 4).dp)
                            .padding(start = 0.dp)
                            .fractionalOffset(frac),
                    )
                }
            }
        }
    }
}

private fun barHeight(b: NightCalc.Bin): Float = when (b.intensity) {
    null -> 0.06f + ((b.startMs / 60_000) % 3) * 0.02f
    com.goyo.detector.Intensity.LOW -> 0.35f
    com.goyo.detector.Intensity.MID -> 0.65f
    com.goyo.detector.Intensity.HIGH -> 1f
}

/** 자식을 부모 너비의 [frac] 지점에 둡니다 */
private fun Modifier.fractionalOffset(frac: Float): Modifier = this.then(
    Modifier.layoutOffsetFraction(frac),
)

private fun Modifier.layoutOffsetFraction(frac: Float): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minWidth = 0))
        layout(constraints.maxWidth, p.height) {
            p.place((constraints.maxWidth * frac - p.width / 2).toInt(), 0)
        }
    },
)

@Composable
private fun ScoreBlock(score: Int?, quiet: Boolean, delta: Int?) {
    val type = LocalGoyoType.current
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding).padding(top = 28.dp)) {
        Text("조용함 점수", style = type.section, color = GoyoColor.Accent)
        Spacer(Modifier.height(8.dp))
        if (score == null) {
            Text("측정 시간이 짧아요", style = type.screenTitle, color = GoyoColor.Accent)
            Text("1시간 이상 측정하면 점수를 드려요", style = type.body, color = GoyoColor.Text2)
            return
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$score", style = type.reportScore, color = GoyoColor.Accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.padding(bottom = 10.dp)) {
                val line = when {
                    quiet -> "조용한 밤이었어요"
                    delta == null -> null
                    delta > 0 -> "어제보다 ${delta}점 더 조용했어요"
                    delta < 0 -> "어제보다 ${-delta}점 덜 조용했어요"
                    else -> "어제와 같은 점수예요"
                }
                if (line != null) Text(line, style = type.section, color = GoyoColor.Text)
                Text("100에 가까울수록 조용한 밤", style = type.caption, color = GoyoColor.Text2)
            }
        }
    }
}

@Composable
private fun Timeline(bins: List<NightCalc.Bin>, start: Long, end: Long, playingAt: Long?, onTap: (Long) -> Unit) {
    val type = LocalGoyoType.current
    Box(Modifier.fillMaxWidth().height(150.dp)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(top = 34.dp)
                .semantics { contentDescription = "밤 전체 타임라인. 밝은 막대가 코골이" }
                .pointerInput(bins) {
                    detectTapGestures { pos ->
                        val frac = (pos.x / size.width).coerceIn(0f, 1f)
                        onTap(start + ((end - start) * frac).toLong())
                    }
                },
        ) {
            val w = size.width / bins.size
            val maxH = size.height
            // 막대
            bins.forEachIndexed { i, b ->
                if (!b.interrupted) {
                    val h = barHeight(b) * maxH
                    drawRect(GoyoColor.Accent.copy(alpha = SnoreOpacityFor(b.intensity)), Offset(i * w + w * 0.18f, maxH - h), Size(w * 0.64f, h))
                }
            }
            // 끊긴 구간: 이어진 칸을 빗금 상자 하나로
            var i = 0
            while (i < bins.size) {
                if (!bins[i].interrupted) { i++; continue }
                var j = i
                while (j + 1 < bins.size && bins[j + 1].interrupted) j++
                val x = i * w
                val bw = (j - i + 1) * w
                val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                clipRect(x, 0f, x + bw, maxH, ClipOp.Intersect) {
                    var k = -maxH
                    while (k < bw) {
                        drawLine(GoyoColor.Accent35, Offset(x + k, maxH), Offset(x + k + maxH, 0f), 3.dp.toPx())
                        k += 9.dp.toPx()
                    }
                }
                drawRoundRect(GoyoColor.Accent, Offset(x, 0f), Size(bw, maxH), r, style = Stroke(1.5.dp.toPx()))
                i = j + 1
            }
            if (playingAt != null && playingAt in start..end) {
                val px = size.width * (playingAt - start).toFloat() / (end - start)
                drawLine(GoyoColor.Text, Offset(px, -8.dp.toPx()), Offset(px, maxH), 2.dp.toPx())
            }
        }
        if (playingAt != null && playingAt in start..end) {
            val frac = (playingAt - start).toFloat() / (end - start)
            Box(Modifier.layoutOffsetFraction(frac)) {
                Text(
                    Formats.clock(playingAt),
                    style = type.label,
                    color = GoyoColor.Black,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(GoyoColor.Text).padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 0..3) Text(Formats.clock(start + (end - start) * i / 3), style = type.caption, color = GoyoColor.Text2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagCard(tags: List<String>, selected: Set<String>, onToggle: (String, Boolean) -> Unit, onAdd: () -> Unit) {
    val type = LocalGoyoType.current
    Column(
        Modifier.fillMaxWidth().border(1.5.dp, GoyoColor.BorderMuted, RoundedCornerShape(20.dp)).padding(20.dp),
    ) {
        Text("어젯밤 어땠나요?", style = type.section.copy(fontSize = type.section.fontSize * 1.15f), color = GoyoColor.Text)
        Text("골라 두면 기록에서 비슷한 밤끼리 비교해 드려요", style = type.bodySmall, color = GoyoColor.Text2)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { t ->
                val on = t in selected
                TagChip(t, on, onClick = { onToggle(t, on) })
            }
            TagChip("+ 직접 추가", false, onClick = onAdd)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RepresentativeRow(rank: Int, clip: ClipEntity, playing: Boolean, onPlay: () -> Unit, onLongPress: () -> Unit) {
    val type = LocalGoyoType.current
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onPlay, onLongClick = onLongPress, onLongClickLabel = "코골이 아님 신고")
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$rank", style = type.screenTitle, color = if (rank == 1) GoyoColor.Accent else GoyoColor.Text2, modifier = Modifier.width(52.dp))
        Column(Modifier.weight(1f)) {
            Text(Formats.clock(clip.startAt + 3_000), style = type.numberMedium.copy(fontSize = type.numberMedium.fontSize * 0.8f), color = GoyoColor.Accent)
            Text("${Labels.intensity(clip.intensity)} · ${Labels.clipLength(clip.durationMs)}", style = type.bodySmall, color = GoyoColor.Text2)
        }
        PlayButton(playing, onPlay, if (playing) "일시정지" else "${Formats.clock(clip.startAt + 3_000)} 소리 재생")
    }
}

@Composable
private fun InterruptedHeader(night: Night, onBack: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = ScreenPadding)) {
        Spacer(Modifier.height(8.dp))
        IconButton(GoyoIcon.BACK, "뒤로", GoyoColor.Text, onBack)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)).background(GoyoColor.Accent)) {
                Canvas(Modifier.fillMaxSize()) {
                    val art = if (s.score != null) nightArtFor(s.score).toShape() else ArtShape.CLOUD
                    val d = size.width * 0.6f
                    drawHalftone(art, Rect(Offset(size.width - d * 0.9f, size.height - d * 0.9f), Size(d, d)))
                }
                Text(Labels.dateShort(night.date), style = type.numberMedium.copy(fontSize = type.numberMedium.fontSize * 0.75f), color = GoyoColor.Black, modifier = Modifier.padding(12.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text("${Labels.weekday(night.date)} 밤 · ${Formats.range(s.baseStartMs, s.baseEndMs)}", style = type.body, color = GoyoColor.Text2)
                Text("조용함 점수", style = type.bodySmall.copy(fontWeight = FontWeight.Bold), color = GoyoColor.Accent)
                Text(s.score?.toString() ?: "-", style = type.reportScore.copy(fontSize = type.reportScore.fontSize * 0.6f, lineHeight = type.reportScore.lineHeight * 0.6f), color = GoyoColor.Accent)
            }
        }
    }
}

@Composable
private fun InterruptedCard(night: Night, onBatterySettings: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    val longest = night.detail.interruptions.maxByOrNull { (it.endAt ?: s.baseEndMs) - it.startAt } ?: return
    val onlyPaused = night.detail.interruptions.all { it.cause == InterruptionCause.USER_PAUSED }
    Row(
        Modifier.fillMaxWidth().border(2.dp, GoyoColor.Accent, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DiamondSign("측정", "끊김")
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${Formats.range(longest.startAt, longest.endAt ?: s.baseEndMs)} 측정이 끊겼어요",
                style = type.section.copy(fontSize = type.section.fontSize * 1.1f),
                color = GoyoColor.Text,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "점수는 측정된 ${Labels.hoursMinutesKo(s.baseMinutes)}으로 계산했어요. " +
                    if (onlyPaused) "멈추기를 누른 동안은 측정하지 않았어요." else "폰의 절전 기능이 앱을 멈췄을 수 있어요.",
                style = type.bodySmall,
                color = GoyoColor.Text2,
            )
            if (!onlyPaused) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onBatterySettings).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("절전 예외 설정하기", style = type.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = GoyoColor.Accent)
                    Spacer(Modifier.width(6.dp))
                    Icon(GoyoIcon.ARROW_RIGHT, GoyoColor.Accent, size = 16.dp)
                }
            }
        }
    }
}
