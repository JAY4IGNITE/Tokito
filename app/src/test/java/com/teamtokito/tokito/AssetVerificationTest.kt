package com.teamtokito.tokito

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AssetVerificationTest {

    @Test
    fun testOfflineModelAssetsExistAndMatchExpectedSizes() {
        val assetsDir = File("src/main/assets/models")
        assertTrue("Assets directory should exist", assetsDir.exists())

        val m2vDir = File(assetsDir, "m2v")
        assertTrue("m2v directory should exist", m2vDir.exists())

        val m2vWeights = File(m2vDir, "m2v_weights.bin")
        assertTrue("m2v_weights.bin should exist", m2vWeights.exists())
        assertEquals("m2v_weights.bin must be exactly 3,779,584 bytes (29528 * 64 * 2)", 3_779_584L, m2vWeights.length())

        val m2vVocab = File(m2vDir, "m2v_vocab.txt")
        assertTrue("m2v_vocab.txt should exist", m2vVocab.exists())
        assertTrue("m2v_vocab.txt should not be empty", m2vVocab.length() > 200_000L)

        val centroids = File(m2vDir, "domain_centroids.json")
        assertTrue("domain_centroids.json should exist", centroids.exists())

        val guardDir = File(assetsDir, "guard")
        assertTrue("guard directory should exist", guardDir.exists())

        val secGuard = File(guardDir, "sec_guard.tflite")
        assertTrue("sec_guard.tflite should exist", secGuard.exists())
        assertEquals("sec_guard.tflite must be exactly 2,790,404 bytes", 2_790_404L, secGuard.length())

        val vocabulary = File(guardDir, "vocabulary.json")
        assertTrue("vocabulary.json should exist", vocabulary.exists())
        assertTrue("vocabulary.json should contain vocabulary entries", vocabulary.length() > 30_000L)
    }
}
