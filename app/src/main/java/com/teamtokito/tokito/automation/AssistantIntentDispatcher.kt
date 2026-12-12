package com.teamtokito.tokito.automation

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.Memory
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
    val routedModelBadge: String? = null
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
    ): AssistantResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        // Strip the wake-word/politeness prefix from the ORIGINAL text so that commands which
        // need the user's casing ("type Hello Ravi") slice the same string we matched on.
        val cleaned = trimmed.replace(prefixRegex, "").trim()
        val lower = cleaned.lowercase()
        Log.d(tag, "Processing query: '$trimmed' (cleaned: '$lower')")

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
            modelBadge: String? = routing.useCase.badge
        ): AssistantResponse {
            if (shouldSpeak) ttsEngine.speak(spoken)
            return AssistantResponse(
                message = message,
                spokenText = spoken,
                actionType = type,
                actionSuccess = success,
                actionLabel = label,
                routedModelName = modelName,
                routedModelBadge = modelBadge
            )
        }

        if (lower.isBlank()) {
            return@withContext reply("I didn't catch that. Please say or type a question or command.", success = false, label = "Assistant")
        }

        // 1. Reminders: "remind me to call mom in 30 minutes", "set a reminder at 5 pm to submit the deck"
        if (Regex("^(remind me|set (a )?reminder|reminder)\\b").containsMatchIn(lower)) {
            return@withContext handleReminder(cleaned, ::reply)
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

        // All questions and conversational queries go directly to the on-device AI model.
        val needsPersonalContext = Regex(
            "\\b(my|i have|do i|did i|remember|saved|remind(ed)? me|pending|tasks?|schedule|agenda|commitments?|memories|about me)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower)

        val answer = engine?.generateChatResponse(
            query = cleaned,
            contextEvents = if (needsPersonalContext) events else emptyList(),
            memoryFacts = if (needsPersonalContext) memories.map { it.key to it.value } else emptyList()
        )
        if (!answer.isNullOrBlank()) {
            Log.d(tag, "Answered from the on-device model")
            return@withContext reply(answer, label = "AI")
        }

        // The model is unavailable or not loaded yet.
        Log.w(tag, "No model answer available for: $lower")
        val activeModelId = com.teamtokito.tokito.models.ModelCatalog.getActiveModelId(context)
        val activeModelName = com.teamtokito.tokito.models.ModelCatalog.getModelById(activeModelId)?.name ?: "Instant Mode"
        val fallback = if (activeModelId == com.teamtokito.tokito.models.ModelCatalog.ID_RULE_BASED) {
            "No AI model is active. Switch to an on-device AI model at the top of Ask to get AI replies."
        } else {
            "$activeModelName could not generate a reply right now. Please try again or check AI Models."
        }
        reply(fallback, success = false, label = "AI Unavailable")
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
