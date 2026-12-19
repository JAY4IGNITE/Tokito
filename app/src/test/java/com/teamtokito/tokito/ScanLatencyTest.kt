package com.teamtokito.tokito

import com.teamtokito.tokito.ml.PhishTokens
import com.teamtokito.tokito.security.LinkScanner
import org.junit.Assert.assertTrue
import org.junit.Test

/** NFR: scanning one message or link takes well under 100 ms (the model run itself is timed on the phone, Settings > Scam protection model). */
class ScanLatencyTest {
    private fun medianMs(n: Int, f: () -> Unit): Double {
        repeat(50) { f() }
        val t = DoubleArray(n) { val s = System.nanoTime(); f(); (System.nanoTime() - s) / 1e6 }
        t.sort(); return t[n / 2]
    }

    @Test fun linkScanIsFast() {
        val urls = listOf("https://www.google.com/search?q=cricket", "http://sbi-kyc-update.in/login", "https://bit.ly/3xKyc9", "upi://pay?pa=a@b&am=100")
        var i = 0
        val ms = medianMs(400) { LinkScanner.scan(urls[i++ % urls.size]) }
        println("link scan median %.3f ms".format(ms))
        assertTrue("median $ms ms", ms < 100)
    }

    @Test fun tokenizingAMessageAndAUrlIsFast() {
        val msg = "Dear customer your SBI account will be blocked today. Update PAN and KYC now: bit.ly/3xKyc9 ".repeat(5)
        assertTrue(medianMs(400) { PhishTokens.msgIds(msg) } < 100)
        assertTrue(medianMs(400) { PhishTokens.urlIds("http://secure-login.example-bank.verify-account.xyz/signin?id=48213") } < 100)
    }
}
