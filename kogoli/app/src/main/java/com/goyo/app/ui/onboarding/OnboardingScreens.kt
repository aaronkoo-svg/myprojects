package com.goyo.app.ui.onboarding

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.stringResource
import com.goyo.app.R
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.ui.components.ArtShape
import com.goyo.app.ui.components.DiamondSign
import com.goyo.app.ui.components.Divider
import com.goyo.app.ui.components.NumberedRow
import com.goyo.app.ui.components.PrimaryButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.drawHalftone
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType

/** 00 스플래시 */
@Composable
fun SplashScreen() {
    val type = LocalGoyoType.current
    Box(Modifier.fillMaxSize().background(GoyoColor.Accent), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AppMark(124.dp)
            Spacer(Modifier.height(28.dp))
            Text(stringResource(R.string.app_name), style = type.displayTitle.copy(fontSize = type.displayTitle.fontSize * 1.1f), color = GoyoColor.Black)
            Spacer(Modifier.height(12.dp))
            Text(androidx.compose.ui.res.stringResource(com.goyo.app.R.string.splash_tagline), style = type.section, color = GoyoColor.Black)
        }
    }
}

/** 앱 아이콘: 검은 둥근 네모 안 망점 달 */
@Composable
fun AppMark(size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(GoyoColor.Black)) {
        Canvas(Modifier.fillMaxSize()) {
            val d = this.size.width * 0.66f
            drawHalftone(ArtShape.DISC, Rect(Offset((this.size.width - d) / 2, (this.size.height - d) / 2), Size(d, d)))
        }
    }
}

/** 온보딩: 소개 → 권한 → 시간과 방식 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: SetupViewModel = hiltViewModel()) {
    var step by remember { mutableIntStateOf(0) }
    when (step) {
        0 -> IntroStep { step = 1 }
        1 -> PermissionStep { step = 2 }
        2 -> BatteryStep { step = 3 }
        else -> TimeStep(vm) { vm.finishOnboarding(onDone) }
    }
}

@Composable
private fun Progress(step: Int, onAccent: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0..3) {
            val color = when {
                onAccent -> if (i <= step) GoyoColor.Black else GoyoColor.Black.copy(alpha = 0.2f)
                else -> if (i <= step) GoyoColor.Accent else GoyoColor.Divider
            }
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/** 01a 소개 */
@Composable
private fun IntroStep(onNext: () -> Unit) {
    val type = LocalGoyoType.current
    // 세로로 짧은 폰: 넘치면 스크롤([시작하기]가 화면 밖으로 밀리지 않게)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(GoyoColor.Black)) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)) {
        Column(Modifier.fillMaxWidth().background(GoyoColor.Accent).statusBarsPadding()) {
            Box(Modifier.padding(horizontal = ScreenPadding)) { Progress(0, onAccent = true) }
            // 세로로 짧은 폰에서는 그림을 낮춰 [시작하기]가 밀려나지 않게
            val artH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.38f).coerceIn(190f, 300f).dp
            Box(Modifier.fillMaxWidth().height(artH).clipToBounds().padding(horizontal = ScreenPadding)) {
                Canvas(Modifier.fillMaxSize()) {
                    val d = size.width * 0.58f
                    drawHalftone(ArtShape.DISC, Rect(Offset(-size.width * 0.12f - ScreenPadding.toPx(), 10.dp.toPx()), Size(d, d)))
                    val c = size.width * 0.30f
                    drawHalftone(ArtShape.STORM, Rect(Offset(size.width * 0.64f, 30.dp.toPx()), Size(c, c * 1.1f)))
                }
                Label(1, stringResource(R.string.intro_label_sleep), Modifier.align(Alignment.TopStart).offset(x = 170.dp, y = 6.dp))
                DiamondSign(stringResource(R.string.intro_sign_1), stringResource(R.string.intro_sign_2), Modifier.align(Alignment.BottomStart).offset(x = 8.dp, y = (-4).dp), size = 116.dp)
                Label(2, stringResource(R.string.intro_label_record), Modifier.align(Alignment.BottomStart).offset(x = 140.dp, y = (-10).dp))
                Label(3, stringResource(R.string.intro_label_morning), Modifier.align(Alignment.BottomEnd).offset(y = (-70).dp), end = true)
            }
            Text(stringResource(R.string.intro_title), style = type.displayTitle, color = GoyoColor.Black, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 20.dp))
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).navigationBarsPadding().padding(ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.intro_body),
                style = type.section.copy(fontSize = type.section.fontSize * 1.2f),
                color = GoyoColor.Accent,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.intro_sub), style = type.body, color = GoyoColor.Text2)
            Spacer(Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.intro_start), onNext)
        }
    }
    }
}

@Composable
private fun Label(n: Int, text: String, modifier: Modifier, end: Boolean = false) {
    val type = LocalGoyoType.current
    Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text("$n", style = type.numberMedium, color = GoyoColor.Black)
        Text(text, style = type.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = GoyoColor.Black)
    }
}

