package com.teamtokito.tokito.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Paint as NativePaint
import android.graphics.Path as NativePath
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal object VoicePalette {
    val BluePrimary = Color(0xFF1A46C4)
    val BlueBright = Color(0xFF2563EB)
    val CyanGlow = Color(0xFF3478F6)
    val CyanAccent = Color(0xFF5C94FF)
    val Indigo = Color(0xFF3E38B8)
    val Violet = Color(0xFF5B35C9)
    val Iris = Color(0xFF0B1E5B)
}

private class PerimeterGeometry(
    val width: Float,
    val height: Float,
    val cornerRadius: Float,
    val count: Int,
    val xs: FloatArray,
    val ys: FloatArray,
    val nxs: FloatArray,
    val nys: FloatArray,
    val normArcs: FloatArray,
    val tapers: FloatArray,
    val bottomBells: FloatArray
)

private fun buildPerimeterGeometry(w: Float, h: Float, cornerRadiusPx: Float): PerimeterGeometry {
    val startY = h * 0.24f
    val endSideY = h - cornerRadiusPx
    val segStep = 10f
    val arcSteps = 16

    val leftLen = (endSideY - startY).coerceAtLeast(1f)
    val leftCount = (leftLen / segStep).roundToInt().coerceAtLeast(6)
    val bottomLen = (w - 2f * cornerRadiusPx).coerceAtLeast(1f)
    val bottomCount = (bottomLen / segStep).roundToInt().coerceAtLeast(6)

    val maxCount = (leftCount + 1) + arcSteps + (bottomCount - 1).coerceAtLeast(0) + (arcSteps + 1) + leftCount
    val xs = FloatArray(maxCount)
    val ys = FloatArray(maxCount)
    val nxs = FloatArray(maxCount)
    val nys = FloatArray(maxCount)
    val arcs = FloatArray(maxCount)
    var idx = 0
    var arc = 0f

    fun push(x: Float, y: Float, nx: Float, ny: Float, a: Float) {
        if (idx < maxCount) {
            xs[idx] = x
            ys[idx] = y
            nxs[idx] = nx
            nys[idx] = ny
            arcs[idx] = a
            idx++
        }
    }

    // 1. Left edge descending
    for (i in 0..leftCount) {
        val frac = i / leftCount.toFloat()
        push(0f, startY + frac * leftLen, 1f, 0f, arc)
        if (i < leftCount) arc += leftLen / leftCount
    }

    // 2. Bottom-left rounded corner arc (PI -> PI/2)
    val cornerArcLen = (0.5f * PI.toFloat()) * cornerRadiusPx
    for (i in 1..arcSteps) {
        val theta = PI.toFloat() - (i / arcSteps.toFloat()) * (0.5f * PI.toFloat())
        val cosT = cos(theta)
        val sinT = sin(theta)
        arc += cornerArcLen / arcSteps
        push(cornerRadiusPx + cornerRadiusPx * cosT, (h - cornerRadiusPx) + cornerRadiusPx * sinT, -cosT, -sinT, arc)
    }

    // 3. Bottom edge left -> right
    for (i in 1 until bottomCount) {
        val frac = i / bottomCount.toFloat()
        arc += bottomLen / bottomCount
        push(cornerRadiusPx + frac * bottomLen, h, 0f, -1f, arc)
    }
    arc += bottomLen / bottomCount

    // 4. Bottom-right rounded corner arc (PI/2 -> 0)
    for (i in 0..arcSteps) {
        val theta = (0.5f * PI.toFloat()) - (i / arcSteps.toFloat()) * (0.5f * PI.toFloat())
        val cosT = cos(theta)
        val sinT = sin(theta)
        if (i > 0) arc += cornerArcLen / arcSteps
        push((w - cornerRadiusPx) + cornerRadiusPx * cosT, (h - cornerRadiusPx) + cornerRadiusPx * sinT, -cosT, -sinT, arc)
    }

    // 5. Right edge ascending
    for (i in 1..leftCount) {
        val frac = i / leftCount.toFloat()
        arc += leftLen / leftCount
        push(w, endSideY - frac * leftLen, -1f, 0f, arc)
    }

    val totalArc = arc.coerceAtLeast(1f)
    val normArcs = FloatArray(idx)
    val tapers = FloatArray(idx)
    val bottomBells = FloatArray(idx)
    val ySpan = (h - startY).coerceAtLeast(1f)
    for (i in 0 until idx) {
        val u = arcs[i] / totalArc
        normArcs[i] = u
        val yNorm = ((ys[i] - startY) / ySpan).coerceIn(0f, 1f)
        val s = yNorm * yNorm * (3f - 2f * yNorm)
        tapers[i] = s * s
        val d = (u - 0.5f) / 0.25f
        bottomBells[i] = exp(-d * d)
    }

    return PerimeterGeometry(
        width = w,
        height = h,
        cornerRadius = cornerRadiusPx,
        count = idx,
        xs = xs,
        ys = ys,
        nxs = nxs,
        nys = nys,
        normArcs = normArcs,
        tapers = tapers,
        bottomBells = bottomBells
    )
}

