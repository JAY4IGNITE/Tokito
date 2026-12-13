package com.teamtokito.tokito.ui.screens

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.automation.AssistantIntentDispatcher
import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.automation.ChatContextManager
import com.teamtokito.tokito.automation.ChatPreferences
import com.teamtokito.tokito.automation.ContextWindowReport
import com.teamtokito.tokito.cactus.MirageVLM
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.db.entities.NotificationEntity
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelItem
import com.teamtokito.tokito.services.TtsEngine
import com.teamtokito.tokito.ui.components.AppMenuButton
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.ChipButton
import com.teamtokito.tokito.ui.components.IconWell
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LocalBottomChrome
import com.teamtokito.tokito.ui.components.LocalGlass
import com.teamtokito.tokito.ui.components.MarkdownMessageText
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.VoicePill
import com.teamtokito.tokito.ui.components.VoicePillMode
import com.teamtokito.tokito.ui.components.VoicePillStopReason
import com.teamtokito.tokito.ui.components.copyToClipboard
import com.teamtokito.tokito.ui.components.isGlassSupported
import com.teamtokito.tokito.ui.components.liquidGlass
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import com.teamtokito.tokito.ui.components.rememberReducedTransparency
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.LocalThemeConfig
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.vision.VisualContextExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class ChatMessage(
    val id: Int = 0,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val actionLabel: String? = null,
    val failed: Boolean = false,
    val routedModelBadge: String? = null,
    val promptTokens: Int = 0,
    val contextMaxTokens: Int = 0,
    val attachmentLabel: String? = null,
    val isStreaming: Boolean = false,
    val key: String = java.util.UUID.randomUUID().toString()
)

private data class Suggestion(val label: String, val query: String)

private fun suggestionsFor(
    context: Context,
    events: List<CapturedEvent>,
    notifications: List<NotificationEntity>,
    memories: List<Memory>,
    hasConversation: Boolean
): List<Suggestion> {
    if (hasConversation) {
        return listOf(
            Suggestion("Summarize", "summarize our conversation so far"),
            Suggestion("Action items", "what's pending"),
            Suggestion("My notes", "what do you remember about me")
        )
    }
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
        Suggestion("Remind me in 10m", "remind me to check my tasks in 10 minutes"),
        Suggestion("What can you do?", "what can you do"),
        Suggestion("Time now", "what time is it")
    )
    for (f in fallbacks) if (out.size < 3) out += f
    return out.take(3)
}

private data class Capability(val label: String, val detail: String, val icon: ImageVector, val query: String)

private val Capabilities = listOf(
    Capability("Pending tasks", "\"What's pending?\"", AppleSymbols.CheckCircle, "what's pending"),
    Capability("Save a memory", "\"Remember my goal...\"", AppleSymbols.Bookmark, "what do you remember about me"),
    Capability("Set a reminder", "\"Remind me in 30m\"", AppleSymbols.Alarm, "remind me to call mom in 30 minutes"),
    Capability("Open an app", "\"Open WhatsApp\"", AppleSymbols.OpenExternal, "open whatsapp")
)

private fun ModelItem.displayLabel(): String =
    if (isRuleBased) "Instant Mode" else name

