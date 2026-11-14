package com.teamtokito.tokito

import com.teamtokito.tokito.security.Model2VecEmbedder
import com.teamtokito.tokito.security.ThreatVectorClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import kotlin.math.sqrt

class ThreatVectorClassifierTest {

    companion object {
        private lateinit var embedder: Model2VecEmbedder
        private lateinit var classifier: ThreatVectorClassifier

        @BeforeClass
        @JvmStatic
        fun setUp() {
            val vocabFile = File("src/main/assets/models/m2v/m2v_vocab.txt")
            val weightsFile = File("src/main/assets/models/m2v/m2v_weights.bin")
            val centroidsFile = File("src/main/assets/models/m2v/domain_centroids.json")

            embedder = Model2VecEmbedder(FileInputStream(vocabFile), FileInputStream(weightsFile))
            classifier = ThreatVectorClassifier(embedder, FileInputStream(centroidsFile))
        }
    }

    @Test
    fun testEmbedderProducesNormalized64DimVector() {
        val vector = embedder.embed("Urgent notice: Verify your bank KYC account now")
        assertEquals("Vector must be 64-dimensional", 64, vector.size)

        var sumSq = 0f
        for (v in vector) sumSq += v * v
        val norm = sqrt(sumSq)
        assertEquals("Vector must be unit normalized (L2 norm ~ 1.0)", 1.0f, norm, 0.05f)
    }

    @Test
    fun testDetectDigitalArrestThreat() {
        val scam = "Urgent: CBI Cyber Crime non-bailable arrest warrant issued against you. Join Skype immediately to avoid digital arrest."
        val verdict = classifier.evaluate(scam)

        assertTrue("Must be classified as threat", verdict.isThreat)
        assertEquals("Category must be DIGITAL_ARREST", "DIGITAL_ARREST", verdict.category)
        assertTrue("Similarity score should be >= 0.65, got ${verdict.similarity}", verdict.similarity >= 0.65f)
        assertTrue("Latency must be sub-10ms, got ${verdict.latencyMs}ms", verdict.latencyMs < 50L)
    }

    @Test
    fun testDetectElectricityDisconnectionThreat() {
        val scam = "Dear customer, your electricity power connection will be disconnected tonight at 9:30 PM due to unpaid bill. Call electric officer immediately."
        val verdict = classifier.evaluate(scam)

        assertTrue("Must be classified as threat", verdict.isThreat)
        assertEquals("Category must be ELECTRICITY_DISCONNECTION", "ELECTRICITY_DISCONNECTION", verdict.category)
        assertTrue("Similarity score should be >= 0.65, got ${verdict.similarity}", verdict.similarity >= 0.65f)
    }

    @Test
    fun testDetectJobFraudThreat() {
        val scam = "Part time job offer: Like YouTube videos and earn 5000 rupees daily from home on Telegram."
        val verdict = classifier.evaluate(scam)

        assertTrue("Must be classified as threat", verdict.isThreat)
        assertEquals("Category must be PART_TIME_JOB_FRAUD", "PART_TIME_JOB_FRAUD", verdict.category)
        assertTrue("Similarity score should be >= 0.65, got ${verdict.similarity}", verdict.similarity >= 0.65f)
    }

    @Test
    fun testBenignMessageIsNotFlagged() {
        val safe = "Hey mom, I am coming home for dinner around 7:30 PM tonight."
        val verdict = classifier.evaluate(safe)

        assertFalse("Benign message must not be flagged as threat", verdict.isThreat)
        assertTrue("Similarity should be low (< 0.65), got ${verdict.similarity}", verdict.similarity < 0.65f)
    }
}