private class EnvelopeHolder {
    var value: Float = 0f
}

private class WaveCanvasCache {
    var geom: PerimeterGeometry? = null
    var ambientShader: SweepGradient? = null
    var primaryShader: SweepGradient? = null
    var lumaShader: SweepGradient? = null
    var flareShader: RadialGradient? = null
    var flareW: Float = -1f
    var flareH: Float = -1f
    var lastOuterBlur: Float = -1f
    var lastMidBlur: Float = -1f
    var lastInnerBlur: Float = -1f
    var lastClock: Float = 0f
    var shaderAngleA: Float = 0f
    var shaderAngleB: Float = 0f
    var shaderAngleC: Float = 25f
    var wavePhase: Float = 0f
    var rimPhase: Float = 0f
}

/**
 * Subtle luminous ring pulse inside the active mic button so voice feedback feels cohesive
 * with the outer perimeter waves.
 */
@Composable
internal fun MicOrbAuraRing(
    active: Boolean,
    level: Float,
    modifier: Modifier = Modifier
) {
    val reduce = rememberReducedMotion()
    val clock = rememberTokitoClock(running = active && !reduce)
    val envelope = remember { EnvelopeHolder() }

    Canvas(modifier = modifier) {
        val target = level.coerceIn(0f, 1f)
        envelope.value += (target - envelope.value) * if (target > envelope.value) 0.36f else 0.10f
        val env = envelope.value
        val t = if (reduce) 0f else clock.floatValue
        val pulse = 0.5f + 0.5f * sin(t * 4.2f)
        val strokePx = (1.1f + 0.9f * env + 0.35f * pulse).dp.toPx()
        val inset = strokePx * 0.8f
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(
                    VoicePalette.CyanGlow.copy(alpha = 0.78f + 0.18f * env),
                    VoicePalette.BlueBright.copy(alpha = 0.65f + 0.25f * pulse),
                    VoicePalette.Iris.copy(alpha = 0.72f),
                    VoicePalette.CyanGlow.copy(alpha = 0.78f + 0.18f * env)
                )
            ),
            radius = (size.minDimension / 2f) - inset,
            style = Stroke(width = strokePx)
        )
    }
}

/**
 * Seamless 3-layer rounded-corner chromatic liquid wave aura (left edge -> bottom-left corner arc ->
 * bottom edge -> bottom-right corner arc -> right edge).
 * Precomputes perimeter geometry & shaders for zero-allocation 60/120fps motion, gentle ambient
 * breathing & rotating sweep gradients (independent of speech/text), and seamless top alpha fade.
 */
