package com.teamtokito.tokito.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.automation.AssistantIntentDispatcher
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.db.entities.NotificationEntity
import com.teamtokito.tokito.services.TtsEngine
import com.teamtokito.tokito.ui.components.AppMenuButton
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.ChipButton
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.LocalBottomChrome
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.WordRevealText
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val actionLabel: String? = null,
    val failed: Boolean = false,
    val routedModelBadge: String? = null
)

private data class Suggestion(val label: String, val query: String)

/**
 * Three prompts drawn from what the user actually has, each phrased the way the dispatcher
 * understands it. Falls back to plain capabilities only when there is no data to draw on.
 */
private fun suggestionsFor(
    context: Context,
    events: List<CapturedEvent>,
    notifications: List<NotificationEntity>,
    memories: List<Memory>
): List<Suggestion> {
    val out = mutableListOf<Suggestion>()
    if (events.isNotEmpty()) out += Suggestion("What's pending?", "what's pending")
    memories.firstOrNull()?.let { m ->
        val subject = m.key.trim().removePrefix("my ").removePrefix("My ").lowercase()
        if (subject.isNotBlank()) out += Suggestion("What's my $subject?", "what is my $subject")
    }
    notifications.firstOrNull()?.let { n ->
        val app = appLabel(context, n.packageName)
        out += Suggestion("Open $app", "open $app")
    }
    val fallbacks = listOf(
        Suggestion("Remind me in 10 minutes", "remind me to check my tasks in 10 minutes"),
        Suggestion("What can you do?", "what can you do"),
        Suggestion("Turn on the flashlight", "turn on the flashlight")
    )
    for (f in fallbacks) if (out.size < 3) out += f
    return out.take(3)
}

private data class Capability(val label: String, val detail: String, val icon: ImageVector, val query: String)

private val Capabilities = listOf(
    Capability("Open an app", "\"Open WhatsApp\"", Icons.AutoMirrored.Rounded.OpenInNew, "open whatsapp"),
    Capability("Set a reminder", "\"Remind me to call mom in 30 minutes\"", Icons.Rounded.Alarm, "remind me to call mom in 30 minutes"),
    Capability("Check what's pending", "\"What's pending?\"", Icons.Rounded.TaskAlt, "what's pending"),
    Capability("Control the flashlight", "\"Turn on the flashlight\"", Icons.Rounded.FlashlightOn, "turn on the flashlight")
)

