package com.teamtokito.tokito.ui.components

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.automation.AssistantResponse
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val WAVEFORM_BASE_HEIGHTS = floatArrayOf(
    18f, 32f, 48f, 28f, 56f, 44f, 22f, 52f, 36f, 60f, 24f, 46f, 32f, 42f, 18f
)

enum class VoiceAssistantState {
    IDLE, LISTENING, THINKING, SPEAKING, RESULT
}

/**
 * Tokito Voice Overlay.
 * Designed to match the Modern Fluid Flat layout in "06 Voice Overlay Light.svg".
 *
 * Visual hierarchy:
 * 1. Top grab handle (40x4 pill, #8A8A93).
 * 2. Tokito Mascot (diameter 68.2dp) with ambient radial glows (0.14 & 0.22 opacity).
 * 3. State Pill (100x28 capsule, yellow tint #FCF1D0, deep gold #B9860A label).
 * 4. Subhead eyebrow ("Live audio waveform" or smart dispatched model badge).
 * 5. Live Audio Waveform (15 vertical rounded bars, 11dp width, 5.5dp radius, responsive to mic RMS).
 * 6. Live Transcript (large headline in #0B0B0F, with soft blinking caret).
 * 7. AI Response Streaming Card (flat 20px card, mini Tokito avatar, word-by-word reveal).
 * 8. Swipe down to dismiss hint & physics drag dismissal.
 */