@Composable
internal fun GeminiWavyEdgeCanvas(
    state: VoiceAssistantState,
    modifier: Modifier = Modifier
) {
    val reduce = rememberReducedMotion()
    val stateIntensity by animateFloatAsState(
        targetValue = when (state) {
            VoiceAssistantState.LISTENING -> 0.88f
            VoiceAssistantState.SPEAKING -> 0.92f
            VoiceAssistantState.THINKING -> 0.82f
            else -> 0.45f
        },
        animationSpec = Motion.standard(),
        label = "edgeWaveIntensity"
    )

    val ambientPaint = remember { NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply { style = NativePaint.Style.FILL } }
    val primaryPaint = remember { NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply { style = NativePaint.Style.FILL } }
    val lumaPaint = remember { NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply { style = NativePaint.Style.FILL } }
    val flarePaint = remember { NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply { style = NativePaint.Style.FILL } }
    val ambientPath = remember { NativePath() }
    val primaryPath = remember { NativePath() }
    val lumaPath = remember { NativePath() }
    val shaderMatrixA = remember { Matrix() }
    val shaderMatrixB = remember { Matrix() }
    val shaderMatrixC = remember { Matrix() }
    val flareMatrix = remember { Matrix() }
    val cache = remember { WaveCanvasCache() }

    val clock = rememberTokitoClock(running = !reduce)

    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val t = if (reduce) 0f else clock.floatValue
        val dt = if (reduce) 0f else (t - cache.lastClock).coerceIn(0f, 0.05f)
        cache.lastClock = t

        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Gentle autonomous ambient tide — completely decoupled from speech RMS or spoken words
        val breath = if (reduce) 0.5f else 0.5f + 0.5f * sin(t * 0.90f)
        val energy = ((0.22f + 0.14f * breath) * stateIntensity).coerceIn(0f, 1f)

        cache.wavePhase += dt * 0.92f
        cache.rimPhase += dt * 0.82f
        cache.shaderAngleA += dt * 13f
        cache.shaderAngleB -= dt * 18f
        cache.shaderAngleC += dt * 24f
        val wt = cache.wavePhase

        val cornerRadiusPx = 42.dp.toPx().coerceAtMost(w * 0.22f)
        val geom = cache.geom?.takeIf {
            it.width == w && it.height == h && it.cornerRadius == cornerRadiusPx
        } ?: buildPerimeterGeometry(w, h, cornerRadiusPx).also { g ->
            cache.geom = g
            val cx = w * 0.5f
            val cy = h * 0.46f
            cache.ambientShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    VoicePalette.Iris.copy(alpha = 0.82f).toArgb(),
                    VoicePalette.BluePrimary.copy(alpha = 0.90f).toArgb(),
                    VoicePalette.BlueBright.copy(alpha = 0.94f).toArgb(),
                    VoicePalette.Indigo.copy(alpha = 0.90f).toArgb(),
                    VoicePalette.Violet.copy(alpha = 0.86f).toArgb(),
                    VoicePalette.Iris.copy(alpha = 0.82f).toArgb()
                ),
                floatArrayOf(0f, 0.22f, 0.45f, 0.68f, 0.86f, 1f)
            )
            cache.primaryShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    VoicePalette.BluePrimary.copy(alpha = 0.94f).toArgb(),
                    VoicePalette.BlueBright.copy(alpha = 0.98f).toArgb(),
                    VoicePalette.CyanGlow.copy(alpha = 0.98f).toArgb(),
                    VoicePalette.Indigo.copy(alpha = 0.96f).toArgb(),
                    VoicePalette.Violet.copy(alpha = 0.94f).toArgb(),
                    VoicePalette.BluePrimary.copy(alpha = 0.94f).toArgb()
                ),
                floatArrayOf(0f, 0.20f, 0.44f, 0.66f, 0.84f, 1f)
            )
            cache.lumaShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    VoicePalette.BlueBright.copy(alpha = 0.94f).toArgb(),
                    VoicePalette.CyanAccent.copy(alpha = 0.98f).toArgb(),
                    VoicePalette.Indigo.copy(alpha = 0.94f).toArgb(),
                    VoicePalette.Violet.copy(alpha = 0.92f).toArgb(),
                    VoicePalette.BlueBright.copy(alpha = 0.94f).toArgb()
                ),
                floatArrayOf(0f, 0.25f, 0.52f, 0.78f, 1f)
            )
        }

        if (cache.flareW != w || cache.flareH != h || cache.flareShader == null) {
            cache.flareW = w
            cache.flareH = h
            cache.flareShader = RadialGradient(
                w * 0.5f,
                h,
                (w * 0.68f).coerceAtLeast(1f),
                intArrayOf(
                    VoicePalette.CyanAccent.copy(alpha = 0.85f).toArgb(),
                    VoicePalette.BlueBright.copy(alpha = 0.62f).toArgb(),
                    VoicePalette.Indigo.copy(alpha = 0.34f).toArgb(),
                    Color.Transparent.toArgb()
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val cx = w * 0.5f
        val cy = h * 0.46f
        shaderMatrixA.setRotate(cache.shaderAngleA, cx, cy)
        shaderMatrixB.setRotate(cache.shaderAngleB, cx, cy)
        shaderMatrixC.setRotate(cache.shaderAngleC, cx, cy)
        cache.ambientShader?.setLocalMatrix(shaderMatrixA)
        cache.primaryShader?.setLocalMatrix(shaderMatrixB)
        cache.lumaShader?.setLocalMatrix(shaderMatrixC)
        ambientPaint.shader = cache.ambientShader
        primaryPaint.shader = cache.primaryShader
        lumaPaint.shader = cache.lumaShader

        val flareScaleX = 0.80f + 0.14f * breath
        val flareScaleY = 0.42f + 0.10f * breath
        val flareCenterShift = sin(cache.rimPhase * 0.65f) * w * 0.06f
        flareMatrix.reset()
        flareMatrix.setScale(flareScaleX, flareScaleY, w * 0.5f, h)
        flareMatrix.postTranslate(flareCenterShift, 0f)
        cache.flareShader?.setLocalMatrix(flareMatrix)
        flarePaint.shader = cache.flareShader
        flarePaint.alpha = ((0.24f + 0.12f * breath) * stateIntensity * 255f).roundToInt().coerceIn(0, 255)

        val edgeAlpha = (0.50f + 0.22f * energy).coerceIn(0.34f, 0.78f)
        ambientPaint.alpha = (edgeAlpha * 0.72f * 255f).roundToInt().coerceIn(0, 255)
        primaryPaint.alpha = (edgeAlpha * 0.86f * 255f).roundToInt().coerceIn(0, 255)
        lumaPaint.alpha = (edgeAlpha * (0.58f + 0.14f * breath) * 255f).roundToInt().coerceIn(0, 255)

        val outerBlurPx = 36.dp.toPx()
        val midBlurPx = 18.dp.toPx()
        val innerBlurPx = 6.dp.toPx()
        if (cache.lastOuterBlur != outerBlurPx) {
            ambientPaint.maskFilter = BlurMaskFilter(outerBlurPx, BlurMaskFilter.Blur.NORMAL)
            cache.lastOuterBlur = outerBlurPx
        }
        if (cache.lastMidBlur != midBlurPx) {
            primaryPaint.maskFilter = BlurMaskFilter(midBlurPx, BlurMaskFilter.Blur.NORMAL)
            cache.lastMidBlur = midBlurPx
        }
        if (cache.lastInnerBlur != innerBlurPx) {
            lumaPaint.maskFilter = BlurMaskFilter(innerBlurPx, BlurMaskFilter.Blur.NORMAL)
            cache.lastInnerBlur = innerBlurPx
        }

        val twoPi = 2f * PI.toFloat()
        fun fillWaveRibbon(
            out: NativePath,
            baseThicknessPx: Float,
            amp1Px: Float,
            freq1: Float,
            speed1: Float,
            amp2Px: Float,
            freq2: Float,
            speed2: Float,
            amp3Px: Float,
            freq3: Float,
            speed3: Float,
            bottomSwellPx: Float,
            phase: Float
        ) {
            out.rewind()
            val n = geom.count
            if (n < 3) return
            val xs = geom.xs
            val ys = geom.ys
            out.moveTo(xs[0], ys[0])
            for (i in 1 until n) out.lineTo(xs[i], ys[i])
            var prevIx = 0f
            var prevIy = 0f
            var startedInner = false
            val nxs = geom.nxs
            val nys = geom.nys
            val arcs = geom.normArcs
            val tapers = geom.tapers
            val bells = geom.bottomBells
            for (i in (n - 1) downTo 0) {
                val u = arcs[i]
                val bell = bells[i]
                val wave =
                    sin(u * twoPi * freq1 - wt * speed1 + phase) * amp1Px +
                        cos(u * twoPi * freq2 + wt * speed2 - phase * 0.7f) * amp2Px +
                        sin(u * twoPi * freq3 - wt * speed3 + phase * 1.3f) * amp3Px * (0.45f + 0.9f * bell)
                val depth = ((baseThicknessPx + bottomSwellPx * bell + wave) * tapers[i]).coerceAtLeast(0f)
                val ix = xs[i] + nxs[i] * depth
                val iy = ys[i] + nys[i] * depth
                if (!startedInner) {
                    out.lineTo(ix, iy)
                    prevIx = ix
                    prevIy = iy
                    startedInner = true
                } else {
                    out.quadTo(prevIx, prevIy, (prevIx + ix) * 0.5f, (prevIy + iy) * 0.5f)
                    prevIx = ix
                    prevIy = iy
                }
            }
            out.lineTo(prevIx, prevIy)
            out.close()
        }

        fillWaveRibbon(
            out = ambientPath,
            baseThicknessPx = (28f + 12f * energy) * density,
            amp1Px = (3.0f + 2.5f * breath) * density,
            freq1 = 1.5f,
            speed1 = 0.95f,
            amp2Px = (1.8f + 1.5f * breath) * density,
            freq2 = 2.6f,
            speed2 = -1.25f,
            amp3Px = 0f,
            freq3 = 1f,
            speed3 = 0f,
            bottomSwellPx = (12f + 6f * breath) * density,
            phase = 0.2f
        )

        fillWaveRibbon(
            out = primaryPath,
            baseThicknessPx = (13f + 6f * energy) * density,
            amp1Px = (2.2f + 1.8f * breath) * density,
            freq1 = 1.8f,
            speed1 = 1.15f,
            amp2Px = (1.4f + 1.2f * breath) * density,
            freq2 = 3.1f,
            speed2 = -1.55f,
            amp3Px = 0.9f * density,
            freq3 = 4.4f,
            speed3 = 1.8f,
            bottomSwellPx = (7f + 4f * breath) * density,
            phase = 1.5f
        )

        fillWaveRibbon(
            out = lumaPath,
            baseThicknessPx = (4.5f + 2.5f * energy) * density,
            amp1Px = (1.1f + 1.0f * breath) * density,
            freq1 = 2.0f,
            speed1 = -1.35f,
            amp2Px = (0.7f + 0.7f * breath) * density,
            freq2 = 3.6f,
            speed2 = 1.65f,
            amp3Px = 0.5f * density,
            freq3 = 4.8f,
            speed3 = -1.95f,
            bottomSwellPx = (3.5f + 2.5f * breath) * density,
            phase = 3.1f
        )

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            nc.drawPath(ambientPath, ambientPaint)
            nc.drawRect(0f, h * 0.56f, w, h, flarePaint)
            nc.drawPath(primaryPath, primaryPaint)
            nc.drawPath(lumaPath, lumaPaint)
        }

        val shift = sin(cache.rimPhase) * 0.14f
        val peakHighlight = VoicePalette.CyanAccent.copy(alpha = (edgeAlpha * (0.64f + 0.16f * breath)).coerceIn(0f, 1f))
        val rimBrush = Brush.horizontalGradient(
            0.00f to VoicePalette.Violet.copy(alpha = edgeAlpha * 0.50f),
            (0.28f + shift).coerceIn(0.06f, 0.85f) to VoicePalette.BlueBright.copy(alpha = edgeAlpha * 0.72f),
            (0.52f - shift * 0.6f).coerceIn(0.15f, 0.88f) to peakHighlight,
            (0.76f - shift).coerceIn(0.20f, 0.94f) to VoicePalette.CyanGlow.copy(alpha = edgeAlpha * 0.76f),
            1.00f to VoicePalette.Indigo.copy(alpha = edgeAlpha * 0.52f)
        )
        drawRoundRect(
            brush = rimBrush,
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
            style = Stroke(width = (1.3f + 0.35f * breath).dp.toPx())
        )

        drawRect(
            brush = Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.24f to Color.Transparent,
                0.56f to Color.White,
                1.00f to Color.White
            ),
            blendMode = BlendMode.DstIn
        )
    }
}

