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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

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

    private class DownloadSession(
        val modelId: String,
        val tmpFile: File,
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val connection: AtomicReference<HttpURLConnection?> = AtomicReference(null),
        val outStream: AtomicReference<FileOutputStream?> = AtomicReference(null),
        @Volatile var job: Job? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val startMutex = Mutex()
    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var currentSession: DownloadSession? = null

    private fun logI(tag: String, msg: String) { runCatching { Log.i(tag, msg) } }
    private fun logD(tag: String, msg: String) { runCatching { Log.d(tag, msg) } }
    private fun logW(tag: String, msg: String) { runCatching { Log.w(tag, msg) } }
    private fun logE(tag: String, msg: String, t: Throwable? = null) { runCatching { Log.e(tag, msg, t) } }

    fun isDownloading(): Boolean =
        _downloadState.value is DownloadState.Downloading || currentSession?.let { !it.cancelled.get() && it.job?.isActive == true } == true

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
        val session = currentSession ?: run {
            if (_downloadState.value is DownloadState.Downloading) _downloadState.value = DownloadState.Idle
            return
        }
        logI(TAG, "Cancelling model download for ${session.modelId}...")
        session.cancelled.set(true)
        _downloadState.value = DownloadState.Idle

        runCatching { session.outStream.getAndSet(null)?.close() }
        runCatching { session.connection.getAndSet(null)?.disconnect() }
        session.job?.cancel()
    }

    suspend fun startDownload(
        context: Context,
        model: ModelItem,
        token: String = BuildConfig.HF_TOKEN
    ): Boolean = withContext(Dispatchers.IO) {
        startMutex.withLock {
            val prev = currentSession
            if (prev != null) {
                if (!prev.cancelled.get() && prev.job?.isActive == true) {
                    logW(TAG, "Another download is already in progress.")
                    return@withContext false
                }
                // Wait for any cancelled download to finish closing sockets and cleaning its temp file.
                prev.job?.join()
            }

            if (model.id in ModelCatalog.SENTRY_BUNDLE_IDS || model.isRuleBased || model.downloadUrl.isBlank()) {
                _downloadState.value = DownloadState.Error(model.id, "Model cannot be downloaded.")
                return@withContext false
            }

            val destDir = ModelCatalog.getModelDir(context)
            val usableSpace = destDir.usableSpace
            val requiredSpace = model.sizeBytes + MIN_FREE_BUFFER_BYTES
            if (usableSpace < requiredSpace) {
                val msg = "Insufficient storage space. Need at least ${model.formattedSize}."
                logE(TAG, msg)
                _downloadState.value = DownloadState.Error(model.id, msg)
                return@withContext false
            }

            val targetFile = ModelCatalog.getModelFile(context, model.id)
            val tmpFile = File(destDir, "${model.fileName}.tmp")
            runCatching { tmpFile.delete() }
            val session = DownloadSession(modelId = model.id, tmpFile = tmpFile)
            currentSession = session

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
                    session.connection.set(conn)
                    var responseCode = conn.responseCode
                    if ((responseCode == 401 || responseCode == 403) && token.isNotBlank()) {
                        conn.disconnect()
                        conn = openStreamingConnection(model.downloadUrl, token)
                        session.connection.set(conn)
                        responseCode = conn.responseCode
                    }

                    if (session.cancelled.get() || !isActive) return@launch

                    if (responseCode !in 200..299) {
                        val errorDetail = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                        logE(TAG, "Download failed for ${model.id}: HTTP $responseCode, detail: $errorDetail")
                        val errorMsg = when (responseCode) {
                            401, 403 -> "Model repository is private or requires authorization (HTTP $responseCode)."
                            404 -> "Model file not found at repository (HTTP 404)."
                            else -> "Download failed with HTTP error $responseCode"
                        }
                        if (currentSession === session) {
                            _downloadState.value = DownloadState.Error(model.id, errorMsg)
                        }
                        return@launch
                    }

                    val headerLength = conn.contentLengthLong
                    val contentLength = headerLength.takeIf { it > 0 } ?: model.sizeBytes
                    val inStream = conn.inputStream
                    outStream = FileOutputStream(tmpFile)
                    session.outStream.set(outStream)

                    val buffer = ByteArray(BUFFER_SIZE)
                    var bytesRead = 0L
                    var lastUpdate = System.currentTimeMillis()
                    val startTime = System.currentTimeMillis()

                    var read = 0
                    while (!session.cancelled.get() && isActive && inStream.read(buffer).also { read = it } != -1) {
                        outStream.write(buffer, 0, read)
                        bytesRead += read

                        val now = System.currentTimeMillis()
                        if (now - lastUpdate >= PROGRESS_THROTTLE_MS || bytesRead == contentLength) {
                            val elapsedSec = (now - startTime) / 1000.0
                            val speed = if (elapsedSec > 0) (bytesRead / elapsedSec).toLong() else 0L
                            val progress = if (contentLength > 0) (bytesRead.toFloat() / contentLength).coerceIn(0f, 1f) else 0f
                            if (currentSession === session && !session.cancelled.get()) {
                                _downloadState.value = DownloadState.Downloading(
                                    modelId = model.id,
                                    bytesRead = bytesRead,
                                    totalBytes = contentLength,
                                    progress = progress,
                                    speedBytesPerSec = speed
                                )
                            }
                            lastUpdate = now
                        }
                    }

                    if (session.cancelled.get() || !isActive) {
                        logD(TAG, "Download loop terminated due to user cancellation.")
                        return@launch
                    }

                    outStream.flush()
                    outStream.close()
                    session.outStream.set(null)
                    outStream = null
                    inStream.close()

                    if (bytesRead <= 0L || (headerLength > 0L && bytesRead != headerLength)) {
                        runCatching { tmpFile.delete() }
                        val msg = "Download incomplete ($bytesRead of ${if (headerLength > 0) headerLength else contentLength} bytes). Please try again."
                        logE(TAG, msg)
                        if (currentSession === session) {
                            _downloadState.value = DownloadState.Error(model.id, msg)
                        }
                        return@launch
                    }

                    // Atomic rename
                    if (targetFile.exists()) targetFile.delete()
                    val renamed = tmpFile.renameTo(targetFile)
                    if (!renamed) {
                        tmpFile.copyTo(targetFile, overwrite = true)
                        tmpFile.delete()
                    }

                    ModelCatalog.invalidateCache()
                    if (currentSession === session) {
                        _downloadState.value = DownloadState.Completed(model.id)
                    }
                    logI(TAG, "Model ${model.id} downloaded successfully to ${targetFile.absolutePath}")

                } catch (e: CancellationException) {
                    logD(TAG, "Download job cancelled.")
                    runCatching { tmpFile.delete() }
                    if (currentSession === session) {
                        _downloadState.value = DownloadState.Idle
                    }
                } catch (t: Throwable) {
                    runCatching { tmpFile.delete() }
                    if (session.cancelled.get()) {
                        logD(TAG, "Download aborted by user: ${t.message}")
                        if (currentSession === session) {
                            _downloadState.value = DownloadState.Idle
                        }
                        return@launch
                    }
                    logE(TAG, "Download error for ${model.id}: ${t.message}", t)
                    if (currentSession === session) {
                        _downloadState.value = DownloadState.Error(model.id, t.message ?: "Download connection error.")
                    }
                } finally {
                    session.outStream.set(null)
                    session.connection.set(null)
                    runCatching { outStream?.close() }
                    runCatching { conn?.disconnect() }
                    if (session.cancelled.get()) {
                        runCatching { tmpFile.delete() }
                        if (currentSession === session) {
                            _downloadState.value = DownloadState.Idle
                        }
                    }
                    if (currentSession === session) {
                        currentSession = null
                    }
                }
            }
            session.job = job
            true
        }
    }

    /** Awaits completion of the current download job, if any (primarily for deterministic callers/tests). */
    suspend fun awaitCurrentDownload() {
        currentSession?.job?.join()
    }

    fun downloadBundle(
        context: Context,
        modelIds: List<String> = ModelCatalog.SENTRY_BUNDLE_IDS,
        token: String = BuildConfig.HF_TOKEN,
        onAllCompleted: () -> Unit = {}
    ): Job {
        return scope.launch {
            if (isDownloading()) return@launch
            for (id in modelIds) {
                val model = ModelCatalog.getModelById(id) ?: continue
                if (ModelCatalog.isInstalled(context, id)) continue
                val started = startDownload(context, model, token)
                if (started) {
                    currentSession?.job?.join()
                }
                if (_downloadState.value !is DownloadState.Completed && !ModelCatalog.isInstalled(context, id)) break
            }
            if (modelIds.all { ModelCatalog.isInstalled(context, it) }) {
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
        if (currentSession?.modelId == modelId) {
            cancelDownload()
        }
        val file = ModelCatalog.getModelFile(context, modelId)
        val success = deleteModelFile(file)
        com.teamtokito.tokito.services.ExtractionEngine.clearNativeCache(context)
        ModelCatalog.invalidateCache()
        if (success && ModelCatalog.getActiveModelId(context) == modelId) {
            ModelCatalog.setActiveModelId(context, ModelCatalog.ID_RULE_BASED)
        }
        return success
    }

    fun deleteAllModels(context: Context): Boolean {
        cancelDownload()
        val dir = ModelCatalog.getModelDir(context)
        dir.listFiles()?.forEach { it.delete() }
        com.teamtokito.tokito.services.ExtractionEngine.clearNativeCache(context)
        ModelCatalog.invalidateCache()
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
