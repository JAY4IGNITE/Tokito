package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelDownloadManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BundleDownloadLogicTest {
    @Test
    fun testBundleSizeCalculation() {
        val totalBytes = ModelCatalog.getSentryBundleTotalSizeBytes()
        assertEquals(38_900_000L, totalBytes)
    }

    @Test
    fun testAllBundleModelsValid() {
        val bundleModels = ModelCatalog.SENTRY_BUNDLE_IDS.mapNotNull { ModelCatalog.getModelById(it) }
        assertEquals(2, bundleModels.size)
        bundleModels.forEach { model ->
            assertNotNull(model.downloadUrl)
            assertTrue(model.downloadUrl.startsWith("https://"))
            assertTrue(model.fileName.endsWith(".cact"))
            assertTrue(model.sizeBytes > 0L)
        }
    }

    @Test
    fun testBundleProgressComputation() {
        val totalBytes = ModelCatalog.getSentryBundleTotalSizeBytes()
        val halfDownloaded = totalBytes / 2
        val progress = halfDownloaded.toFloat() / totalBytes.toFloat()
        assertTrue(progress in 0.49f..0.51f)
    }
}
