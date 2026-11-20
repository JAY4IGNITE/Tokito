package com.teamtokito.tokito

import com.teamtokito.tokito.cactus.CactusEngine
import com.teamtokito.tokito.cactus.MirageVLM
import com.teamtokito.tokito.cactus.WhistleSTT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CactusWrappersTest {
    @Test
    fun testCactusEngineAvailability() {
        val fakeDir = File(System.getProperty("java.io.tmpdir"), "tokito_cactus_test")
        fakeDir.mkdirs()
        try {
            assertFalse(CactusEngine.isMirageAvailable(fakeDir))
            assertFalse(CactusEngine.isWhistleAvailable(fakeDir))
        } finally {
            fakeDir.deleteRecursively()
        }
    }

    @Test
    fun testWhistleDefaultKeywords() {
        val keywords = WhistleSTT.DEFAULT_SECURITY_KEYWORDS
        assertTrue(keywords.contains("digital arrest"))
        assertTrue(keywords.contains("cbi"))
        assertTrue(keywords.contains("kyc"))
        assertTrue(keywords.contains("otp"))
    }

    @Test
    fun testVisualFraudReportStructure() {
        val report = MirageVLM.VisualFraudReport(
            isFraudSuspected = true,
            confidence = 0.92f,
            indicators = listOf("Counterfeit emblem detected", "Deceptive UPI handle"),
            extractedUrgency = "Immediate arrest within 2 hours"
        )
        assertTrue(report.isFraudSuspected)
        assertEquals(2, report.indicators.size)
        assertEquals("Immediate arrest within 2 hours", report.extractedUrgency)
    }
}
