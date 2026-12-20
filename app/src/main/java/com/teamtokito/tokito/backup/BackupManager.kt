package com.teamtokito.tokito.backup

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Base64
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.teamtokito.tokito.account.Backend
import com.teamtokito.tokito.account.BackendException
import com.teamtokito.tokito.account.BackupMeta
import com.teamtokito.tokito.account.SessionManager
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.documents.IdentityStore
import com.teamtokito.tokito.security.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encrypted backup and restore, modelled on WhatsApp:
 *  - the user sets a backup password once; the key derived from it is kept on this phone sealed in
 *    the [Vault], so later backups (including automatic ones) don't ask again;
 *  - a backup is the database plus every vault file (documents, ID details), zipped, encrypted
 *    with [BackupCrypto], and only then uploaded. Plain copies exist only in the app's private
 *    cache and are deleted as soon as the encrypted file is written;
 *  - restoring downloads the ciphertext, and nothing on the phone is replaced until the password
 *    has decrypted the whole backup successfully.
 * The server keeps only the latest backup.
 */
object BackupManager {

    enum class Stage { Preparing, Encrypting, Uploading, Downloading, Decrypting, Restoring }

    private const val KEY_FILE = "backup-key.bin"
    private const val PREFS = "tokito_backup"
    private const val DB_ENTRY = "database/${AppDatabase.NAME}"
    private const val WORK = "tokito-auto-backup"
    private val opMutex = Mutex()

    @Volatile
    var ownerProvider: () -> String? = {
        SessionManager.currentUser?.takeIf { it.isEmailVerified }?.uid
    }

    enum class Frequency { Off, Daily, Weekly }

    data class Status(val lastBackupAt: Long, val lastBackupSize: Long, val frequency: Frequency, val wifiOnly: Boolean)

    fun status(context: Context): Status {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val currentOwner = owner() ?: return Status(0L, 0L, Frequency.Off, true)
        if (p.getString("owner", null) != currentOwner) return Status(0L, 0L, Frequency.Off, true)
        return Status(
            lastBackupAt = p.getLong("last_at", 0L),
            lastBackupSize = p.getLong("last_size", 0L),
            frequency = runCatching { Frequency.valueOf(p.getString("frequency", "Off")!!) }.getOrDefault(Frequency.Off),
            wifiOnly = p.getBoolean("wifi_only", true)
        )
    }

    private fun owner(): String? = ownerProvider()?.takeIf { it.isNotBlank() }

    fun hasPassword(context: Context): Boolean = runCatching { loadKey(context) != null }.getOrDefault(false)

    /** Derives and keeps the backup key. Takes a second or two by design (600,000 PBKDF2 rounds). */
    suspend fun setPassword(context: Context, password: CharArray) = opMutex.withLock {
        val activeOwner = owner() ?: throw BackendException("Sign in with a verified account first.", 401)
        val (encoded, salt, iterations) = withContext(Dispatchers.Default) {
            val salt = BackupCrypto.newSalt()
            val key = BackupCrypto.deriveKey(password, salt)
            Triple(key.encoded, salt, BackupCrypto.DEFAULT_ITERATIONS)
        }
        if (owner() != activeOwner) throw BackendException("Account changed. Sign in again.", 401)
        withContext(Dispatchers.IO) {
            storeKey(context, activeOwner, encoded, salt, iterations)
        }
    }

