package com.goyo.app.ui.measure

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
private const val DIM_AFTER_MS = 10_000L
private val StandbyText = Color(0xFFDDDDDD)

/** 03 측정 화면, 03a 대기 화면. 화면 켜짐을 유지하지 않고 10초 뒤 어둡게 */
@Composable
fun MeasureScreen(
    onFinished: (Long?) -> Unit,
    onBack: () -> Unit = {},
    headerStyle: HeaderStyle = HeaderStyle.CURRENT,
    vm: MeasureViewModel = hiltViewModel(),
) {
    val type = LocalGoyoType.current
    val status by vm.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showInfo by remember { mutableStateOf(false) }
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
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val left = ((status.bedAt - now) / 60_000).coerceAtLeast(0)
            val leftText = if (left >= 60) "${left / 60}시간 ${left % 60}분" else "${left}분"
            if (headerStyle == HeaderStyle.CURRENT || measuring) {
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                // 뒤로: 측정은 그대로 두고 홈으로(홈에서 [측정 화면 열기]로 돌아옴)
                IconButton(GoyoIcon.BACK, stringResource(R.string.measure_back), GoyoColor.Text2, onBack)
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(12.dp))
                Text(if (measuring) stringResource(R.string.measure_on) else stringResource(R.string.measure_waiting), style = type.section, color = accent, modifier = Modifier.weight(1f))
                IconButton(GoyoIcon.INFO, stringResource(R.string.settings_how), GoyoColor.Text2, { showInfo = true })
            }
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(GoyoIcon.BACK, stringResource(R.string.measure_back), GoyoColor.Text2, onBack)
                    Spacer(Modifier.weight(1f))
                    IconButton(GoyoIcon.INFO, stringResource(R.string.settings_how), GoyoColor.Text2, { showInfo = true })
                }
                when (headerStyle) {
                    HeaderStyle.BIG -> Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("대기 중", style = type.displayTitle.copy(fontSize = type.displayTitle.fontSize * 0.75f), color = StandbyText)
                        Spacer(Modifier.height(6.dp))
                        Text("${Formats.clock(status.bedAt)}에 측정을 시작해요 · ${leftText} 남음", style = type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = GoyoColor.Text2)
                    }
                    HeaderStyle.CHIP -> Row(
                        Modifier.padding(top = 12.dp).clip(CircleShape).then(androidx.compose.ui.Modifier.border(2.dp, StandbyText, CircleShape)).padding(horizontal = 22.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(StandbyText))
                        Spacer(Modifier.width(10.dp))
                        Text("대기 중 · ${leftText} 뒤 측정 시작", style = type.section, color = StandbyText)
                    }
                    else -> Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(GoyoColor.Surface).padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(StandbyText))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("대기 중", style = type.section.copy(fontSize = type.section.fontSize * 1.2f), color = StandbyText)
                            Text("${Formats.clock(status.bedAt)}부터 측정 · ${leftText} 남음", style = type.bodySmall, color = GoyoColor.Text2)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            ClockRing(
                clock = Formats.clockBig(now),
                second = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).second,
                caption = when {
                    measuring -> stringResource(R.string.measure_wake, Formats.clock(status.wakeAt))
                    status.mode == MeasureMode.ON_SNORE -> stringResource(R.string.measure_on_snore)
                    else -> stringResource(R.string.measure_from, Formats.clock(status.bedAt))
                },
                measuring = measuring,
            )
            Spacer(Modifier.height(36.dp))
            if (measuring) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatBlock(Formats.elapsed(now - (status.measureStartedAt ?: now)), stringResource(R.string.measure_elapsed))
                    Box(Modifier.width(1.dp).height(48.dp).background(GoyoColor.BorderMuted))
                    StatBlock(pluralStringResource(R.plurals.count_times, status.snoreCount, status.snoreCount), stringResource(R.string.measure_snores))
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
                Spacer(Modifier.height(24.dp))
                Text(
                    stringResource(R.string.measure_standby_note),
                    style = type.body,
                    color = GoyoColor.Text2,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            HoldToStop(measuring, onStop = vm::stop)
            Spacer(Modifier.height(10.dp))
            Text(
                if (measuring) stringResource(R.string.measure_hold_dim) else stringResource(R.string.measure_hold),
                style = type.caption,
                color = GoyoColor.Text2,
            )
            Spacer(Modifier.height(16.dp))
        }
        if (dimmed) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)))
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

/** 대기 중 머리 표시 시안 */
enum class HeaderStyle { CURRENT, BIG, CHIP, BAND }

/** 초를 보여 주는 방식: 숫자 / 점 하나가 돈다 / 점이 차오른다 */
internal enum class SecondsStyle { TEXT, HAND, FILL }

@Composable
internal fun ClockRing(clock: String, second: Int, caption: String, measuring: Boolean, style: SecondsStyle = SecondsStyle.FILL) {
    val type = LocalGoyoType.current
    val dotColor = if (measuring) GoyoColor.Accent else GoyoColor.Text2
    val dimDot = dotColor.copy(alpha = 0.28f)
    val ringColor = if (measuring) GoyoColor.Accent35 else GoyoColor.Divider
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val outer = size.minDimension / 2 - 4.dp.toPx()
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
            drawCircle(ringColor, outer - 22.dp.toPx(), c, style = Stroke(1.dp.toPx()))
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
                Text(clock, style = type.measureClock, color = clockColor)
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
