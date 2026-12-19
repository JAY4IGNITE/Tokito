package com.teamtokito.tokito.sync

import org.json.JSONObject
import java.util.Base64

/** What the laptop agent's QR code carries. */
data class Pairing(val name: String, val hosts: List<String>, val port: Int, val pairId: String, val key: ByteArray) {
    fun toJson(): String = JSONObject()
        .put("v", 1).put("name", name).put("port", port).put("pairId", pairId)
        .put("hosts", org.json.JSONArray(hosts)).put("key", Base64.getEncoder().encodeToString(key)).toString()

    companion object {
        /** Null for anything that isn't a well-formed Tokito agent code, so a stray QR can never pair. */
        fun parse(text: String): Pairing? = runCatching {
            val o = JSONObject(text.trim())
            if (o.optInt("v") != 1) return null
            val key = Base64.getDecoder().decode(o.getString("key"))
            val hostsArr = o.getJSONArray("hosts")
            val hosts = (0 until hostsArr.length()).map { hostsArr.getString(it) }.filter(::isIpv4)
            val port = o.getInt("port")
            val id = o.getString("pairId")
            if (key.size != 32 || port !in 1..65535 || !Regex("[0-9a-f]{12}").matches(id)) return null
            Pairing(o.optString("name", "Laptop").take(40), hosts, port, id, key)
        }.getOrNull()

        /** Looks like a Tokito agent pairing, whether or not it is valid. */
        fun looksLikePairing(text: String) = text.trimStart().startsWith("{") && text.contains("\"pairId\"")

        private fun isIpv4(s: String) = Regex("""(\d{1,3}\.){3}\d{1,3}""").matches(s) && s.split('.').all { it.toInt() in 0..255 }
    }
}
