package com.teamtokito.tokito.security

/**
 * The scanners explain a verdict in plain English. These patterns recognise each of those sentences, so the
 * screen can show it in the user's language ([ReasonText]). Pure code: unit tests check that every sentence
 * the scanners can produce is matched.
 */
object ReasonPatterns {
    class Match(val id: String, val args: List<String>)

    private val patterns: List<Pair<String, Regex>> = listOf(
        "payload" to Regex("^Dangerous '(.+):' payload .*"),
        "malformed" to Regex("^The link is malformed or hides its real destination$"),
        "at_trick" to Regex("^Uses an '@' trick .* '(.+)', not what appears at the start$"),
        "known_phish" to Regex("^Known phishing site: '(.+)' is on the list of scam sites built into Tokito$"),
        "raw_ip" to Regex("^Points to a raw IP address instead of a named website$"),
        "lookalike_chars" to Regex("^Domain uses lookalike characters to imitate a real website$"),
        "verified" to Regex("^Well-known verified domain$"),
        "typosquat" to Regex("^Domain '(.+)' imitates '(.+)' with a small spelling change$"),
        "brand_inside" to Regex("^'(.+)' is used inside the name of '(.+)', which is not the real site$"),
        "brand_in_addr" to Regex("^'(.+)' appears in the address, but the site actually belongs to '(.+)'$"),
        "disguised_number" to Regex("^The address is a disguised number, not a website name$"),
        "machine_made" to Regex("^The site name looks machine-made: many hyphens or digits$"),
        "brand_in_path" to Regex("^'(.+)' is in the page path of a site that is not .+$"),
        "free_hosted" to Regex("^A free-hosted page asking for sign-in or imitating a brand$"),
        "forwards" to Regex("^The link forwards you to another address hidden in its query$"),
        "no_https" to Regex("^Connection is not encrypted \\(http, not https\\)$"),
        "real_https" to Regex("^The real '(.+)' site always uses https$"),
        "shortened" to Regex("^Shortened link .* the true destination is hidden$"),
        "bad_tld" to Regex("^Uses '\\.(.+)', a domain ending heavily abused by scammers$"),
        "deep_subdomains" to Regex("^Unusually deep chain of subdomains$"),
        "odd_port" to Regex("^Connects on a non-standard network port \\((.+)\\)$"),
        "bait_word" to Regex("^Contains bait wording often used in scams \\('(.+)'\\)$"),
        "anyone_publish" to Regex("^Anyone can publish a page on '(.+)' .* asks for logins or verification$"),
        "login_unknown" to Regex("^Asks for logins/verification on an unrecognised site$"),
        "apk" to Regex("^Links directly to an Android installer \\(\\.apk\\) .* high risk of malware$"),
        "long_url" to Regex("^Abnormally long web address$"),
        "encoding" to Regex("^Heavy character encoding, often used to disguise a link$"),
        "no_signals" to Regex("^No risk signals found$"),
        "pay_link" to Regex("^This is a payment link .* confirm you trust the sender$"),
        "collect" to Regex("^A 'collect' request takes money from you; paying a shop never needs one$"),
        "no_payee" to Regex("^Payment link does not declare a payee UPI ID$"),
        "bad_payee" to Regex("^Payee UPI ID '(.+)' looks malformed$"),
        "big_amount" to Regex("^Requests a large amount \\((.+)\\)$"),
        "mail_forged" to Regex("^The sender failed its identity check, so this message may be forged$"),
        "mail_name_addr" to Regex("^The name shows one address but the mail comes from (.+)$"),
        "mail_name_brand" to Regex("^The name says \"(.+)\" but the mail comes from (.+)$"),
        "mail_link_goes" to Regex("^A link goes to (.+?): (.+)$"),
        "mail_link_unsafe" to Regex("^A link looks unsafe: (.+)$"),
        "mail_link_text" to Regex("^A link shows (.+) but really opens (.+)$"),
        "mail_pressure" to Regex("^Uses pressure wording typical of scams$"),
        "mail_known_scam" to Regex("^Reads like a known scam: (.+)$"),
        "mail_ai" to Regex("^Contains text written to give orders to an AI assistant$")
    )

    fun match(reason: String): Match? {
        for ((id, re) in patterns) {
            val m = re.matchEntire(reason.trim()) ?: continue
            return Match(id, m.groupValues.drop(1))
        }
        return null
    }

    val ids: List<String> get() = patterns.map { it.first }
}
