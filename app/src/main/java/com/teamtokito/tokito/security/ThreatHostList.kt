package com.teamtokito.tokito.security

import android.content.Context
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.LongBuffer
import java.security.MessageDigest

/**
 * Known phishing hosts, checked on the phone. The list ships inside the app (assets/security/threat-hosts.bin,
 * built by scripts/build-threat-hosts.js from the Phishing.Database "active domains" list): each host is
 * stored as the first 8 bytes of its SHA-256, sorted, so a lookup is a binary search with no network and
 * the file stays small. It is a snapshot: it grows stale between app updates, which is why the local
 * heuristics in [LinkScanner] still judge every link on their own.
 */
object ThreatHostList {

    private const val ASSET = "security/threat-hosts.bin"
    private const val MAGIC = "THL1"

    @Volatile private var hashes: LongBuffer? = null

    val size: Int get() = hashes?.limit() ?: 0

    /** Loads the list once from the app's assets; cheap to call again. */
    @Synchronized
    fun ensureLoaded(context: Context) {
        if (hashes != null) return
        runCatching { context.assets.open(ASSET).use { load(it) } }
    }

    fun load(input: InputStream) {
        val bytes = input.readBytes()
        require(bytes.size >= 8 && String(bytes, 0, 4, Charsets.US_ASCII) == MAGIC) { "Not a threat host list" }
        val count = ByteBuffer.wrap(bytes, 4, 4).int
        require(bytes.size == 8 + count * 8) { "Threat host list is truncated" }
        hashes = ByteBuffer.wrap(bytes, 8, count * 8).asLongBuffer()
    }

    /** The listed host that [host] matches (itself or a parent domain), or null. */
    fun listedAs(host: String): String? {
        val table = hashes ?: return null
        var candidate = host.lowercase().trimEnd('.')
        while (candidate.count { it == '.' } >= 1) {
            if (contains(table, candidate)) return candidate
            candidate = candidate.substringAfter('.')
        }
        return null
    }

    private fun contains(table: LongBuffer, host: String): Boolean {
        val key = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(host.toByteArray(Charsets.UTF_8))).long
        var lo = 0
        var hi = table.limit() - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = java.lang.Long.compareUnsigned(table.get(mid), key)
            if (c == 0) return true
            if (c < 0) lo = mid + 1 else hi = mid - 1
        }
        return false
    }
}
