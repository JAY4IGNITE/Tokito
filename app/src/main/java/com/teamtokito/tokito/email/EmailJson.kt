package com.teamtokito.tokito.email

/**
 * Pure-Kotlin JSON reader and object writer so REST parsing/serialization behaves
 * identically on both JVM unit tests and Android runtime without org.json stub differences.
 */
internal object EmailJson {

    fun parseObject(raw: String): Map<String, Any?> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val parser = Parser(trimmed)
        return parser.readObject()
    }

    fun quote(s: String): String = buildString(s.length + 2) {
        append('"')
        for (c in s) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }

    fun obj(vararg pairs: Pair<String, Any?>): String = buildString {
        append('{')
        var first = true
        for ((k, v) in pairs) {
            if (!first) append(',')
            first = false
            append(quote(k)).append(':').append(serialize(v))
        }
        append('}')
    }

    fun arr(items: List<Any?>): String = buildString {
        append('[')
        items.forEachIndexed { i, v ->
            if (i > 0) append(',')
            append(serialize(v))
        }
        append(']')
    }

    @Suppress("UNCHECKED_CAST")
    private fun serialize(v: Any?): String = when (v) {
        null -> "null"
        is RawJson -> v.json
        is Boolean -> v.toString()
        is Number -> v.toString()
        is String -> quote(v)
        is List<*> -> arr(v)
        is Map<*, *> -> obj(*(v as Map<String, Any?>).entries.map { it.key to it.value }.toTypedArray())
        else -> quote(v.toString())
    }

    data class RawJson(val json: String)

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.str(key: String): String = (this[key] as? String).orEmpty()

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.bool(key: String): Boolean = (this[key] as? Boolean) ?: false

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.num(key: String): Long = (this[key] as? Number)?.toLong() ?: 0L

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.objVal(key: String): Map<String, Any?> = (this[key] as? Map<String, Any?>) ?: emptyMap()

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.arrVal(key: String): List<Any?> = (this[key] as? List<Any?>) ?: emptyList()

    private class Parser(private val src: String) {
        private var pos = 0

        fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> readNumber()
            }
        }

        fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos >= src.length || src[pos] != '{') return map
            pos++ // '{'
            while (pos < src.length) {
                skipWs()
                if (pos < src.length && src[pos] == '}') { pos++; break }
                val key = readString()
                skipWs()
                if (pos < src.length && src[pos] == ':') pos++
                val value = readValue()
                map[key] = value
                skipWs()
                if (pos < src.length && src[pos] == ',') pos++
            }
            return map
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // '['
            while (pos < src.length) {
                skipWs()
                if (pos < src.length && src[pos] == ']') { pos++; break }
                list += readValue()
                skipWs()
                if (pos < src.length && src[pos] == ',') pos++
            }
            return list
        }

        private fun readString(): String {
            if (pos >= src.length || src[pos] != '"') return ""
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') break
                if (c == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> if (pos + 4 <= src.length) {
                            sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-0123456789.eE+") pos++
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDoubleOrNull() ?: 0L
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
