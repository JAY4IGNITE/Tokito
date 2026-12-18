package com.teamtokito.tokito.documents

/** The kinds of personal document Tokito recognises. */
enum class DocumentKind(val label: String) {
    AADHAAR("Aadhaar card"),
    PAN("PAN card"),
    RATION("Ration card"),
    BIRTH("Birth certificate"),
    BANK_PASSBOOK("Bank passbook"),
    ATM_CARD("ATM / Debit card"),
    OTHER("Document")
}

/** What was read off a document. Every field is optional: the user reviews and edits before saving. */
data class ExtractedFields(
    val kind: DocumentKind = DocumentKind.OTHER,
    val name: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val fatherName: String = "",
    val address: String = "",
    val aadhaarNumber: String = "",
    val panNumber: String = "",
    val rationCardNumber: String = "",
    val bankName: String = "",
    val accountNumber: String = "",
    val ifscCode: String = "",
    val cardNumber: String = "",
    val cardExpiry: String = "",
    /** Things the user should double-check before saving (a repaired number, for instance). */
    val notes: List<String> = emptyList()
) {
    val isEmpty: Boolean
        get() = listOf(name, dateOfBirth, gender, fatherName, address, aadhaarNumber, panNumber, rationCardNumber, accountNumber, cardNumber, cardExpiry).all { it.isBlank() }
}

/**
 * Reads Indian ID documents from OCR text, entirely on the phone.
 *
 * Numbers are validated, not just pattern-matched: an Aadhaar number must pass its Verhoeff
 * checksum (so one misread digit is rejected rather than saved), and the 16-digit Virtual ID
 * printed under it is never mistaken for it. Labels are matched in English; the Hindi / regional
 * text on the same cards is ignored rather than guessed at.
 */
object IdParser {

    private val AADHAAR = Regex("(?<![\\d ])([2-9]\\d{3})\\s?(\\d{4})\\s?(\\d{4})(?!\\s?\\d)")
    private val GROUPED_12 = Regex("(?<![\\d ])[2-9]\\d{3}[ -]\\d{4}[ -]\\d{4}(?![ -]?\\d)")
    private val PAN = Regex("\\b([A-Z]{5}[0-9]{4}[A-Z])\\b")
    private val DATE = Regex("\\b(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.]((?:19|20)\\d{2})\\b")
    private val DOB_LABEL = Regex("(?i)(?:date\\s*of\\s*birth|d\\.?\\s*o\\.?\\s*b\\.?|birth\\s*date|\\bdob\\b)")
    private val NON_DOB_DATE_LINE = Regex("(?i)(?:issue|download|print|valid|expir|enrol|generated|updated|regn|registration)")
    private val YEAR_OF_BIRTH = Regex("(?i)(?:year\\s*of\\s*birth|\\byob\\b)\\s*[:\\-]?\\s*((?:19|20)\\d{2})")
    private val GENDER = Regex("(?i)\\b(male|female|transgender)\\b")
    private val RELATION = Regex("(?i)\\b(?:s/o|d/o|w/o|c/o|son of|daughter of|wife of)\\s*[:,]?\\s*([A-Za-z][A-Za-z .]{2,60}?)(?=,|\\n|$)")
    private val RATION_NO = Regex(
        "(?i)(?:ration\\s*card\\s*(?:no|number)|r\\.?\\s*c\\.?\\s*no|card\\s*no|fsc\\s*ref(?:erence)?\\s*no)\\.?\\s*[:\\-]?\\s*([A-Z0-9][A-Z0-9/\\-]{5,24})"
    )
    private val PINCODE = Regex("\\b[1-9]\\d{5}\\b")
    private val IFSC = Regex("\\b[A-Z]{4}0[A-Z0-9]{6}\\b")
    private val CARD_NUMBER = Regex("\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|6(?:011|5[0-9]{2})[0-9]{12}|\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{4})\\b")
    private val ACCOUNT_NUMBER = Regex("(?i)(?:a/c|acc(?:ount)?)\\s*(?:no|number)?[:.\\-\\s]*([0-9]{9,18})")
    private val EXPIRY = Regex("\\b(0[1-9]|1[0-2])[/\\-]([2-3][0-9])\\b")
    private val NAME_LINE = Regex("^[A-Za-z][A-Za-z .']{1,60}$")

