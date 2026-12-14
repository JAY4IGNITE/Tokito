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
        server.createContext("/v1/backup/meta") { exchange ->
            val code = nextStatus
            val body = """{"error":"err"}""".toByteArray()
            exchange.sendResponseHeaders(code, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

        nextStatus = 401
        val ex401 = runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException
        assertEquals(401, ex401?.code)

        nextStatus = 403
        val ex403 = runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException
        assertEquals(403, ex403?.code)
        assertTrue(ex403?.message?.contains("Verify", ignoreCase = true) == true)

        nextStatus = 429
        val ex429 = runCatching { Backend.backupMeta() }.exceptionOrNull() as? BackendException
        assertEquals(429, ex429?.code)

        nextStatus = 404
        assertNull(Backend.backupMeta())
    }

    @Test
    fun downloadAndDeleteRoundTrip() = runBlocking {
        var storedPayload: ByteArray? = "encrypted-payload".toByteArray()
        server.createContext("/v1/backup") { exchange ->
            when (exchange.requestMethod) {
                "GET" -> {
                    val bytes = storedPayload!!
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "DELETE" -> {
                    storedPayload = null
                    exchange.sendResponseHeaders(204, -1)
                }
            }
        }

        val dst = File(tempDir, "download.chtb")
        Backend.downloadBackup(dst) {}
        assertEquals("encrypted-payload", dst.readText())

        Backend.deleteBackup()
        assertNull(storedPayload)
    }
}
