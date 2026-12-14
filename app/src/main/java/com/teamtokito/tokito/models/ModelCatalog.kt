package com.teamtokito.tokito.models

import android.content.Context
import java.io.File

enum class ModelCategory(val displayName: String) {
    GENERAL("General Assistant"),
    CODING("Code & Engineering"),
    SCIENCE("Science & Math"),
    SECURITY("Cyber Sentinel & Guard"),
    BUILT_IN("Built-in Micro Models")
}

data class ModelItem(
    val id: String,
    val name: String,
    val subtitle: String,
    val params: String,
    val quant: String,
    val sizeBytes: Long,
    val fileName: String,
    val downloadUrl: String,
    val description: String,
    val category: ModelCategory = ModelCategory.GENERAL,
    val isRecommended: Boolean = false,
    val isRuleBased: Boolean = false,
    val contextLengthTokens: Int = 1280
) {
    val formattedSize: String
        get() = when {
            sizeBytes <= 0L -> "0 MB"
            sizeBytes >= 1_000_000_000L -> "%.2f GB".format(sizeBytes / 1_000_000_000.0)
            else -> "%.0f MB".format(sizeBytes / 1_000_000.0)
        }
}

object ModelCatalog {

    const val ID_GEMMA_1_1 = "gemma-1.1-2b-cpu-int4"
    const val ID_QWEN_0_5B = "qwen-2.5-0.5b"
    const val ID_GEMMA_2B = "gemma-2b-cpu-int4"
    const val ID_GEMMA_2_2B = "gemma-2-2b-it"
    const val ID_TINYLLAMA_1_1B = "tinyllama-1.1b"
    const val ID_LLAMA_3_2_1B = "llama-3.2-1b"
    const val ID_SMOLLM_1_7B = "smollm2-1.7b"
    const val ID_GEMMA_3_1B = "gemma-3-1b"
    const val ID_PHI_3_5 = "phi-3.5-mini"
    const val ID_LFM_230M = "liquid-lfm-230m-q8"
    const val ID_LAYA = "laya-decision-engine"
    const val ID_RULE_BASED = "rule-based-nlp"
    const val ID_MIRAGE_VLM = "cactus-mirage-vlm"
    const val ID_WHISTLE_STT = "cactus-whistle-stt"

    val SENTRY_BUNDLE_IDS: List<String> = listOf(ID_WHISTLE_STT, ID_MIRAGE_VLM)

    private const val PREFS = "tokito_models"
    private const val KEY_ACTIVE = "active_model_id"
    private const val KEY_LAYA_ENABLED = "laya_enabled"
    private const val KEY_MIRAGE_ENABLED = "mirage_vlm_enabled"
    private const val KEY_WHISTLE_ENABLED = "whistle_stt_enabled"
    private const val LEGACY_PATH = "/data/local/tmp/gemma.bin"

    private val installedCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    @Volatile private var cachedActiveModelId: String? = null
    @Volatile private var cachedModelDir: File? = null

    fun invalidateCache() {
        installedCache.clear()
        cachedActiveModelId = null
        cachedModelDir = null
    }

    fun warmCache(context: Context) {
        val dir = getModelDir(context)
        models.forEach { m ->
            installedCache[m.id] = computeInstalled(context, dir, m.id)
        }
        getActiveModelId(context)
    }

