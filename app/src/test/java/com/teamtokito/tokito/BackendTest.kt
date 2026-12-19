package com.teamtokito.tokito

import com.sun.net.httpserver.HttpServer
import com.teamtokito.tokito.account.Backend
import com.teamtokito.tokito.account.BackendException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files

class BackendTest {
    private lateinit var server: HttpServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("tokito_backend_test").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        Backend.baseUrlOverride = "http://127.0.0.1:${server.address.port}"
        Backend.idTokenProvider = { "test-verified-token" }
        Backend.uidProvider = { "user-1" }
    }

    @After
    fun tearDown() {
        Backend.baseUrlOverride = null
        Backend.idTokenProvider = null
        server.stop(0)
        tempDir.deleteRecursively()
    }

    @Test
    fun missingTokenThrows401BeforeNetwork() = runBlocking {
        Backend.idTokenProvider = { null }
        val ex = runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException
        assertNotNull(ex)
        assertEquals(401, ex!!.code)
    }

    @Test
    fun http401And403And404And429AreHandledExplicitly() = runBlocking {
        var nextStatus = 401
        server.createContext("/storage/v1/object/backups/user-1/m.json") { exchange ->
            val body = """{"error":"err"}""".toByteArray()
            exchange.sendResponseHeaders(nextStatus, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

        nextStatus = 401
        assertEquals(401, (runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException)?.code)

        nextStatus = 403
        val ex403 = runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException
        assertEquals(403, ex403?.code)
        assertTrue(ex403?.message?.contains("Verify", ignoreCase = true) == true)

        nextStatus = 429
        assertEquals(429, (runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException)?.code)

        nextStatus = 404
        assertNull(Backend.backupMeta())
    }

    @Test
    fun uploadSendsCiphertextWithUserTokenThenDownloadAndDeleteRoundTrip() = runBlocking {
        val stored = mutableMapOf<String, ByteArray>()
        val auth = mutableListOf<String?>()
        server.createContext("/storage/v1/object/backups/user-1/") { exchange ->
            val name = exchange.requestURI.path.substringAfterLast('/')
            auth += exchange.requestHeaders.getFirst("Authorization")
            when (exchange.requestMethod) {
                "POST" -> {
                    stored[name] = exchange.requestBody.readBytes()
                    exchange.sendResponseHeaders(200, -1)
                }
                "GET" -> {
                    val bytes = stored[name]!!
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "DELETE" -> {
                    stored.remove(name)
                    exchange.sendResponseHeaders(200, -1)
                }
            }
            exchange.close()
        }

        val src = File(tempDir, "up.chtb").apply { writeText("encrypted-payload") }
        val meta = Backend.uploadBackup(src, "abc123", 600_000, "c2FsdA==", "Pixel") {}
        assertEquals("", meta.device) // device name never leaves the phone
        assertEquals("encrypted-payload", String(stored["b.bin"]!!))
        assertTrue(!String(stored["m.json"]!!).contains("Pixel"))
        assertTrue(String(stored["m.json"]!!).contains("\"sha256\":\"abc123\""))

        val dst = File(tempDir, "download.chtb")
        Backend.downloadBackup(dst) {}
        assertEquals("encrypted-payload", dst.readText())

        Backend.deleteBackup()
        assertTrue(stored.isEmpty())
        assertTrue(auth.all { it == "Bearer test-verified-token" })
    }
}