/**
 * Ask: talk or type to Tokito.
 *
 * Idle is never empty: three suggestions from the user's own data, then what Tokito can do. A
 * reply reads in word by word as it arrives. If it arrives within 300ms nothing else is shown;
 * only a slower reply earns a "thinking" indicator, so on-device speed is visible, not hidden.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AskScreen(
    events: List<CapturedEvent>,
    notifications: List<NotificationEntity>,
    chatHistory: List<ChatHistoryEntity>,
    memories: List<Memory>,
    dispatcher: AssistantIntentDispatcher,
    onSaveMessage: (ChatHistoryEntity) -> Unit,
    onClearChatHistory: () -> Unit = {},
    onOpenModelManager: () -> Unit = {}
) {
    val colors = Tokito.colors
    val context = LocalContext.current
    val app = context.applicationContext as? TokitoApp
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var activeModelId by remember { mutableStateOf(ModelCatalog.getActiveModelId(context)) }
    var showModelSwitcherDialog by remember { mutableStateOf(false) }
    var showChatHistorySheet by remember { mutableStateOf(false) }
    val activeModel = remember(activeModelId) {
        ModelCatalog.getModelById(activeModelId) ?: ModelCatalog.models.first()
    }

    var messages by remember { mutableStateOf(chatHistory.map { ChatMessage(it.message, it.role == "user") }) }
    LaunchedEffect(chatHistory) {
        if (chatHistory.isNotEmpty() && messages.isEmpty()) {
            messages = chatHistory.map { ChatMessage(it.message, it.role == "user") }
        } else if (chatHistory.isEmpty()) {
            messages = emptyList()
        }
    }

    var input by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    var showThinking by remember { mutableStateOf(false) }
    var freshIndex by remember { mutableIntStateOf(-1) }
    var liveFrom by remember { mutableIntStateOf(Int.MAX_VALUE) }

    // --- On-Device Speech-to-Text Dictation Engine ---
    var isListening by remember { mutableStateOf(false) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun stopDictation() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        isListening = false
    }

    fun startDictation() {
        if (isListening) {
            stopDictation()
            return
        }
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                Toast.makeText(context, "Speech recognition is not available on this phone.", Toast.LENGTH_SHORT).show()
                return
            }
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    haptics.tick()
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    isListening = false
                }
                override fun onError(error: Int) {
                    isListening = false
                    runCatching { recognizer.destroy() }
                    speechRecognizer = null
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim()
                    if (!text.isNullOrEmpty()) {
                        input = if (input.isBlank()) text else "$input $text"
                        haptics.confirm()
                    }
                    isListening = false
                    runCatching { recognizer.destroy() }
                    speechRecognizer = null
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim()
                    if (!partial.isNullOrEmpty()) {
                        input = partial
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isListening = false
            speechRecognizer = null
            Toast.makeText(context, "Dictation unavailable: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startDictation()
        } else {
            Toast.makeText(context, "Microphone permission is required for dictation.", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopDictation()
        }
    }

    // Only a reply slower than 300ms gets an indicator; a fast one simply appears.
    LaunchedEffect(thinking) {
        showThinking = false
        if (thinking) {
            delay(300)
            showThinking = true
        }
    }

    LaunchedEffect(messages.size, showThinking) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (messages.isNotEmpty() && last >= 0) listState.animateScrollToItem(last)
    }

    fun send(text: String) {
        val query = text.trim()
        if (query.isEmpty() || thinking) return
        input = ""
        liveFrom = minOf(liveFrom, messages.size)
        messages = messages + ChatMessage(query, isUser = true)
        onSaveMessage(ChatHistoryEntity(role = "user", message = query))
        thinking = true
        scope.launch {
            try {
                val response = dispatcher.processQuery(query, events, memories, shouldSpeak = false)
                freshIndex = messages.size
                messages = messages + ChatMessage(
                    response.message,
                    false,
                    response.actionLabel,
                    failed = !response.actionSuccess,
                    routedModelBadge = response.routedModelBadge
                )
                onSaveMessage(ChatHistoryEntity(role = "assistant", message = response.message))
                if (response.actionLabel != null) {
                    if (response.actionSuccess) haptics.confirm() else haptics.reject()
                }
            } catch (e: Exception) {
                messages = messages + ChatMessage("Something went wrong: ${e.message ?: "unknown error"}", false, failed = true)
                haptics.reject()
            } finally {
                thinking = false
            }
        }
    }

    val idle = messages.none { it.isUser }
    val suggestions = remember(events.isEmpty(), notifications.firstOrNull()?.packageName, memories.firstOrNull()?.key) {
        suggestionsFor(context, events, notifications, memories)
    }

    LargeTitleScaffold(
        title = "Ask",
        subtitle = { LargeTitleSubtitle("Runs on this phone. Nothing leaves it.") },
        listState = listState,
        actions = {
            BarIconButton(
                icon = Icons.Rounded.History,
                contentDescription = "Chat History",
                tint = colors.textHigh,
                onClick = { showChatHistorySheet = true }
            )
            AppMenuButton()
        },
        bottomBar = {
            Composer(
                value = input,
                onValueChange = { input = it },
                canSend = input.isNotBlank() && !thinking,
                isListening = isListening,
                onSend = {
                    haptics.press()
                    send(input)
                },
                onMic = {
                    val perm = android.Manifest.permission.RECORD_AUDIO
                    if (com.teamtokito.tokito.automation.PermissionChecker.hasMicPermission(context)) {
                        if (isListening) stopDictation() else startDictation()
                    } else {
                        audioPermissionLauncher.launch(perm)
                    }
                }
            )
        }
    ) {
        item(key = "model-switcher-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.xs, bottom = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val chipInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .pressScale(chipInteraction, 0.95f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.fill)
                        .clickable(interactionSource = chipInteraction, indication = null) {
                            haptics.tick()
                            showModelSwitcherDialog = true
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (activeModel.isRuleBased) Icons.Rounded.Bolt else Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = activeModel.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textHigh
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch model",
                            tint = colors.textMid,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Text(
                    text = if (activeModel.isRuleBased) "Instant (<1ms)" else "On-Device AI",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMid
                )
            }
        }

        if (idle) {
            item(key = "suggestions") {
                FlowRow(
                    modifier = Modifier.padding(horizontal = Space.gutter).padding(top = Space.l),
                    horizontalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    suggestions.forEach { s -> ChipButton(label = s.label, onClick = { send(s.query) }) }
                }
            }
            insetSection(key = "can", header = "Tokito can", footer = "Say it with the mic, or type it below.") {
                rows(Capabilities, key = { it.label }, separatorInset = Inset.iconInset) { c ->
                    InsetRow(
                        title = c.label,
                        subtitle = c.detail,
                        icon = c.icon,
                        iconTint = colors.accent,
                        onClick = { send(c.query) }
                    )
                }
            }
        }

        itemsIndexed(messages, key = { index, _ -> "msg-$index" }) { index, msg ->
            Bubble(
                msg = msg,
                animateIn = index >= liveFrom,
                reveal = index == freshIndex,
                onRevealed = { if (freshIndex == index) freshIndex = -1 },
                modifier = Modifier.animateItem(placementSpec = Motion.standard())
            )
        }

        if (showThinking) {
            item(key = "thinking") {
                AppleTypingIndicator()
            }
        }
    }

    if (showModelSwitcherDialog) {
        AlertDialog(
            onDismissRequest = { showModelSwitcherDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = colors.accent)
                    Text("Switch AI Model")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Select the engine that processes your chat queries:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMid
                    )
                    Spacer(Modifier.height(4.dp))
                    ModelCatalog.models.forEach { model ->
                        val isCurrent = model.id == activeModelId
                        val isInstalled = ModelCatalog.isInstalled(context, model.id)
                        val borderColor = if (isCurrent) colors.accent else colors.fill
                        val bgColor = if (isCurrent) colors.accent.copy(alpha = 0.12f) else colors.surface

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .clickable {
                                    if (isInstalled || model.isRuleBased) {
                                        scope.launch {
                                            val path = if (model.isRuleBased) null else ModelCatalog.getModelFile(context, model.id).absolutePath
                                            app?.extractionEngine?.switchModel(path, model.name)
                                            ModelCatalog.setActiveModelId(context, model.id)
                                            activeModelId = model.id
                                            haptics.confirm()
                                            Toast.makeText(context, "Active model: ${model.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        showModelSwitcherDialog = false
                                    } else {
                                        showModelSwitcherDialog = false
                                        onOpenModelManager()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = model.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textHigh
                                        )
                                        if (isCurrent) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.accent
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (model.isRuleBased) "Built-in • Instant actions" else "${model.formattedSize} • ${if (isInstalled) "Ready" else "Download required"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isInstalled || model.isRuleBased) colors.textMid else colors.warning
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Active",
                                        tint = colors.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (!isInstalled && !model.isRuleBased) {
                                    Text(
                                        "Download",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                LinkButton(
                    text = "Manage Models",
                    onClick = {
                        showModelSwitcherDialog = false
                        onOpenModelManager()
                    }
                )
            },
            dismissButton = {
                LinkButton(
                    text = "Close",
                    onClick = { showModelSwitcherDialog = false }
                )
            }
        )
    }

    if (showChatHistorySheet) {
        ChatHistorySheet(
            history = chatHistory,
            onDismiss = { showChatHistorySheet = false },
            onClear = {
                messages = emptyList()
                onClearChatHistory()
                haptics.confirm()
            },
            onSelectMessage = { selectedText ->
                input = selectedText
            }
        )
    }
}

/**
 * The composer: one capsule holding the field, the mic and send. It floats above the tab bar and
 * rides up with the keyboard. Opaque content-layer material with a shadow, not glass.
 */