    private val NOT_A_NAME = Regex(
        "(?i)government|republic|bharat|india|income tax|department|permanent account|account number|signature|" +
            "unique identification|authority|uidai|aadhaar|aadhar|virtual|vid|enrol|download|issue|print|date|" +
            "birth|male|female|transgender|address|father|mother|husband|wife|name|card|certificate|ration|" +
            "family|help|www|govt|valid|thru|bank|branch|ifsc|micr|debit|credit|visa|mastercard|rupay|" +
            "platinum|classic|cardholder|s/o|d/o|w/o|c/o|\\bpin\\b|schedule|hackathon|agenda|meeting|" +
            "invoice|receipt|bill|ticket|menu|order|summary|notes|report|starts|day"
    )

    fun parse(rawText: String): ExtractedFields {
        val text = normalise(rawText)
        val kind = detectKind(text)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return when (kind) {
            DocumentKind.AADHAAR -> parseAadhaar(text, lines)
            DocumentKind.PAN -> parsePan(text, lines)
            DocumentKind.RATION -> parseRation(text, lines)
            DocumentKind.BIRTH -> parseBirth(text, lines)
            DocumentKind.BANK_PASSBOOK -> parseBankPassbook(text, lines)
            DocumentKind.ATM_CARD -> parseAtmCard(text, lines)
            DocumentKind.OTHER -> {
                val labeledName = valueAfterLabel(lines, Regex("(?i)^name\\b"))
                val dob = findDate(lines, text)
                val gender = findGender(text)
                val father = RELATION.find(text)?.groupValues?.get(1)?.trim().orEmpty()
                val address = findAddress(text)
                val aadhaar = findAadhaar(text)
                val pan = findPan(text)
                val ration = RATION_NO.find(text)?.groupValues?.get(1)?.uppercase().orEmpty()
                val account = ACCOUNT_NUMBER.find(text)?.groupValues?.get(1).orEmpty()
                val ifsc = IFSC.find(text)?.value.orEmpty()
                val card = CARD_NUMBER.find(text)?.value.orEmpty()
                val hasIdentitySignal = listOf(dob, gender, father, address, aadhaar, pan, ration, account, ifsc, card).any { it.isNotBlank() }
                val inferredName = labeledName ?: if (hasIdentitySignal) lines.firstOrNull { isName(it) }.orEmpty() else ""
                ExtractedFields(
                    kind = DocumentKind.OTHER,
                    name = titleCase(inferredName),
                    dateOfBirth = dob,
                    gender = gender,
                    fatherName = titleCase(father),
                    address = address,
                    aadhaarNumber = aadhaar,
                    panNumber = pan,
                    rationCardNumber = ration,
                    accountNumber = account,
                    ifscCode = ifsc,
                    cardNumber = card
                )
            }
        }
    }

    fun detectKind(rawText: String): DocumentKind {
        val text = normalise(rawText)
        val t = text.lowercase()
        // Documents with a unique heading are decided by it.
        when {
            "permanent account number" in t || "income tax department" in t || (findPan(text).isNotEmpty() && "income tax" in t) || "आयकर विभाग" in t || "स्थायी लेखा संख्या" in t -> return DocumentKind.PAN
            "ration" in t || "civil supplies" in t || "food security" in t -> return DocumentKind.RATION
            "birth certificate" in t || "certificate of birth" in t || "registration of births" in t -> return DocumentKind.BIRTH
        }

        // Aadhaar and bank cards both carry long digit groups (the 16-digit Aadhaar VID looks exactly
        // like a card number), so the number alone decides nothing: each kind collects evidence.
        var aadhaar = 0
        if (listOf("aadhaar", "aadhar", "uidai", "unique identification", "आधार", "mera aadhaar").any { it in t }) aadhaar += 50
        if (findAadhaar(text).isNotEmpty()) aadhaar += 60
        else if (GROUPED_12.containsMatchIn(text)) aadhaar += 25 // a misread digit fails the checksum but the layout is still Aadhaar's
        if (Regex("\\bvid\\b").containsMatchIn(t)) aadhaar += 20
        if ("government of india" in t || "भारत सरकार" in t) aadhaar += 10
        if (GENDER.containsMatchIn(text) && (DOB_LABEL.containsMatchIn(text) || YEAR_OF_BIRTH.containsMatchIn(text))) aadhaar += 15

        var atm = 0
        if (listOf("debit card", "credit card", "atm card").any { it in t }) atm += 50
        if (listOf("valid thru", "valid upto", "good thru", "expires end").any { it in t }) atm += 30
        atm += 25 * listOf("visa", "mastercard", "rupay", "maestro", "amex", "cardholder", "platinum").count { it in t }.coerceAtMost(2)
        val cardLike = CARD_NUMBER.findAll(text).map { it.value.filter(Char::isDigit) }
        if (cardLike.any { luhnValid(it) && !isAfterVid(text, it) }) atm += 30
        if (EXPIRY.containsMatchIn(text)) atm += 10

        var passbook = 0
        if ("passbook" in t) passbook += 60
        if (IFSC.containsMatchIn(text)) passbook += 40
        if ("account no" in t) passbook += 30

        val best = listOf(DocumentKind.AADHAAR to aadhaar, DocumentKind.ATM_CARD to atm, DocumentKind.BANK_PASSBOOK to passbook)
            .maxByOrNull { it.second }!!
        return if (best.second >= 30) best.first else DocumentKind.OTHER
    }

