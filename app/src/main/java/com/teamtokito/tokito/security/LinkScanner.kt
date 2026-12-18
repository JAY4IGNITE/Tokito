package com.teamtokito.tokito.security

import java.net.IDN
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/**
 * LinkGuard — 100% on-device URL threat analysis (no network calls, works in airplane mode).
 *
 * Design goals (aligned with Tokito's zero-cloud pitch):
 *  - Pure Kotlin + java.net only, so it is unit-testable on the JVM and adds ~0 ms of I/O.
 *  - Heuristic, explainable scoring: every point added comes with a human-readable reason
 *    that the warning screen shows to the user.
 *  - Tuned for scams common in India: fake KYC/UPI links, bank typosquats, lottery bait,
 *    shortened links forwarded in WhatsApp groups.
 *
 * Verdict levels:
 *  SAFE    (score < 30)  -> open directly
 *  CAUTION (30..59)      -> interstitial with "Proceed" enabled
 *  DANGER  (>= 60)       -> full-screen warning, proceed requires explicit override
 */
object LinkScanner {

    enum class RiskLevel { SAFE, CAUTION, DANGER }

    data class LinkVerdict(
        val url: String,
        val host: String,
        val score: Int,
        val level: RiskLevel,
        val reasons: List<String>
    )

    fun isShortened(url: String): Boolean {
        val host = runCatching { java.net.URI(url.trim()).host }.getOrNull() ?: return false
        return registrableDomain(normalizeHost(host)) in shortenerDomains
    }

