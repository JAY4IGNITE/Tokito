package com.teamtokito.tokito.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.TokitoBrandPalette
import com.teamtokito.tokito.ui.components.TokitoMark
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val NAME = "Tokito"
private val ExpoOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val ExitEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Brand entrance splash on solid dark Surface (#0B1217):
 *
 *  1. The terracotta accent block glides in smoothly from the right along the isometric axis;
 *  2. the cream left bracket sweeps in from the left, arriving last to lock around the orange block
 *     and complete the Tokito mark with a subtle magnetic settle;
 *  3. the "Tokito" wordmark and terracotta-flanked tagline reveal cleanly;
 *  4. a smooth depth zoom-dissolve hands off seamlessly into the application.
 */
@Composable
fun TokitoSplash(full: Boolean, onReadyForContent: () -> Unit, onFinished: () -> Unit) {
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current

    // Piece progress: 1f = off-screen origin, 0f = locked in place
    val rightTravel = remember { Animatable(if (reduce) 0f else 1f) }
    val leftTravel = remember { Animatable(if (reduce) 0f else 1f) }
    val rightAlpha = remember { Animatable(if (reduce) 1f else 0f) }
    val leftAlpha = remember { Animatable(if (reduce) 1f else 0f) }
    val lockPulse = remember { Animatable(1f) }

    val letters = remember { Animatable(if (reduce) NAME.length + 1f else 0f) }
    val tagline = remember { Animatable(if (reduce) 1f else 0f) }
    val exit = remember { Animatable(1f) }
    var skipped by remember { mutableStateOf(false) }

    // Pre-compose the app behind the solid #0B1217 surface before the glide begins
    // so the motion choreography runs without main-thread frame drops.
    suspend fun letContentBuild() {
        onReadyForContent()
        withFrameNanos { }
        withFrameNanos { }
    }

    LaunchedEffect(skipped) {
        if (skipped) {
            onReadyForContent()
            exit.animateTo(0f, Motion.fade(160))
            onFinished()
            return@LaunchedEffect
        }
        if (reduce) {
            letContentBuild()
            delay(420)
            exit.animateTo(0f, Motion.fade(200))
            onFinished()
            return@LaunchedEffect
        }

        letContentBuild()

        val rightDur = if (full) 440 else 320
        val leftDelay = if (full) 150L else 100L
        val leftDur = if (full) 480 else 360

        // 1 & 2. Orange enters from right first; white/cream enters from left last to lock the mark.
        coroutineScope {
            launch {
                launch { rightAlpha.animateTo(1f, tween(durationMillis = rightDur / 2, easing = LinearEasing)) }
                rightTravel.animateTo(0f, tween(durationMillis = rightDur, easing = ExpoOut))
            }
            launch {
                delay(leftDelay)
                launch { leftAlpha.animateTo(1f, tween(durationMillis = leftDur / 2, easing = LinearEasing)) }
                leftTravel.animateTo(0f, tween(durationMillis = leftDur, easing = ExpoOut))

                // Magnetic lock settle when left piece snaps into the right anchor
                haptics.tick()
                lockPulse.animateTo(1.032f, spring(dampingRatio = 0.85f, stiffness = 900f))
                lockPulse.animateTo(1f, Motion.snappy())
            }
            // 3. Wordmark & tagline follow as the mark completes
            launch {
                delay(if (full) 380L else 240L)
                coroutineScope {
                    launch {
                        letters.animateTo(
                            NAME.length + 1f,
                            Motion.fade(if (full) NAME.length * 70 else NAME.length * 48, easing = LinearEasing)
                        )
                    }
                    launch {
                        delay(if (full) 240L else 150L)
                        tagline.animateTo(1f, tween(durationMillis = if (full) 320 else 220, easing = ExpoOut))
                    }
                }
            }
        }

        delay(if (full) 280L else 140L)

        // 4. Smooth depth dissolve into the app
        exit.animateTo(0f, tween(durationMillis = if (full) 340 else 280, easing = ExitEase))
        onFinished()
    }

    val rightStartX = with(density) { 64.dp.toPx() }
    val rightStartY = with(density) { -24.dp.toPx() }
    val leftStartX = with(density) { -74.dp.toPx() }
    val leftStartY = with(density) { 28.dp.toPx() }

    val exitProgress = (1f - exit.value).coerceIn(0f, 1f)
    val contentScale = 1f + 0.06f * exitProgress
    val contentLiftPx = with(density) { (-10).dp.toPx() } * exitProgress

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exit.value }
            .background(TokitoBrandPalette.Surface)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { skipped = true }
            .semantics { contentDescription = "Tokito. Tap to skip" },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = contentScale
                scaleY = contentScale
                translationY = contentLiftPx
            }
        ) {
            TokitoMark(
                widthFraction = 0.80f,
                onDark = true,
                leftOffset = Offset(leftTravel.value * leftStartX, leftTravel.value * leftStartY),
                rightOffset = Offset(rightTravel.value * rightStartX, rightTravel.value * rightStartY),
                leftScale = 1f - 0.12f * leftTravel.value,
                rightScale = 1f - 0.12f * rightTravel.value,
                leftAlpha = leftAlpha.value,
                rightAlpha = rightAlpha.value,
                modifier = Modifier
                    .size(128.dp)
                    .graphicsLayer {
                        scaleX = lockPulse.value
                        scaleY = lockPulse.value
                    }
            )
            Spacer(Modifier.height(26.dp))
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.clearAndSetSemantics { }
            ) {
                NAME.forEachIndexed { i, ch ->
                    val p = (letters.value - i).coerceIn(0f, 1f)
                    Text(
                        ch.toString(),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp, letterSpacing = (-1).sp),
                        color = TokitoBrandPalette.Cream,
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = p
                                translationY = (1f - p) * 12.dp.toPx()
                            }
                            .then(if (p < 1f) Modifier.blur((8f * (1f - p)).dp) else Modifier)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = tagline.value
                    translationY = (1f - tagline.value) * 8.dp.toPx()
                }
            ) {
                Box(
                    modifier = Modifier
                        .width((18f * tagline.value).dp)
                        .height(1.5.dp)
                        .background(TokitoBrandPalette.Accent, RoundedCornerShape(1.dp))
                )
                Text(
                    "Your deadlines, caught.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TokitoBrandPalette.Cream.copy(alpha = 0.76f)
                )
                Box(
                    modifier = Modifier
                        .width((18f * tagline.value).dp)
                        .height(1.5.dp)
                        .background(TokitoBrandPalette.Accent, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}
