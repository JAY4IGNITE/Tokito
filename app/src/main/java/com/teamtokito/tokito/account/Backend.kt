package com.teamtokito.tokito.account

import android.util.Log
import com.teamtokito.tokito.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Backup metadata as the server reports it. Only public values: no key, no password. */
data class BackupMeta(
    val size: Long,
    val sha256: String,
    val createdAt: String,
    val formatVersion: Int,
    val kdf: String,
    val kdfIterations: Int,
    val kdfSalt: String,
    val device: String
) {
    companion object {
        fun fromJson(o: JSONObject) = BackupMeta(
            size = o.optLong("size"), sha256 = o.optString("sha256"), createdAt = o.optString("createdAt"),
            formatVersion = o.optInt("formatVersion"), kdf = o.optString("kdf"),
            kdfIterations = o.optInt("kdfIterations"), kdfSalt = o.optString("kdfSalt"), device = o.optString("device")
        )
    }
}

class BackendException(message: String, val code: Int = 0) : Exception(message)

/**
 * The Tokito backend (Render + MongoDB). Every call carries the user's Firebase ID token; the server
 * verifies it and scopes everything to that user. Backups go up and come down as ciphertext only.
 *
 * The free Render instance sleeps when idle and can take up to a minute to wake, so timeouts are
 * generous and [wake] exists to start it early (e.g. while the user types the backup password).
 */
object Backend {

    private const val TAG = "TokitoBackend"
    private const val CONNECT_MS = 20_000
    private const val READ_MS = 75_000

    @Volatile
    internal var baseUrlOverride: String? = null

    private fun baseUrl(): String = baseUrlOverride ?: BuildConfig.BACKEND_URL

    val isConfigured: Boolean get() = baseUrl().isNotBlank()

    @Volatile
    var idTokenProvider: (suspend () -> String?)? = null

    private fun url(path: String) = URL(baseUrl().trimEnd('/') + path)

    private suspend fun open(path: String, method: String, requireAuth: Boolean = true): HttpURLConnection {
        if (!isConfigured) throw BackendException("Backup server isn't set up in this build.")
        val token = if (requireAuth) idTokenProvider?.invoke()?.trim()?.takeIf { it.isNotEmpty() } else null
        if (requireAuth && token == null) {
            throw BackendException("Sign in required before syncing backups.", 401)
        }
        return (url(path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_MS
            readTimeout = READ_MS
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
        }
    }

    private suspend fun <T> withConnection(
        path: String,
        method: String,
        requireAuth: Boolean = true,
        block: suspend (HttpURLConnection) -> T
    ): T = call {
        val conn = open(path, method, requireAuth = requireAuth)
        try {
            block(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun HttpURLConnection.errorText(): String =
        runCatching { errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()

    private fun fail(conn: HttpURLConnection): Nothing {
        val code = conn.responseCode
        val body = conn.errorText()
        Log.w(TAG, "HTTP $code ${conn.url.path}: ${body.take(200)}")
        val message = when (code) {
            401 -> "Your session expired. Sign in again."
            403 -> "Verify your email before using backup."
            404 -> "Nothing found."
            413 -> "The backup is too large to upload."
            429 -> "Too many attempts. Wait a few minutes and try again."
            in 500..599 -> "The backup server had a problem. Try again shortly."
            else -> "Something went wrong ($code)."
        }
        throw BackendException(message, code)
    }

    private suspend fun <T> call(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: BackendException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Request failed: ${e.javaClass.simpleName}: ${e.message}")
            throw BackendException("Couldn't reach the backup server. Check your connection.")
        }
    }

    /** Starts a sleeping free-tier instance. Errors are ignored. */
    suspend fun wake() {
        if (!isConfigured) return
        runCatching { withConnection("/health", "GET", requireAuth = false) { it.responseCode } }
    }

    suspend fun backupMeta(): BackupMeta? = withConnection("/v1/backup/meta", "GET") { conn ->
        when (conn.responseCode) {
            200 -> BackupMeta.fromJson(JSONObject(conn.inputStream.bufferedReader().use { it.readText() }))
            404 -> null
            else -> fail(conn)
        }
    }

    suspend fun uploadBackup(
        file: File,
        sha256: String,
        iterations: Int,
        saltBase64: String,
        device: String,
        onProgress: (Float) -> Unit
    ): BackupMeta = withConnection("/v1/backup", "PUT") { conn ->
        if (!file.exists() || file.length() <= 0L) throw BackendException("Backup file is missing or empty.")
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(file.length())
        conn.setRequestProperty("Content-Type", "application/octet-stream")
        conn.setRequestProperty("X-Backup-Format-Version", com.teamtokito.tokito.backup.BackupCrypto.FORMAT_VERSION.toString())
        conn.setRequestProperty("X-Backup-Kdf", com.teamtokito.tokito.backup.BackupCrypto.KDF_NAME)
        conn.setRequestProperty("X-Backup-Kdf-Iterations", iterations.toString())
        conn.setRequestProperty("X-Backup-Kdf-Salt", saltBase64)
        conn.setRequestProperty("X-Backup-Sha256", sha256)
        conn.setRequestProperty("X-Backup-Device", device.take(100))
        val total = file.length().coerceAtLeast(1)
        conn.outputStream.use { out ->
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var sent = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    sent += n
                    onProgress((sent.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        if (conn.responseCode !in 200..299) fail(conn)
        BackupMeta.fromJson(JSONObject(conn.inputStream.bufferedReader().use { it.readText() }))
    }

    suspend fun downloadBackup(target: File, onProgress: (Float) -> Unit) = withConnection("/v1/backup", "GET") { conn ->
        if (conn.responseCode != 200) fail(conn)
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var got = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    got += n
                    if (total > 0) onProgress((got.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
    }

    suspend fun deleteBackup() = withConnection("/v1/backup", "DELETE") { conn ->
        if (conn.responseCode !in 200..299 && conn.responseCode != 404) fail(conn)
    }
}