@Composable
fun VoiceOverlay(
    state: VoiceAssistantState,
    transcript: String,
    rmsLevel: Float,
    assistantResponse: AssistantResponse?,
    onMicClick: () -> Unit,
    onDismiss: () -> Unit,
    onStopSpeech: () -> Unit,
    isCameraActive: Boolean = false,
    onToggleCamera: () -> Unit = {},
    onFrameProviderReady: (() -> Bitmap?) -> Unit = {},
    /** Uptime of the latest spoken word, for Tokito's mouth. See TtsEngine.lastWordAt. */
    lastWordAt: () -> Long = { 0L }
) {
    val visible = state != VoiceAssistantState.IDLE
    BackHandler(enabled = visible, onBack = onDismiss)

    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val appear by animateFloatAsState(if (visible) 1f else 0f, Motion.standard(), label = "overlayAppear")
    if (appear <= 0.001f && !visible) return

    // ------------------------------------------------------------------ haptics
    LaunchedEffect(state) {
        if (state == VoiceAssistantState.LISTENING) haptics.confirm()
    }
    var heardSomething by remember { mutableStateOf(false) }
    LaunchedEffect(state, transcript.isNotBlank()) {
        if (state == VoiceAssistantState.LISTENING) {
            if (transcript.isNotBlank() && !heardSomething) haptics.clockTick()
            heardSomething = transcript.isNotBlank()
        }
    }
    LaunchedEffect(assistantResponse) {
        val r = assistantResponse ?: return@LaunchedEffect
        if (r.actionSuccess) haptics.confirm() else haptics.reject()
    }

    // ------------------------------------------------------------------ drag to dismiss
    val drag = remember { Animatable(0f) }
    var heightPx by remember { mutableFloatStateOf(1f) }
    var pastDismiss by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (visible) drag.snapTo(0f) }
    val pulled = (drag.value / (heightPx * 0.5f)).coerceIn(0f, 1f)
    val presence = appear * (1f - pulled)

    val dragState = rememberDraggableState { delta ->
        val next = drag.value + delta
        val bounded = if (next >= 0f) next else -rubberBand(-next, heightPx)
        scope.launch { drag.snapTo(bounded) }
        val past = bounded > heightPx * 0.22f
        if (past != pastDismiss) {
            pastDismiss = past
            haptics.threshold()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .draggable(
                orientation = Orientation.Vertical,
                state = dragState,
                onDragStopped = { velocity ->
                    pastDismiss = false
                    val projected = drag.value + projectMomentum(velocity)
                    if (projected > heightPx * 0.22f && velocity > -300f) {
                        onDismiss()
                    } else {
                        scope.launch { drag.animateTo(0f, Motion.momentum(), initialVelocity = velocity) }
                    }
                }
            )
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxSize(),
            depth = GlassDepth.Thick,
            overlay = true,
            progress = presence
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, (drag.value.coerceAtLeast(0f) + (1f - appear) * 48.dp.toPx()).roundToInt()) }
                .graphicsLayer { alpha = presence }
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Grab Handle (40x4 pill, #8A8A93)
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .background(color = colors.textLow, shape = RoundedCornerShape(2.dp))
            )

            // Live Camera Toggle Pill Button
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .background(
                        color = if (isCameraActive) colors.accent else colors.surface,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (isCameraActive) colors.accent else colors.separator,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onToggleCamera() }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isCameraActive) Icons.Rounded.Videocam else Icons.Rounded.CameraAlt,
                        contentDescription = "Toggle Live Camera",
                        tint = if (isCameraActive) colors.onAccent else colors.textMid,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isCameraActive) "Live Camera ON" else "Live Camera",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isCameraActive) colors.onAccent else colors.textMid
                    )
                }
            }

            if (isCameraActive) {
                // Live Camera Viewfinder Card with Hairline Accent Border (20px rounded corners, flat fluid)
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(210.dp)
                        .background(color = colors.surface, shape = RoundedCornerShape(20.dp))
                        .border(
                            width = 1.dp,
                            color = colors.accent.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    LiveCameraPreview(
                        modifier = Modifier.fillMaxSize(),
                        onFrameProviderReady = onFrameProviderReady
                    )

                    // Reticle scan banner at bottom
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0xCC050508))
                            .padding(vertical = 6.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Point at any document or object and ask Tokito",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCF1D0)
                        )
                    }
                }

                // Compact mascot & status row when camera is on
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    TokitoFace(
                        expression = FaceExpression(squint = (rmsLevel * 2f).coerceIn(0f, 1f)),
                        colors = colors,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .background(color = colors.accentTint, shape = RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val label = when (state) {
                            VoiceAssistantState.LISTENING -> "Listening..."
                            VoiceAssistantState.THINKING -> "Analyzing Vision..."
                            VoiceAssistantState.SPEAKING -> "Speaking"
                            VoiceAssistantState.RESULT -> if (assistantResponse?.actionSuccess != false) "Done" else "Stopped"
                            else -> "Live Vision Active"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accent
                        )
                    }
                }
            } else {
                // Mascot Header with ambient dual radial glow
                VoiceMascotHeader(
                    state = state,
                    level = rmsLevel,
                    succeeded = assistantResponse?.actionSuccess != false,
                    lastWordAt = lastWordAt,
                    onClick = onMicClick,
                    modifier = Modifier
                        .size(170.dp)
                        .padding(top = 4.dp)
                )

                // State Pill: 100x28 capsule, fill #FCF1D0 (light) / #2A2208 (dark)
                AnimatedContent(
                    targetState = state,
                    transitionSpec = { fadeIn(Motion.fade(140)) togetherWith fadeOut(Motion.fade(100)) },
                    label = "voiceStatePill"
                ) { s ->
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .background(color = colors.accentTint, shape = RoundedCornerShape(14.dp))
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val label = when (s) {
                            VoiceAssistantState.LISTENING -> "Listening..."
                            VoiceAssistantState.THINKING -> "Thinking..."
                            VoiceAssistantState.SPEAKING -> "Speaking"
                            VoiceAssistantState.RESULT -> if (assistantResponse?.actionSuccess != false) "Done" else "Stopped"
                            else -> "Ready"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accent
                        )
                    }
                }
            }

            // Subhead / Eyebrow: "Live audio waveform" or dynamic model router badge
            val eyebrowText = assistantResponse?.routedModelBadge
                ?: if (isCameraActive) "Mirage VLM · Live Vision" else "Live audio waveform"
            Text(
                text = eyebrowText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textLow,
                modifier = Modifier.padding(top = 8.dp)
            )

            // Live Audio Waveform (15 vertical rounded bars, 11dp width, 5.5dp radius)
            LiveAudioWaveform(
                state = state,
                level = rmsLevel,
                lastWordAt = lastWordAt,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(top = 12.dp)
            )

            // Transcript text
            Spacer(Modifier.height(18.dp))
            if (state == VoiceAssistantState.LISTENING && transcript.isBlank()) {
                Text(
                    text = "Try saying: “What's on my schedule today?” or “Open WhatsApp”",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textLow,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            } else if (transcript.isNotBlank()) {
                Transcript(
                    text = transcript,
                    final = state != VoiceAssistantState.LISTENING,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }

            // AI Response Streaming Card (Flat #FFFFFF card, 20px radius, mini Tokito mascot)
            val response = assistantResponse
            if (response != null && state != VoiceAssistantState.LISTENING && state != VoiceAssistantState.THINKING) {
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .background(color = colors.surface, shape = RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Top) {
                            TokitoFace(
                                expression = FaceExpression(squint = if (response.actionSuccess) 0.5f else 0f),
                                colors = colors,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val modelBadge = response.routedModelBadge ?: (response.actionLabel ?: "Tokito AI")
                                Text(
                                    text = modelBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.accent
                                )
                                Spacer(Modifier.height(4.dp))
                                WordRevealText(
                                    text = response.message,
                                    animate = true,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textHigh,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.textLow,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state == VoiceAssistantState.SPEAKING) "Streaming word-by-word..." else "Answer ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textLow
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // Action Buttons
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                if (state == VoiceAssistantState.SPEAKING) {
                    SecondaryButton(text = "Stop speaking", onClick = onStopSpeech)
                }
                SecondaryButton(
                    text = if (state == VoiceAssistantState.LISTENING || state == VoiceAssistantState.THINKING) "Cancel" else "Done",
                    onClick = onDismiss
                )
            }

            Spacer(Modifier.height(16.dp))

            // Bottom dismiss hint
            Text(
                text = "Swipe down to dismiss",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textLow,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Tokito Mascot Header with dual radial glow rings matching "06 Voice Overlay Light.svg".
 * Outer glow: radius 100, fill #F0B31C opacity 0.14
 * Mid glow: radius 75, fill #F0B31C opacity 0.22
 * Mascot circle: diameter 68.2 (radius 34.1)
 */
@Composable
private fun VoiceMascotHeader(
    state: VoiceAssistantState,
    level: Float,
    succeeded: Boolean,
    lastWordAt: () -> Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val listening = state == VoiceAssistantState.LISTENING
    val thinking = state == VoiceAssistantState.THINKING
    val speaking = state == VoiceAssistantState.SPEAKING
    val done = state == VoiceAssistantState.RESULT || speaking

    val voice by animateFloatAsState(if (listening) level.coerceIn(0f, 1f) else 0f, Motion.standard(), label = "mascotVoice")
    val listenW by animateFloatAsState(if (listening) 1f else 0f, Motion.standard(), label = "mascotListen")
    val thinkW by animateFloatAsState(if (thinking) 1f else 0f, Motion.standard(), label = "mascotThink")
    val talkW by animateFloatAsState(if (speaking) 1f else 0f, Motion.standard(), label = "mascotTalk")
    val happy by animateFloatAsState(if (succeeded && done) 1f else 0f, Motion.standard(), label = "mascotHappy")
    val sorry by animateFloatAsState(if (!succeeded && state == VoiceAssistantState.RESULT) 1f else 0f, Motion.standard(), label = "mascotSorry")

    var speakingSince by remember { mutableLongStateOf(0L) }
    LaunchedEffect(speaking) { if (speaking) speakingSince = SystemClock.uptimeMillis() }

    val clock = rememberTokitoClock(running = !reduce)
    val interaction = remember { MutableInteractionSource() }

    Canvas(
        modifier = modifier
            .pressScale(interaction, 0.94f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (listening) "Listening. Tap to start again" else "Tap to speak" }
    ) {
        val t = clock.floatValue
        val c = Offset(size.width / 2f, size.height / 2f)
        val bodyRadius = 34.1f * density

        // ---- Outer ambient glow: radius ~100dp, fill #F0B31C opacity 0.14
        val outerRadius = 100f * density * (1f + 0.08f * voice)
        drawCircle(
            color = colors.accentFill.copy(alpha = 0.14f * (0.8f + 0.2f * voice)),
            radius = outerRadius,
            center = c
        )

        // ---- Mid ambient glow: radius ~75dp, fill #F0B31C opacity 0.22
        val midRadius = 75f * density * (1f + 0.05f * voice)
        drawCircle(
            color = colors.accentFill.copy(alpha = 0.22f * (0.8f + 0.2f * voice)),
            radius = midRadius,
            center = c
        )

        // ---- Mouth animation for speech
        val mouth = if (reduce || talkW <= 0.01f) 0f else {
            val beat = lastWordAt()
            val open = if (beat > 0L && beat >= speakingSince) {
                val since = (SystemClock.uptimeMillis() - beat) / 1000f
                if (since > 0.44f) 0f else abs(sin(since / 0.22f * PI.toFloat())) * (1f - since / 0.6f)
            } else {
                abs(sin(t * 9.5f)) * (0.55f + 0.45f * sin(t * 2.3f)).coerceAtLeast(0.15f)
            }
            open * talkW
        }

        // ---- Body: shaded Tokito circle with top-left specular highlight
        drawTokitoBody(c, bodyRadius, colors)

        // ---- Eyes & Mouth: always Ink #050508 on yellow
        val idle = if (reduce) FaceExpression() else idleExpression(t)
        val glance = if (reduce) 0f else 0.7f * sin(t * 2.4f)
        val idleShare = (1f - listenW - thinkW - sorry).coerceAtLeast(0f)

        drawTokitoEyes(
            c, bodyRadius,
            FaceExpression(
                eyeOpen = idle.eyeOpen * (1f + 0.14f * voice) * (1f - 0.15f * sorry),
                lookX = idle.lookX * idleShare + glance * thinkW,
                lookY = idle.lookY * idleShare - 0.3f * listenW - 0.55f * thinkW + 0.45f * sorry,
                squint = maxOf(happy, 0.2f * mouth)
            ),
            colors.onAccent
        )
        drawTokitoMouth(c, bodyRadius, mouth, talkW, colors.onAccent)
    }
}

/**
 * 15 Vertical Rounded Waveform Bars matching "06 Voice Overlay Light.svg".
 * Width: 11dp, CornerRadius: 5.5dp, Spacing: 10dp between bars.
 * Modulated in real time by voice level and speech beats.
 */
@Composable
private fun LiveAudioWaveform(
    state: VoiceAssistantState,
    level: Float,
    lastWordAt: () -> Long,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val listening = state == VoiceAssistantState.LISTENING
    val speaking = state == VoiceAssistantState.SPEAKING
    val thinking = state == VoiceAssistantState.THINKING

    val smoothedLevel by animateFloatAsState(
        targetValue = if (listening) level.coerceIn(0f, 1f) else 0f,
        animationSpec = Motion.standard(),
        label = "waveformLevel"
    )

    val clock = rememberTokitoClock(running = !reduce)
    var speakingSince by remember { mutableLongStateOf(0L) }
    LaunchedEffect(speaking) { if (speaking) speakingSince = SystemClock.uptimeMillis() }

    Canvas(modifier = modifier) {
        val t = clock.floatValue
        val barWidth = 11f * density
        val barCorner = 5.5f * density
        val barGap = 10f * density
        val totalBars = WAVEFORM_BASE_HEIGHTS.size
        val totalWidth = totalBars * barWidth + (totalBars - 1) * barGap
        val startX = (size.width - totalWidth) / 2f
        val centerY = size.height / 2f

        val speechMod = if (speaking && !reduce) {
            val beat = lastWordAt()
            if (beat > 0L && beat >= speakingSince) {
                val since = (SystemClock.uptimeMillis() - beat) / 1000f
                if (since > 0.44f) 0.3f else abs(sin(since / 0.22f * PI.toFloat())) * 0.9f
            } else {
                abs(sin(t * 8f)) * 0.7f
            }
        } else 0f

        for (i in 0 until totalBars) {
            val baseH = WAVEFORM_BASE_HEIGHTS[i] * density
            val dynamicH = when {
                listening -> {
                    val wave = if (reduce) 0f else 0.25f * sin(t * 9f + i * 0.45f)
                    (baseH * (0.35f + 0.65f * smoothedLevel + wave)).coerceIn(8f * density, 64f * density)
                }
                speaking -> {
                    val wave = if (reduce) 0f else 0.28f * sin(t * 11f + i * 0.5f)
                    (baseH * (0.4f + 0.6f * speechMod + wave)).coerceIn(8f * density, 64f * density)
                }
                thinking -> {
                    val wave = if (reduce) 0f else 0.3f * sin(t * 4.5f + i * 0.42f)
                    (baseH * (0.45f + wave)).coerceIn(8f * density, 52f * density)
                }
                else -> {
                    baseH * 0.35f
                }
            }

            val x = startX + i * (barWidth + barGap)
            val top = centerY - dynamicH / 2f
            drawRoundRect(
                color = colors.accentFill.copy(alpha = 0.9f),
                topLeft = Offset(x, top),
                size = Size(barWidth, dynamicH),
                cornerRadius = CornerRadius(barCorner, barCorner)
            )
        }
    }
}

/** The transcript: partial in secondary text with a soft caret, final in primary text. */
@Composable
private fun Transcript(
    text: String,
    final: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val caretAlpha = if (final || reduce) {
        if (final) 0f else 0.6f
    } else {
        val t = rememberInfiniteTransition(label = "caret")
        t.animateFloat(
            initialValue = 0.15f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(Motion.fade(650), RepeatMode.Reverse),
            label = "caretAlpha"
        ).value
    }
    val annotated = buildAnnotatedString {
        append(text)
        if (!final) {
            withStyle(SpanStyle(color = colors.accentFill.copy(alpha = caretAlpha))) { append(" |") }
        }
    }
    Text(
        annotated,
        style = if (text.length > 40) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
        color = if (final) colors.textHigh else colors.textMid,
        textAlign = TextAlign.Center,
        modifier = modifier
            .heightIn(min = 34.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
    )
}
