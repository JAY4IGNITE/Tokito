package com.teamtokito.tokito.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/*
 * Tokito alive:
 * An intelligent, organic mascot presence endowed with lifelike biological motion:
 *  - Dynamic curious gaze with micro-saccades (subtle subconscious eye focus movements);
 *  - Attentive head tilts tracking ocular orientation (cocking the head curiously);
 *  - Organic asymmetric breathing with squash & stretch volume conservation;
 *  - Multi-phase blinking rhythms (single, rapid double-blinks, and soft half-winks);
 *  - Buoyant vertical floating with dual-harmonic drift;
 *  - Reactive gaze responding to content scrolling (following the user's active viewport).
 */

private val TokitoEpoch = System.nanoTime()
private const val TAU = (2.0 * PI).toFloat()

/** Seconds on the shared clock, advancing every frame while [running]. */
@Composable
fun rememberTokitoClock(running: Boolean = true): FloatState {
    val clock = remember { mutableFloatStateOf(tokitoNow()) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (isActive) withFrameNanos { clock.floatValue = tokitoNow() }
    }
    return clock
}

private fun tokitoNow(): Float = (System.nanoTime() - TokitoEpoch) / 1_000_000_000f

/** Gaze focal targets: inquisitive look-arounds, attentive focus, corner checks. */
private val Glances = listOf(
    Offset(0f, 0f),           // Center neutral
    Offset(0.55f, -0.25f),    // Curious upper right
    Offset(0.05f, -0.1f),     // Attentive center-up
    Offset(-0.52f, 0.18f),    // Side lower left
    Offset(0f, 0f),           // Center rest
    Offset(0.32f, 0.35f),     // Downward glance
    Offset(-0.42f, -0.28f),   // Inquisitive upper left
    Offset(0.62f, 0.12f),     // Looking right
    Offset(0f, -0.2f)         // Looking straight up
)

private fun hump(p: Float, start: Float, length: Float): Float =
    if (p < start || p > start + length) 0f else sin((p - start) / length * PI.toFloat())

/**
 * How an idle Tokito's eyes look at time [t].
 * Includes micro-saccades, organic blinks, and curious focus.
 */
fun idleExpression(t: Float, lift: Float = 0f): FaceExpression {
    // 1. Organic multi-phase blinking
    val blinkCycle = 4.2f
    val n = floor(t / blinkCycle).toInt()
    val p = t - n * blinkCycle
    val isDoubleBlink = (n % 3 == 1)
    val isHalfBlink = (n % 5 == 3)
    val blinkProgress = when {
        isDoubleBlink -> max(hump(p, 0f, 0.14f), hump(p, 0.22f, 0.14f))
        isHalfBlink -> hump(p, 0f, 0.12f) * 0.55f
        else -> hump(p, 0f, 0.15f)
    }

    // 2. Saccadic eye movements with smooth deceleration
    val glanceCycle = 3.2f
    val g = floor(t / glanceCycle).toInt()
    val move = smoothStep(0f, 0.24f, t - g * glanceCycle)
    val from = Glances[Math.floorMod(g - 1, Glances.size)]
    val to = Glances[Math.floorMod(g, Glances.size)]

    val targetLookX = from.x + (to.x - from.x) * move
    val targetLookY = from.y + (to.y - from.y) * move - lift * 0.35f

    // 3. Subconscious micro-saccades (tremor of living ocular muscles)
    val microX = sin(t * 11.3f) * 0.02f
    val microY = cos(t * 8.7f) * 0.018f

    // 4. Cheerful smile every 12 seconds with gentle cheek lift
    val smile = hump(t % 12f, 8.5f, 1.8f)

    // 5. Slight wide-eyed curiosity when looking around
    val curiosity = (abs(targetLookX) * 0.08f + if (targetLookY < -0.1f) 0.1f else 0f)

    return FaceExpression(
        eyeOpen = ((1f + curiosity) - 0.94f * blinkProgress).coerceIn(0.06f, 1.25f),
        lookX = (targetLookX + microX).coerceIn(-1f, 1f),
        lookY = (targetLookY + microY).coerceIn(-1f, 1f),
        squint = 0.92f * smile
    )
}

/** Vertical organic float with dual harmonics so it never looks repetitive. */
fun idleBob(t: Float): Float =
    sin(t * TAU / 4.6f) * 0.052f + sin(t * TAU / 7.8f) * 0.022f

/** Side-to-side gentle drift. */
fun idleSway(t: Float): Float =
    sin(t * TAU / 9.4f) * 0.075f + cos(t * TAU / 14.2f) * 0.035f

