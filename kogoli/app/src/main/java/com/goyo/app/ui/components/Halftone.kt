package com.goyo.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.goyo.app.ui.theme.GoyoColor
import com.goyo.app.ui.theme.NightArt
import kotlin.math.hypot

/** 망점 그림 종류: 원(달), 구름, 구름+번개 1·2·3개 */
enum class ArtShape(val bolts: Int = 0) { DISC, CLOUD, STORM(1), STORM2(2), STORM3(3) }

fun NightArt.toShape(): ArtShape = when (this) {
    NightArt.MOON -> ArtShape.DISC
    NightArt.CLOUD -> ArtShape.CLOUD
    NightArt.STORM -> ArtShape.STORM
    NightArt.STORM2 -> ArtShape.STORM2
    NightArt.STORM3 -> ArtShape.STORM3
}

/**
 * 망점 그림. 검정 도형 위에 라벤더 점을 깔고, 왼쪽 위가 밝은 원형 그라데이션으로 점의 진하기를 정합니다.
 * 이미지 파일 없이 Canvas로 그립니다. 그라데이션 색은 쓰지 않고 점의 불투명도·크기만 바꿉니다.
 */
@Composable
fun HalftoneArt(
    shape: ArtShape,
    modifier: Modifier = Modifier,
    dotColor: Color = GoyoColor.Accent,
    bodyColor: Color = GoyoColor.Black,
    boltColor: Color = GoyoColor.Black,
) {
    Canvas(modifier) { drawHalftone(shape, Rect(Offset.Zero, size), dotColor, bodyColor, boltColor) }
}

/** [bodyColor]·[boltColor]: 라벤더 위에서는 검정, 어두운 바탕(목록의 작은 커버)에서는 회색 몸통·라벤더 번개 */
fun DrawScope.drawHalftone(
    shape: ArtShape,
    bounds: Rect,
    dotColor: Color = GoyoColor.Accent,
    bodyColor: Color = GoyoColor.Black,
    boltColor: Color = GoyoColor.Black,
) {
    val body = when (shape) {
        ArtShape.DISC -> Path().apply { addOval(bounds) }
        ArtShape.CLOUD -> cloudPath(bounds)
        else -> cloudPath(bounds.copy(bottom = bounds.top + bounds.height * 0.72f))
    }
    val b = body.getBounds()
    drawPath(body, bodyColor)
    clipPath(body) {
        // 시안 SVG와 같은 규칙: 점 간격은 그림 크기의 약 3%(3.2~5dp), 반지름은 간격의 27%
        // 마스크는 (0.32, 0.30)에서 반지름 0.75 원형: 불투명도 1 → 0.45(중간) → 0(끝)
        val spacing = (b.minDimension * 0.03f).coerceIn(3.2.dp.toPx(), 5.dp.toPx())
        val radius = spacing * 0.27f
        val light = Offset(b.left + b.width * 0.32f, b.top + b.height * 0.30f)
        val reach = b.width * 0.75f
        var y = b.top + spacing / 2
        while (y < b.bottom) {
            var x = b.left + spacing / 2
            while (x < b.right) {
                val t = (hypot(x - light.x, y - light.y) / reach).coerceIn(0f, 1f)
                val alpha = if (t < 0.5f) 1f - 1.1f * t else 0.45f * (1f - (t - 0.5f) / 0.5f)
                if (alpha > 0.02f) drawCircle(dotColor.copy(alpha = alpha), radius = radius, center = Offset(x, y))
                x += spacing
            }
            y += spacing
        }
    }
    // 번개: 1개는 가운데, 2개는 양옆, 3개는 가운데+양옆(옆은 조금 작게)
    val bolts = when (shape.bolts) {
        1 -> listOf(0f to 1f)
        2 -> listOf(-0.17f to 0.88f, 0.17f to 0.88f)
        3 -> listOf(-0.3f to 0.75f, 0f to 0.95f, 0.3f to 0.75f)
        else -> emptyList()
    }
    bolts.forEach { (dx, scale) -> drawPath(boltPath(bounds, dx, scale), boltColor) }
}

private fun cloudPath(r: Rect): Path {
    fun circle(cx: Float, cy: Float, rad: Float) = Path().apply {
        addOval(Rect(Offset(r.left + cx * r.width - rad * r.width, r.top + cy * r.height - rad * r.width), Size(2 * rad * r.width, 2 * rad * r.width)))
    }
    // 세 개의 원을 합쳐 구름 모양
    val left = circle(0.28f, 0.62f, 0.22f)
    val mid = circle(0.52f, 0.46f, 0.28f)
    val right = circle(0.76f, 0.62f, 0.20f)
    val base = Path().apply {
        addRect(Rect(r.left + 0.28f * r.width, r.top + 0.55f * r.height, r.left + 0.76f * r.width, r.top + (0.62f * r.height + 0.20f * r.width)))
    }
    val a = Path.combine(PathOperation.Union, left, mid)
    val c = Path.combine(PathOperation.Union, a, right)
    return Path.combine(PathOperation.Union, c, base)
}

/** 번개 하나. [dx]: 가로로 옮김(그림 너비 비율), [scale]: 크기(위쪽 끝 기준) */
private fun boltPath(r: Rect, dx: Float = 0f, scale: Float = 1f): Path {
    val cx = 0.53f
    val top = 0.58f
    fun p(x: Float, y: Float) = Offset(
        r.left + (cx + dx + (x - cx) * scale) * r.width,
        r.top + (top + (y - top) * scale) * r.height,
    )
    return Path().apply {
        val pts = listOf(p(0.56f, 0.58f), p(0.40f, 0.80f), p(0.51f, 0.80f), p(0.42f, 1.0f), p(0.66f, 0.72f), p(0.55f, 0.72f), p(0.64f, 0.58f))
        moveTo(pts[0].x, pts[0].y)
        pts.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
}
