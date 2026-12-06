package com.teamtokito.tokito.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive

private val TokitoEpoch = System.nanoTime()

/** Seconds on the shared frame clock, advancing every frame while [running]. */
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
