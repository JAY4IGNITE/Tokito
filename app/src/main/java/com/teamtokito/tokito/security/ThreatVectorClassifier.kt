package com.teamtokito.tokito.security

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

data class ThreatVerdict(
    val isThreat: Boolean,
    val category: String?,
    val similarity: Float,
    val latencyMs: Long
)

/**
 * Sub-Millisecond Threat Vector Classifier for Smishing, Phishing, and Cyber Coercion.
 * Evaluates semantic cosine similarity against high-risk threat centroids in under 1 ms.
 */
class ThreatVectorClassifier(
    private val embedder: Model2VecEmbedder,
    centroidsStream: InputStream? = null
) {
    companion object {
        const val CATEGORY_DIGITAL_ARREST = "DIGITAL_ARREST"
        const val CATEGORY_ELECTRICITY_DISCONNECTION = "ELECTRICITY_DISCONNECTION"
        const val CATEGORY_PART_TIME_JOB_FRAUD = "PART_TIME_JOB_FRAUD"
        const val CATEGORY_MALICIOUS_APK_UPDATE = "MALICIOUS_APK_UPDATE"

        const val DEFAULT_SIMILARITY_THRESHOLD = 0.65f
    }

    private val threatCentroids = mutableMapOf<String, FloatArray>()

    init {
        // 1. Initialize core cybersecurity threat centroids using representative threat anchor seeds
        threatCentroids[CATEGORY_DIGITAL_ARREST] = embedder.embed(
            "urgent cbi cyber crime non bailable arrest warrant issued customs narcotics seizure police video call interrogation digital arrest penalty"
        )

        threatCentroids[CATEGORY_ELECTRICITY_DISCONNECTION] = embedder.embed(
            "dear customer electricity power connection will be disconnected tonight at 9 30 pm unpaid electricity bill contact electric officer immediately"
        )

        threatCentroids[CATEGORY_PART_TIME_JOB_FRAUD] = embedder.embed(
            "part time job offer earn 5000 daily from home like youtube videos telegram group review rating task salary investment bonus"
        )

        threatCentroids[CATEGORY_MALICIOUS_APK_UPDATE] = embedder.embed(
            "urgent bank account suspended update pan card kyc download install apk attachment support banking app update"
        )

        // 2. Load optional domain centroids if stream provided
        centroidsStream?.let { stream ->
            runCatching {
                val jsonStr = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                val root = JSONObject(jsonStr)
                if (root.has("domains")) {
                    val domains = root.getJSONObject("domains")
                    for (key in domains.keys()) {
                        val arr = domains.getJSONArray(key)
                        val vec = FloatArray(arr.length())
                        for (i in 0 until arr.length()) {
                            vec[i] = arr.getDouble(i).toFloat()
                        }
                        // Prefix domain categories to distinguish from threats
                        threatCentroids["DOMAIN_${key.uppercase()}"] = vec
                    }
                }
            }
        }
    }

    /**
     * Evaluates text against threat centroids in sub-millisecond time.
     */
    fun evaluate(text: String, threshold: Float = DEFAULT_SIMILARITY_THRESHOLD): ThreatVerdict {
        val start = System.currentTimeMillis()
        val queryVector = embedder.embed(text)

        var bestCategory: String? = null
        var maxSimilarity = -1f

        // Only evaluate primary threat categories (ignore general domains for threat scoring)
        val threatCategories = listOf(
            CATEGORY_DIGITAL_ARREST,
            CATEGORY_ELECTRICITY_DISCONNECTION,
            CATEGORY_PART_TIME_JOB_FRAUD,
            CATEGORY_MALICIOUS_APK_UPDATE
        )

        for (category in threatCategories) {
            val centroid = threatCentroids[category] ?: continue
            val sim = embedder.cosineSimilarity(queryVector, centroid)
            if (sim > maxSimilarity) {
                maxSimilarity = sim
                bestCategory = category
            }
        }

        val latency = System.currentTimeMillis() - start
        val isThreat = maxSimilarity >= threshold

        return ThreatVerdict(
            isThreat = isThreat,
            category = if (isThreat) bestCategory else null,
            similarity = maxSimilarity,
            latencyMs = latency
        )
    }

    fun getCentroid(category: String): FloatArray? = threatCentroids[category]
}
