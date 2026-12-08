package com.goyo.app.debug

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.data.EndReason
import com.goyo.app.data.InterruptionCause
import com.goyo.app.data.SessionWithInterruptions
import com.goyo.app.service.MeasurePhase
import com.goyo.app.service.MeasureStatus
import com.goyo.app.ui.measure.findActivity
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.app.util.Formats
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * 1단계 시험 화면(디자인 시안 아님). 밤샘 녹음이 끊기지 않는지 실기기에서 확인하는 용도입니다.
 */
@Composable
fun NightDebugScreen(vm: NightDebugViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val type = LocalGoyoType.current
    val status by vm.status.collectAsStateWithLifecycle()
    val times by vm.times.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val logTail by vm.logTail.collectAsStateWithLifecycle()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val latestLog = sessions.firstOrNull()?.session?.logFile
    LaunchedEffect(latestLog, status.phase, now / 30_000) { vm.refreshLog(latestLog) }

    var pendingStart by remember { mutableLongStateOf(0L) } // 0: 없음, 1: 오늘 밤, 2: 빠른 시험
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            when (pendingStart) {
                1L -> vm.startTonight()
                2L -> vm.startQuickTest(2)
                3L -> vm.startQuickTest(30)
            }
        }
        pendingStart = 0
    }
    fun requestAndStart(kind: Long) {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) {
            when (kind) {
                1L -> vm.startTonight()
                2L -> vm.startQuickTest(2)
                else -> vm.startQuickTest(30)
            }
        } else {
            pendingStart = kind
            permissions.launch(needed.toTypedArray())
        }
    }

    // 시험 화면을 보는 동안은 화면을 켜 둡니다(개발용)
    androidx.compose.runtime.DisposableEffect(Unit) {
        val w = context.findActivity()?.window
        w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    val running = status.phase == MeasurePhase.STANDBY || status.phase == MeasurePhase.MEASURING ||
        status.phase == MeasurePhase.SNORING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoyoColor.Black)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("밤샘 녹음 시험", style = type.screenTitle, color = GoyoColor.Text)
        Text(
            "개발용 시험 화면이에요. 켜 두면 0.5초마다 코골이 판정을 보여 줘요. 이 화면을 보는 동안은 화면이 꺼지지 않아요.",
            style = type.bodySmall,
            color = GoyoColor.Text2,
        )

        StatusCard(status, now)
        if (running || status.debug.total > 0) DetectionPanel(status)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeButton("취침 ${times.bed}", enabled = !running) { pickTime(context, times.bed, vm::setBed) }
            TimeButton("기상 ${times.wake}", enabled = !running) { pickTime(context, times.wake, vm::setWake) }
        }

        if (running) {
            PrimaryButton("멈추기") { vm.stop() }
        } else {
            PrimaryButton("오늘 밤 측정 켜기") { requestAndStart(1) }
            Text(
                "${times.bed}~${times.wake} 측정해요. 지금이 취침 시간 전이면 대기하다가 시작해요.",
                style = type.caption,
                color = GoyoColor.Text2,
            )
            SecondaryButton("빠른 시험: 지금 시작, 2분 뒤 자동 종료") { requestAndStart(2) }
            SecondaryButton("감지 시험: 지금 시작, 30분 뒤 자동 종료") { requestAndStart(3) }
        }
        Text("취침 알림", style = type.section, color = GoyoColor.Text)
        val reminder by vm.reminder.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { vm.refreshReminder() }
        Text(reminder, style = type.caption, color = GoyoColor.Text2)
        SecondaryButton("취침 알림 지금 보내 보기") { vm.sendTestReminder() }
        val adStatus by vm.adStatus.collectAsStateWithLifecycle()
        Text("광고 상태: $adStatus", style = type.caption, color = GoyoColor.Text2)
        SecondaryButton("절전 예외 설정 열기") {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }

        Text("지난 측정", style = type.section, color = GoyoColor.Text)
        if (sessions.isEmpty()) {
            Text("아직 기록이 없어요", style = type.bodySmall, color = GoyoColor.Text2)
        }
        sessions.forEach { SessionRow(it) }

        if (latestLog != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("최근 로그", style = type.section, color = GoyoColor.Text, modifier = Modifier.weight(1f))
            }
            SecondaryButton("로그 파일 공유") {
                val file = vm.logFile(latestLog)
                if (file.exists()) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.logs", file)
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "로그 공유"))
                }
            }
            Text(
                logTail.ifEmpty { "(비어 있음)" },
                color = GoyoColor.Text2,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GoyoColor.Surface, RoundedCornerShape(14.dp))
                    .padding(12.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatusCard(status: MeasureStatus, now: Long) {
    val type = LocalGoyoType.current
    val phaseText = when (status.phase) {
        MeasurePhase.IDLE -> "꺼져 있음"
        MeasurePhase.STANDBY -> "대기 중 · ${Formats.clock(status.bedAt)}부터 측정"
        MeasurePhase.MEASURING, MeasurePhase.SNORING -> "측정 중"
        MeasurePhase.FINISHED -> "측정 끝"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GoyoColor.Surface, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(phaseText, style = type.numberMedium, color = GoyoColor.Accent)
        if (status.phase != MeasurePhase.IDLE) {
            Line("측정 시간", Formats.range(status.bedAt, status.wakeAt))
            status.measureStartedAt?.let {
                val end = if (status.phase == MeasurePhase.FINISHED) it else now
                if (status.phase != MeasurePhase.FINISHED) Line("경과", Formats.elapsed(end - it))
            }
        }
        if (status.phase == MeasurePhase.STANDBY || status.phase == MeasurePhase.MEASURING) {
            Line("소리 입력", if (status.audioGap) "끊김" else "정상")
            Line("음량", status.levelDb?.let { "%.1f dBFS".format(it) } ?: "-")
            Line("녹음 소스", status.audioSource ?: "-")
            Line("끊긴 횟수", "${status.interruptions}번")
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    val type = LocalGoyoType.current
    Row {
        Text(label, style = type.bodySmall, color = GoyoColor.Text2, modifier = Modifier.weight(1f))
        Text(value, style = type.bodySmall, color = GoyoColor.Text)
    }
}

@Composable
private fun SessionRow(item: SessionWithInterruptions) {
    val type = LocalGoyoType.current
    val s = item.session
    val reason = when (s.endReason) {
        EndReason.WAKE_TIME -> "기상 시각에 끝남"
        EndReason.USER_STOP -> "멈춤"
        EndReason.KILLED -> "도중에 꺼짐"
        EndReason.ERROR -> "오류"
        null -> "진행 중"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GoyoColor.Surface, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "${Formats.stamp(s.startedAt)} · ${Formats.range(s.startedAt, s.endedAt ?: s.lastHeartbeatAt)}",
            style = type.bodySmall,
            color = GoyoColor.Text,
        )
        Text(
            "$reason · 소스 ${s.audioSource.ifEmpty { "-" }} · 끊김 ${item.interruptions.size}번",
            style = type.caption,
            color = GoyoColor.Text2,
        )
        item.interruptions.forEach { gap ->
            val cause = when (gap.cause) {
                InterruptionCause.AUDIO_STALL -> "소리 안 들어옴"
                InterruptionCause.MIC_SILENCED -> "다른 앱이 마이크 사용"
                InterruptionCause.PROCESS_DEATH -> "앱이 꺼짐"
                InterruptionCause.USER_PAUSED -> "멈춤"
            }
            Text(
                "${Formats.range(gap.startAt, gap.endAt ?: gap.startAt)} 측정이 끊겼어요($cause)",
                style = type.caption,
                color = GoyoColor.Accent,
            )
        }
    }
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = GoyoColor.Accent, contentColor = GoyoColor.Black),
    ) { Text(text, style = LocalGoyoType.current.section) }
}

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, GoyoColor.Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoyoColor.Text),
    ) { Text(text, style = LocalGoyoType.current.bodySmall) }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TimeButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, GoyoColor.Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoyoColor.Accent),
    ) { Text(text, style = LocalGoyoType.current.section) }
}

private fun pickTime(context: android.content.Context, initial: LocalTime, onPicked: (LocalTime) -> Unit) {
    TimePickerDialog(
        context,
        android.R.style.Theme_DeviceDefault_Dialog_Alert,
        { _, h, m -> onPicked(LocalTime.of(h, m)) },
        initial.hour,
        initial.minute,
        true,
    ).show()
}
