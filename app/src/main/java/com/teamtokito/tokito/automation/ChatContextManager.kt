package com.teamtokito.tokito.automation

import android.content.Context
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.security.Vault
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ResponseStyle(val label: String, val instruction: String, val outputReserveTokens: Int) {
    CONCISE("Concise", "Answer in one or two short sentences.", 220),
    BALANCED("Balanced", "Answer clearly and briefly. Use a short list only when listing several items.", 320),
    DETAILED("Detailed", "Explain step by step, with a concrete example.", 460)
}

enum class TemperaturePreset(val label: String, val value: Float, val topK: Int) {
    FOCUSED("Focused", 0.2f, 20),
    BALANCED("Balanced", 0.5f, 30),
    CREATIVE("Creative", 0.9f, 50)
}

enum class ContextBudgetPreset(val label: String, val maxTokensOverride: Int?) {
    AUTO("Auto", null),
    COMPACT_768("Compact (768)", 768),
    STANDARD_1280("Standard (1280)", 1280),
    EXTENDED_2048("Extended (2048)", 2048)
}

data class ChatSettings(
    val systemPrompt: String = "",
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val temperaturePreset: TemperaturePreset = TemperaturePreset.BALANCED,
    val contextBudget: ContextBudgetPreset = ContextBudgetPreset.AUTO,
    val autoIncludePersonalContext: Boolean = true,
    val compactOlderTurnsAutomatically: Boolean = true
)

data class ChatAttachment(
    val label: String,
    val extractedText: String,
    val sourceType: String = "OCR",
    val warning: String? = null
)

data class ContextWindowReport(
    val usedPromptTokens: Int,
    val maxPromptTokens: Int,
    val totalWindowTokens: Int,
    val outputReserveTokens: Int,
    val systemTokens: Int,
    val groundingTokens: Int,
    val summaryTokens: Int,
    val historyTokens: Int,
    val includedTurns: Int,
    val totalTurns: Int,
    val compactedTurns: Int,
    val exactTokenCounted: Boolean
) {
    val utilizationRatio: Float
        get() = if (maxPromptTokens <= 0) 0f else (usedPromptTokens.toFloat() / maxPromptTokens).coerceIn(0f, 1f)

    val utilizationPercent: Int
        get() = (utilizationRatio * 100f).toInt().coerceIn(0, 100)
}

data class BuiltChatPrompt(
    val prompt: String,
    val report: ContextWindowReport,
    val summaryText: String?,
    val selectedEvents: List<CapturedEvent>,
    val selectedMemories: List<Memory>
)

object ChatPreferences {
    private const val PREFS = "tokito_chat_settings"
    private const val KEY_SYSTEM_PROMPT = "system_prompt" // plain copy from older builds, moved to the vault on load
    private const val PROMPT_FILE = "chat_prompt"
    private const val KEY_STYLE = "response_style"
    private const val KEY_TEMP = "temperature_preset"
    private const val KEY_BUDGET = "context_budget"
    private const val KEY_PERSONAL_CTX = "auto_personal_context"
    private const val KEY_AUTO_COMPACT = "auto_compact"

    fun load(context: Context): ChatSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        runCatching {
            prefs.getString(KEY_SYSTEM_PROMPT, null)?.let {
                Vault.write(context, PROMPT_FILE, it.toByteArray())
                prefs.edit().remove(KEY_SYSTEM_PROMPT).apply()
            }
        }
        val style = ResponseStyle.entries.firstOrNull { it.name == prefs.getString(KEY_STYLE, null) } ?: ResponseStyle.BALANCED
        val temp = TemperaturePreset.entries.firstOrNull { it.name == prefs.getString(KEY_TEMP, null) } ?: TemperaturePreset.BALANCED
        val budget = ContextBudgetPreset.entries.firstOrNull { it.name == prefs.getString(KEY_BUDGET, null) } ?: ContextBudgetPreset.AUTO
        return ChatSettings(
            systemPrompt = runCatching { Vault.read(context, PROMPT_FILE) }.getOrNull()?.let { String(it) }.orEmpty(),
            responseStyle = style,
            temperaturePreset = temp,
            contextBudget = budget,
            autoIncludePersonalContext = prefs.getBoolean(KEY_PERSONAL_CTX, true),
            compactOlderTurnsAutomatically = prefs.getBoolean(KEY_AUTO_COMPACT, true)
        )
    }

    fun save(context: Context, settings: ChatSettings) {
        Vault.write(context, PROMPT_FILE, settings.systemPrompt.trim().toByteArray())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STYLE, settings.responseStyle.name)
            .putString(KEY_TEMP, settings.temperaturePreset.name)
            .putString(KEY_BUDGET, settings.contextBudget.name)
            .putBoolean(KEY_PERSONAL_CTX, settings.autoIncludePersonalContext)
            .putBoolean(KEY_AUTO_COMPACT, settings.compactOlderTurnsAutomatically)
            .apply()
    }
}

