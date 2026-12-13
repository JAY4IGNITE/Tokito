package com.teamtokito.tokito.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/*
 * Tokito brand mark & logo tile (branding/tokito-logo):
 *  - Primary:    #0F2E35
 *  - Accent:     #D96B2B
 *  - Background: #F7EFE6
 *  - Surface:    #0B1217
 *
 * Geometric isometric mark sheared at k = 0.50 (2:1 isometric slope, -26.565 deg)
 * matching branding/tokito-logo/svg/tokito-icon-primary.svg and tokito-mark.svg.
 */

object TokitoBrandPalette {
    val Primary = Color(0xFF0F2E35)
    val PrimaryLight = Color(0xFF143D46)
    val Accent = Color(0xFFD96B2B)
    val AccentLight = Color(0xFFE67B38)
    val Cream = Color(0xFFF7EFE6)
    val Surface = Color(0xFF0B1217)
}

private const val MARK_SHEAR_K = 0.50f

private data class RoundedVertex(val u: Float, val v: Float, val r: Float)

private val LEFT_MARK_VERTICES = listOf(
    RoundedVertex(0f, 0f, 5.0f),
    RoundedVertex(73f, 0f, 4.5f),
    RoundedVertex(73f, 23f, 4.5f),
    RoundedVertex(27f, 23f, 2.4f),
    RoundedVertex(27f, 34f, 2.4f),
    RoundedVertex(43f, 34f, 3.8f),
    RoundedVertex(43f, 57f, 4.5f),
    RoundedVertex(0f, 57f, 5.0f),
)

private val RIGHT_MARK_VERTICES = listOf(
    RoundedVertex(52f, 34f, 4.5f),
    RoundedVertex(100f, 34f, 4.5f),
    RoundedVertex(100f, 82f, 4.5f),
    RoundedVertex(52f, 82f, 4.5f),
)

private fun buildShearedMarkPath(
    vertices: List<RoundedVertex>,
    scale: Float,
    ox: Float,
    oy: Float
): Path {
    fun tx(u: Float): Float = ox + u * scale
    fun ty(u: Float, v: Float): Float = oy + (v - MARK_SHEAR_K * u) * scale

    val n = vertices.size
    val path = Path()
    for (i in 0 until n) {
        val prev = vertices[(i - 1 + n) % n]
        val curr = vertices[i]
        val next = vertices[(i + 1) % n]

        val v1x = prev.u - curr.u
        val v1y = prev.v - curr.v
        val d1 = kotlin.math.hypot(v1x, v1y)

        val v2x = next.u - curr.u
        val v2y = next.v - curr.v
        val d2 = kotlin.math.hypot(v2x, v2y)

        val t = minOf(curr.r, d1 * 0.45f, d2 * 0.45f)
        val ax = curr.u + (v1x / d1) * t
        val ay = curr.v + (v1y / d1) * t
        val bx = curr.u + (v2x / d2) * t
        val by = curr.v + (v2y / d2) * t

        if (i == 0) {
            path.moveTo(tx(ax), ty(ax, ay))
        } else {
            path.lineTo(tx(ax), ty(ax, ay))
        }
        path.quadraticTo(
            tx(curr.u), ty(curr.u, curr.v),
            tx(bx), ty(bx, by)
        )
    }
    path.close()
    return path
}

/**
 * Draws the two-piece isometric Tokito brand mark centered in [size].
 * Supports independent offsets, scales, and alphas for animated splash entrances.
 */
fun DrawScope.drawTokitoMark(
    widthFraction: Float = 0.72f,
    leftBrush: Brush = SolidColor(TokitoBrandPalette.Cream),
    rightBrush: Brush = SolidColor(TokitoBrandPalette.Accent),
    leftOffset: Offset = Offset.Zero,
    rightOffset: Offset = Offset.Zero,
    leftScale: Float = 1f,
    rightScale: Float = 1f,
    leftAlpha: Float = 1f,
    rightAlpha: Float = 1f
) {
    val targetW = size.minDimension * widthFraction
    val scale = targetW / 100f
    val ox = size.width / 2f - 50f * scale
    val oy = size.height / 2f - 9.75f * scale

    if (leftAlpha > 0.001f) {
        val lox = ox + leftOffset.x
        val loy = oy + leftOffset.y
        val pivot = Offset(lox + 30f * scale, loy + 12f * scale)
        withTransform({ scale(leftScale, leftScale, pivot = pivot) }) {
            drawPath(
                path = buildShearedMarkPath(LEFT_MARK_VERTICES, scale, lox, loy),
                brush = leftBrush,
                alpha = leftAlpha.coerceIn(0f, 1f)
            )
        }
    }
    if (rightAlpha > 0.001f) {
        val rox = ox + rightOffset.x
        val roy = oy + rightOffset.y
        val pivot = Offset(rox + 76f * scale, roy + 20f * scale)
        withTransform({ scale(rightScale, rightScale, pivot = pivot) }) {
            drawPath(
                path = buildShearedMarkPath(RIGHT_MARK_VERTICES, scale, rox, roy),
                brush = rightBrush,
                alpha = rightAlpha.coerceIn(0f, 1f)
            )
        }
    }
}

