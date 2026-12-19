package com.teamtokito.tokito.security

/**
 * What a scanner found, as an id plus details. Scanners say what they saw; [ReasonText] words it in the user's
 * language. Stored as one string so it fits the existing reason lists and the email cache.
 */
object Reason {
    private const val SEP = '\u001f'

    class Parsed(val id: String, val args: List<String>)

    /** The reason a nested [of] call carried inside its details: its id and details follow its own leading separator. */
    fun innerOf(details: List<String>): String = of(details[1], *details.drop(2).toTypedArray())

    fun of(id: String, vararg args: String): String = listOf(id, *args).joinToString(SEP.toString(), prefix = SEP.toString())

    /** Null for text that was not written by [of], such as an English reason cached before this format. */
    fun parse(reason: String): Parsed? {
        if (!reason.startsWith(SEP)) return null
        val parts = reason.drop(1).split(SEP)
        return Parsed(parts[0], parts.drop(1))
    }

    fun idOf(reason: String): String? = parse(reason)?.id
}
