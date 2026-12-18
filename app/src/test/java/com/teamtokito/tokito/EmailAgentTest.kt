package com.teamtokito.tokito

import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.email.EmailAgentCommand
import com.teamtokito.tokito.email.EmailAgentController
import com.teamtokito.tokito.email.EmailProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailAgentTest {

    @Test
    fun parsesReadInboxAndProviderSpecificEmailQueries() {
        val cmd1 = EmailAgentController.parseCommand("check my unread gmail emails")
        assertTrue(cmd1 is EmailAgentCommand.ReadInbox)
        val r1 = cmd1 as EmailAgentCommand.ReadInbox
        assertEquals(EmailProvider.GMAIL, r1.providerFilter)
        assertTrue(r1.unreadOnly)

        val cmd2 = EmailAgentController.parseCommand("read email from bob about sprint")
        assertTrue(cmd2 is EmailAgentCommand.ReadInbox)
        val r2 = cmd2 as EmailAgentCommand.ReadInbox
        assertEquals("bob about sprint", r2.filterQuery)
    }

    @Test
    fun readPhrasingsReadAndComposePhrasingsDoNot() {
        listOf("check my mails and tell me the summary", "any new mail", "summarize my inbox", "what's the latest in my inbox")
            .forEach { assertTrue(it, EmailAgentController.parseCommand(it) is EmailAgentCommand.ReadInbox) }
        listOf("write a new email to my boss", "send a new email to bob", "show me how to write an email")
            .forEach { assertEquals(it, null, EmailAgentController.parseCommand(it)) }
    }

    @Test
    fun parsesDraftAndSendAndDeleteCommandsWithSafetySeparation() {
        val draft = EmailAgentController.parseCommand("draft an email to alice@example.com about Standup saying I will be 5m late")
        assertTrue(draft is EmailAgentCommand.DraftEmail)
        val d = draft as EmailAgentCommand.DraftEmail
        assertEquals("alice@example.com", d.to)
        assertEquals("Standup", d.subject)
        assertEquals("I will be 5m late", d.body)

        val send = EmailAgentController.parseCommand("send outlook mail to bob@company.com about Report saying Attached the summary")
        assertTrue(send is EmailAgentCommand.SendEmail)
        val s = send as EmailAgentCommand.SendEmail
        assertEquals(EmailProvider.OUTLOOK, s.providerFilter)
        assertEquals("bob@company.com", s.to)
        assertEquals("Report", s.subject)

        val del = EmailAgentController.parseCommand("delete the email from spam@evil.com")
        assertTrue(del is EmailAgentCommand.DeleteEmail)
        assertEquals("spam@evil.com", (del as EmailAgentCommand.DeleteEmail).query)
    }

    @Test
    fun localSummaryRanksAndFormatsMatchedMessagesWithoutCloudAi() {
        val emails = listOf(
            CachedEmailEntity(
                id = "a:1", accountId = "a", provider = "GMAIL", remoteId = "1",
                fromAddress = "Alice <alice@example.com>", subject = "Invoice #42",
                snippet = "Please confirm by Friday", receivedAt = 1000L, isUnread = true
            ),
            CachedEmailEntity(
                id = "b:2", accountId = "b", provider = "OUTLOOK", remoteId = "2",
                fromAddress = "HR <hr@company.com>", subject = "Holiday Calendar",
                snippet = "Updated holidays", receivedAt = 900L, isUnread = false
            )
        )
        val summary = EmailAgentController.formatInboxSummary(emails, filter = "alice", unreadOnly = false)
        assertTrue(summary.contains("Invoice #42"))
        assertTrue(!summary.contains("Holiday Calendar"))
    }
}