@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    canSend: Boolean,
    isListening: Boolean,
    onSend: () -> Unit,
    onMic: () -> Unit
) {
    val colors = Tokito.colors
    val chrome = LocalBottomChrome.current
    val sendFill by animateColorAsState(if (canSend) colors.accentFill else colors.fill, Motion.standard(), label = "sendFill")
    val sendGlyph by animateColorAsState(if (canSend) colors.onAccent else colors.textLow, Motion.standard(), label = "sendGlyph")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets(bottom = chrome)))
            .padding(horizontal = Space.gutter, vertical = Space.s)
            .shadow(8.dp, CircleShape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .clip(CircleShape)
            .background(colors.surface)
            .padding(start = Space.l, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textHigh),
            cursorBrush = SolidColor(colors.accent),
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(if (isListening) "Listening…" else "Ask Tokito", style = MaterialTheme.typography.bodyLarge, color = if (isListening) colors.accent else colors.textMid)
                    inner()
                }
            }
        )
        val micTransition = rememberInfiniteTransition(label = "micPulse")
        val micScale by if (isListening) {
            micTransition.animateFloat(
                initialValue = 0.92f,
                targetValue = 1.18f,
                animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                label = "micScale"
            )
        } else {
            remember { mutableStateOf(1f) }
        }
        val micBg by animateColorAsState(if (isListening) colors.accent.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent, Motion.standard(), label = "micBg")
        val micTint by animateColorAsState(if (isListening) colors.accent else colors.textMid, Motion.standard(), label = "micTint")

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(micBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onMic
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = if (isListening) "Listening... tap to stop" else "Speak to text",
                tint = micTint,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer(scaleX = micScale, scaleY = micScale)
            )
        }
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(48.dp)
                .pressScale(interaction, 0.9f)
                .clickable(interactionSource = interaction, indication = null, enabled = canSend, role = Role.Button, onClick = onSend)
                .semantics { contentDescription = "Send" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(sendFill),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = sendGlyph, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Apple-style Chat History Sheet for browsing and managing past conversations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatHistorySheet(
    history: List<ChatHistoryEntity>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onSelectMessage: (String) -> Unit
) {
    val colors = Tokito.colors
    var searchQuery by remember { mutableStateOf("") }
    var confirmClearDialog by remember { mutableStateOf(false) }

    val filtered = remember(history, searchQuery) {
        if (searchQuery.isBlank()) history
        else history.filter { it.message.contains(searchQuery, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = Space.l)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Chat History", style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
                    Text("${history.size} saved messages", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
                if (history.isNotEmpty()) {
                    LinkButton(
                        text = "Clear All",
                        color = colors.danger,
                        onClick = { confirmClearDialog = true }
                    )
                }
            }

            if (history.isNotEmpty()) {
                Box(modifier = Modifier.padding(horizontal = Space.gutter, vertical = Space.xs)) {
                    TokitoTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search past conversations…"
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (searchQuery.isBlank()) "No conversation history yet." else "No messages match \"$searchQuery\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMid
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 450.dp)
                        .padding(horizontal = Space.gutter)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val isUser = item.role == "user"
                        val timeStr = remember(item.timestamp) {
                            SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(item.timestamp))
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface)
                                .clickable {
                                    onSelectMessage(item.message)
                                    onDismiss()
                                }
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isUser) "You" else "Tokito",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isUser) colors.accent else colors.textMid
                                )
                                Text(text = timeStr, style = MaterialTheme.typography.labelSmall, color = colors.textLow)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(text = item.message, style = MaterialTheme.typography.bodyMedium, color = colors.textHigh)
                        }
                    }
                }
            }
        }
    }

    if (confirmClearDialog) {
        AlertDialog(
            onDismissRequest = { confirmClearDialog = false },
            title = { Text("Clear Chat History?") },
            text = { Text("This will permanently delete all stored conversation records from your phone's database.") },
            confirmButton = {
                LinkButton(
                    text = "Clear History",
                    color = colors.danger,
                    onClick = {
                        confirmClearDialog = false
                        onClear()
                        onDismiss()
                    }
                )
            },
            dismissButton = {
                LinkButton(text = "Cancel", onClick = { confirmClearDialog = false })
            }
        )
    }
}

