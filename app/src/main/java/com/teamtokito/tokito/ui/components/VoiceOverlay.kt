package com.teamtokito.tokito.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.automation.AssistantResponse
import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.documents.extractAttachmentFromUri
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class VoiceAssistantState {
    IDLE, LISTENING, THINKING, SPEAKING, RESULT
}

private data class VoiceQuickAction(
    val label: String,
    val query: String,
    val icon: ImageVector
)

private val VoiceQuickActions = listOf(
    VoiceQuickAction("Schedule", "what's pending", AppleSymbols.Calendar),
    VoiceQuickAction("Open WhatsApp", "open whatsapp", AppleSymbols.OpenExternal),
    VoiceQuickAction("Remind me", "remind me to check my tasks in 10 minutes", AppleSymbols.Alarm),
    VoiceQuickAction("Flashlight", "turn on the flashlight", AppleSymbols.Bolt)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceOverlay(
    state: VoiceAssistantState,
    transcript: String,
    rmsLevel: Float,
    assistantResponse: AssistantResponse?,
    onMicClick: () -> Unit,
    onDismiss: () -> Unit,
    onStopSpeech: () -> Unit,
    onOpenCamera: () -> Unit = {},
    hasCapturedFrame: Boolean = false,
    onClearCapturedFrame: () -> Unit = {},
    pendingAttachment: ChatAttachment? = null,
    onAttachmentChange: (ChatAttachment?) -> Unit = {},
    onQuickQuery: (String) -> Unit = {}
) {
    val visible = state != VoiceAssistantState.IDLE
    BackHandler(enabled = visible, onBack = onDismiss)

    val colors = Tokito.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val appear by animateFloatAsState(if (visible) 1f else 0f, Motion.standard(), label = "overlayAppear")
    if (appear <= 0.001f && !visible) return

    var showToolsTray by remember(visible) { mutableStateOf(false) }
    var isTypingMode by remember(visible) { mutableStateOf(false) }
    var draftText by remember(visible) { mutableStateOf("") }
    var isScanningFile by remember(visible) { mutableStateOf(false) }

    fun attachFromUri(uri: Uri?, emptyMsg: String) {
        if (uri == null) return
        isScanningFile = true
        scope.launch {
            val extracted = withContext(Dispatchers.IO) {
                extractAttachmentFromUri(context, uri)
            }
            isScanningFile = false
            if (extracted != null) {
                onAttachmentChange(extracted)
                haptics.confirm()
            } else {
                Toast.makeText(context, emptyMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val fileUploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        attachFromUri(uri, "Couldn't read that file. Try an image, PDF, or text file.")
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        attachFromUri(uri, "No readable text found in that photo.")
    }

    // ------------------------------------------------------------------ haptics
    LaunchedEffect(visible) {
        if (visible) haptics.confirm()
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
        // Frosted backdrop veil over OLED black
        GlassSurface(
            modifier = Modifier.fillMaxSize(),
            depth = GlassDepth.Regular,
            overlay = true,
            progress = presence * 0.78f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = presence }
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x8A000000),
                        0.45f to Color(0xD8000000),
                        0.78f to Color(0xF2000000),
                        1f to Color(0xFC000000)
                    )
                )
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (showToolsTray) {
                        showToolsTray = false
                    } else {
                        onDismiss()
                    }
                }
        )

        // Symmetrical voice-reactive perimeter glow
        GeminiWavyEdgeCanvas(
            state = state,
            level = rmsLevel,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = presence }
        )

        // Foreground anchored layout above the bottom voice dock
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, (drag.value.coerceAtLeast(0f) + (1f - appear) * 38.dp.toPx()).roundToInt()) }
                .graphicsLayer { alpha = presence }
                .safeDrawingPadding()
                .imePadding(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = transcript.isNotBlank(),
                    enter = fadeIn(Motion.fade(180)) + slideInVertically(Motion.standard()) { it / 3 },
                    exit = fadeOut(Motion.fade(120))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Space.gutter, vertical = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                                .background(VoicePalette.BluePrimary)
                                .border(0.5.dp, VoicePalette.CyanAccent.copy(alpha = 0.18f), RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Transcript(
                                text = transcript,
                                final = state != VoiceAssistantState.LISTENING
                            )
                        }
                    }
                }

                val response = assistantResponse
                AnimatedVisibility(
                    visible = response != null && state != VoiceAssistantState.LISTENING && state != VoiceAssistantState.THINKING,
                    enter = fadeIn(Motion.fade(220)) + expandVertically(Motion.standard()) + slideInVertically(Motion.standard()) { it / 4 },
                    exit = fadeOut(Motion.fade(140)) + shrinkVertically(Motion.snappy())
                ) {
                    if (response != null) {
                        val cardShape = RoundedCornerShape(24.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(cardShape)
                                .background(Color(0xF50B1217))
                                .border(
                                    width = 0.75.dp,
                                    brush = Brush.verticalGradient(
                                        0f to VoicePalette.CyanGlow.copy(alpha = 0.42f),
                                        0.5f to VoicePalette.CyanAccent.copy(alpha = 0.14f),
                                        1f to VoicePalette.TealGlow.copy(alpha = 0.45f)
                                    ),
                                    shape = cardShape
                                )
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                                .padding(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (response.actionSuccess) VoicePalette.CyanGlow else colors.warning)
                                )
                                Text(
                                    text = response.actionLabel ?: response.routedModelBadge ?: "Tokito",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (response.actionSuccess) VoicePalette.CyanAccent else colors.warning
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            WordRevealText(
                                text = response.message,
                                animate = true,
                                style = MaterialTheme.typography.bodyLarge,
                                color = VoicePalette.CyanAccent,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Space.s),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val copyInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .pressScale(copyInteraction, 0.94f)
                                        .clip(CircleShape)
                                        .background(Color(0xFF132128))
                                        .border(0.5.dp, VoicePalette.CyanAccent.copy(alpha = 0.16f), CircleShape)
                                        .clickable(interactionSource = copyInteraction, indication = null) {
                                            copyToClipboard(context, response.message)
                                            haptics.tick()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(AppleSymbols.Copy, contentDescription = null, tint = Color(0xFFA9B7BA), modifier = Modifier.size(13.dp))
                                    Text("Copy", style = MaterialTheme.typography.labelMedium, color = Color(0xFFA9B7BA))
                                }
                                val followUpInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .pressScale(followUpInteraction, 0.94f)
                                        .clip(CircleShape)
                                        .background(Color(0xFF281912))
                                        .border(0.5.dp, VoicePalette.BlueBright.copy(alpha = 0.55f), CircleShape)
                                        .clickable(interactionSource = followUpInteraction, indication = null) {
                                            haptics.tick()
                                            isTypingMode = false
                                            onMicClick()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(AppleSymbols.Mic, contentDescription = null, tint = VoicePalette.CyanAccent, modifier = Modifier.size(13.dp))
                                    Text("Ask again", style = MaterialTheme.typography.labelMedium, color = VoicePalette.CyanAccent)
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isScanningFile || pendingAttachment != null || hasCapturedFrame,
                    enter = fadeIn(Motion.fade(150)) + slideInVertically { it / 3 },
                    exit = fadeOut(Motion.fade(120))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Space.gutter, vertical = Space.xs),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val chipShape = CircleShape
                        Row(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(Color(0xF215252C))
                                .border(0.75.dp, VoicePalette.BlueBright.copy(alpha = 0.45f), chipShape)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = if (hasCapturedFrame) AppleSymbols.Camera else AppleSymbols.DocText,
                                contentDescription = null,
                                tint = VoicePalette.BlueBright,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = when {
                                    isScanningFile -> "Reading file…"
                                    pendingAttachment != null -> "${pendingAttachment.label} · ${pendingAttachment.extractedText.length} chars"
                                    else -> "Camera photo ready"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = VoicePalette.CyanAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!isScanningFile) {
                                Icon(
                                    imageVector = AppleSymbols.ClearCircle,
                                    contentDescription = "Remove attachment",
                                    tint = VoicePalette.CyanAccent.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable {
                                            haptics.tick()
                                            onAttachmentChange(null)
                                            onClearCapturedFrame()
                                        }
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !showToolsTray && (state == VoiceAssistantState.LISTENING || state == VoiceAssistantState.RESULT) && transcript.isBlank() && assistantResponse == null,
                    enter = fadeIn(Motion.fade(160)) + slideInVertically { it / 3 },
                    exit = fadeOut(Motion.fade(120)) + slideOutVertically { it / 3 }
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Space.gutter, vertical = Space.s),
                        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        VoiceQuickActions.forEach { action ->
                            val actionInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .pressScale(actionInteraction, 0.94f)
                                    .clip(CircleShape)
                                    .background(Color(0xF00E181E))
                                    .border(0.65.dp, VoicePalette.CyanAccent.copy(alpha = 0.14f), CircleShape)
                                    .clickable(
                                        interactionSource = actionInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) {
                                        haptics.tick()
                                        onQuickQuery(action.query)
                                    }
                                    .padding(horizontal = 13.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    tint = VoicePalette.CyanGlow,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VoicePalette.CyanAccent
                                )
                            }
                        }
                    }
                }

                // Anchored `+` menu directly above the `+` button on the bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    TokitoAddActionMenu(
                        visible = showToolsTray,
                        onCameraClick = {
                            haptics.tick()
                            showToolsTray = false
                            onOpenCamera()
                        },
                        onUploadFileClick = {
                            haptics.tick()
                            showToolsTray = false
                            fileUploadLauncher.launch(arrayOf("image/*", "application/pdf", "text/*"))
                        },
                        onPhotosClick = {
                            haptics.tick()
                            showToolsTray = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
            }

            // Bottom Floating Voice Dock: [ +   <status / input>   (Mic / Pause / Send) ]
            val pillShape = RoundedCornerShape(34.dp)
            val isListening = state == VoiceAssistantState.LISTENING
            val isThinking = state == VoiceAssistantState.THINKING
            val isSpeaking = state == VoiceAssistantState.SPEAKING
            val dockGlow by animateFloatAsState(
                targetValue = when (state) {
                    VoiceAssistantState.LISTENING -> 0.65f + 0.35f * rmsLevel.coerceIn(0f, 1f)
                    VoiceAssistantState.THINKING -> 0.70f
                    VoiceAssistantState.SPEAKING -> 0.78f
                    else -> 0.36f
                },
                animationSpec = Motion.snappy(),
                label = "dockGlow"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 18.dp)
                    .shadow(elevation = 20.dp, shape = pillShape, ambientColor = VoicePalette.BlueBright.copy(alpha = 0.28f * dockGlow), spotColor = Color.Black)
                    .clip(pillShape)
                    .background(Color(0xF70B1217))
                    .border(
                        width = 0.9.dp,
                        color = VoicePalette.CyanAccent.copy(alpha = 0.14f + 0.08f * dockGlow),
                        shape = pillShape
                    )
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val plusInteraction = remember { MutableInteractionSource() }
                val plusRotation by animateFloatAsState(
                    targetValue = if (showToolsTray) 45f else 0f,
                    animationSpec = Motion.snappy(),
                    label = "plusRot"
                )
                Box(
                    modifier = Modifier
                        .size(Space.touch)
                        .pressScale(plusInteraction, 0.9f)
                        .clip(CircleShape)
                        .background(if (showToolsTray) VoicePalette.BluePrimary else Color.Transparent)
                        .clickable(interactionSource = plusInteraction, indication = null, role = Role.Button) {
                            haptics.tick()
                            showToolsTray = !showToolsTray
                        }
                        .semantics { contentDescription = if (showToolsTray) "Hide quick actions" else "Show quick actions" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppleSymbols.Plus,
                        contentDescription = null,
                        tint = VoicePalette.CyanAccent.copy(alpha = 0.92f),
                        modifier = Modifier
                            .size(19.dp)
                            .graphicsLayer { rotationZ = plusRotation }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (!isTypingMode) {
                                isTypingMode = true
                            }
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isTypingMode) {
                        BasicTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = VoicePalette.CyanAccent, fontSize = 16.sp),
                            cursorBrush = SolidColor(VoicePalette.BlueBright),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                val trimmed = draftText.trim()
                                if (trimmed.isNotEmpty()) {
                                    draftText = ""
                                    isTypingMode = false
                                    onQuickQuery(trimmed)
                                }
                            }),
                            decorationBox = { inner ->
                                if (draftText.isEmpty()) {
                                    Text("Ask Tokito", style = MaterialTheme.typography.bodyLarge, color = Color(0xFF7D8E92))
                                }
                                inner()
                            }
                        )
                    } else {
                        val centerLabel = when {
                            isListening -> "Listening…"
                            isThinking -> "Thinking…"
                            isSpeaking -> "Speaking…"
                            state == VoiceAssistantState.RESULT && assistantResponse == null -> "Tap mic to speak"
                            else -> "Ask Tokito"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = centerLabel,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (isListening || isSpeaking) FontWeight.Medium else FontWeight.Normal,
                                    fontSize = 16.5.sp
                                ),
                                color = VoicePalette.CyanAccent.copy(alpha = if (isThinking) 0.78f else 0.94f)
                            )
                            AnimatedVisibility(
                                visible = isThinking,
                                enter = fadeIn(Motion.fade(150)),
                                exit = fadeOut(Motion.fade(120))
                            ) {
                                ThinkingDotsGlyph(modifier = Modifier.size(width = 24.dp, height = 14.dp))
                            }
                        }
                    }
                }

                // Primary Action Orb: Send (typing) -> Pause (listening) -> Stop (speaking) -> Mic (ready/paused)
                if (isTypingMode && draftText.isNotBlank()) {
                    val sendInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .pressScale(sendInteraction, 0.92f)
                            .clip(CircleShape)
                            .clickable(interactionSource = sendInteraction, indication = null, role = Role.Button) {
                                val trimmed = draftText.trim()
                                if (trimmed.isNotEmpty()) {
                                    haptics.press()
                                    draftText = ""
                                    isTypingMode = false
                                    onQuickQuery(trimmed)
                                }
                            }
                            .semantics { contentDescription = "Send" },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(VoicePalette.BlueBright),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppleSymbols.ArrowUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                } else {
                    val micInteraction = remember { MutableInteractionSource() }
                    val micScale by animateFloatAsState(
                        targetValue = when {
                            isListening -> 1f + 0.10f * rmsLevel.coerceIn(0f, 1f)
                            isSpeaking -> 1.03f
                            else -> 1f
                        },
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                        label = "geminiMicPulse"
                    )
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .pressScale(micInteraction, 0.9f)
                            .clip(CircleShape)
                            .clickable(interactionSource = micInteraction, indication = null, role = Role.Button) {
                                haptics.press()
                                isTypingMode = false
                                if (isSpeaking) onStopSpeech() else onMicClick()
                            }
                            .semantics {
                                contentDescription = when {
                                    isSpeaking -> "Stop speaking"
                                    isListening -> "Pause listening"
                                    else -> "Voice input"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isListening || isSpeaking || isThinking) {
                            MicOrbAuraRing(
                                state = state,
                                level = rmsLevel,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .graphicsLayer {
                                    scaleX = micScale
                                    scaleY = micScale
                                }
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isListening || isSpeaking -> VoicePalette.BlueBright
                                        isThinking -> VoicePalette.BluePrimary
                                        else -> Color(0xFF15252C)
                                    }
                                )
                                .border(
                                    width = 0.75.dp,
                                    color = if (isListening || isSpeaking) {
                                        VoicePalette.CyanAccent.copy(alpha = 0.28f)
                                    } else {
                                        VoicePalette.CyanAccent.copy(alpha = 0.16f)
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = when {
                                    isSpeaking -> AppleSymbols.StopFill
                                    isListening -> AppleSymbols.Pause
                                    else -> AppleSymbols.Mic
                                },
                                transitionSpec = {
                                    (fadeIn(Motion.fade(150)) + scaleIn(Motion.snappy(), initialScale = 0.78f))
                                        .togetherWith(fadeOut(Motion.fade(110)) + scaleOut(Motion.snappy(), targetScale = 0.78f))
                                },
                                label = "micPauseMorph"
                            ) { icon ->
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isListening || isSpeaking) Color.White else VoicePalette.CyanAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The transcript: partial in secondary text with a soft caret, final in cream text. */
@Composable
private fun Transcript(
    text: String,
    final: Boolean,
    modifier: Modifier = Modifier
) {
    val reduce = rememberReducedMotion()
    val caretAlpha = if (final || reduce) {
        if (final) 0f else 0.6f
    } else {
        val t = rememberInfiniteTransition(label = "caret")
        t.animateFloat(
            initialValue = 0.15f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(Motion.fade(650), RepeatMode.Reverse),
            label = "caretAlpha"
        ).value
    }
    val annotated = buildAnnotatedString {
        append(text)
        if (!final) {
            withStyle(SpanStyle(color = VoicePalette.CyanAccent.copy(alpha = caretAlpha))) { append(" |") }
        }
    }
    Text(
        annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = VoicePalette.CyanAccent,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}
