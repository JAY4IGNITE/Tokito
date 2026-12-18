package com.teamtokito.tokito.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonLookupTest {
    @Test fun fuzzyIgnoresSpacesAndPunctuation() {
        assertTrue(PersonLookup.fuzzy("Prompt Ist <a@b.com>", "promptist"))
        assertTrue(PersonLookup.fuzzy("promptist", "Prompt-Ist"))
        assertFalse(PersonLookup.fuzzy("Ravi Kumar", "promptist"))
        assertFalse(PersonLookup.fuzzy("anything", "a")) // too short to match on
    }

    @Test fun parsesWhoQuestions() {
        assertEquals("promptist", PersonLookup.parseName("do you know who is promptist?"))
        assertEquals("Ravi Kumar", PersonLookup.parseName("Who is Ravi Kumar"))
        assertNull(PersonLookup.parseName("open whatsapp"))
    }

    @Test fun toolRouterRejectsReplyWithoutJson() {
        assertNull(ToolRouter.parse("sorry, I can't"))
        assertNull(ToolRouter.parse("} {"))
    }
}