/** Standalone Tokito isometric vector mark. */
@Composable
fun TokitoMark(
    modifier: Modifier = Modifier,
    widthFraction: Float = 0.84f,
    onDark: Boolean = true,
    leftOffset: Offset = Offset.Zero,
    rightOffset: Offset = Offset.Zero,
    leftScale: Float = 1f,
    rightScale: Float = 1f,
    leftAlpha: Float = 1f,
    rightAlpha: Float = 1f
) {
    val leftColor = if (onDark) TokitoBrandPalette.Cream else TokitoBrandPalette.Primary
    val rightColor = TokitoBrandPalette.Accent
    Canvas(modifier) {
        drawTokitoMark(
            widthFraction = widthFraction,
            leftBrush = SolidColor(leftColor),
            rightBrush = SolidColor(rightColor),
            leftOffset = leftOffset,
            rightOffset = rightOffset,
            leftScale = leftScale,
            rightScale = rightScale,
            leftAlpha = leftAlpha,
            rightAlpha = rightAlpha
        )
    }
}

/** How the eyes look. Kept for backwards compatibility with any callers. */
@Immutable
data class FaceExpression(
    val eyeOpen: Float = 1f,
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val squint: Float = 0f
)

private val SKEW = tan(Math.toRadians(-8.0)).toFloat()

fun DrawScope.drawTokitoBody(center: Offset, radius: Float, colors: TokitoColors, outline: Path? = null) {
    val highlightTone = lerp(colors.accentFill, Color.White, 0.24f)
    val brush = Brush.radialGradient(
        0f to highlightTone,
        0.55f to colors.accentFill,
        1f to colors.accentDeep,
        center = Offset(center.x - radius * 0.28f, center.y - radius * 0.4f),
        radius = radius * 1.64f
    )
    if (outline != null) drawPath(outline, brush) else drawCircle(brush, radius, center)
    drawArc(
        color = colors.specular.copy(alpha = 0.4f),
        startAngle = 190f,
        sweepAngle = 70f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.77f, center.y - radius * 0.77f),
        size = Size(radius * 1.54f, radius * 1.54f),
        style = Stroke(width = radius * 0.065f, cap = StrokeCap.Round)
    )
}

fun DrawScope.drawTokitoEyes(center: Offset, radius: Float, expression: FaceExpression, color: Color) {
    val e = expression
    val w = radius * 0.242f
    val tall = radius * 0.548f * e.eyeOpen.coerceIn(0.06f, 1.2f) * (1f - 0.42f * e.squint)
    val shut = ((w - tall) / (w * 0.7f)).coerceIn(0f, 1f)
    val ew = w * (1f + 0.35f * shut)
    val h = tall.coerceAtLeast(w * 0.3f)
    val y = center.y - radius * 0.113f + e.lookY * radius * 0.08f - e.squint * radius * 0.05f
    for (side in listOf(-1f, 1f)) {
        val x = center.x + side * radius * 0.25f + e.lookX * radius * 0.13f
        drawPath(eyePath(x, y, ew, h, center.y), color)
    }
}

fun DrawScope.drawTokitoMouth(center: Offset, radius: Float, open: Float, presence: Float, color: Color) {
    if (presence <= 0.01f) return
    val o = open.coerceIn(0f, 1f)
    val w = radius * 0.30f * (1f - 0.28f * o)
    val h = radius * (0.055f + 0.2f * o)
    val cy = center.y + radius * 0.4f
    val cx = center.x + SKEW * (cy - center.y)
    drawRoundRect(
        color = color.copy(alpha = color.alpha * presence.coerceIn(0f, 1f)),
        topLeft = Offset(cx - w / 2f, cy - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(minOf(w, h) / 2f)
    )
}

private fun eyePath(cx: Float, cy: Float, w: Float, h: Float, pivotY: Float): Path {
    val upright = h >= w
    val r = minOf(w, h) / 2f
    val endA = if (upright) Offset(cx, cy - h / 2f + r) else Offset(cx + w / 2f - r, cy)
    val endB = if (upright) Offset(cx, cy + h / 2f - r) else Offset(cx - w / 2f + r, cy)
    val start = if (upright) PI.toFloat() else -PI.toFloat() / 2f
    val p = Path()
    val steps = 10
    fun add(x: Float, y: Float, first: Boolean) {
        val sx = x + SKEW * (y - pivotY)
        if (first) p.moveTo(sx, y) else p.lineTo(sx, y)
    }
    for (i in 0..steps) {
        val a = start + PI.toFloat() * i / steps
        add(endA.x + r * cos(a), endA.y + r * sin(a), i == 0)
    }
    for (i in 0..steps) {
        val a = start + PI.toFloat() + PI.toFloat() * i / steps
        add(endB.x + r * cos(a), endB.y + r * sin(a), false)
    }
    p.close()
    return p
}

/** Tokito's brand mark rendered as a standalone icon. */
@Composable
fun TokitoFace(expression: FaceExpression, colors: TokitoColors, modifier: Modifier = Modifier) {
    TokitoMark(
        modifier = modifier,
        widthFraction = 0.84f,
        onDark = colors.isDark
    )
}

/** Updated Tokito app logo tile with solid dark surface (#0B1217) and Cream + #D96B2B mark. */
@Composable
fun TokitoLogo(
    modifier: Modifier = Modifier,
    colors: TokitoColors = Tokito.colors,
    expression: FaceExpression = FaceExpression()
) {
    val shape = RoundedCornerShape(23)
    Box(
        modifier = modifier
            .clip(shape)
            .background(TokitoBrandPalette.Surface)
            .border(
                width = 0.75.dp,
                color = if (colors.isDark) Color.White.copy(alpha = 0.14f) else TokitoBrandPalette.Surface.copy(alpha = 0.20f),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        TokitoMark(
            modifier = Modifier.fillMaxSize(),
            widthFraction = 0.60f,
            onDark = true
        )
    }
}
