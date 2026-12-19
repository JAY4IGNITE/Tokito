package com.teamtokito.tokito

import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.security.Reason
import com.teamtokito.tokito.security.ReasonText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A scanner finding with no wording would show a raw id to the user, so every id the scanners emit needs a string. */
class ReasonTest {
    private val links = listOf(
        "http://sbi-kyc-update.in/login", "https://paytm.example-login.com/verify", "http://192.168.1.5/pay", "https://bit.ly/3xKyc9",
        "https://user@evil.com@bank.com", "http://xn--pypal-4ve.com", "https://accounts.google.com", "javascript:alert(1)",
        "https://a.b.c.d.e.f.example.com/x", "http://example.com:8080/login", "https://paypal.com.secure-login.tk/?next=https://evil.com",
        "https://example.com/app.apk", "https://sbi.co.in", "upi://pay?pa=a@b&am=9000", "upi://collect?pa=a@b", "upi://pay?am=10",
        "https://github.io/login", "https://hdfc-bank-login-secure-9999.example.xyz", "https://amaz0n.in", "https://12345678.example"
    )

    @Test fun everyIdTheLinkScannerEmitsHasWording() {
        val ids = links.flatMap { LinkScanner.scan(it).reasons }.map { Reason.idOf(it) }
        assertEquals(emptyList<String?>(), ids.filter { it == null || it !in ReasonText.texts }.distinct())
        assertTrue(ids.toSet().size >= 12)
    }

    @Test fun detailsSurviveTheRoundTrip() {
        val p = Reason.parse(Reason.of("typosquat", "sbi-login.com", "sbi"))!!
        assertEquals("typosquat", p.id); assertEquals(listOf("sbi-login.com", "sbi"), p.args)
        assertNull(Reason.parse("An English sentence cached by an older version"))
    }

    @Test fun aLinkReasonCarriesTheFindingAboutTheLink() {
        val mail = Reason.of("mail_link_goes", "evil.com", Reason.of("no_https"))
        val p = Reason.parse(mail)!!
        assertEquals(listOf("evil.com", "", "no_https"), p.args)
        assertEquals(Reason.of("no_https"), Reason.innerOf(p.args.drop(1)))
    }

    @Test fun scannerFindingsCarryTheirDetails() {
        assertTrue(LinkScanner.scan("http://example.com:8080/login").reasons.any { Reason.parse(it)?.args == listOf("8080") })
    }
}
