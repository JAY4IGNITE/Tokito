package com.teamtokito.tokito.security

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
    private val embedder: Model2VecEmbedder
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
    }

    fun evaluate(text: String, threshold: Float = DEFAULT_SIMILARITY_THRESHOLD): ThreatVerdict {
        val start = System.currentTimeMillis()
        val queryVector = embedder.embed(text)

        var bestCategory: String? = null
        var maxSimilarity = -1f

        for ((category, centroid) in threatCentroids) {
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
}
