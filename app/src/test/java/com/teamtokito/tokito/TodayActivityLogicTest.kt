package com.teamtokito.tokito

import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.ui.screens.buildTodayActivityMetrics
import com.teamtokito.tokito.ui.screens.filterUrgentEvents
import com.teamtokito.tokito.ui.screens.partitionUrgentEvents
import com.teamtokito.tokito.ui.theme.DarkTokitoColors
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayActivityLogicTest {

    @Test
    fun emptyCountsHaveZeroTargetsWithoutPlaceholderDenominators() {
        val metrics = buildTodayActivityMetrics(
            handledCount = 0,
            pendingCount = 0,
            urgentCount = 0,
            colors = DarkTokitoColors
        )
        assertEquals(3, metrics.size)
        metrics.forEach { metric ->
            assertEquals(0, metric.current)
            assertEquals(0, metric.target)
            assertEquals(0f, metric.progress, 0.0001f)
        }
    }

    @Test
    fun activeWorkloadUsesExactHandledPlusPendingAndUrgentFraction() {
        val metrics = buildTodayActivityMetrics(
            handledCount = 3,
            pendingCount = 2,
            urgentCount = 1,
            colors = DarkTokitoColors
        )
        assertEquals(R.string.lr_handled, metrics[0].labelRes)
        assertEquals(3, metrics[0].current)
        assertEquals(5, metrics[0].target)
        assertEquals(0.6f, metrics[0].progress, 0.0001f)

        assertEquals(R.string.td_pending, metrics[1].labelRes)
        assertEquals(2, metrics[1].current)
        assertEquals(5, metrics[1].target)
        assertEquals(0.4f, metrics[1].progress, 0.0001f)

        assertEquals(R.string.c_urgent, metrics[2].labelRes)
        assertEquals(1, metrics[2].current)
        assertEquals(2, metrics[2].target)
        assertEquals(0.5f, metrics[2].progress, 0.0001f)
    }

    @Test
    fun urgentCountIsClampedToPendingCount() {
        val metrics = buildTodayActivityMetrics(
            handledCount = 4,
            pendingCount = 0,
            urgentCount = 2,
            colors = DarkTokitoColors
        )
        assertEquals(4, metrics[0].current)
        assertEquals(4, metrics[0].target)
        assertEquals(0, metrics[2].current)
        assertEquals(0, metrics[2].target)
    }

    @Test
    fun partitionUrgentEventsSplitsHighUrgencyCaseInsensitively() {
        val events = listOf(
            sampleEvent(id = 1, what = "Pay electricity bill", urgency = "high"),
            sampleEvent(id = 2, what = "Buy groceries", urgency = "medium"),
            sampleEvent(id = 3, what = "Submit tax form", urgency = "HIGH"),
            sampleEvent(id = 4, what = "Read article", urgency = null)
        )
        val (urgent, rest) = partitionUrgentEvents(events)
        assertEquals(listOf(1, 3), urgent.map { it.id })
        assertEquals(listOf(2, 4), rest.map { it.id })
    }

    @Test
    fun filterUrgentEventsMatchesTextSenderCategoryAndSourceApp() {
        val events = listOf(
            sampleEvent(id = 1, what = "Flight check-in", who = "IndiGo", category = "Travel", urgency = "high"),
            sampleEvent(id = 2, what = "Team standup", who = "Riya", category = "Meeting", urgency = "high"),
            sampleEvent(id = 3, what = "Invoice due", who = "Ravi", category = "Finance", urgency = "high")
        )
        val names = mapOf(1 to "Gmail", 2 to "Slack", 3 to "WhatsApp")

        assertEquals(3, filterUrgentEvents(events, "   ", names).size)
        assertEquals(listOf(1), filterUrgentEvents(events, "flight", names).map { it.id })
        assertEquals(listOf(2), filterUrgentEvents(events, "riya", names).map { it.id })
        assertEquals(listOf(2), filterUrgentEvents(events, "slack", names).map { it.id })
        assertEquals(listOf(3), filterUrgentEvents(events, "finance", names).map { it.id })
    }

    private fun sampleEvent(
        id: Int,
        what: String,
        who: String? = null,
        category: String? = null,
        urgency: String? = "high"
    ) = CapturedEvent(
        id = id,
        sourceApp = "com.example.app",
        rawText = what,
        extractedWhat = what,
        extractedWhen = "Today",
        extractedWho = who,
        category = category,
        urgency = urgency,
        status = "pending",
        timestamp = 1_700_000_000_000L
    )
}
