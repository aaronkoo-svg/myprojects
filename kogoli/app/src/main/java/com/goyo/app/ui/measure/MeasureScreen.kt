package com.goyo.app.ui.measure

import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.goyo.app.R
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goyo.app.data.MeasureMode
import com.goyo.app.service.MeasurePhase
import com.goyo.app.service.isMeasuring
import com.goyo.app.ui.components.GoyoIcon
import com.goyo.app.ui.components.Icon
import com.goyo.app.ui.components.IconButton
import com.goyo.app.ui.components.StatusChip
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.LocalGoyoType
import com.goyo.app.util.Formats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private const val HOLD_MS = 1_500
private const val DIM_AFTER_MS = 30_000L
private val StandbyText = Color(0xFFDDDDDD)

/** 03 측정 화면, 03a 대기 화면. 화면 켜짐을 유지하지 않고 10초 뒤 어둡게 */
@Composable
fun MeasureScreen(
    onFinished: (Long?) -> Unit,
    onBack: () -> Unit = {},
    vm: MeasureViewModel = hiltViewModel(),
) {
    val type = LocalGoyoType.current
    val status by vm.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showInfo by remember { mutableStateOf(false) }
    var confirmShortStop by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    LaunchedEffect(status.phase) {
        if (status.phase == MeasurePhase.FINISHED) {
            if (status.finishedShort) {
                // 1시간보다 짧은 밤은 기록에 남기지 않아요(어젯밤 기록을 덮지 않게)
                finishMessage(status)?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
                onFinished(null)
            } else {
                onFinished(status.sessionId)
            }
        }
        if (status.phase == MeasurePhase.IDLE) onFinished(null)
    }
    val dimmed = now - lastTouch > DIM_AFTER_MS
    val activity = context.findActivity()
    DisposableEffect(dimmed) {
        activity?.window?.let { w ->
            val lp = w.attributes
            lp.screenBrightness = if (dimmed) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            w.attributes = lp
        }
        onDispose {
            activity?.window?.let { w ->
                val lp = w.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = lp
            }
        }
    }

    val measuring = status.phase.isMeasuring
    val accent = if (measuring) GoyoColor.Accent else GoyoColor.Text2

    Box(
        Modifier
            .fillMaxSize()
            .background(GoyoColor.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
                    lastTouch = System.currentTimeMillis()
                }
            },
    ) {
        // 세로로 짧은 폰: 원을 줄이고, 그래도 넘치면 스크롤(종료 버튼이 잘리지 않게)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val ringScale = (maxHeight / 760.dp).coerceIn(0.72f, 1f)
        val compact = maxHeight < 720.dp
        Column(
            Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                // 뒤로: 측정은 그대로 두고 홈으로(홈에서 [측정 화면 열기]로 돌아옴)
                IconButton(GoyoIcon.BACK, stringResource(R.string.measure_back), GoyoColor.Text2, onBack)
                Spacer(Modifier.weight(1f))
                IconButton(GoyoIcon.INFO, stringResource(R.string.settings_how), GoyoColor.Text2, { showInfo = true })
            }
            Spacer(Modifier.weight(1f))
            // 상태(측정 중/대기 중)는 원 바로 위에: 위 구석보다 잘 보이게
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(12.dp))
                Text(
                    when {
                        measuring -> stringResource(R.string.measure_on)
                        // 대기 중이면 왜 아직 기록 안 하는지(언제부터인지) 같이
                        status.mode == MeasureMode.SCHEDULED -> stringResource(R.string.measure_waiting_from, Formats.clock(status.bedAt))
                        else -> stringResource(R.string.measure_waiting)
                    },
                    style = type.section,
                    color = accent,
                )
            }
            Spacer(Modifier.height(if (compact) 20.dp else 40.dp))
            ClockRing(
                clock = Formats.clockBig(now),
                second = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).second,
                caption = when {
                    measuring -> stringResource(R.string.measure_wake, Formats.clock(status.wakeAt))
                    status.mode == MeasureMode.ON_SNORE -> stringResource(R.string.measure_on_snore)
                    else -> stringResource(R.string.measure_wake, Formats.clock(status.wakeAt))
                },
                measuring = measuring,
                scale = ringScale,
                breathStyle = BreathStyle.RING,
                // 어두워진 뒤에는 멈춤(밤새 그리느라 배터리를 쓰지 않게)
                breath = if (dimmed) ({ 0f }) else rememberBreath().let { st -> { st.value } },
            )
            Spacer(Modifier.height(if (compact) 18.dp else 36.dp))
            if (measuring) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatBlock(Formats.elapsed(now - (status.measureStartedAt ?: now)), stringResource(R.string.measure_elapsed))
                    Box(Modifier.width(1.dp).height(48.dp).background(GoyoColor.BorderMuted))
                    StatBlock(pluralStringResource(R.plurals.minutes_only, status.snoreMinutes, status.snoreMinutes), stringResource(R.string.measure_snores))
                }
                Spacer(Modifier.height(28.dp))
                LevelBars(status.levels.map { it.level to it.snore })
            } else {
                StatusChip(
                    when {
                        !status.classifierReady -> stringResource(R.string.mic_not_ready)
                        status.audioGap -> stringResource(R.string.mic_no_audio)
                        status.noisy -> stringResource(R.string.mic_noisy)
                        else -> stringResource(R.string.mic_quiet)
                    },
                    color = if (status.audioGap || !status.classifierReady) GoyoColor.Text2 else GoyoColor.Accent,
                )
                Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                Text(
                    stringResource(R.string.measure_standby_note),
                    style = type.body,
                    color = GoyoColor.Text2,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            HoldToStop(measuring, onStop = {
                // 1시간이 안 됐으면 끄기 전에 기록이 안 남는다고 묻기(끈 뒤에 알리면 늦음)
                val measured = now - (status.measureStartedAt ?: now)
                if (measuring && measured < 60 * 60_000L) confirmShortStop = true else vm.stop()
            })
            Spacer(Modifier.height(10.dp))
            Text(
                if (measuring) stringResource(R.string.measure_hold_dim) else stringResource(R.string.measure_hold),
                style = type.caption,
                color = GoyoColor.Text2,
            )
            Spacer(Modifier.height(16.dp))
        }
        }
        if (dimmed) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)))
    }

    if (confirmShortStop) {
        AlertDialog(
            onDismissRequest = { confirmShortStop = false },
            confirmButton = { TextButton({ confirmShortStop = false; vm.stop() }) { Text(stringResource(R.string.stop_short_ok), color = GoyoColor.Text2) } },
            dismissButton = { TextButton({ confirmShortStop = false }) { Text(stringResource(R.string.stop_short_keep), color = GoyoColor.Accent) } },
            title = { Text(stringResource(R.string.stop_short_title), style = type.section, color = GoyoColor.Text) },
            text = { Text(stringResource(R.string.stop_short_text), style = type.body, color = GoyoColor.Text2) },
            containerColor = GoyoColor.Surface,
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton({ showInfo = false }) { Text(stringResource(R.string.common_ok), color = GoyoColor.Accent) } },
            title = { Text(stringResource(R.string.measure_info_title), style = type.section, color = GoyoColor.Text) },
            text = {
                Text(
                    stringResource(R.string.measure_info_text),
                    style = type.body,
                    color = GoyoColor.Text2,
                )
            },
            containerColor = GoyoColor.Surface,
        )
    }
}

