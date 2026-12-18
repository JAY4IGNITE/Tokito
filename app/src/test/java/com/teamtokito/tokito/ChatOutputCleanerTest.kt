package com.teamtokito.tokito

import com.teamtokito.tokito.services.ChatOutputCleaner
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatOutputCleanerTest {

    @Test fun screenshotReplyBecomesTheSentence() {
        // Exactly what Ask showed for "hi": escaped newlines, a code fence and a stray closing tag.
        val raw = "\\n`` py\\n\\nprint(\"Hello, how can I assist you today?\")\\n\\n ``</python>"
        assertEquals("Hello, how can I assist you today?", ChatOutputCleaner.clean(raw))
    }

    @Test fun templateTokensAreRemoved() {
        assertEquals("Sure.", ChatOutputCleaner.clean("<|im_start|>assistant\nSure.<|im_end|>\n<|im_start|>user"))
    }

    @Test fun literalEscapesBecomeRealLines() {
        assertEquals("one\ntwo", ChatOutputCleaner.clean("one\\ntwo"))
    }

    @Test fun realCodeIsLeftAlone() {
        val code = "```python\nfor i in range(3):\n    print(i)\n```"
        assertEquals(code, ChatOutputCleaner.clean(code))
    }
}
