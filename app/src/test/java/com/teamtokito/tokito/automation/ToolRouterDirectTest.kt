package com.teamtokito.tokito.automation

import com.teamtokito.tokito.automation.ToolRouter.Direct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ToolRouterDirectTest {
    /** The suggestions on an empty chat must get a dependable answer in every language, never reach the model. */
    @Test fun suggestionsNeverReachTheModel() {
        for (dir in listOf("values", "values-te", "values-hi")) {
            val xml = File("src/main/res/$dir/strings.xml").readText()
            fun s(key: String) = Regex("name=\"$key\">(.*?)</string>").find(xml)!!.groupValues[1].replace("\\'", "'")
            assertEquals(dir, Direct.ATTENTION, ToolRouter.directTool(s("ask_q_due")))
            assertEquals(dir, Direct.CALENDAR, ToolRouter.directTool(s("ask_q_cal")))
            assertEquals(dir, Direct.REMINDERS, ToolRouter.directTool(s("ask_q_rem")))
            assertEquals(dir, Direct.SCAM_SIGNS, ToolRouter.directTool(s("ask_q_scam")))
        }
    }

    @Test fun ordersAndChatAreLeftAlone() {
        assertNull(ToolRouter.directTool("add dentist to my calendar"))
        assertNull(ToolRouter.directTool("what is a calendar"))
        assertNull(ToolRouter.directTool("write a poem about reminders"))
        assertNull(ToolRouter.directTool("is this message a scam: you won a prize"))
    }

    @Test fun remindMeWorksAtEitherEnd() {
        val now = java.util.Calendar.getInstance().apply { set(2026, 0, 5, 8, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }
        val due = (now.clone() as java.util.Calendar).apply { set(2026, 0, 6, 17, 0, 0) }.timeInMillis
        for (text in listOf("Submit project report by tomorrow 5pm remind me", "remind me to submit project report tomorrow at 5 pm")) {
            assertEquals(true, AssistantIntentDispatcher.isReminderRequest(text.lowercase()))
            val r = AssistantIntentDispatcher.parseReminder(text, now.timeInMillis)!!
            assertEquals("submit project report", r.title.lowercase())
            assertEquals(due, r.triggerTime)
        }
        assertEquals(false, AssistantIntentDispatcher.isReminderRequest("don't remind me"))
        assertEquals(false, AssistantIntentDispatcher.isReminderRequest("what did you remind me"))
    }
}
