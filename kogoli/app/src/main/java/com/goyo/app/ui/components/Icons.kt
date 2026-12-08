package com.goyo.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 앱에서 쓰는 단순 선 아이콘(Canvas). 이모지·반짝이 아이콘 없음 */
enum class GoyoIcon { MOON, CHART, SUN, BACK, CHEVRON_RIGHT, CHEVRON_DOWN, PLAY, PAUSE, STOP, INFO, ARROW_UP, ARROW_RIGHT, WAVE, PREV, NEXT, CLOSE }

@Composable
fun Icon(icon: GoyoIcon, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val s = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * w, y * w)
        fun poly(pts: List<Offset>, closed: Boolean = false, fill: Boolean = false) {
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
                if (closed) close()
            }
            if (fill) drawPath(path, color) else drawPath(path, color, style = s)
        }
        when (icon) {
            GoyoIcon.MOON -> {
                // 초승달: 원에서 오른쪽 위로 비껴 놓은 원을 뺀 모양의 테두리
                val outer = Path().apply { addOval(Rect(p(0.16f, 0.16f), androidx.compose.ui.geometry.Size(0.68f * w, 0.68f * w))) }
                val bite = Path().apply { addOval(Rect(p(0.36f, 0.06f), androidx.compose.ui.geometry.Size(0.6f * w, 0.6f * w))) }
                drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, outer, bite), color, style = s)
            }
            GoyoIcon.CHART -> {
                drawLine(color, p(0.25f, 0.82f), p(0.25f, 0.50f), s.width, StrokeCap.Round)
                drawLine(color, p(0.50f, 0.82f), p(0.50f, 0.20f), s.width, StrokeCap.Round)
                drawLine(color, p(0.75f, 0.82f), p(0.75f, 0.40f), s.width, StrokeCap.Round)
            }
            GoyoIcon.SUN -> {
                drawCircle(color, w * 0.15f, p(0.5f, 0.5f), style = s)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val c = p(0.5f, 0.5f)
                    val r1 = w * 0.28f
                    val r2 = w * 0.40f
                    drawLine(
                        color,
                        Offset(c.x + (r1 * kotlin.math.cos(a)).toFloat(), c.y + (r1 * kotlin.math.sin(a)).toFloat()),
                        Offset(c.x + (r2 * kotlin.math.cos(a)).toFloat(), c.y + (r2 * kotlin.math.sin(a)).toFloat()),
                        s.width, StrokeCap.Round,
                    )
                }
            }
            GoyoIcon.BACK -> poly(listOf(p(0.62f, 0.2f), p(0.32f, 0.5f), p(0.62f, 0.8f)))
            GoyoIcon.CHEVRON_RIGHT -> poly(listOf(p(0.38f, 0.2f), p(0.68f, 0.5f), p(0.38f, 0.8f)))
            GoyoIcon.CHEVRON_DOWN -> poly(listOf(p(0.22f, 0.38f), p(0.5f, 0.66f), p(0.78f, 0.38f)))
            GoyoIcon.PLAY -> poly(listOf(p(0.32f, 0.2f), p(0.80f, 0.5f), p(0.32f, 0.8f)), closed = true, fill = true)
            GoyoIcon.PAUSE -> {
                drawRect(color, p(0.28f, 0.2f), androidx.compose.ui.geometry.Size(0.14f * w, 0.6f * w))
                drawRect(color, p(0.58f, 0.2f), androidx.compose.ui.geometry.Size(0.14f * w, 0.6f * w))
            }
            GoyoIcon.STOP -> drawRoundRect(color, p(0.25f, 0.25f), androidx.compose.ui.geometry.Size(0.5f * w, 0.5f * w), androidx.compose.ui.geometry.CornerRadius(0.08f * w))
            GoyoIcon.INFO -> {
                drawCircle(color, w * 0.42f, p(0.5f, 0.5f), style = Stroke(w * 0.06f))
                drawLine(color, p(0.5f, 0.45f), p(0.5f, 0.72f), w * 0.07f, StrokeCap.Round)
                drawCircle(color, w * 0.045f, p(0.5f, 0.31f))
            }
            GoyoIcon.ARROW_UP -> {
                drawLine(color, p(0.5f, 0.85f), p(0.5f, 0.2f), s.width * 1.4f, StrokeCap.Round)
                poly(listOf(p(0.25f, 0.45f), p(0.5f, 0.15f), p(0.75f, 0.45f)), closed = true, fill = true)
            }
            GoyoIcon.WAVE -> {
                // 소리 막대 4개(측정 테스트)
                listOf(0.2f to 0.18f, 0.4f to 0.32f, 0.6f to 0.24f, 0.8f to 0.12f).forEach { (x, h) ->
                    drawLine(color, p(x, 0.5f - h), p(x, 0.5f + h), s.width * 1.2f, StrokeCap.Round)
                }
            }
            GoyoIcon.NEXT -> {
                poly(listOf(p(0.22f, 0.2f), p(0.66f, 0.5f), p(0.22f, 0.8f)), closed = true, fill = true)
                drawRect(color, p(0.70f, 0.2f), androidx.compose.ui.geometry.Size(0.1f * w, 0.6f * w))
            }
            GoyoIcon.PREV -> {
                poly(listOf(p(0.78f, 0.2f), p(0.34f, 0.5f), p(0.78f, 0.8f)), closed = true, fill = true)
                drawRect(color, p(0.20f, 0.2f), androidx.compose.ui.geometry.Size(0.1f * w, 0.6f * w))
            }
            GoyoIcon.CLOSE -> {
                drawLine(color, p(0.22f, 0.22f), p(0.78f, 0.78f), s.width * 1.3f, StrokeCap.Round)
                drawLine(color, p(0.78f, 0.22f), p(0.22f, 0.78f), s.width * 1.3f, StrokeCap.Round)
            }
            GoyoIcon.ARROW_RIGHT -> {
                drawLine(color, p(0.15f, 0.5f), p(0.82f, 0.5f), s.width, StrokeCap.Round)
                poly(listOf(p(0.55f, 0.25f), p(0.82f, 0.5f), p(0.55f, 0.75f)))
            }
        }
    }
}
