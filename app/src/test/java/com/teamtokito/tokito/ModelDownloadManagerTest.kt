package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelDownloadManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ModelDownloadManagerTest {

    @Test
    fun testDeleteModelRemovesFile() {
        val fakeDir = Files.createTempDirectory("tokito_download_test").toFile()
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
}
