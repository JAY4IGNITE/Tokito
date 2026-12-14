package com.teamtokito.tokito

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.teamtokito.tokito.account.Backend
import com.teamtokito.tokito.backup.BackupManager
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.documents.DocumentDraft
import com.teamtokito.tokito.documents.DocumentIntake
import com.teamtokito.tokito.documents.DocumentKind
import com.teamtokito.tokito.documents.ExtractedFields
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.Vault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppLockAndDataIntegrityTest {
    private lateinit var context: Context
    private lateinit var testDb: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        BackupManager.ownerProvider = {
            com.teamtokito.tokito.account.SessionManager.auth?.currentUser?.takeIf { it.isEmailVerified }?.uid
        }
        testDb.close()
    }

    @Test
    fun chatHistoryPersistsResponseMetadataAndClearsCleanly() = runBlocking {
        val dao = testDb.chatHistoryDao()
        dao.insertMessage(ChatHistoryEntity(role = "user", message = "Open settings"))
        dao.insertMessage(
            ChatHistoryEntity(
                role = "assistant",
                message = "Could not open settings.",
                actionLabel = "Error",
                failed = true,
                routedModelBadge = "Laya Engine"
            )
        )

        val recent = dao.recent(10).first()
        assertEquals(2, recent.size)
        assertEquals("Error", recent[1].actionLabel)
        assertTrue(recent[1].failed)
        assertEquals("Laya Engine", recent[1].routedModelBadge)

        dao.deleteAllMessages()
        assertEquals(0, dao.observeCount().first())
    }

    @Test
    fun backupKeyIsBoundToOwnerAndRejectsOtherAccountsOrUnboundKeys() = runBlocking {
        var currentOwner: String? = "test-owner-a"
        BackupManager.ownerProvider = { currentOwner }

        try {
            BackupManager.setPassword(context, "correct-horse-battery".toCharArray())
            assertTrue(BackupManager.hasPassword(context))

            // Switching to another user or signing out must hide/reject the previous owner's key.
            currentOwner = "test-owner-b"
            assertFalse(BackupManager.hasPassword(context))
            assertEquals(0L, BackupManager.status(context).lastBackupAt)

            currentOwner = null
            assertFalse(BackupManager.hasPassword(context))

            // Legacy unbound key without an owner field must also be rejected.
            Vault.write(
                context,
                "backup-key.bin",
                """{"key":"AAAA","salt":"BBBB","iterations":600000}""".toByteArray()
            )
            currentOwner = "test-owner-a"
            assertFalse(BackupManager.hasPassword(context))
        } finally {
            Vault.delete(context, "backup-key.bin")
            context.getSharedPreferences("tokito_backup", Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    @Test
    fun protectedPdfPasswordIsSealedAndCleanedUpOnDelete() = runBlocking {
        val draft = DocumentDraft(
            bytes = "%PDF-1.4\n".toByteArray(),
            mimeType = "application/pdf",
            pageCount = 7,
            fields = ExtractedFields(kind = DocumentKind.AADHAAR, name = "Test User"),
            pdfPassword = "TEST1999"
        )
        val id = DocumentIntake.save(context, draft, draft.fields, "Protected PDF Test")
        val doc = AppDatabase.getDatabase(context).personalDocumentDao().getById(id)
        assertNotNull(doc)
        try {
            assertEquals(7, doc!!.pageCount)
            assertEquals("TEST1999", DocumentIntake.readPdfPassword(context, doc))
        } finally {
            if (doc != null) {
                DocumentIntake.delete(context, doc)
                assertNull(DocumentIntake.readPdfPassword(context, doc))
            }
        }
    }

    @Test
    fun appLockRespectsImmediateRelockAndExternalTask() {
        val wasEnabled = AppLock.isEnabled(context)
        val oldAfter = AppLock.lockAfterMs(context)
        try {
            AppLock.setEnabled(context, true)
            AppLock.setLockAfterMs(context, 0L)
            assertTrue(AppLock.appNeedsUnlock(context) || !AppLock.isAvailable(context))
            AppLock.beginExternalTask()
            assertTrue(AppLock.isExternalTaskActive())
            AppLock.endExternalTask()
            assertFalse(AppLock.isExternalTaskActive())
        } finally {
            AppLock.setEnabled(context, wasEnabled)
            AppLock.setLockAfterMs(context, oldAfter)
        }
    }

    @Test
    fun backendUploadMetaDownloadDeleteRoundTrip() = runBlocking {
        var storedPayload: ByteArray? = null
        var storedSha = ""
        val socketServer = java.net.ServerSocket(0)
        val port = socketServer.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val thread = Thread {
            while (running.get()) {
                val sock = runCatching { socketServer.accept() }.getOrNull() ?: break
                sock.use { s ->
                    val input = s.getInputStream().bufferedReader()
                    val requestLine = input.readLine() ?: return@use
                    val method = requestLine.split(" ").firstOrNull() ?: "GET"
                    var contentLength = 0
                    val headers = mutableMapOf<String, String>()
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            val k = line.substring(0, idx).trim().lowercase()
                            val v = line.substring(idx + 1).trim()
                            headers[k] = v
                            if (k == "content-length") contentLength = v.toIntOrNull() ?: 0
                        }
                    }
                    val out = s.getOutputStream()
                    when (method) {
                        "PUT" -> {
                            val chars = CharArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = input.read(chars, read, contentLength - read)
                                if (r < 0) break
                                read += r
                            }
                            storedPayload = String(chars, 0, read).toByteArray()
                            storedSha = headers["x-backup-sha256"] ?: ""
                            val body = """{"size":${storedPayload!!.size},"sha256":"$storedSha","createdAt":"2026-12-13T10:00:00Z","formatVersion":1,"kdf":"pbkdf2","kdfIterations":600000,"kdfSalt":"c2FsdA==","device":"Pixel 8"}"""
                            out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                        }
                        "GET" -> {
                            val payload = storedPayload
                            if (payload == null) {
                                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            } else {
                                out.write("HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n".toByteArray())
                                out.write(payload)
                            }
                        }
                        "DELETE" -> {
                            storedPayload = null
                            out.write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray())
                        }
                    }
                    out.flush()
                }
            }
        }
        thread.start()
        Backend.baseUrlOverride = "http://127.0.0.1:$port"
        Backend.idTokenProvider = { "verified-token" }
        val tmp = java.io.File(context.cacheDir, "test-upload-${System.nanoTime()}.chtb")
        val dl = java.io.File(context.cacheDir, "test-download-${System.nanoTime()}.chtb")
        try {
            tmp.writeText("encrypted-android-payload")
            val meta = Backend.uploadBackup(tmp, "sha256hex", 600_000, "c2FsdA==", "Pixel 8") {}
            assertEquals(tmp.length(), meta.size)
            assertEquals("sha256hex", meta.sha256)
            Backend.downloadBackup(dl) {}
            assertEquals("encrypted-android-payload", dl.readText())
            Backend.deleteBackup()
            assertNull(storedPayload)
        } finally {
            running.set(false)
            runCatching { socketServer.close() }
            Backend.baseUrlOverride = null
            Backend.idTokenProvider = null
            tmp.delete()
            dl.delete()
        }
    }

    @Test
    fun emailVaultTokensAndRoomV9RoundTripAndCleanUp() = kotlinx.coroutines.runBlocking {
        val accountId = "test-acc-${System.nanoTime()}"
        val tokens = com.teamtokito.tokito.email.EmailTokens("access-xyz", "refresh-abc", 1800000000L)
        val dao = AppDatabase.getDatabase(context).emailDao()
        try {
            com.teamtokito.tokito.email.EmailTokenStore.saveTokens(context, accountId, tokens)
            val loaded = com.teamtokito.tokito.email.EmailTokenStore.loadTokens(context, accountId)
            assertEquals(tokens, loaded)

            val account = com.teamtokito.tokito.db.entities.EmailAccountEntity(
                id = accountId,
                provider = "GMAIL",
                emailAddress = "pixeltest@gmail.com",
                displayName = "Pixel Test"
            )
            dao.upsertAccount(account)
            dao.upsertEmails(
                listOf(
                    com.teamtokito.tokito.db.entities.CachedEmailEntity(
                        id = "$accountId:msg1",
                        accountId = accountId,
                        provider = "GMAIL",
                        remoteId = "msg1",
                        subject = "On-Device Verification",
                        snippet = "Encrypted locally",
                        isUnread = true
                    )
                )
            )
            assertEquals("pixeltest@gmail.com", dao.getAccountById(accountId)?.emailAddress)
            assertEquals(1, dao.getRecentEmailsForAccountSync(accountId).size)
        } finally {
            com.teamtokito.tokito.email.EmailTokenStore.deleteTokens(context, accountId)
            dao.deleteAllEmailsForAccount(accountId)
            dao.deleteAccountById(accountId)
            assertNull(com.teamtokito.tokito.email.EmailTokenStore.loadTokens(context, accountId))
            assertNull(dao.getAccountById(accountId))
        }
    }
}