    val models: List<ModelItem> = listOf(
        ModelItem(
            id = ID_WHISTLE_STT,
            name = "Whistle STT",
            subtitle = "Cactus Compute (Ultra-Compact Voice)",
            params = "16.9M",
            quant = "2-bit Cact",
            sizeBytes = 16_900_000L,
            fileName = "whistle.cact",
            downloadUrl = "https://huggingface.co/Cactus-Compute/whistle/resolve/main/whistle.cact",
            description = "Sub-17MB on-device speech-to-text model. Fast streaming transcription with scam keyword biasing and zero cloud telemetry.",
            category = ModelCategory.SECURITY,
            isRecommended = true
        ),
        ModelItem(
            id = ID_MIRAGE_VLM,
            name = "Mirage VLM",
            subtitle = "Cactus Compute (Ultra-Compact Vision)",
            params = "51.3M",
            quant = "2-bit Cact",
            sizeBytes = 22_000_000L,
            fileName = "mirage.cact",
            downloadUrl = "https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact",
            description = "Sub-25MB on-device Vision-Language Model. Single-pass OCR, document segmentation, spatial relations, and fake legal warrant detection in ~75ms.",
            category = ModelCategory.SECURITY,
            isRecommended = true
        ),
        ModelItem(
            id = ID_GEMMA_1_1,
            name = "Gemma 1.1 2B IT",
            subtitle = "Google DeepMind (Recommended)",
            params = "2.5B",
            quant = "INT4 CPU",
            sizeBytes = 1_346_427_328L,
            fileName = "gemma-1.1-2b-it-cpu-int4.bin",
            downloadUrl = "https://huggingface.co/AmareshHebbar/pocketllm-models/resolve/main/gemma-1.1-2b-it-cpu-int4.bin",
            description = "Instruction-tuned 2B model for on-device task extraction, smart replies, and question answering.",
            category = ModelCategory.GENERAL,
            isRecommended = true,
            contextLengthTokens = 2048
        ),
        ModelItem(
            id = ID_QWEN_0_5B,
            name = "Qwen 2.5 0.5B",
            subtitle = "Alibaba Cloud (Ultra-Fast LiteRT)",
            params = "0.5B",
            quant = "INT8 Task",
            sizeBytes = 546_660_344L,
            fileName = "qwen2.5-0.5b-instruct-q8.task",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            description = "Ultra-compact 0.5B parameter MediaPipe/LiteRT model running in ~500 MB RAM. Instant execution with minimal battery drain.",
            category = ModelCategory.GENERAL,
            isRecommended = true
        ),
        ModelItem(
            id = ID_TINYLLAMA_1_1B,
            name = "TinyLlama 1.1B",
            subtitle = "LiteRT Community",
            params = "1.1B",
            quant = "INT8 Task",
            sizeBytes = 1_100_000_000L,
            fileName = "tinyllama-1.1b-chat-q8.task",
            downloadUrl = "https://huggingface.co/litert-community/TinyLlama-1.1B-Chat-v1.0/resolve/main/TinyLlama-1.1B-Chat-v1.0_multi-prefill-seq_q8_ekv1280.task",
            description = "Lightweight 1.1B parameter chat model in official MediaPipe LiteRT task format.",
            category = ModelCategory.GENERAL
        ),
        ModelItem(
            id = ID_LLAMA_3_2_1B,
            name = "Llama 3.2 1B",
            subtitle = "Meta AI",
            params = "1B",
            quant = "INT8 Task",
            sizeBytes = 807_700_000L,
            fileName = "llama-3.2-1b-instruct.task",
            downloadUrl = "https://huggingface.co/litert-community/Llama-3.2-1B-Instruct/resolve/main/Llama-3.2-1B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            description = "State-of-the-art lightweight edge model from Meta for reasoning, task prioritization, and code assistance.",
            category = ModelCategory.CODING
        ),
        ModelItem(
            id = ID_SMOLLM_1_7B,
            name = "SmolLM2 1.7B",
            subtitle = "Hugging Face",
            params = "1.7B",
            quant = "INT8 Task",
            sizeBytes = 1_055_600_000L,
            fileName = "smollm2-1.7b-instruct.task",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM2-1.7B-Instruct/resolve/main/SmolLM2-1.7B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            description = "Specialized synthetic-data trained reasoning model with high academic and logical reasoning benchmarks.",
            category = ModelCategory.SCIENCE
        ),
        ModelItem(
            id = ID_GEMMA_3_1B,
            name = "Gemma 3 1B",
            subtitle = "Google DeepMind",
            params = "1B",
            quant = "INT8 Task",
            sizeBytes = 806_100_000L,
            fileName = "gemma-3-1b-it.task",
            downloadUrl = "https://huggingface.co/litert-community/gemma-3-1b-it/resolve/main/gemma-3-1b-it_multi-prefill-seq_q8_ekv1280.task",
            description = "Google's newest lightweight architecture optimized for edge devices.",
            category = ModelCategory.GENERAL
        ),
        ModelItem(
            id = ID_GEMMA_2B,
            name = "Gemma 2B IT",
            subtitle = "Google DeepMind",
            params = "2B",
            quant = "INT4 CPU",
            sizeBytes = 1_346_564_096L,
            fileName = "gemma-2b-it-cpu-int4.bin",
            downloadUrl = "https://huggingface.co/rperuman/gemma-2b-it-cpu-int4.bin/resolve/main/gemma-2b-it-cpu-int4.bin",
            description = "Base Gemma 2B instruction-tuned model for on-device natural language inference.",
            category = ModelCategory.GENERAL,
            contextLengthTokens = 2048
        ),
        ModelItem(
            id = ID_GEMMA_2_2B,
            name = "Gemma 2 2B IT",
            subtitle = "Google DeepMind",
            params = "2.6B",
            quant = "INT8 LiteRT",
            sizeBytes = 2_700_000_000L,
            fileName = "gemma2-2b-it.task",
            downloadUrl = "https://huggingface.co/litert-community/Gemma2-2B-IT/resolve/main/gemma2_q8_multi-prefill-seq_ekv1280.task",
            description = "Google's next-generation Gemma 2 architecture with sliding window attention.",
            category = ModelCategory.GENERAL
        ),
        ModelItem(
            id = ID_PHI_3_5,
            name = "Phi-3.5 Mini",
            subtitle = "Microsoft",
            params = "3.8B",
            quant = "INT8 Task",
            sizeBytes = 2_393_200_000L,
            fileName = "phi-3.5-mini-instruct.task",
            downloadUrl = "https://huggingface.co/litert-community/Phi-3.5-mini-instruct/resolve/main/Phi-3.5-mini-instruct_multi-prefill-seq_q8_ekv1280.task",
            description = "High-parameter reasoning model for deep analysis and complex queries on devices with 8GB+ RAM.",
            category = ModelCategory.SCIENCE
        ),
        ModelItem(
            id = ID_LFM_230M,
            name = "Liquid LFM 230M",
            subtitle = "Liquid AI (Ultra-Compact)",
            params = "230M",
            quant = "INT8 Task",
            sizeBytes = 246_598_496L,
            fileName = "liquid-lfm-230m.task",
            downloadUrl = "https://huggingface.co/AmareshHebbar/pocketllm-models/resolve/main/liquid-lfm-230m.task",
            description = "Ultra-compact 230M parameter model running in under 400 MB RAM with 128k context.",
            category = ModelCategory.GENERAL,
            contextLengthTokens = 4096
        ),
        ModelItem(
            id = ID_LAYA,
            name = "LAYA Decision Engine",
            subtitle = "Tokito Non-Autoregressive (<5ms)",
            params = "Embed",
            quant = "INT8",
            sizeBytes = 0L,
            fileName = "",
            downloadUrl = "",
            description = "Classifies requests and prioritizes commitments using on-device predictions.",
            category = ModelCategory.BUILT_IN,
            isRecommended = true,
            isRuleBased = true,
            contextLengthTokens = 2048
        ),
        ModelItem(
            id = ID_RULE_BASED,
            name = "Rule-Based Regex",
            subtitle = "Built-in commands",
            params = "0",
            quant = "None",
            sizeBytes = 0L,
            fileName = "",
            downloadUrl = "",
            description = "Handles supported commands on this phone without a model download.",
            category = ModelCategory.BUILT_IN,
            isRuleBased = true,
            contextLengthTokens = 2048
        )
    )

