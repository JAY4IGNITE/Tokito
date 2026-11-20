package com.teamtokito.tokito

import com.teamtokito.tokito.cactus.WhistleSTT
import com.teamtokito.tokito.documents.DocumentKind
import com.teamtokito.tokito.documents.IdParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntakeFallbackTest {
    @Test
    fun testIdParserFallbackWorks() {
        val validAadhaar = "23456789012" + IdParser.aadhaarCheckDigit("23456789012")
        val sampleOcr = """
            Government of India
            Aadhaar
            Rahul Kumar
            DOB: 15/08/1995
            MALE
            ${IdParser.formatAadhaar(validAadhaar)}
        """.trimIndent()

        val parsed = IdParser.parse(sampleOcr)
        assertNotNull(parsed)
        assertEquals(DocumentKind.AADHAAR, parsed.kind)
        assertEquals("Rahul Kumar", parsed.name)
        assertTrue(parsed.dateOfBirth.isNotBlank())
        assertEquals("Male", parsed.gender)
        assertEquals(IdParser.formatAadhaar(validAadhaar), parsed.aadhaarNumber)
    }

    @Test
    fun testWhistleKeywordsIncludeVishingTerms() {
        val keywords = WhistleSTT.DEFAULT_SECURITY_KEYWORDS
        assertTrue(keywords.contains("digital arrest"))
        assertTrue(keywords.contains("customs seizure"))
        assertTrue(keywords.contains("cyber cell"))
    }
}
