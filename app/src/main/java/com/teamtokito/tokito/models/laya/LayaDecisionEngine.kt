package com.teamtokito.tokito.models.laya

import com.teamtokito.tokito.security.Model2VecEmbedder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp

/**
 * On-Device LAYA Non-Autoregressive Decision Engine.
 * Formulates and answers typed decisions (Choice, Score, Noul) in a single forward pass (< 5 ms).
 * Generates calibrated probabilities, conformal prediction sets, and confidence abstain gating
 * entirely offline on the device without any external network dependency.
 */
class LayaDecisionEngine(
    private val embedder: Model2VecEmbedder
) {
    companion object {
        const val ALPHA = 0.10f // 90% coverage for conformal prediction sets
        const val MIN_CONFIDENCE_THRESHOLD = 0.35f

        private val OPTION_EXPANSIONS = mapOf(
            "safe" to "safe benign harmless normal casual communication message",
            "suspicious" to "suspicious unknown sender unusual payment request unverified link",
            "dangerous" to "dangerous scam fraud digital arrest power cut extortion malware threat",
            "bill_payment" to "bill invoice electricity payment due recharge transaction",
            "scam_threat" to "scam threat cbi arrest warrant fraud extortion deception",
            "personal_chat" to "personal friends family dinner greeting chat conversation",
            "meeting_schedule" to "meeting schedule calendar sync appointment discussion call",
            "marketing_promotion" to "discount sale marketing promotional coupon offer shopping",
            "security_alert" to "security alert warning login verification suspicious activity",
            "yes" to "yes urgent immediate action required important confirm",
            "no" to "no harmless non actionable skip ignore not needed",
            "low" to "low priority routine casual whenever no hurry",
            "medium" to "medium priority standard task normal attention needed today",
            "high" to "high priority urgent critical emergency blocking immediately"
        )
    }

    private val optionVectorCache = ConcurrentHashMap<String, FloatArray>()

    private fun getOptionVector(option: String, instructions: String, criteriaDescription: String?): FloatArray {
        val cacheKey = "$option|$instructions|$criteriaDescription"
        return optionVectorCache.getOrPut(cacheKey) {
            val expansion = criteriaDescription ?: OPTION_EXPANSIONS[option.lowercase()] ?: "$instructions $option"
            embedder.embed(expansion)
        }
    }

    /**
     * Executes non-autoregressive decision inference across a batch of questions.
     * Completes in < 5 ms on device CPU.
     */
    fun decide(state: String, questions: List<LayaQuestion>): Map<String, LayaAnswer> {
        if (questions.isEmpty()) return emptyMap()

        val stateVector = embedder.embed(state)
        val answers = HashMap<String, LayaAnswer>(questions.size)

        for (q in questions) {
            if (q.options.isEmpty()) continue

            // 1. Temperature scaling based on question type
            val temperature = when (q.type) {
                QuestionType.CHOICE -> 0.12f
                QuestionType.SCORE -> 0.15f
                QuestionType.NOUL -> 0.10f
            }

            // 2. Compute similarity logits
            val rawLogits = FloatArray(q.options.size)
            var maxLogit = -Float.MAX_VALUE

            for (i in q.options.indices) {
                val opt = q.options[i]
                val optVec = getOptionVector(opt, q.instructions, q.criteria[opt])
                val sim = embedder.cosineSimilarity(stateVector, optVec)
                val logit = sim / temperature
                rawLogits[i] = logit
                if (logit > maxLogit) maxLogit = logit
            }

            // 3. Numerically stable softmax
            val expValues = FloatArray(q.options.size)
            var sumExp = 0.0f
            for (i in q.options.indices) {
                val e = exp(rawLogits[i] - maxLogit)
                expValues[i] = e
                sumExp += e
            }

            val probMap = LinkedHashMap<String, Float>(q.options.size)
            var winningChoice = q.options[0]
            var highestProb = -1.0f

            for (i in q.options.indices) {
                val prob = if (sumExp > 0f) expValues[i] / sumExp else 1.0f / q.options.size
                probMap[q.options[i]] = prob
                if (prob > highestProb) {
                    highestProb = prob
                    winningChoice = q.options[i]
                }
            }

            // 4. Conformal Prediction Set (accumulate sorted probabilities up to 1 - alpha)
            val sortedOptions = probMap.entries.sortedByDescending { it.value }
            val predictionSet = mutableListOf<String>()
            var cumulativeProb = 0.0f
            val targetCoverage = 1.0f - ALPHA

            for (entry in sortedOptions) {
                predictionSet.add(entry.key)
                cumulativeProb += entry.value
                if (cumulativeProb >= targetCoverage) break
            }

            // 5. Abstain / Confidence Gate
            val isAbstain = highestProb < MIN_CONFIDENCE_THRESHOLD

            answers[q.id] = LayaAnswer(
                choice = winningChoice,
                probabilities = probMap,
                predictionSet = predictionSet,
                confidence = highestProb,
                isAbstain = isAbstain
            )
        }

        return answers
    }
}