/**
 * Manages model-aware multi-turn context windows, relevant personal RAG grounding,
 * rolling compaction of overflowing conversation turns, and exact/estimated token budgets.
 */
object ChatContextManager {

    private val STOP_WORDS = setOf(
        "a", "an", "and", "are", "as", "at", "be", "but", "by", "can", "could", "did", "do",
        "does", "for", "from", "had", "has", "have", "he", "her", "here", "how", "i", "in",
        "is", "it", "its", "me", "my", "of", "on", "or", "our", "please", "she", "tell",
        "that", "the", "their", "them", "then", "there", "these", "they", "this", "to", "us",
        "was", "we", "were", "what", "when", "where", "which", "who", "why", "will", "with",
        "would", "you", "your"
    )

    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var ascii = 0
        var other = 0
        for (c in text) {
            if (c.code < 128) ascii++ else other++
        }
        return (ascii + 3) / 4 + other * 2 + 1
    }

    fun clampText(text: String?, maxChars: Int): String {
        val normalized = text.orEmpty().replace(Regex("\\s+"), " ").trim()
        return if (normalized.length <= maxChars) normalized else normalized.take(maxChars).trimEnd() + "…"
    }

    fun resolveTokenWindow(modelId: String?, settings: ChatSettings): Pair<Int, Int> {
        val totalWindow = ModelCatalog.maxContextTokensFor(modelId, settings.contextBudget.maxTokensOverride)
        val reserve = settings.responseStyle.outputReserveTokens.coerceAtMost((totalWindow * 0.35f).toInt())
        val promptBudget = (totalWindow - reserve).coerceAtLeast(320)
        return totalWindow to promptBudget
    }

    fun buildPrompt(
        query: String,
        history: List<ChatHistoryEntity>,
        events: List<CapturedEvent>,
        memories: List<Memory>,
        modelId: String?,
        settings: ChatSettings = ChatSettings(),
        attachment: ChatAttachment? = null,
        forcedSummary: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        tokenCounter: ((String) -> Int)? = null
    ): BuiltChatPrompt {
        val countTokens: (String) -> Int = { text ->
            val measured = runCatching { tokenCounter?.invoke(text) }.getOrNull()
            if (measured != null && measured > 0) measured else estimateTokens(text)
        }
        val usingExactCounter = tokenCounter != null

        val (totalWindow, maxPromptTokens) = resolveTokenWindow(modelId, settings)
        val outputReserve = (totalWindow - maxPromptTokens).coerceAtLeast(128)

        val cleanQuery = clampText(query, 650)
        val priorTurns = history.filter { it.message.isNotBlank() }

        // 1. System prompt block (custom instructions + style + date anchor)
        val dateLabel = SimpleDateFormat("EEE, d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(nowMillis))
        val systemBlock = buildString {
            // Plain wording in the shape Qwen was tuned on. Without the "no code" line a 0.5B model answers
            // greetings with Python snippets.
            append("You are Tokito, a friendly and helpful assistant on the user's phone. Reply in plain, natural language and do not write code unless the user asks for code. Today is $dateLabel. ")
            append(settings.responseStyle.instruction)
            val custom = clampText(settings.systemPrompt, 280)
            if (custom.isNotBlank()) {
                append("\nUser instructions: ").append(custom)
            }
        }
        val systemTokens = countTokens(systemBlock)

        // 2. Grounding block (attachments + relevant tasks/memories)
        val recentContextText = (priorTurns.takeLast(2).map { it.message } + cleanQuery).joinToString(" ")
        val shouldIncludePersonal = settings.autoIncludePersonalContext &&
            (isPersonalContextQuery(recentContextText) || memories.isNotEmpty() && priorTurns.isEmpty() && cleanQuery.length < 40)

        val selectedMemories = if (shouldIncludePersonal) rankRelevantMemories(recentContextText, memories, limit = 5) else emptyList()
        val selectedEvents = if (shouldIncludePersonal) rankRelevantEvents(recentContextText, events, limit = 5) else emptyList()

        val groundingMaxBudget = (maxPromptTokens * 0.34f).toInt().coerceAtLeast(120)
        var groundingBlock = buildGroundingBlock(selectedMemories, selectedEvents, attachment)
        if (countTokens(groundingBlock) > groundingMaxBudget && attachment != null) {
            val trimmedAttachment = attachment.copy(extractedText = clampText(attachment.extractedText, 420))
            groundingBlock = buildGroundingBlock(selectedMemories.take(3), selectedEvents.take(3), trimmedAttachment)
        } else if (countTokens(groundingBlock) > groundingMaxBudget) {
            groundingBlock = buildGroundingBlock(selectedMemories.take(3), selectedEvents.take(3), null)
        }
        val groundingTokens = if (groundingBlock.isBlank()) 0 else countTokens(groundingBlock)

        // 3. Budget remaining for conversation history & query
        val promptFormat = promptFormatFor(modelId)
        val currentTurnOverhead = when (promptFormat) {
            PromptFormat.COMPLETION -> countTokens("User: $cleanQuery\nAssistant:")
            PromptFormat.CHATML -> countTokens("<|im_start|>user\n$cleanQuery<|im_end|>\n<|im_start|>assistant\n")
            PromptFormat.GEMMA -> countTokens("<|turn>user\n$cleanQuery<turn|>\n<|turn>model\n")
        }

        val availableHistoryTokens = (maxPromptTokens - systemTokens - groundingTokens - currentTurnOverhead - 24).coerceAtLeast(0)

        // Walk backwards from newest turn to fit verbatim turns within budget
        val keptReverse = mutableListOf<ChatHistoryEntity>()
        var historyTokens = 0
        for (turn in priorTurns.asReversed()) {
            val formattedTurn = formatTurn(turn, promptFormat)
            val turnTokens = countTokens(formattedTurn) + 2
            val minSummaryReserve = if (settings.compactOlderTurnsAutomatically && keptReverse.size < priorTurns.size) 72 else 0
            if (historyTokens + turnTokens <= (availableHistoryTokens - minSummaryReserve).coerceAtLeast(0)) {
                keptReverse += turn
                historyTokens += turnTokens
            } else {
                break
            }
        }
        val keptTurns = keptReverse.asReversed()
        val droppedTurns = priorTurns.take(priorTurns.size - keptTurns.size)

        // Build rolling summary for overflow turns (or explicit manual compaction summary)
        val rawSummary = when {
            !forcedSummary.isNullOrBlank() && droppedTurns.isEmpty() -> forcedSummary
            droppedTurns.isNotEmpty() && settings.compactOlderTurnsAutomatically -> {
                val base = compactHistorySummary(droppedTurns)
                if (!forcedSummary.isNullOrBlank()) "$forcedSummary; $base" else base
            }
            !forcedSummary.isNullOrBlank() -> forcedSummary
            else -> null
        }

        var summaryBlock = rawSummary?.takeIf { it.isNotBlank() }?.let {
            "Earlier conversation summary: ${clampText(it, 340)}"
        }
        var summaryTokens = summaryBlock?.let { countTokens(it) } ?: 0

        if (summaryBlock != null && historyTokens + summaryTokens > availableHistoryTokens) {
            val remainingForSummary = (availableHistoryTokens - historyTokens).coerceAtLeast(0)
            if (remainingForSummary < 24) {
                summaryBlock = null
                summaryTokens = 0
            } else {
                summaryBlock = clampText(summaryBlock, remainingForSummary * 3)
                summaryTokens = countTokens(summaryBlock)
            }
        }

        // Assemble final prompt & enforce hard ceiling against MediaPipe RET_CHECK
        val mutableKept = keptTurns.toMutableList()
        var finalSummary = summaryBlock
        var prompt = assemblePrompt(systemBlock, groundingBlock, finalSummary, mutableKept, cleanQuery, promptFormat)
        var measuredPromptTokens = countTokens(prompt)

        while (measuredPromptTokens > maxPromptTokens && mutableKept.isNotEmpty()) {
            mutableKept.removeAt(0)
            prompt = assemblePrompt(systemBlock, groundingBlock, finalSummary, mutableKept, cleanQuery, promptFormat)
            measuredPromptTokens = countTokens(prompt)
        }
        if (measuredPromptTokens > maxPromptTokens && finalSummary != null) {
            finalSummary = null
            prompt = assemblePrompt(systemBlock, groundingBlock, null, mutableKept, cleanQuery, promptFormat)
            measuredPromptTokens = countTokens(prompt)
        }
        if (measuredPromptTokens > maxPromptTokens && groundingBlock.isNotBlank()) {
            groundingBlock = ""
            prompt = assemblePrompt(systemBlock, "", null, mutableKept, cleanQuery, promptFormat)
            measuredPromptTokens = countTokens(prompt)
        }

        val finalHistoryTokens = mutableKept.sumOf { countTokens(formatTurn(it, promptFormat)) }
        val finalSummaryTokens = finalSummary?.let { countTokens(it) } ?: 0
        val finalGroundingTokens = if (groundingBlock.isBlank()) 0 else countTokens(groundingBlock)
        val compactedCount = priorTurns.size - mutableKept.size

        val report = ContextWindowReport(
            usedPromptTokens = measuredPromptTokens,
            maxPromptTokens = maxPromptTokens,
            totalWindowTokens = totalWindow,
            outputReserveTokens = outputReserve,
            systemTokens = systemTokens,
            groundingTokens = finalGroundingTokens,
            summaryTokens = finalSummaryTokens,
            historyTokens = finalHistoryTokens,
            includedTurns = mutableKept.size,
            totalTurns = priorTurns.size,
            compactedTurns = compactedCount,
            exactTokenCounted = usingExactCounter
        )

        return BuiltChatPrompt(
            prompt = prompt,
            report = report,
            summaryText = finalSummary,
            selectedEvents = if (finalGroundingTokens > 0) selectedEvents else emptyList(),
            selectedMemories = if (finalGroundingTokens > 0) selectedMemories else emptyList()
        )
    }

    /**
     * Computes live context window utilization for the active conversation thread
     * before the next message is sent (for UI telemetry and the Context Inspector sheet).
     */
    fun estimateThreadUsage(
        history: List<ChatHistoryEntity>,
        draftInput: String,
        modelId: String?,
        settings: ChatSettings = ChatSettings(),
        attachment: ChatAttachment? = null
    ): ContextWindowReport {
        val probeQuery = draftInput.trim().ifEmpty { " " }
        return buildPrompt(
            query = probeQuery,
            history = history,
            events = emptyList(),
            memories = emptyList(),
            modelId = modelId,
            settings = settings,
            attachment = attachment,
            tokenCounter = null
        ).report
    }

    /**
     * Creates a compact extractive summary of older dropped conversation turns so long chats
     * preserve key topics, user questions, and conclusions without overflowing the KV cache.
     */
    fun compactHistorySummary(turns: List<ChatHistoryEntity>, maxChars: Int = 340): String {
        if (turns.isEmpty()) return ""
        val points = mutableListOf<String>()
        var i = 0
        while (i < turns.size) {
            val current = turns[i]
            if (current.role == "user") {
                val userTopic = clampText(current.message, 64)
                val nextReply = turns.getOrNull(i + 1)?.takeIf { it.role != "user" }
                if (nextReply != null) {
                    val replySnip = clampText(nextReply.message, 84)
                    points += "Asked \"$userTopic\" -> $replySnip"
                    i += 2
                    continue
                } else {
                    points += "User noted \"$userTopic\""
                }
            } else {
                points += "Assistant: ${clampText(current.message, 76)}"
            }
            i++
        }
        return clampText(points.takeLast(4).joinToString(" | "), maxChars)
    }

    fun isPersonalContextQuery(query: String): Boolean = Regex(
        "\\b(my|i have|do i|did i|remember|saved|remind(ed)? me|pending|tasks?|schedule|agenda|commitments?|memories|notes?|about me)\\b",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(query)

    fun rankRelevantMemories(query: String, memories: List<Memory>, limit: Int = 5): List<Memory> {
        if (memories.isEmpty()) return emptyList()
        val keywords = extractKeywords(query)
        return memories.sortedByDescending { mem ->
            val keyLower = mem.key.lowercase()
            val valLower = mem.value.lowercase()
            val overlap = keywords.count { kw -> keyLower.contains(kw) || valLower.contains(kw) }
            overlap * 100 + if (mem.updatedAt > 0L) 1 else 0
        }.take(limit)
    }

    fun rankRelevantEvents(query: String, events: List<CapturedEvent>, limit: Int = 5): List<CapturedEvent> {
        val active = events.filter { it.status != "done" }
        if (active.isEmpty()) return emptyList()
        val keywords = extractKeywords(query)
        return active.sortedByDescending { ev ->
            val text = "${ev.extractedWhat.orEmpty()} ${ev.extractedWhen.orEmpty()} ${ev.category.orEmpty()}".lowercase()
            val overlap = keywords.count { text.contains(it) }
            val urgencyBonus = when (ev.urgency?.lowercase()) {
                "high" -> 20
                "medium" -> 10
                else -> 0
            }
            overlap * 100 + urgencyBonus
        }.take(limit)
    }

    private fun extractKeywords(text: String): Set<String> =
        Regex("[a-z0-9]+").findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()

    private fun buildGroundingBlock(
        memories: List<Memory>,
        events: List<CapturedEvent>,
        attachment: ChatAttachment?
    ): String = buildString {
        if (attachment != null && attachment.extractedText.isNotBlank()) {
            append("Attached ${attachment.sourceType} (${clampText(attachment.label, 48)}):\n")
            append(clampText(attachment.extractedText, 760)).append("\n")
        }
        if (memories.isNotEmpty()) {
            append("Saved Notes:\n")
            memories.forEach { m ->
                append("- ${clampText(m.key, 40)}: ${clampText(m.value, 80)}\n")
            }
        }
        if (events.isNotEmpty()) {
            append("Pending Tasks:\n")
            events.forEach { ev ->
                val what = clampText(ev.extractedWhat, 64).ifBlank { "Task" }
                val whenStr = clampText(ev.extractedWhen, 32).ifBlank { "no due date" }
                append("- $what ($whenStr)\n")
            }
        }
    }.trim()

    private enum class PromptFormat {
        COMPLETION,
        CHATML,
        GEMMA
    }

    // The bundled model (Qwen 3.5) is trained on ChatML; the optional download (Gemma 4) has its own turns.
    private fun promptFormatFor(modelId: String?): PromptFormat =
        if (modelId == ModelCatalog.ID_GEMMA) PromptFormat.GEMMA else PromptFormat.CHATML

    private fun formatTurn(turn: ChatHistoryEntity, format: PromptFormat): String {
        val msg = clampText(turn.message, 420)
        return when (format) {
            PromptFormat.COMPLETION -> {
                val speaker = if (turn.role == "user") "User" else "Assistant"
                "$speaker: $msg"
            }
            PromptFormat.CHATML -> {
                val role = if (turn.role == "user") "user" else "assistant"
                "<|im_start|>$role\n$msg<|im_end|>"
            }
            PromptFormat.GEMMA -> {
                val role = if (turn.role == "user") "user" else "model"
                "<|turn>$role\n$msg<turn|>"
            }
        }
    }

    private fun assemblePrompt(
        systemBlock: String,
        groundingBlock: String,
        summaryBlock: String?,
        keptTurns: List<ChatHistoryEntity>,
        currentQuery: String,
        format: PromptFormat
    ): String = buildString {
        when (format) {
            PromptFormat.COMPLETION -> {
                append("Q: What is the capital of Japan?\nA: Tokyo.\n\n")
                append("System: ").append(systemBlock).append("\n")
                if (groundingBlock.isNotBlank()) append(groundingBlock).append("\n")
                if (!summaryBlock.isNullOrBlank()) append(summaryBlock).append("\n")
                if (keptTurns.isNotEmpty()) {
                    append("Conversation:\n")
                    keptTurns.forEach { append(formatTurn(it, PromptFormat.COMPLETION)).append("\n") }
                }
                append("User: ").append(currentQuery).append("\nAssistant:")
            }
            PromptFormat.CHATML -> {
                append("<|im_start|>system\n")
                append(systemBlock)
                if (groundingBlock.isNotBlank()) append("\n\n").append(groundingBlock)
                if (!summaryBlock.isNullOrBlank()) append("\n\n").append(summaryBlock)
                append("<|im_end|>\n")
                keptTurns.forEach { append(formatTurn(it, PromptFormat.CHATML)).append("\n") }
                append("<|im_start|>user\n").append(currentQuery).append("<|im_end|>\n")
                append("<|im_start|>assistant\n")
            }
            PromptFormat.GEMMA -> {
                append("<bos><|turn>system\n")
                append(systemBlock)
                if (groundingBlock.isNotBlank()) append("\n\n").append(groundingBlock)
                if (!summaryBlock.isNullOrBlank()) append("\n\n").append(summaryBlock)
                append("<turn|>\n")
                keptTurns.forEach { append(formatTurn(it, PromptFormat.GEMMA)).append("\n") }
                append("<|turn>user\n").append(currentQuery).append("<turn|>\n")
                append("<|turn>model\n")
            }
        }
    }
}
