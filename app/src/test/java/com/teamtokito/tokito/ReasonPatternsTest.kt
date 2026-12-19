package com.teamtokito.tokito

import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.security.ReasonPatterns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every explanation the link scanner can give must be recognised, or it would stay in English on a Telugu phone. */
class ReasonPatternsTest {
    private val links = listOf(
        "http://sbi-kyc-update.in/login", "https://paytm.example-login.com/verify", "http://192.168.1.5/pay", "https://bit.ly/3xKyc9",
        "https://user@evil.com@bank.com", "http://xn--pypal-4ve.com", "https://accounts.google.com", "javascript:alert(1)",
        "https://a.b.c.d.e.f.example.com/x", "http://example.com:8080/login", "https://paypal.com.secure-login.tk/?next=https://evil.com",
        "https://example.com/app.apk", "https://sbi.co.in", "upi://pay?pa=a@b&am=9000", "upi://collect?pa=a@b", "upi://pay?am=10",
        "https://github.io/login", "https://hdfc-bank-login-secure-9999.example.xyz", "https://amaz0n.in", "https://12345678.example"
    )

    @Test fun everyReasonTheLinkScannerGivesIsRecognised() {
        val seen = mutableSetOf<String>()
        for (u in links) for (r in LinkScanner.scan(u).reasons) {
            val m = ReasonPatterns.match(r)
            assertNotNull("not recognised: $r", m)
            seen += m!!.id
        }
        println("recognised ${seen.size} kinds: $seen")
        assertTrue(seen.size >= 12)
    }

    @Test fun extractsTheDetailsForTheTranslatedSentence() {
        val m = ReasonPatterns.match("Domain 'sbi-login.com' imitates 'sbi' with a small spelling change")!!
        assertEquals("typosquat", m.id); assertEquals(listOf("sbi-login.com", "sbi"), m.args)
        val n = ReasonPatterns.match("A link goes to evil.com: Connection is not encrypted (http, not https)")!!
        assertEquals("mail_link_goes", n.id); assertEquals(listOf("evil.com", "Connection is not encrypted (http, not https)"), n.args)
        assertEquals("mail_link_text", ReasonPatterns.match("A link shows paypal.com but really opens evil.com")!!.id)
        assertNull(ReasonPatterns.match("Something the scanner never says"))
    }
}
