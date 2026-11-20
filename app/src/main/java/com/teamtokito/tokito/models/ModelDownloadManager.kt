package com.teamtokito.tokito.models

import android.content.Context
import android.util.Log
import com.teamtokito.tokito.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(
        val modelId: String,
        val bytesRead: Long,
        val totalBytes: Long,
        val progress: Float,
        val speedBytesPerSec: Long
    ) : DownloadState
    data class Completed(val modelId: String) : DownloadState
    data class Error(val modelId: String, val message: String) : DownloadState
}

object ModelDownloadManager {

    private const val TAG = "TokitoDownloader"
    private const val BUFFER_SIZE = 64 * 1024 // 64 KiB fixed streaming buffer to protect RAM
    private const val PROGRESS_THROTTLE_MS = 250L // 250 ms throttle to protect battery / CPU
    private const val MIN_FREE_BUFFER_BYTES = 200_000_000L // 200 MB safety buffer

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var currentTmpFile: File? = null

    @Volatile
    private var activeConnection: HttpURLConnection? = null

    @Volatile
    private var activeOutStream: FileOutputStream? = null

    @Volatile
    private var isCancelled: Boolean = false

    private fun logI(tag: String, msg: String) { runCatching { Log.i(tag, msg) } }
    private fun logD(tag: String, msg: String) { runCatching { Log.d(tag, msg) } }
    private fun logW(tag: String, msg: String) { runCatching { Log.w(tag, msg) } }
    private fun logE(tag: String, msg: String, t: Throwable? = null) { runCatching { Log.e(tag, msg, t) } }

    fun isDownloading(): Boolean = _downloadState.value is DownloadState.Downloading

    fun getAvailableMemoryBytes(context: Context): Long {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        return memoryInfo.availMem
    }

    /**
     * Proactive RAM Headroom Safety Gate.
     * Validates that device has sufficient free RAM for the model + 600MB OS/App headroom
     * to prevent Low Memory Killer (LMK) crash terminations.
     */
    fun verifyMemoryHeadroom(availableMemoryBytes: Long, model: ModelItem): Pair<Boolean, String> {
        if (model.isRuleBased || model.sizeBytes == 0L) {
            return Pair(true, "Zero RAM footprint required")
        }
        val requiredHeadroom = model.sizeBytes + 600_000_000L
        val availMb = availableMemoryBytes / 1_000_000L
        val requiredMb = requiredHeadroom / 1_000_000L

        return if (availableMemoryBytes >= requiredHeadroom) {
            Pair(true, "Sufficient RAM headroom (${availMb} MB free, safe execution)")
        } else {
            Pair(false, "Device has only ${availMb} MB free RAM. Safe execution requires ${requiredMb} MB headroom to avoid system termination.")
        }
    }

    fun verifyMemoryHeadroom(context: Context, model: ModelItem): Pair<Boolean, String> {
        return verifyMemoryHeadroom(getAvailableMemoryBytes(context), model)
    }

    fun cancelDownload() {
        logI(TAG, "Cancelling model download...")
        isCancelled = true
        val job = activeJob
        activeJob = null

        // Immediately update state to Idle so the UI updates without delay
        _downloadState.value = DownloadState.Idle

        // Close stream and socket to immediately unblock any reading thread
        runCatching { activeOutStream?.close() }
        activeOutStream = null
        runCatching { activeConnection?.disconnect() }
        activeConnection = null

        job?.cancel()

        scope.launch(Dispatchers.IO) {
            currentTmpFile?.let { tmp ->
                runCatching { tmp.delete() }
            }
            currentTmpFile = null
            logI(TAG, "Model download cancelled and cleaned up.")
        }
    }

