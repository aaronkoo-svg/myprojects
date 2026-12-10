package com.goyo.app.ui.components

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.app.ui.theme.nightArtFor

val ScreenPadding = 20.dp

/** 주 버튼: 화면당 하나. 라벤더 바탕 검정 글씨, 높이 60dp, 모서리 16dp */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: GoyoIcon? = null,
    container: Color = GoyoColor.Accent,
    content: Color = GoyoColor.Black,
    enabled: Boolean = true,
) {
    val type = LocalGoyoType.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) container else container.copy(alpha = 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, content, size = 18.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(text, style = type.section.copy(fontSize = type.section.fontSize * 1.06f), color = content)
    }
}

/** 테두리만 있는 둥근 알약 버튼(바꾸기 등) */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = GoyoColor.Black,
    selected: Boolean = false,
    selectedContainer: Color = GoyoColor.Accent,
) {
    val type = LocalGoyoType.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .then(if (selected) Modifier.background(selectedContainer) else Modifier)
            .border(BorderStroke(if (selected) 0.dp else 1.5.dp, if (selected) Color.Transparent else color), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = type.section.copy(fontSize = type.section.fontSize * 0.95f), color = if (selected) GoyoColor.Black else color)
    }
}

/** 보조 버튼: 라벤더 테두리 + 라벤더 글자. 주 버튼과 같이 쓸 때 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: GoyoIcon? = null,
    height: Dp = 52.dp,
) {
    val type = LocalGoyoType.current
    Row(
        modifier = modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, GoyoColor.Accent, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, GoyoColor.Accent, size = 18.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = type.section.copy(fontSize = type.section.fontSize * 0.94f), color = GoyoColor.Accent, maxLines = 1)
    }
}

/** 작은 알약 버튼(홈의 바꾸기): 보이는 크기는 작게, 터치 영역은 48dp */
@Composable
fun SmallPill(text: String, onClick: () -> Unit, color: Color = GoyoColor.Black, modifier: Modifier = Modifier) {
    val type = LocalGoyoType.current
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
            color = color,
            modifier = Modifier.border(2.dp, color, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/** 태그 칩: 선택하면 라벤더 채움 */
@Composable
fun TagChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val type = LocalGoyoType.current
    val selectedText = androidx.compose.ui.res.stringResource(com.goyo.app.R.string.selected)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (selected) GoyoColor.Accent else Color.Transparent)
            .border(1.5.dp, if (selected) GoyoColor.Accent else GoyoColor.BorderMuted, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { this.contentDescription = if (selected) text + selectedText else text }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = type.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = if (selected) GoyoColor.Black else GoyoColor.Text)
    }
}

/** 상태 칩: 라벤더 테두리 + 점 */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, color: Color = GoyoColor.Accent) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .border(1.5.dp, color, CircleShape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, style = LocalGoyoType.current.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = color)
    }
}

/** 작은 커버: 라벤더 네모 안에 점수별 망점 그림 */
@Composable
fun SmallCover(score: Int?, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        // 목록의 작은 커버는 어두운 면에 라벤더 망점(라벤더 면은 홈 위·리포트 커버 같은 주인공 영역에만)
        modifier.size(size).clip(RoundedCornerShape(10.dp)).background(GoyoColor.Surface),
        contentAlignment = Alignment.Center,
    ) {
        if (score != null) HalftoneArt(nightArtFor(score).toShape(), Modifier.size(size * 0.62f), bodyColor = Color(0xFF2A2A2A), boltColor = GoyoColor.Accent)
    }
}

/** 점선 테두리 상자(빈 카드, 오늘 막대) */
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp): Modifier = this.drawBehind {
    val stroke = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
    )
}

/** 경고 표지판(마름모). 측정 끊김처럼 사용자가 할 일이 있을 때만 */
@Composable
fun DiamondSign(line1: String, line2: String, modifier: Modifier = Modifier, size: Dp = 104.dp) {
    val type = LocalGoyoType.current
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = this.size.width / 1.42f
            val tl = Offset((this.size.width - s) / 2, (this.size.height - s) / 2)
            rotate(45f) {
                drawRoundRect(GoyoColor.Accent, tl, Size(s, s), CornerRadius(s * 0.12f))
                val inset = s * 0.07f
                drawRoundRect(
                    GoyoColor.Black,
                    Offset(tl.x + inset, tl.y + inset),
                    Size(s - 2 * inset, s - 2 * inset),
                    CornerRadius(s * 0.09f),
                    style = Stroke(width = s * 0.04f),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(GoyoIcon.ARROW_UP, GoyoColor.Black, size = 16.dp)
            Text(line1, style = type.label.copy(fontSize = type.label.fontSize * 1.3f), color = GoyoColor.Black)
            Text(line2, style = type.label.copy(fontSize = type.label.fontSize * 1.3f), color = GoyoColor.Black)
        }
    }
}

