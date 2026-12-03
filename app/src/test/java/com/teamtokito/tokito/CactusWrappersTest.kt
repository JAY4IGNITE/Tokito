package com.teamtokito.tokito

import com.teamtokito.tokito.cactus.CactusEngine
import com.teamtokito.tokito.cactus.WhistleSTT
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CactusWrappersTest {
    @Test
    fun testCactusEngineAvailability() {
        val fakeDir = Files.createTempDirectory("tokito_cactus_test").toFile()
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
}
