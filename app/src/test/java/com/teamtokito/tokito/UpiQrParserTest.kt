package com.teamtokito.tokito

import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.security.UpiParseResult
import com.teamtokito.tokito.security.UpiQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiQrParserTest {

    @Test
    fun parsesValidUpiQrWithPayeeAndAmount() {
        val uri = "upi://pay?pa=merchant@okaxis&pn=Green%20Cafe&am=150.00&cu=INR&tn=Coffee"
        val res = UpiQrParser.parse(uri)
        assertTrue(res is UpiParseResult.Valid)
        val p = (res as UpiParseResult.Valid).payment
        assertEquals("merchant@okaxis", p.vpa)
        assertEquals("Green Cafe", p.payeeName)
        assertEquals("150.00", p.amount)
        assertEquals("INR", p.currency)
        assertEquals("Coffee", p.note)
    }

    @Test
    fun rejectsMalformedVpaWithoutAtSymbol() {
        val res = UpiQrParser.parse("upi://pay?pa=not-a-vpa&pn=Scam&am=500")
        assertTrue(res is UpiParseResult.Invalid)
    }

    @Test
    fun rejectsDuplicatePayeeParameterTampering() {
        val res = UpiQrParser.parse("upi://pay?pa=legit@oksbi&pa=evil@ybl&pn=Shop")
        assertTrue(res is UpiParseResult.Invalid)
    }

    @Test
    fun rejectsNegativeOrNonInrPayment() {
        assertTrue(UpiQrParser.parse("upi://pay?pa=merchant@ybl&am=-10&cu=INR") is UpiParseResult.Invalid)
        assertTrue(UpiQrParser.parse("upi://pay?pa=merchant@ybl&am=10&cu=USD") is UpiParseResult.Invalid)
        assertTrue(UpiQrParser.parse("upi://pay?pa=merchant@ybl&am=250000&cu=INR") is UpiParseResult.Invalid)
    }

    @Test
    fun returnsNotUpiForWebUrls() {
        assertTrue(UpiQrParser.parse("https://google.com") is UpiParseResult.NotUpi)
        assertTrue(UpiQrParser.parse("hello world") is UpiParseResult.NotUpi)
    }

    @Test
    fun flagsDangerousNonWebSchemesAndApkLinksAsDanger() {
        assertEquals(LinkScanner.RiskLevel.DANGER, LinkScanner.scan("javascript:alert(1)").level)
        assertEquals(LinkScanner.RiskLevel.DANGER, LinkScanner.scan("intent://pay#Intent;package=com.evil;end").level)
        assertEquals(LinkScanner.RiskLevel.DANGER, LinkScanner.scan("https://untrusted.example/app.apk").level)
    }
}
