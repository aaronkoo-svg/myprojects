package com.goyo.app.ui.measure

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
                android.widget.Toast.makeText(context, finishMessage(status), android.widget.Toast.LENGTH_LONG).show()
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
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                // 뒤로: 측정은 그대로 두고 홈으로(홈에서 [측정 화면 열기]로 돌아옴)
                IconButton(GoyoIcon.BACK, "홈으로. 측정은 계속돼요", GoyoColor.Text2, onBack)
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(12.dp))
                Text(if (measuring) "측정 중" else "대기 중", style = type.section, color = accent, modifier = Modifier.weight(1f))
                IconButton(GoyoIcon.INFO, "측정 방식 안내", GoyoColor.Text2, { showInfo = true })
            }
            Spacer(Modifier.weight(1f))
            ClockRing(
                clock = Formats.clock(now),
                caption = when {
                    measuring -> "기상 ${Formats.clock(status.wakeAt)}"
                    status.mode == MeasureMode.ON_SNORE -> "코골이가 들리면 측정해요"
                    else -> "${Formats.clock(status.bedAt)}부터 측정해요"
                },
                measuring = measuring,
            )
            Spacer(Modifier.height(36.dp))
            if (measuring) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatBlock(Formats.elapsed(now - (status.measureStartedAt ?: now)), "경과")
                    Box(Modifier.width(1.dp).height(48.dp).background(GoyoColor.BorderMuted))
                    StatBlock("${status.snoreCount}번", "코골이")
                }
                Spacer(Modifier.height(28.dp))
                LevelBars(status.levels.map { it.level to it.snore })
            } else {
                StatusChip(
                    when {
                        !status.classifierReady -> "코골이 감지를 준비하지 못했어요"
                        status.audioGap -> "마이크 소리가 들어오지 않아요"
                        status.noisy -> "마이크 정상 · 주변이 시끄러워요"
                        else -> "마이크 정상 · 주변이 조용해요"
                    },
                    color = if (status.audioGap || !status.classifierReady) GoyoColor.Text2 else GoyoColor.Accent,
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    "지금은 듣기만 하고 아무것도 저장하지 않아요.\n화면을 꺼도 괜찮아요.",
                    style = type.body,
                    color = GoyoColor.Text2,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            HoldToStop(measuring, onStop = vm::stop)
            Spacer(Modifier.height(10.dp))
            Text(
                if (measuring) "길게 눌러 종료 · 10초 뒤 화면이 어두워져요" else "길게 눌러 종료",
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
            confirmButton = { TextButton({ showInfo = false }) { Text("확인", color = GoyoColor.Accent) } },
            title = { Text("이렇게 측정해요", style = type.section, color = GoyoColor.Text) },
            text = {
                Text(
                    "폰 안에서 소리를 듣고 코골이만 골라 기록해요. 다른 소리와 말소리는 저장하지 않아요.\n\n" +
                        "화면을 꺼도 측정은 계속되고, 기상 시각에 자동으로 끝나요. 충전기에 연결해 두면 끊기지 않아요.",
                    style = type.body,
                    color = GoyoColor.Text2,
                )
            },
            containerColor = GoyoColor.Surface,
        )
    }
}

@Composable
private fun ClockRing(clock: String, caption: String, measuring: Boolean) {
    val type = LocalGoyoType.current
    val dotColor = if (measuring) GoyoColor.Accent else GoyoColor.Text2
    val ringColor = if (measuring) GoyoColor.Accent35 else GoyoColor.Divider
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val outer = size.minDimension / 2 - 3.dp.toPx()
            val n = 72
            for (i in 0 until n) {
                val a = 2 * Math.PI * i / n
                drawCircle(dotColor, 2.2.dp.toPx(), Offset(c.x + (outer * cos(a)).toFloat(), c.y + (outer * sin(a)).toFloat()))
            }
            drawCircle(ringColor, outer - 22.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock, style = type.measureClock, color = if (measuring) GoyoColor.Accent else StandbyText)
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
    Canvas(
        Modifier.width(200.dp).height(32.dp).semantics { contentDescription = "소리 레벨" },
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
    Box(
        Modifier
            .size(76.dp)
            .semantics {
                role = Role.Button
                contentDescription = "측정 종료. 길게 누르세요"
                onClick(label = "측정 종료") { onStop(); true }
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

/** 기록하지 않고 끝났을 때 안내. 측정이 아예 시작되지 않았는지, 짧았는지 구분 */
internal fun finishMessage(status: com.goyo.app.service.MeasureStatus): String =
    if (status.finishedBeforeStart) "${Formats.clock(status.bedAt)} 측정 시작 전에 꺼서 기록하지 않았어요"
    else "측정한 시간이 1시간보다 짧아 기록하지 않았어요"
