package com.goyo.app.debug

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goyo.app.service.DetectedSnore
import com.goyo.app.service.MeasurePhase
import com.goyo.app.service.MeasureStatus
import com.goyo.app.service.WindowInfo
import com.goyo.app.ui.Labels
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.detector.DetectorConfig
import com.goyo.detector.Intensity
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 개발용 색(시험 화면에서만 씀) */
private object DebugColor {
    val Quiet = Color(0xFF2A2A2A)
    val NotSnore = Color(0xFF4A5568)
    val Snore = GoyoColor.Accent
    val Filtered = Color(0xFFFFA94D)
    val Speech = Color(0xFFFF7EB6)
    val Low = Color(0xFF6B6B6B)
    val Mid = Color(0xFFFFC857)
    val High = Color(0xFFFF6B6B)
}

/** 점수 색: 30% 미만 회색, 30~60% 노랑, 60% 이상 빨강 */
private fun scoreColor(v: Float): Color = when {
    v >= 0.6f -> DebugColor.High
    v >= 0.3f -> DebugColor.Mid
    else -> DebugColor.Low
}

private val clockSec = DateTimeFormatter.ofPattern("HH:mm:ss")
private fun hms(ms: Long) = clockSec.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/**
 * 실시간 감지 표시(개발용). 창(0.48초)마다 코골이·숨소리·다른 소리·말소리 점수와 판정을 보여 줍니다.
 */
@Composable
fun DetectionPanel(status: MeasureStatus) {
    val type = LocalGoyoType.current
    val d = status.debug
    val config = DetectorConfig(snoreThreshold = d.snoreThreshold, breathingMargin = d.breathingMargin, speechThreshold = d.speechThreshold, triggerCount = d.triggerCount)
    val last = d.windows.lastOrNull()
    val lastClassified = d.windows.lastOrNull { it.classified }

    // 코골이가 확정되면 1.5초 동안 카드가 라벤더로 번쩍
    var flash by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf(d.confirmed) }
    LaunchedEffect(d.confirmed) {
        if (d.confirmed > seen) {
            flash = true
            delay(1_500)
            flash = false
        }
        seen = d.confirmed
    }
    val bg by animateColorAsState(if (flash) GoyoColor.Accent else GoyoColor.Surface, tween(200), label = "flash")
    val fg = if (flash) GoyoColor.Black else GoyoColor.Text

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("실시간 감지", style = type.section, color = fg, modifier = Modifier.weight(1f))
            if (d.inSection) {
                Text(
                    "코골이 구간",
                    style = type.label,
                    color = GoyoColor.Black,
                    modifier = Modifier.clip(CircleShape).background(GoyoColor.Accent).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (flash) Text("코골이 확정!", style = type.numberMedium, color = GoyoColor.Black)

        // 지금 창의 판정
        val (label, color) = when {
            last == null -> "소리를 기다리는 중" to DebugColor.Quiet
            last.isSnore -> "코골이 소리" to DebugColor.Snore
            last.filtered -> "다른 소리로 거름" to DebugColor.Filtered
            last.isSpeech -> "말소리" to DebugColor.Speech
            !last.classified -> "조용함(AI 건너뜀)" to DebugColor.Quiet
            else -> "코골이 아님" to DebugColor.NotSnore
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(color).border(1.dp, GoyoColor.BorderMuted, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(label, style = type.section.copy(fontWeight = FontWeight.ExtraBold), color = if (flash) GoyoColor.Black else color.takeIf { it != DebugColor.Quiet } ?: GoyoColor.Text2)
            Spacer(Modifier.weight(1f))
            if (last != null) Text("%.0f dBFS".format(last.db), style = type.caption, color = if (flash) GoyoColor.Black else GoyoColor.Text2)
        }
        if (status.phase == MeasurePhase.STANDBY) {
            Text("대기 중에는 판정만 보여 주고 기록하지 않아요. 빠른 시험으로 켜면 기록까지 해요.", style = type.caption, color = if (flash) GoyoColor.Black else GoyoColor.Text2)
        }

        // 마지막으로 AI가 분류한 창의 점수
        Text(
            if (lastClassified == null) "아직 AI가 분류한 창이 없어요(조용하면 건너뜀)" else "마지막 AI 분류 ${hms(lastClassified.atMs)}",
            style = type.caption,
            color = if (flash) GoyoColor.Black else GoyoColor.Text2,
        )
        val w = lastClassified
        ScoreBar("코골이", w?.snoring ?: 0f, threshold = config.snoreThreshold, dark = flash)
        ScoreBar("숨소리", w?.breathing ?: 0f, dark = flash)
        ScoreBar("다른 소리", w?.other ?: 0f, dark = flash)
        ScoreBar("말소리", w?.speech ?: 0f, threshold = config.speechThreshold, dark = flash)
        if (w != null) {
            val gap = w.breathing - w.snoring
            val reason = when {
                w.snoring < config.snoreThreshold -> "코골이 ${pct(w.snoring)} < 기준 ${pct(config.snoreThreshold)}"
                w.other > w.snoring -> "다른 소리 ${pct(w.other)} > 코골이 ${pct(w.snoring)} → 거름"
                gap > config.breathingMargin -> "숨소리가 코골이보다 ${pct(gap)} 높음(기준 ${pct(config.breathingMargin)}) → 숨소리로 거름"
                else -> "코골이로 셈"
            }
            Text(reason, style = type.caption.copy(fontWeight = FontWeight.Bold), color = if (flash) GoyoColor.Black else GoyoColor.Text)
        }

        // 최근 40창(약 20초) 띠
        WindowStrip(d.windows)
        Legend(flash)

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Counter("AI 분류", "${d.classified}/${d.total}", flash)
            Counter("걸러짐", "${d.filtered}", flash)
            Counter("후보", "${d.candidates}", flash)
            Counter("확정", "${d.confirmed}", flash)
        }

        if (d.recent.isNotEmpty()) {
            Text("최근 코골이(30초 안에 ${d.triggerCount}번이면 확정)", style = type.caption, color = if (flash) GoyoColor.Black else GoyoColor.Text2)
            d.recent.forEach { RecentRow(it, flash) }
        }
    }
}

