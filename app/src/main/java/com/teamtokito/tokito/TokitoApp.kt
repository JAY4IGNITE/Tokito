package com.teamtokito.tokito

import android.app.Application
import android.content.ComponentCallbacks2
import android.util.Log
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.services.ExtractionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TokitoApp : Application() {
    val database by lazy { AppDatabase.getDatabase(this) }

    // Pre-warm the LLM to avoid cold-start delays during demo.
    // @Volatile: published from an IO thread, read from main/other threads.
    @Volatile
    var extractionEngine: ExtractionEngine? = null
        private set

    val model2VecEmbedder: com.teamtokito.tokito.security.Model2VecEmbedder? by lazy {
        runCatching {
            com.teamtokito.tokito.security.Model2VecEmbedder(
                assets.open("models/m2v/m2v_vocab.txt"),
                assets.open("models/m2v/m2v_weights.bin")
            )
        }.getOrNull()
    }

    val semanticMemoryMatcher: com.teamtokito.tokito.automation.SemanticMemoryMatcher? by lazy {
        model2VecEmbedder?.let { com.teamtokito.tokito.automation.SemanticMemoryMatcher(it) }
    }

    val layaDecisionEngine: com.teamtokito.tokito.models.laya.LayaDecisionEngine? by lazy {
        model2VecEmbedder?.let { com.teamtokito.tokito.models.laya.LayaDecisionEngine(it) }
    }

    val threatVectorClassifier: com.teamtokito.tokito.security.ThreatVectorClassifier? by lazy {
        model2VecEmbedder?.let { com.teamtokito.tokito.security.ThreatVectorClassifier(it) }
    }

    val promptInjectionGuard: com.teamtokito.tokito.security.PromptInjectionGuard? by lazy {
        runCatching {
            com.teamtokito.tokito.security.PromptInjectionGuard.fromContext(this)
        }.getOrNull()
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Warm DB, model catalog cache, embedders, and active inference engine off the UI thread
        // so initial activity launch and tab navigation never stall on flash storage.
        appScope.launch {
            runCatching {
                database.openHelper.readableDatabase
                com.teamtokito.tokito.models.ModelCatalog.warmCache(this@TokitoApp)
                val activePath = com.teamtokito.tokito.models.ModelCatalog.getActiveModelPath(this@TokitoApp)
                val activeId = com.teamtokito.tokito.models.ModelCatalog.getActiveModelId(this@TokitoApp)
                val activeLabel = com.teamtokito.tokito.models.ModelCatalog.getModelById(activeId)?.name
                extractionEngine = ExtractionEngine(this@TokitoApp, activePath, activeLabel)
                model2VecEmbedder
            }.onFailure { t ->
                Log.e("TokitoApp", "Async backend warmup failed: ${t.message}", t)
                extractionEngine = null
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            appScope.launch {
                extractionEngine?.unloadModel()
            }
        }
    }
}
