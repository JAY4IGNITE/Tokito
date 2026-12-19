package com.teamtokito.tokito.sync

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
private fun unb64(s: String) = Base64.getDecoder().decode(s)
private fun isIpv4(s: String) = Regex("""(\d{1,3}\.){3}\d{1,3}""").matches(s) && s.split('.').all { it.toInt() in 0..255 }

/** What the laptop agent's QR code carries: its public keys, where to find it, and a one-time secret (valid 120 s, enforced by the laptop). */
class Pairing(val deviceId: String, val name: String, val edPk: ByteArray, val xPk: ByteArray, val hosts: List<String>, val port: Int, val secret: ByteArray) {
    /** The short code both screens show so a person can compare them. */
    val fingerprint get() = SyncCrypto.fingerprint(edPk, xPk)

    companion object {
        /** Null for anything that isn't a well-formed Tokito v2 code, so a stray QR can never pair. */
        fun parse(text: String): Pairing? = runCatching {
            val o = JSONObject(text.trim())
            if (o.optInt("v") != 2) return null
            val id = o.getString("device_id")
            val ed = unb64(o.getString("ed25519_pubkey")); val x = unb64(o.getString("x25519_pubkey")); val secret = unb64(o.getString("secret"))
            val arr = o.getJSONArray("hosts")
            val hosts = (0 until arr.length()).map { arr.getString(it) }.filter(::isIpv4)
            val port = o.getInt("port")
            if (ed.size != 32 || x.size != 32 || secret.size != 32 || port !in 1..65535 || !Regex("[0-9a-f]{16}").matches(id)) return null
            Pairing(id, o.optString("name", "Laptop").take(40), ed, x, hosts, port, secret)
        }.getOrNull()

        /** Looks like a Tokito agent pairing, whether or not it is valid. */
        fun looksLikePairing(text: String) = text.trimStart().startsWith("{") && text.contains("\"device_id\"") && text.contains("\"secret\"")
    }
}

/** The paired laptop, as kept after pairing. The one-time secret is not kept. */
class Peer(val deviceId: String, val name: String, val edPk: ByteArray, val xPk: ByteArray, val hosts: List<String>, val port: Int) {
    val fingerprint get() = SyncCrypto.fingerprint(edPk, xPk)
    fun toJson(): JSONObject = JSONObject().put("device_id", deviceId).put("name", name).put("ed", b64(edPk)).put("x", b64(xPk)).put("hosts", JSONArray(hosts)).put("port", port)

    companion object {
        fun from(p: Pairing) = Peer(p.deviceId, p.name, p.edPk, p.xPk, p.hosts, p.port)
        fun fromJson(o: JSONObject) = Peer(o.getString("device_id"), o.getString("name"), unb64(o.getString("ed")), unb64(o.getString("x")), o.getJSONArray("hosts").let { a -> (0 until a.length()).map { a.getString(it) } }, o.getInt("port"))
    }
}
