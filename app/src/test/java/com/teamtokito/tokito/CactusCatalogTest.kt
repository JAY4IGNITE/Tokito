package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CactusCatalogTest {
    @Test
    fun testSentryBundleEntriesExist() {
        val mirage = ModelCatalog.models.find { it.id == ModelCatalog.ID_MIRAGE_VLM }
        val whistle = ModelCatalog.models.find { it.id == ModelCatalog.ID_WHISTLE_STT }

        assertNotNull("Mirage VLM must exist in catalog", mirage)
        assertEquals("mirage.cact", mirage!!.fileName)
        assertEquals(ModelCategory.SECURITY, mirage.category)
        assertTrue("Mirage should be around 22MB", mirage.sizeBytes in 20_000_000L..25_000_000L)

        assertNotNull("Whistle STT must exist in catalog", whistle)
        assertEquals("whistle.cact", whistle!!.fileName)
        assertEquals(ModelCategory.SECURITY, whistle.category)
        assertTrue("Whistle should be around 16.9MB", whistle.sizeBytes in 15_000_000L..18_000_000L)

        assertTrue(ModelCatalog.SENTRY_BUNDLE_IDS.contains(ModelCatalog.ID_WHISTLE_STT))
        assertTrue(ModelCatalog.SENTRY_BUNDLE_IDS.contains(ModelCatalog.ID_MIRAGE_VLM))
        assertTrue(ModelCatalog.getSentryBundleTotalSizeBytes() > 35_000_000L)
    }
}
