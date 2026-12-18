package com.teamtokito.tokito.email

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EmailDeadlineExtractorTest {

    @Test
    fun parsesRelativeDeadlines() {
        val now = 1_700_000_000_000L
        val in2Hours = EmailDeadlineExtractor.parseDeadlineTriggerTime("in 2 hours", now)
        assertNotNull(in2Hours)
        assertTrue(in2Hours!! == now + 2 * 3_600_000L)
    }

    @Test
    fun parsesTomorrowWithTime() {
        val now = System.currentTimeMillis()
        val tomorrow = EmailDeadlineExtractor.parseDeadlineTriggerTime("tomorrow 10am", now)
        assertNotNull(tomorrow)
        assertTrue(tomorrow!! > now)
    }

    @Test
    fun parsesFutureIsoDate() {
        val now = System.currentTimeMillis()
        val futureDate = LocalDate.now(ZoneId.systemDefault()).plusDays(5).toString()
        val parsed = EmailDeadlineExtractor.parseDeadlineTriggerTime(futureDate, now)
        assertNotNull(parsed)
        assertTrue(parsed!! > now)
    }

    @Test
    fun returnsNullForBlankOrPastDate() {
        val now = System.currentTimeMillis()
        assertNull(EmailDeadlineExtractor.parseDeadlineTriggerTime("", now))
        assertNull(EmailDeadlineExtractor.parseDeadlineTriggerTime("2020-01-01", now))
    }
}