/**
 * A message. Yours in the accent, on the right; Tokito's on a surface, on the left. Each grows out
 * of its own corner. A fresh reply reads in word by word.
 */
@Composable
private fun Bubble(
    msg: ChatMessage,
    animateIn: Boolean,
    reveal: Boolean,
    onRevealed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val shown = remember { MutableTransitionState(reduce || !animateIn).apply { targetState = true } }
    val origin = if (msg.isUser) TransformOrigin(1f, 1f) else TransformOrigin(0f, 1f)
    val big = 20.dp
    val tail = 6.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter, vertical = Space.xs),
        contentAlignment = if (msg.isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(Motion.fade(160)) + scaleIn(Motion.standard(), initialScale = 0.9f, transformOrigin = origin)
        ) {
            Column {
                Column(
                    modifier = Modifier
                        .widthIn(max = 300.dp)
                        .clip(RoundedCornerShape(big, big, if (msg.isUser) tail else big, if (msg.isUser) big else tail))
                        .background(if (msg.isUser) colors.accentFill else colors.surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (!msg.isUser && msg.routedModelBadge != null) {
                        Text(
                            text = msg.routedModelBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                    if (!msg.isUser && msg.actionLabel != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = Space.xs)) {
                            val tint = if (msg.failed) colors.warning else colors.success
                            Icon(if (msg.failed) Icons.Rounded.Info else Icons.Rounded.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(msg.actionLabel, style = MaterialTheme.typography.labelMedium, color = tint)
                        }
                    }
                    WordRevealText(
                        text = msg.text,
                        animate = reveal && !msg.isUser,
                        onRevealed = onRevealed,
                        color = if (msg.isUser) colors.onAccent else colors.textHigh,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

/**
 * Calm Apple Messages style typing indicator:
 * Three subtle pulsing dots in a quiet system surface bubble.
 */
@Composable
private fun AppleTypingIndicator(modifier: Modifier = Modifier) {
    val colors = Tokito.colors
    val transition = rememberInfiniteTransition(label = "dotsTransition")
    val dot1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, 0), RepeatMode.Reverse),
        label = "dot1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, 180), RepeatMode.Reverse),
        label = "dot2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, 360), RepeatMode.Reverse),
        label = "dot3"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter, vertical = Space.xs),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp))
                .background(colors.surface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.textMid.copy(alpha = dot1)))
            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.textMid.copy(alpha = dot2)))
            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.textMid.copy(alpha = dot3)))
        }
    }
}
