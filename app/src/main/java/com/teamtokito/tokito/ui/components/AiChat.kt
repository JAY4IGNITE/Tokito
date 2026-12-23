package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private const val WAVE_MS = 1600
private const val WAVE_STEP = 0.07f / 1.6f // the next letter lags by 70 ms of the 1.6 s cycle

/**
 * The "thinking" state. The words cycle; each new word arrives letter by letter (rising 8 dp out of
 * transparency) while a soft brightness wave runs left to right through the letters. With reduced
 * motion the words simply swap and the letters hold still.
 */
@Composable
fun AiTextLoading(
    modifier: Modifier = Modifier,
    texts: List<String> = listOf(T.s(R.string.ai_t1), T.s(R.string.ai_t2), T.s(R.string.ai_t3), T.s(R.string.ai_t4)),
    intervalMs: Long = 1500,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    label: String = T.s(R.string.vm_thinking)
) {
    val reduced = rememberReducedMotion()
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(texts.size, intervalMs) {
        if (texts.size < 2) return@LaunchedEffect
        while (true) {
            delay(intervalMs)
            index = (index + 1) % texts.size
        }
    }
    val wave by rememberInfiniteTransition(label = "aiWave").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(WAVE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase"
    )

    Box(modifier.semantics { contentDescription = label }) {
        AnimatedContent(
            targetState = index,
            transitionSpec = {
                androidx.compose.animation.EnterTransition.None togetherWith
                    (fadeOut(Motion.fade(150)) + slideOutVertically(Motion.fade<androidx.compose.ui.unit.IntOffset>(150)) { -it / 3 })
            },
            label = "aiWord"
        ) { i ->
            val text = texts.getOrElse(i) { "" }
            // Hindi and Telugu letters join, so those move word by word; one character at a time would break them apart.
            val pieces = remember(text) {
                if (text.any { it in '\u0900'..'\u0DFF' }) text.split(' ').map { "$it\u00A0" }
                else text.map { if (it == ' ') "\u00A0" else it.toString() }
            }
            Row {
                pieces.forEachIndexed { n, piece ->
                    val enter = remember(i, n) { Animatable(if (reduced) 1f else 0f) }
                    LaunchedEffect(i, n) {
                        if (!reduced) {
                            delay(n * 18L)
                            enter.animateTo(1f, tween(280))
                        }
                    }
                    Text(
                        text = piece,
                        style = style,
                        color = Tokito.colors.textHigh,
                        modifier = Modifier.graphicsLayer {
                            val e = enter.value
                            translationY = (1f - e) * 8.dp.toPx()
                            // 1 -> 0.3 -> 1 across the cycle, delayed per letter.
                            val t = ((wave - n * WAVE_STEP) % 1f + 1f) % 1f
                            val dip = if (reduced) 0f else 0.7f * (1f - abs(2f * t - 1f))
                            alpha = e * (1f - dip)
                        }
                    )
                }
            }
        }
    }
}

/** Appears when the list is scrolled away from the bottom; says T.s(R.string.ai_new_reply) while one is still being written. */
@Composable
fun JumpPill(show: Boolean, streaming: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Tokito.colors
    AnimatedVisibility(
        visible = show,
        modifier = modifier,
        enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.standard()) { it / 2 } + scaleIn(Motion.standard(), 0.96f),
        exit = fadeOut(Motion.fade(150)) + slideOutVertically(Motion.standard()) { it / 2 } + scaleOut(Motion.standard(), 0.96f)
    ) {
        val interaction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .height(40.dp)
                .animateContentSize(Motion.standard())
                .pressScale(interaction, 0.96f)
                .clip(CircleShape)
                .background(colors.surfaceRaised)
                .border(0.5.dp, colors.cardBorder, CircleShape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                .padding(horizontal = Space.m)
                .semantics { contentDescription = if (streaming) T.s(R.string.ai_jump_new) else T.s(R.string.ai_jump) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            if (streaming) {
                val pulse by rememberInfiniteTransition(label = "pillDot").animateFloat(
                    1f, 0.3f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "pillDotAlpha"
                )
                Box(Modifier.size(8.dp).graphicsLayer { alpha = pulse }.clip(CircleShape).background(colors.accent))
                Text(T.s(R.string.ai_new_reply), style = MaterialTheme.typography.labelLarge, color = colors.textHigh)
            }
            Icon(AppleSymbols.ArrowDown, contentDescription = null, tint = colors.textHigh, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Under every finished reply: Copy (turns into a check for 1.6 s), Retry, and a labelled Listen / Stop
 * pill where read aloud applies.
 */
@Composable
fun ReplyActions(
    onCopy: () -> Unit,
    onRetry: (() -> Unit)?,
    speaking: Boolean,
    onToggleSpeak: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    // The icons sit in a touch-sized box; pull the row left so the glyphs line up with the reply text.
    Row(
        modifier = modifier.offset(x = -((Space.touch - 18.dp) / 2)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActionIcon(if (copied) AppleSymbols.Checkmark else AppleSymbols.Copy, if (copied) T.s(R.string.ask_copied_s) else T.s(R.string.ai_copy),
            if (copied) colors.accentText else colors.textMid, swap = copied) {
            haptics.tick(); copied = true; onCopy()
        }
        if (onRetry != null) ActionIcon(AppleSymbols.ArrowCounterClockwise, T.s(R.string.ai_retry), colors.textMid, false) { haptics.tick(); onRetry() }
        if (onToggleSpeak != null) {
            ListenPill(speaking) { haptics.tick(); onToggleSpeak() }
        }
        AnimatedVisibility(copied, enter = fadeIn(Motion.fade(180)), exit = fadeOut(Motion.fade(180))) {
            Text(T.s(R.string.ask_copied_s), style = MaterialTheme.typography.labelMedium, color = colors.textMid, modifier = Modifier.padding(start = Space.xs))
        }
    }
}

/** Read aloud: a pill that says what it does, fills with the accent and pulses its icon while speaking. */
@Composable
private fun ListenPill(speaking: Boolean, onClick: () -> Unit) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(if (speaking) colors.accent else colors.surfaceRaised, Motion.fade(200), label = "listenBg")
    val content by animateColorAsState(if (speaking) colors.onAccent else colors.textHigh, Motion.fade(200), label = "listenFg")
    val pulse by rememberInfiniteTransition(label = "listenPulse").animateFloat(
        1f, 0.45f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "listenPulseAlpha"
    )
    Row(
        modifier = Modifier
            .padding(start = Space.xs)
            .height(36.dp)
            .animateContentSize(Motion.standard())
            .pressScale(interaction, 0.94f)
            .clip(CircleShape)
            .background(container)
            .border(0.5.dp, colors.cardBorder, CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.m)
            .semantics { contentDescription = if (speaking) T.s(R.string.ai_stop_read) else T.s(R.string.ai_read) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            if (speaking) AppleSymbols.StopFill else AppleSymbols.Speaker, contentDescription = null, tint = content,
            modifier = Modifier.size(16.dp).graphicsLayer { if (speaking) alpha = pulse }
        )
        Text(if (speaking) T.s(R.string.lg_stop) else T.s(R.string.lg_listen), style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@Composable
private fun ActionIcon(icon: ImageVector, description: String, tint: androidx.compose.ui.graphics.Color, swap: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(Space.touch)
            .pressScale(interaction, 0.9f)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = icon to swap,
            transitionSpec = { fadeIn(Motion.fade(200)) + scaleIn(Motion.standard(), 0.8f) togetherWith fadeOut(Motion.fade(120)) },
            label = "actionIcon"
        ) { (vector, _) ->
            Icon(vector, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}