/** Gemini Live 4-bar equalizer glyph on the right side of the bottom pill. */
@Composable
internal fun GeminiLiveBarsGlyph(
    state: VoiceAssistantState,
    level: Float,
    activeTint: Color,
    modifier: Modifier = Modifier
) {
    val reduce = rememberReducedMotion()
    val listening = state == VoiceAssistantState.LISTENING
    val speaking = state == VoiceAssistantState.SPEAKING
    val thinking = state == VoiceAssistantState.THINKING

    val envelope = remember { EnvelopeHolder() }
    val clock = rememberTokitoClock(running = !reduce && (listening || speaking || thinking))

    Canvas(modifier = modifier) {
        val target = if (listening) level.coerceIn(0f, 1f) else 0f
        envelope.value += (target - envelope.value) * if (target > envelope.value) 0.36f else 0.10f
        val env = envelope.value
        val t = if (reduce) 0f else clock.floatValue
        val barWidth = 2.3.dp.toPx()
        val gap = 2.5.dp.toPx()
        val totalWidth = 4 * barWidth + 3 * gap
        val startX = (size.width - totalWidth) / 2f
        val centerY = size.height / 2f
        val baseFractions = floatArrayOf(0.42f, 0.84f, 0.66f, 0.44f)
        val centerWeights = floatArrayOf(0.75f, 1.0f, 0.95f, 0.75f)

        val brush = if (listening || speaking) {
            Brush.horizontalGradient(listOf(VoicePalette.CyanAccent, VoicePalette.BlueBright, VoicePalette.Violet))
        } else {
            SolidColor(activeTint)
        }

        for (i in 0 until 4) {
            val animMod = when {
                reduce -> 0f
                listening -> (0.20f * sin(t * 7.5f + i * 1.15f) + 0.48f * env) * centerWeights[i]
                speaking -> (0.30f * sin(t * 9.8f + i * 1.25f) + 0.08f * cos(t * 5.1f - i)) * centerWeights[i]
                thinking -> 0.22f * sin(t * 4.4f + i * 0.95f) * centerWeights[i]
                else -> 0f
            }
            val barH = (size.height * (baseFractions[i] + animMod)).coerceIn(4.dp.toPx(), size.height * 0.94f)
            val x = startX + i * (barWidth + gap)
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
