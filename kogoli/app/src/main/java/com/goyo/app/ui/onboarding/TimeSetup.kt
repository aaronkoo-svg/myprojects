package com.goyo.app.ui.onboarding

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
) {
    val type = LocalGoyoType.current
    var picking by remember { mutableStateOf<String?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeBlock("취침", bed, Modifier.weight(1f)) { picking = "bed" }
        TimeBlock("기상", wake, Modifier.weight(1f)) { picking = "wake" }
    }
    // 매일 밤 한 번 켜야 한다는 걸 처음부터
    Text(
        "매일 밤 한 번 [측정 켜기]를 누르거나, 취침 10분 전 알림을 눌러 주세요.",
        style = type.bodySmall,
        color = GoyoColor.Text2,
        modifier = Modifier.padding(top = 10.dp),
    )
    if (bed == wake) {
        Text("취침과 기상 시간이 같아요", style = type.caption, color = GoyoColor.Accent, modifier = Modifier.padding(top = 8.dp))
    }
    Spacer(Modifier.height(32.dp))
    Text("측정 방식", style = type.section.copy(fontSize = type.section.fontSize * 1.1f), color = GoyoColor.Text)
    Spacer(Modifier.height(12.dp))
    ModeOption("정한 시간부터", "취침 시간부터 기상 시간까지 측정해요. 아직 깨어 있어도 코골이만 기록해요.", mode == MeasureMode.SCHEDULED) { onMode(MeasureMode.SCHEDULED) }
    Spacer(Modifier.height(12.dp))
    ModeOption("코골이가 들리면", "대기하다가 코골이가 들리는 순간부터 기록해요.", mode == MeasureMode.ON_SNORE) { onMode(MeasureMode.ON_SNORE) }

    when (picking) {
        "bed" -> TimeDialog("취침 시간", bed, { onBed(it); picking = null }, { picking = null })
        "wake" -> TimeDialog("기상 시간", wake, { onWake(it); picking = null }, { picking = null })
    }
}

@Composable
private fun TimeBlock(label: String, time: LocalTime, modifier: Modifier, onClick: () -> Unit) {
    val type = LocalGoyoType.current
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(GoyoColor.Accent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label $time, 눌러서 바꾸기" }
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = type.label.copy(fontSize = type.label.fontSize * 1.1f), color = GoyoColor.Black, modifier = Modifier.weight(1f))
            Icon(GoyoIcon.CHEVRON_DOWN, GoyoColor.Black, size = 18.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(time.toString(), style = type.numberLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Black), color = GoyoColor.Black)
    }
}

@Composable
private fun ModeOption(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val type = LocalGoyoType.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .border(if (selected) 2.dp else 1.5.dp, if (selected) GoyoColor.Accent else GoyoColor.Divider, RoundedCornerShape(20.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "$title${if (selected) ", 선택됨" else ""}. $body" }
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
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    val type = LocalGoyoType.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onPicked(LocalTime.of(state.hour, state.minute)) }) { Text("확인", color = GoyoColor.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text("취소", color = GoyoColor.Text2) } },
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