/** 01b 권한 */
@Composable
private fun PermissionStep(onNext: () -> Unit) {
    val type = LocalGoyoType.current
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) onNext() else denied = true
    }
    val perms = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    Column(
        Modifier.fillMaxSize().background(GoyoColor.Black).statusBarsPadding().navigationBarsPadding().padding(horizontal = ScreenPadding + 4.dp),
    ) {
        Progress(1, onAccent = false)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(32.dp))
            Text(stringResource(R.string.perm_title), style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.1f), color = GoyoColor.Text)
            Spacer(Modifier.height(28.dp))
            Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
            NumberedRow(1, stringResource(R.string.perm_mic), stringResource(R.string.perm_mic_body))
            Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
            NumberedRow(2, stringResource(R.string.perm_notif), stringResource(R.string.perm_notif_body))
            Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.perm_note),
                style = type.bodySmall,
                color = GoyoColor.Text2,
            )
            if (denied) {
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.perm_denied), style = type.bodySmall, color = GoyoColor.Accent)
            }
        }
        if (denied) {
            PrimaryButton(stringResource(R.string.perm_open_settings), {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            })
            Spacer(Modifier.height(8.dp))
            PrimaryButton(stringResource(R.string.perm_later), onNext, container = Color.Transparent, content = GoyoColor.Text2)
        } else {
            PrimaryButton(stringResource(R.string.perm_allow), {
                val missing = perms.filter { ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
                if (missing.isEmpty()) onNext() else launcher.launch(missing.toTypedArray())
            })
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 01b-2 배터리 제한 풀기. 이미 풀려 있으면 건너뜀. 거절해도 다음으로 */
@Composable
internal fun BatteryStep(onNext: () -> Unit) {
    val type = LocalGoyoType.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { if (!com.goyo.app.util.BatteryLimits.isLimited(context)) onNext() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onNext() }
    Column(
        Modifier.fillMaxSize().background(GoyoColor.Black).statusBarsPadding().navigationBarsPadding().padding(horizontal = ScreenPadding + 4.dp),
    ) {
        Progress(2, onAccent = false)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(32.dp))
            Text(stringResource(R.string.battery_step_title), style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.1f), color = GoyoColor.Text)
            Spacer(Modifier.height(28.dp))
            Divider(GoyoColor.Accent35.copy(alpha = 0.3f))
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.battery_step_why), style = type.body, color = GoyoColor.Text)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.battery_step_how), style = type.bodySmall, color = GoyoColor.Text2)
        }
        PrimaryButton(stringResource(R.string.battery_step_ok), {
            runCatching { launcher.launch(com.goyo.app.util.BatteryLimits.requestIntent(context)) }.onFailure { onNext() }
        })
        Spacer(Modifier.height(8.dp))
        PrimaryButton(stringResource(R.string.perm_later), onNext, container = Color.Transparent, content = GoyoColor.Text2)
        Spacer(Modifier.height(16.dp))
    }
}

/** 01c 시간과 방식 */
@Composable
private fun TimeStep(vm: SetupViewModel, onDone: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val settings = s ?: return
    SetupLayout(step = 3, button = stringResource(R.string.setup_done), onButton = { if (settings.times.bed != settings.times.wake) onDone() }) {
        TimeAndModeSetup(settings.times.bed, settings.times.wake, settings.mode, vm::setBed, vm::setWake, vm::setMode, settings.repeatDays, vm::setRepeat)
    }
}

/** 시간과 방식 화면(홈의 [바꾸기]) */
@Composable
fun SetupScreen(onDone: () -> Unit, vm: SetupViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val settings = s ?: return
    SetupLayout(step = null, button = stringResource(R.string.setup_done), onButton = { if (settings.times.bed != settings.times.wake) onDone() }) {
        TimeAndModeSetup(settings.times.bed, settings.times.wake, settings.mode, vm::setBed, vm::setWake, vm::setMode, settings.repeatDays, vm::setRepeat)
    }
}

@Composable
private fun SetupLayout(step: Int?, button: String, onButton: () -> Unit, content: @Composable () -> Unit) {
    val type = LocalGoyoType.current
    Column(
        Modifier.fillMaxSize().background(GoyoColor.Black).statusBarsPadding().navigationBarsPadding().padding(horizontal = ScreenPadding + 4.dp),
    ) {
        if (step != null) Progress(step, onAccent = false) else Spacer(Modifier.height(24.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(28.dp))
            Text(stringResource(R.string.setup_title), style = type.screenTitle.copy(fontSize = type.screenTitle.fontSize * 1.1f), color = GoyoColor.Text)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.setup_body), style = type.body, color = GoyoColor.Text2)
            Spacer(Modifier.height(28.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        PrimaryButton(button, onButton)
        Spacer(Modifier.height(16.dp))
    }
}
