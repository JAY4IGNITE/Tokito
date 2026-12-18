package com.teamtokito.tokito.email

import com.teamtokito.tokito.security.LinkScanner
import java.util.Locale

/**
 * Spam / phishing check for one mail, entirely on the phone. Every point comes with a reason
 * in plain words, which the reader and the alert show as they are.
 *
 * Signals, strongest first: a forged-looking sender (failed SPF/DKIM/DMARC, a display name that
 * claims another address or brand), links that lie about where they go, dangerous links
 * ([LinkScanner]), scam wording, and the on-device scam classifier when one is passed in.
 */
object EmailThreatScanner {

    const val SAFE = 0
    const val SUSPICIOUS = 1
    const val DANGER = 2

    data class Verdict(val level: Int, val reasons: List<String>)

    private val freeMail = setOf(
        "gmail.com", "googlemail.com", "yahoo.com", "yahoo.in", "outlook.com", "hotmail.com",
        "live.com", "icloud.com", "proton.me", "protonmail.com", "rediffmail.com", "aol.com"
    )

    private val pressure = listOf(
        Regex("verify your (account|identity|details)"),
        Regex("(account|card|sim) (has been |is |will be )?(suspended|blocked|locked|limited|deactivated)"),
        Regex("(act|respond|reply) (now|immediately)"),
        Regex("within (24|48) hours"),
        Regex("final (notice|warning)"),
        Regex("password (will )?expire"),
        Regex("unusual (sign-?in|activity|login)"),
        Regex("(claim|collect) your (prize|reward|refund|gift)"),
        Regex("you (have )?won"),
        Regex("gift ?card"),
        Regex("\\bkyc\\b"),
        Regex("click (the )?(link|button) below")
    )

    private val looksLikeUrl = Regex("^(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?:[/?#]\\S*)?$", RegexOption.IGNORE_CASE)

    /** Splits `Name <addr@host>` into its two halves; a bare address has no name. */
    internal fun splitSender(from: String): Pair<String, String> {
        val open = from.lastIndexOf('<')
        val close = from.lastIndexOf('>')
        if (open >= 0 && close > open) {
            return from.substring(0, open).trim().trim('"') to from.substring(open + 1, close).trim()
        }
        return "" to from.trim()
    }

    fun scan(
        from: String,
        subject: String,
        body: String,
        links: List<EmailLink> = emptyList(),
        authFailed: Boolean = false,
        scamCategory: String? = null,
        aimedAtAssistants: Boolean = false
    ): Verdict {
        var score = 0
        val reasons = mutableListOf<String>()

        if (authFailed) {
            score += 40
            reasons += "The sender failed its identity check, so this message may be forged"
        }

        val (name, address) = splitSender(from)
        val senderDomain = address.substringAfter('@', "").lowercase(Locale.ROOT)
        val senderReg = if (senderDomain.isBlank()) "" else LinkScanner.registrableDomain(senderDomain)
        val nameLower = name.lowercase(Locale.ROOT)

        val shownAddress = Regex("[a-z0-9._%+-]+@([a-z0-9.-]+\\.[a-z]{2,})").find(nameLower)?.groupValues?.get(1)
        if (shownAddress != null && senderReg.isNotBlank() &&
            LinkScanner.registrableDomain(shownAddress) != senderReg
        ) {
            score += 45
            reasons += "The name shows one address but the mail comes from $senderDomain"
        } else if (senderReg.isNotBlank()) {
            val brand = LinkScanner.protectedBrands.firstOrNull { b ->
                val core = senderReg.substringBefore('.')
                Regex("\\b${Regex.escape(b)}\\b").containsMatchIn(nameLower) && core != b && core != b + "bank"
            }
            if (brand != null && senderReg !in LinkScanner.trustedDomains) {
                score += if (senderReg in freeMail) 45 else 35
                reasons += "The name says \"$brand\" but the mail comes from $senderDomain"
            }
        }

        var worstLink = 0
        var mismatch = false
        val seen = HashSet<String>()
        val candidates = links.map { it.href } + LinkScanner.extractUrls(body)
        for (href in candidates) {
            if (!seen.add(href) || seen.size > 25) continue
            val v = LinkScanner.scan(href)
            when (v.level) {
                LinkScanner.RiskLevel.DANGER -> if (worstLink < 60) {
                    worstLink = 60
                    reasons += "A link goes to ${v.host.ifBlank { "an unsafe address" }}: ${v.reasons.first()}"
                }
                LinkScanner.RiskLevel.CAUTION -> if (worstLink < 25) {
                    worstLink = 25
                    reasons += "A link looks unsafe: ${v.reasons.first()}"
                }
                else -> Unit
            }
        }
        score += worstLink

        for (link in links) {
            val shown = looksLikeUrl.matchEntire(link.text.trim())?.groupValues?.get(1)?.lowercase(Locale.ROOT) ?: continue
            val real = runCatching { java.net.URI(link.href).host }.getOrNull()?.lowercase(Locale.ROOT) ?: continue
            if (LinkScanner.registrableDomain(LinkScanner.normalizeHost(shown)) != LinkScanner.registrableDomain(LinkScanner.normalizeHost(real))) {
                mismatch = true
                reasons += "A link shows ${link.text.trim().take(40)} but really opens $real"
                break
            }
        }
        if (mismatch) score += 50

        val text = (subject + " " + body.take(3000)).lowercase(Locale.ROOT)
        val hits = pressure.count { it.containsMatchIn(text) }
        if (hits >= 2) {
            score += 25
            reasons += "Uses pressure wording typical of scams"
        } else if (hits == 1) {
            score += 10
        }

        if (scamCategory != null) {
            score += 50
            reasons += "Reads like a known scam: $scamCategory"
        }

        if (aimedAtAssistants) {
            score += 40
            reasons += "Contains text written to give orders to an AI assistant"
        }

        val level = when {
            score >= 60 -> DANGER
            score >= 30 -> SUSPICIOUS
            else -> SAFE
        }
        return Verdict(level, if (level == SAFE) emptyList() else reasons)
    }
}
