package com.teamtokito.tokito

import com.teamtokito.tokito.automation.ChatAttachment
import com.teamtokito.tokito.automation.ChatContextManager
import com.teamtokito.tokito.automation.ChatSettings
import com.teamtokito.tokito.automation.ContextBudgetPreset
import com.teamtokito.tokito.automation.ResponseStyle
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.ui.screens.buildChatThreadSummaries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatContextManagerTest {

    @Test
    fun includesRecentMultiTurnConversationAndCustomInstructions() {
        val history = listOf(
            ChatHistoryEntity(id = 1, role = "user", message = "Explain Kotlin Flow in one sentence.", timestamp = 1000L),
            ChatHistoryEntity(id = 2, role = "assistant", message = "Kotlin Flow is a cold asynchronous data stream.", timestamp = 2000L)
        )
        val settings = ChatSettings(
            systemPrompt = "Always answer with practical Android examples.",
            responseStyle = ResponseStyle.CONCISE
        )

        val built = ChatContextManager.buildPrompt(
            query = "Give an example of StateFlow.",
            history = history,
            events = emptyList(),
            memories = emptyList(),
            modelId = ModelCatalog.ID_QWEN_0_5B,
            settings = settings
        )

        assertTrue(built.prompt.contains("Always answer with practical Android examples."))
        assertTrue(built.prompt.contains("Explain Kotlin Flow in one sentence."))
        assertTrue(built.prompt.contains("Kotlin Flow is a cold asynchronous data stream."))
        assertTrue(built.prompt.contains("Give an example of StateFlow."))
        assertEquals(2, built.report.includedTurns)
        assertEquals(0, built.report.compactedTurns)
        assertTrue(built.report.usedPromptTokens <= built.report.maxPromptTokens)
    }

    @Test
    fun compactsOverflowingTurnsAndNeverExceedsPromptBudget() {
        val longHistory = (1..24).map { idx ->
            ChatHistoryEntity(
                id = idx,
                role = if (idx % 2 == 1) "user" else "assistant",
                message = "Turn $idx discussing Jetpack Compose state hoisting, recomposition performance, and Coroutine dispatchers in detail.",
                timestamp = idx * 1000L
            )
        }

        val built = ChatContextManager.buildPrompt(
            query = "What did we discuss at the start?",
            history = longHistory,
            events = emptyList(),
            memories = emptyList(),
            modelId = ModelCatalog.ID_QWEN_0_5B,
            settings = ChatSettings(
                contextBudget = ContextBudgetPreset.COMPACT_768,
                compactOlderTurnsAutomatically = true
            )
        )

        assertTrue("Expected older turns to compact", built.report.compactedTurns > 0)
        assertTrue("Expected latest turns kept", built.report.includedTurns > 0)
        assertNotNull("Expected rolling summary for overflow turns", built.summaryText)
        assertTrue(
            "Prompt tokens (${built.report.usedPromptTokens}) must stay within budget (${built.report.maxPromptTokens})",
            built.report.usedPromptTokens <= built.report.maxPromptTokens
        )
    }

    @Test
    fun respectsStrictExactTokenCounterAndDropsOverflow() {
        val history = (1..8).map { i ->
            ChatHistoryEntity(id = i, role = if (i % 2 == 1) "user" else "assistant", message = "word ".repeat(30), timestamp = i * 1000L)
        }
        // Simulate an aggressive tokenizer (1 token per 2 chars)
        val built = ChatContextManager.buildPrompt(
            query = "Continue",
            history = history,
            events = emptyList(),
            memories = emptyList(),
            modelId = ModelCatalog.ID_QWEN_0_5B,
            settings = ChatSettings(contextBudget = ContextBudgetPreset.COMPACT_768),
            tokenCounter = { s -> (s.length + 1) / 2 }
        )

        assertTrue(built.report.exactTokenCounted)
        assertTrue(built.report.usedPromptTokens <= built.report.maxPromptTokens)
    }

    @Test
    fun includesAttachmentAndRelevantMemoriesOnlyWhenEnabled() {
        val memories = listOf(
            Memory(id = 1, key = "My branch", value = "CSE - AIML"),
            Memory(id = 2, key = "Wi-Fi", value = "Lab-402")
        )
        val events = listOf(
            CapturedEvent(
                id = 1,
                sourceApp = "Gmail",
                rawText = "Submit hackathon deck",
                extractedWhat = "Submit hackathon deck",
                extractedWhen = "5 PM",
                extractedWho = "Team",
                category = "Academic",
                urgency = "High",
                status = "pending",
                timestamp = 1_000L
            )
        )
        val attachment = ChatAttachment(label = "invoice.png", extractedText = "Total Rs. 1,450 paid via UPI")

        val withPersonal = ChatContextManager.buildPrompt(
            query = "Check my pending tasks and this receipt",
            history = emptyList(),
            events = events,
            memories = memories,
            modelId = ModelCatalog.ID_GEMMA_1_1,
            settings = ChatSettings(autoIncludePersonalContext = true),
            attachment = attachment
        )
        assertTrue(withPersonal.prompt.contains("Submit hackathon deck"))
        assertTrue(withPersonal.prompt.contains("Total Rs. 1,450"))
        assertNull(withPersonal.summaryText)

        val withoutPersonal = ChatContextManager.buildPrompt(
            query = "Explain photosynthesis",
            history = emptyList(),
            events = events,
            memories = memories,
            modelId = ModelCatalog.ID_GEMMA_1_1,
            settings = ChatSettings(autoIncludePersonalContext = false)
        )
        assertTrue(withoutPersonal.selectedEvents.isEmpty())
        assertTrue(withoutPersonal.selectedMemories.isEmpty())
    }

    @Test
    fun modelContextCapsAreRespectedByCatalog() {
        assertEquals(1280, ModelCatalog.maxContextTokensFor(ModelCatalog.ID_QWEN_0_5B, requestedLimit = 2048))
        assertEquals(768, ModelCatalog.maxContextTokensFor(ModelCatalog.ID_GEMMA_1_1, requestedLimit = 768))
        assertEquals(2048, ModelCatalog.maxContextTokensFor(ModelCatalog.ID_GEMMA_1_1, requestedLimit = null))
        assertEquals(4096, ModelCatalog.maxContextTokensFor(ModelCatalog.ID_LFM_230M, requestedLimit = null))
    }

    @Test
    fun groupsChatHistoryIntoSortedThreads() {
        val rows = listOf(
            ChatHistoryEntity(id = 1, role = "user", message = "First chat question", timestamp = 1000L, threadId = "t1"),
            ChatHistoryEntity(id = 2, role = "assistant", message = "First answer", timestamp = 2000L, threadId = "t1"),
            ChatHistoryEntity(id = 3, role = "user", message = "Second chat topic", timestamp = 5000L, threadId = "t2", threadTitle = "Kotlin Coroutines"),
            ChatHistoryEntity(id = 4, role = "assistant", message = "Coroutines reply", timestamp = 6000L, threadId = "t2")
        )

        val summaries = buildChatThreadSummaries(rows)
        assertEquals(2, summaries.size)
        assertEquals("t2", summaries[0].threadId)
        assertEquals("Kotlin Coroutines", summaries[0].title)
        assertEquals(2, summaries[0].messageCount)
        assertEquals("t1", summaries[1].threadId)
        assertEquals("First chat question", summaries[1].title)
    }
}
