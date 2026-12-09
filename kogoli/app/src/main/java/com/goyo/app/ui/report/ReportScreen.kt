package com.goyo.app.ui.report

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.goyo.app.R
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import com.goyo.app.data.ClipStatus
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
import com.goyo.app.ui.measure.findActivity

/** 05 아침 리포트, 05a 측정 끊긴 밤 */
@Composable
fun ReportScreen(onBack: () -> Unit, onOpenSounds: (Long) -> Unit = {}, vm: ReportViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val showNativeAd by vm.showNativeAd.collectAsStateWithLifecycle()
    val offerPaywall by vm.offerPaywall.collectAsStateWithLifecycle()
    val billing by vm.billingState.collectAsStateWithLifecycle()
    val u = ui ?: return
    val night = u.night
    val s = night.summary
    val type = LocalGoyoType.current
    val context = LocalContext.current
    val dateLabel = Labels.dateLong(night.date)
    var reportRep by remember { mutableStateOf<Rep?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addingTag by remember { mutableStateOf(false) }

    val start = s.baseStartMs
    val end = s.baseEndMs
    val events = night.detail.events.filter { !it.notSnore }.map { com.goyo.app.report.EventIn(it.id, it.startAt, it.endAt, it.intensity, it.peakDb) }
    val gaps = night.detail.interruptions.map { it.startAt to (it.endAt ?: end) }
    val bins = NightCalc.timeline(start, end, events, gaps, bins = 60)
    val interrupted = s.interruptedMinutes >= 1.0
    val playingAt = player.clip?.takeIf { it.sessionId == night.id }?.let { it.startAt + 3_000 + player.positionMs.coerceAtMost(7_000) }

    fun playNear(t: Long) {
        // 고른 시각에서 가장 가까운 저장된 소리(15분 안)
        val clip = u.playableClips.minByOrNull { kotlin.math.abs(it.startAt + 3_000 - t) }
        if (clip != null && kotlin.math.abs(clip.startAt + 3_000 - t) < 15 * 60_000) {
            vm.play(clip)
        } else {
            android.widget.Toast.makeText(context, R.string.report_no_clip_near, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val scroll = rememberScrollState()
    // 결제 안내는 리포트를 끝까지 본 뒤에(처음부터 점수를 가리지 않게)
    var readBottom by remember { mutableStateOf(false) }
    LaunchedEffect(scroll.value, scroll.maxValue) {
        if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue - 80) readBottom = true
    }
    Column(Modifier.fillMaxSize().background(GoyoColor.Black).verticalScroll(scroll)) {
        if (!interrupted) {
            Cover(night, bins, u.representatives, onBack)
            ScoreBlock(s.score, s.quiet, u.delta, u.deltaFromYesterday)
            Column(Modifier.padding(horizontal = ScreenPadding)) {
                Spacer(Modifier.height(28.dp))
                Row(Modifier.fillMaxWidth()) {
                    StatColumn(stringResource(R.string.report_snoring), "${s.snoreMinutes}", stringResource(R.string.unit_min), Modifier.weight(1f))
                    StatColumn(stringResource(R.string.report_ratio), "${s.ratioPercent}", "%", Modifier.weight(1f))
                    StatColumn(stringResource(R.string.report_loudest), s.loudestAt?.let { Formats.clockBig(it) } ?: "-", null, Modifier.weight(1f), valueColor = GoyoColor.Accent)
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
                Text(stringResource(R.string.report_whole_night), style = type.section.copy(fontSize = type.section.fontSize * 1.2f), color = GoyoColor.Text, modifier = Modifier.weight(1f))
                if (u.playableClips.isNotEmpty()) Text(stringResource(R.string.report_tap_to_listen), style = type.caption, color = GoyoColor.Text2)
            }
            Spacer(Modifier.height(8.dp))
            Timeline(bins, start, end, playingAt, u.playableClips.map { it.startAt + 3_000 }, onPick = ::playNear)

            if (interrupted) {
                Spacer(Modifier.height(28.dp))
                Row(Modifier.fillMaxWidth()) {
                    StatColumn(stringResource(R.string.report_snoring), "${s.snoreMinutes}", stringResource(R.string.unit_min), Modifier.weight(1f))
                    StatColumn(stringResource(R.string.report_measured), Labels.hoursMinutes(s.baseMinutes), null, Modifier.weight(1f))
                    StatColumn(stringResource(R.string.report_interrupted), "${s.interruptedMinutes.toInt()}", stringResource(R.string.unit_min), Modifier.weight(1f), valueColor = GoyoColor.Accent)
                }
            }

            Spacer(Modifier.height(32.dp))
            TagCard(u.tags, u.selectedTags, onToggle = vm::toggleTag, onAdd = { addingTag = true })

            // 카드 광고: 태그와 대표 소리 사이(낮에만, 광고 제거를 사면 없음)
            if (showNativeAd) {
                Spacer(Modifier.height(24.dp))
                NativeAdCard(vm::loadNativeAd)
            }

            if (u.representatives.isNotEmpty()) {
                Spacer(Modifier.height(32.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.report_reps), style = type.section.copy(fontSize = type.section.fontSize * 1.2f), color = GoyoColor.Text, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.report_reps_order), style = type.caption, color = GoyoColor.Text2)
                }
                Spacer(Modifier.height(8.dp))
                u.representatives.forEachIndexed { i, rep ->
                    RepresentativeRow(
                        rank = i + 1,
                        rep = rep,
                        playing = rep.clip != null && player.clip?.id == rep.clip.id && player.playing,
                        onPlay = { rep.clip?.let { vm.play(it) } },
                        onLongPress = { reportRep = rep },
                    )
                    Divider()
                }
                Text(stringResource(R.string.report_reps_hint), style = type.caption, color = GoyoColor.Text2, modifier = Modifier.padding(top = 10.dp))
                // 소리가 언제 지워지는지 미리 알려 줌(나중에 열었을 때 갑자기 없어진 것처럼 보이지 않게)
                u.keepUntil?.let {
                    Text(stringResource(R.string.report_keep_until, Labels.dateShort(it)), style = type.caption, color = GoyoColor.Text2, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (u.playableClips.isNotEmpty()) {
                // 모든 소리를 듣고 코골이 맞음/아님 표시(라벨 → 학습 데이터)
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, GoyoColor.Accent, RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { onOpenSounds(night.id) }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pluralStringResource(R.plurals.report_listen_all, u.playableClips.size, u.playableClips.size), style = type.section, color = GoyoColor.Accent)
                        Text(stringResource(R.string.report_label_hint), style = type.caption, color = GoyoColor.Text2)
                    }
                    Icon(GoyoIcon.CHEVRON_RIGHT, GoyoColor.Accent, size = 20.dp)
                }
            }
            Spacer(Modifier.height(40.dp))
            // 잘못 켠 밤·시험한 밤을 지울 수 있게
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { confirmDelete = true }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.report_delete_night), style = type.bodySmall, color = GoyoColor.Text2) }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (offerPaywall && readBottom) {
        LaunchedEffect(Unit) { vm.markPaywallShown() }
        com.goyo.app.ui.components.PaywallSheet(
            price = billing.price.ifEmpty { stringResource(R.string.price_fallback) },
            onBuy = { context.findActivity()?.let(vm::purchase) },
            onRestore = vm::restore,
            onDismiss = vm::dismissPaywall,
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = { TextButton({ confirmDelete = false; vm.deleteNight(onBack) }) { Text(stringResource(R.string.report_delete), color = GoyoColor.Accent) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
            title = { Text(stringResource(R.string.report_delete_title), style = type.section, color = GoyoColor.Text) },
            text = { Text(stringResource(R.string.report_delete_text), style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
    }

    reportRep?.let { rep ->
        AlertDialog(
            onDismissRequest = { reportRep = null },
            confirmButton = { TextButton({ vm.reportNotSnore(rep); reportRep = null }) { Text(stringResource(R.string.report_not_snore), color = GoyoColor.Accent) } },
            dismissButton = { TextButton({ reportRep = null }) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
            title = { Text(stringResource(R.string.report_not_snore_title), style = type.section, color = GoyoColor.Text) },
            text = { Text(stringResource(R.string.report_not_snore_text, Formats.clock(rep.event.startAt)), style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
    }
    if (addingTag) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingTag = false },
            confirmButton = { TextButton({ vm.addCustomTag(text); addingTag = false }) { Text(stringResource(R.string.report_add), color = GoyoColor.Accent) } },
            dismissButton = { TextButton({ addingTag = false }) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
            title = { Text(stringResource(R.string.report_add_tag_title), style = type.section, color = GoyoColor.Text) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(12) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.report_add_tag_hint), color = GoyoColor.Text2) },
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
private fun Cover(night: Night, bins: List<NightCalc.Bin>, reps: List<Rep>, onBack: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    Column(Modifier.fillMaxWidth().background(GoyoColor.Accent).statusBarsPadding().padding(horizontal = ScreenPadding)) {
        Spacer(Modifier.height(8.dp))
        IconButton(GoyoIcon.BACK, stringResource(R.string.back), GoyoColor.Black, onBack, Modifier.padding(start = 0.dp))
        Text(Labels.dateShort(night.date), style = type.displayTitle, color = GoyoColor.Black)
        Text(
            stringResource(R.string.report_night_of, Labels.weekday(night.date), Formats.range(s.baseStartMs, s.baseEndMs)),
            style = type.section.copy(fontWeight = FontWeight.Bold),
            color = GoyoColor.Black,
        )
        // 그날 파형 + 망점 그림 + 큰 소리 순서 번호
        val coverDesc = stringResource(R.string.report_cover_desc)
        val repBins = reps.mapIndexed { i, r -> i + 1 to bins.indexOfFirst { b -> r.event.startAt in b.startMs until b.endMs } }
        Box(Modifier.fillMaxWidth().height(COVER_HEIGHT).semantics { contentDescription = coverDesc }) {
            Canvas(Modifier.fillMaxSize()) {
                val art = if (s.score != null) nightArtFor(s.score).toShape() else ArtShape.CLOUD
                val artW = size.width * 0.27f
                drawHalftone(art, Rect(Offset(size.width / 2 - artW / 2, 10.dp.toPx()), Size(artW, artW)))
                val baseY = size.height - 12.dp.toPx()
                // 아래 타임라인에 자세한 그래프가 있으니 커버 파형은 대략적인 흐름만(낮게)
                val maxH = COVER_WAVE_MAX.toPx()
                val w = size.width / bins.size
                bins.forEachIndexed { i, b ->
                    val h = barHeight(b) * maxH
                    drawRect(GoyoColor.Black, Offset(i * w + w * 0.2f, baseY - h), Size(w * 0.6f, h))
                }
            }
            // 순위 숫자가 가까이 붙으면 겹치지 않게 위로 한 줄씩 올림(왼쪽부터)
            val coverWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
            val minGap = 24.dp / coverWidth
            val placed = mutableListOf<Pair<Float, Int>>() // 위치, 줄
            repBins.filter { it.second >= 0 }.sortedBy { it.second }.forEach { (rank, idx) ->
                val frac = (idx + 0.5f) / bins.size
                var level = 0
                while (placed.any { (f, l) -> l == level && kotlin.math.abs(f - frac) < minGap }) level++
                placed += frac to level
                val h = barHeight(bins[idx])
                Text(
                    "$rank",
                    style = type.section.copy(fontSize = type.section.fontSize * 1.3f),
                    color = GoyoColor.Black,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 12.dp + COVER_WAVE_MAX * h + 2.dp + RANK_ROW * level)
                        .fractionalOffset(frac),
                )
            }
        }
    }
}

private val COVER_HEIGHT = 186.dp
private val COVER_WAVE_MAX = 34.dp
/** 겹치는 순위 숫자를 올릴 한 줄 높이 */
private val RANK_ROW = 24.dp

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
private fun ScoreBlock(score: Int?, quiet: Boolean, delta: Int?, fromYesterday: Boolean) {
    val type = LocalGoyoType.current
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding).padding(top = 28.dp)) {
        Text(stringResource(R.string.report_quiet_score), style = type.section, color = GoyoColor.Accent)
        Spacer(Modifier.height(8.dp))
        if (score == null) {
            Text(stringResource(R.string.report_short_title), style = type.screenTitle, color = GoyoColor.Accent)
            Text(stringResource(R.string.report_short_text), style = type.body, color = GoyoColor.Text2)
            return
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$score", style = type.reportScore, color = GoyoColor.Accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.padding(bottom = 10.dp)) {
                val line = when {
                    quiet -> stringResource(R.string.report_quiet_night)
                    delta == null -> null
                    delta > 0 -> stringResource(if (fromYesterday) R.string.report_better_yesterday else R.string.report_better_last, delta)
                    delta < 0 -> stringResource(if (fromYesterday) R.string.report_worse_yesterday else R.string.report_worse_last, -delta)
                    else -> stringResource(if (fromYesterday) R.string.report_same_yesterday else R.string.report_same_last)
                }
                if (line != null) Text(line, style = type.section, color = GoyoColor.Text)
                Text(stringResource(R.string.report_score_hint), style = type.caption, color = GoyoColor.Text2)
            }
        }
    }
}

/**
 * 밤 전체 타임라인. 손가락으로 누르거나 좌우로 밀어서 시각을 고르면, 가장 가까운 저장된 소리를 재생합니다.
 * 막대 아래 점은 들을 수 있는 소리가 있는 곳입니다. 터치 영역은 막대보다 넓게 잡습니다.
 */
@Composable
private fun Timeline(
    bins: List<NightCalc.Bin>,
    start: Long,
    end: Long,
    playingAt: Long?,
    clipTimes: List<Long>,
    onPick: (Long) -> Unit,
) {
    val type = LocalGoyoType.current
    var scrubAt by remember { mutableStateOf<Long?>(null) }
    val shown = scrubAt ?: playingAt?.takeIf { it in start..end }
    fun timeAt(x: Float, width: Int): Long = start + ((end - start) * (x / width).coerceIn(0f, 1f)).toLong()
    val timelineDesc = stringResource(R.string.report_timeline_desc)
    Box(
        Modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = timelineDesc }
            .pointerInput(bins) { detectTapGestures { pos -> onPick(timeAt(pos.x, size.width)) } }
            .pointerInput(bins) {
                detectHorizontalDragGestures(
                    onDragStart = { pos -> scrubAt = timeAt(pos.x, size.width) },
                    onDragEnd = { scrubAt?.let(onPick); scrubAt = null },
                    onDragCancel = { scrubAt = null },
                ) { change, _ -> scrubAt = timeAt(change.position.x, size.width) }
            },
    ) {
        Canvas(Modifier.fillMaxSize().padding(top = 36.dp)) {
            val dotsH = 14.dp.toPx()
            val maxH = size.height - dotsH
            val w = size.width / bins.size
            val selected = shown?.let { t -> bins.indexOfFirst { t in it.startMs until it.endMs } } ?: -1
            bins.forEachIndexed { i, b ->
                if (!b.interrupted) {
                    val h = barHeight(b) * maxH
                    val alpha = if (i == selected) 1f else SnoreOpacityFor(b.intensity)
                    drawRect(GoyoColor.Accent.copy(alpha = alpha), Offset(i * w + w * 0.15f, maxH - h), Size(w * 0.7f, h))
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
                clipRect(x, 0f, x + bw, maxH, ClipOp.Intersect) {
                    var k = -maxH
                    while (k < bw) {
                        drawLine(GoyoColor.Accent35, Offset(x + k, maxH), Offset(x + k + maxH, 0f), 3.dp.toPx())
                        k += 9.dp.toPx()
                    }
                }
                drawRoundRect(GoyoColor.Accent, Offset(x, 0f), Size(bw, maxH), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                i = j + 1
            }
            // 들을 수 있는 소리 위치
            clipTimes.filter { it in start..end }.forEach { t ->
                val x = size.width * (t - start).toFloat() / (end - start)
                drawCircle(GoyoColor.Accent, 2.5.dp.toPx(), Offset(x, maxH + dotsH / 2 + 2.dp.toPx()))
            }
            if (shown != null) {
                val px = size.width * (shown - start).toFloat() / (end - start)
                drawLine(GoyoColor.Text, Offset(px, -8.dp.toPx()), Offset(px, maxH), 2.dp.toPx())
            }
        }
        if (shown != null) {
            val frac = (shown - start).toFloat() / (end - start)
            Box(Modifier.layoutOffsetFraction(frac)) {
                Text(
                    Formats.clock(shown),
                    style = type.label,
                    color = GoyoColor.Black,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(GoyoColor.Text).padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (k in 0..3) Text(Formats.clock(start + (end - start) * k / 3), style = type.caption, color = GoyoColor.Text2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagCard(tags: List<String>, selected: Set<String>, onToggle: (String, Boolean) -> Unit, onAdd: () -> Unit) {
    val type = LocalGoyoType.current
    Column(
        Modifier.fillMaxWidth().border(1.5.dp, GoyoColor.BorderMuted, RoundedCornerShape(20.dp)).padding(20.dp),
    ) {
        Text(stringResource(R.string.report_tags_title), style = type.section.copy(fontSize = type.section.fontSize * 1.15f), color = GoyoColor.Text)
        Text(stringResource(R.string.report_tags_hint), style = type.bodySmall, color = GoyoColor.Text2)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { t ->
                val on = t in selected
                TagChip(t, on, onClick = { onToggle(t, on) })
            }
            TagChip(stringResource(R.string.report_add_tag), false, onClick = onAdd)
        }
    }
}

/** 소리가 없는 이유 */
@Composable
private fun noClipReason(rep: Rep): String = stringResource(when (rep.event.clipStatus) {
    // 저장했던 소리가 없음: 보관 기간이 지났거나, 백업으로 새 폰에 옮겨 와서(소리는 백업하지 않음)
    ClipStatus.SAVED -> R.string.noclip_saved
    ClipStatus.SPEECH -> R.string.noclip_speech
    ClipStatus.OFF -> R.string.noclip_off
    ClipStatus.LOW_STORAGE -> R.string.noclip_storage
    else -> R.string.noclip_none
})

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RepresentativeRow(rank: Int, rep: Rep, playing: Boolean, onPlay: () -> Unit, onLongPress: () -> Unit) {
    val type = LocalGoyoType.current
    val clip = rep.clip
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onPlay, onLongClick = onLongPress, onLongClickLabel = stringResource(R.string.report_report_not_snore))
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$rank", style = type.screenTitle, color = if (rank == 1) GoyoColor.Accent else GoyoColor.Text2, modifier = Modifier.width(52.dp))
        Column(Modifier.weight(1f)) {
            Text(Formats.clock(rep.event.startAt), style = type.numberMedium.copy(fontSize = type.numberMedium.fontSize * 0.8f), color = GoyoColor.Accent)
            Text(
                (if (clip != null) "${Labels.intensity(androidx.compose.ui.platform.LocalContext.current, rep.event.intensity)} · ${Labels.clipLengthText(androidx.compose.ui.platform.LocalContext.current, clip.durationMs)}" else "${Labels.intensity(androidx.compose.ui.platform.LocalContext.current, rep.event.intensity)} · ${noClipReason(rep)}") +
                    if (rep.event.userLabel == com.goyo.app.data.SnoreLabel.SNORE) stringResource(R.string.report_marked_snore) else "",
                style = type.bodySmall,
                color = GoyoColor.Text2,
            )
        }
        if (clip != null) PlayButton(playing, onPlay, if (playing) stringResource(R.string.pause) else stringResource(R.string.play_sound, Formats.clock(rep.event.startAt)))
    }
}

@Composable
private fun InterruptedHeader(night: Night, onBack: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = ScreenPadding)) {
        Spacer(Modifier.height(8.dp))
        IconButton(GoyoIcon.BACK, stringResource(R.string.back), GoyoColor.Text, onBack)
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
                Text(stringResource(R.string.report_night_of, Labels.weekday(night.date), Formats.range(s.baseStartMs, s.baseEndMs)), style = type.body, color = GoyoColor.Text2)
                Text(stringResource(R.string.report_quiet_score), style = type.bodySmall.copy(fontWeight = FontWeight.Bold), color = GoyoColor.Accent)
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
        DiamondSign(stringResource(R.string.gap_sign_1), stringResource(R.string.gap_sign_2))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.gap_title, Formats.range(longest.startAt, longest.endAt ?: s.baseEndMs)),
                style = type.section.copy(fontSize = type.section.fontSize * 1.1f),
                color = GoyoColor.Text,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.gap_text, Labels.hoursMinutesText(androidx.compose.ui.platform.LocalContext.current, s.baseMinutes)) + " " +
                    if (onlyPaused) stringResource(R.string.gap_paused) else stringResource(R.string.gap_battery),
                style = type.bodySmall,
                color = GoyoColor.Text2,
            )
            if (!onlyPaused) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onBatterySettings).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.gap_fix), style = type.bodySmall.copy(fontWeight = FontWeight.ExtraBold), color = GoyoColor.Accent)
                    Spacer(Modifier.width(6.dp))
                    Icon(GoyoIcon.ARROW_RIGHT, GoyoColor.Accent, size = 16.dp)
                }
            }
        }
    }
}