private fun pct(v: Float) = "${(v * 100).toInt()}%"

@Composable
private fun ScoreBar(label: String, value: Float, threshold: Float? = null, dark: Boolean) {
    val type = LocalGoyoType.current
    val textColor = if (dark) GoyoColor.Black else GoyoColor.Text
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "$label ${pct(value)}" }) {
        Text(label, style = type.caption, color = textColor, modifier = Modifier.width(64.dp))
        Canvas(Modifier.weight(1f).height(14.dp)) {
            val r = CornerRadius(4.dp.toPx())
            drawRoundRect(if (dark) Color(0x33000000) else DebugColor.Quiet, cornerRadius = r)
            drawRoundRect(scoreColor(value), size = Size(size.width * value.coerceIn(0f, 1f), size.height), cornerRadius = r)
            if (threshold != null) {
                val x = size.width * threshold
                drawLine(if (dark) Color.Black else GoyoColor.Text, Offset(x, -2f), Offset(x, size.height + 2f), 2.dp.toPx())
            }
        }
        Text(pct(value), style = type.caption.copy(fontWeight = FontWeight.Bold), color = if (dark) GoyoColor.Black else scoreColor(value).takeIf { value >= 0.3f } ?: GoyoColor.Text2, modifier = Modifier.width(48.dp).padding(start = 8.dp))
    }
}

@Composable
private fun WindowStrip(windows: List<WindowInfo>) {
    Canvas(Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = "최근 창 판정" }) {
        val n = 40
        val cell = size.width / n
        val padded = List(n - windows.size) { null } + windows.takeLast(n)
        padded.forEachIndexed { i, w ->
            val color = when {
                w == null -> Color.Transparent
                w.isSnore -> DebugColor.Snore
                w.filtered -> DebugColor.Filtered
                w.isSpeech -> DebugColor.Speech
                w.classified -> DebugColor.NotSnore
                else -> DebugColor.Quiet
            }
            // 높이는 음량(-70~-20dBFS)
            val h = if (w == null) 0f else size.height * ((w.db + 70f) / 50f).coerceIn(0.15f, 1f)
            drawRoundRect(color, Offset(i * cell + cell * 0.1f, size.height - h), Size(cell * 0.8f, h), CornerRadius(2.dp.toPx()))
        }
    }
}

@Composable
private fun Legend(dark: Boolean) {
    val type = LocalGoyoType.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            "조용" to DebugColor.Quiet,
            "아님" to DebugColor.NotSnore,
            "코골이" to DebugColor.Snore,
            "거름" to DebugColor.Filtered,
            "말소리" to DebugColor.Speech,
        ).forEach { (t, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(c).border(1.dp, GoyoColor.BorderMuted, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text(t, style = type.label, color = if (dark) GoyoColor.Black else GoyoColor.Text2)
            }
        }
    }
}

@Composable
private fun Counter(label: String, value: String, dark: Boolean) {
    val type = LocalGoyoType.current
    Column {
        Text(value, style = type.section, color = if (dark) GoyoColor.Black else GoyoColor.Text)
        Text(label, style = type.label, color = if (dark) GoyoColor.Black else GoyoColor.Text2)
    }
}

@Composable
private fun RecentRow(e: DetectedSnore, dark: Boolean) {
    val type = LocalGoyoType.current
    val c = when (e.intensity) {
        Intensity.LOW -> DebugColor.Low
        Intensity.MID -> DebugColor.Mid
        Intensity.HIGH -> DebugColor.High
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(8.dp))
        Text(hms(e.atMs), style = type.bodySmall, color = if (dark) GoyoColor.Black else GoyoColor.Text, modifier = Modifier.width(80.dp))
        Text(
            "${Labels.intensity(androidx.compose.ui.platform.LocalContext.current, e.intensity)} · 배경보다 ${(e.peakDb - e.backgroundDb).toInt()}dB",
            style = type.bodySmall,
            color = if (dark) GoyoColor.Black else GoyoColor.Text2,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (e.confirmed) "확정" else "후보",
            style = type.label,
            color = if (e.confirmed) GoyoColor.Black else GoyoColor.Text2,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (e.confirmed) GoyoColor.Accent else Color.Transparent)
                .border(1.dp, if (e.confirmed) GoyoColor.Accent else GoyoColor.BorderMuted, CircleShape)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