    private fun storeKey(context: Context, activeOwner: String, key: ByteArray, salt: ByteArray, iterations: Int) {
        val json = JSONObject()
            .put("owner", activeOwner)
            .put("key", Base64.encodeToString(key, Base64.NO_WRAP))
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iterations", iterations)
        Vault.write(context, KEY_FILE, json.toString().toByteArray())
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("owner", null) != activeOwner) {
            // On by default: a backup nobody remembers to run is no help on the next phone.
            setSchedule(context, Frequency.Daily, true)
            prefs.edit().putString("owner", activeOwner).remove("last_at").remove("last_size").remove("last_sha").apply()
        }
    }

    /**
     * True when the server's backup was not made or restored by this phone, so uploading would erase
     * another phone's data. Installs that backed up before [lastSha] was recorded count as their own.
     */
    internal fun isForeignBackup(serverSha: String?, lastSha: String?, lastBackupAt: Long): Boolean =
        serverSha != null && serverSha != lastSha && !(lastSha == null && lastBackupAt > 0L)

    private data class StoredKey(val key: ByteArray, val salt: ByteArray, val iterations: Int)

    private fun loadKey(context: Context, expectedOwner: String? = owner()): StoredKey? {
        val activeOwner = expectedOwner ?: return null
        val o = Vault.read(context, KEY_FILE)?.let { JSONObject(String(it)) } ?: return null
        val keyOwner = o.optString("owner", "")
        if (keyOwner.isBlank() || keyOwner != activeOwner) return null
        return StoredKey(
            Base64.decode(o.getString("key"), Base64.NO_WRAP),
            Base64.decode(o.getString("salt"), Base64.NO_WRAP),
            o.getInt("iterations")
        )
    }

    // ---------------------------------------------------------------- backup

    suspend fun backUpNow(context: Context, onProgress: (Stage, Float) -> Unit = { _, _ -> }): BackupMeta = opMutex.withLock {
        withContext(Dispatchers.IO) {
            val activeOwner = owner() ?: throw BackendException("Sign in required before backing up.", 401)
            val stored = loadKey(context, activeOwner) ?: throw IllegalStateException("Set a backup password first.")
            val cache = File(context.cacheDir, "backup").apply { mkdirs() }
            val plain = File(cache, "plain.zip")
            val sealed = File(cache, "backup.chtb")
            try {
                onProgress(Stage.Preparing, 0f)
                Backend.wake()
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (isForeignBackup(Backend.backupMeta()?.sha256, prefs.getString("last_sha", null), prefs.getLong("last_at", 0L))) {
                    throw BackendException(
                        "Your account has a backup from another phone. Restore it here, or delete it from the server to replace it.", 409
                    )
                }
                writeZip(context, plain)

                onProgress(Stage.Encrypting, 0f)
                plain.inputStream().use { input ->
                    sealed.outputStream().use { out ->
                        BackupCrypto.encrypt(input, out, SecretKeySpec(stored.key, "AES"), stored.salt, stored.iterations)
                    }
                }
                plain.delete()

                if (owner() != activeOwner) throw BackendException("Account changed. Backup cancelled.", 401)

                onProgress(Stage.Uploading, 0f)
                val meta = Backend.uploadBackup(
                    file = sealed,
                    sha256 = sha256Hex(sealed),
                    iterations = stored.iterations,
                    saltBase64 = Base64.encodeToString(stored.salt, Base64.NO_WRAP),
                    // HTTP headers must be ASCII; some device names are not.
                    device = "${Build.MANUFACTURER} ${Build.MODEL}".filter { it.code in 32..126 }.ifBlank { "Android" },
                    onProgress = { onProgress(Stage.Uploading, it) }
                )
                if (owner() == activeOwner) {
                    prefs.edit()
                        .putString("owner", activeOwner)
                        .putString("last_sha", meta.sha256)
                        .putLong("last_at", System.currentTimeMillis())
                        .putLong("last_size", meta.size)
                        .apply()
                }
                meta
            } finally {
                plain.delete()
                sealed.delete()
            }
        }
    }

    private fun writeZip(context: Context, target: File) {
        // A plain copy: the database key is bound to this phone, the backup password protects the file instead.
        val dbFile = com.teamtokito.tokito.db.DbEncryption.exportPlainCopy(context)

        try { ZipOutputStream(target.outputStream().buffered()).use { zip ->
            val manifest = JSONObject()
                .put("app", "tokito")
                .put("formatVersion", BackupCrypto.FORMAT_VERSION)
                .put("createdAt", System.currentTimeMillis())
                .put("databaseVersion", AppDatabase.VERSION)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString().toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(DB_ENTRY))
            dbFile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()

            // Vault files go in decrypted: the device key cannot leave this phone, so the backup
            // carries the plaintext, protected by the backup password instead. The backup key
            // itself is never included.
            for (name in Vault.list(context)) {
                if (isLocalOnly(name)) continue // keys and mail sign-in tokens stay on this phone
                val bytes = Vault.read(context, name) ?: continue
                zip.putNextEntry(ZipEntry("vault/$name"))
                zip.write(bytes)
                zip.closeEntry()
            }
        } } finally { dbFile.delete() }
    }

    // ---------------------------------------------------------------- restore

    /**
     * Downloads and decrypts the backup with [password], then replaces this phone's data with it.
     * Throws [BackupCrypto.WrongPasswordException] before anything is replaced if the password is
     * wrong. After success the caller should call [restartApp].
     */
    suspend fun restore(context: Context, password: CharArray, onProgress: (Stage, Float) -> Unit = { _, _ -> }) = opMutex.withLock {
        withContext(Dispatchers.IO) {
            val activeOwner = owner() ?: throw BackendException("Sign in required before restoring backups.", 401)
            val cache = File(context.cacheDir, "restore").apply { mkdirs() }
            val sealed = File(cache, "backup.chtb")
            val plain = File(cache, "plain.zip")
            try {
                onProgress(Stage.Downloading, 0f)
                Backend.downloadBackup(sealed) { onProgress(Stage.Downloading, it) }

                onProgress(Stage.Decrypting, 0f)
                val key = sealed.inputStream().buffered().use { input ->
                    val header = BackupCrypto.readHeader(input)
                    val key = BackupCrypto.deriveKey(password, header.salt, header.iterations)
                    plain.outputStream().use { out -> BackupCrypto.decrypt(input, out, key, header) }
                    Triple(key.encoded, header.salt, header.iterations)
                }

                onProgress(Stage.Restoring, 0f)
                // Entries are streamed to files, so a big backup never sits in memory.
                val entries = readZip(plain, File(cache, "entries").apply { mkdirs() })
                val dbFile = entries[DB_ENTRY] ?: throw BackupCrypto.CorruptBackupException("Backup has no database")
                if (owner() != activeOwner) throw BackendException("Account changed. Restore cancelled.", 401)

                // Order matters: new vault files first (a failure here leaves the database untouched),
                // then the database in one atomic rename, and only then the stale vault files.
                val restored = entries.filterKeys { it.startsWith("vault/") }
                    .mapKeys { it.key.removePrefix("vault/") }
                    .filterKeys { !isLocalOnly(it) }
                restored.forEach { (name, file) -> Vault.write(context, name, file.readBytes()) }
                AppDatabase.replaceDatabaseFiles(context, dbFile)
                for (name in Vault.list(context)) if (!isLocalOnly(name) && name !in restored) Vault.delete(context, name)
                // Keep the key so this phone can keep backing up without asking for the password.
                storeKey(context, activeOwner, key.first, key.second, key.third)
                // commit, not apply: the app restarts right after this and must remember whose backup it holds.
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("last_sha", sha256Hex(sealed)).commit()
                IdentityStore.invalidate()
            } finally {
                cache.deleteRecursively()
            }
        }
    }

    private const val MAX_RESTORE_BYTES = 128L * 1024L * 1024L

    /** Files that belong to this phone only and must never be backed up or overwritten by a restore. */
    private fun isLocalOnly(name: String) =
        name == KEY_FILE || name == com.teamtokito.tokito.db.DbEncryption.KEY_FILE || name.startsWith("email_tok_") || name.startsWith("session_")

    /** Streams the allowed zip entries into [dir], one file each, and returns entry name -> file. */
    private fun readZip(file: File, dir: File): Map<String, File> {
        val out = mutableMapOf<String, File>()
        var totalBytes = 0L
        val buf = ByteArray(16 * 1024)
        ZipInputStream(file.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                // Only the paths a Tokito backup can contain; anything else (or "..") is ignored.
                val allowed = name == "manifest.json" || name == DB_ENTRY ||
                    (name.startsWith("vault/") && name.removePrefix("vault/").matches(Regex("[A-Za-z0-9._-]+")))
                if (allowed && !entry.isDirectory) {
                    val target = File(dir, "e${out.size}")
                    target.outputStream().use { sink ->
                        while (true) {
                            val n = zip.read(buf)
                            if (n <= 0) break
                            totalBytes += n
                            if (totalBytes > MAX_RESTORE_BYTES) {
                                throw BackupCrypto.CorruptBackupException("Backup exceeds maximum allowed restore size.")
                            }
                            sink.write(buf, 0, n)
                        }
                    }
                    out[name] = target
                }
            }
        }
        return out
    }

    /** Relaunches Tokito so every screen reopens on the restored database. */
    fun restartApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, com.teamtokito.tokito.MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    // ---------------------------------------------------------------- automatic backups

    fun setSchedule(context: Context, frequency: Frequency, wifiOnly: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("frequency", frequency.name).putBoolean("wifi_only", wifiOnly).apply()
        val wm = WorkManager.getInstance(context)
        if (frequency == Frequency.Off) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(if (frequency == Frequency.Daily) 1L else 7L, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Runs a scheduled backup when a backup password exists; does nothing while signed out, and resumes after sign-in. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!BackupManager.hasPassword(applicationContext)) return Result.success()
        return try {
            BackupManager.backUpNow(applicationContext)
            Result.success()
        } catch (e: BackendException) {
            if (e.code == 409) {
                Result.failure() // another phone's backup: only the user can decide
            } else if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure()
            }
        } catch (e: IllegalStateException) {
            Result.failure()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
