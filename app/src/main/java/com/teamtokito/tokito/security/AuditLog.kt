package com.teamtokito.tokito.security

import android.content.Context
import com.teamtokito.tokito.sync.SyncCrypto
import org.json.JSONArray
import org.json.JSONObject

/**
 * Who did what, on this phone. Sealed in the Vault, kept out of backups, newest 500 entries.
 * A target (a domain, a person) is stored as a short hash; message text is never written here.
 */
object AuditLog {
    // The "session_" prefix keeps it device-only (see BackupManager.isLocalOnly).
    const val FILE = "session_audit"
    private const val MAX = 500

    data class Entry(val ts: Long, val role: String, val action: String, val outcome: String, val target: String)

    @Synchronized
    fun record(context: Context, action: String, outcome: String, target: String) {
        runCatching {
            val list = readArray(context)
            list.put(entryJson(System.currentTimeMillis(), Rbac.current(context).name, action, outcome, target))
            val trimmed = JSONArray().also { out -> for (i in maxOf(0, list.length() - MAX) until list.length()) out.put(list.get(i)) }
            Vault.write(context, FILE, trimmed.toString().toByteArray())
        }
    }

    /** One log line. The target is stored only as its short hash. */
    internal fun entryJson(ts: Long, role: String, action: String, outcome: String, target: String): JSONObject =
        JSONObject().put("ts", ts).put("role", role).put("action", action).put("outcome", outcome)
            .put("target", if (target.isEmpty()) "" else SyncCrypto.indicator(target))

    /** Newest first. Only an admin may call this; the UI checks [Permission.ViewAuditLog]. */
    @Synchronized
    fun entries(context: Context): List<Entry> {
        val a = readArray(context)
        return (a.length() - 1 downTo 0).map { i ->
            a.getJSONObject(i).let { Entry(it.getLong("ts"), it.getString("role"), it.getString("action"), it.getString("outcome"), it.optString("target")) }
        }
    }

    private fun readArray(context: Context): JSONArray =
        runCatching { JSONArray(String(Vault.read(context, FILE) ?: return JSONArray())) }.getOrDefault(JSONArray())
}
