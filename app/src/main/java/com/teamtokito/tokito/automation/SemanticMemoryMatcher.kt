package com.teamtokito.tokito.automation

import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.security.Model2VecEmbedder

/**
 * Semantic RAG Matcher for Tokito's Personal Knowledge Library.
 * Replaces exact-string keyword lookups with sub-millisecond vector similarity
 * so users can retrieve saved facts using natural synonyms, paraphrases, and indirect questions.
 */
class SemanticMemoryMatcher(
    private val embedder: Model2VecEmbedder
) {
    companion object {
        const val DEFAULT_THRESHOLD = 0.45f
    }

    /**
     * Finds the best matching Memory for a given question using 64-dim cosine similarity.
     * Returns the matched memory and its similarity score, or null if below threshold.
     */
    fun findBestMemory(
        question: String,
        memories: List<Memory>,
        threshold: Float = DEFAULT_THRESHOLD
    ): Pair<Memory, Float>? {
        if (memories.isEmpty() || question.isBlank()) return null

        val queryVec = embedder.embed(question)
        var bestMemory: Memory? = null
        var maxSim = -1f

        for (m in memories) {
            // 1. Embed key + value together
            val fullText = "${m.key}: ${m.value}"
            val fullVec = embedder.embed(fullText)
            val fullSim = embedder.cosineSimilarity(queryVec, fullVec)

            // 2. Embed key alone
            val keyVec = embedder.embed(m.key)
            val keySim = embedder.cosineSimilarity(queryVec, keyVec)

            val effectiveSim = maxOf(fullSim, keySim)
            if (effectiveSim > maxSim) {
                maxSim = effectiveSim
                bestMemory = m
            }
        }

        return if (bestMemory != null && maxSim >= threshold) {
            bestMemory to maxSim
        } else {
            null
        }
    }
}
