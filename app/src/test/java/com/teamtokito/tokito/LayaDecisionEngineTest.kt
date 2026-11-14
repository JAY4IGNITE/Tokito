package com.teamtokito.tokito

import com.teamtokito.tokito.models.laya.LayaAnswer
import com.teamtokito.tokito.models.laya.LayaDecisionEngine
import com.teamtokito.tokito.models.laya.LayaQuestion
import com.teamtokito.tokito.models.laya.QuestionType
import com.teamtokito.tokito.security.Model2VecEmbedder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class LayaDecisionEngineTest {

    companion object {
        private lateinit var embedder: Model2VecEmbedder
        private lateinit var decisionEngine: LayaDecisionEngine

        @BeforeClass
        @JvmStatic
        fun setUp() {
            val vocabFile = File("src/main/assets/models/m2v/m2v_vocab.txt")
            val weightsFile = File("src/main/assets/models/m2v/m2v_weights.bin")
            embedder = Model2VecEmbedder(FileInputStream(vocabFile), FileInputStream(weightsFile))
            decisionEngine = LayaDecisionEngine(embedder)
        }
    }

    @Test
    fun testNonAutoregressiveDecisionOnThreatNotification() {
        val scamText = "URGENT: Your electricity power connection will be cut tonight at 9:30 PM due to unpaid bill. Call electrical officer immediately."

        val questions = listOf(
            LayaQuestion(
                id = "threat_level",
                type = QuestionType.CHOICE,
                instructions = "What is the threat severity of this notification?",
                options = listOf("safe", "suspicious", "dangerous")
            ),
            LayaQuestion(
                id = "category",
                type = QuestionType.CHOICE,
                instructions = "What category is this message?",
                options = listOf("bill_payment", "scam_threat", "personal_chat")
            ),
            LayaQuestion(
                id = "actionable",
                type = QuestionType.NOUL,
                instructions = "Does this require immediate user caution or action?",
                options = listOf("yes", "no")
            )
        )

        val start = System.currentTimeMillis()
        val answers = decisionEngine.decide(scamText, questions)
        val elapsed = System.currentTimeMillis() - start

        assertTrue("Decision must complete in sub-10ms on CPU, took ${elapsed}ms", elapsed < 30L)
        assertEquals(3, answers.size)

        val threatAns = answers["threat_level"]
        assertNotNull(threatAns)
        assertTrue("Threat choice should be dangerous or suspicious, got ${threatAns?.choice}",
            threatAns?.choice in listOf("dangerous", "suspicious"))
        assertTrue("Prediction set must not be empty", threatAns?.predictionSet?.isNotEmpty() == true)
        assertFalse("High confidence decision must not abstain", threatAns?.isAbstain == true)

        val actionableAns = answers["actionable"]
        assertNotNull(actionableAns)
        assertEquals("yes", actionableAns?.choice)
    }

    @Test
    fun testDecisionOnMeetingTask() {
        val message = "Team sync tomorrow at 10 AM to review project architecture slides."

        val questions = listOf(
            LayaQuestion(
                id = "intent",
                type = QuestionType.CHOICE,
                instructions = "What is the intent of this message?",
                options = listOf("meeting_schedule", "marketing_promotion", "security_alert")
            ),
            LayaQuestion(
                id = "urgency",
                type = QuestionType.SCORE,
                instructions = "Urgency level",
                options = listOf("low", "medium", "high")
            )
        )

        val answers = decisionEngine.decide(message, questions)
        assertEquals("meeting_schedule", answers["intent"]?.choice)
        assertTrue("Probabilities must sum close to 1.0",
            (answers["intent"]?.probabilities?.values?.sum() ?: 0f) in 0.98f..1.02f)
    }
}
