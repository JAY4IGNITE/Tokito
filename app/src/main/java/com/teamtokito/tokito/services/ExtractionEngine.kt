package com.teamtokito.tokito.services

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.ResponseCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.Session
import com.google.ai.edge.litertlm.SessionConfig
import com.teamtokito.tokito.automation.BuiltChatPrompt
import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.automation.ChatContextManager
import com.teamtokito.tokito.automation.ChatSettings
import com.teamtokito.tokito.automation.ContextWindowReport
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.email.EmailThreatScanner
import com.teamtokito.tokito.models.ModelCatalog
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Intelligent Extraction Engine for Tokito.
 * Uses on-device Gemma LLM via MediaPipe GenAI when available,
 * with a high-accuracy, low-latency regex/rule-based NLP fallback.
 *
 * Safety notes:
 *  - MediaPipe enforces `prompt_tokens < maxTokens` with a native RET_CHECK that aborts the
 *    whole process (it is NOT a catchable exception). Every prompt built here is therefore
 *    clamped and size-checked before inference (see [runLlm]).
 *  - Inference takes seconds on a phone, so it always runs on Dispatchers.IO regardless of
 *    the caller's dispatcher, serialized by a mutex (LlmInference is not thread-safe).
 */
class ExtractionEngine(
    private val context: Context,
    modelPath: String? = null,
    initialModelLabel: String? = null
) {

    private var llmInference: Engine? = null
    private val mutex = Mutex()

    @Volatile
    var activeModelPath: String? = modelPath ?: com.teamtokito.tokito.models.ModelCatalog.getActiveModelPath(context)
    @Volatile
    var activeModelLabel: String? = initialModelLabel ?: com.teamtokito.tokito.models.ModelCatalog.models.find {
        it.id == com.teamtokito.tokito.models.ModelCatalog.getActiveModelId(context)
    }?.name

    var lastInferenceLatencyMs: Long = 0L
        private set

    var lastInferenceMode: String = "Rule-based Regex"
        private set

    private var unloadJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val IDLE_UNLOAD_DELAY_MS = 25_000L

    private class StreamCollector(
        val deferred: CompletableDeferred<String>,
        val onPartial: ((String) -> Unit)? = null,
        val isCancelled: (() -> Boolean)? = null
    ) {
        val accumulated = StringBuilder()
        @Volatile var stopped = false
    }

    @Volatile
    private var activeStreamCollector: StreamCollector? = null

    data class StreamingChatOutcome(
        val text: String?,
        val report: ContextWindowReport?,
        val wasStoppedEarly: Boolean = false
    )

    init {
        // Zero-RAM initial footprint: Do NOT pre-load the heavy multi-gigabyte LLM on startup!
        // It will be loaded lazily on-demand when active inference is triggered, and automatically
        // unloaded after 25 seconds of idle to keep mobile RAM ultra-lean.
        lastInferenceMode = "Rule-based Regex"
    }

    /**
     * Lazily acquires or loads the on-device LLM session only when active inference is needed.
     * Automatically schedules auto-unload after 25 seconds of idle to free device RAM.
     */
    private suspend fun getOrLoadLlm(): Engine? = mutex.withLock {
        unloadJob?.cancel()
        unloadJob = null

        val path = activeModelPath ?: com.teamtokito.tokito.models.ModelCatalog.getActiveModelPath(context)
        if (llmInference == null && !path.isNullOrBlank() && File(path).exists()) {
            Log.d(TAG, "On-Demand: Loading LLM into RAM for active inference from $path")
            llmInference = loadModel(path)
            if (llmInference == null && isGemmaPath(path)) {
                // A downloaded model this build cannot run is removed, so chat falls back to the bundled one.
                Log.w(TAG, "The downloaded model failed to load; removing it and using the bundled model")
                File(path).delete()
                ModelCatalog.invalidateCache()
                activeModelPath = ModelCatalog.getActiveModelPath(context)
                llmInference = activeModelPath?.let { loadModel(it) }
            }
            if (llmInference != null) {
                lastInferenceMode = activeModelLabel ?: "On-Device LLM"
            }
        }
        llmInference
    }

    /**
     * Schedules unloading the LLM from memory after active usage finishes.
     */
    fun scheduleAutoUnload() {
        unloadJob?.cancel()
        unloadJob = scope.launch {
            kotlinx.coroutines.delay(IDLE_UNLOAD_DELAY_MS)
            unloadModel()
        }
    }

    /**
     * Immediately frees the native LLM model from device RAM.
     */
    suspend fun unloadModel() = mutex.withLock {
        if (llmInference != null) {
            Log.d(TAG, "On-Demand: Releasing LLM from RAM to conserve device memory.")
            runCatching { llmInference?.close() }
            llmInference = null
            lastInferenceMode = "Rule-based Regex"
        }
    }

    /**
     * Dynamically switches the active offline model.
     * Safely releases any existing native LlmInference session from RAM first.
     */
    suspend fun switchModel(newModelPath: String?, modelLabel: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                unloadJob?.cancel()
                unloadJob = null
                llmInference?.let { runCatching { it.close() } }
                llmInference = null
                if (newModelPath != null) {
                    // Keep the previous selection if the new artifact cannot initialize.
                    llmInference = loadModel(newModelPath) ?: return@withLock false
                    scheduleAutoUnload()
                }
                activeModelPath = newModelPath
                activeModelLabel = modelLabel
                lastInferenceMode = modelLabel ?: "Rule-based Regex"
                true
            }
        }

    /**
     * Loads the model, surviving a bad weights cache.
     *
     * MediaPipe writes a weights cache to `cacheDir/<model>.cache` on first load. If the process
     * dies while writing it (killed, updated, phone unplugged), the half-written file makes every
     * later load segfault in native code, where nothing can catch it: the app would crash on every
     * start. So a marker is written before the load and removed after it. Finding it at start means
     * the last load never finished: the caches are deleted and rebuilt. If loading still crashes
     * after that, the model is skipped (rule-based mode) until the app is updated.
     */
    private fun loadModel(modelPath: String?): Engine? {
        if (modelPath.isNullOrBlank() || !File(modelPath).exists()) {
            return null
        }
        val marker = File(context.noBackupFilesDir, LOAD_MARKER)
        val version = appVersionCode()
        val (failedLoads, markerVersion) = marker.takeIf { it.exists() }
            ?.readText()?.split(':')?.let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to it.getOrNull(1)?.toLongOrNull() }
            ?: (0 to null)
        val failures = if (markerVersion == version) failedLoads else 0
        if (failures >= MAX_FAILED_LOADS) {
            Log.w(TAG, "Model loading crashed $failures times; staying in rule-based mode until the next update")
            return null
        }
        if (failures > 0) {
            val dropped = clearNativeCache(context)
            Log.w(TAG, "The last model load never finished; dropped $dropped cache file(s) so they are rebuilt")
        }
        runCatching { marker.writeText("${failures + 1}:$version") }

        return try {
            val catalogModel = ModelCatalog.getModelById(if (isGemmaPath(modelPath)) ModelCatalog.ID_GEMMA else ModelCatalog.ID_QWEN)
            val modelMaxTokens = (catalogModel?.contextLengthTokens ?: MAX_TOKENS).coerceIn(1024, 4096)
            val engine = Engine(
                EngineConfig(
                    modelPath = modelPath,
                    backend = Backend.CPU(),
                    maxNumTokens = modelMaxTokens,
                    cacheDir = context.cacheDir.path
                )
            )
            try {
                engine.initialize()
            } catch (t: Throwable) {
                runCatching { engine.close() }
                throw t
            }
            loadedPath = modelPath
            Log.d(TAG, "LLM initialised from $modelPath (maxTokens=$modelMaxTokens)")
            engine
        } catch (t: Throwable) {
            // Throwable, not Exception: a missing native library (UnsatisfiedLinkError) or an
            // OutOfMemoryError while mapping the 1.3 GB model must degrade to regex mode
            // instead of killing the process from the warm-up coroutine.
            Log.i(TAG, "LLM unavailable, operating in rule-based mode: ${t.javaClass.simpleName}: ${t.message}")
            null
        } finally {
            // Reached only if the process survived the load, crash or not.
            marker.delete()
        }
    }

    private fun appVersionCode(): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
    }.getOrDefault(0L)

    @Volatile private var loadedPath: String? = null

    private fun isGemmaPath(path: String?) = path != null && path.endsWith(ModelCatalog.getModelById(ModelCatalog.ID_GEMMA)!!.fileName)

    fun isLlmLoaded(): Boolean = llmInference != null

    // ------------------------------------------------------------------------------------
    // ------------------------------------------------------------------------------------

    private fun clamp(text: String?, maxChars: Int): String {
        val single = text.orEmpty().replace(Regex("\\s+"), " ").trim()
        return if (single.length <= maxChars) single else single.take(maxChars).trimEnd() + "…"
    }

    private fun estimateTokens(prompt: String): Int {
        var ascii = 0
        var other = 0
        for (c in prompt) if (c.code < 128) ascii++ else other++
        // ~4 ASCII chars per token; Telugu/Hindi script and emoji tokenize per character or worse.
        return ascii / 4 + other * 2 + 1
    }

    /**
     * Serialized inference on the IO dispatcher.
     * Uses LlmInferenceSession with temperature/topK when available, streaming tokens through
     * the shared resultListener. Returns null when prompt budget is exceeded or inference fails.
     */
    private suspend fun runLlm(
        llm: Engine,
        prompt: String,
        temperature: Float = 0.2f,
        topK: Int = 32,
        maxPromptTokens: Int = MAX_PROMPT_TOKENS_EST,
        onPartial: ((String) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): String? {
        val est = estimateTokens(prompt)
        if (est > maxPromptTokens || (prompt.length > MAX_PROMPT_CHARS && maxPromptTokens <= MAX_PROMPT_TOKENS_EST)) {
            Log.w(TAG, "Prompt refused (chars=${prompt.length}, tokens=$est, maxPrompt=$maxPromptTokens)")
            return null
        }
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (llm !== llmInference) {
                    Log.w(TAG, "LLM inference skipped: model session was closed or switched")
                    return@withLock null
                }
                val collector = StreamCollector(
                    deferred = CompletableDeferred(),
                    onPartial = onPartial,
                    isCancelled = isCancelled
                )
                activeStreamCollector = collector
                var session: Session? = null
                try {
                    session = llm.createSession(
                        SessionConfig(
                            samplerConfig = SamplerConfig(
                                topK.coerceIn(1, 64),
                                0.9,
                                temperature.toDouble().coerceIn(0.05, 1.2),
                                System.nanoTime().toInt() // a fresh seed, so Regenerate gives a different answer
                            )
                        )
                    )
                    fun finish() { if (!collector.deferred.isCompleted) collector.deferred.complete(collector.accumulated.toString()) }
                    session.generateContentStream(
                        listOf(InputData.Text(asNonThinkingChat(prompt))),
                        object : ResponseCallback {
                            override fun onNext(response: String) {
                                if (response.isEmpty() || collector.stopped) return
                                collector.accumulated.append(response)
                                if (collector.isCancelled?.invoke() == true) {
                                    collector.stopped = true
                                    runCatching { session?.cancelProcess() }
                                    finish()
                                } else {
                                    collector.onPartial?.invoke(collector.accumulated.toString())
                                }
                            }
                            override fun onDone() = finish()
                            override fun onError(throwable: Throwable) {
                                if (!collector.deferred.isCompleted) collector.deferred.completeExceptionally(throwable)
                            }
                        }
                    )
                    withTimeoutOrNull(INFERENCE_TIMEOUT_MS) {
                        collector.deferred.await()
                    } ?: collector.accumulated.toString().takeIf { it.isNotBlank() }
                } catch (e: Exception) {
                    Log.w(TAG, "LLM inference failed: ${e.message}")
                    collector.accumulated.toString().takeIf { it.isNotBlank() }
                } finally {
                    if (activeStreamCollector === collector) {
                        activeStreamCollector = null
                    }
                    runCatching { session?.close() }
                }
            }
        }
    }

    /**
     * Qwen 3.5 reasons inside <think> unless told not to; for chat that only adds delay and stray text. The
     * template's non-thinking form is an empty think block opening the assistant turn. Prompts that are not
     * already ChatML (extraction, smart replies) are sent as a single user turn.
     */
    private fun asNonThinkingChat(prompt: String): String = when {
        // Gemma 4 turns; its default answer has no thinking block.
        isGemmaPath(loadedPath) ->
            if (prompt.startsWith("<bos>")) prompt else "<bos><|turn>user\n$prompt<turn|>\n<|turn>model\n"
        "<|im_start|>" !in prompt -> "<|im_start|>user\n$prompt<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"
        prompt.endsWith("<|im_start|>assistant\n") -> prompt + "<think>\n\n</think>\n\n"
        else -> prompt
    }

    private fun parseJsonObject(raw: String): JSONObject? {
        val cleaned = raw.replace("```json", "").replace("```", "").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JSONObject(cleaned.substring(start, end + 1))
        } catch (e: Exception) {
            null
        }
    }

    /** optString() returns the literal "null" for JSON null; normalise that (and missing keys) to "". */
    private fun jsonString(json: JSONObject, key: String): String {
        if (!json.has(key) || json.isNull(key)) return ""
        val v = json.optString(key, "").trim()
        return if (v.equals("null", ignoreCase = true)) "" else v
    }

    // ------------------------------------------------------------------------------------
    // ------------------------------------------------------------------------------------

    /**
     * Extracts commitments, deadlines, or meetings from raw text.
     * Uses Gemma LLM if loaded; falls back seamlessly to rule-based NER.
     */
    suspend fun extract(text: String): ExtractedData? {
        val startTime = System.currentTimeMillis()
        val llm = getOrLoadLlm()

        if (llm != null) {
            try {
                val safeText = clamp(text, MAX_MESSAGE_CHARS).replace('"', '\'')
                val prompt = """
                    You are a strict data extraction assistant. Your task is to extract commitments, deadlines, or meetings from the user's message.
                    You must output ONLY valid JSON and nothing else. No markdown, no explanations.
                    If the message does NOT contain any task, commitment, meeting, or deadline, you MUST set "what" to "".

                    Schema:
                    { "what": "...", "when": "...", "who": "...", "category": "Work|Personal|Academic", "urgency": "High|Medium|Low", "confidence": 0.0-1.0 }

                    Example 1:
                    Message: "Submit the hackathon deck by 10am tomorrow"
                    Output: { "what": "Submit hackathon deck", "when": "tomorrow 10am", "who": "me", "category": "Academic", "urgency": "High", "confidence": 0.95 }

                    Example 2 (Code-mixed):
                    Message: "repu class unda? 9 ki?"
                    Output: { "what": "class", "when": "tomorrow 9:00", "who": "unknown", "category": "Academic", "urgency": "Medium", "confidence": 0.8 }

                    Example 3 (Not a task):
                    Message: "hi how are you"
                    Output: { "what": "", "when": "", "who": "", "category": "Personal", "urgency": "Low", "confidence": 0.0 }

                    Message: "$safeText"
                    Output:
                """.trimIndent()

                val rawOutput = runLlm(llm, prompt)
                if (rawOutput != null) {
                    val latency = System.currentTimeMillis() - startTime
                    lastInferenceLatencyMs = latency
                    lastInferenceMode = activeModelLabel ?: "On-Device LLM"
                    Log.d(TAG, "LLM Inference Latency: ${latency}ms")

                    val json = parseJsonObject(rawOutput)
                    if (json != null) {
                        val confidence = json.optDouble("confidence", 0.0)
                        return ExtractedData(
                            what = jsonString(json, "what").take(MAX_FIELD_CHARS),
                            whenTime = jsonString(json, "when").take(MAX_FIELD_CHARS),
                            who = jsonString(json, "who").take(MAX_FIELD_CHARS),
                            category = jsonString(json, "category").ifBlank { "Personal" },
                            urgency = jsonString(json, "urgency").ifBlank { "Medium" },
                            confidence = if (confidence.isNaN()) 0.0 else confidence.coerceIn(0.0, 1.0)
                        )
                    }
                    Log.w(TAG, "LLM output was not valid JSON (${rawOutput.length} chars), using rule-based fallback")
                }
            } finally {
                scheduleAutoUnload()
            }
        }

        val result = ruleBased(text)
        if (result != null && ModelCatalog.isLayaEnabled(context)) {
            val app = context.applicationContext as? com.teamtokito.tokito.TokitoApp
            val engine = app?.layaDecisionEngine
            if (engine != null) {
                val questions = listOf(
                    com.teamtokito.tokito.models.laya.LayaQuestion(
                        id = "category",
                        instructions = "Classify message category",
                        options = listOf("Personal", "Work", "Academic", "Finance", "Social"),
                        type = com.teamtokito.tokito.models.laya.QuestionType.CHOICE
                    ),
                    com.teamtokito.tokito.models.laya.LayaQuestion(
                        id = "urgency",
                        instructions = "Determine priority level",
                        options = listOf("High", "Medium", "Low"),
                        type = com.teamtokito.tokito.models.laya.QuestionType.SCORE
                    )
                )
                val decisions = engine.decide(text, questions)
                val layaCat = decisions["category"]?.choice?.replaceFirstChar { it.uppercase() }
                val layaUrg = decisions["urgency"]?.choice?.replaceFirstChar { it.uppercase() }
                val conf = decisions["category"]?.confidence ?: result.confidence.toFloat()
                val latency = System.currentTimeMillis() - startTime
                lastInferenceLatencyMs = latency
                lastInferenceMode = "LAYA Decision Engine (<5ms)"
                return result.copy(
                    category = layaCat ?: result.category,
                    urgency = layaUrg ?: result.urgency,
                    confidence = conf.toDouble()
                )
            }
        }
        val latency = System.currentTimeMillis() - startTime
        lastInferenceLatencyMs = latency
        lastInferenceMode = "Rule-based Regex"
        Log.d(TAG, "Rule-based Extraction Latency: ${latency}ms, found: ${result != null}")
        return result
    }

    suspend fun generateSmartReply(event: CapturedEvent): String {
        val llm = getOrLoadLlm()
        if (llm != null) {
            try {
                val prompt = """
                    You are a smart reply assistant. The user received a message containing a task.
                    Draft a short, natural, and polite reply confirming that the user will do the task.
                    Only output the reply text, no quotes or explanation.

                    Task: ${clamp(event.extractedWhat, MAX_FIELD_CHARS)}
                    Time: ${clamp(event.extractedWhen, 60)}
                    Reply:
                """.trimIndent()

                val reply = runLlm(llm, prompt)?.trim()
                if (!reply.isNullOrBlank()) return reply
            } finally {
                scheduleAutoUnload()
            }
        }

        val task = event.extractedWhat?.takeIf { it.isNotBlank() } ?: "task"
        val time = if (!event.extractedWhen.isNullOrBlank()) " by ${event.extractedWhen}" else ""
        return "Got it! I will take care of \"$task\"$time."
    }


    /**
     * Multi-turn streaming chatbot inference backed by [ChatContextManager].
     * Builds the prompt within the active model's KV-cache budget (estimated),
     * streams partial output deltas via [onPartial], and supports cooperative early stop via [isCancelled].
     */
    suspend fun streamContextualChatResponse(
        query: String,
        history: List<ChatHistoryEntity>,
        events: List<CapturedEvent>,
        memories: List<Memory>,
        settings: ChatSettings = ChatSettings(),
        attachment: ChatAttachment? = null,
        forcedSummary: String? = null,
        onContextBuilt: ((ContextWindowReport) -> Unit)? = null,
        onPartial: ((String) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): StreamingChatOutcome {
        val activeId = ModelCatalog.getActiveModelId(context)
        if (activeId == ModelCatalog.ID_LAYA && activeModelPath.isNullOrBlank()) {
            val installedLlmPath = ModelCatalog.models
                .firstOrNull { ModelCatalog.isLlmModel(it) && ModelCatalog.isInstalled(context, it.id) }
                ?.let { ModelCatalog.getModelFile(context, it.id).absolutePath }
            if (installedLlmPath != null) activeModelPath = installedLlmPath
        }

        val llm = getOrLoadLlm() ?: return StreamingChatOutcome(text = null, report = null)
        val loadedModelId = ModelCatalog.getActiveModelId(context)
        try {
            val built: BuiltChatPrompt = ChatContextManager.buildPrompt(
                query = query,
                history = history,
                events = events,
                memories = memories,
                modelId = loadedModelId,
                settings = settings,
                attachment = attachment,
                forcedSummary = forcedSummary,
            )
            onContextBuilt?.invoke(built.report)

            val raw = runLlm(
                llm = llm,
                prompt = built.prompt,
                temperature = settings.temperaturePreset.value,
                topK = settings.temperaturePreset.topK,
                maxPromptTokens = built.report.maxPromptTokens,
                onPartial = { partial ->
                    val cleaned = ChatOutputCleaner.clean(partial)
                    if (cleaned.isNotEmpty()) onPartial?.invoke(cleaned)
                },
                isCancelled = isCancelled
            ) ?: return StreamingChatOutcome(text = null, report = built.report, wasStoppedEarly = isCancelled?.invoke() == true)

            val finalText = ChatOutputCleaner.clean(raw).takeIf { it.isNotBlank() }
            return StreamingChatOutcome(
                text = finalText,
                report = built.report,
                wasStoppedEarly = isCancelled?.invoke() == true
            )
        } finally {
            scheduleAutoUnload()
        }
    }

    /**
     * Answers a general question.
     *
     * This is deliberately NOT the memory-RAG prompt: that one is told to answer only from the
     * user's task list and to say "I don't have that in my memory" otherwise, so with an empty
     * agenda it refused every question. Here the model may answer from its own knowledge and use
     * the user's context only when the question is actually about them.
     *
     * Returns null when the model is unavailable or produced nothing usable, so the caller can
     * fall back rather than print a canned line as if it were an answer.
     */
    suspend fun generateChatResponse(
        query: String,
        contextEvents: List<CapturedEvent> = emptyList(),
        memoryFacts: List<Pair<String, String>> = emptyList()
    ): String? {
        val llm = getOrLoadLlm()
        if (llm == null && ModelCatalog.isLayaEnabled(context)) {
            val app = context.applicationContext as? com.teamtokito.tokito.TokitoApp
            val engine = app?.layaDecisionEngine
            val safeQuery = clamp(query, MAX_QUERY_CHARS)
            if (engine != null && safeQuery.isNotBlank()) {
                val questions = listOf(
                    com.teamtokito.tokito.models.laya.LayaQuestion(
                        id = "decision",
                        instructions = "Determine response category or action",
                        options = listOf("task_query", "safety_check", "general_fact", "calendar_schedule"),
                        type = com.teamtokito.tokito.models.laya.QuestionType.CHOICE
                    ),
                    com.teamtokito.tokito.models.laya.LayaQuestion(
                        id = "urgency",
                        instructions = "Urgency of query",
                        options = listOf("high", "medium", "low"),
                        type = com.teamtokito.tokito.models.laya.QuestionType.SCORE
                    )
                )
                val decisions = engine.decide(safeQuery, questions)
                val decision = decisions["decision"]
                val conf = ((decision?.confidence ?: 0.95f) * 100).toInt()
                val qLower = safeQuery.lowercase()
                val matchingTasks = contextEvents.filter {
                    it.extractedWhat?.lowercase()?.contains(qLower) == true ||
                        it.rawText.lowercase().contains(qLower)
                }
                val matchingFacts = memoryFacts.filter {
                    it.first.lowercase().contains(qLower) || it.second.lowercase().contains(qLower)
                }
                if (matchingFacts.isNotEmpty() || matchingTasks.isNotEmpty()) {
                    return buildString {
                        append("LAYA [${decision?.choice?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }} · $conf% conf]:\n")
                        matchingFacts.take(3).forEach { append("• ${it.first}: ${it.second}\n") }
                        matchingTasks.take(3).forEach { append("• ${it.extractedWhat} (${it.extractedWhen ?: "No due date"})\n") }
                    }.trim()
                }
                return "LAYA Decision Engine (Non-autoregressive, < 5ms):\n" +
                    "• Evaluated: \"$safeQuery\"\n" +
                    "• Classification: ${decision?.choice?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }} ($conf% confidence)\n" +
                    "• Conformal Set: [${decision?.predictionSet?.joinToString(", ")}]\n" +
                    "• Urgency: ${decisions["urgency"]?.choice?.uppercase()}"
            }
        }

        if (llm == null) return null
        try {
            val safeQuery = clamp(query, MAX_QUERY_CHARS)
            if (safeQuery.isBlank()) return null

            val facts = memoryFacts.take(MAX_MEMORY_FACTS).joinToString("\n") {
                "- ${clamp(it.first, 40)}: ${clamp(it.second, 60)}"
            }
            val tasks = contextEvents
                .filter { it.status != "done" }
                .take(MAX_CHAT_EVENTS)
                .joinToString("\n") {
                    "- ${clamp(it.extractedWhat, 60).ifBlank { "Task" }} (${clamp(it.extractedWhen, 30).ifBlank { "no time set" }})"
                }
            val context = buildString {
                if (facts.isNotBlank()) append("Notes:\n").append(facts)
                if (tasks.isNotBlank()) append("Tasks:\n").append(tasks)
            }

            // This model file refuses general questions when it is addressed as an assistant:
            // even a correct <start_of_turn> chat prompt with a worked example came back with
            // "I am unable to provide information related to specific literary works". Plain
            // completion format sidesteps the persona - the model simply continues the pattern.
            val prompt = buildString {
                append("Q: What is the capital of Japan?\n")
                append("A: Tokyo.\n\n")
                append("Q: Who wrote Hamlet?\n")
                append("A: William Shakespeare.\n\n")
                if (context.isNotBlank()) append(context).append("\n\n")
                append("Q: ").append(safeQuery).append("\n")
                append("A:")
            }

            val raw = runLlm(llm, prompt) ?: return null
            val cleaned = raw
                .substringBefore("\nQ:")
                .substringBefore("<end_of_turn>")
                .replace("<eos>", " ")
                .removePrefix("A:")
                .trim()
                .trim('"')
                .trim()
            // A correct answer can be one character ("7"), so only blank output counts as no answer.
            return cleaned.takeIf { it.isNotBlank() }
        } finally {
            scheduleAutoUnload()
        }
    }

    /**
     * Summarizes safe cached emails using the loaded on-device LLM.
     * Excludes emails flagged as [EmailThreatScanner.DANGER] from model input to prevent
     * prompt injection, prepending a warning count if any were flagged.
     * Returns null when no on-device model is loaded.
     */
    /** Asks the model which tool (if any) a request needs; returns its raw JSON-ish reply, or null. */
    suspend fun pickTool(query: String): String? {
        val llm = getOrLoadLlm() ?: return null
        try {
            val prompt = "Pick a tool for the request. Reply with one line of JSON only.\n" +
                "Tools: person_lookup {\"name\"}, read_mail {\"filter\",\"unread\"}, calendar, reminders, none.\n" +
                "Request: what's on my calendar this week\n{\"tool\":\"calendar\"}\n" +
                "Request: what reminders do I have\n{\"tool\":\"reminders\"}\n" +
                "Request: who is Ravi Kumar\n{\"tool\":\"person_lookup\",\"name\":\"Ravi Kumar\"}\n" +
                "Request: any new mail from Amazon\n{\"tool\":\"read_mail\",\"filter\":\"Amazon\",\"unread\":true}\n" +
                "Request: tell me a joke\n{\"tool\":\"none\"}\n" +
                "Request: ${clamp(query, 200)}\n"
            return runLlm(llm, prompt, temperature = 0.05f)?.substringBefore("<end_of_turn>")?.trim()
        } finally {
            scheduleAutoUnload()
        }
    }

    suspend fun summarizeEmails(emails: List<CachedEmailEntity>): String? {
        if (emails.isEmpty()) return null
        val flaggedCount = emails.count { it.threatLevel == EmailThreatScanner.DANGER }
        val safeEmails = emails.filter { it.threatLevel != EmailThreatScanner.DANGER }.take(5)
        if (safeEmails.isEmpty()) {
            return "Warning: $flaggedCount email(s) were flagged as likely scams and excluded from summarization."
        }

        val llm = getOrLoadLlm() ?: return null
        try {
            val digest = safeEmails.joinToString("\n") { m ->
                val sender = clamp(m.fromAddress.substringBefore('<').trim().ifBlank { m.fromAddress }, 40)
                val subject = clamp(m.subject, 70)
                val preview = clamp(m.snippet.ifBlank { m.bodyText }, 140)
                "- From: $sender | Subject: $subject | Preview: $preview"
            }
            val prompt = clamp(
                "Summarize these emails concisely in bullet points, highlighting any deadlines, action items, or important updates:\n" +
                    digest +
                    "\nSummary:",
                MAX_PROMPT_CHARS
            )

            val raw = runLlm(llm, prompt) ?: return null
            val cleaned = raw
                .substringBefore("<end_of_turn>")
                .replace("<eos>", " ")
                .removePrefix("Summary:")
                .trim()
            if (cleaned.isBlank()) return null

            return if (flaggedCount > 0) {
                "Warning: $flaggedCount flagged scam email(s) excluded.\n\n$cleaned"
            } else {
                cleaned
            }
        } finally {
            scheduleAutoUnload()
        }
    }

    suspend fun generateRagResponse(query: String, contextEvents: List<CapturedEvent>): String {
        val llm = getOrLoadLlm()
        val safeQuery = clamp(query, MAX_QUERY_CHARS)

        if (llm != null) {
            try {
                // Only the most recent events fit in the prompt budget; the offline fallback below
                // still searches the full list.
                val contextString = contextEvents
                    .filter { it.status != "done" }
                    .take(MAX_CONTEXT_EVENTS)
                    .joinToString("\n") {
                        "- ${clamp(it.extractedWhat, 60).ifBlank { "Task" }} (Due: ${clamp(it.extractedWhen, 30).ifBlank { "unspecified" }}, Category: ${clamp(it.category, 20).ifBlank { "Personal" }})"
                    }

                val prompt = """
                    You are Tokito, a helpful personal assistant memory bot.
                    Answer the user's question based ONLY on the provided context of their tasks.
                    If the answer is not in the context, say "I don't have that in my memory."
                    Keep it conversational but concise.

                    Context (User's Tasks):
                    $contextString

                    Question: $safeQuery
                    Answer:
                """.trimIndent()

                val answer = runLlm(llm, prompt)?.trim()
                if (!answer.isNullOrBlank()) return answer
            } finally {
                scheduleAutoUnload()
            }
        }

        val queryLower = safeQuery.lowercase()
        val matching = if (queryLower.isBlank()) emptyList() else contextEvents.filter {
            it.extractedWhat?.lowercase()?.contains(queryLower) == true ||
                it.category?.lowercase()?.contains(queryLower) == true ||
                it.rawText.lowercase().contains(queryLower)
        }

        if (matching.isNotEmpty()) {
            return "Found in memory:\n" + matching.take(10).joinToString("\n") {
                "• ${it.extractedWhat ?: "Task"} (Due: ${it.extractedWhen ?: "N/A"}, Category: ${it.category ?: "Personal"})"
            }
        }

        if (contextEvents.isNotEmpty()) {
            return "Here are your active commitments:\n" + contextEvents.take(5).joinToString("\n") {
                "• ${it.extractedWhat ?: "Task"} (Due: ${it.extractedWhen ?: "N/A"}, Category: ${it.category ?: "Personal"})"
            }
        }

        return "I don't have that in my memory yet."
    }

    companion object {
        private const val TAG = "TokitoExtraction"

        private const val LOAD_MARKER = "llm-load-in-progress"
        private const val MAX_FAILED_LOADS = 2

        fun clearNativeCache(context: Context): Int {
            val dropped = context.cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".cache") }.orEmpty()
            dropped.forEach { it.delete() }
            File(context.noBackupFilesDir, LOAD_MARKER).delete()
            return dropped.size
        }

        /** Shared input + output token budget passed to MediaPipe. */
        private const val MAX_TOKENS = 1280
        private const val INFERENCE_TIMEOUT_MS = 60_000L
        private const val MAX_MESSAGE_CHARS = 350
        private const val MAX_FIELD_CHARS = 120
        private const val MAX_QUERY_CHARS = 300
        private const val MAX_CONTEXT_EVENTS = 8
        private const val MAX_CHAT_EVENTS = 6
        private const val MAX_MEMORY_FACTS = 6
        private const val MAX_PROMPT_CHARS = 3200
        private const val MAX_PROMPT_TOKENS_EST = 960

        private fun words(vararg w: String) =
            Regex("\\b(" + w.joinToString("|") { Regex.escape(it) } + ")\\b", RegexOption.IGNORE_CASE)

        // Whole-word matching everywhere: substring checks turned "coffee" into a fee payment
        // and "amazing" into a timed task.
        private val CASUAL = Regex(
            "^(hi|hello|hey|yo|sup|good morning|good evening|good night|how are you|kya haal|wassup|ok|okay|cool|hmm|thanks|thank you)\\b.*",
            RegexOption.IGNORE_CASE
        )
        private val TASK_WORDS = words(
            "submit", "submission", "deck", "hackathon", "class", "fee", "fees", "pay", "payment", "kattali",
            "meeting", "meet", "call", "review", "assignment", "exam", "due", "deadline", "remind", "reminder",
            "lab", "record", "project", "presentation", "standup", "schedule", "appointment", "interview",
            "deliver", "send", "bring", "transfer", "bill", "invoice", "renew", "book", "ticket", "collect",
            "pickup", "pick up", "drop", "join", "attend", "complete", "finish", "prepare", "doctor", "visit"
        )
        private val TIME_WORDS = Regex("\\b(tomorrow|today|tonight|repu|lopu|ki|by|at)\\b", RegexOption.IGNORE_CASE)
        private val CLOCK = Regex("\\b\\d{1,2}(?::\\d{2})?\\s*(am|pm)\\b", RegexOption.IGNORE_CASE)
        private val ORDINAL = Regex("\\b\\d{1,2}(st|nd|rd|th)\\b", RegexOption.IGNORE_CASE)
        private val FIN_WORDS = words("fee", "fees", "kattali", "pay", "payment", "upi", "rs", "rupees", "bill", "invoice", "transfer")
        private val ACADEMIC_WORDS = words("deck", "hackathon", "class", "lab", "assignment", "exam", "record", "lecture", "college")
        private val WORK_WORDS = words("meeting", "standup", "sync", "client", "office", "interview")
        private val URGENT_WORDS = words("urgent", "asap", "marchipovaddu", "immediately", "today", "tonight", "now")
        private val SOON_WORDS = words("tomorrow", "repu", "by", "kal")
        private val FEE_WHAT = Regex("\\b(fee kattali|pay (?:the )?fees?|fees?)\\b", RegexOption.IGNORE_CASE)

        private val TIME_PATTERNS = listOf(
            Regex("\\b(tomorrow\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(today\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(repu\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|ki)?)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(\\d{1,2}(?:st|nd|rd|th)?\\s+lopu)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(by\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?\\s*(?:tomorrow|today)?)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(at\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm))\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(tomorrow|today|tonight|repu)\\b", RegexOption.IGNORE_CASE)
        )

        /**
         * Static rule-based extractor. Also used by the capture service while the LLM is still
         * warming up, so notifications are never parked as empty "pending" events.
         */
        fun ruleBased(text: String): ExtractedData? {
            val lower = text.lowercase()

            // 1. Noise filter: needs a task cue, or a time cue on a non-greeting message.
            val hasTaskIndicator = TASK_WORDS.containsMatchIn(lower)
            val hasTimeIndicator = TIME_WORDS.containsMatchIn(lower) ||
                CLOCK.containsMatchIn(lower) || ORDINAL.containsMatchIn(lower)
            if (!hasTaskIndicator && (!hasTimeIndicator || CASUAL.matches(lower))) {
                return ExtractedData(what = "", whenTime = "", who = "", category = "Personal", urgency = "Low", confidence = 0.0)
            }

            // 2. Extract When
            var whenTime = ""
            for (pattern in TIME_PATTERNS) {
                val match = pattern.find(text)
                if (match != null) {
                    whenTime = match.groupValues[1].trim()
                    break
                }
            }

            // 3. Extract Who / Location
            var who = ""
            val locationMatch = Regex("\\b(?:in|at|room|lab)\\s+([a-zA-Z0-9_\\-\\s]{2,15})\\b", RegexOption.IGNORE_CASE).find(text)
            if (locationMatch != null) {
                who = locationMatch.groupValues[0].trim()
            } else if (lower.contains("lab 2") || lower.contains("lab2")) {
                who = "Lab 2"
            }

            // 4. Extract Category & Urgency
            val category = when {
                FIN_WORDS.containsMatchIn(lower) -> "Work"
                ACADEMIC_WORDS.containsMatchIn(lower) -> "Academic"
                WORK_WORDS.containsMatchIn(lower) -> "Work"
                else -> "Personal"
            }

            val urgency = when {
                URGENT_WORDS.containsMatchIn(lower) -> "High"
                SOON_WORDS.containsMatchIn(lower) -> "Medium"
                else -> "Low"
            }

            // 5. Extract What
            val what = when {
                lower.contains("record submission") -> "Record submission"
                FEE_WHAT.containsMatchIn(lower) -> "Fee Payment"
                lower.contains("hackathon") && lower.contains("deck") -> "Submit hackathon deck"
                Regex("\\bclass\\b").containsMatchIn(lower) && (lower.contains("repu") || lower.contains("tomorrow")) -> "Attend Class"
                else -> {
                    var cleaned = text
                    if (whenTime.isNotBlank()) cleaned = cleaned.replace(whenTime, "", ignoreCase = true)
                    if (who.isNotBlank()) cleaned = cleaned.replace(who, "", ignoreCase = true)
                    cleaned = cleaned.replace(Regex("(?i)\\b(please|kindly|remember to|don't forget to|marchipovaddu)\\b"), "")
                        .replace(Regex("\\s+"), " ")
                        .trim(',', '.', ' ', '-', ':')
                    if (cleaned.length > 3) cleaned.take(60).trim() else text.take(60).trim()
                }
            }

            // Blank means "unknown"; callers store null. Never persist sentinel strings.
            return ExtractedData(
                what = what,
                whenTime = whenTime,
                who = who,
                category = category,
                urgency = urgency,
                confidence = if (what.isNotBlank() && whenTime.isNotBlank()) 0.90 else 0.70
            )
        }
    }
}

data class ExtractedData(
    val what: String,
    val whenTime: String,
    val who: String,
    val category: String,
    val urgency: String,
    val confidence: Double
)
