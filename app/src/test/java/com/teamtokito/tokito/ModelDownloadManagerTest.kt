package com.teamtokito.tokito

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.sun.net.httpserver.HttpServer
import com.teamtokito.tokito.models.DownloadState
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelDownloadManager
import com.teamtokito.tokito.models.ModelItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ModelDownloadManagerTest {

    private lateinit var tempDir: File
    private var server: HttpServer? = null

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("tokito_download_test").toFile()
        ModelCatalog.invalidateCache()
        ModelDownloadManager.cancelDownload()
    }

    @After
    fun tearDown() {
        ModelDownloadManager.cancelDownload()
        runBlocking { ModelDownloadManager.awaitCurrentDownload() }
        server?.stop(0)
        ModelCatalog.invalidateCache()
        tempDir.deleteRecursively()
    }

    private fun testContext(): Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = tempDir
        override fun getCacheDir(): File = tempDir
        override fun getNoBackupFilesDir(): File = tempDir
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            throw UnsupportedOperationException("Not needed")
        }
    }

    @Test
    fun testDeleteModelRemovesFile() {
        val fakeModelFile = File(tempDir, "test-model.bin")
        fakeModelFile.writeBytes(ByteArray(1024))
        assertTrue(fakeModelFile.exists())

        val deleted = ModelDownloadManager.deleteModelFile(fakeModelFile)
        assertTrue(deleted)
        assertFalse(fakeModelFile.exists())
    }

    @Test
    fun testConcurrentDownloadRejectedAndRetryAfterCancelSucceeds() = runBlocking {
        val firstChunkSent = CountDownLatch(1)
        val allowFinish = CountDownLatch(1)
        var requestCount = 0
        val payload = ByteArray(4096) { (it % 127).toByte() }

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/model.bin") { exchange ->
                requestCount++
                val attempt = requestCount
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { out ->
                    if (attempt == 1) {
                        out.write(payload, 0, 512)
                        out.flush()
                        firstChunkSent.countDown()
                        allowFinish.await(2, TimeUnit.SECONDS)
                    } else {
                        out.write(payload)
                    }
                }
            }
            start()
        }

        val item = ModelItem(
            id = "test-retry-model",
            name = "Test Model",
            subtitle = "Test",
            params = "1M",
            quant = "INT8",
            sizeBytes = payload.size.toLong(),
            fileName = "test-retry-model.bin",
            downloadUrl = "http://127.0.0.1:${server!!.address.port}/model.bin",
            description = "Test"
        )
        val ctx = testContext()

        assertTrue(ModelDownloadManager.startDownload(ctx, item, token = ""))
        assertTrue(firstChunkSent.await(2, TimeUnit.SECONDS))
        // Second concurrent start must be rejected while first is active.
        assertFalse(ModelDownloadManager.startDownload(ctx, item, token = ""))

        // Cancel first download and immediately retry; retry must cleanly await cleanup and succeed.
        ModelDownloadManager.cancelDownload()
        allowFinish.countDown()
        assertTrue(ModelDownloadManager.startDownload(ctx, item, token = ""))
        ModelDownloadManager.awaitCurrentDownload()

        val state = ModelDownloadManager.downloadState.value
        assertTrue("Expected Completed, got $state", state is DownloadState.Completed)
        val installed = ModelCatalog.getModelFile(ctx, item.id)
        assertTrue(installed.exists())
        assertEquals(payload.size.toLong(), installed.length())
    }

    @Test
    fun testTruncatedResponseFailsWithError() = runBlocking {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/truncated.bin") { exchange ->
                // Declare 4096 bytes but close after 256 bytes.
                exchange.sendResponseHeaders(200, 4096L)
                exchange.responseBody.use { out ->
                    out.write(ByteArray(256))
                }
            }
            start()
        }

        val item = ModelItem(
            id = "test-truncated-model",
            name = "Truncated",
            subtitle = "Test",
            params = "1M",
            quant = "INT8",
            sizeBytes = 4096L,
            fileName = "test-truncated-model.bin",
            downloadUrl = "http://127.0.0.1:${server!!.address.port}/truncated.bin",
            description = "Test"
        )
        val ctx = testContext()
        assertTrue(ModelDownloadManager.startDownload(ctx, item, token = ""))
        ModelDownloadManager.awaitCurrentDownload()

        val state = ModelDownloadManager.downloadState.value
        assertTrue("Expected Error for truncated download, got $state", state is DownloadState.Error)
        assertFalse(ModelCatalog.getModelFile(ctx, item.id).exists())
    }
}
