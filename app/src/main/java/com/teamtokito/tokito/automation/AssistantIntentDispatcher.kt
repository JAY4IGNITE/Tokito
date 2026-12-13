package com.teamtokito.tokito.automation

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.security.findActivity
import com.teamtokito.tokito.services.TtsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AssistantResponse(
    val message: String,
    val spokenText: String = message,
    val actionType: ActionCategory = ActionCategory.CONVERSATION,
    val actionSuccess: Boolean = true,
    val actionLabel: String? = null,
    val routedModelName: String? = null,
    val routedModelBadge: String? = null,
    val contextReport: ContextWindowReport? = null,
    val wasStoppedEarly: Boolean = false
)

enum class ActionCategory {
    APP_LAUNCH,
    DEVICE_CONTROL,
    TASK_SCHEDULE,
    TYPING,
    CONVERSATION
}

/**
 * Intelligent Assistant Intent Dispatcher.
 * Translates natural speech and chat into concrete Android actions, app launches,
 * deep file discoveries (including files from long ago), system controls, and spoken TTS feedback.
 *
 * When an [ActionExecutor] is supplied, reminders are created through it and every device
 * action is written to the automation audit log (the "Actions" screen).
 */
class AssistantIntentDispatcher(
    private val context: Context,
    private val appLauncher: AppLauncher,
    private val ttsEngine: TtsEngine,
    private val actionExecutor: ActionExecutor? = null
) {
    private val tag = "TokitoDispatcher"

    private val prefixRegex = Regex("^(hey tokito|ok tokito|tokito|please|can you|could you)[,\\s]*", RegexOption.IGNORE_CASE)

    suspend fun processQuery(
        query: String,
        events: List<CapturedEvent> = emptyList(),
        memories: List<Memory> = emptyList(),
        shouldSpeak: Boolean = false,
        capturedFrame: Bitmap? = null
    ): AssistantResponse = processChatTurn(
        query = query,
        history = emptyList(),
        events = events,
        memories = memories,
        shouldSpeak = shouldSpeak,
        capturedFrame = capturedFrame
    )

    suspend fun processChatTurn(
        query: String,
        history: List<ChatHistoryEntity> = emptyList(),
        events: List<CapturedEvent> = emptyList(),
        memories: List<Memory> = emptyList(),
        settings: ChatSettings = ChatPreferences.load(context),
        attachment: ChatAttachment? = null,
        forcedSummary: String? = null,
        shouldSpeak: Boolean = false,
        capturedFrame: Bitmap? = null,
        onSaveMemory: (suspend (key: String, value: String) -> Unit)? = null,
        onContextBuilt: ((ContextWindowReport) -> Unit)? = null,
        onStreamChunk: ((String) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): AssistantResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        // Strip the wake-word/politeness prefix from the ORIGINAL text so that commands which
        // need the user's casing ("type Hello Ravi") slice the same string we matched on.
        val cleaned = trimmed.replace(prefixRegex, "").trim()
        val lower = cleaned.lowercase()
        Log.d(tag, "Processing query: '$trimmed' (cleaned: '$lower', historyTurns=${history.size})")

        val app = context.applicationContext as? TokitoApp
        val engine = app?.extractionEngine
        val routing = com.teamtokito.tokito.models.SmartModelRouter.route(context, cleaned)

        fun reply(
            message: String,
            spoken: String = message,
            type: ActionCategory = ActionCategory.CONVERSATION,
            success: Boolean = true,
            label: String? = null,
            modelName: String? = routing.targetModel.name,
            modelBadge: String? = routing.useCase.badge,
            contextReport: ContextWindowReport? = null,
            wasStoppedEarly: Boolean = false
        ): AssistantResponse {
            if (shouldSpeak) ttsEngine.speak(spoken)
            return AssistantResponse(
                message = message,
                spokenText = spoken,
                actionType = type,
                actionSuccess = success,
                actionLabel = label,
                routedModelName = modelName,
                routedModelBadge = modelBadge,
                contextReport = contextReport,
                wasStoppedEarly = wasStoppedEarly
            )
        }

        if (lower.isBlank()) {
            return@withContext reply("I didn't catch that. Please say or type a question or command.", success = false, label = "Assistant")
        }

        // 1. Reminders: "remind me to call mom in 30 minutes", "set a reminder at 5 pm to submit the deck"
        if (Regex("^(remind me|set (a )?reminder|reminder)\\b").containsMatchIn(lower)) {
            return@withContext handleReminder(cleaned) { m, s, t, ok, lbl ->
                reply(m, s, t, ok, lbl)
            }
        }

        // 6.5. WhatsApp Message Automation with LAYA Decision Engine
        val isWhatsAppMsg = Regex("(?i)(?:send (?:a )?whatsapp (?:message )?to|whatsapp|message on whatsapp to)\\s+(.+?)(?:\\s+(?:saying|that|with message|with text|:)\\s*(.*)|$)").find(cleaned)
        if (isWhatsAppMsg != null) {
            val recipient = isWhatsAppMsg.groupValues[1].trim()
            val messageText = isWhatsAppMsg.groupValues[2].trim().ifBlank { "Hi" }
            val ok = DeviceAutomator.automateWhatsAppSend(context, recipient, messageText)
            return@withContext reply(
                message = "Sending WhatsApp message to $recipient: \"$messageText\"",
                spoken = "Sending message to $recipient on WhatsApp.",
                type = ActionCategory.APP_LAUNCH,
                success = ok,
                label = "WhatsApp Automation"
            )
        }

        // 6.6. Scroll Screen Automation
        if (Regex("(?i)\\bscroll (down|up|forward|back)\\b").containsMatchIn(lower)) {
            val forward = !lower.contains("up") && !lower.contains("back")
            val scrolled = DeviceAutomator.scroll(forward)
            return@withContext reply(
                message = if (scrolled) "Scrolled ${if (forward) "down" else "up"}." else "No scrollable content found.",
                type = ActionCategory.DEVICE_CONTROL,
                success = scrolled,
                label = "Scroll Automation"
            )
        }

        // 6.7. Tap / Click On-Screen Automation
        val clickMatch = Regex("(?i)^(?:click|tap)(?: on)?\\s+(.+)$").find(lower)
        if (clickMatch != null) {
            val target = clickMatch.groupValues[1].trim()
            val clicked = DeviceAutomator.clickByText(target)
            return@withContext reply(
                message = if (clicked) "Tapped on \"$target\"." else "Couldn't find \"$target\" on screen.",
                type = ActionCategory.DEVICE_CONTROL,
                success = clicked,
                label = "Tap Automation"
            )
        }

        // 6.8. System Navigation (Back / Home)
        if (lower == "go back" || lower == "press back" || lower == "back") {
            val ok = DeviceAutomator.pressBack()
            return@withContext reply(
                message = if (ok) "Navigated back." else "Back navigation not available.",
                type = ActionCategory.DEVICE_CONTROL,
                success = ok,
                label = "Back Action"
            )
        }
        if (lower == "go home" || lower == "press home") {
            val ok = DeviceAutomator.pressHome()
            return@withContext reply(
                message = if (ok) "Navigated to home screen." else "Home navigation not available.",
                type = ActionCategory.DEVICE_CONTROL,
                success = ok,
                label = "Home Action"
            )
        }

        // 6.9. Screen Unlock Automation
        if (lower.contains("unlock screen") || lower.contains("unlock phone") || lower == "unlock") {
            val act = context.findActivity()
            if (act != null) {
                KeyguardUnlocker.unlock(act)
                return@withContext reply(
                    message = "Dismissing screen keyguard.",
                    type = ActionCategory.DEVICE_CONTROL,
                    success = true,
                    label = "Unlock Screen"
                )
            }
        }

        // 7. App Launching Intent: "open whatsapp", "launch youtube", "open camera", "open ..."
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("start ") || lower.startsWith("go to ")) {
            val appResult = appLauncher.launch(lower)
            actionExecutor?.recordExternal(
                ActionId.OPEN_APP,
                mapOf("query" to lower, "app" to (appResult.appName ?: "")),
                appResult.success,
                appResult.message
            )
            val speech = if (appResult.success) appResult.message else "I couldn't find that app on your phone."
            return@withContext reply(appResult.message, speech, ActionCategory.APP_LAUNCH, appResult.success, appResult.appName ?: "App")
        }

        // 8. Typing Action: "type ..."
        if (lower.startsWith("type ")) {
            val textToType = cleaned.substring(5).trim() // Keep original casing
            if (textToType.isNotEmpty()) {
                val a11yService = com.teamtokito.tokito.services.TokitoAccessibilityService.instance
                return@withContext if (a11yService != null) {
                    a11yService.typeTextGlobal(textToType)
                    reply(
                        "Switch to the app you want to type in within 10 seconds. I'll type: \"$textToType\"",
                        "Switch to the app where you want this typed. I'll type it there.",
                        ActionCategory.TYPING,
                        true,
                        "Typing Action"
                    )
                } else {
                    reply(
                        "Accessibility service is not enabled. Enable Tokito in Settings > Accessibility to let me type.",
                        "Accessibility service is not enabled. I cannot type right now.",
                        ActionCategory.TYPING,
                        false,
                        "Typing Failed"
                    )
                }
            }
        }

        if (Regex("\\b(flashlight|flash light|torch)\\b").containsMatchIn(lower) ||
            Regex("\\bflash\\s+(on|off|stop|disable|enable)\\b").containsMatchIn(lower)
        ) {
            val turnOff = Regex("\\b(off|stop|disable)\\b").containsMatchIn(lower)
            val turnOn = Regex("\\b(on|enable)\\b").containsMatchIn(lower)
            val params = when {
                turnOff && !turnOn -> mapOf("on" to "false")
                turnOn && !turnOff -> mapOf("on" to "true")
                else -> emptyMap()
            }
            val result = actionExecutor?.execute(ActionId.TOGGLE_FLASHLIGHT, params)
                ?: ActionResult(false, "Flashlight control is unavailable.")
            return@withContext reply(result.message, type = ActionCategory.DEVICE_CONTROL, success = result.success, label = "Flashlight")
        }

        // Live Camera Vision Processing (Cactus Mirage VLM + VisualContextExtractor + Active LLM)
        if (capturedFrame != null) {
            val visualText = com.teamtokito.tokito.vision.VisualContextExtractor.extractVisualText(capturedFrame)
            val fraudReport = com.teamtokito.tokito.cactus.MirageVLM.detectVisualFraud(context, capturedFrame)
            Log.d(tag, "Captured visual frame text: '$visualText', fraudSuspected=${fraudReport.isFraudSuspected}")

            val hasLlm = engine != null
            val baseAnswer = if (hasLlm && visualText.isNotBlank()) {
                val prompt = "You are looking at an image or document through the camera. Extracted visible text: \"$visualText\". User question: \"$cleaned\". Provide a direct, natural, spoken answer."
                val llmResp = engine.generateChatResponse(prompt)
                if (!llmResp.isNullOrBlank()) llmResp else com.teamtokito.tokito.vision.VisualContextExtractor.synthesizeVisualResponse(cleaned, visualText)
            } else {
                com.teamtokito.tokito.vision.VisualContextExtractor.synthesizeVisualResponse(cleaned, visualText)
            }
            val visionAnswer = if (fraudReport.isFraudSuspected && fraudReport.indicators.isNotEmpty()) {
                "$baseAnswer\nWarning: ${fraudReport.indicators.joinToString(", ")}"
            } else {
                baseAnswer
            }

            return@withContext reply(
                message = visionAnswer,
                spoken = visionAnswer,
                type = ActionCategory.CONVERSATION,
                success = true,
                label = "Live Vision",
                modelName = "Mirage VLM",
                modelBadge = "Mirage VLM · Live Vision"
            )
        }

        val activeModelId = ModelCatalog.getActiveModelId(context)
        val hasInstalledLlm = ModelCatalog.getActiveModelPath(context) != null

        // Remember / save a personal fact directly from chat: "remember my locker pin is 1234"
        if (onSaveMemory != null) {
            parseRememberFact(cleaned)?.let { (factKey, factValue) ->
                onSaveMemory(factKey, factValue)
                return@withContext reply(
                    message = "Saved to your memory: **$factKey** -> `$factValue`.",
                    spoken = "Saved $factKey to your memory.",
                    label = "Saved Memory",
                    modelBadge = "Memory · Instant"
                )
            }
        }

        // Fast deterministic answers that should always work offline & instantaneously
        if (asksForTimeOrDate(cleaned)) {
            val now = Date()
            val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
            val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(now)
            val answer = "It is **$timeStr** on **$dateStr**."
            return@withContext reply(
                message = answer,
                spoken = "It is $timeStr on $dateStr.",
                label = "Time & Date",
                modelBadge = "Instant · Clock"
            )
        }

        matchSavedFact(cleaned, memories)?.let { fact ->
            val msg = describeSavedFact(fact)
            return@withContext reply(
                message = msg,
                spoken = msg,
                label = "Saved Memory",
                modelBadge = "Memory · Instant"
            )
        }

        evaluateQuickMath(cleaned)?.let { mathAnswer ->
            return@withContext reply(
                message = mathAnswer,
                spoken = mathAnswer,
                label = "Calculator",
                modelBadge = "Instant · Math"
            )
        }

        // Grounded multi-turn streaming LLM path when an on-device LLM is available (or LAYA active)
        if (engine != null && (hasInstalledLlm || activeModelId == ModelCatalog.ID_LAYA)) {
            if (hasInstalledLlm) {
                val streamOutcome = engine.streamContextualChatResponse(
                    query = cleaned,
                    history = history,
                    events = events,
                    memories = memories,
                    settings = settings,
                    attachment = attachment,
                    forcedSummary = forcedSummary,
                    onContextBuilt = onContextBuilt,
                    onPartial = onStreamChunk,
                    isCancelled = isCancelled
                )
                val activeLabel = ModelCatalog.getModelById(activeModelId)?.name ?: "On-Device LLM"
                val report = streamOutcome.report
                val ctxBadge = report?.let { "${activeLabel} · ${it.usedPromptTokens}/${it.totalWindowTokens}t" } ?: activeLabel
                if (!streamOutcome.text.isNullOrBlank()) {
                    return@withContext reply(
                        message = streamOutcome.text,
                        spoken = streamOutcome.text,
                        label = if (streamOutcome.wasStoppedEarly) "Stopped" else "AI",
                        modelName = activeLabel,
                        modelBadge = ctxBadge,
                        contextReport = report,
                        wasStoppedEarly = streamOutcome.wasStoppedEarly
                    )
                }
            } else {
                // LAYA Decision Engine mode (without a heavy LLM installed)
                val instantAnswer = handleOfflineAssistantIntent(cleaned, history, events, memories, attachment)
                if (instantAnswer != null) {
                    val report = ChatContextManager.estimateThreadUsage(history, cleaned, activeModelId, settings, attachment)
                    onContextBuilt?.invoke(report)
                    return@withContext reply(instantAnswer, label = "Instant", contextReport = report)
                }
                val layaAnswer = engine.generateChatResponse(
                    query = cleaned,
                    contextEvents = events,
                    memoryFacts = memories.map { it.key to it.value }
                )
                if (!layaAnswer.isNullOrBlank()) {
                    val report = ChatContextManager.estimateThreadUsage(history, cleaned, activeModelId, settings, attachment)
                    onContextBuilt?.invoke(report)
                    return@withContext reply(layaAnswer, label = "LAYA", contextReport = report)
                }
            }
        }

        // Rich offline Instant Mode & contextual fallback (works even with zero downloaded GGUF/Task models)
        val offlineReport = ChatContextManager.estimateThreadUsage(history, cleaned, activeModelId, settings, attachment)
        onContextBuilt?.invoke(offlineReport)

        handleOfflineAssistantIntent(cleaned, history, events, memories, attachment)?.let { offlineAnswer ->
            return@withContext reply(
                message = offlineAnswer,
                spoken = offlineAnswer,
                label = if (attachment != null) "Attachment OCR" else "Instant Mode",
                modelName = "Instant Mode",
                modelBadge = "Instant · ${offlineReport.includedTurns}/${offlineReport.totalTurns} turns",
                contextReport = offlineReport
            )
        }

        // Unhandled open-ended question when no LLM is downloaded or generation failed
        Log.w(tag, "No model answer available for: $lower")
        val activeModelName = ModelCatalog.getModelById(activeModelId)?.name ?: "Instant Mode"
        val fallback = if (!hasInstalledLlm) {
            """
            I'm currently in **Instant Mode** without a downloaded on-device LLM, so open-ended chat generation isn't loaded yet.

            Right now I can still help immediately with:
            - **Device actions**: `"open whatsapp"`, `"turn on flashlight"`, `"remind me in 20 minutes"`
            - **Your data**: `"what's pending"`, `"remember my Wi-Fi password is ..."`
            - **Attachments**: attach a photo/document using **+** to extract text
            - **Quick math & clock**: `"18% of 450"`, `"what time is it"`

            To unlock full multi-turn AI chat and streaming replies, tap the **model chip above** and download **Qwen 2.5 0.5B** or **Gemma**.
            """.trimIndent()
        } else {
            "$activeModelName could not generate a reply for that prompt right now. Try adjusting your Context Window or starting a new chat."
        }
        reply(fallback, success = false, label = "AI Unavailable", contextReport = offlineReport)
    }

    private fun handleOfflineAssistantIntent(
        cleaned: String,
        history: List<ChatHistoryEntity>,
        events: List<CapturedEvent>,
        memories: List<Memory>,
        attachment: ChatAttachment?
    ): String? {
        val lower = cleaned.lowercase().trim()

        if (attachment != null && attachment.extractedText.isNotBlank()) {
            val synthesized = com.teamtokito.tokito.vision.VisualContextExtractor.synthesizeVisualResponse(
                query = cleaned,
                extractedText = attachment.extractedText
            )
            val extra = if (attachment.warning != null) "\n\n**Warning:** ${attachment.warning}" else ""
            return "**From ${attachment.label}:**\n$synthesized$extra"
        }

        if (Regex("^(hi|hello|hey|good morning|good afternoon|good evening|namaste)\\b[!.?\\s]*$", RegexOption.IGNORE_CASE).matches(lower)) {
            val pendingCount = events.count { it.status != "done" }
            val extra = if (pendingCount > 0) " You currently have **$pendingCount pending task${if (pendingCount == 1) "" else "s"}**." else ""
            return "Hey! I'm **Tokito**, running privately on your phone.$extra Ask me about your tasks, saved notes, math, reminders, or attach an image to inspect."
        }

        if (Regex("\\b(thanks|thank you|thx)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
            return "Anytime! Let me know if you need anything else."
        }

        if (Regex("\\b(what can you do|help|capabilities|features)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
            return """
                Here's what I can do on this device:
                - **Multi-turn AI chat** with context window controls, custom instructions, and streaming replies (when an on-device model is active)
                - **Tasks & Commitments**: `"what's pending?"`, `"urgent tasks"`
                - **Personal Memory**: `"remember my locker pin is 4521"`, `"what is my branch?"`
                - **Reminders & Apps**: `"remind me in 15 minutes"`, `"open whatsapp"`, `"turn on flashlight"`
                - **Image / Document OCR**: tap **+** to attach a photo and ask questions about it
            """.trimIndent()
        }

        if (Regex("\\b(pending|tasks?|commitments?|agenda|todo|to-do|schedule|urgent)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
            val active = events.filter { it.status != "done" }
            if (active.isEmpty()) return "You're all caught up — no pending tasks or commitments right now."
            val urgentOnly = lower.contains("urgent")
            val subset = if (urgentOnly) active.filter { it.urgency.equals("High", ignoreCase = true) }.ifEmpty { active } else active
            return buildString {
                append(if (urgentOnly) "**Urgent & Active Tasks (${subset.size}):**\n" else "**Pending Tasks (${subset.size}):**\n")
                subset.take(6).forEach { ev ->
                    val what = ev.extractedWhat?.takeIf { it.isNotBlank() } ?: "Task"
                    val due = ev.extractedWhen?.takeIf { it.isNotBlank() } ?: "No due date"
                    val urg = ev.urgency?.takeIf { it.isNotBlank() } ?: "Low"
                    append("- **$what** · $due *($urg)*\n")
                }
            }.trim()
        }

        if (Regex("\\b(what do you remember|show my notes|my memories|about me)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
            if (memories.isEmpty()) return "You don't have any saved notes yet. Say something like `remember my exam room is 304`."
            return buildString {
                append("**Saved Notes (${memories.size}):**\n")
                memories.take(8).forEach { m -> append("- **${m.key}**: ${m.value}\n") }
            }.trim()
        }

        // Contextual follow-up support even in Instant Mode using previous turns in the thread
        if (Regex("^(summarize|recap|what did i ask|repeat|explain more)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) && history.isNotEmpty()) {
            val summary = ChatContextManager.compactHistorySummary(history)
            if (summary.isNotBlank()) return "**Thread recap:** $summary"
        }

        return null
    }

    private fun parseRememberFact(text: String): Pair<String, String>? {
        val m = Regex(
            "(?i)^(?:remember(?: that)?|save(?: note| fact)?(?: that)?|note that)\\s+(.+?)\\s+(?:is|are|=|:)\\s+(.+)$"
        ).find(text.trim()) ?: return null
        val key = m.groupValues[1].trim().replaceFirstChar { it.uppercase() }.take(60)
        val value = m.groupValues[2].trim().trimEnd('.', '!').take(160)
        return if (key.length >= 2 && value.isNotBlank()) key to value else null
    }

    private fun evaluateQuickMath(query: String): String? {
        val pct = Regex("(?i)^(?:what is|calculate|calc)?\\s*(\\d+(?:\\.\\d+)?)%\\s+of\\s+(\\d+(?:\\.\\d+)?)\\s*\\??$").find(query.trim())
        if (pct != null) {
            val p = pct.groupValues[1].toDoubleOrNull() ?: return null
            val base = pct.groupValues[2].toDoubleOrNull() ?: return null
            val res = (p / 100.0) * base
            val formatted = if (res % 1.0 == 0.0) res.toLong().toString() else "%.4f".format(Locale.US, res).trimEnd('0').trimEnd('.')
            return "${pct.groupValues[1]}% of ${pct.groupValues[2]} is **$formatted**."
        }
        val exprMatch = Regex("(?i)^(?:what is|calculate|eval|compute)?\\s*([0-9+(.-][0-9+\\-*/().\\s]{1,40})\\s*\\??$").find(query.trim()) ?: return null
        val expr = exprMatch.groupValues[1].replace("\\s+".toRegex(), "")
        if (!expr.any { it == '+' || it == '-' || it == '*' || it == '/' }) return null
        val value = evalSimpleExpression(expr) ?: return null
        val formatted = if (value % 1.0 == 0.0) value.toLong().toString() else "%.4f".format(Locale.US, value).trimEnd('0').trimEnd('.')
        return "`$expr` = **$formatted**"
    }

    private fun evalSimpleExpression(expr: String): Double? {
        var pos = 0
        fun peek(): Char? = expr.getOrNull(pos)
        fun parseExpr(): Double? {
            fun parseFactor(): Double? {
                if (peek() == '(') {
                    pos++
                    val inside = parseExpr() ?: return null
                    if (peek() != ')') return null
                    pos++
                    return inside
                }
                val start = pos
                if (peek() == '-') pos++
                while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
                if (pos == start) return null
                return expr.substring(start, pos).toDoubleOrNull()
            }
            fun parseTerm(): Double? {
                var v = parseFactor() ?: return null
                while (peek() == '*' || peek() == '/') {
                    val op = expr[pos++]
                    val rhs = parseFactor() ?: return null
                    v = if (op == '*') v * rhs else if (rhs != 0.0) v / rhs else return null
                }
                return v
            }
            var left: Double = parseTerm() ?: return null
            while (peek() == '+' || peek() == '-') {
                val op = expr[pos++]
                val rhs = parseTerm() ?: return null
                left = if (op == '+') left + rhs else left - rhs
            }
            return left
        }
        val result = parseExpr() ?: return null
        return if (pos == expr.length && result.isFinite()) result else null
    }

    // ------------------------------------------------------------------------------------
    // Reminders
    // ------------------------------------------------------------------------------------

    internal data class ParsedReminder(val title: String, val triggerTime: Long)

    private suspend fun handleReminder(
        cleaned: String,
        reply: (String, String, ActionCategory, Boolean, String?) -> AssistantResponse
    ): AssistantResponse {
        val parsed = parseReminder(cleaned)
        if (parsed == null) {
            val msg = "When should I remind you? Say something like \"Remind me to call mom in 30 minutes\" or \"Remind me at 5 pm to submit the deck\"."
            return reply(msg, msg, ActionCategory.TASK_SCHEDULE, false, "Reminder")
        }
        val executor = actionExecutor
        if (executor == null) {
            val msg = "Reminders are not available right now."
            return reply(msg, msg, ActionCategory.TASK_SCHEDULE, false, "Reminder")
        }
        val result = executor.execute(
            ActionId.CREATE_REMINDER,
            mapOf("title" to parsed.title, "triggerTime" to parsed.triggerTime.toString()),
            userConfirmed = true // the spoken/typed command is the confirmation
        )
        val whenText = SimpleDateFormat("h:mm a, EEE d MMM", Locale.getDefault()).format(Date(parsed.triggerTime))
        val msg = if (result.success) "Reminder set for $whenText: ${parsed.title}" else "Couldn't set the reminder: ${result.message}"
        return reply(msg, msg, ActionCategory.TASK_SCHEDULE, result.success, "Reminder")
    }

    /**
     * Understands "in N minutes/hours/seconds", "at 5", "at 5:30 pm", "tomorrow at 9", "at 17:00".
     * Returns null when no time could be found.
     */
    internal fun parseReminder(text: String, nowMillis: Long = System.currentTimeMillis()): ParsedReminder? {
        var body = text.replace(
            Regex("^(remind me to|remind me|set a reminder to|set a reminder for|set a reminder|set reminder to|set reminder|reminder to|reminder)\\b[,\\s]*", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        var trigger: Long? = null

        // Relative: "in 30 minutes", "in an hour", "in 2 hrs"
        val rel = Regex("\\bin\\s+(\\d+|a|an|one|two|three|four|five|ten|fifteen|twenty|thirty|forty five|forty-five)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)\\b", RegexOption.IGNORE_CASE).find(body)
        if (rel != null) {
            val n = when (rel.groupValues[1].lowercase()) {
                "a", "an", "one" -> 1; "two" -> 2; "three" -> 3; "four" -> 4; "five" -> 5; "ten" -> 10
                "fifteen" -> 15; "twenty" -> 20; "thirty" -> 30; "forty five", "forty-five" -> 45
                else -> rel.groupValues[1].toIntOrNull() ?: 0
            }
            val unit = rel.groupValues[2].lowercase()
            val ms = when {
                unit.startsWith("sec") -> n * 1_000L
                unit.startsWith("min") -> n * 60_000L
                else -> n * 3_600_000L
            }
            if (n > 0) {
                trigger = nowMillis + ms
                body = body.replace(rel.value, " ")
            }
        }

        // Absolute: "at 5", "at 5:30 pm", "tomorrow at 9am", "5 pm tomorrow"
        if (trigger == null) {
            val abs = Regex("\\b(tomorrow\\s+)?(?:at\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?|(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.))(\\s+tomorrow)?\\b", RegexOption.IGNORE_CASE).find(body)
            if (abs != null) {
                val g = abs.groupValues
                val hourStr = g[2].ifBlank { g[5] }
                val minStr = g[3].ifBlank { g[6] }
                val ampm = g[4].ifBlank { g[7] }.lowercase().replace(".", "")
                val tomorrow = g[1].isNotBlank() || g[8].isNotBlank()
                var hour = hourStr.toIntOrNull() ?: -1
                val minute = minStr.toIntOrNull() ?: 0
                if (hour in 0..23 && minute in 0..59) {
                    if (ampm == "pm" && hour < 12) hour += 12
                    if (ampm == "am" && hour == 12) hour = 0
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = nowMillis
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (tomorrow) cal.add(Calendar.DAY_OF_YEAR, 1)
                    // "at 5" said at 15:00 with no am/pm means 17:00, not tomorrow 05:00
                    if (!tomorrow && ampm.isBlank() && cal.timeInMillis <= nowMillis && hour < 12) {
                        cal.add(Calendar.HOUR_OF_DAY, 12)
                    }
                    if (cal.timeInMillis <= nowMillis) cal.add(Calendar.DAY_OF_YEAR, 1)
                    trigger = cal.timeInMillis
                    body = body.replace(abs.value, " ")
                }
            }
        }

        if (trigger == null) return null

        val title = body
            .replace(Regex("\\b(tomorrow|today|tonight)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("^\\s*(to|that|about)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.', '-', ':')
            .ifBlank { "Reminder" }
            .take(120)
        return ParsedReminder(title, trigger)
    }
}

private val TIME_WORD_TOKENS = setOf("time", "date", "day")
private val MEMORY_STOP_WORDS = setOf("my", "the", "a", "an", "is", "are", "was", "were", "what", "who", "tell", "me")

internal fun asksForTimeOrDate(query: String): Boolean {
    val lower = query.lowercase().replace("'", "").trim()
    if (lower.isBlank()) return false
    if (lower.contains("remind ") || lower.startsWith("next time") || lower.contains("open ")) return false
    if (Regex("^(what|whats)\\s+(time|the time|day|the date)\\b").containsMatchIn(lower)) return true
    if (Regex("\\b(current time|todays date|today date|tell me the time)\\b").containsMatchIn(lower)) return true
    val words = Regex("[a-z]+").findAll(lower).map { it.value }.toList()
    return words.isNotEmpty() &&
        words.any { it in TIME_WORD_TOKENS } &&
        words.all { it in setOf("time", "date", "day", "is", "it", "now", "the", "whats", "what", "today", "todays", "current") }
}

internal fun matchSavedFact(query: String, memories: List<Memory>): Memory? {
    if (memories.isEmpty()) return null
    val qWords = Regex("[a-z0-9]+").findAll(query.lowercase()).map { it.value }.toSet()
    if (qWords.isEmpty()) return null
    return memories.firstOrNull { mem ->
        val keyTokens = Regex("[a-z0-9]+")
            .findAll(mem.key.lowercase())
            .map { it.value }
            .filter { it !in MEMORY_STOP_WORDS }
            .toList()
        keyTokens.isNotEmpty() && keyTokens.all { it in qWords }
    }
}

internal fun describeSavedFact(memory: Memory): String {
    val key = memory.key.trim()
    val value = memory.value.trim()
    return if (key.startsWith("my ", ignoreCase = true)) {
        val subject = key.substring(3).trim()
        "Your $subject is $value."
    } else {
        "$key: $value."
    }
}
