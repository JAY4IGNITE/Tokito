package com.teamtokito.tokito

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Fails when a string in the English file has no Telugu or Hindi version, so no screen falls back to English by accident. */
class TranslationParityTest {
    private fun keys(dir: String): Set<String> {
        val xml = File("src/main/res/$dir/strings.xml").readText()
        return Regex("""<string\s+name="([^"]+)"(?![^>]*translatable="false")""").findAll(xml).map { it.groupValues[1] }.toSet()
    }

    @Test fun everyEnglishStringHasATeluguVersion() {
        val missing = keys("values") - keys("values-te")
        assertTrue("Missing in values-te: $missing", missing.isEmpty())
    }

    @Test fun everyEnglishStringHasAHindiVersion() {
        val missing = keys("values") - keys("values-hi")
        assertTrue("Missing in values-hi: $missing", missing.isEmpty())
    }
}
