package com.teamtokito.tokito

import com.teamtokito.tokito.voice.VoiceCatalog
import com.teamtokito.tokito.voice.VoiceGender
import com.teamtokito.tokito.voice.VoiceLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VoiceCatalogTest {
    @Test fun everyLanguageHasAMaleAndAFemaleVoice() {
        for (l in VoiceLang.entries) for (g in VoiceGender.entries) assertEquals(l, VoiceCatalog.find(l, g).lang)
        assertEquals(6, VoiceCatalog.all.map { it.dir }.toSet().size)
    }

    @Test fun theScriptDecidesWhichLanguageReads() {
        assertEquals(VoiceLang.EN, VoiceCatalog.langOfText("Your account will be blocked today."))
        assertEquals(VoiceLang.HI, VoiceCatalog.langOfText("आपका खाता आज बंद हो जाएगा।"))
        assertEquals(VoiceLang.TE, VoiceCatalog.langOfText("మీ ఖాతా ఈ రోజు బ్లాక్ అవుతుంది."))
        assertEquals(VoiceLang.HI, VoiceCatalog.langOfText("आपका OTP 4821 है"))
        assertEquals(VoiceLang.EN, VoiceCatalog.langOfText("1234"))
    }

    @Test fun speakableDropsMarkdownAndLinks() {
        val s = VoiceCatalog.speakable("**Hi** there!\n\nSee https://example.com/x for `code`.")
        assertFalse(s.contains("*")); assertFalse(s.contains("http")); assertFalse(s.contains("`"))
        assertEquals("Hi there!. See link for code.", s)
    }
}
