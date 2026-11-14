package com.teamtokito.tokito.models

import android.content.Context
import java.io.File

enum class ModelCategory(val displayName: String) {
    GENERAL("General Assistant"),
    CODING("Code & Engineering"),
    SCIENCE("Science & Math"),
    HEALTH("Medical & Health"),
    FINANCE("Finance & Legal"),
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
    val isRuleBased: Boolean = false
) {
    val formattedSize: String
        get() = when {
            sizeBytes <= 0L -> "0 MB"
            sizeBytes >= 1_000_000_000L -> "%.2f GB".format(sizeBytes / 1_000_000_000.0)
            else -> "%.0f MB".format(sizeBytes / 1_000_000.0)
        }
}

object ModelCatalog {

    const val ID_LFM_230M = "liquid-lfm-230m-q8"
    const val ID_DEV_VIBES = "dev-vibes-522m"
    const val ID_DATA_SCIENTIST = "data-scientist-1_2g"
    const val ID_GEMMA_1_1 = "gemma-1.1-2b-cpu-int4"
    const val ID_GEMMA_2_2B = "gemma-2-2b-it"
    const val ID_GEMMA_2B = "gemma-2b-cpu-int4"
    const val ID_PHI_2 = "phi-2-cpu-int4"
    const val ID_RULE_BASED = "rule-based-nlp"

    private const val PREFS = "tokito_models"
    private const val KEY_ACTIVE = "active_model_id"
    private const val LEGACY_PATH = "/data/local/tmp/gemma.bin"

    val models: List<ModelItem> = listOf(
        ModelItem(
            id = ID_LFM_230M,
            name = "Liquid LFM 230M",
            subtitle = "Liquid AI (Vethos Day-0)",
            params = "230M",
            quant = "Q8_0 GGUF",
            sizeBytes = 246_600_000L,
            fileName = "GN_1_002.gguf",
            downloadUrl = "https://huggingface.co/LiquidAI/LFM-230M-GGUF/resolve/main/LFM-230M-Q8_0.gguf",
            description = "Ultra-compact 230M parameter model running in under 400 MB RAM with 128k context. Extremely responsive for mobile triage.",
            category = ModelCategory.GENERAL,
            isRecommended = true
        ),
        ModelItem(
            id = ID_DEV_VIBES,
            name = "Dev Vibes 522M",
            subtitle = "Code & Reasoning",
            params = "522M",
            quant = "Q4_K_M GGUF",
            sizeBytes = 340_000_000L,
            fileName = "dev_vibes_522m.gguf",
            downloadUrl = "https://huggingface.co/vethos-ai/dev-vibes-522m/resolve/main/dev-vibes-522m-q4_k_m.gguf",
            description = "Specialized offline model for code snippets, scripting, and developer debugging on-device.",
            category = ModelCategory.CODING
        ),
        ModelItem(
            id = ID_DATA_SCIENTIST,
            name = "Data Scientist 1.2B",
            subtitle = "Math & Data Analysis",
            params = "1.2B",
            quant = "Q4_K_M GGUF",
            sizeBytes = 780_000_000L,
            fileName = "data_scientist_1_2g.gguf",
            downloadUrl = "https://huggingface.co/vethos-ai/data-scientist-1_2g/resolve/main/data-scientist-1_2g-q4_k_m.gguf",
            description = "High-accuracy quantitative reasoning, mathematical parsing, and statistics assistant.",
            category = ModelCategory.SCIENCE
        ),
        ModelItem(
            id = ID_GEMMA_1_1,
            name = "Gemma 1.1 2B IT",
            subtitle = "Google DeepMind",
            params = "2.5B",
            quant = "INT4 CPU",
            sizeBytes = 1_350_000_000L,
            fileName = "gemma-1.1-2b-it-cpu-int4.bin",
            downloadUrl = "https://huggingface.co/AmareshHebbar/pocketllm-models/resolve/main/gemma-1.1-2b-it-cpu-int4.bin",
            description = "Instruction-tuned 2B model optimized for on-device task extraction, smart replies, and question answering.",
            category = ModelCategory.GENERAL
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
            description = "Google's next-generation Gemma 2 architecture with sliding window attention and enhanced knowledge.",
            category = ModelCategory.GENERAL
        ),
        ModelItem(
            id = ID_GEMMA_2B,
            name = "Gemma 2B IT",
            subtitle = "Google DeepMind",
            params = "2B",
            quant = "INT4 CPU",
            sizeBytes = 1_350_000_000L,
            fileName = "gemma-2b-it-cpu-int4.bin",
            downloadUrl = "https://huggingface.co/innermost47/gemma-2b-it-int4-mediapipe/resolve/main/gemma-2b-it-cpu-int4.bin",
            description = "Base Gemma 2B instruction-tuned model for on-device natural language inference.",
            category = ModelCategory.GENERAL
        ),
        ModelItem(
            id = ID_PHI_2,
            name = "Phi-2",
            subtitle = "Microsoft",
            params = "2.7B",
            quant = "INT4 CPU",
            sizeBytes = 1_700_000_000L,
            fileName = "phi-2-cpu-int4.bin",
            downloadUrl = "https://huggingface.co/AmareshHebbar/pocketllm-models/resolve/main/phi-2-cpu-int4.bin",
            description = "Microsoft's 2.7B parameter model demonstrating high reasoning and logical problem solving.",
            category = ModelCategory.CODING
        ),
        ModelItem(
            id = ID_RULE_BASED,
            name = "Rule-Based Regex",
            subtitle = "Zero-Overhead Built-in",
            params = "0",
            quant = "None",
            sizeBytes = 0L,
            fileName = "",
            downloadUrl = "",
            description = "Instant, offline rule-based natural language parser. Uses zero extra RAM and zero battery.",
            category = ModelCategory.BUILT_IN,
            isRuleBased = true
        )
    )

    fun getModelById(id: String): ModelItem? = models.find { it.id == id }

    fun getModelDir(context: Context): File =
        File(context.filesDir, "models").apply { mkdirs() }

    fun resolveModelFile(dir: File, id: String): File {
        val model = getModelById(id)
        val name = model?.fileName?.takeIf { it.isNotBlank() } ?: "$id.bin"
        return File(dir, name)
    }

    fun getModelFile(context: Context, id: String): File =
        resolveModelFile(getModelDir(context), id)

    fun isInstalled(context: Context, id: String): Boolean {
        if (id == ID_RULE_BASED) return true
        val localFile = getModelFile(context, id)
        if (localFile.exists() && localFile.length() > 50_000_000L) return true
        // Legacy fallback: check if gemma was pushed via adb
        if (id == ID_GEMMA_1_1 || id == ID_GEMMA_2B) {
            val legacy = File(LEGACY_PATH)
            if (legacy.exists() && legacy.length() > 50_000_000L) return true
        }
        return false
    }

    fun getActiveModelId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_ACTIVE, null)
        if (!saved.isNullOrBlank() && isInstalled(context, saved)) {
            return saved
        }
        // Auto-detect installed models
        for (m in models) {
            if (!m.isRuleBased && isInstalled(context, m.id)) {
                return m.id
            }
        }
        return ID_RULE_BASED
    }

    fun setActiveModelId(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE, id)
            .apply()
    }

    fun getActiveModelPath(context: Context): String? {
        val activeId = getActiveModelId(context)
        if (activeId == ID_RULE_BASED) return null
        val localFile = getModelFile(context, activeId)
        if (localFile.exists() && localFile.length() > 50_000_000L) {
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
}
