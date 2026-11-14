package com.teamtokito.tokito.security

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * High-performance, low-RAM Model2Vec Micro-Embedder.
 * Runs sub-millisecond CPU inference based on minishlab/potion-base-8M.
 * Dimension: 64, Vocab Size: 29528, Storage: 3.78 MB float16.
 */
class Model2VecEmbedder(
    vocabStream: InputStream,
    weightsStream: InputStream
) {
    companion object {
        const val DIM = 64
        const val VOCAB_SIZE = 29528

        /**
         * Converts an IEEE 754 half-precision (16-bit) float to a single-precision (32-bit) float.
         * Pure bit-level implementation compatible with all Android APIs and standard JVM.
         */
        fun float16ToFloat(hbits: Short): Float {
            var mant = (hbits.toInt() and 0x03ff)
            var exp = (hbits.toInt() and 0x7c00)
            if (exp == 0x7c00) {
                exp = 0x3fc00
            } else if (exp != 0) {
                exp += 0x1c000
                if (mant == 0 && exp == 0x1c000) {
                    return java.lang.Float.intBitsToFloat((hbits.toInt() and 0x8000) shl 16)
                }
            } else if (mant != 0) {
                exp = 0x1c400
                do {
                    mant = mant shl 1
                    exp -= 0x400
                } while ((mant and 0x0400) == 0)
                mant = mant and 0x03ff
            }
            return java.lang.Float.intBitsToFloat(
                ((hbits.toInt() and 0x8000) shl 16) or
                (exp shl 13) or
                (mant shl 13)
            )
        }
    }

    private val vocabMap = HashMap<String, Int>(VOCAB_SIZE)
    private val weights: FloatArray

    init {
        // 1. Load vocabulary
        BufferedReader(InputStreamReader(vocabStream, Charsets.UTF_8)).useLines { lines ->
            var idx = 0
            for (line in lines) {
                val token = line.trim()
                if (token.isNotEmpty()) {
                    vocabMap[token] = idx
                }
                idx++
            }
        }

        // 2. Load weights table (29528 * 64 * 2 bytes = 3,779,584 bytes)
        val expectedBytes = VOCAB_SIZE * DIM * 2
        val byteBuffer = ByteBuffer.allocate(expectedBytes).order(ByteOrder.LITTLE_ENDIAN)
        BufferedInputStream(weightsStream).use { bis ->
            val buf = ByteArray(8192)
            var n: Int
            while (bis.read(buf).also { n = it } != -1) {
                byteBuffer.put(buf, 0, n)
            }
        }
        byteBuffer.flip()

        weights = FloatArray(VOCAB_SIZE * DIM)
        val shortBuffer = byteBuffer.asShortBuffer()
        val totalElements = minOf(shortBuffer.remaining(), VOCAB_SIZE * DIM)
        for (i in 0 until totalElements) {
            weights[i] = float16ToFloat(shortBuffer.get(i))
        }
    }

    private val punctRegex = Regex("""[!"#$%&()*+,\-./:;<=>?@\[\]\\^_`{|}~']""")

    /**
     * Tokenizes text, looks up embeddings, mean-pools, and L2-normalizes in < 1 ms.
     */
    fun embed(text: String): FloatArray {
        val cleaned = text.lowercase().replace(punctRegex, " ")
        val tokens = cleaned.split(Regex("""\s+""")).filter { it.isNotBlank() }

        val accumulator = FloatArray(DIM)
        if (tokens.isEmpty()) return accumulator

        var matchedCount = 0
        for (token in tokens) {
            val id = vocabMap[token]
            if (id != null && id < VOCAB_SIZE) {
                val offset = id * DIM
                for (d in 0 until DIM) {
                    accumulator[d] += weights[offset + d]
                }
                matchedCount++
            }
        }

        if (matchedCount == 0) {
            // Fallback: character-level prefix matching if whole word misses
            for (token in tokens) {
                if (token.length > 2) {
                    val prefix = token.take(4)
                    val id = vocabMap[prefix]
                    if (id != null && id < VOCAB_SIZE) {
                        val offset = id * DIM
                        for (d in 0 until DIM) {
                            accumulator[d] += weights[offset + d]
                        }
                        matchedCount++
                    }
                }
            }
        }

        if (matchedCount > 0) {
            for (d in 0 until DIM) {
                accumulator[d] /= matchedCount
            }
        }

        // L2 normalize
        var sumSq = 0f
        for (v in accumulator) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm > 1e-6f) {
            for (d in 0 until DIM) {
                accumulator[d] /= norm
            }
        }

        return accumulator
    }

    /**
     * Fast dot-product cosine similarity between two unit vectors.
     */
    fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        var dot = 0f
        val limit = minOf(v1.size, v2.size, DIM)
        for (i in 0 until limit) {
            dot += v1[i] * v2[i]
        }
        return dot
    }
}
