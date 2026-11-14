package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelCatalogTest {

    @Test
    fun testCatalogContainsExpectedModels() {
        val models = ModelCatalog.models
        assertTrue("Catalog should contain at least 7 models", models.size >= 7)

        val recommendedModels = models.filter { it.isRecommended }.map { it.id }
        assertTrue("Catalog should have recommended models", recommendedModels.isNotEmpty())
        assertTrue("Should include Gemma 1.1 or Liquid LFM",
            recommendedModels.contains(ModelCatalog.ID_GEMMA_1_1) || recommendedModels.contains(ModelCatalog.ID_LFM_230M))

        val ruleBased = models.find { it.id == ModelCatalog.ID_RULE_BASED }
        assertNotNull("Catalog should contain rule-based engine", ruleBased)
        assertEquals(0L, ruleBased?.sizeBytes)

        val lfm = models.find { it.id == ModelCatalog.ID_LFM_230M }
        assertNotNull("Catalog should contain Liquid LFM 230M", lfm)
        assertEquals(com.teamtokito.tokito.models.ModelCategory.GENERAL, lfm?.category)
    }

    @Test
    fun testGetModelById() {
        val gemma = ModelCatalog.getModelById(ModelCatalog.ID_GEMMA_1_1)
        assertNotNull(gemma)
        assertEquals("Gemma 1.1 2B IT", gemma?.name)

        val nonExistent = ModelCatalog.getModelById("unknown_model_xyz")
        assertEquals(null, nonExistent)
    }

    @Test
    fun testModelFileResolution() {
        val fakeDir = File(System.getProperty("java.io.tmpdir"), "tokito_test_models")
        fakeDir.mkdirs()
        try {
            val file = ModelCatalog.resolveModelFile(fakeDir, ModelCatalog.ID_GEMMA_1_1)
            assertEquals("gemma-1.1-2b-it-cpu-int4.bin", file.name)
            assertEquals(fakeDir.absolutePath, file.parentFile?.absolutePath)
        } finally {
            fakeDir.deleteRecursively()
        }
    }
}
