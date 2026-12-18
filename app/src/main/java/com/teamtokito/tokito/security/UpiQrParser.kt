package com.teamtokito.tokito.security

import java.math.BigDecimal
import java.net.URLDecoder
import java.util.Locale

data class UpiPayment(
    val rawUri: String,
    val vpa: String,
    val payeeName: String,
    val amount: String?,
    val note: String?,
    val currency: String
)

sealed interface UpiParseResult {
    data class Valid(val payment: UpiPayment) : UpiParseResult
    data class Invalid(val reason: String) : UpiParseResult
    data object NotUpi : UpiParseResult
}

/**
 * Strict NPCI UPI QR URI parser and validator (`upi://pay?...`).
 * Detects duplicate `pa` tampering, malformed VPAs, non-INR/excessive amounts, and invalid hosts.
 */
object UpiQrParser {

    private val VPA_REGEX = Regex("^[A-Za-z0-9._-]{2,256}@[A-Za-z0-9.-]{2,64}$")
    private val MAX_UPI_AMOUNT = BigDecimal("100000.00")

    fun parse(rawPayload: String): UpiParseResult {
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("upi://", ignoreCase = true)) {
            return UpiParseResult.NotUpi
        }
        if (trimmed.any { it.code < 32 || it.code == 127 }) {
            return UpiParseResult.Invalid("UPI code contains hidden control characters.")
        }

        val withoutScheme = trimmed.substring(6)
        val authority = withoutScheme.substringBefore('?').substringBefore('/').lowercase(Locale.ROOT)
        if (authority == "collect") {
            return UpiParseResult.Invalid("This is a request that takes money from you, not a payment to a shop. Real shop QR codes never need this.")
        }
        if (authority != "pay") {
            return UpiParseResult.Invalid("Unsupported UPI action '$authority'.")
        }

        val query = trimmed.substringAfter('?', "")
        if (query.isBlank()) {
            return UpiParseResult.Invalid("Missing UPI payment details.")
        }

        val params = mutableMapOf<String, String>()
        val seenKeys = mutableSetOf<String>()
        for (pair in query.split('&')) {
            if (pair.isBlank()) continue
            val kv = pair.split('=', limit = 2)
            if (kv.size != 2) continue
            val key = kv[0].trim().lowercase(Locale.ROOT)
            val value = decode(kv[1]).trim()
            if (!seenKeys.add(key) && key in setOf("pa", "am", "cu")) {
                return UpiParseResult.Invalid("Duplicate '$key' parameter detected in UPI QR.")
            }
            params[key] = value
        }

        val vpa = params["pa"].orEmpty()
        if (vpa.isBlank() || !VPA_REGEX.matches(vpa) || vpa.endsWith('.') || vpa.contains("..")) {
            return UpiParseResult.Invalid("Payee UPI ID '${vpa.ifBlank { "(missing)" }}' is not valid.")
        }

        val currency = params["cu"]?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: "INR"
        if (currency != "INR") {
            return UpiParseResult.Invalid("Unsupported UPI currency '$currency' (expected INR).")
        }

        val rawAmount = params["am"]?.takeIf { it.isNotBlank() }
        val normalizedAmount = if (rawAmount != null) {
            val dec = rawAmount.toBigDecimalOrNull()
                ?: return UpiParseResult.Invalid("Invalid UPI payment amount '$rawAmount'.")
            if (dec <= BigDecimal.ZERO || dec > MAX_UPI_AMOUNT) {
                return UpiParseResult.Invalid("UPI amount '$rawAmount' is outside allowed limits.")
            }
            if (dec.scale() > 2) {
                return UpiParseResult.Invalid("UPI amount '$rawAmount' has too many decimal places.")
            }
            dec.toPlainString()
        } else {
            null
        }

        // Prevent URI smuggling inside merchant fields
        val note = params["tn"]?.takeIf { it.isNotBlank() }
        val payeeName = params["pn"]?.takeIf { it.isNotBlank() } ?: vpa
        if (listOfNotNull(payeeName, note).any { it.contains("://") && LinkScanner.scan(it).level == LinkScanner.RiskLevel.DANGER }) {
            return UpiParseResult.Invalid("Suspicious embedded link inside UPI payment fields.")
        }

        return UpiParseResult.Valid(
            UpiPayment(
                rawUri = trimmed,
                vpa = vpa,
                payeeName = payeeName,
                amount = normalizedAmount,
                note = note,
                currency = currency
            )
        )
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
