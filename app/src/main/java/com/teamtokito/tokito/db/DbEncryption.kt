package com.teamtokito.tokito.db

import android.content.Context
import android.util.Log
import com.teamtokito.tokito.security.Vault
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom

/**
 * Encryption at rest for the whole Room database (SQLCipher, AES-256).
 *
 * The passphrase is random, 32 bytes, and lives in the [Vault] (sealed by the Android Keystore), so
 * the database file is useless without this phone. Backups therefore carry a *plain* copy
 * ([exportPlainCopy]) that is protected by the backup password instead, exactly like the Vault
 * files; a restore writes that plain file back and the next start encrypts it again.
 *
 * Nothing here deletes data on a hunch: an existing plain database is converted to a new file,
 * the copy is checked table by table against the original, and only then swapped in. Any failure
 * leaves the original untouched and the app keeps running on it, retrying on the next start.
 */
object DbEncryption {

    /** Vault file holding the passphrase; excluded from backups (see BackupManager). */
    const val KEY_FILE = "db_key"

    private const val TAG = "DbEncryption"
    private val PLAIN_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    @Volatile private var loaded = false

    private fun loadNative() {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                System.loadLibrary("sqlcipher")
                loaded = true
            }
        }
    }

    /** Hex text of a random key, as bytes: SQLCipher derives the real key from it. */
    fun passphrase(context: Context): ByteArray {
        Vault.read(context, KEY_FILE)?.let { return it }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val hex = raw.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.US_ASCII)
        Vault.write(context, KEY_FILE, hex)
        return hex
    }

    fun isPlain(file: File): Boolean {
        if (file.length() < PLAIN_HEADER.size) return false
        val head = ByteArray(PLAIN_HEADER.size)
        file.inputStream().use { it.read(head) }
        return head.contentEquals(PLAIN_HEADER)
    }

    /** Schema version stored in a plain database's header (offset 60), without opening it. */
    fun plainUserVersion(file: File): Int {
        val b = ByteArray(4)
        RandomAccessFile(file, "r").use { it.seek(60); it.readFully(b) }
        return ((b[0].toInt() and 0xff) shl 24) or ((b[1].toInt() and 0xff) shl 16) or
            ((b[2].toInt() and 0xff) shl 8) or (b[3].toInt() and 0xff)
    }

    /**
     * Makes the on-disk database ready to be opened. Returns true when Room should open it with the
     * key, false when it must be opened as it is (conversion failed; the data is still intact).
     */
    fun prepare(context: Context): Boolean {
        loadNative()
        val file = context.getDatabasePath(AppDatabase.NAME)
        if (!file.exists() || file.length() == 0L) return true
        if (!isPlain(file)) return true
        return try {
            encryptFile(file, passphrase(context))
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Could not encrypt the database; continuing unencrypted: ${t.message}", t)
            false
        }
    }

    /** Converts the plain database [file] into an encrypted one, in place, or throws and changes nothing. */
    internal fun encryptFile(file: File, pass: ByteArray) {
        loadNative()
        val converted = File(file.path + ".enc.tmp").apply { delete() }
        val before: Map<String, Long>
        val version: Int
        val plain = SQLiteDatabase.openDatabase(file.path, "", null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY, null)
        try {
            before = snapshot(plain)
            version = plain.rawQuery("PRAGMA user_version", null).use { it.moveToFirst(); it.getInt(0) }
            export(plain, converted, String(pass, Charsets.US_ASCII), "enc", version)
        } finally {
            plain.close()
        }

        val after = openAndSnapshot(converted, pass)
        if (after.first != before || after.second != version) {
            converted.delete()
            throw IllegalStateException("Encrypted copy does not match the original")
        }

        val backup = File(file.path + ".plain.bak").apply { delete() }
        if (!file.renameTo(backup)) { converted.delete(); throw IllegalStateException("Could not move the original aside") }
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
        if (!converted.renameTo(file)) {
            backup.renameTo(file)
            throw IllegalStateException("Could not move the encrypted copy into place")
        }
        if (openAndSnapshot(file, pass).first != before) {
            file.delete()
            backup.renameTo(file)
            throw IllegalStateException("Encrypted database failed its final check")
        }
        wipe(backup)
    }

    /** A plain copy of the live database for a backup. The caller deletes the returned file. */
    fun exportPlainCopy(context: Context): File {
        loadNative()
        val file = context.getDatabasePath(AppDatabase.NAME)
        val out = File(context.cacheDir, "backup-plain.db").apply { delete() }
        if (isPlain(file)) {
            AppDatabase.checkpointWal(context)
            file.copyTo(out, overwrite = true)
            return out
        }
        val pass = passphrase(context)
        val db = SQLiteDatabase.openDatabase(file.path, pass, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY, null)
        try {
            val version = db.rawQuery("PRAGMA user_version", null).use { it.moveToFirst(); it.getInt(0) }
            export(db, out, "", "plain", version)
        } finally {
            db.close()
        }
        return out
    }

    /** Decrypts [src] into the plain file [out]; used by tests and by [exportPlainCopy]'s twin path. */
    internal fun decryptFile(src: File, pass: ByteArray, out: File) {
        loadNative()
        out.delete()
        val db = SQLiteDatabase.openDatabase(src.path, pass, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY, null)
        try {
            val version = db.rawQuery("PRAGMA user_version", null).use { it.moveToFirst(); it.getInt(0) }
            export(db, out, "", "plain", version)
        } finally {
            db.close()
        }
    }

    private fun export(db: SQLiteDatabase, target: File, targetKey: String, alias: String, version: Int) {
        val path = target.path.replace("'", "''")
        db.execSQL("ATTACH DATABASE '$path' AS $alias KEY '${targetKey.replace("'", "''")}'")
        try {
            db.rawQuery("SELECT sqlcipher_export('$alias')", null).use { it.moveToFirst() }
            db.execSQL("PRAGMA $alias.user_version = $version")
        } finally {
            db.execSQL("DETACH DATABASE $alias")
        }
    }

    private fun openAndSnapshot(file: File, pass: ByteArray): Pair<Map<String, Long>, Int> {
        val db = SQLiteDatabase.openDatabase(file.path, pass, null, SQLiteDatabase.OPEN_READONLY, null)
        try {
            val version = db.rawQuery("PRAGMA user_version", null).use { it.moveToFirst(); it.getInt(0) }
            return snapshot(db) to version
        } finally {
            db.close()
        }
    }

    /** Row count of every table, which is what "the copy matches" means here. */
    private fun snapshot(db: SQLiteDatabase): Map<String, Long> {
        val names = db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%'",
            null
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        return names.associateWith { name ->
            db.rawQuery("SELECT COUNT(*) FROM \"${name.replace("\"", "\"\"")}\"", null).use { it.moveToFirst(); it.getLong(0) }
        }
    }

    /** Overwrites then deletes the leftover plain file so the old data is not lying around readable. */
    private fun wipe(file: File) {
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                val zeros = ByteArray(1 shl 16)
                var left = raf.length()
                while (left > 0) {
                    raf.write(zeros, 0, minOf(left, zeros.size.toLong()).toInt())
                    left -= zeros.size
                }
                raf.fd.sync()
            }
        }
        file.delete()
    }
}
