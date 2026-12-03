package com.teamtokito.tokito.services

/**
 * Importance scoring: the step of the capture pipeline that ranks what needs you.
 * Weighted sum of: deadline proximity, financial impact, urgency keywords.
 */
object ImportanceScorer {
    
    private val FINANCIAL_REGEX = Regex("\\b(fee|payment|pay|amount|rupees|rs|due|fine|invoice|bill)\\b", RegexOption.IGNORE_CASE)
    private val URGENT_TIME_REGEX = Regex("\\b(now|immediately|asap|urgent|today|tonight|this hour)\\b", RegexOption.IGNORE_CASE)
    private val SOON_TIME_REGEX = Regex("\\b(tomorrow|tonight|morning|evening|kal|repu)\\b", RegexOption.IGNORE_CASE)

    fun score(
        extractedWhat: String?,
        extractedWhen: String?,
        urgency: String?,
        category: String?,
        rawText: String
    ): Float {
        var score = 0f
        val lowerText = rawText.lowercase()
        
        score += when (urgency?.lowercase()) {
            "high" -> 0.3f
            "medium" -> 0.15f
            "low" -> 0.05f
            else -> 0.1f
        }
        
        if (lowerText.contains("₹") || FINANCIAL_REGEX.containsMatchIn(rawText)) {
            score += 0.25f
        }
        
        if (URGENT_TIME_REGEX.containsMatchIn(rawText)) {
            score += 0.25f
        } else if (SOON_TIME_REGEX.containsMatchIn(rawText)) {
            score += 0.15f
        } else if (extractedWhen?.isNotBlank() == true) {
            score += 0.1f
        }
        
        score += when (category?.lowercase()) {
            "work" -> 0.1f
            "academic" -> 0.08f
            "personal" -> 0.05f
            else -> 0.05f
        }
        
        if (extractedWhat?.isNotBlank() == true) {
            score += 0.1f
        }
        
        return score.coerceIn(0f, 1f)
    }
    
    /**
     * Convert importance score to priority level.
     * 0 = low, 1 = medium, 2 = high
     */
    fun toPriority(score: Float): Int {
        return when {
            score >= 0.6f -> 2 // high
            score >= 0.3f -> 1 // medium
            else -> 0 // low
        }
    }
}