    suspend fun startDownload(
        context: Context,
        model: ModelItem,
        token: String = BuildConfig.HF_TOKEN
    ): Boolean = withContext(Dispatchers.IO) {
        if (isDownloading()) {
            logW(TAG, "Another download is already in progress.")
            return@withContext false
        }
        if (model.isRuleBased || model.downloadUrl.isBlank()) {
            _downloadState.value = DownloadState.Error(model.id, "Model cannot be downloaded.")
            return@withContext false
        }

        // 1. Storage check before connecting
        val usableSpace = context.filesDir.usableSpace
        val requiredSpace = model.sizeBytes + MIN_FREE_BUFFER_BYTES
        if (usableSpace < requiredSpace) {
            val msg = "Insufficient storage space. Need at least ${model.formattedSize}."
            logE(TAG, msg)
            _downloadState.value = DownloadState.Error(model.id, msg)
            return@withContext false
        }

        isCancelled = false
        val destDir = ModelCatalog.getModelDir(context)
        val targetFile = ModelCatalog.getModelFile(context, model.id)
        val tmpFile = File(destDir, "${model.fileName}.tmp")
        currentTmpFile = tmpFile

        _downloadState.value = DownloadState.Downloading(
            modelId = model.id,
            bytesRead = 0L,
            totalBytes = model.sizeBytes,
            progress = 0f,
            speedBytesPerSec = 0L
        )

        val job = scope.launch {
            var conn: HttpURLConnection? = null
            var outStream: FileOutputStream? = null
            try {
                // Connect without token first to avoid fine-grained user token mismatch on public repos
                conn = openStreamingConnection(model.downloadUrl, null)
                activeConnection = conn
                var responseCode = conn.responseCode
                if ((responseCode == 401 || responseCode == 403) && !token.isNullOrBlank()) {
                    conn.disconnect()
                    conn = openStreamingConnection(model.downloadUrl, token)
                    activeConnection = conn
                    responseCode = conn.responseCode
                }

                if (isCancelled) return@launch

                if (responseCode !in 200..299) {
                    val errorDetail = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                    logE(TAG, "Download failed for ${model.id}: HTTP $responseCode, detail: $errorDetail")
                    val errorMsg = when (responseCode) {
                        401, 403 -> "Model repository is private or requires authorization (HTTP $responseCode)."
                        404 -> "Model file not found at repository (HTTP 404)."
                        else -> "Download failed with HTTP error $responseCode"
                    }
                    _downloadState.value = DownloadState.Error(model.id, errorMsg)
                    return@launch
                }

                val contentLength = conn.contentLengthLong.takeIf { it > 0 } ?: model.sizeBytes
                val inStream = conn.inputStream
                outStream = FileOutputStream(tmpFile)
                activeOutStream = outStream

                val buffer = ByteArray(BUFFER_SIZE)
                var bytesRead = 0L
                var lastUpdate = System.currentTimeMillis()
                val startTime = System.currentTimeMillis()

                var read = 0
                while (!isCancelled && inStream.read(buffer).also { read = it } != -1) {
                    outStream.write(buffer, 0, read)
                    bytesRead += read

                    val now = System.currentTimeMillis()
                    if (now - lastUpdate >= PROGRESS_THROTTLE_MS || bytesRead == contentLength) {
                        val elapsedSec = (now - startTime) / 1000.0
                        val speed = if (elapsedSec > 0) (bytesRead / elapsedSec).toLong() else 0L
                        val progress = if (contentLength > 0) (bytesRead.toFloat() / contentLength).coerceIn(0f, 1f) else 0f
                        _downloadState.value = DownloadState.Downloading(
                            modelId = model.id,
                            bytesRead = bytesRead,
                            totalBytes = contentLength,
                            progress = progress,
                            speedBytesPerSec = speed
                        )
                        lastUpdate = now
                    }
                }

                if (isCancelled) {
                    logD(TAG, "Download loop terminated due to user cancellation.")
                    return@launch
                }

                outStream.flush()
                outStream.close()
                activeOutStream = null
                outStream = null
                inStream.close()

                // Atomic rename
                if (targetFile.exists()) targetFile.delete()
                val renamed = tmpFile.renameTo(targetFile)
                if (!renamed) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }

                currentTmpFile = null
                _downloadState.value = DownloadState.Completed(model.id)
                logI(TAG, "Model ${model.id} downloaded successfully to ${targetFile.absolutePath}")

            } catch (e: CancellationException) {
                logD(TAG, "Download job cancelled.")
                runCatching { tmpFile.delete() }
                currentTmpFile = null
                _downloadState.value = DownloadState.Idle
            } catch (t: Throwable) {
                if (isCancelled) {
                    logD(TAG, "Download aborted by user: ${t.message}")
                    runCatching { tmpFile.delete() }
                    currentTmpFile = null
                    _downloadState.value = DownloadState.Idle
                    return@launch
                }
                logE(TAG, "Download error for ${model.id}: ${t.message}", t)
                runCatching { tmpFile.delete() }
                currentTmpFile = null
                _downloadState.value = DownloadState.Error(model.id, t.message ?: "Download connection error.")
            } finally {
                activeOutStream = null
                activeConnection = null
                runCatching { outStream?.close() }
                runCatching { conn?.disconnect() }
                if (isCancelled) {
                    runCatching { tmpFile.delete() }
                    currentTmpFile = null
                    _downloadState.value = DownloadState.Idle
                }
            }
        }
        activeJob = job
        true
    }

    fun downloadBundle(
        context: Context,
        modelIds: List<String> = ModelCatalog.SENTRY_BUNDLE_IDS,
        token: String = BuildConfig.HF_TOKEN,
        onAllCompleted: () -> Unit = {}
    ): Job {
        return scope.launch {
            for (id in modelIds) {
                if (isCancelled) break
                val model = ModelCatalog.getModelById(id) ?: continue
                if (ModelCatalog.isInstalled(context, id)) continue

                while (isDownloading() && !isCancelled) {
                    kotlinx.coroutines.delay(200)
                }
                if (isCancelled) break
                val started = startDownload(context, model, token)
                if (started) {
                    while (isDownloading() && !isCancelled) {
                        kotlinx.coroutines.delay(200)
                    }
                }
            }
            if (!isCancelled && modelIds.all { ModelCatalog.isInstalled(context, it) }) {
                withContext(Dispatchers.Main) {
                    onAllCompleted()
                }
            }
        }
    }

    private fun openStreamingConnection(initialUrl: String, token: String?): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 8) {
            val url = URL(currentUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                // Only send Hugging Face Authorization header to huggingface.co domains.
                // Redirects to CloudFront or S3 will fail if an unneeded Authorization header is sent.
                val host = url.host.lowercase()
                if (!token.isNullOrBlank() && (host == "huggingface.co" || host.endsWith(".huggingface.co"))) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                setRequestProperty("User-Agent", "Tokito-Android-Client/1.0")
            }

            val status = conn.responseCode
            if (status == HttpURLConnection.HTTP_MOVED_TEMP ||
                status == HttpURLConnection.HTTP_MOVED_PERM ||
                status == HttpURLConnection.HTTP_SEE_OTHER ||
                status == 307 || status == 308
            ) {
                val newUrl = conn.getHeaderField("Location")
                conn.disconnect()
                if (newUrl.isNullOrBlank()) throw IllegalStateException("Redirect missing Location header")
                currentUrl = if (newUrl.startsWith("http://") || newUrl.startsWith("https://")) {
                    newUrl
                } else {
                    URL(url, newUrl).toString()
                }
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects ($redirects)")
    }

    fun deleteModel(context: Context, modelId: String): Boolean {
        val file = ModelCatalog.getModelFile(context, modelId)
        val success = deleteModelFile(file)
        context.cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".cache") }?.forEach { it.delete() }
        File(context.noBackupFilesDir, "llm-load-in-progress").delete()
        if (success && ModelCatalog.getActiveModelId(context) == modelId) {
            ModelCatalog.setActiveModelId(context, ModelCatalog.ID_RULE_BASED)
        }
        return success
    }

    fun deleteAllModels(context: Context): Boolean {
        val dir = ModelCatalog.getModelDir(context)
        dir.listFiles()?.forEach { it.delete() }
        context.cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".cache") }?.forEach { it.delete() }
        File(context.noBackupFilesDir, "llm-load-in-progress").delete()
        ModelCatalog.setActiveModelId(context, ModelCatalog.ID_RULE_BASED)
        return true
    }

    fun deleteModelFile(file: File): Boolean {
        if (!file.exists()) return true
        val tmp = File(file.parentFile, "${file.name}.tmp")
        runCatching { tmp.delete() }
        return file.delete()
    }
}
