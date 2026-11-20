package com.teamtokito.tokito

import com.teamtokito.tokito.vision.VisualContextExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualContextExtractorTest {

    @Test
    fun testEmptyTextFallback() {
        val response = VisualContextExtractor.synthesizeVisualResponse(
            query = "What is this?",
            extractedText = "",
            hasLlm = false
        )
        assertTrue(response.contains("couldn't detect", ignoreCase = true) || response.contains("no clear text", ignoreCase = true))
    }

    @Test
    fun testExpiryDateExtraction() {
        val sampleOcr = """
            Fresh Organic Milk
            Net Qty: 1L
            EXPIRY DATE: 25/12/2026
            Batch No: 9942A
        """.trimIndent()

        val response = VisualContextExtractor.synthesizeVisualResponse(
            query = "When does this expire?",
            extractedText = sampleOcr,
            hasLlm = false
        )
        assertTrue(response.contains("25/12/2026"))
        assertTrue(response.contains("expire", ignoreCase = true) || response.contains("expiry", ignoreCase = true))
    }

    @Test
    fun testTotalAmountExtraction() {
        val receiptOcr = """
            SUPERMARKET STORE
            Item A - ₹150
            Item B - ₹250
            Total Amount: ₹400.00
            Thank you for shopping!
        """.trimIndent()

        val response = VisualContextExtractor.synthesizeVisualResponse(
            query = "What is the total amount?",
            extractedText = receiptOcr,
            hasLlm = false
        )
        assertTrue(response.contains("400"))
    }

    @Test
    fun testGeneralReadFallback() {
        val cardOcr = """
            Government of India
            Aadhaar Card
            Name: Rajesh Kumar
            DOB: 12/05/1990
        """.trimIndent()

        val response = VisualContextExtractor.synthesizeVisualResponse(
            query = "What does this document say?",
            extractedText = cardOcr,
            hasLlm = false
        )
        assertTrue(response.contains("Rajesh Kumar") || response.contains("Aadhaar", ignoreCase = true))
    }
}