/** 초를 보여 주는 방식: 숫자 / 점 하나가 돈다 / 점이 차오른다 */
internal enum class SecondsStyle { TEXT, HAND, FILL }

/** 숨 쉬는 효과: 없음 / 바깥 점 60개가 숨 쉬듯 밝아졌다 어두워짐 */
internal enum class BreathStyle { NONE, RING }

/** 숨 한 번 8초: 들숨 3.2초 동안 0→1, 날숨 4.8초 동안 1→0 */
@Composable
private fun rememberBreath(): androidx.compose.runtime.State<Float> =
    androidx.compose.animation.core.rememberInfiniteTransition(label = "breath").animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.keyframes {
                durationMillis = 8_000
                0f at 0 using androidx.compose.animation.core.FastOutSlowInEasing
                1f at 3_200 using androidx.compose.animation.core.FastOutSlowInEasing
            },
        ),
        label = "breath",
    )

@Composable
internal fun ClockRing(
    clock: String, second: Int, caption: String, measuring: Boolean, style: SecondsStyle = SecondsStyle.FILL, scale: Float = 1f,
    breathStyle: BreathStyle = BreathStyle.NONE, breath: () -> Float = { 0f },
) {
    // 짧은 화면에서는 그림 전체(점·글자)를 같이 줄임
    Box(Modifier.size(260.dp * scale), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(260.dp).graphicsLayer(scaleX = scale, scaleY = scale)) {
            ClockRingContent(clock, second, caption, measuring, style, breathStyle, breath)
        }
    }
}

