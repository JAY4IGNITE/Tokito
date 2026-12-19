package com.teamtokito.tokito.security

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T

/** A scanner's English explanation, shown in the language the user chose. Anything unrecognised stays as written. */
object ReasonText {
    private val res = mapOf(
        "payload" to R.string.rs_payload, "malformed" to R.string.rs_malformed, "at_trick" to R.string.rs_at_trick,
        "known_phish" to R.string.rs_known_phish, "raw_ip" to R.string.rs_raw_ip, "lookalike_chars" to R.string.rs_lookalike_chars,
        "verified" to R.string.rs_verified, "typosquat" to R.string.rs_typosquat, "brand_inside" to R.string.rs_brand_inside,
        "brand_in_addr" to R.string.rs_brand_in_addr, "disguised_number" to R.string.rs_disguised_number,
        "machine_made" to R.string.rs_machine_made, "brand_in_path" to R.string.rs_brand_in_path, "free_hosted" to R.string.rs_free_hosted,
        "forwards" to R.string.rs_forwards, "no_https" to R.string.rs_no_https, "real_https" to R.string.rs_real_https,
        "shortened" to R.string.rs_shortened, "bad_tld" to R.string.rs_bad_tld, "deep_subdomains" to R.string.rs_deep_subdomains,
        "odd_port" to R.string.rs_odd_port, "bait_word" to R.string.rs_bait_word, "anyone_publish" to R.string.rs_anyone_publish,
        "login_unknown" to R.string.rs_login_unknown, "apk" to R.string.rs_apk, "long_url" to R.string.rs_long_url,
        "encoding" to R.string.rs_encoding, "no_signals" to R.string.rs_no_signals, "pay_link" to R.string.rs_pay_link,
        "collect" to R.string.rs_collect, "no_payee" to R.string.rs_no_payee, "bad_payee" to R.string.rs_bad_payee,
        "big_amount" to R.string.rs_big_amount, "mail_forged" to R.string.rs_mail_forged, "mail_name_addr" to R.string.rs_mail_name_addr,
        "mail_name_brand" to R.string.rs_mail_name_brand, "mail_link_goes" to R.string.rs_mail_link_goes,
        "mail_link_unsafe" to R.string.rs_mail_link_unsafe, "mail_link_text" to R.string.rs_mail_link_text,
        "mail_pressure" to R.string.rs_mail_pressure, "mail_known_scam" to R.string.rs_mail_known_scam, "mail_ai" to R.string.rs_mail_ai
    )

    fun localize(reason: String): String {
        val m = ReasonPatterns.match(reason) ?: return reason
        val id = res[m.id] ?: return reason
        // A link reason carries another reason inside it ("A link looks unsafe: <reason>"); translate that too.
        val args = if (m.id == "mail_link_goes") listOf(m.args[0], localize(m.args[1]))
                   else if (m.id == "mail_link_unsafe") listOf(localize(m.args[0]))
                   else m.args
        return T.s(id, *args.toTypedArray())
    }

    fun localizeAll(text: String): String = text.lines().joinToString("\n") { if (it.isBlank()) it else localize(it) }
}
