package com.teamtokito.tokito

import com.teamtokito.tokito.security.Reason
import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.security.QrCodeDecoder
import com.teamtokito.tokito.security.ScanClassification
import com.teamtokito.tokito.security.ThreatHostList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Link and QR checking with no network at all: everything below runs from data inside the app. */
class OfflineLinkGuardTest {

    companion object {
        // First host written into the snapshot at src/main/assets/security (see scripts/build-threat-hosts.js).
        private const val LISTED = "0532816450.mexigas.com.mx"

        @BeforeClass
        @JvmStatic
        fun load() {
            File("src/main/assets/security/threat-hosts.bin").inputStream().use { ThreatHostList.load(it) }
        }
    }

    @Test fun snapshotIsLoadedAndLarge() {
        assertTrue("expected hundreds of thousands of hosts, got ${ThreatHostList.size}", ThreatHostList.size > 100_000)
    }

    @Test fun listedHostAndItsSubdomainsAreDanger() {
        assertEquals(LISTED, ThreatHostList.listedAs(LISTED))
        assertEquals(LISTED, ThreatHostList.listedAs("login.$LISTED"))
        val v = LinkScanner.scan("https://$LISTED/account")
        assertEquals(LinkScanner.RiskLevel.DANGER, v.level)
        assertTrue(v.reasons.any { Reason.idOf(it) == "known_phish" })
    }

    @Test fun ordinarySitesAreNotListed() {
        assertNull(ThreatHostList.listedAs("google.com"))
        assertNull(ThreatHostList.listedAs("wikipedia.org"))
        assertEquals(LinkScanner.RiskLevel.SAFE, LinkScanner.scan("https://en.wikipedia.org/wiki/UPI").level)
    }

    @Test fun disguisedNumberAddressIsFlagged() {
        assertTrue(LinkScanner.scan("http://3232235777/login").score >= 40)
    }

    @Test fun brandInPathOfAnotherSiteIsFlagged() {
        assertTrue(LinkScanner.scan("https://cheap-offers.example.org/paytm/login").score >= 15)
    }

    @Test fun textQrCarryingALinkIsJudgedByTheLink() {
        val c = QrCodeDecoder.classifyPayload("Pay your bill now: https://paytrn.com/kyc-update")
        assertTrue(c is ScanClassification.WebOrDeepLink)
        assertEquals(LinkScanner.RiskLevel.DANGER, (c as ScanClassification.WebOrDeepLink).localVerdict.level)
    }

    @Test fun androidDeepLinksInQrAreTreatedAsLinks() {
        assertTrue(QrCodeDecoder.classifyPayload("market://details?id=com.fake.bank") is ScanClassification.WebOrDeepLink)
        assertNotNull(QrCodeDecoder.classifyPayload("intent://scan#Intent;scheme=zxing;end"))
    }
}