@Composable
private fun ClockRingContent(clock: String, second: Int, caption: String, measuring: Boolean, style: SecondsStyle, breathStyle: BreathStyle, breath: () -> Float) {
    val type = LocalGoyoType.current
    val baseDot = if (measuring) GoyoColor.Accent else GoyoColor.Text2
    val ringColor = if (measuring) GoyoColor.Accent35 else GoyoColor.Divider
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val outer = size.minDimension / 2 - 4.dp.toPx()
            // 그리는 단계에서만 읽어서, 숨 쉬는 동안 화면 전체를 다시 만들지 않음
            val b = breath()
            val ringAlpha = if (breathStyle == BreathStyle.RING) 0.35f + 0.65f * b else 1f
            val dotColor = baseDot.copy(alpha = ringAlpha)
            val dimDot = baseDot.copy(alpha = 0.28f * ringAlpha)
            // 바깥 점 60개 = 1분. 12시 방향이 0초
            val n = 60
            for (i in 0 until n) {
                val a = 2 * Math.PI * i / n - Math.PI / 2
                val p = Offset(c.x + (outer * cos(a)).toFloat(), c.y + (outer * sin(a)).toFloat())
                when (style) {
                    SecondsStyle.TEXT -> drawCircle(dotColor, 2.2.dp.toPx(), p)
                    SecondsStyle.HAND ->
                        if (i == second) drawCircle(dotColor, 4.2.dp.toPx(), p) else drawCircle(dimDot, 2.2.dp.toPx(), p)
                    SecondsStyle.FILL ->
                        drawCircle(if (i <= second) dotColor else dimDot, if (i == second) 3.4.dp.toPx() else 2.2.dp.toPx(), p)
                }
            }
            // 안쪽 원도 같이 숨 쉼
            drawCircle(ringColor.copy(alpha = ringColor.alpha * ringAlpha), outer - 22.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val clockColor = if (measuring) GoyoColor.Accent else StandbyText
            if (style == SecondsStyle.TEXT) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(clock, style = type.measureClock.copy(fontSize = type.measureClock.fontSize * 0.82f), color = clockColor)
                    Text(
                        "%02d".format(second),
                        style = type.measureClock.copy(fontSize = type.measureClock.fontSize * 0.3f),
                        color = clockColor,
                        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
                    )
                }
            } else {
                // 가운데 시각도 바깥 점과 같이 숨 쉼(그리는 단계에서만 읽어 다시 만들지 않음). 읽히게 40% 아래로는 안 내려감
                Text(
                    clock,
                    style = type.measureClock,
                    color = clockColor,
                    modifier = if (breathStyle == BreathStyle.RING) Modifier.graphicsLayer { alpha = 0.4f + 0.6f * breath() } else Modifier,
                )
            }
            Text(caption, style = type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = GoyoColor.Text2)
        }
    }
}

@Composable
private fun StatBlock(value: String, label: String) {
    val type = LocalGoyoType.current
    Column(Modifier.width(110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = type.numberMedium, color = GoyoColor.Text)
        Text(label, style = type.caption, color = GoyoColor.Text2)
    }
}

/** 소리 레벨 막대: 코골이 창만 라벤더 */
@Composable
private fun LevelBars(levels: List<Pair<Float, Boolean>>) {
    val levelDesc = stringResource(R.string.sound_level)
    Canvas(
        Modifier.width(200.dp).height(32.dp).semantics { contentDescription = levelDesc },
    ) {
        val n = 32
        val gap = size.width / n
        val padded = List(n - levels.size) { 0f to false } + levels.takeLast(n)
        padded.forEachIndexed { i, (lv, snore) ->
            val h = maxOf(3.dp.toPx(), size.height * lv)
            val x = gap * i + gap / 2
            drawLine(
                if (snore) GoyoColor.Accent else GoyoColor.BorderMuted,
                Offset(x, size.height / 2 - h / 2),
                Offset(x, size.height / 2 + h / 2),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/** 1.5초 길게 눌러 종료. 누르는 동안만 원이 채워짐 */
@Composable
private fun HoldToStop(measuring: Boolean, onStop: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val color = if (measuring) GoyoColor.Accent else GoyoColor.Text2
    val stopDesc = stringResource(R.string.measure_stop_desc)
    val stopLabel = stringResource(R.string.measure_stop)
    Box(
        Modifier
            .size(76.dp)
            .semantics {
                role = Role.Button
                contentDescription = stopDesc
                onClick(label = stopLabel) { onStop(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val job = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                        onStop()
                    }
                    waitForUpOrCancellation()
                    if (progress.value < 1f) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(200)) }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            drawCircle(color, size.minDimension / 2 - stroke, style = Stroke(stroke))
            if (progress.value > 0f) {
                val s = 4.dp.toPx()
                drawArc(
                    color, -90f, 360f * progress.value, false,
                    topLeft = Offset(s / 2, s / 2),
                    size = Size(size.width - s, size.height - s),
                    style = Stroke(s, cap = StrokeCap.Round),
                )
            }
        }
        Icon(GoyoIcon.STOP, color, size = 34.dp)
    }
}

fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** 기록하지 않고 끝났을 때 안내. 측정이 아예 시작되지 않았으면(취침 시각 전에 끔) 안내 없이 홈으로 */
internal fun finishMessage(status: com.goyo.app.service.MeasureStatus): Int? =
    if (status.finishedBeforeStart) null
    else R.string.measure_too_short
