package com.goyo.app.ui.onboarding

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.res.stringResource
import com.goyo.app.R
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.goyo.app.data.MeasureMode
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.Icon
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import java.time.LocalTime

/** 01c 시간과 방식: 취침·기상 라벤더 블록 + 측정 방식 라디오 */
@Composable
fun TimeAndModeSetup(
    bed: LocalTime,
    wake: LocalTime,
    mode: MeasureMode,
    onBed: (LocalTime) -> Unit,
    onWake: (LocalTime) -> Unit,
    onMode: (MeasureMode) -> Unit,
    repeatDays: Set<java.time.DayOfWeek> = java.time.DayOfWeek.entries.toSet(),
    onRepeat: (Set<java.time.DayOfWeek>) -> Unit = {},
) {
    val type = LocalGoyoType.current
    var picking by remember { mutableStateOf<String?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeBlock(stringResource(R.string.setup_bed), bed, Modifier.weight(1f)) { picking = "bed" }
        TimeBlock(stringResource(R.string.setup_wake), wake, Modifier.weight(1f)) { picking = "wake" }
    }
    // 매일 밤 한 번 켜야 한다는 걸 처음부터(알림 요일이 없으면 직접 켜야 한다고)
    Text(
        if (repeatDays.isEmpty()) stringResource(R.string.home_reminder_off) else stringResource(R.string.setup_daily, com.goyo.app.util.Formats.clock(bed.minusMinutes(10))),
        style = type.bodySmall,
        color = GoyoColor.Text2,
        modifier = Modifier.padding(top = 10.dp),
    )
    if (bed == wake) {
        Text(stringResource(R.string.setup_same), style = type.caption, color = GoyoColor.Accent, modifier = Modifier.padding(top = 8.dp))
    }

    // 취침 알림 요일: 7칸을 한 줄로(고른 요일만 라벤더)
    Spacer(Modifier.height(32.dp))
    Text(stringResource(R.string.settings_repeat), style = type.section.copy(fontSize = type.section.fontSize * 1.1f), color = GoyoColor.Text)
    Spacer(Modifier.height(12.dp))
    val order = listOf(
        java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.TUESDAY, java.time.DayOfWeek.WEDNESDAY, java.time.DayOfWeek.THURSDAY,
        java.time.DayOfWeek.FRIDAY, java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        order.forEach { d ->
            val on = d in repeatDays
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (on) Modifier.background(GoyoColor.Accent) else Modifier.border(1.dp, GoyoColor.BorderMuted, RoundedCornerShape(12.dp)))
                    .toggleable(value = on, role = Role.Checkbox, onValueChange = { onRepeat(if (on) repeatDays - d else repeatDays + d) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(com.goyo.app.ui.Labels.dayShort(d), style = type.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = if (on) GoyoColor.Black else GoyoColor.Text2)
            }
        }
    }

    when (picking) {
        "bed" -> TimeDialog(stringResource(R.string.settings_bed_time), bed, { onBed(it); picking = null }, { picking = null })
        "wake" -> TimeDialog(stringResource(R.string.settings_wake_time), wake, { onWake(it); picking = null }, { picking = null })
    }
}

@Composable
private fun TimeBlock(label: String, time: LocalTime, modifier: Modifier, onClick: () -> Unit) {
    val type = LocalGoyoType.current
    val desc = stringResource(R.string.setup_time_desc, label, com.goyo.app.util.Formats.clock(time))
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(GoyoColor.Accent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = desc }
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = type.label.copy(fontSize = type.label.fontSize * 1.1f), color = GoyoColor.Black, modifier = Modifier.weight(1f))
            Icon(GoyoIcon.CHEVRON_DOWN, GoyoColor.Black, size = 18.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(com.goyo.app.util.Formats.clock(time), style = type.numberLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Black, fontSize = type.numberLarge.fontSize * (if (com.goyo.app.util.Formats.twelveHour) 0.62f else 1f) * (if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360) 0.8f else 1f)), maxLines = 1, softWrap = false, color = GoyoColor.Black)
    }
}

@Composable
private fun ModeOption(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val type = LocalGoyoType.current
    val selectedText = stringResource(R.string.selected)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .border(if (selected) 2.dp else 1.5.dp, if (selected) GoyoColor.Accent else GoyoColor.Divider, RoundedCornerShape(20.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "$title${if (selected) selectedText else ""}. $body" }
            .padding(18.dp),
    ) {
        Box(
            Modifier.size(24.dp).border(2.dp, if (selected) GoyoColor.Accent else GoyoColor.Text2, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(GoyoColor.Accent)) }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = type.section.copy(fontSize = type.section.fontSize * 1.05f), color = GoyoColor.Text)
            Spacer(Modifier.height(4.dp))
            Text(body, style = type.bodySmall, color = GoyoColor.Text2)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initial: LocalTime, onPicked: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    // 한국어는 시안대로 24시간제, 영어는 폰 설정을 따름
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = com.goyo.app.util.Formats.korean || com.goyo.app.util.Formats.use24h)
    val type = LocalGoyoType.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onPicked(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.common_ok), color = GoyoColor.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
        title = { Text(title, style = type.section, color = GoyoColor.Text) },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = GoyoColor.Surface,
                    selectorColor = GoyoColor.Accent,
                    clockDialSelectedContentColor = GoyoColor.Black,
                    clockDialUnselectedContentColor = GoyoColor.Text,
                    timeSelectorSelectedContainerColor = GoyoColor.Accent,
                    timeSelectorSelectedContentColor = GoyoColor.Black,
                    timeSelectorUnselectedContainerColor = GoyoColor.Surface,
                    timeSelectorUnselectedContentColor = GoyoColor.Text,
                ),
            )
        },
        containerColor = GoyoColor.Black,
    )
}
