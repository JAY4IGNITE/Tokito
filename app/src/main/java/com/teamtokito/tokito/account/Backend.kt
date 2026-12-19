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
 * Backup storage on Supabase Storage (private bucket `backups`, one folder per user, enforced by
 * row-level security; see website/supabase/storage.sql). Every call carries the user's Supabase
 * access token.
 *
 * Only ciphertext leaves the phone: [com.teamtokito.tokito.backup.BackupCrypto] seals the backup
 * with AES-256-GCM under a key derived from the user's backup password, and the same code opens it
 * after download. The object names are fixed (`<uid>/b.bin`, `<uid>/m.json`) and the metadata holds
 * no device name or file contents.
 */
object Backend {

    private const val TAG = "TokitoBackend"
    private const val CONNECT_MS = 20_000
    private const val READ_MS = 75_000
    private const val BUCKET = "backups"
    private const val DATA = "b.bin"
    private const val META = "m.json"

    @Volatile
    internal var baseUrlOverride: String? = null

    @Volatile
    internal var uidProvider: () -> String? = { SessionManager.currentUser?.uid }

    private fun baseUrl(): String = baseUrlOverride ?: BuildConfig.SUPABASE_URL.trim()

    val isConfigured: Boolean get() = baseUrl().isNotBlank()

    @Volatile
    var idTokenProvider: (suspend () -> String?)? = null

    private fun objectUrl(name: String): URL {
        val uid = uidProvider()?.takeIf { it.isNotBlank() }
            ?: throw BackendException("Sign in required before syncing backups.", 401)
        return URL(baseUrl().trimEnd('/') + "/storage/v1/object/$BUCKET/$uid/$name")
    }

    private suspend fun open(url: URL, method: String): HttpURLConnection {
        if (!isConfigured) throw BackendException("Backup storage isn't set up in this build.")
        val token = idTokenProvider?.invoke()?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw BackendException("Sign in required before syncing backups.", 401)
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_MS
            readTimeout = READ_MS
            BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim().takeIf { it.isNotEmpty() }?.let { setRequestProperty("apikey", it) }
            setRequestProperty("Authorization", "Bearer $token")
        }
    }

    private suspend fun <T> withConnection(
        name: String,
        method: String,
        block: suspend (HttpURLConnection) -> T
    ): T = call {
        val conn = open(objectUrl(name), method)
        try {
            block(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun HttpURLConnection.errorText(): String =
        runCatching { errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()

    /** Storage reports a missing object as 404, or as 400 with a "not_found" body on older versions. */
    private fun isMissing(code: Int, body: String) =
        code == 404 || (code == 400 && (body.contains("not_found") || body.contains("Object not found")))

    private fun fail(conn: HttpURLConnection, body: String = conn.errorText()): Nothing {
        val code = conn.responseCode
        Log.w(TAG, "HTTP $code ${conn.url.path}: ${body.take(200)}")
        // Storage answers a row-level-security refusal with 400/403 and this wording.
        val denied = code == 403 || (code == 400 && body.contains("row-level security", ignoreCase = true))
        val message = when {
            code == 401 -> "Your session expired. Sign in again."
            denied -> "Verify your email before using backup."
            code == 404 -> "Nothing found."
            code == 413 -> "The backup is too large to upload."
            code == 429 -> "Too many attempts. Wait a few minutes and try again."
            code in 500..599 -> "The backup server had a problem. Try again shortly."
            else -> "Something went wrong ($code)."
        }
        throw BackendException(message, if (denied) 403 else code)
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

    /** Nothing to wake any more: Supabase doesn't sleep. Kept so callers need no change. */
    suspend fun wake() = Unit

    suspend fun backupMeta(): BackupMeta? = withConnection(META, "GET") { conn ->
        val code = conn.responseCode
        when {
            code == 200 -> BackupMeta.fromJson(JSONObject(conn.inputStream.bufferedReader().use { it.readText() }))
            else -> {
                val body = conn.errorText()
                if (isMissing(code, body)) null else fail(conn, body)
            }
        }
    }

    suspend fun uploadBackup(
        file: File,
        sha256: String,
        iterations: Int,
        saltBase64: String,
        device: String,
        onProgress: (Float) -> Unit
    ): BackupMeta {
        if (!file.exists() || file.length() <= 0L) throw BackendException("Backup file is missing or empty.")
        withConnection(DATA, "POST") { conn ->
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(file.length())
            conn.setRequestProperty("Content-Type", "application/octet-stream")
            conn.setRequestProperty("x-upsert", "true")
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
        }
        // The device name is not sent: the server learns nothing about the phone.
        val meta = BackupMeta(
            size = file.length(), sha256 = sha256, createdAt = java.time.Instant.now().toString(),
            formatVersion = com.teamtokito.tokito.backup.BackupCrypto.FORMAT_VERSION,
            kdf = com.teamtokito.tokito.backup.BackupCrypto.KDF_NAME,
            kdfIterations = iterations, kdfSalt = saltBase64, device = ""
        )
        // All values are numbers, hex, base64 or an ISO date, so no escaping is needed.
        val json = """{"size":${meta.size},"sha256":"${meta.sha256}","createdAt":"${meta.createdAt}",""" +
            """"formatVersion":${meta.formatVersion},"kdf":"${meta.kdf}",""" +
            """"kdfIterations":${meta.kdfIterations},"kdfSalt":"${meta.kdfSalt}"}"""
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        withConnection(META, "POST") { conn ->
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(jsonBytes.size.toLong())
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-upsert", "true")
            conn.outputStream.use { it.write(jsonBytes) }
            if (conn.responseCode !in 200..299) fail(conn)
        }
        return meta
    }

    suspend fun downloadBackup(target: File, onProgress: (Float) -> Unit) = withConnection(DATA, "GET") { conn ->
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

    suspend fun deleteBackup() {
        for (name in listOf(DATA, META)) {
            withConnection(name, "DELETE") { conn ->
                val code = conn.responseCode
                if (code !in 200..299) {
                    val body = conn.errorText()
                    if (!isMissing(code, body)) fail(conn, body)
                }
            }
        }
    }
}
