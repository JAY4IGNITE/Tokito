package com.teamtokito.tokito.security

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T

/** Words a scanner finding ([Reason]) in the user's language. Text that is not a [Reason] is shown as written. */
object ReasonText {
    val texts = mapOf(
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
        val parsed = Reason.parse(reason) ?: return reason
        val res = texts[parsed.id] ?: return reason
        var args = parsed.args
        // A link reason carries the finding about the link inside it: the rest of its details are that finding.
        if (parsed.id == "mail_link_goes") args = listOf(args[0], localize(Reason.innerOf(args.drop(1))))
        if (parsed.id == "mail_link_unsafe") args = listOf(localize(Reason.innerOf(args)))
        return T.s(res, *args.toTypedArray())
    }

    fun localizeAll(text: String): String = text.lines().joinToString("\n") { if (it.isBlank()) it else localize(it) }
}
