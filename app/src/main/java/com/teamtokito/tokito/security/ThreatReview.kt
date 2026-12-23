package com.teamtokito.tokito.security

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * What Tokito flagged, for the false-positive review screen, and the senders the user has chosen to trust.
 * Holds the sender's name and a hashed indicator, never the message. Sealed in the Vault, kept out of backups.
 */
object ThreatReview {
    private const val FILE = "session_review"

    data class Flag(val ts: Long, val senderKey: String, val sender: String, val kind: String, val indicator: String, val score: Int)

    fun senderKey(packageName: String, title: String) = packageName + "|" + title.trim().lowercase()

    @Synchronized private fun read(context: Context): JSONObject =
        runCatching { JSONObject(String(Vault.read(context, FILE) ?: return JSONObject())) }.getOrDefault(JSONObject())

    @Synchronized private fun write(context: Context, o: JSONObject) = Vault.write(context, FILE, o.toString().toByteArray())

    internal fun contains(o: JSONObject, list: String, key: String): Boolean =
        o.optJSONArray(list)?.let { a -> (0 until a.length()).any { a.getString(it) == key } } ?: false

    /** The review state after the user trusts [senderKey]: it joins "trusted" and its pending flags go. */
    internal fun withTrust(o: JSONObject, senderKey: String): JSONObject {
        val trusted = (o.optJSONArray("trusted")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()).toMutableSet().apply { add(senderKey) }
        val flags = o.optJSONArray("flags") ?: JSONArray()
        val kept = JSONArray().also { out -> for (i in 0 until flags.length()) if (flags.getJSONObject(i).getString("key") != senderKey) out.put(flags.get(i)) }
        return o.put("trusted", JSONArray(trusted.toList())).put("flags", kept)
    }

    /** The review state after the user blocks [senderKey]; a blocked sender can no longer be trusted by mistake. */
    internal fun withBlock(o: JSONObject, senderKey: String): JSONObject {
        val blocked = (o.optJSONArray("blocked")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()).toMutableSet().apply { add(senderKey) }
        val trusted = (o.optJSONArray("trusted")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()).filter { it != senderKey }
        return o.put("blocked", JSONArray(blocked.toList())).put("trusted", JSONArray(trusted))
    }

    fun isTrusted(context: Context, senderKey: String): Boolean = contains(read(context), "trusted", senderKey)
    fun isBlocked(context: Context, senderKey: String): Boolean = contains(read(context), "blocked", senderKey)

    @Synchronized fun blockSender(context: Context, senderKey: String) {
        write(context, withBlock(read(context), senderKey))
        AuditLog.record(context, "sender.block", "ok", senderKey)
    }

    @Synchronized fun flag(context: Context, flag: Flag) {
        val o = read(context)
        val list = o.optJSONArray("flags") ?: JSONArray()
        val trimmed = JSONArray().also { out -> for (i in maxOf(0, list.length() - 99) until list.length()) out.put(list.get(i)) }
        trimmed.put(JSONObject().put("ts", flag.ts).put("key", flag.senderKey).put("sender", flag.sender).put("kind", flag.kind).put("ind", flag.indicator).put("score", flag.score))
        write(context, o.put("flags", trimmed))
    }

    fun flags(context: Context): List<Flag> = read(context).optJSONArray("flags")?.let { a ->
        (a.length() - 1 downTo 0).map { a.getJSONObject(it).let { f -> Flag(f.getLong("ts"), f.getString("key"), f.getString("sender"), f.getString("kind"), f.getString("ind"), f.getInt("score")) } }
    } ?: emptyList()

    fun trusted(context: Context): List<String> = read(context).optJSONArray("trusted")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()

    /** The user says this sender is fine: stop flagging it and drop its pending flags. */
    @Synchronized fun trust(context: Context, senderKey: String) {
        write(context, withTrust(read(context), senderKey))
        AuditLog.record(context, "sender.trust", "ok", senderKey)
    }

    @Synchronized fun untrust(context: Context, senderKey: String) {
        val o = read(context)
        write(context, o.put("trusted", JSONArray(trusted(context).filter { it != senderKey })))
        AuditLog.record(context, "sender.untrust", "ok", senderKey)
    }
}