    fun isHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
    }

    fun normalizeHost(host: String): String =
        host.lowercase(Locale.ROOT).removePrefix("www.")

    /** Well-known domains that get a fast-path SAFE verdict (unless a hard red flag fires). */
    internal val trustedDomains = setOf(
        "google.com", "google.co.in", "youtube.com", "whatsapp.com", "wa.me", "web.whatsapp.com",
        "facebook.com", "instagram.com", "twitter.com", "x.com", "linkedin.com",
        "microsoft.com", "apple.com", "github.com", "wikipedia.org", "telegram.org", "t.me",
        "amazon.in", "amazon.com", "amazon.co.uk", "flipkart.com", "myntra.com", "meesho.com",
        "paytm.com", "phonepe.com", "bhimupi.org.in", "npci.org.in",
        "onlinesbi.sbi", "sbi.co.in", "hdfcbank.com", "icicibank.com", "axisbank.com",
        "kotak.com", "irctc.co.in", "indiapost.gov.in", "uidai.gov.in", "incometax.gov.in",
        "zoom.us", "meet.google.com", "maps.google.com", "netflix.com", "spotify.com"
    )

    /** Trusted sites where anyone can publish a page, so a trusted host name alone proves nothing. */
    private val userContentHosts = setOf(
        "docs.google.com", "sites.google.com", "drive.google.com", "forms.gle", "storage.googleapis.com", "t.me", "wa.me"
    )

    /** Brands criminals typosquat most often (checked with edit distance + subdomain abuse). */
    internal val protectedBrands = listOf(
        "google", "whatsapp", "facebook", "instagram", "youtube", "amazon", "flipkart",
        "paytm", "phonepe", "gpay", "sbi", "onlinesbi", "hdfc", "hdfcbank", "icici",
        "icicibank", "axisbank", "irctc", "netflix", "microsoft", "apple", "airtel",
        "jio", "uidai", "aadhaar", "incometax"
    )

    /** Brands where a sign-in or payment is likely, so an unencrypted link to the real domain is a warning. */
    private val moneyBrands = setOf(
        "sbi", "onlinesbi", "hdfc", "hdfcbank", "icici", "icicibank", "axisbank", "kotak",
        "paytm", "phonepe", "gpay", "irctc", "uidai", "incometax", "npci"
    )

    private val shortenerDomains = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "cutt.ly", "is.gd", "rb.gy",
        "tiny.cc", "rebrand.ly", "shorturl.at", "lnkd.in", "s.id", "surl.li", "clck.ru"
    )

    private val suspiciousTlds = setOf(
        "xyz", "top", "tk", "ml", "ga", "cf", "gq", "icu", "click", "link", "rest",
        "zip", "mov", "work", "loan", "men", "cam", "quest", "buzz", "monster"
    )

    private val scamKeywords = listOf(
        "kyc", "lottery", "lucky-draw", "luckydraw", "you-won", "youwon", "free-gift",
        "freegift", "claim-prize", "claimprize", "verify-account", "account-blocked",
        "accountblocked", "suspend", "redeem", "cashback-offer", "refund-pending",
        "update-pan", "pan-card", "aadhaar-update", "electricity-bill-due", "sim-block",
        "otp-verify", "reward-points", "gift-card", "work-from-home-earn"
    )

    private val credentialWords = listOf("login", "signin", "sign-in", "verify", "secure", "account", "update", "password", "otp")

    private val freeHostingDomains = setOf(
        "000webhostapp.com", "weebly.com", "wixsite.com", "blogspot.com", "webflow.io", "netlify.app",
        "vercel.app", "pages.dev", "web.app", "firebaseapp.com", "glitch.me", "herokuapp.com", "github.io", "godaddysites.com"
    )

    private fun credWordPresent(lowerUrl: String) = credentialWords.any { lowerUrl.contains(it) }

    /** Valid URI scheme per RFC 3986: ALPHA *( ALPHA / DIGIT / "+" / "-" / "." ). */
    private val schemeRegex = Regex("[A-Za-z][A-Za-z0-9+.-]*")

    fun scan(rawUrl: String): LinkVerdict {
        val reasons = mutableListOf<String>()
        var score = 0
        val trimmed = rawUrl.trim()

        // java.net.URI cannot parse a non-ASCII (IDN) host as a server authority, so convert
        // just the host to punycode first; the original string is still what we report.
        val uri = runCatching { URI(asciiHostForm(trimmed)) }.getOrNull()

        // Fall back to the raw prefix when java.net.URI rejects the string (e.g. an unencoded
        // space or '|' in a upi:// pn/tn parameter), so payment links still get UPI checks.
        // The prefix must look like a real scheme so garbage cannot be mistaken for one.
        val scheme = (uri?.scheme
            ?: trimmed.substringBefore(':', "").takeIf { schemeRegex.matches(it) }
            ?: "")
            .lowercase(Locale.ROOT)

        // Non-web schemes: UPI payment links get their own checks; dangerous script/intent/file schemes are blocked.
        if (scheme == "upi") {
            return scanUpiLink(trimmed)
        }
        if (scheme in setOf("javascript", "vbscript", "data", "intent", "file")) {
            return LinkVerdict(
                trimmed,
                "",
                85,
                RiskLevel.DANGER,
                listOf("Dangerous '$scheme:' payload — could execute code or launch unauthorized app actions")
            )
        }

        // Unparseable or schemeless input — treat with caution rather than crash.
        if (uri == null || uri.host.isNullOrBlank()) {
            return LinkVerdict(trimmed, "", 40, RiskLevel.CAUTION, listOf("The link is malformed or hides its real destination"))
        }

        val host = normalizeHost(uri.host)
        val registrable = registrableDomain(host)
        val fullUrlLower = trimmed.lowercase(Locale.ROOT)

        // ---- HARD RED FLAGS (fire even for trusted-looking hosts) ----

        // 1. userinfo trick: https://sbi.co.in@evil.xyz/ — browser goes to evil.xyz
        if (!uri.rawUserInfo.isNullOrBlank()) {
            score += 45
            reasons += "Uses an '@' trick — the real destination is '$host', not what appears at the start"
        }

        // 0. A host on the phishing list that ships inside the app (checked offline).
        ThreatHostList.listedAs(host)?.let { listed ->
            score += 100
            reasons += "Known phishing site: '$listed' is on the list of scam sites built into Tokito"
        }

        // 2. Raw IP address instead of a domain
        if (isIpLiteral(host)) {
            score += 40
            reasons += "Points to a raw IP address instead of a named website"
        }

        // 3. Punycode / lookalike unicode domain (e.g. xn--pypal-4ve.com). Unicode hosts were
        //    already converted to their xn-- form above; the > 127 test is defence in depth.
        if (host.contains("xn--") || host.any { it.code > 127 }) {
            score += 60
            reasons += "Domain uses lookalike characters to imitate a real website"
        }

        // Trusted fast path — only if no hard red flag fired.
        val userContent = host in userContentHosts
        // A bank, payment or government site over plain http is never normal, so it is not waved through.
        val plainHttpMoneySite = scheme == "http" && registrable.substringBefore('.') in moneyBrands
        if (score == 0 && !userContent && !plainHttpMoneySite && (registrable in trustedDomains || host in trustedDomains)) {
            return LinkVerdict(trimmed, host, 0, RiskLevel.SAFE, listOf("Well-known verified domain"))
        }

        // ---- BRAND IMPERSONATION ----

        val hostLabels = host.split('.')
        val regLabels = registrable.split('.')
        // Brand-bearing label of the registrable domain: 'google' for google.co.in, 'sbl' for sbl.co.in.
        val coreLabel = regLabels.first()
        // Labels the site owner controls above the registrable domain (where brand names get buried).
        val subLabels = hostLabels.dropLast(regLabels.size)

        val maybeTyposquat = registrable !in trustedDomains && registrable !in shortenerDomains
        for (brand in protectedBrands) {
            // Typosquat: paytrn.com, flipkert.com — close but not equal, and not the real domain.
            // Allowed distance scales with brand length so short brands (sbi, jio) don't
            // false-positive on unrelated short words (e.g. bit.ly vs sbi). Short brands
            // additionally require a matching first character so unrelated words like
            // bio/rio/pay are not treated as jio/gpay typosquats. A label that is the brand
            // padded with digits/hyphens (pay-tm, sbi123) is also treated as a near-miss.
            if (maybeTyposquat && coreLabel != brand && isNearMiss(coreLabel, brand)) {
                score += 45
                reasons += "Domain '$registrable' imitates '$brand' with a small spelling change"
                break
            }
            // Brand glued into a longer name: secure-paytm-login.com.
            if (coreLabel != brand && registrable !in trustedDomains && coreLabel.split('-').any { it == brand }) {
                score += 40
                reasons += "'$brand' is used inside the name of '$registrable', which is not the real site"
                break
            }
            // Subdomain abuse: paytm.secure-verify.xyz — brand name buried under a stranger's domain.
            if (coreLabel != brand && subLabels.any { it == brand } && registrable !in trustedDomains) {
                // Shared platforms (github.io, netlify.app) let anyone pick a subdomain, so that stays a caution.
                score += if (registrable in freeHostingDomains) 40 else 60
                reasons += "'$brand' appears in the address, but the site actually belongs to '$registrable'"
                break
            }
        }

        // ---- SOFT SIGNALS ----

        // Obfuscated IP forms (http://3232235777, http://0xC0A80001) that browsers still open.
        if (Regex("^(0x[0-9a-f]+|\\d{8,10})$", RegexOption.IGNORE_CASE).matches(host)) {
            score += 40
            reasons += "The address is a disguised number, not a website name"
        }

        // Names stuffed with hyphens and digits (sbi-kyc-update-2026.in) are how throw-away scam domains look.
        if (coreLabel.count { it == '-' } >= 3 || (coreLabel.count { it.isDigit() } >= 4 && coreLabel.any { it.isLetter() })) {
            score += 10
            reasons += "The site name looks machine-made: many hyphens or digits"
        }

        // A brand named in the path of someone else's site (evil.xyz/paypal/login).
        val pathLower = uri.path?.lowercase(Locale.ROOT).orEmpty()
        val brandInPath = protectedBrands.firstOrNull { it.length >= 5 && pathLower.contains("/$it") && coreLabel != it }
        if (brandInPath != null && registrable !in trustedDomains) {
            score += 15
            reasons += "'$brandInPath' is in the page path of a site that is not $brandInPath"
        }

        // Free hosting that scammers use for fake sign-in pages.
        if (registrable in freeHostingDomains && (credWordPresent(fullUrlLower) || protectedBrands.any { it.length >= 5 && host.contains(it) })) {
            score += 20
            reasons += "A free-hosted page asking for sign-in or imitating a brand"
        }

        // Open redirect: the link bounces to another address given in the query.
        if (Regex("[?&](url|redirect|redirect_uri|next|target|dest|goto|return)=https?(%3a|:)", RegexOption.IGNORE_CASE).containsMatchIn(trimmed) && registrable !in trustedDomains) {
            score += 15
            reasons += "The link forwards you to another address hidden in its query"
        }

        if (scheme == "http") {
            score += 15
            reasons += "Connection is not encrypted (http, not https)"
            if (plainHttpMoneySite) {
                score += 15
                reasons += "The real '$coreLabel' site always uses https"
            }
        }

        if (registrable in shortenerDomains) {
            score += 30
            reasons += "Shortened link — the true destination is hidden"
        }

        val tld = hostLabels.lastOrNull() ?: ""
        if (tld in suspiciousTlds) {
            score += 20
            reasons += "Uses '.$tld', a domain ending heavily abused by scammers"
        }

        if (hostLabels.size >= 5) {
            score += 10
            reasons += "Unusually deep chain of subdomains"
        }

        if (uri.port != -1 && uri.port != 80 && uri.port != 443) {
            score += 20
            reasons += "Connects on a non-standard network port (${uri.port})"
        }

        val matchedScamWord = scamKeywords.firstOrNull { fullUrlLower.contains(it) }
        if (matchedScamWord != null) {
            score += 20
            reasons += "Contains bait wording often used in scams ('$matchedScamWord')"
        }

        val credWord = credentialWords.firstOrNull { fullUrlLower.contains(it) }
        if (credWord != null && (registrable !in trustedDomains || userContent)) {
            score += if (userContent) 30 else 10
            reasons += if (userContent) "Anyone can publish a page on '$host' — this one asks for logins or verification"
            else "Asks for logins/verification on an unrecognised site"
        }

        if (uri.path?.lowercase(Locale.ROOT)?.substringBefore('?')?.endsWith(".apk") == true ||
            fullUrlLower.endsWith(".apk") || fullUrlLower.contains(".apk?")
        ) {
            score += 60
            reasons += "Links directly to an Android installer (.apk) — high risk of malware"
        }

        if (trimmed.length > 120) {
            score += 5
            reasons += "Abnormally long web address"
        }

        if (Regex("%[0-9a-fA-F]{2}").findAll(trimmed).count() > 6) {
            score += 10
            reasons += "Heavy character encoding, often used to disguise a link"
        }

        val level = toLevel(score)
        if (reasons.isEmpty()) reasons += "No risk signals found"
        return LinkVerdict(trimmed, host, score, level, reasons)
    }

    /**
     * True when [label] is a deliberate near-miss of [brand]: within a small edit distance
     * (1 for brands of up to 4 characters, otherwise 2), not much shorter than the brand,
     * sharing the first character for short brands, or the brand padded with digits/hyphens.
     */
    private fun isNearMiss(label: String, brand: String): Boolean {
        if (label.isEmpty()) return false
        val stripped = label.filter { it.isLetter() }
        if (stripped == brand) return true // pay-tm, sbi123, phone-pe
        val maxDist = if (brand.length <= 4) 1 else 2
        val dist = levenshtein(label, brand)
        return dist in 1..maxDist &&
            label.length >= brand.length - 1 &&
            (brand.length > 4 || label.first() == brand.first())
    }

    /** Minimal checks for upi:// deep links (fake payment requests forwarded in groups). */
    private fun scanUpiLink(rawUrl: String): LinkVerdict {
        val reasons = mutableListOf<String>()
        var score = 30 // any payment link deserves a pause by default
        reasons += "This is a payment link — confirm you trust the sender"
        if (rawUrl.startsWith("upi://collect", ignoreCase = true)) {
            score += 40
            reasons += "A 'collect' request takes money from you; paying a shop never needs one"
        }

        val query = rawUrl.substringAfter('?', "")
        val params = query.split('&').mapNotNull {
            val kv = it.split('=', limit = 2)
            if (kv.size == 2) kv[0].lowercase(Locale.ROOT) to percentDecode(kv[1]) else null
        }.toMap()

        val payee = params["pa"] ?: ""
        if (payee.isBlank()) {
            score += 20
            reasons += "Payment link does not declare a payee UPI ID"
        } else if (!Regex("^[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}$").matches(payee)) {
            score += 30
            reasons += "Payee UPI ID '$payee' looks malformed"
        }
        if ((params["am"]?.toDoubleOrNull() ?: 0.0) > 5000.0) {
            score += 15
            reasons += "Requests a large amount (₹${params["am"]})"
        }
        return LinkVerdict(rawUrl, payee, score, toLevel(score), reasons)
    }

    /** Decodes %xx escapes in a UPI parameter (pa=merchant%40okaxis); returns input if undecodable. */
    private fun percentDecode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun toLevel(score: Int) = when {
        score >= 60 -> RiskLevel.DANGER
        score >= 30 -> RiskLevel.CAUTION
        else -> RiskLevel.SAFE
    }

    /**
     * java.net.URI cannot parse a non-ASCII (IDN) hostname as a server authority — `host` comes
     * back null (or the constructor throws) — so a Cyrillic "аpple.com" would hit the
     * "malformed" branch and never reach the lookalike check. This converts only the host
     * label to punycode so it is scored exactly like an "xn--" host, with every other signal
     * (userinfo '@' trick, port, path, query) preserved. ASCII input is returned unchanged.
     */
    private fun asciiHostForm(raw: String): String {
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return raw
        val authorityStart = schemeEnd + 3
        val authorityEnd = raw.indexOfAny(charArrayOf('/', '?', '#'), authorityStart)
            .let { if (it == -1) raw.length else it }
        val authority = raw.substring(authorityStart, authorityEnd)
        if (authority.none { it.code > 127 }) return raw

        val userInfo = authority.substringBeforeLast('@', "")
        val hostPort = authority.substringAfterLast('@')
        if (hostPort.startsWith("[")) return raw // IPv6 literal; nothing to convert
        val hostOnly = hostPort.substringBefore(':')
        val port = hostPort.substringAfter(':', "")
        val ascii = runCatching { IDN.toASCII(hostOnly, IDN.ALLOW_UNASSIGNED) }.getOrNull()
            ?: return raw

        return buildString {
            append(raw, 0, authorityStart)
            if (userInfo.isNotEmpty()) append(userInfo).append('@')
            append(ascii)
            if (port.isNotEmpty()) append(':').append(port)
            append(raw, authorityEnd, raw.length)
        }
    }

    private fun isIpLiteral(host: String): Boolean =
        Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host) || host.startsWith("[") // IPv6

    /**
     * Best-effort registrable domain (eTLD+1). Handles common multi-part public suffixes
     * (Indian ones first) without shipping the full public-suffix list.
     */
    internal fun registrableDomain(host: String): String {
        val multiPartSuffixes = setOf(
            "co.in", "org.in", "gov.in", "ac.in", "net.in", "res.in", "nic.in", "edu.in",
            "firm.in", "gen.in", "ind.in", "mil.in",
            "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "ltd.uk", "plc.uk",
            "com.au", "net.au", "org.au", "edu.au", "gov.au",
            "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp",
            "com.br", "net.br", "org.br", "gov.br",
            "co.nz", "co.za", "co.kr", "co.id", "co.th",
            "com.sg", "com.my", "com.pk", "com.bd", "com.np", "com.lk", "com.hk",
            "com.cn", "com.tw", "com.mx", "com.ar", "com.tr", "com.ph", "com.vn",
            "com.ng", "com.eg", "com.sa", "com.ae"
        )
        val labels = host.split('.')
        if (labels.size <= 2) return host
        val lastTwo = labels.takeLast(2).joinToString(".")
        return if (lastTwo in multiPartSuffixes) labels.takeLast(3).joinToString(".")
        else lastTwo
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                dp[j] = minOf(
                    dp[j] + 1,
                    dp[j - 1] + 1,
                    prev + if (a[i - 1] == b[j - 1]) 0 else 1
                )
                prev = temp
            }
        }
        return dp[b.length]
    }

    /** Extracts http(s) URLs from free text (used on captured notifications). */
    fun extractUrls(text: String): List<String> =
        Regex("""(?i)\b(?:https?://|www\.)[^\s<>"')\]]+""")
            .findAll(text)
            .map { m -> m.value.trimEnd('.', ',', ';', '!', '?') }
            .map { if (it.startsWith("www.", ignoreCase = true)) "https://$it" else it }
            .distinct()
            .toList()
}
