package com.teamtokito.tokito

import com.teamtokito.tokito.automation.SemanticMemoryMatcher
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.security.Model2VecEmbedder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class SemanticMemoryMatcherTest {

    companion object {
        private lateinit var embedder: Model2VecEmbedder
        private lateinit var matcher: SemanticMemoryMatcher

        @BeforeClass
        @JvmStatic
        fun setUp() {
            val vocabFile = File("src/main/assets/models/m2v/m2v_vocab.txt")
            val weightsFile = File("src/main/assets/models/m2v/m2v_weights.bin")
            embedder = Model2VecEmbedder(FileInputStream(vocabFile), FileInputStream(weightsFile))
            matcher = SemanticMemoryMatcher(embedder)
        }
    }

    @Test
    fun testSemanticMatchWithoutExactWordOverlap() {
        val memories = listOf(
            Memory(id = 1, key = "Tuition payment", value = "Due on 25th November"),
            Memory(id = 2, key = "WiFi password", value = "tokitoSecure2026"),
            Memory(id = 3, key = "Locker combination", value = "4-12-88")
        )

        val query = "When is my college fee deadline?"
        val result = matcher.findBestMemory(query, memories)

        assertNotNull("Should find a semantic match for tuition fee deadline", result)
        assertEquals("Tuition payment", result?.first?.key)
        assertTrue("Similarity score should be >= 0.45, got ${result?.second}", (result?.second ?: 0f) >= 0.45f)
    }

    @Test
    fun testIrrelevantQueryReturnsNull() {
        val memories = listOf(
            Memory(id = 1, key = "My branch", value = "CSE - AIML"),
            Memory(id = 2, key = "Favorite color", value = "Blue")
        )

        val query = "What is the square root of 144?"
        val result = matcher.findBestMemory(query, memories)

        assertNull("Irrelevant query should not trigger memory match", result)
    }
}
