package com.teamtokito.tokito.models

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val done: Long, val total: Long) : DownloadState
    data class Failed(val reason: String) : DownloadState
}

/**
 * Downloads the optional bigger language model once, resuming a partial file after a drop or a kill.
 * The file only gets its final name when it is exactly the expected size, so a half download is never loaded.
 * shortcut: runs while the app process lives, no foreground service; upgrade if users background it mid-download.
 */
object ModelDownloader {
    private const val TAG = "ModelDownloader"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state

    @Synchronized
    fun start(context: Context, onInstalled: suspend () -> Unit) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        val model = ModelCatalog.getModelById(ModelCatalog.ID_GEMMA)!!
        val target = ModelCatalog.getModelFile(app, model.id)
        val part = File(target.path + ".partial")
        _state.value = DownloadState.Running(part.length(), model.sizeBytes)
        job = scope.launch {
            try {
                if (target.parentFile!!.usableSpace < model.sizeBytes - part.length() + 64L * 1024 * 1024) {
                    _state.value = DownloadState.Failed("Not enough free storage"); return@launch
                }
                fetch(ModelCatalog.GEMMA_URL, part, model.sizeBytes)
                if (!isActive) return@launch
                if (part.length() != model.sizeBytes) { part.delete(); throw IOException("Incomplete download") }
                target.delete()
                if (!part.renameTo(target)) throw IOException("Could not save the model")
                ModelCatalog.invalidateCache()
                _state.value = DownloadState.Idle
                onInstalled()
            } catch (e: Exception) {
                if (isActive) {
                    Log.w(TAG, "Download failed: ${e.message}")
                    _state.value = DownloadState.Failed(e.message ?: "Download failed")
                }
            }
        }
    }

    fun cancel(context: Context) {
        job?.cancel()
        File(ModelCatalog.getModelFile(context, ModelCatalog.ID_GEMMA).path + ".partial").delete()
        _state.value = DownloadState.Idle
    }

    private fun fetch(url: String, part: File, total: Long) {
        var have = part.length().takeIf { it < total } ?: 0L.also { part.delete() }
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 20_000; c.readTimeout = 30_000
            if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
            val code = c.responseCode
            if (code == 200 && have > 0) { part.delete(); have = 0 } // server ignored Range
            else if (code != 200 && code != 206) throw IOException("Server answered $code")
            c.inputStream.use { input ->
                java.io.FileOutputStream(part, have > 0).use { out ->
                    val buf = ByteArray(1 shl 16)
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (!Thread.currentThread().isInterrupted && job?.isActive == false) return
                        out.write(buf, 0, n); have += n
                        val now = System.nanoTime()
                        if (now - last > 250_000_000L) { last = now; _state.value = DownloadState.Running(have, total) }
                    }
                }
            }
        } finally { c.disconnect() }
    }

    /** Frees the downloaded model; chat falls back to the bundled one. */
    fun delete(context: Context) {
        ModelCatalog.getModelFile(context, ModelCatalog.ID_GEMMA).delete()
        ModelCatalog.invalidateCache()
    }
}
