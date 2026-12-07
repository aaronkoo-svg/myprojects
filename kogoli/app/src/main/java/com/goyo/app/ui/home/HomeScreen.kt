package com.goyo.app.ui.home

import android.Manifest
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.data.MeasureMode
import com.goyo.app.data.Night
import com.goyo.app.service.isRunning
import com.goyo.app.ui.Labels
import com.goyo.app.ui.components.ArtShape
import com.goyo.app.ui.components.Divider
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.Icon
import com.goyo.app.ui.components.NumberedRow
import com.goyo.app.ui.components.PillButton
import com.goyo.app.ui.components.PrimaryButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.SmallPill
import com.goyo.app.ui.components.SecondaryButton
import com.goyo.app.ui.components.SmallCover
import com.goyo.app.ui.components.dashedBorder
import com.goyo.app.ui.components.drawHalftone
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import java.time.LocalDate
import java.time.LocalTime

/** 02 오늘 밤(홈), 02a 첫날 홈 */
@Composable
fun HomeScreen(
    onOpenMeasure: () -> Unit,
    onOpenReport: (Long) -> Unit,
    onChangeSetup: () -> Unit,
    onSoundCheck: () -> Unit = {},
    testPlacement: TestPlacement = TestPlacement.LINK,
    vm: HomeViewModel = hiltViewModel(),
) {
    val type = LocalGoyoType.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val nights by vm.nights.collectAsStateWithLifecycle()
    val s = settings ?: return

    var charging by remember { mutableStateOf(false) }
    var hasMic by remember { mutableStateOf(vm.hasMic()) }
    LifecycleResumeEffect(Unit) {
        charging = isCharging(context)
        hasMic = vm.hasMic()
        onPauseOrDispose { }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasMic = vm.hasMic()
    }

    val today = LocalDate.now()
    val range = "${s.times.bed}~${s.times.wake}"
    Column(Modifier.fillMaxSize().background(GoyoColor.Black).verticalScroll(rememberScrollState())) {
        // 위 라벤더 블록(시안 02: 위 여백 56, 망점 원 170dp를 오른쪽 -34, 위 26에)
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val topPad = maxOf(56.dp, statusTop + 24.dp)
        Box(Modifier.fillMaxWidth().background(GoyoColor.Accent).clipToBounds()) {
            Canvas(Modifier.matchParentSize()) {
                val d = 170.dp.toPx()
                drawHalftone(ArtShape.DISC, Rect(Offset(size.width - d + 34.dp.toPx(), (topPad - 30.dp).toPx()), Size(d, d)))
            }
            Column(Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = topPad, bottom = 20.dp)) {
                Text(Labels.dateLong(today), style = type.caption.copy(fontWeight = FontWeight.Bold), color = GoyoColor.Black)
                Spacer(Modifier.height(4.dp))
                Text("오늘 밤", style = type.displayTitle, color = GoyoColor.Black)
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(GoyoColor.Black))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("측정 시간", style = type.label, color = GoyoColor.Black)
                        Text(range, style = type.numberLarge, color = GoyoColor.Black, maxLines = 1, softWrap = false)
                        Text("${Labels.modeShort(s.mode)} 측정 · ${Labels.repeat(s.repeatDays)}", style = type.caption.copy(fontWeight = FontWeight.SemiBold), color = GoyoColor.Black)
                    }
                    if (testPlacement == TestPlacement.HEADER) {
                        Column(horizontalAlignment = Alignment.End) {
                            SmallPill("측정 테스트", onSoundCheck)
                            SmallPill("바꾸기", onChangeSetup)
                        }
                    } else {
                        SmallPill("바꾸기", onChangeSetup)
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = ScreenPadding)) {
            Spacer(Modifier.height(20.dp))
            when {
                status.phase.isRunning -> {
                    PrimaryButton("측정 화면 열기", onOpenMeasure, leadingIcon = GoyoIcon.PLAY)
                    Hint(if (status.phase == com.goyo.app.service.MeasurePhase.STANDBY) "지금은 대기 중이에요" else "지금 코골이만 골라 기록하고 있어요", null)
                }
                !hasMic -> {
                    PrimaryButton("권한 허용", {
                        permissions.launch(
                            buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }.toTypedArray(),
                        )
                    })
                    Hint("마이크를 허용해야 코골이를 들을 수 있어요", null)
                }
                else -> {
                    when (testPlacement) {
                        TestPlacement.ABOVE -> {
                            SecondaryButton("측정 테스트", onSoundCheck, Modifier.fillMaxWidth(), leadingIcon = GoyoIcon.WAVE)
                            Spacer(Modifier.height(12.dp))
                            PrimaryButton("오늘 밤 측정 켜기", { vm.start(onOpenMeasure) }, leadingIcon = GoyoIcon.PLAY)
                        }
                        TestPlacement.BESIDE -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrimaryButton("오늘 밤 측정 켜기", { vm.start(onOpenMeasure) }, Modifier.weight(1f), leadingIcon = GoyoIcon.PLAY)
                            SecondaryButton("측정 테스트", onSoundCheck, height = 60.dp)
                        }
                        else -> PrimaryButton("오늘 밤 측정 켜기", { vm.start(onOpenMeasure) }, leadingIcon = GoyoIcon.PLAY)
                    }
                    val inWindow = isWithin(LocalTime.now(), s.times.bed, s.times.wake)
                    val hint = when {
                        s.mode == MeasureMode.ON_SNORE -> "코골이가 들리면 그때부터 기록해요"
                        inWindow -> "지금부터 코골이만 골라 기록해요"
                        else -> "${s.times.bed}이 되면 코골이만 골라 기록해요"
                    }
                    Hint(hint, if (charging) null else "충전기에 연결해 머리맡에 두세요")
                    if (testPlacement == TestPlacement.LINK) SoundCheckLink(onSoundCheck)
                }
            }
            Spacer(Modifier.height(28.dp))
            Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
            Spacer(Modifier.height(28.dp))

            val list = nights
            if (list != null) {
                Text("어젯밤", style = type.section, color = GoyoColor.Text)
                Spacer(Modifier.height(16.dp))
                val last = list.firstOrNull()
                if (last == null) {
                    EmptyLastNight()
                    Spacer(Modifier.height(32.dp))
                    Text("처음이라면", style = type.section, color = GoyoColor.Text)
                    NumberedRow(1, null, "폰은 머리에서 30~50cm 거리에")
                    Divider()
                    NumberedRow(2, null, "마이크가 몸 쪽을 향하게, 충전기에 연결")
                    Divider()
                    NumberedRow(3, null, "선풍기·TV 소리는 자동으로 걸러요")
                } else {
                    LastNightRow(last) { onOpenReport(last.id) }
                    Spacer(Modifier.height(28.dp))
                    WeekChart(HomeViewModel.week(list, today))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Hint(accent: String, sub: String?) {
    val type = LocalGoyoType.current
    Spacer(Modifier.height(14.dp))
    Text(accent, style = type.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = GoyoColor.Accent, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    if (sub != null) {
        Spacer(Modifier.height(4.dp))
        Text(sub, style = type.caption.copy(fontWeight = FontWeight.Normal), color = GoyoColor.Text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** 측정 테스트(소리 확인) 진입 위치 */
enum class TestPlacement { LINK, HEADER, ABOVE, BESIDE }

/** 소리 확인으로 가는 작은 링크(주 버튼은 화면당 하나) */
@Composable
private fun SoundCheckLink(onClick: () -> Unit) {
    val type = LocalGoyoType.current
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("코골이가 잘 들리는지 확인하기", style = type.bodySmall.copy(fontWeight = FontWeight.Bold), color = GoyoColor.Accent)
        Spacer(Modifier.width(6.dp))
        Icon(GoyoIcon.ARROW_RIGHT, GoyoColor.Accent, size = 16.dp)
    }
}

@Composable
private fun EmptyLastNight() {
    val type = LocalGoyoType.current
    Row(
        Modifier.fillMaxWidth().dashedBorder(GoyoColor.BorderMuted, 14.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).dashedBorder(GoyoColor.Accent, 10.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text("아직 기록이 없어요", style = type.section, color = GoyoColor.Text)
            Spacer(Modifier.height(2.dp))
            Text("오늘 밤 첫 기록을 만들면 아침에 첫 커버가 생겨요", style = type.bodySmall, color = GoyoColor.Text2)
        }
    }
}

@Composable
private fun LastNightRow(night: Night, onClick: () -> Unit) {
    val type = LocalGoyoType.current
    val s = night.summary
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallCover(s.score, size = 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(Labels.dateLong(night.date), style = type.section.copy(fontSize = type.section.fontSize * 1.1f), color = GoyoColor.Text)
            Text(
                if (s.score == null) "측정 시간이 짧아요" else "${s.score}점 · 코골이 ${s.snoreMinutes}분",
                style = type.body,
                color = GoyoColor.Text2,
            )
        }
        Icon(GoyoIcon.CHEVRON_RIGHT, GoyoColor.Accent, size = 22.dp)
    }
}

@Composable
private fun WeekChart(days: List<WeekDay>) {
    val type = LocalGoyoType.current
    val scores = days.mapNotNull { it.score }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("이번 주", style = type.section, color = GoyoColor.Text, modifier = Modifier.weight(1f))
        if (scores.isNotEmpty()) Text("평균 ${scores.average().toInt()}점", style = type.body, color = GoyoColor.Text2)
    }
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().height(140.dp).semantics {
            contentDescription = "이번 주 점수: " + days.joinToString { "${Labels.dayShort(it.date.dayOfWeek)} ${it.score ?: "기록 없음"}" }
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { d ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val score = d.score
                val color = if (d.isYesterday) GoyoColor.Accent else GoyoColor.Accent35
                if (score != null) Text("$score", style = type.label.copy(fontSize = type.label.fontSize * 0.92f), color = if (d.isYesterday) GoyoColor.Accent else GoyoColor.Text2)
                Spacer(Modifier.height(6.dp))
                val h = if (score != null) (score * 0.8f).coerceAtLeast(6f).dp else 0.dp
                when {
                    d.isToday -> Box(Modifier.fillMaxWidth().height(58.dp).dashedBorder(GoyoColor.Accent, 4.dp))
                    score != null -> Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(5.dp)).background(color))
                    else -> Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(GoyoColor.Divider))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    Labels.dayShort(d.date.dayOfWeek),
                    style = type.label.copy(fontSize = type.label.fontSize * 1.2f),
                    color = if (d.isToday || d.isYesterday) GoyoColor.Text else GoyoColor.Text2,
                )
            }
        }
    }
}

private fun isCharging(context: Context): Boolean = context.getSystemService(BatteryManager::class.java).isCharging

/** 취침~기상 사이인지(자정 넘김 포함) */
fun isWithin(now: LocalTime, bed: LocalTime, wake: LocalTime): Boolean =
    if (bed < wake) now >= bed && now < wake else now >= bed || now < wake