    fun getModelById(id: String): ModelItem? = models.find { it.id == id }

    fun getSentryBundleTotalSizeBytes(): Long =
        models.filter { it.id in SENTRY_BUNDLE_IDS }.sumOf { it.sizeBytes }

    fun isSentryBundleInstalled(context: Context): Boolean =
        SENTRY_BUNDLE_IDS.all { isInstalled(context, it) }

    fun getModelDir(context: Context): File =
        cachedModelDir ?: File((context.applicationContext ?: context).filesDir, "models").apply { mkdirs() }.also { cachedModelDir = it }

    fun resolveModelFile(dir: File, id: String): File {
        val model = getModelById(id)
        val name = model?.fileName?.takeIf { it.isNotBlank() } ?: "$id.bin"
        return File(dir, name)
    }

    fun getModelFile(context: Context, id: String): File =
        resolveModelFile(getModelDir(context), id)

    fun isInstalledInDir(dir: File, id: String): Boolean {
        if (id == ID_RULE_BASED || id == ID_LAYA) return true
        val localFile = resolveModelFile(dir, id)
        val expectedSize = getModelById(id)?.sizeBytes ?: 50_000_000L
        val minThreshold = if (expectedSize > 0L) (expectedSize * 0.7).toLong() else 10_000_000L
        return localFile.exists() && localFile.length() >= minThreshold
    }

    private fun computeInstalled(context: Context, dir: File, id: String): Boolean {
        if (isInstalledInDir(dir, id)) return true
        if (id == ID_GEMMA_1_1 || id == ID_GEMMA_2B) {
            val legacy = File(LEGACY_PATH)
            if (legacy.exists() && legacy.length() > 50_000_000L) return true
        }
        return false
    }

