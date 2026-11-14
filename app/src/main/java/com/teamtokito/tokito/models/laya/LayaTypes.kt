package com.teamtokito.tokito.models.laya

enum class QuestionType {
    CHOICE,
    SCORE,
    NOUL
}

data class LayaQuestion(
    val id: String,
    val type: QuestionType = QuestionType.CHOICE,
    val instructions: String = "",
    val options: List<String> = emptyList(),
    val criteria: Map<String, String> = emptyMap()
)

data class LayaAnswer(
    val choice: String,
    val probabilities: Map<String, Float>,
    val predictionSet: List<String>,
    val confidence: Float,
    val isAbstain: Boolean = false
)