/** Attentive head-tilt: tilts inquisitively with gaze direction. */
fun idleTilt(t: Float, lookX: Float = 0f): Float {
    val naturalSway = sin(t * TAU / 6.8f) * 2.8f
    val gazeTilt = lookX * 5.5f
    return naturalSway + gazeTilt
}

/**
 * Organic respiration cycle with squash & stretch (volume conservation).
 * Returns Pair(scaleX, scaleY).
 */
fun idleBreathScale(t: Float): Pair<Float, Float> {
    // Asymmetric breathing: 40% inhale, 60% exhale
    val breathPhase = (t % 3.8f) / 3.8f
    val breathIntensity = if (breathPhase < 0.4f) {
        sin(breathPhase / 0.4f * PI.toFloat() * 0.5f)
    } else {
        cos((breathPhase - 0.4f) / 0.6f * PI.toFloat() * 0.5f)
    }
    val verticalExpansion = 0.032f * breathIntensity
    val horizontalContraction = 0.016f * breathIntensity
    return Pair(1f - horizontalContraction, 1f + verticalExpansion)
}

/**
 * Tokito as an ambient, living cyber sentinel behind the content.
 * Reacts to scroll position ([lift]), breathes naturally, glances curiously,
 * and maintains continuous life.
 */
@Composable
fun TokitoAmbient(modifier: Modifier = Modifier, lift: () -> Float = { 0f }) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val clock = rememberTokitoClock(running = !reduce)
    val opacity = if (colors.isDark) 0.16f else 0.24f

    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val diameter = minOf(maxWidth * 0.65f, maxHeight * 0.36f)
        val l = lift().coerceIn(0f, 1f)

        Canvas(
            Modifier
                .align(BiasAlignment(0f, 0.38f))
                .size(diameter)
                .graphicsLayer {
                    val t = clock.floatValue
                    val r = size.minDimension / 2f
                    val (breathX, breathY) = idleBreathScale(t)
                    val expr = idleExpression(t, l)

                    translationX = idleSway(t) * r
                    translationY = idleBob(t) * r - l * r * 0.32f
                    rotationZ = idleTilt(t, expr.lookX)
                    scaleX = if (reduce) 1f else breathX
                    scaleY = if (reduce) 1f else breathY
                    alpha = opacity
                    compositingStrategy = CompositingStrategy.Offscreen
                }
        ) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val expr = idleExpression(clock.floatValue, l)
            drawTokitoBody(c, r, colors)
            drawTokitoEyes(c, r, expr, colors.onAccent)
        }
    }
}

/**
 * A full-strength living face for hero spots (sign-in, unlock, voice).
 * Idle life runs underneath; overrides blend in on springs.
 */
@Composable
fun LiveTokitoFace(
    modifier: Modifier = Modifier,
    look: Offset? = null,
    eyesShut: Boolean = false,
    happy: Boolean = false
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val clock = rememberTokitoClock(running = !reduce)
    val lookWeight by animateFloatAsState(if (look != null) 1f else 0f, Motion.standard(), label = "lookWeight")
    val lookX by animateFloatAsState(look?.x ?: 0f, Motion.standard(), label = "lookX")
    val lookY by animateFloatAsState(look?.y ?: 0f, Motion.standard(), label = "lookY")
    val shut by animateFloatAsState(if (eyesShut) 1f else 0f, Motion.snappy(), label = "shut")
    val smile by animateFloatAsState(if (happy) 1f else 0f, Motion.standard(), label = "smile")

    Canvas(
        modifier.graphicsLayer {
            val t = clock.floatValue
            val r = size.minDimension / 2f
            val (breathX, breathY) = idleBreathScale(t)
            val baseExpr = idleExpression(t)
            val currentLookX = baseExpr.lookX + (lookX - baseExpr.lookX) * lookWeight

            translationY = idleBob(t) * r * 0.75f
            rotationZ = idleTilt(t, currentLookX) * 0.7f
            scaleX = if (reduce) 1f else breathX
            scaleY = if (reduce) 1f else breathY
        }
    ) {
        val r = size.minDimension / 2f * 0.94f
        val c = Offset(size.width / 2f, size.height / 2f)
        val idle = idleExpression(clock.floatValue)
        drawTokitoBody(c, r, colors)
        drawTokitoEyes(
            c, r,
            FaceExpression(
                eyeOpen = idle.eyeOpen * (1f - 0.94f * shut),
                lookX = idle.lookX + (lookX - idle.lookX) * lookWeight,
                lookY = idle.lookY + (lookY - idle.lookY) * lookWeight,
                squint = maxOf(idle.squint * (1f - lookWeight), smile)
            ),
            colors.onAccent
        )
    }
}