    fun isInstalled(context: Context, id: String): Boolean {
        if (id == ID_RULE_BASED || id == ID_LAYA) return true
        return installedCache.getOrPut(id) {
            computeInstalled(context, getModelDir(context), id)
        }
    }

    fun isLlmModel(model: ModelItem): Boolean =
        !model.isRuleBased && model.id != ID_MIRAGE_VLM && model.id != ID_WHISTLE_STT

    /** Primary assistant conversation modes shown in Ask mode switcher (excludes co-running engines like LAYA). */
    fun isSelectableAssistantMode(model: ModelItem): Boolean =
        !isCoRunningEngine(model.id) && (model.id == ID_RULE_BASED || isLlmModel(model))

    fun isCoRunningEngine(id: String): Boolean =
        id == ID_LAYA || id == ID_MIRAGE_VLM || id == ID_WHISTLE_STT

    fun isLayaEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_LAYA_ENABLED, true)

    fun isMirageEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_MIRAGE_ENABLED, true) && isInstalled(context, ID_MIRAGE_VLM)

    fun isWhistleEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_WHISTLE_ENABLED, true) && isInstalled(context, ID_WHISTLE_STT)

    fun setCoRunningEnabled(context: Context, id: String, enabled: Boolean) {
        val key = when (id) {
            ID_LAYA -> KEY_LAYA_ENABLED
            ID_MIRAGE_VLM -> KEY_MIRAGE_ENABLED
            ID_WHISTLE_STT -> KEY_WHISTLE_ENABLED
            else -> return
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(key, enabled)
            .apply()
    }

    fun isModelActive(context: Context, id: String): Boolean = when (id) {
        ID_LAYA -> isLayaEnabled(context)
        ID_MIRAGE_VLM -> isMirageEnabled(context)
        ID_WHISTLE_STT -> isWhistleEnabled(context)
        else -> getActiveModelId(context) == id
    }

    fun getActiveModelId(context: Context): String {
        cachedActiveModelId?.let { cached ->
            if (!isCoRunningEngine(cached) && isInstalled(context, cached)) return cached
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_ACTIVE, null)
        // Migrate legacy selection if LAYA or a Sentry/Cactus model was previously stored in KEY_ACTIVE.
        if (saved == ID_LAYA) {
            setCoRunningEnabled(context, ID_LAYA, true)
            val fallbackLlm = models.firstOrNull { isLlmModel(it) && isInstalled(context, it.id) }?.id ?: ID_RULE_BASED
            setActiveModelId(context, fallbackLlm)
            return fallbackLlm
        }
        val resolved = when {
            !saved.isNullOrBlank() && !isCoRunningEngine(saved) && isInstalled(context, saved) -> saved
            else -> ID_RULE_BASED
        }
        cachedActiveModelId = resolved
        return resolved
    }

    fun setActiveModelId(context: Context, id: String) {
        if (isCoRunningEngine(id)) {
            setCoRunningEnabled(context, id, true)
            return
        }
        cachedActiveModelId = id
        installedCache.remove(id)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE, id)
            .apply()
    }

    fun getActiveModelPath(context: Context): String? {
        val activeId = getActiveModelId(context)
        if (activeId == ID_RULE_BASED || activeId == ID_LAYA) return null
        val localFile = getModelFile(context, activeId)
        if (isInstalled(context, activeId) && localFile.exists()) {
            return localFile.absolutePath
        }
        val legacy = File(LEGACY_PATH)
        if (legacy.exists() && legacy.length() > 50_000_000L) {
            return legacy.absolutePath
        }
        return null
    }
    fun getInstalledModels(context: Context): List<ModelItem> =
        models.filter { isInstalled(context, it.id) }

    fun getModelByFilePath(path: String?): ModelItem? {
        if (path.isNullOrBlank()) return null
        val fileName = File(path).name
        return models.firstOrNull { it.fileName.isNotBlank() && it.fileName == fileName }
    }

    fun maxContextTokensFor(modelId: String?, requestedLimit: Int? = null): Int {
        val modelMax = getModelById(modelId.orEmpty())?.contextLengthTokens ?: 1280
        return if (requestedLimit != null && requestedLimit > 0) {
            minOf(modelMax, requestedLimit).coerceAtLeast(512)
        } else {
            modelMax
        }
    }
}
