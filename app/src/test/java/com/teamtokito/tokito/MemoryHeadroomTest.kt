package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelDownloadManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryHeadroomTest {

    @Test
    fun testRuleBasedAlwaysHasHeadroom() {
        val ruleBased = ModelCatalog.getModelById(ModelCatalog.ID_RULE_BASED)!!
        val (hasHeadroom, _) = ModelDownloadManager.verifyMemoryHeadroom(
            availableMemoryBytes = 50_000_000L, // even with very low RAM
            model = ruleBased
        )
        assertTrue("Rule-based engine must always pass headroom check", hasHeadroom)
    }

    @Test
    fun testLiquidLfmSufficientHeadroom() {
        val lfm = ModelCatalog.getModelById(ModelCatalog.ID_LFM_230M)!!
        // Model is ~246MB, required = 246MB + 600MB = 846MB. Provide 1.2GB:
        val (hasHeadroom, msg) = ModelDownloadManager.verifyMemoryHeadroom(
            availableMemoryBytes = 1_200_000_000L,
            model = lfm
        )
        assertTrue("1.2GB should be sufficient for 246MB model, got $msg", hasHeadroom)
        assertTrue(msg.contains("Sufficient RAM headroom"))
    }

    @Test
    fun testLargeModelBlocksWhenInsufficientHeadroom() {
        val gemma2 = ModelCatalog.getModelById(ModelCatalog.ID_GEMMA_2_2B)!!
        // Model is 2.7GB, required = 3.3GB. Provide only 1.5GB:
        val (hasHeadroom, msg) = ModelDownloadManager.verifyMemoryHeadroom(
            availableMemoryBytes = 1_500_000_000L,
            model = gemma2
        )
        assertFalse("1.5GB must fail headroom for 2.7GB model", hasHeadroom)
        assertTrue("Message should warn about low memory: $msg", msg.contains("Safe execution requires"))
    }
}
