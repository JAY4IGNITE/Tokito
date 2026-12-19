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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class TokitoApp : Application() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        com.teamtokito.tokito.ui.AppLanguage.init(base)
    }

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
    private val chatHistoryMutex = Mutex()

    suspend fun writeMessageSync(message: com.teamtokito.tokito.db.entities.ChatHistoryEntity): Long? =
        withContext(Dispatchers.IO) {
            chatHistoryMutex.withLock {
                try {
                    database.chatHistoryDao().insertMessage(message)
                } catch (e: android.database.SQLException) {
                    Log.w("Tokito", "Unable to persist conversation", e)
                    null
                }
            }
        }

    suspend fun clearChatHistorySync() = withContext(Dispatchers.IO) {
        chatHistoryMutex.withLock {
            try {
                database.chatHistoryDao().deleteAllMessages()
            } catch (e: android.database.SQLException) {
                Log.w("Tokito", "Unable to clear conversation", e)
            }
        }
    }

    fun writeMessage(message: com.teamtokito.tokito.db.entities.ChatHistoryEntity) {
        appScope.launch {
            writeMessageSync(message)
        }
    }

    override fun onCreate() {
        super.onCreate()
        com.teamtokito.tokito.sync.ThreatSyncWorker.refresh(this)
        com.teamtokito.tokito.account.SessionManager.initialize(this)
        appScope.launch { com.teamtokito.tokito.security.ThreatHostList.ensureLoaded(this@TokitoApp) }
        // A killed backup or restore can leave decrypted copies behind; remove them on every start.
        // Done before any worker can start, so it can never delete a live backup's files.
        listOf("backup", "restore", "backup-plain.db").forEach { java.io.File(cacheDir, it).deleteRecursively() }
        appScope.launch {
            // Raw notification text (bank messages, OTPs) is kept 30 days, not forever.
            runCatching { database.notificationDao().deleteOlderThan(System.currentTimeMillis() - 30L * 24 * 3_600_000) }
        }
        // Resumes (or stops) the background mail check after every process start.
        // First drops any account from a provider this build no longer supports (Outlook).
        appScope.launch {
            runCatching {
                com.teamtokito.tokito.email.EmailRepository.purgeUnsupportedAccounts(this@TokitoApp)
                com.teamtokito.tokito.email.EmailSyncWorker.refresh(this@TokitoApp)
            }
        }
        // Warm DB, model catalog cache, embedders, and active inference engine off the UI thread
        // so initial activity launch and tab navigation never stall on flash storage.
        appScope.launch {
            runCatching {
                database.openHelper.readableDatabase
                // The language model ships inside the APK; the first start copies it to private storage.
                com.teamtokito.tokito.models.BundledModel.ensureInstalled(this@TokitoApp)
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
