package com.owlcoders.tokito

import com.owlcoders.tokito.models.DownloadState
import com.owlcoders.tokito.models.ModelCatalog
import com.owlcoders.tokito.models.ModelDownloadManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelDownloadManagerTest {

    @Test
    fun testInitialStateIsIdle() {
        assertEquals(DownloadState.Idle, ModelDownloadManager.downloadState.value)
    }

    @Test
    fun testDeleteModelRemovesFile() {
        val fakeDir = File(System.getProperty("java.io.tmpdir"), "tokito_download_test")
        fakeDir.mkdirs()
        try {
            val fakeModelFile = File(fakeDir, "test-model.bin")
            fakeModelFile.writeBytes(ByteArray(1024))
            assertTrue(fakeModelFile.exists())

            val deleted = ModelDownloadManager.deleteModelFile(fakeModelFile)
            assertTrue(deleted)
            assertFalse(fakeModelFile.exists())
        } finally {
            fakeDir.deleteRecursively()
        }
    }

    @Test
    fun testCancelDownloadResetsState() {
        ModelDownloadManager.cancelDownload()
        assertEquals(DownloadState.Idle, ModelDownloadManager.downloadState.value)
    }
}
