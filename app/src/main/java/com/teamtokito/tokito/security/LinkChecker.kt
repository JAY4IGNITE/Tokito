package com.teamtokito.tokito.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One verdict for a link, decided entirely on the phone: no network request is made for any link, so
 * checking works in airplane mode and nothing about what you open leaves the device. The verdict comes from
 * [LinkScanner] (address, domain and scam-pattern checks) and [ThreatHostList] (known phishing hosts).
 */
object LinkChecker {

    data class Verdict(
        val url: String,
        val host: String,
        val level: LinkScanner.RiskLevel,
        val localScore: Int,
        val reasons: List<String>
    )

    suspend fun check(context: Context, url: String): Verdict {
        withContext(Dispatchers.IO) { ThreatHostList.ensureLoaded(context) }
        val v = LinkScanner.scan(url)
        return Verdict(v.url, v.host, v.level, v.score, v.reasons)
    }
}
