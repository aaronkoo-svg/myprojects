package com.goyo.app.ui.soundcheck

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.goyo.app.R
import android.Manifest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.audio.LiveState
import com.goyo.app.audio.Verdict
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.IconButton
import com.goyo.app.ui.components.PrimaryButton
import com.goyo.app.ui.components.ScreenPadding
import com.goyo.app.ui.components.StatusChip
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import kotlin.math.cos
import kotlin.math.sin

/**
 * 08 소리 확인. 들어오면 바로 듣고, 나가면 꺼집니다. 아무것도 저장하지 않습니다.
 * 폰을 둘 자리에서 코골이가 잘 들리는지 미리 확인하는 용도입니다.
 */
@Composable
fun SoundCheckScreen(onBack: () -> Unit, vm: SoundCheckViewModel = hiltViewModel()) {
    var hasMic by remember { mutableStateOf(vm.hasMic()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasMic = vm.hasMic()
        if (hasMic) vm.start()
    }
    // 화면이 보이는 동안만 듣기
    LifecycleStartEffect(hasMic) {
        vm.start()
        onStopOrDispose { vm.stop() }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    SoundCheckContent(
        state = state,
        measuringNow = vm.measuringNow(),
        hasMic = hasMic,
        onAllowMic = { permission.launch(Manifest.permission.RECORD_AUDIO) },
        onBack = onBack,
    )
}

@Composable
fun SoundCheckContent(state: LiveState, measuringNow: Boolean, hasMic: Boolean, onAllowMic: () -> Unit, onBack: () -> Unit) {
    val type = LocalGoyoType.current
    // 세로로 짧은 폰: 넘치면 스크롤(아래 칩·안내가 잘리지 않게)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(GoyoColor.Black).statusBarsPadding().navigationBarsPadding()) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(GoyoIcon.BACK, stringResource(R.string.back), GoyoColor.Text, onBack)
        }
        // 리포트 화면(뒤로 아래 16dp)과 같은 높이에서 시작
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sound_check_title), style = type.screenTitle, color = GoyoColor.Text)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.sound_check_body),
                style = type.body,
                color = GoyoColor.Text2,
            )
        }
        Spacer(Modifier.weight(1f))

        when {
            measuringNow -> Notice(stringResource(R.string.sound_check_busy))
            !hasMic -> {
                Notice(stringResource(R.string.sound_check_mic))
                Spacer(Modifier.height(20.dp))
                PrimaryButton(stringResource(R.string.sound_check_allow), onAllowMic)
            }
            state.failed -> Notice(stringResource(R.string.sound_check_failed))
            else -> Listening(state)
        }

        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.sound_check_leave),
            style = type.caption,
            color = GoyoColor.Text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 24.dp),
        )
    }
    }
}

@Composable
private fun Notice(text: String) {
    Text(text, style = LocalGoyoType.current.section, color = GoyoColor.Text, textAlign = TextAlign.Center)
}

@Composable
private fun Listening(state: LiveState) {
    val type = LocalGoyoType.current
    val snore = state.verdict == Verdict.SNORE
    val (title, sub) = when (state.verdict) {
        Verdict.WAITING -> stringResource(R.string.verdict_wait) to stringResource(R.string.verdict_wait_sub)
        Verdict.QUIET -> stringResource(R.string.verdict_listening) to stringResource(R.string.verdict_quiet_sub)
        Verdict.NOT_SNORE -> stringResource(R.string.verdict_listening) to stringResource(R.string.verdict_not_snore_sub)
        Verdict.SNORE -> stringResource(R.string.verdict_snore) to stringResource(R.string.verdict_snore_sub)
        Verdict.OTHER_SOUND -> stringResource(R.string.verdict_other) to stringResource(R.string.verdict_other_sub)
        Verdict.SPEECH -> stringResource(R.string.verdict_speech) to stringResource(R.string.verdict_speech_sub)
    }
    // 큰 원: 코골이일 때 라벤더로 채워짐
    Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val outer = size.minDimension / 2 - 3.dp.toPx()
            val n = 72
            for (i in 0 until n) {
                val a = 2 * Math.PI * i / n
                drawCircle(
                    if (i < (n * state.snoreScore).toInt()) GoyoColor.Accent else GoyoColor.BorderMuted,
                    2.2.dp.toPx(),
                    Offset(c.x + (outer * sin(a)).toFloat(), c.y - (outer * cos(a)).toFloat()),
                )
            }
            if (snore) drawCircle(GoyoColor.Accent, outer - 22.dp.toPx(), c) else drawCircle(GoyoColor.Divider, outer - 22.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(title, style = type.numberMedium, color = if (snore) GoyoColor.Black else GoyoColor.Text)
            Spacer(Modifier.height(4.dp))
            Text(sub, style = type.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = if (snore) GoyoColor.Black else GoyoColor.Text2)
        }
    }
    Spacer(Modifier.height(20.dp))
    Text(
        stringResource(R.string.snore_likelihood, (state.snoreScore * 100).toInt()),
        style = type.section,
        color = if (state.snoreScore >= 0.3f) GoyoColor.Accent else GoyoColor.Text2,
    )
    Spacer(Modifier.height(16.dp))
    Bars(state)
    Spacer(Modifier.height(20.dp))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(pluralStringResource(R.plurals.count_times, state.heard, state.heard), style = type.numberMedium, color = GoyoColor.Text)
        Text(stringResource(R.string.snores_heard), style = type.caption, color = GoyoColor.Text2)
    }
    Spacer(Modifier.height(20.dp))
    if (state.ready) {
        StatusChip(
            if (state.noisy) stringResource(R.string.mic_noisy) else stringResource(R.string.mic_quiet),
            color = if (state.noisy) GoyoColor.Text2 else GoyoColor.Accent,
        )
    }
}

@Composable
private fun Bars(state: LiveState) {
    val levelDesc = stringResource(R.string.sound_level_desc)
    Canvas(Modifier.width(240.dp).height(36.dp).semantics { contentDescription = levelDesc }) {
        val n = 32
        val gap = size.width / n
        val padded = List(n - state.levels.size) { null } + state.levels.takeLast(n)
        padded.forEachIndexed { i, b ->
            val lv = b?.level ?: 0f
            val h = maxOf(3.dp.toPx(), size.height * lv)
            val x = gap * i + gap / 2
            drawLine(
                if (b?.snore == true) GoyoColor.Accent else GoyoColor.BorderMuted,
                Offset(x, size.height / 2 - h / 2),
                Offset(x, size.height / 2 + h / 2),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
