package com.teamtokito.tokito.ui.components

import androidx.lifecycle.repeatOnLifecycle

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
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val active = running && !rememberReducedMotion()
    LaunchedEffect(active, lifecycle) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (isActive) withFrameNanos { clock.floatValue = tokitoNow() }
        }
    }
    return clock
}

private fun tokitoNow(): Float = (System.nanoTime() - TokitoEpoch) / 1_000_000_000f
