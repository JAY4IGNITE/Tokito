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
        assertTrue("Catalog should contain at least 4 models", models.size >= 4)

        val recommended = models.find { it.isRecommended }
        assertNotNull("Catalog should have a recommended model", recommended)
        assertEquals(ModelCatalog.ID_GEMMA_1_1, recommended?.id)

        val ruleBased = models.find { it.id == ModelCatalog.ID_RULE_BASED }
        assertNotNull("Catalog should contain rule-based engine", ruleBased)
        assertEquals(0L, ruleBased?.sizeBytes)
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
