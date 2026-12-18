package com.teamtokito.tokito.models

import android.content.Context
import java.io.File

data class ModelItem(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val fileName: String,
    val isRuleBased: Boolean = false,
    val contextLengthTokens: Int = 1280
)

/**
 * Tokito ships one language model, inside the APK ([BundledModel] copies it to private storage on first
 * launch), so there is nothing to choose, download or manage. LAYA (the on-device decision engine) and
 * the rule-based path are not models the user sees: they run alongside and as the fallback while the
 * language model is still being prepared.
 */
object ModelCatalog {

    const val ID_QWEN = "qwen-3.5-0.8b"
    const val ID_LAYA = "laya-decision-engine"
    const val ID_RULE_BASED = "rule-based-nlp"

    /** Path of the model inside the APK's assets. */
    const val ASSET_PATH = "models/qwen3.5-0.8b-mixed48.litertlm"

    private const val PREFS = "tokito_models"
    private const val KEY_LAYA_ENABLED = "laya_enabled"

    private val installedCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    @Volatile private var cachedModelDir: File? = null

    val models: List<ModelItem> = listOf(
        ModelItem(
            id = ID_QWEN,
            name = "Tokito AI",
            sizeBytes = 486_539_264L,
            fileName = "qwen3.5-0.8b-mixed48.litertlm", contextLengthTokens = 3072
        ),
        ModelItem(id = ID_LAYA, name = "LAYA", sizeBytes = 0L, fileName = "", isRuleBased = true, contextLengthTokens = 2048),
        ModelItem(id = ID_RULE_BASED, name = "Instant Mode", sizeBytes = 0L, fileName = "", isRuleBased = true, contextLengthTokens = 2048)
    )

    fun invalidateCache() {
        installedCache.clear()
        cachedModelDir = null
    }

    fun warmCache(context: Context) {
        installedCache[ID_QWEN] = isInstalledInDir(getModelDir(context), ID_QWEN)
    }

    fun getModelById(id: String): ModelItem? = models.find { it.id == id }

    fun getModelDir(context: Context): File =
        cachedModelDir ?: File((context.applicationContext ?: context).filesDir, "models").apply { mkdirs() }.also { cachedModelDir = it }

    fun resolveModelFile(dir: File, id: String): File {
        val name = getModelById(id)?.fileName?.takeIf { it.isNotBlank() } ?: "$id.bin"
        return File(dir, name)
    }

    fun getModelFile(context: Context, id: String): File = resolveModelFile(getModelDir(context), id)

    /** Installed means the copy from the APK finished: the full size, not a partial file. */
    fun isInstalledInDir(dir: File, id: String): Boolean {
        if (id == ID_RULE_BASED || id == ID_LAYA) return true
        val expected = getModelById(id)?.sizeBytes ?: return false
        val file = resolveModelFile(dir, id)
        return file.exists() && file.length() == expected
    }

    fun isInstalled(context: Context, id: String): Boolean {
        if (id == ID_RULE_BASED || id == ID_LAYA) return true
        return installedCache.getOrPut(id) { isInstalledInDir(getModelDir(context), id) }
    }

    fun isLlmModel(model: ModelItem): Boolean = !model.isRuleBased

    fun isLayaEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LAYA_ENABLED, true)

    /** The language model once it is ready, Instant Mode until then. */
    fun getActiveModelId(context: Context): String =
        if (isInstalled(context, ID_QWEN)) ID_QWEN else ID_RULE_BASED

    fun getActiveModelPath(context: Context): String? =
        if (isInstalled(context, ID_QWEN)) getModelFile(context, ID_QWEN).absolutePath else null

    fun maxContextTokensFor(modelId: String?, requestedLimit: Int? = null): Int {
        val modelMax = getModelById(modelId.orEmpty())?.contextLengthTokens ?: 1280
        return if (requestedLimit != null && requestedLimit > 0) minOf(modelMax, requestedLimit).coerceAtLeast(512) else modelMax
    }
}
