package com.teamtokito.tokito

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.teamtokito.tokito.db.DbEncryption
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs the real conversion on a throwaway database, never on the app's own. */
@RunWith(AndroidJUnit4::class)
class DbEncryptionTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "dbenc").apply { mkdirs() }
    private val pass = "0123456789abcdef0123456789abcdef".toByteArray()

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun makePlain(name: String): File {
        val f = File(dir, name)
        SQLiteDatabase.openOrCreateDatabase(f, null).use { db ->
            db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY, body TEXT NOT NULL)")
            repeat(50) { db.execSQL("INSERT INTO notes (body) VALUES ('secret message $it')") }
            db.version = 10
        }
        return f
    }

    @Test
    fun plainDatabaseBecomesEncryptedAndKeepsEverything() {
        val f = makePlain("a.db")
        assertTrue(DbEncryption.isPlain(f))
        assertEquals(10, DbEncryption.plainUserVersion(f))

        DbEncryption.encryptFile(f, pass)

        assertFalse(DbEncryption.isPlain(f))
        assertFalse(String(f.readBytes(), Charsets.ISO_8859_1).contains("secret message"))
        assertFalse(File(f.path + ".plain.bak").exists())

        val plain = File(dir, "back.db")
        DbEncryption.decryptFile(f, pass, plain)
        assertTrue(DbEncryption.isPlain(plain))
        SQLiteDatabase.openDatabase(plain.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM notes", null).use { it.moveToFirst(); assertEquals(50, it.getInt(0)) }
            assertEquals(10, db.version)
        }
    }

    @Test
    fun wrongKeyCannotOpenIt() {
        val f = makePlain("b.db")
        DbEncryption.encryptFile(f, pass)
        val failed = runCatching { DbEncryption.decryptFile(f, "ffffffffffffffffffffffffffffffff".toByteArray(), File(dir, "x.db")) }.isFailure
        assertTrue(failed)
    }
}

/**
 * The restore path end to end on the real database: a plain file is put where the app's database
 * lives (what a restore does), the next open converts it, and Room reads the data back.
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseRestoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun count(db: com.teamtokito.tokito.db.AppDatabase, title: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM tasks WHERE title = '$title'").use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun plainRestoredFileIsEncryptedAndStillReadable() = kotlinx.coroutines.runBlocking {
        val marker = "__enc_marker__"
        val live = com.teamtokito.tokito.db.AppDatabase.getDatabase(context)
        live.taskDao().insertTask(com.teamtokito.tokito.db.entities.Task(title = marker))

        val plainCopy = DbEncryption.exportPlainCopy(context)
        assertTrue(DbEncryption.isPlain(plainCopy))
        com.teamtokito.tokito.db.AppDatabase.replaceDatabaseFiles(context, plainCopy.readBytes())
        plainCopy.delete()
        assertTrue(DbEncryption.isPlain(context.getDatabasePath(com.teamtokito.tokito.db.AppDatabase.NAME)))

        val reopened = com.teamtokito.tokito.db.AppDatabase.getDatabase(context)
        assertEquals(1, count(reopened, marker))
        assertFalse(DbEncryption.isPlain(context.getDatabasePath(com.teamtokito.tokito.db.AppDatabase.NAME)))

        reopened.openHelper.writableDatabase.execSQL("DELETE FROM tasks WHERE title = '$marker'")
    }
}
