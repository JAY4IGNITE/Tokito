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
        const val CATEGORY_PARCEL_FINE = "PARCEL_FINE"
        const val CATEGORY_LOTTERY_PRIZE = "LOTTERY_PRIZE"
        const val CATEGORY_UPI_REFUND = "UPI_REFUND"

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

        threatCentroids[CATEGORY_PARCEL_FINE] = embedder.embed(
            "your parcel courier customs seized contains illegal drugs fake passports police case registered pay fine immediately avoid arrest"
        )

        threatCentroids[CATEGORY_LOTTERY_PRIZE] = embedder.embed(
            "congratulations you have won lottery prize lakh rupees lucky draw winner claim your reward pay processing fee gift"
        )

        threatCentroids[CATEGORY_UPI_REFUND] = embedder.embed(
            "refund pending scan this qr code enter your upi pin to receive money approve collect request cashback payment"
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