/** 요약 숫자 칸: 왼쪽 라벤더 세로줄 + 라벨 + 큰 숫자 + 단위 */
@Composable
fun StatColumn(label: String, value: String, unit: String?, modifier: Modifier = Modifier, valueColor: Color = GoyoColor.Text) {
    val type = LocalGoyoType.current
    Row(modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(2.dp).fillMaxHeight().background(GoyoColor.Accent))
        Column(Modifier.padding(start = 14.dp)) {
            Text(label, style = type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = GoyoColor.Text2)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = type.numberLarge.copy(fontSize = type.numberLarge.fontSize * 0.85f), color = valueColor, maxLines = 1)
                if (unit != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(unit, style = type.label.copy(fontSize = type.label.fontSize * 1.2f), color = GoyoColor.Text2, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
        }
    }
}

/** 번호 행: 순서가 있을 때만(처음이라면, 대표 소리, 권한) */
@Composable
fun NumberedRow(number: Int, title: String?, body: String, numberColor: Color = GoyoColor.Accent) {
    val type = LocalGoyoType.current
    if (title == null) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$number", style = type.numberMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Black), color = numberColor, modifier = Modifier.width(32.dp))
            Text(body, style = type.body, color = GoyoColor.Text, modifier = Modifier.weight(1f))
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
        Text("$number", style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.6f), color = numberColor, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = type.section.copy(fontSize = type.section.fontSize * 1.1f), color = GoyoColor.Text)
            Spacer(Modifier.height(6.dp))
            Text(body, style = type.body, color = GoyoColor.Text2)
        }
    }
}

@Composable
fun Divider(color: Color = GoyoColor.Divider) = HorizontalDivider(thickness = 1.dp, color = color)

/** 하단 탭: 오늘 밤 · 기록 · 설정 */
enum class Tab(@androidx.annotation.StringRes val label: Int, val icon: GoyoIcon) { TONIGHT(com.goyo.app.R.string.tab_tonight, GoyoIcon.MOON), HISTORY(com.goyo.app.R.string.history_title, GoyoIcon.CHART), SETTINGS(com.goyo.app.R.string.settings_title, GoyoIcon.SUN) }

@Composable
fun BottomTabs(selected: Tab?, onSelect: (Tab) -> Unit) {
    val type = LocalGoyoType.current
    Column(Modifier.fillMaxWidth().background(GoyoColor.Black)) {
        Divider(GoyoColor.Divider)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp)) {
            Tab.entries.forEach { tab ->
                val on = tab == selected
                val color = if (on) GoyoColor.Accent else GoyoColor.Text2
                val label = androidx.compose.ui.res.stringResource(tab.label)
                val selectedText = androidx.compose.ui.res.stringResource(com.goyo.app.R.string.selected)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .semantics { contentDescription = label + if (on) selectedText else "" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(tab.icon, color, size = 22.dp)
                    Spacer(Modifier.height(4.dp))
                    Text(label, style = type.label, color = color, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** 아이콘 버튼(48dp 터치 영역, 설명 필수) */
@Composable
fun IconButton(icon: GoyoIcon, description: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, color, size = iconSize) }
}

/** 원 테두리 재생 버튼 */
@Composable
fun PlayButton(playing: Boolean, onClick: () -> Unit, description: String) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .border(1.5.dp, GoyoColor.Accent, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(if (playing) GoyoIcon.PAUSE else GoyoIcon.PLAY, GoyoColor.Text, size = 16.dp) }
}

/** 망점이 채운 사각 영역을 이미 정해진 크기로 그릴 때 */
fun Rect.square(): Rect = Rect(center.x - minDimension / 2, center.y - minDimension / 2, center.x + minDimension / 2, center.y + minDimension / 2)

/**
 * 둘(이상) 중 하나 고르기. 바깥 테두리 하나에 고른 칸만 라벤더로 채움.
 * 기록의 7일·30일, 저장된 소리의 코골이 맞음·아님에 같이 씀(버튼·칩 모양을 줄이려고)
 */
@Composable
fun SegmentedChoice(
    options: List<String>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
) {
    val type = LocalGoyoType.current
    Row(modifier.clip(shape).border(1.dp, GoyoColor.BorderMuted, shape).padding(3.dp)) {
        options.forEachIndexed { i, text ->
            val on = i == selected
            Box(
                Modifier
                    .heightIn(min = 42.dp)
                    .clip(shape)
                    .then(if (on) Modifier.background(GoyoColor.Accent) else Modifier)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, style = type.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = if (on) GoyoColor.Black else GoyoColor.Text2)
            }
        }
    }
}
