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

private fun tokitoNow(): Float = (System.nanoTime() - TokitoEpoch) / 1_000_000_000f
