package com.goyo.app.ui.home

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.goyo.app.R
import android.Manifest
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.LaunchedEffect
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
import com.goyo.app.ui.measure.findActivity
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
    /** 화면 테스트용 지금 시각 */
    nowOverride: LocalTime? = null,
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
    var notificationsOn by remember { mutableStateOf(true) }
    // 폰이 배터리 절약으로 앱을 묶으면 취침 알림(정확하지 않은 알람)이 앱을 열 때까지 밀림(실기기 확인)
    var batteryLimited by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        charging = isCharging(context)
        batteryLimited = !context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        hasMic = vm.hasMic()
        notificationsOn = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    var confirmEarly by remember { mutableStateOf<Long?>(null) }
    var lowBattery by remember { mutableStateOf<Int?>(null) }
    // 측정 시작: 취침까지 2시간 넘게 남았으면 한 번 묻고, 아니면 바로
    fun proceedStart() {
        val wait = HomeViewModel.minutesUntilBed((nowOverride ?: LocalTime.now()), s.times.bed, s.times.wake)
        if (wait > HomeViewModel.CONFIRM_IF_WAIT_MIN) confirmEarly = wait else vm.start(context.findActivity(), onOpenMeasure)
    }
    // 알림 켜기: Android 13+는 권한 창으로 먼저 묻고, 다시 물을 수 없거나(두 번 거절) 앱 알림을 끈 경우엔 설정으로
    fun openNotificationSettings() = context.startActivity(
        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        val activity = context.findActivity()
        val canAskAgain = activity != null && Build.VERSION.SDK_INT >= 33 &&
            androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        if (!granted && !canAskAgain && HomeViewModel.notificationAskFromTap) openNotificationSettings()
        HomeViewModel.notificationAskFromTap = false
    }
    fun askNotifications(fromTap: Boolean) {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            HomeViewModel.notificationAskFromTap = fromTap
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (fromTap) {
            openNotificationSettings()
        }
    }
    // 취침 알림을 쓰는데 알림 권한이 없으면 앱을 열 때 한 번 물어봄(한 번 실행에 한 번)
    LaunchedEffect(notificationsOn, s.repeatDays.isNotEmpty(), hasMic) {
        if (!notificationsOn && s.repeatDays.isNotEmpty() && hasMic && !HomeViewModel.notificationAsked) {
            HomeViewModel.notificationAsked = true
            askNotifications(fromTap = false)
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasMic = vm.hasMic()
    }

    val today = LocalDate.now()
    val range = com.goyo.app.util.Formats.range(s.times.bed, s.times.wake)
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
                Text(stringResource(R.string.home_tonight), style = type.displayTitle, color = GoyoColor.Black)
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(GoyoColor.Black))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.home_measure_time), style = type.label, color = GoyoColor.Black)
                        Text(range, style = if (com.goyo.app.util.Formats.twelveHour) type.numberLarge.copy(fontSize = type.numberLarge.fontSize * 0.62f) else type.numberLarge, color = GoyoColor.Black, maxLines = 1, softWrap = false)
                        // 매일 오는 건 알림이고, 눌러야 시작된다는 걸 보여 줍니다
                        val sub = when {
                            s.repeatDays.isEmpty() -> stringResource(R.string.home_reminder_off)
                            !notificationsOn -> stringResource(R.string.home_notif_off)
                            else -> stringResource(R.string.home_reminder_on, Labels.repeat(context, s.repeatDays), com.goyo.app.util.Formats.clock(s.times.bed.minusMinutes(10)))
                        }
                        if (!notificationsOn && s.repeatDays.isNotEmpty()) {
                            // 알림이 꺼져 있으면 눌러서 바로 켜러 가기
                            Text(
                                "$sub ›",
                                style = type.caption.copy(fontWeight = FontWeight.ExtraBold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                                color = GoyoColor.Black,
                                modifier = Modifier
                                    .clickable(role = Role.Button) { askNotifications(fromTap = true) }
                                    .padding(vertical = 12.dp),
                            )
                        } else {
                            Text(sub, style = type.caption.copy(fontWeight = FontWeight.SemiBold), color = GoyoColor.Black)
                            if (batteryLimited && s.repeatDays.isNotEmpty()) {
                                // 누르면 고요 앱 정보(배터리 → 제한 없음)
                                Text(
                                    stringResource(R.string.home_battery_hint) + " ›",
                                    style = type.caption.copy(fontWeight = FontWeight.ExtraBold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                                    color = GoyoColor.Black,
                                    modifier = Modifier
                                        .clickable(role = Role.Button) {
                                            context.startActivity(
                                                android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                                    .setData(android.net.Uri.fromParts("package", context.packageName, null)),
                                            )
                                        }
                                        .padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                    SmallPill(stringResource(R.string.home_change), onChangeSetup)
                }
            }
        }

        val nowTime = nowOverride ?: LocalTime.now()
        val tonight = when {
            status.phase == com.goyo.app.service.MeasurePhase.STANDBY -> TonightState.ARMED
            status.phase.isRunning -> TonightState.RECORDING
            else -> TonightState.NOT_YET
        }
        Column(Modifier.padding(horizontal = ScreenPadding)) {
            // 오늘 밤 측정 상태: 매일 밤 한 번 켜야 한다는 걸 보여 줌
            Spacer(Modifier.height(18.dp))
            TonightStatus(tonight, s.times.bed)
            Spacer(Modifier.height(14.dp))
            when {
                status.phase.isRunning -> {
                    PrimaryButton(stringResource(R.string.home_open_measure), onOpenMeasure, leadingIcon = GoyoIcon.PLAY)
                    Hint(stringResource(R.string.home_keeps_recording), null)
                }
                !hasMic -> {
                    PrimaryButton(stringResource(R.string.home_allow), {
                        permissions.launch(
                            buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }.toTypedArray(),
                        )
                    })
                    Hint(stringResource(R.string.home_mic_needed), null)
                }
                else -> {
                    // 주 버튼 옆에 같은 높이의 보조 버튼(측정 테스트 → 08 소리 확인)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton(stringResource(R.string.home_start), {
                            // 충전 중이 아니고 배터리가 30% 미만이면 먼저 알림(밤중에 꺼지지 않게)
                            val level = batteryLevel(context)
                            if (!isCharging(context) && level in 0 until HomeViewModel.LOW_BATTERY) lowBattery = level else proceedStart()
                        }, Modifier.weight(1f), leadingIcon = GoyoIcon.PLAY)
                        SecondaryButton(stringResource(R.string.home_test), onSoundCheck, height = 60.dp)
                    }
                    // 매일 한 번 켜야 한다는 걸 버튼 바로 아래에서
                    val reminder = if (s.repeatDays.isEmpty() || !notificationsOn) stringResource(R.string.home_hint_off) else stringResource(R.string.home_hint_reminder, com.goyo.app.util.Formats.clock(s.times.bed.minusMinutes(10)))
                    Hint(
                        stringResource(R.string.home_hint_daily),
                        if (charging) reminder else stringResource(R.string.home_hint_charge, reminder),
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
            Spacer(Modifier.height(28.dp))

            val list = nights
            if (list != null) {
                val last = list.firstOrNull()
                // 가장 최근 기록이 어젯밤 것이 아니면(며칠 쉬었으면) "최근 기록"
                val isLastNight = last == null || last.date == today.minusDays(1) || last.date == today
                // 마이크 권한을 받기 전 첫날에는 빈 카드 없이 "처음이라면"만(무엇부터 할지 흐리지 않게)
                if (last != null || hasMic) {
                    Text(stringResource(if (isLastNight) R.string.home_last_night else R.string.home_recent), style = type.section, color = GoyoColor.Text)
                    Spacer(Modifier.height(16.dp))
                }
                if (last == null) {
                    if (hasMic) {
                        EmptyLastNight()
                        Spacer(Modifier.height(32.dp))
                    }
                    Text(stringResource(R.string.home_first_time), style = type.section, color = GoyoColor.Text)
                    NumberedRow(1, null, stringResource(R.string.home_tip_distance))
                    Divider()
                    NumberedRow(2, null, stringResource(R.string.home_tip_mic))
                    Divider()
                    NumberedRow(3, null, stringResource(R.string.home_tip_filter))
                } else {
                    LastNightRow(last) { onOpenReport(last.id) }
                    Spacer(Modifier.height(28.dp))
                    WeekChart(HomeViewModel.Week.week(list, today), tonight)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    lowBattery?.let { level ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { lowBattery = null },
            confirmButton = { androidx.compose.material3.TextButton({ lowBattery = null; proceedStart() }) { Text(stringResource(R.string.battery_low_start), color = GoyoColor.Text2) } },
            dismissButton = { androidx.compose.material3.TextButton({ lowBattery = null }) { Text(stringResource(R.string.common_cancel), color = GoyoColor.Accent) } },
            title = { Text(stringResource(R.string.battery_low_title, level), style = type.section, color = GoyoColor.Text) },
            text = { Text(stringResource(R.string.battery_low_text), style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
    }
    confirmEarly?.let { wait ->
        EarlyStartDialog(
            waitMinutes = wait,
            bed = s.times.bed,
            reminderOn = notificationsOn && s.repeatDays.isNotEmpty(),
            onStart = { confirmEarly = null; vm.start(context.findActivity(), onOpenMeasure) },
            onDismiss = { confirmEarly = null },
        )
    }
}

/** 측정 시작까지 오래 남았을 때 켜기 전에 확인 */
@Composable
private fun EarlyStartDialog(waitMinutes: Long, bed: LocalTime, reminderOn: Boolean, onStart: () -> Unit, onDismiss: () -> Unit) {
    val type = LocalGoyoType.current
    val h = waitMinutes / 60
    val m = waitMinutes % 60
    val wait = if (m == 0L) pluralStringResource(R.plurals.hours_only, h.toInt(), h.toInt()) else pluralStringResource(R.plurals.hours_minutes, h.toInt(), h.toInt(), m.toInt())
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { androidx.compose.material3.TextButton(onStart) { Text(stringResource(R.string.home_early_on), color = GoyoColor.Accent) } },
        dismissButton = { androidx.compose.material3.TextButton(onDismiss) { Text(if (reminderOn) stringResource(R.string.home_early_wait) else stringResource(R.string.common_cancel), color = GoyoColor.Text2) } },
        title = { Text(stringResource(R.string.home_early_title, com.goyo.app.util.Formats.clock(bed), wait), style = type.section, color = GoyoColor.Text) },
        text = {
            Text(
                stringResource(R.string.home_early_text) + " " +
                    if (reminderOn) stringResource(R.string.home_early_text_reminder, com.goyo.app.util.Formats.clock(bed.minusMinutes(10))) else "",
                style = type.body,
                color = GoyoColor.Text2,
            )
        },
        containerColor = GoyoColor.Surface,
    )
}

/** 오늘 밤 측정 상태: 아직 안 켬 / 켬(대기) / 기록 중 */
enum class TonightState { NOT_YET, ARMED, RECORDING }

@Composable
private fun TonightStatus(state: TonightState, bed: LocalTime) {
    val type = LocalGoyoType.current
    val (text, color) = when (state) {
        TonightState.NOT_YET -> stringResource(R.string.home_state_not_yet) to GoyoColor.Text
        TonightState.ARMED -> stringResource(R.string.home_state_armed, com.goyo.app.util.Formats.clock(bed)) to GoyoColor.Accent
        TonightState.RECORDING -> stringResource(R.string.home_state_recording) to GoyoColor.Accent
    }
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val r = size.minDimension / 2 - 1.5.dp.toPx()
            when (state) {
                TonightState.NOT_YET -> drawCircle(GoyoColor.Text2, r, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                TonightState.ARMED, TonightState.RECORDING -> drawCircle(GoyoColor.Accent, r)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = type.section, color = color)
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
            Text(stringResource(R.string.home_empty_title), style = type.section, color = GoyoColor.Text)
            Spacer(Modifier.height(2.dp))
            Text(stringResource(R.string.home_empty_text), style = type.bodySmall, color = GoyoColor.Text2)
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
                if (s.score == null) stringResource(R.string.night_too_short) else stringResource(R.string.night_summary, s.score, s.snoreMinutes),
                style = type.body,
                color = GoyoColor.Text2,
            )
        }
        Icon(GoyoIcon.CHEVRON_RIGHT, GoyoColor.Accent, size = 22.dp)
    }
}

@Composable
private fun WeekChart(days: List<WeekDay>, tonight: TonightState? = null) {
    val type = LocalGoyoType.current
    val scores = days.mapNotNull { it.score }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.home_this_week), style = type.section, color = GoyoColor.Text, modifier = Modifier.weight(1f))
        if (scores.isNotEmpty()) Text(stringResource(R.string.home_week_avg, scores.average().toInt()), style = type.body, color = GoyoColor.Text2)
    }
    Spacer(Modifier.height(16.dp))
    val noRecord = stringResource(R.string.no_record)
    val desc = stringResource(R.string.home_week_desc, days.joinToString { "${Labels.dayShort(it.date.dayOfWeek)} ${it.score ?: noRecord}" })
    Row(
        Modifier.fillMaxWidth().height(140.dp).semantics {
            contentDescription = desc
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
                    d.isToday && tonight != null -> {
                        // 오늘 밤 칸: 켜면 점선이 실선으로
                        val on = tonight == TonightState.ARMED || tonight == TonightState.RECORDING
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .then(if (on) Modifier.border(2.dp, GoyoColor.Accent, RoundedCornerShape(4.dp)) else Modifier.dashedBorder(GoyoColor.Accent, 4.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (on) stringResource(R.string.home_week_on) else stringResource(R.string.home_week_today), style = type.label, color = if (on) GoyoColor.Accent else GoyoColor.Text2, textAlign = TextAlign.Center)
                        }
                    }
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

/** 배터리 %(모르면 -1) */
private fun batteryLevel(context: Context): Int =
    context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } ?: -1

/** 취침~기상 사이인지(자정 넘김 포함) */
fun isWithin(now: LocalTime, bed: LocalTime, wake: LocalTime): Boolean =
    if (bed < wake) now >= bed && now < wake else now >= bed || now < wake