    /** True when [digits] is printed right after the word VID, i.e. it is an Aadhaar Virtual ID, not a card. */
    private fun isAfterVid(text: String, digits: String): Boolean {
        val spaced = Regex(digits.chunked(4).joinToString("[ -]?"))
        val m = spaced.find(text) ?: return false
        return text.substring(maxOf(0, m.range.first - 12), m.range.first).contains("vid", ignoreCase = true)
    }

    private fun luhnValid(digits: String): Boolean {
        if (digits.length !in 13..19) return false
        var sum = 0
        digits.reversed().forEachIndexed { i, c ->
            var d = c - '0'
            if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }
            sum += d
        }
        return sum % 10 == 0
    }

    private fun parseBankPassbook(text: String, lines: List<String>): ExtractedFields {
        val ifsc = IFSC.find(text)?.value.orEmpty()
        val acc = ACCOUNT_NUMBER.find(text)?.groupValues?.get(1).orEmpty()
        val bankName = lines.firstOrNull { it.contains("bank", ignoreCase = true) } ?: "Bank Account"
        val detectedName = lines.firstOrNull { isName(it) }?.let { titleCase(it) }.orEmpty()
        return ExtractedFields(
            kind = DocumentKind.BANK_PASSBOOK,
            bankName = titleCase(bankName),
            accountNumber = acc,
            ifscCode = ifsc,
            name = detectedName
        )
    }

    private fun parseAtmCard(text: String, lines: List<String>): ExtractedFields {
        val card = CARD_NUMBER.find(text)?.value?.replace("-", " ")?.replace("  ", " ").orEmpty()
        val exp = EXPIRY.find(text)?.value ?: DATE.find(text)?.value.orEmpty()
        val bankName = lines.firstOrNull { it.contains("bank", ignoreCase = true) } ?: ""
        val detectedName = lines.firstOrNull { isName(it) }?.let { titleCase(it) }.orEmpty()
        return ExtractedFields(
            kind = DocumentKind.ATM_CARD,
            cardNumber = card,
            cardExpiry = exp,
            bankName = titleCase(bankName),
            name = detectedName
        )
    }

    // ---------------------------------------------------------------- per document

    private fun parseAadhaar(text: String, lines: List<String>): ExtractedFields {
        val dobIndex = lines.indexOfFirst { DOB_LABEL.containsMatchIn(it) || YEAR_OF_BIRTH.containsMatchIn(it) }
            .takeIf { it >= 0 }
            ?: lines.indexOfFirst { DATE.containsMatchIn(it) && !NON_DOB_DATE_LINE.containsMatchIn(it) }

        val name = valueAfterLabel(lines, Regex("(?i)^(?:to|name)\\b"))
            ?: if (dobIndex > 0) {
                (dobIndex - 1 downTo maxOf(0, dobIndex - 4))
                    .map { cleanCandidateName(lines[it]) }
                    .firstOrNull { isName(it) }
                    .orEmpty()
            } else {
                lines.map { cleanCandidateName(it) }.firstOrNull { isName(it) }.orEmpty()
            }

        val aadhaar = readAadhaar(text)
        return ExtractedFields(
            kind = DocumentKind.AADHAAR,
            name = titleCase(name),
            dateOfBirth = findDate(lines, text).ifBlank { YEAR_OF_BIRTH.find(text)?.groupValues?.get(1).orEmpty() },
            gender = findGender(text),
            fatherName = titleCase(RELATION.find(text)?.groupValues?.get(1)?.trim().orEmpty()),
            address = findAddress(text),
            aadhaarNumber = aadhaar.first,
            notes = aadhaar.second
        )
    }

    private fun parsePan(text: String, lines: List<String>): ExtractedFields {
        val name = valueAfterLabel(lines, Regex("(?i)^(?:.*/\\s*)?name\\b(?!.*father)")) ?: run {
            val start = lines.indexOfFirst { it.contains("department", ignoreCase = true) || it.contains("income tax", ignoreCase = true) }
            if (start >= 0) lines.drop(start + 1).map { cleanCandidateName(it) }.firstOrNull { isName(it) } else null
        }
        val father = valueAfterLabel(lines, Regex("(?i)father(?:'?s)?\\s*name|father")) ?: run {
            val nameIdx = lines.indexOfFirst { cleanCandidateName(it).equals(name, ignoreCase = true) }
            if (nameIdx >= 0) lines.drop(nameIdx + 1).map { cleanCandidateName(it) }.firstOrNull { isName(it) } else null
        }
        return ExtractedFields(
            kind = DocumentKind.PAN,
            name = titleCase(name.orEmpty()),
            fatherName = titleCase(father.orEmpty()),
            dateOfBirth = findDate(lines, text),
            panNumber = findPan(text)
        )
    }

    private fun parseRation(text: String, lines: List<String>): ExtractedFields {
        val head = valueAfterLabel(lines, Regex("(?i)head\\s*of\\s*(?:the\\s*)?family|hof\\s*name|card\\s*holder|name\\s*of\\s*(?:the\\s*)?head"))
            ?: valueAfterLabel(lines, Regex("(?i)^name\\b"))
        return ExtractedFields(
            kind = DocumentKind.RATION,
            name = titleCase(head.orEmpty()),
            rationCardNumber = RATION_NO.find(text)?.groupValues?.get(1)?.uppercase().orEmpty(),
            address = findAddress(text)
        )
    }

    private fun parseBirth(text: String, lines: List<String>): ExtractedFields {
        val name = valueAfterLabel(lines, Regex("(?i)^name(?!\\s*of\\s*(?:the\\s*)?(?:father|mother))"))
        val father = valueAfterLabel(lines, Regex("(?i)name\\s*of\\s*(?:the\\s*)?father|father'?s\\s*name"))
        val sex = valueAfterLabel(lines, Regex("(?i)^(?:sex|gender)\\b"))
        return ExtractedFields(
            kind = DocumentKind.BIRTH,
            name = titleCase(name.orEmpty()),
            dateOfBirth = findDate(lines, text),
            gender = sex?.let { findGender(it) }?.takeIf { it.isNotBlank() } ?: findGender(text),
            fatherName = titleCase(father.orEmpty())
        )
    }

    // ---------------------------------------------------------------- helpers

    private fun cleanCandidateName(raw: String): String {
        val stripped = raw
            .replace(Regex("^[^A-Za-z]+"), "")
            .replace(Regex("[^A-Za-z .']+$"), "")
            .trim()
        return if (stripped.contains("/")) stripped.substringAfterLast("/").trim() else stripped
    }

    /** A label either carries its value on the same line ("Name: Ravi") or on the next line. */
    private fun valueAfterLabel(lines: List<String>, label: Regex): String? {
        for ((i, line) in lines.withIndex()) {
            val m = label.find(line) ?: continue
            val rest = line.substring(m.range.last + 1).trim().trimStart(':', '-', '/', ' ').trim()
            val inline = cleanCandidateName(rest).takeIf { it.isNotBlank() && isName(it) }
            if (inline != null) return inline
            val next = lines.getOrNull(i + 1)?.let { cleanCandidateName(it) }
            if (next != null && isName(next)) return next
        }
        return null
    }

    private fun isName(line: String): Boolean {
        val cleaned = cleanCandidateName(line)
        return NAME_LINE.matches(cleaned) && !NOT_A_NAME.containsMatchIn(cleaned) && cleaned.count { it.isLetter() } >= 3
    }

    /** Only a number whose checksum is right. A wrong digit is never saved by this. */
    fun findAadhaar(text: String): String =
        AADHAAR.findAll(text)
            .map { it.groupValues[1] + it.groupValues[2] + it.groupValues[3] }
            .firstOrNull { isValidAadhaar(it) }
            ?.let { formatAadhaar(it) }
            .orEmpty()

    /**
     * The number as read from a scan. When its checksum fails, a digit was misread: the number is still
     * offered (one wrong digit is faster to fix than typing twelve) but flagged, and the strict
     * [findAadhaar] stays what decides whether a number is trusted. A repair by guessing is not safe: of
     * the ~100 one-digit neighbours, about ten also pass the checksum.
     */
    internal fun readAadhaar(text: String): Pair<String, List<String>> {
        findAadhaar(text).takeIf { it.isNotEmpty() }?.let { return it to emptyList() }
        AADHAAR.find(text)?.let { m ->
            val raw = m.groupValues[1] + m.groupValues[2] + m.groupValues[3]
            return formatAadhaar(raw) to listOf("The Aadhaar number didn't pass its checksum, so a digit was probably misread. Check it against the card.")
        }
        return "" to emptyList()
    }

    /** Devanagari and Telugu digits to ASCII, odd spaces to plain ones: OCR of bilingual cards mixes them. */
    internal fun normalise(text: String): String = buildString(text.length) {
        for (ch in text) append(
            when (ch) {
                in '\u0966'..'\u096F' -> '0' + (ch - '\u0966')
                in '\u0C66'..'\u0C6F' -> '0' + (ch - '\u0C66')
                '\u00A0', '\u2007', '\u202F' -> ' '
                else -> ch
            }
        )
    }

    private val AS_LETTER = mapOf('0' to 'O', '1' to 'I', '5' to 'S', '8' to 'B', '2' to 'Z', '6' to 'G')
    private val AS_DIGIT = mapOf('O' to '0', 'I' to '1', 'L' to '1', 'S' to '5', 'B' to '8', 'Z' to '2', 'G' to '6', 'D' to '0')
    private const val PAN_HOLDER_TYPES = "PCHABGJLFT"

    /**
     * A PAN (AAAAA9999A) from OCR text. Letters and digits are the two things OCR swaps (O/0, I/1, S/5, B/8),
     * and a PAN's shape says which each position must be, so each of the ten characters is coerced to its
     * position's kind, then the holder-type letter (4th) is checked. Returns "" when nothing fits.
     */
    internal fun findPan(text: String): String {
        PAN.find(text)?.value?.takeIf { it[3] in PAN_HOLDER_TYPES }?.let { return it }
        val compact = Regex("[A-Za-z0-9]{10}").findAll(text.uppercase().replace(Regex("[ \\-]"), " ").split(Regex("\\s+")).joinToString("\n"))
        for (m in compact) {
            val t = m.value
            val fixed = buildString {
                for ((i, c) in t.withIndex()) append(
                    when {
                        i < 5 || i == 9 -> if (c.isLetter()) c else AS_LETTER[c] ?: return@buildString
                        else -> if (c.isDigit()) c else AS_DIGIT[c] ?: return@buildString
                    }
                )
            }
            if (fixed.length == 10 && PAN.matches(fixed) && fixed[3] in PAN_HOLDER_TYPES) return fixed
        }
        return ""
    }

    private fun parseValidDateMatch(m: MatchResult): String? {
        val (d, mo, y) = m.destructured
        val day = d.toIntOrNull() ?: return null
        val month = mo.toIntOrNull() ?: return null
        val year = y.toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31 || year !in 1900..2035) return null
        val maxDay = when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        if (day > maxDay) return null
        return "%02d/%02d/%04d".format(day, month, year)
    }

    private fun findDate(lines: List<String>, text: String): String {
        // 1. Prefer a date on a line explicitly labeled DOB / Date of Birth (or the line immediately after).
        for ((i, line) in lines.withIndex()) {
            if (!DOB_LABEL.containsMatchIn(line)) continue
            DATE.find(line)?.let(::parseValidDateMatch)?.let { return it }
            lines.getOrNull(i + 1)?.let { next ->
                DATE.find(next)?.let(::parseValidDateMatch)?.let { return it }
            }
        }
        // 2. Otherwise pick the first valid date NOT on an issue/download/print/expiry line.
        for (line in lines) {
            if (NON_DOB_DATE_LINE.containsMatchIn(line)) continue
            DATE.find(line)?.let(::parseValidDateMatch)?.let { return it }
        }
        // 3. Last resort across full text.
        return DATE.findAll(text).mapNotNull(::parseValidDateMatch).firstOrNull().orEmpty()
    }

    private fun findGender(text: String): String =
        GENDER.find(text)?.value?.lowercase()?.replaceFirstChar { it.uppercase() }.orEmpty()

    private fun findAddress(text: String): String {
        val idx = text.indexOf("address", ignoreCase = true)
        if (idx < 0) return ""
        val after = text.substring(idx + "address".length).trimStart(':', ' ', '\n')
        // Up to and including the PIN code, which ends every Indian postal address.
        val pin = PINCODE.find(after)
        val raw = if (pin != null) after.substring(0, pin.range.last + 1) else after.lines().take(4).joinToString(" ")
        return raw.replace(Regex("\\s+"), " ").replace(RELATION, "").trim(' ', ',', '.')
    }

    private fun titleCase(s: String): String =
        s.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { w ->
            if (w.length <= 2 && w.endsWith(".")) w.uppercase() else w.lowercase().replaceFirstChar { it.uppercase() }
        }

    // ---------------------------------------------------------------- Aadhaar numbers

    fun formatAadhaar(digits: String): String {
        val d = digits.filter { it.isDigit() }
        return if (d.length == 12) "${d.substring(0, 4)} ${d.substring(4, 8)} ${d.substring(8)}" else digits
    }

    /** How Aadhaar is shown anywhere it is not being edited: only the last four digits. */
    fun maskAadhaar(number: String): String {
        val d = number.filter { it.isDigit() }
        return if (d.length == 12) "XXXX XXXX ${d.substring(8)}" else number
    }

    /** PAN shown with the middle hidden, e.g. ABXXXXX34F. */
    fun maskPan(pan: String): String =
        if (pan.length == 10) pan.substring(0, 2) + "XXXXX" + pan.substring(7) else pan

    /** Card number shown with first 12 digits hidden, e.g. •••• •••• •••• 1234. */
    fun maskCard(card: String): String {
        val d = card.filter { it.isDigit() }
        return if (d.length >= 4) "•••• •••• •••• ${d.takeLast(4)}" else card
    }

    fun maskAccount(account: String): String {
        val d = account.filter { it.isDigit() }
        return if (d.length >= 4) "•••• •••• ${d.takeLast(4)}" else account
    }

    fun formatDob(input: String): String {
        val digits = input.filter { it.isDigit() }.take(8)
        return when {
            digits.length <= 2 -> digits
            digits.length <= 4 -> "${digits.substring(0, 2)}/${digits.substring(2)}"
            else -> "${digits.substring(0, 2)}/${digits.substring(2, 4)}/${digits.substring(4)}"
        }
    }

    private val D = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5),
        intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6), intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7),
        intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8), intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
        intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2), intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3),
        intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4), intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0)
    )
    private val P = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4),
        intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2), intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7),
        intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0), intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
        intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5), intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8)
    )
    private val INV = intArrayOf(0, 4, 3, 2, 1, 5, 6, 7, 8, 9)

    /** Verhoeff checksum, used by UIDAI for the last digit of every Aadhaar number. */
    fun isValidAadhaar(number: String): Boolean {
        val d = number.filter { it.isDigit() }
        if (d.length != 12 || d[0] < '2') return false
        var c = 0
        d.reversed().forEachIndexed { i, ch -> c = D[c][P[i % 8][ch - '0']] }
        return c == 0
    }

    /** The check digit that makes [first11] a valid Aadhaar number. */
    fun aadhaarCheckDigit(first11: String): Int {
        var c = 0
        (first11.filter { it.isDigit() } ).reversed().forEachIndexed { i, ch -> c = D[c][P[(i + 1) % 8][ch - '0']] }
        return INV[c]
    }
}
