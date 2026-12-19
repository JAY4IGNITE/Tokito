package com.teamtokito.tokito

import com.teamtokito.tokito.security.Reason
import com.teamtokito.tokito.email.EmailHttp
import com.teamtokito.tokito.email.EmailLink
import com.teamtokito.tokito.email.EmailThreatScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailThreatScannerTest {

    @Test
    fun ordinaryMailIsClean() {
        val v = EmailThreatScanner.scan(
            from = "Priya <priya@example.org>",
            subject = "Lunch on Friday?",
            body = "Are we still on for lunch? Menu: https://myfriendblog.dev/menu"
        )
        assertEquals(EmailThreatScanner.SAFE, v.level)
        assertTrue(v.reasons.isEmpty())
    }

    @Test
    fun realBrandMailIsClean() {
        val v = EmailThreatScanner.scan(
            from = "Amazon <order-update@amazon.in>",
            subject = "Your order has shipped",
            body = "Track it at https://www.amazon.in/gp/your-account/order-details",
            links = listOf(EmailLink("Track package", "https://www.amazon.in/track"))
        )
        assertEquals(EmailThreatScanner.SAFE, v.level)
    }

    @Test
    fun brandNameFromFreeMailIsDanger() {
        val v = EmailThreatScanner.scan(
            from = "PayTM Support <paytm.help123@gmail.com>",
            subject = "Your KYC is pending",
            body = "Your account will be blocked within 24 hours. Verify your account now."
        )
        assertEquals(EmailThreatScanner.DANGER, v.level)
    }

    @Test
    fun linkThatLiesAboutItsTargetIsDanger() {
        val v = EmailThreatScanner.scan(
            from = "Bank <alerts@somebank.example>",
            subject = "Statement",
            body = "See your statement",
            links = listOf(EmailLink("www.hdfcbank.com/login", "https://secure-hdfc-login.xyz/a"))
        )
        assertEquals(EmailThreatScanner.DANGER, v.level)
        assertTrue(v.reasons.any { Reason.idOf(it) == "mail_link_text" })
    }

    @Test
    fun failedSenderCheckAloneIsSuspicious() {
        val v = EmailThreatScanner.scan("a@example.org", "Hi", "hello", authFailed = true)
        assertEquals(EmailThreatScanner.SUSPICIOUS, v.level)
    }

    @Test
    fun anchorsAndAuthHeadersAreParsed() {
        val links = EmailHttp.extractAnchors("""<p><a class="x" href="https://a.example/p?x=1&amp;y=2">www.b.example</a> <a href="mailto:me@x.com">mail</a></p>""")
        assertEquals(1, links.size)
        assertEquals("https://a.example/p?x=1&y=2", links[0].href)
        assertEquals("www.b.example", links[0].text)
        assertTrue(EmailHttp.authFailed("mx.google.com; dkim=pass; spf=fail smtp.mailfrom=x"))
        assertTrue(!EmailHttp.authFailed("mx.google.com; dkim=pass; spf=pass; dmarc=pass"))
    }
}