private fun ChatHistoryEntity.toChatMessage(): ChatMessage = ChatMessage(
    id = id,
    text = message,
    isUser = role == "user",
    timestamp = timestamp,
    actionLabel = actionLabel,
    failed = failed,
    routedModelBadge = routedModelBadge,
    promptTokens = promptTokens,
    contextMaxTokens = contextMaxTokens,
    attachmentLabel = attachmentLabel
)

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
    onDeleteThread: (String) -> Unit = {},
    onDeleteMessagesFrom: (String, Long) -> Unit = { _, _ -> },
    onSaveMemory: (key: String, value: String) -> Unit = { _, _ -> },
    onOpenModelManager: () -> Unit = {},
    ttsEngine: TtsEngine? = null
) {
    val colors = Tokito.colors
    val context = LocalContext.current
    val columns = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360 ||
        androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 1 else 2
    val app = context.applicationContext as? TokitoApp
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var activeModelId by remember { mutableStateOf(ModelCatalog.getActiveModelId(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(context) {
        activeModelId = ModelCatalog.getActiveModelId(context)
        onPauseOrDispose { }
    }
    var chatSettings by remember { mutableStateOf(ChatPreferences.load(context)) }
    var showModelSwitcherSheet by remember { mutableStateOf(false) }
    var showChatHistorySheet by remember { mutableStateOf(false) }
    var showContextSheet by remember { mutableStateOf(false) }
    var switchingModel by remember { mutableStateOf(false) }
    val activeModel = remember(activeModelId) {
        ModelCatalog.getModelById(activeModelId) ?: ModelCatalog.models.first()
    }

    var activeThreadId by remember(Unit) {
        mutableStateOf(
            chatHistory.maxByOrNull { it.timestamp }
                ?.threadId?.ifBlank { ChatHistoryEntity.DEFAULT_THREAD_ID }
                ?: "thread-${System.currentTimeMillis()}"
        )
    }

    val threadEntities = remember(chatHistory, activeThreadId) {
        chatHistory
            .filter { it.threadId.ifBlank { ChatHistoryEntity.DEFAULT_THREAD_ID } == activeThreadId }
            .sortedWith(compareBy<ChatHistoryEntity> { it.timestamp }.thenBy { it.id })
    }
    val threadMessages = remember(threadEntities) {
        threadEntities.map { it.toChatMessage() }
    }

    var input by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    var showThinkingDots by remember { mutableStateOf(false) }
    var cancelRequested by remember { mutableStateOf(false) }
    var streamingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pinnedSummary by remember(activeThreadId) { mutableStateOf<String?>(null) }
    var measuredReport by remember(activeThreadId) { mutableStateOf<ContextWindowReport?>(null) }
    var pendingAttachment by remember { mutableStateOf<ChatAttachment?>(null) }
    var isScanningAttachment by remember { mutableStateOf(false) }
    var editingFromTimestamp by remember(activeThreadId) { mutableStateOf<Long?>(null) }
    var speakingTimestamp by remember { mutableStateOf<Long?>(null) }
    var inlineStatus by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    var liveFrom by remember { mutableIntStateOf(Int.MAX_VALUE) }
    var isListening by remember { mutableStateOf(false) }
    var voiceRms by remember { mutableStateOf<Float?>(null) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val liveReport = remember(threadEntities, input, activeModelId, chatSettings, pendingAttachment, measuredReport, thinking) {
        if (thinking && measuredReport != null) {
            measuredReport!!
        } else {
            ChatContextManager.estimateThreadUsage(
                history = threadEntities,
                draftInput = input,
                modelId = activeModelId,
                settings = chatSettings,
                attachment = pendingAttachment
            )
        }
    }

    fun startNewThread() {
        if (thinking) return
        activeThreadId = "thread-${System.currentTimeMillis()}"
        pinnedSummary = null
        measuredReport = null
        pendingAttachment = null
        editingFromTimestamp = null
        input = ""
    }

    fun stopDictation(clearPartial: Boolean = false) {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        isListening = false
        voiceRms = null
        if (clearPartial) input = ""
    }

    fun startDictation() {
        if (isListening) {
            stopDictation()
            return
        }
        inlineStatus = null
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                inlineStatus = "Speech recognition is not available on this phone." to true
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
                override fun onRmsChanged(rmsdB: Float) {
                    voiceRms = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { isListening = false }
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
                    if (!partial.isNullOrEmpty()) input = partial
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isListening = false
            speechRecognizer = null
            inlineStatus = "Dictation unavailable right now." to true
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) startDictation()
        else inlineStatus = "Microphone permission is required for dictation." to true
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isScanningAttachment = true
        scope.launch {
            val attachment = withContext(Dispatchers.IO) {
                extractImageAttachment(context, uri)
            }
            isScanningAttachment = false
            if (attachment != null && attachment.extractedText.isNotBlank()) {
                pendingAttachment = attachment
                haptics.confirm()
            } else {
                inlineStatus = "No readable text found in that image." to true
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopDictation()
            ttsEngine?.stop()
        }
    }

    LaunchedEffect(thinking, streamingMessage?.text) {
        showThinkingDots = false
        if (thinking && streamingMessage?.text.isNullOrEmpty()) {
            delay(220)
            if (thinking && streamingMessage?.text.isNullOrEmpty()) {
                showThinkingDots = true
            }
        }
    }

    val displayMessages = remember(threadMessages, streamingMessage) {
        val stream = streamingMessage
        if (stream != null && stream.text.isNotEmpty()) threadMessages + stream else threadMessages
    }

    LaunchedEffect(displayMessages.size, showThinkingDots, streamingMessage?.text?.length) {
        val last = listState.layoutInfo.totalItemsCount - 1
        val visible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: last
        if (displayMessages.isNotEmpty() && last >= 0 && (streamingMessage != null || last - visible <= 2)) {
            listState.animateScrollToItem(last)
        }
    }

    fun runTurn(
        query: String,
        priorHistory: List<ChatHistoryEntity>,
        threadTitleHint: String,
        attachment: ChatAttachment?,
        saveUserMessage: Boolean
    ) {
        thinking = true
        cancelRequested = false
        streamingMessage = ChatMessage(
            text = "",
            isUser = false,
            actionLabel = "Thinking",
            routedModelBadge = activeModel.displayLabel(),
            isStreaming = true
        )

        val userTs = System.currentTimeMillis()
        if (saveUserMessage) {
            liveFrom = minOf(liveFrom, threadMessages.size)
            onSaveMessage(
                ChatHistoryEntity(
                    role = "user",
                    message = query,
                    timestamp = userTs,
                    threadId = activeThreadId,
                    threadTitle = threadTitleHint,
                    attachmentLabel = attachment?.label
                )
            )
        }

        scope.launch {
            try {
                val response = dispatcher.processChatTurn(
                    query = query,
                    history = priorHistory,
                    events = events,
                    memories = memories,
                    settings = chatSettings,
                    attachment = attachment,
                    forcedSummary = pinnedSummary,
                    shouldSpeak = false,
                    onSaveMemory = { key, value -> onSaveMemory(key, value) },
                    onContextBuilt = { report -> measuredReport = report },
                    onStreamChunk = { partial ->
                        if (!cancelRequested) {
                            streamingMessage = streamingMessage?.copy(
                                text = partial,
                                actionLabel = "Streaming",
                                isStreaming = true
                            )
                        }
                    },
                    isCancelled = { cancelRequested }
                )

                val finalReport = response.contextReport ?: measuredReport
                val finalMessage = if (response.wasStoppedEarly && !streamingMessage?.text.isNullOrBlank()) {
                    streamingMessage!!.text
                } else {
                    response.message
                }

                onSaveMessage(
                    ChatHistoryEntity(
                        role = "assistant",
                        message = finalMessage,
                        timestamp = System.currentTimeMillis(),
                        threadId = activeThreadId,
                        threadTitle = threadTitleHint,
                        actionLabel = response.actionLabel,
                        routedModelBadge = response.routedModelBadge,
                        failed = !response.actionSuccess,
                        promptTokens = finalReport?.usedPromptTokens ?: 0,
                        contextMaxTokens = finalReport?.totalWindowTokens ?: 0
                    )
                )
                if (response.actionSuccess) haptics.confirm() else haptics.reject()
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                onSaveMessage(
                    ChatHistoryEntity(
                        role = "assistant",
                        message = "Something went wrong: ${e.message ?: "unknown error"}",
                        timestamp = System.currentTimeMillis(),
                        threadId = activeThreadId,
                        threadTitle = threadTitleHint,
                        actionLabel = "Error",
                        failed = true
                    )
                )
                haptics.reject()
            } finally {
                streamingMessage = null
                thinking = false
                cancelRequested = false
            }
        }
    }

    fun send(text: String) {
        val query = text.trim()
        if (query.isEmpty() || thinking) return
        inlineStatus = null
        val editCutoff = editingFromTimestamp
        val priorHistory = if (editCutoff != null) {
            onDeleteMessagesFrom(activeThreadId, editCutoff)
            threadEntities.filter { it.timestamp < editCutoff }
        } else {
            threadEntities
        }
        val attachmentToSend = pendingAttachment
        val titleHint = priorHistory.firstOrNull { it.role == "user" }?.threadTitle?.takeIf { it.isNotBlank() }
            ?: priorHistory.firstOrNull { it.role == "user" }?.message?.take(48)
            ?: query.take(48)

        input = ""
        pendingAttachment = null
        editingFromTimestamp = null
        runTurn(
            query = query,
            priorHistory = priorHistory,
            threadTitleHint = titleHint,
            attachment = attachmentToSend,
            saveUserMessage = true
        )
    }

    fun regenerateAssistantReply(assistantMsg: ChatMessage) {
        if (thinking) return
        val idx = threadEntities.indexOfFirst { it.id == assistantMsg.id && it.timestamp == assistantMsg.timestamp }
        if (idx <= 0) return
        val precedingUser = threadEntities.subList(0, idx).lastOrNull { it.role == "user" } ?: return
        val priorBeforeAssistant = threadEntities.subList(0, idx)
        onDeleteMessagesFrom(activeThreadId, assistantMsg.timestamp)
        val titleHint = threadEntities.firstOrNull { it.threadTitle.isNotBlank() }?.threadTitle ?: precedingUser.message.take(48)
        runTurn(
            query = precedingUser.message,
            priorHistory = priorBeforeAssistant,
            threadTitleHint = titleHint,
            attachment = null,
            saveUserMessage = false
        )
    }

    val idle = displayMessages.none { it.isUser }
    val suggestions = remember(events.isEmpty(), notifications.firstOrNull()?.packageName, memories.firstOrNull()?.key, !idle) {
        suggestionsFor(context, events, notifications, memories, hasConversation = !idle)
    }

    LargeTitleScaffold(
        title = "Ask",
        subtitle = { LargeTitleSubtitle("Multi-turn AI · Context-managed · On-device") },
        listState = listState,
        actions = {
            BarIconButton(
                icon = AppleSymbols.History,
                contentDescription = "Conversations",
                tint = colors.textHigh,
                onClick = { showChatHistorySheet = true }
            )
            AppMenuButton()
        },
        bottomBar = {
            val away by remember(listState) { androidx.compose.runtime.derivedStateOf {
                val info = listState.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: info.totalItemsCount) < info.totalItemsCount - 3
            } }
            Column(modifier = Modifier.fillMaxWidth()) {
                if (away && displayMessages.isNotEmpty()) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                            }
                        },
                        modifier = Modifier.padding(horizontal = Space.gutter)
                    ) {
                        Text("Jump to latest")
                    }
                } else if (displayMessages.isNotEmpty() && !WindowInsets.isImeVisible && !thinking) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = Space.gutter)
                            .padding(bottom = Space.xs),
                        horizontalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        suggestions.forEach { s ->
                            ChipButton(label = s.label, onClick = { send(s.query) })
                        }
                    }
                }
                Composer(
                    value = input,
                    onValueChange = { input = it },
                    canSend = input.isNotBlank() && !thinking,
                    isGenerating = thinking,
                    isListening = isListening,
                    isScanningAttachment = isScanningAttachment,
                    attachment = pendingAttachment,
                    editingActive = editingFromTimestamp != null,
                    voiceLevelProvider = voiceRms?.let { rms -> { rms } },
                    onClearAttachment = { pendingAttachment = null },
                    onCancelEdit = {
                        editingFromTimestamp = null
                        input = ""
                    },
                    onPickAttachment = {
                        haptics.tick()
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSend = {
                        haptics.press()
                        send(input)
                    },
                    onStopGenerating = {
                        haptics.press()
                        cancelRequested = true
                    },
                    onStartMic = {
                        val perm = android.Manifest.permission.RECORD_AUDIO
                        if (com.teamtokito.tokito.automation.PermissionChecker.hasMicPermission(context)) {
                            if (!isListening) startDictation()
                        } else {
                            audioPermissionLauncher.launch(perm)
                        }
                    },
                    onStopMic = { reason ->
                        stopDictation(clearPartial = reason == VoicePillStopReason.Cancel)
                    }
                )
            }
        }
    ) {
        item(key = "chatbot-header-controls") {
            ChatbotHeaderControls(
                activeModel = activeModel,
                report = liveReport,
                hasMessages = displayMessages.isNotEmpty() || !pinnedSummary.isNullOrBlank(),
                onOpenModelSwitcher = {
                    haptics.tick()
                    showModelSwitcherSheet = true
                },
                onOpenContextInspector = {
                    haptics.tick()
                    showContextSheet = true
                },
                onNewChat = {
                    haptics.tick()
                    startNewThread()
                }
            )
        }

        if (idle) {
            item(key = "suggestions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.xs)
                ) {
                    Text("Suggested", style = MaterialTheme.typography.labelMedium, color = colors.textMid)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        verticalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        suggestions.forEach { s -> ChipButton(label = s.label, onClick = { send(s.query) }) }
                    }
                }
            }

            item(key = "capability-grid") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.l),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    Text("Quick actions", style = MaterialTheme.typography.labelMedium, color = colors.textMid)
                    Capabilities.chunked(columns).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.s)
                        ) {
                            pair.forEach { cap ->
                                CapabilityTile(
                                    capability = cap,
                                    onClick = {
                                        haptics.tick()
                                        send(cap.query)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        inlineStatus?.let { (msg, isError) ->
            item(key = "inline-status") {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) colors.danger else colors.accentText,
                    modifier = Modifier
                        .padding(horizontal = Space.gutter, vertical = Space.xs)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }

        itemsIndexed(
            items = displayMessages,
            key = { index, msg -> if (msg.isStreaming) "streaming-$activeThreadId" else "msg-$activeThreadId-${msg.id}-${msg.timestamp}-$index" }
        ) { index, msg ->
            Bubble(
                msg = msg,
                animateIn = index >= liveFrom && !msg.isStreaming,
                isSpeaking = speakingTimestamp == msg.timestamp,
                onCopy = {
                    copyToClipboard(context, msg.text)
                    haptics.tick()
                    inlineStatus = "Copied to clipboard" to false
                },
                onCopyCode = { code ->
                    copyToClipboard(context, code)
                    haptics.tick()
                    inlineStatus = "Code copied" to false
                },
                onEditUserMessage = if (msg.isUser && !thinking) ({
                    editingFromTimestamp = msg.timestamp
                    input = msg.text
                    haptics.tick()
                }) else null,
                onRegenerate = if (!msg.isUser && !msg.isStreaming && !thinking) ({
                    haptics.tick()
                    regenerateAssistantReply(msg)
                }) else null,
                onToggleSpeak = if (!msg.isUser && !msg.isStreaming && ttsEngine != null) ({
                    haptics.tick()
                    if (speakingTimestamp == msg.timestamp) {
                        ttsEngine.stop()
                        speakingTimestamp = null
                    } else {
                        speakingTimestamp = msg.timestamp
                        ttsEngine.speak(msg.text)
                    }
                }) else null,
                modifier = Modifier.animateItem(placementSpec = Motion.standard())
            )
        }

        if (showThinkingDots) {
            item(key = "thinking-dots") {
                Box(Modifier.semantics {
                    contentDescription = "Thinking"
                    liveRegion = LiveRegionMode.Polite
                }) { AppleTypingIndicator() }
            }
        }
    }

    if (showModelSwitcherSheet) {
        ModelSwitcherSheet(
            activeModelId = activeModelId,
            isLlmLoaded = app?.extractionEngine?.isLlmLoaded() == true,
            busy = switchingModel,
            onSelectModel = { model ->
                if (switchingModel) return@ModelSwitcherSheet
                val isInstalled = ModelCatalog.isInstalled(context, model.id)
                if (isInstalled || model.isRuleBased) {
                    switchingModel = true
                    scope.launch {
                        try {
                            val path = if (model.isRuleBased) null else ModelCatalog.getModelFile(context, model.id).absolutePath
                            val loaded = app?.extractionEngine?.switchModel(path, model.name) ?: model.isRuleBased
                            if (!loaded) {
                                haptics.reject()
                                inlineStatus = "Could not load ${model.displayLabel()}. Check available memory." to true
                                return@launch
                            }
                            ModelCatalog.setActiveModelId(context, model.id)
                            activeModelId = model.id
                            haptics.confirm()
                            inlineStatus = "Active mode: ${model.displayLabel()}" to false
                        } finally {
                            switchingModel = false
                        }
                    }
                    showModelSwitcherSheet = false
                } else {
                    showModelSwitcherSheet = false
                    onOpenModelManager()
                }
            },
            onOpenModelManager = {
                showModelSwitcherSheet = false
                onOpenModelManager()
            },
            onDismiss = { showModelSwitcherSheet = false }
        )
    }

    if (showContextSheet) {
        ContextWindowSheet(
            report = liveReport,
            settings = chatSettings,
            compactedSummary = pinnedSummary,
            hasTurnsToCompact = threadEntities.size >= 4,
            onUpdateSettings = { updated ->
                chatSettings = updated
                ChatPreferences.save(context, updated)
                haptics.tick()
            },
            onCompactNow = {
                val older = if (threadEntities.size > 4) threadEntities.dropLast(4) else threadEntities
                val summary = ChatContextManager.compactHistorySummary(older)
                if (summary.isNotBlank()) {
                    pinnedSummary = summary
                    haptics.confirm()
                    inlineStatus = "Older turns compacted into context memory" to false
                }
            },
            onNewChat = { startNewThread() },
            onDismiss = { showContextSheet = false }
        )
    }

    if (showChatHistorySheet) {
        ThreadedChatHistorySheet(
            history = chatHistory,
            activeThreadId = activeThreadId,
            onSelectThread = { selectedId ->
                activeThreadId = selectedId
                pinnedSummary = null
                editingFromTimestamp = null
                input = ""
            },
            onDeleteThread = { deletedId ->
                onDeleteThread(deletedId)
                if (deletedId == activeThreadId) startNewThread()
                haptics.tick()
            },
            onNewChat = { startNewThread() },
            onClearAll = {
                onClearChatHistory()
                startNewThread()
                haptics.confirm()
            },
            onDismiss = { showChatHistorySheet = false }
        )
    }
}

@Composable
private fun ChatbotHeaderControls(
    activeModel: ModelItem,
    report: ContextWindowReport,
    hasMessages: Boolean,
    onOpenModelSwitcher: () -> Unit,
    onOpenContextInspector: () -> Unit,
    onNewChat: () -> Unit
) {
    val colors = Tokito.colors
    val contextDotColor = when {
        report.utilizationRatio >= 0.90f -> colors.danger
        report.utilizationRatio >= 0.72f -> colors.warning
        else -> colors.accent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Space.gutter)
            .padding(top = Space.xs, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        val modelInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .pressScale(modelInteraction, 0.95f)
                .clip(CircleShape)
                .background(colors.cardTranslucent)
                .border(0.5.dp, colors.cardBorder, CircleShape)
                .clickable(interactionSource = modelInteraction, indication = null, onClick = onOpenModelSwitcher)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (activeModel.isRuleBased) AppleSymbols.Bolt else AppleSymbols.Cpu,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = activeModel.displayLabel(),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textHigh,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = AppleSymbols.ChevronDown,
                contentDescription = "Switch model",
                tint = colors.textMid,
                modifier = Modifier.size(14.dp)
            )
        }

        val ctxInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .pressScale(ctxInteraction, 0.95f)
                .clip(CircleShape)
                .background(colors.cardTranslucent)
                .border(0.5.dp, colors.cardBorder, CircleShape)
                .clickable(interactionSource = ctxInteraction, indication = null, onClick = onOpenContextInspector)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(contextDotColor))
            Text(
                text = "${report.utilizationPercent}% · ${report.usedPromptTokens}/${report.totalWindowTokens}t",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMid,
                maxLines = 1
            )
        }

        if (hasMessages) {
            val newChatInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .pressScale(newChatInteraction, 0.94f)
                    .clip(CircleShape)
                    .background(colors.accentWash)
                    .border(0.5.dp, colors.accent.copy(alpha = 0.25f), CircleShape)
                    .clickable(interactionSource = newChatInteraction, indication = null, onClick = onNewChat)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = AppleSymbols.Plus,
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "New chat",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    canSend: Boolean,
    isGenerating: Boolean,
    isListening: Boolean,
    isScanningAttachment: Boolean,
    attachment: ChatAttachment?,
    editingActive: Boolean,
    voiceLevelProvider: (() -> Float)?,
    onClearAttachment: () -> Unit,
    onCancelEdit: () -> Unit,
    onPickAttachment: () -> Unit,
    onSend: () -> Unit,
    onStopGenerating: () -> Unit,
    onStartMic: () -> Unit,
    onStopMic: (VoicePillStopReason) -> Unit
) {
    val colors = Tokito.colors
    val glassConfig = LocalThemeConfig.current.glass
    val env = LocalGlass.current
    val reduced = rememberReducedTransparency()
    val useLiquidGlass = env != null && isGlassSupported() && !reduced && glassConfig.isEnabledFor(GlassComponent.COMPOSER) && !env.suspended

    val chrome = LocalBottomChrome.current
    val imeVisible = WindowInsets.isImeVisible
    val actionFill by animateColorAsState(
        targetValue = when {
            isGenerating -> colors.danger
            canSend -> colors.accentFill
            else -> colors.fill
        },
        animationSpec = Motion.standard(),
        label = "sendFill"
    )
    val actionGlyph by animateColorAsState(
        targetValue = if (isGenerating || canSend) colors.onAccent else colors.textLow,
        animationSpec = Motion.standard(),
        label = "sendGlyph"
    )

    val glassModifier = if (useLiquidGlass) {
        Modifier.liquidGlass(config = glassConfig, shape = RoundedCornerShape(26.dp), applyEdgeEffects = true)
    } else {
        Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(colors.glassFallback)
            .border(0.5.dp, colors.cardBorder, RoundedCornerShape(26.dp))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets(bottom = chrome)))
            .padding(horizontal = Space.gutter, vertical = Space.xs),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (editingActive || attachment != null || isScanningAttachment) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editingActive) {
                    ComposerBannerChip(
                        icon = AppleSymbols.Reply,
                        label = "Editing earlier turn",
                        tint = colors.accentText,
                        onClear = onCancelEdit
                    )
                }
                if (isScanningAttachment) {
                    ComposerBannerChip(
                        icon = AppleSymbols.Photo,
                        label = "Scanning image OCR…",
                        tint = colors.accent,
                        onClear = null
                    )
                } else if (attachment != null) {
                    ComposerBannerChip(
                        icon = AppleSymbols.DocText,
                        label = "${attachment.label} · ${attachment.extractedText.length} chars",
                        tint = colors.accentText,
                        onClear = onClearAttachment
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(glassModifier)
                .padding(start = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val attachInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(Space.touch)
                    .pressScale(attachInteraction, 0.9f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = attachInteraction,
                        indication = null,
                        enabled = !isGenerating && !isScanningAttachment,
                        role = Role.Button,
                        onClick = onPickAttachment
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppleSymbols.Plus,
                    contentDescription = "Attach image or document",
                    tint = if (!isGenerating) colors.textMid else colors.textLow,
                    modifier = Modifier.size(18.dp)
                )
            }

            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).padding(vertical = 13.dp, horizontal = 6.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textHigh),
                cursorBrush = SolidColor(colors.accent),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = when {
                                    isListening -> "Listening…"
                                    isGenerating -> "Generating reply…"
                                    else -> "Message Tokito"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isListening) colors.accent else colors.textMid
                            )
                        }
                        inner()
                    }
                }
            )
            if (value.isNotEmpty() && !isListening && !isGenerating) {
                Box(
                    modifier = Modifier
                        .size(Space.touch)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { onValueChange("") }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppleSymbols.ClearCircle,
                        contentDescription = "Clear text",
                        tint = colors.textLow,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = (imeVisible || isListening) && !isGenerating) {
                VoicePill(
                    listening = isListening,
                    onStart = onStartMic,
                    onStop = { reason, _ -> onStopMic(reason) },
                    accentColor = colors.accent,
                    iconColor = colors.textMid,
                    background = colors.fill,
                    size = 36.dp,
                    mode = VoicePillMode.Auto,
                    levelProvider = voiceLevelProvider,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }

            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(Space.touch)
                    .pressScale(interaction, 0.9f)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = isGenerating || canSend,
                        role = Role.Button,
                        onClick = { if (isGenerating) onStopGenerating() else onSend() }
                    )
                    .semantics { contentDescription = if (isGenerating) "Stop generating" else "Send" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(actionFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isGenerating) AppleSymbols.StopFill else AppleSymbols.ArrowUp,
                        contentDescription = null,
                        tint = actionGlyph,
                        modifier = Modifier.size(if (isGenerating) 15.dp else 18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerBannerChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClear: (() -> Unit)?
) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.cardTranslucent)
            .border(0.5.dp, colors.cardBorder, CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textHigh,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 220.dp)
        )
        if (onClear != null) {
            Icon(
                imageVector = AppleSymbols.ClearCircle,
                contentDescription = "Remove",
                tint = colors.textLow,
                modifier = Modifier.size(15.dp).clickable(onClick = onClear)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CapabilityTile(
    capability: Capability,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    val specularStroke = Brush.verticalGradient(
        0f to colors.specular.copy(alpha = if (colors.isDark) 0.28f else 0.72f),
        0.55f to colors.cardBorder,
        1f to colors.cardBorder.copy(alpha = 0.25f)
    )
    Column(
        modifier = modifier
            .pressScale(interaction, 0.96f)
            .clip(shape)
            .background(colors.cardTranslucent)
            .border(0.75.dp, specularStroke, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconWell(icon = capability.icon, tint = colors.accent, size = 32.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = capability.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textHigh,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = capability.detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    msg: ChatMessage,
    animateIn: Boolean,
    isSpeaking: Boolean,
    onCopy: () -> Unit,
    onCopyCode: (String) -> Unit,
    onEditUserMessage: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onToggleSpeak: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val shown = remember { MutableTransitionState(reduce || !animateIn).apply { targetState = true } }
    val origin = if (msg.isUser) TransformOrigin(1f, 1f) else TransformOrigin(0f, 1f)
    val big = 22.dp
    val tail = 6.dp
    val bubbleShape = RoundedCornerShape(big, big, if (msg.isUser) tail else big, if (msg.isUser) big else tail)
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter, vertical = Space.xs),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(Motion.fade(160)) + scaleIn(Motion.standard(), initialScale = 0.9f, transformOrigin = origin)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (msg.isUser) 300.dp else 336.dp)
                    .pressScale(interaction, 0.985f)
                    .clip(bubbleShape)
                    .background(if (msg.isUser) colors.accentFill else colors.cardTranslucent)
                    .then(
                        if (!msg.isUser) {
                            Modifier.border(
                                width = 0.75.dp,
                                brush = Brush.verticalGradient(
                                    0f to colors.specular.copy(alpha = if (colors.isDark) 0.25f else 0.72f),
                                    0.6f to colors.cardBorder,
                                    1f to colors.cardBorder.copy(alpha = 0.25f)
                                ),
                                shape = bubbleShape
                            )
                        } else Modifier
                    )
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onEditUserMessage?.invoke() },
                        onLongClick = onCopy
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp)
            ) {
                if (!msg.isUser) {
                    Row(
                        modifier = Modifier.padding(bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (msg.failed) colors.warning else colors.accent)
                        )
                        Text(
                            text = msg.actionLabel ?: msg.routedModelBadge ?: "Tokito",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (msg.failed) colors.warning else colors.accentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (!msg.attachmentLabel.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(AppleSymbols.DocText, contentDescription = null, tint = colors.onAccent.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
                        Text(
                            text = msg.attachmentLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onAccent.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (msg.isUser) {
                    Text(
                        text = msg.text,
                        color = colors.onAccent,
                        style = MaterialTheme.typography.bodyLarge
                    )
                } else {
                    val displayBody = if (msg.isStreaming) "${msg.text} ▍" else msg.text
                    MarkdownMessageText(
                        text = displayBody,
                        textColor = colors.textHigh,
                        style = MaterialTheme.typography.bodyLarge,
                        onCopyCode = onCopyCode
                    )
                }
            }
        }

        if (!msg.isUser && !msg.isStreaming) {
            Row(
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MessageActionIcon(
                    icon = AppleSymbols.Copy,
                    label = "Copy",
                    tint = colors.textMid,
                    onClick = onCopy
                )
                if (onRegenerate != null) {
                    MessageActionIcon(
                        icon = AppleSymbols.ArrowCounterClockwise,
                        label = "Regenerate",
                        tint = colors.textMid,
                        onClick = onRegenerate
                    )
                }
                if (onToggleSpeak != null) {
                    MessageActionIcon(
                        icon = if (isSpeaking) AppleSymbols.StopFill else AppleSymbols.Speaker,
                        label = if (isSpeaking) "Stop" else "Read",
                        tint = if (isSpeaking) colors.accentText else colors.textMid,
                        onClick = onToggleSpeak
                    )
                }
                if (msg.promptTokens > 0 && msg.contextMaxTokens > 0) {
                    Text(
                        text = "${msg.promptTokens}/${msg.contextMaxTokens}t",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textLow
                    )
                }
            }
        } else if (msg.isUser && onEditUserMessage != null) {
            Row(
                modifier = Modifier.padding(top = 3.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap to edit",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textLow,
                    modifier = Modifier.clickable(onClick = onEditUserMessage)
                )
            }
        }
    }
}

@Composable
private fun MessageActionIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(13.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun AppleTypingIndicator(modifier: Modifier = Modifier) {
    val colors = Tokito.colors
    if (rememberReducedMotion()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = Space.gutter, vertical = Space.xs),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "Thinking…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid
            )
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "dotsTransition")
    val dot1 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(550, 0), RepeatMode.Reverse), label = "dot1")
    val dot2 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(550, 180), RepeatMode.Reverse), label = "dot2")
    val dot3 by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(550, 360), RepeatMode.Reverse), label = "dot3")
    val shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter, vertical = Space.xs),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(colors.cardTranslucent)
                .border(0.5.dp, colors.cardBorder, shape)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.textMid.copy(alpha = dot1)))
            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.textMid.copy(alpha = dot2)))
            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.textMid.copy(alpha = dot3)))
        }
    }
}

private suspend fun extractImageAttachment(context: Context, uri: Uri): ChatAttachment? {
    val bitmap = runCatching {
        val raw: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > 1600) {
                    val sample = (maxSide + 1599) / 1600
                    decoder.setTargetSampleSize(sample)
                }
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: return null
        }
        raw
    }.getOrNull() ?: return null

    return try {
        val extracted = VisualContextExtractor.extractVisualText(bitmap)
        val fraudReport = MirageVLM.detectVisualFraud(context, bitmap)
        val label = uri.lastPathSegment?.substringAfterLast('/')?.take(28)?.ifBlank { "Image" } ?: "Image"
        val warning = fraudReport
            ?.takeIf { it.isFraudSuspected && it.indicators.isNotEmpty() }
            ?.indicators
            ?.joinToString(", ")
        ChatAttachment(label = label, extractedText = extracted, sourceType = "Image OCR", warning = warning)
    } finally {
        runCatching { bitmap.recycle() }
    }
}
