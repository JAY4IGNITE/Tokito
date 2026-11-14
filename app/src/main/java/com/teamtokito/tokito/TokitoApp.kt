package com.teamtokito.tokito

import android.app.Application
import android.app.PendingIntent
import android.util.Log
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.services.ExtractionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class TokitoApp : Application() {
    val database by lazy { AppDatabase.getDatabase(this) }

    // In-memory cache for deep-linking directly back to the exact notification intent.
    // Written from the notification listener's IO coroutines, so it must be thread-safe.
    val replyIntents: MutableMap<Int, PendingIntent> = ConcurrentHashMap()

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
        model2VecEmbedder?.let {
            val stream = runCatching { assets.open("models/m2v/domain_centroids.json") }.getOrNull()
            com.teamtokito.tokito.security.ThreatVectorClassifier(it, stream)
        }
    }

    val promptInjectionGuard: com.teamtokito.tokito.security.PromptInjectionGuard? by lazy {
        runCatching {
            com.teamtokito.tokito.security.PromptInjectionGuard.fromContext(this)
        }.getOrNull()
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.teamtokito.tokito.account.Auth.init(this)
        appScope.launch {
            try {
                val activePath = com.teamtokito.tokito.models.ModelCatalog.getActiveModelPath(this@TokitoApp)
                val activeId = com.teamtokito.tokito.models.ModelCatalog.getActiveModelId(this@TokitoApp)
                val activeLabel = com.teamtokito.tokito.models.ModelCatalog.getModelById(activeId)?.name
                extractionEngine = ExtractionEngine(this@TokitoApp, activePath, activeLabel)
            } catch (t: Throwable) {
                // ExtractionEngine already degrades to regex mode internally; this is the last
                // line of defence so a warm-up failure can never take the process down.
                Log.e("TokitoApp", "LLM warm-up failed, continuing without LLM: ${t.message}", t)
                extractionEngine = null
            }
        }
    }
}
