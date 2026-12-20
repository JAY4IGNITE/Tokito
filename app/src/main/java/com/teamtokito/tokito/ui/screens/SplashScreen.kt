package com.teamtokito.tokito.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.ui.components.TokitoBrandPalette
import com.teamtokito.tokito.ui.components.TokitoMark
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import com.teamtokito.tokito.ui.components.smoothStep
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private const val NAME = "Tokito"
private val FluidExitEase = CubicBezierEasing(0.40f, 0.00f, 0.20f, 1.00f)

/**
 * Brand entrance splash on solid dark Surface (#0B1217):
 *
 *  1. The terracotta accent block glides smoothly from the right along the 2:1 isometric axis;
 *  2. the cream left bracket sweeps in from the left, arriving last to wrap around the orange block
 *     and complete the mark on a continuous critically-damped spring curve;
 *  3. the "Tokito" wordmark glides cleanly into view beneath the mark using pure GPU transforms;
 *  4. a two-stage S-curve cross-dissolve lifts the lockup away before smoothly revealing the app.
 */
@Composable
fun TokitoSplash(full: Boolean, onReadyForContent: () -> Unit, onFinished: () -> Unit) {
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current

    // Piece progress: 1f = entry origin, 0f = locked in place
    val rightTravel = remember { Animatable(if (reduce) 0f else 1f) }
    val leftTravel = remember { Animatable(if (reduce) 0f else 1f) }
    val rightAlpha = remember { Animatable(if (reduce) 1f else 0f) }
    val leftAlpha = remember { Animatable(if (reduce) 1f else 0f) }

    // Continuous 0f -> NAME.length + 1f progress for smooth per-letter rise
    val letters = remember { Animatable(if (reduce) NAME.length + 1f else 0f) }
    // 0f = fully visible, 1f = completely exited
    val exitProgress = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }

    // Warm the underlying Compose hierarchy & shaders on solid #0B1217 before frame 1 of motion.
    suspend fun letContentBuild() {
        onReadyForContent()
        repeat(3) { withFrameNanos { } }
    }

    LaunchedEffect(skipped) {
        if (skipped) {
            onReadyForContent()
            exitProgress.animateTo(1f, tween(durationMillis = 180, easing = FluidExitEase))
            onFinished()
            return@LaunchedEffect
        }
        if (reduce) {
            letContentBuild()
            delay(400)
            exitProgress.animateTo(1f, tween(durationMillis = 200, easing = FluidExitEase))
            onFinished()
            return@LaunchedEffect
        }

        letContentBuild()

        val glideSpring = spring<Float>(
            dampingRatio = 0.90f,
            stiffness = if (full) 210f else 290f
        )
        val lockSpring = spring<Float>(
            dampingRatio = 0.88f,
            stiffness = if (full) 195f else 270f
        )

        coroutineScope {
            // 1. Orange enters smoothly from the right
            launch {
                launch {
                    rightAlpha.animateTo(
                        1f,
                        tween(durationMillis = if (full) 260 else 200, easing = FastOutSlowInEasing)
                    )
                }
                rightTravel.animateTo(0f, glideSpring)
            }
            // 2. Cream bracket arrives from the left last and locks into place
            launch {
                delay(if (full) 140L else 95L)
                launch {
                    leftAlpha.animateTo(
                        1f,
                        tween(durationMillis = if (full) 280 else 210, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    delay(if (full) 240L else 170L)
                    haptics.tick()
                }
                leftTravel.animateTo(0f, lockSpring)
            }
            // 3. Wordmark glides up cleanly as the mark settles
            launch {
                delay(if (full) 320L else 210L)
                letters.animateTo(
                    NAME.length + 1f,
                    tween(durationMillis = if (full) 440 else 320, easing = FastOutSlowInEasing)
                )
            }
        }

        delay(if (full) 220L else 130L)

        // 4. Silky S-curve dissolve into the app
        exitProgress.animateTo(1f, tween(durationMillis = if (full) 400 else 320, easing = FluidExitEase))
        onFinished()
    }

    val rightStartX = with(density) { 48.dp.toPx() }
    val rightStartY = with(density) { -24.dp.toPx() }
    val leftStartX = with(density) { -56.dp.toPx() }
    val leftStartY = with(density) { 28.dp.toPx() }

    val ex = exitProgress.value.coerceIn(0f, 1f)
    // Lockup fades and lifts gently slightly ahead of the background veil for a seamless hand-off
    val contentAlpha = 1f - smoothStep(0f, 0.72f, ex)
    val backdropAlpha = 1f - smoothStep(0.14f, 1f, ex)
    val contentScale = 1f + 0.045f * ex
    val contentLiftPx = with(density) { (-8).dp.toPx() } * ex

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = backdropAlpha }
            .background(TokitoBrandPalette.Surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { skipped = true }
            .semantics { contentDescription = "Tokito. Tap to skip" },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset(y = (-14).dp)
                .graphicsLayer {
                    alpha = contentAlpha
                    scaleX = contentScale
                    scaleY = contentScale
                    translationY = contentLiftPx
                }
        ) {
            TokitoMark(
                widthFraction = 0.72f,
                onDark = true,
                leftOffset = Offset(leftTravel.value * leftStartX, leftTravel.value * leftStartY),
                rightOffset = Offset(rightTravel.value * rightStartX, rightTravel.value * rightStartY),
                leftScale = 1f - 0.10f * leftTravel.value,
                rightScale = 1f - 0.10f * rightTravel.value,
                leftAlpha = leftAlpha.value,
                rightAlpha = rightAlpha.value,
                modifier = Modifier.size(88.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.clearAndSetSemantics { }
            ) {
                NAME.forEachIndexed { i, ch ->
                    val raw = (letters.value - i).coerceIn(0f, 1f)
                    val p = FastOutSlowInEasing.transform(raw)
                    Text(
                        ch.toString(),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp, letterSpacing = (-0.8).sp),
                        color = TokitoBrandPalette.Cream,
                        modifier = Modifier.graphicsLayer {
                            alpha = p
                            val s = 0.94f + 0.06f * p
                            scaleX = s
                            scaleY = s
                            translationY = (1f - p) * 9.dp.toPx()
                        }
                    )
                }
            }
        }
    }
}
