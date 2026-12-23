package com.teamtokito.tokito.services

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyLoopTest {
    private fun cut(s: String) = ExtractionEngine.loopStart(s).let { if (it < 0) s else s.take(it) }

    @Test fun repeatedCharacterDropsTheBrokenLine() =
        assertEquals("Watch for:\n- Fake names", cut("Watch for:\n- Fake names\n- Fake money (like \"1" + "0".repeat(80)))

    @Test fun repeatedSentenceIsCut() =
        assertEquals("Be careful.", cut("Be careful.\n" + "Do not share your OTP. ".repeat(5)))

    @Test fun loopWithNothingBeforeItLeavesNoReply() = assertEquals("", cut("ha".repeat(40)))

    @Test fun ordinaryRepliesAreUntouched() {
        val list = (1..12).joinToString("\n") { "- Step $it: check the sender's number before you reply" }
        for (s in listOf(list, "| A | B |\n|---|---|\n| 1 | 2 |", "Pay 1000000 now", "Hello.\n" + "-".repeat(40), "")) assertEquals(s, cut(s))
    }
}
