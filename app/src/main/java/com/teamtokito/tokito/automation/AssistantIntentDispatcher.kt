package com.teamtokito.tokito.automation

import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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
    private var flashlightOn = false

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
        val routing = com.teamtokito.tokito.models.SmartModelRouter.autoRouteAndSwitch(context, engine, cleaned)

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
            return@withContext reply("I didn't catch that. Try \"Open WhatsApp\" or \"What's pending today?\"", success = false, label = "Assistant")
        }

        // Vision / Document inspection intent handling
        if (routing.useCase == com.teamtokito.tokito.models.ModelUseCase.VISION_OCR && capturedFrame == null) {
            val isMirage = com.teamtokito.tokito.cactus.CactusEngine.isMirageAvailable(context)
            val msg = if (isMirage) {
                "Mirage VLM is active (Cactus 2-bit ~22MB). I can inspect documents, Aadhaar cards, and legal notices offline with zero cloud telemetry. Enable Live Camera or scan in Vault to inspect."
            } else {
                "Document & Vision processing detected. To analyze documents offline with Mirage VLM, install it in AI Model Manager."
            }
            return@withContext reply(msg, label = "Vision Intelligence")
        }

        // 1. Identity & Introduction
        if (lower.contains("who are you") || lower.contains("what is your name") || lower.contains("your name") ||
            Regex("who (made|created|built|developed|designed) you").containsMatchIn(lower) || lower.contains("what are you")
        ) {
            return@withContext reply(
                "I am Tokito, your on-device mobile AI assistant. I can open apps like WhatsApp and YouTube, set reminders, manage your agenda, and assist with your daily tasks completely privately on your device.",
                label = "About Tokito"
            )
        }

        // 2. Greetings & Politeness
        if (lower.matches(Regex("^(h+i+|h+e+l+o+|h+e+y+|yo+|namaste|hola|good (morning|evening|afternoon|night))\\b.*"))) {
            return@withContext reply(
                "Hello! I'm Tokito. What can I do for you right now? You can say \"Open WhatsApp\", \"Open YouTube\", \"Remind me to call mom in 30 minutes\", or ask about your schedule.",
                label = "Greeting"
            )
        }

        if (lower.contains("how are you")) {
            return@withContext reply("I'm doing great and running fast on your device! Ready to help you with apps, files, reminders, or tasks.", label = "Status")
        }

        // 3. Reminders: "remind me to call mom in 30 minutes", "set a reminder at 5 pm to submit the deck"
        if (Regex("^(remind me|set (a )?reminder|reminder)\\b").containsMatchIn(lower)) {
            return@withContext handleReminder(cleaned, ::reply)
        }

        // 4. Capabilities / Help
        if (lower.contains("what can you do") || lower.contains("what do you do") ||
            lower.contains("how can you help") || lower == "help" || lower == "features"
        ) {
            val message = "Here is what I can do for you:\n• Launch Apps: \"Open WhatsApp\", \"Open YouTube\", \"Open Camera\"\n• Reminders: \"Remind me to call mom in 30 minutes\"\n• Device Control: \"Turn on flashlight\", \"Turn off torch\"\n• Agenda & Tasks: \"What's pending today?\", \"My schedule\"\n• Local AI Q&A and instant voice responses."
            val spoken = "I can open apps like WhatsApp and YouTube, set reminders, control your flashlight, and manage your daily tasks."
            return@withContext reply(message, spoken, label = "Capabilities")
        }

        // 5. Current Time & Date
        if (asksForTimeOrDate(lower)) {
            val now = Date()
            val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
            val dateFormat = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
            return@withContext reply("It's ${timeFormat.format(now)} on ${dateFormat.format(now)}.", label = "Clock")
        }

        // 6. Jokes
        if (Regex("\\bjokes?\\b").containsMatchIn(lower)) {
            val jokes = listOf(
                "Why do programmers prefer dark mode? Because light attracts bugs! 😄",
                "Why did the smartphone go to school? To become a smart phone! 📱",
                "There are 10 types of people in the world: those who understand binary, and those who don't. 🤖",
                "Why did the developer go broke? Because they used up all their cache! 💰"
            )
            return@withContext reply(jokes.random(), label = "Humor")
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

        // 9. Flashlight / Torch Intent: "turn on flashlight", "toggle flashlight", "torch off"
        if (Regex("\\b(flashlight|flash light|torch)\\b").containsMatchIn(lower)) {
            val turnOff = Regex("\\b(off|stop|disable)\\b").containsMatchIn(lower)
            val turnOn = Regex("\\b(on|enable)\\b").containsMatchIn(lower)
            val target = when {
                turnOff && !turnOn -> false
                turnOn && !turnOff -> true
                else -> !flashlightOn // "toggle flashlight" or ambiguous
            }
            val (ok, resultMsg) = toggleFlashlight(target)
            actionExecutor?.recordExternal(ActionId.TOGGLE_FLASHLIGHT, mapOf("on" to target.toString()), ok, resultMsg)
            return@withContext reply(resultMsg, type = ActionCategory.DEVICE_CONTROL, success = ok, label = "Flashlight")
        }

        // 11. Task & Agenda Queries: "what's pending today?", "what are my tasks?", "what do I have scheduled?"
        if (lower.contains("what's pending") || lower.contains("whats pending") || lower.contains("my tasks") ||
            lower.contains("schedule today") || lower.contains("my schedule") ||
            lower.contains("what do i have") || lower.contains("agenda") || lower.contains("commitments")
        ) {
            val pendingEvents = events.filter { it.status != "done" }
            val message = if (pendingEvents.isNotEmpty()) {
                val summary = pendingEvents.take(3).joinToString("; ") {
                    "${it.extractedWhat ?: "Task"} at ${it.extractedWhen ?: "unspecified time"}"
                }
                "You have ${pendingEvents.size} pending task${if (pendingEvents.size > 1) "s" else ""}: $summary."
            } else {
                "Your schedule is clear! You have no pending tasks today."
            }
            return@withContext reply(message, type = ActionCategory.TASK_SCHEDULE, label = "Schedule")
        }

        // 11.5. Live Camera Vision Processing
        if (capturedFrame != null) {
            val visualText = com.teamtokito.tokito.vision.VisualContextExtractor.extractVisualText(capturedFrame)
            Log.d(tag, "Captured visual frame text: '$visualText'")
            val isVisionQuery = routing.useCase == com.teamtokito.tokito.models.ModelUseCase.VISION_OCR ||
                lower.contains("see") || lower.contains("look") || lower.contains("read") ||
                lower.contains("this") || lower.contains("camera") || lower.contains("what is") ||
                lower.contains("expire") || lower.contains("total") || lower.contains("price")

            if (visualText.isNotBlank() || isVisionQuery) {
                val hasLlm = engine != null
                val visionAnswer = if (hasLlm && visualText.isNotBlank()) {
                    val prompt = "You are looking at an image or document through the camera. Extracted visible text: \"$visualText\". User question: \"$cleaned\". Provide a direct, natural, spoken answer."
                    val llmResp = engine.generateChatResponse(prompt)
                    if (!llmResp.isNullOrBlank()) llmResp else com.teamtokito.tokito.vision.VisualContextExtractor.synthesizeVisualResponse(cleaned, visualText, hasLlm = true)
                } else {
                    com.teamtokito.tokito.vision.VisualContextExtractor.synthesizeVisualResponse(cleaned, visualText, hasLlm = false)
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
        }

        // 12. Anything else: answer it with the on-device model.
        // Questions explicitly about what the user has saved go through the memory lookup;
        // everything else is a normal question and gets a normal answer.
        val asksAboutAllMemories = Regex("\\b(what (else )?(do you know|is saved|have you saved)|tell me (about me|what you know)|show (my )?memories|list (my )?memories|everything you know|about me)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        if (asksAboutAllMemories && memories.isNotEmpty()) {
            val summary = buildString {
                append("Here's what I know about you:\n")
                memories.forEach { append("• ${it.key}: ${it.value}\n") }
            }.trimEnd()
            return@withContext reply(summary, label = "Memory")
        }

        val asksAboutMemory = Regex("\\b(my|i have|do i|did i|remember|saved|remind(ed)? me)\\b").containsMatchIn(lower)
        // A fact the user saved ("what's my branch?") is answered from the fact itself: exact and
        // instant. The model only sees notifications in its memory prompt, so it can't know these.
        if (asksAboutMemory) {
            val matchedFact = app?.semanticMemoryMatcher?.findBestMemory(cleaned, memories)?.first
                ?: matchSavedFact(lower, memories)
            if (matchedFact != null) {
                return@withContext reply(describeSavedFact(matchedFact), label = "Memory")
            }
        }
        if (asksAboutMemory && engine != null) {
            val ragResult = engine.generateRagResponse(cleaned.take(300), events)
            // The model words its refusal its own way ("I don't have that information in my
            // memory"), so match the gist, not the exact sentence the prompt suggested.
            if (!Regex("don'?t have (that|this|any)", RegexOption.IGNORE_CASE).containsMatchIn(ragResult)) {
                return@withContext reply(ragResult, label = "Memory")
            }
        }

        // Only hand the model the user's notes when the question is actually about them.
        // Injecting context into every prompt made it answer general questions with
        // "the provided text does not contain that", because it read every prompt as closed-book.
        val answer = engine?.generateChatResponse(
            query = cleaned,
            contextEvents = if (asksAboutMemory) events else emptyList(),
            memoryFacts = if (asksAboutMemory) memories.map { it.key to it.value } else emptyList()
        )
        if (!answer.isNullOrBlank()) {
            Log.d(tag, "Answered from the on-device model")
            return@withContext reply(answer, label = "Answer")
        }

        // The model is still loading, unavailable, or produced nothing. Say that honestly instead
        // of printing a confusing error.
        Log.w(tag, "No model answer available for: $lower")
        val activeModelId = com.teamtokito.tokito.models.ModelCatalog.getActiveModelId(context)
        val activeModelName = com.teamtokito.tokito.models.ModelCatalog.getModelById(activeModelId)?.name ?: "Rule-Based Regex"
        val fallback = when {
            activeModelId == com.teamtokito.tokito.models.ModelCatalog.ID_RULE_BASED ->
                "You're currently in **$activeModelName** mode (<1ms fast actions). To chat with an on-device AI model, tap the model switcher at the top of this screen and select an LLM."
            memories.isEmpty() && events.isEmpty() ->
                "I couldn't answer that with $activeModelName. I don't have anything saved about you yet, so ask me to open an app, set a reminder, or save a fact in Memory."
            else ->
                "I couldn't answer that with $activeModelName. Try rephrasing, or ask about your schedule, reminders, or opening an app."
        }
        reply(fallback, success = false, label = "No answer")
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

    // ------------------------------------------------------------------------------------
    // Flashlight
    // ------------------------------------------------------------------------------------

    private fun toggleFlashlight(turnOn: Boolean): Pair<Boolean, String> {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            // Pick a camera that actually has a flash unit (prefer the back camera); the first id
            // is the front camera on some devices and has no torch.
            val cameraId = cameraManager.cameraIdList
                .filter { id ->
                    cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                .sortedBy { id ->
                    if (cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) 0 else 1
                }
                .firstOrNull()
                ?: return false to "This device has no camera flash to use as a torch."
            cameraManager.setTorchMode(cameraId, turnOn)
            flashlightOn = turnOn
            true to if (turnOn) "Flashlight turned on." else "Flashlight turned off."
        } catch (e: Exception) {
            Log.e(tag, "Failed to toggle torch: ${e.message}")
            false to "Could not toggle the flashlight. It may be in use by the camera."
        }
    }
}

private val FactFillerWords = setOf(
    "my", "the", "a", "an", "of", "is", "are", "was", "what", "whats", "who", "whos", "which",
    "where", "when", "i", "me", "do", "does", "did", "tell", "about", "to", "for", "in", "on", "s"
)

private fun factWords(text: String): List<String> =
    text.lowercase().split(Regex("[^a-z0-9]+"))
        .filter { it.isNotBlank() && it !in FactFillerWords }
        .map { if (it.length > 3) it.removeSuffix("s") else it }

/**
 * The saved fact a question asks about: every meaningful word of the fact's name appears in the
 * question ("what is my branch" -> "My branch"). The most specific match wins; null if none.
 */
internal fun matchSavedFact(question: String, memories: List<Memory>): Memory? {
    val asked = factWords(question).toSet()
    return memories
        .map { it to factWords(it.key) }
        .filter { (_, words) -> words.isNotEmpty() && asked.containsAll(words) }
        .maxByOrNull { (_, words) -> words.size }
        ?.first
}

/** "My branch" + "CSE - AIML" -> "Your branch is CSE - AIML." */
internal fun describeSavedFact(fact: Memory): String {
    val key = fact.key.trim()
    val value = fact.value.trim().trimEnd('.')
    return if (key.startsWith("my ", ignoreCase = true)) "Your ${key.drop(3)} is $value." else "$key: $value."
}

/**
 * A question about the time or date. Speech recognition often drops the first word, so the
 * fragments it leaves ("time it is", "time now") count as well as the full questions.
 */
internal fun asksForTimeOrDate(lower: String): Boolean =
    Regex("\\b(what('?s| is)? the time|what time|current time|time (is it|it is|now|please)|tell me the time|" +
        "today'?s date|what day is it|what date is it|what'?s the date)\\b").containsMatchIn(lower) ||
        lower.trim() == "time"
