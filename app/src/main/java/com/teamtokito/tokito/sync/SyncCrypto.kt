package com.teamtokito.tokito.sync

import com.goterl.lazysodium.LazySodium
import com.goterl.lazysodium.LazySodiumAndroid
import com.goterl.lazysodium.SodiumAndroid
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The same libsodium primitives and wire format as the laptop agent (agent/src/sodium.js):
 * crypto_kx session keys, XChaCha20-Poly1305 for the payload, Ed25519 over the envelope.
 * Envelope: {v:2, sender_id, seq, ts, nonce, ciphertext, sig}.
 */
object SyncCrypto {
    /** How far the phone and laptop clocks may differ before a message counts as stale. Must match the agent's MAX_CLOCK_SKEW_SECONDS. */
    const val MAX_SKEW_MS = 60_000L

    /** Tests put the desktop build of libsodium here; the app uses the Android one. */
    @Volatile var sodium: LazySodium? = null
    private val ls: LazySodium get() = sodium ?: synchronized(this) { sodium ?: LazySodiumAndroid(SodiumAndroid()).also { sodium = it } }

    class Identity(val deviceId: String, val edPk: ByteArray, val edSk: ByteArray, val xPk: ByteArray, val xSk: ByteArray)
    class Keys(val rx: ByteArray, val tx: ByteArray)

    /** Why an envelope was refused: bad-envelope, bad-signature, stale or tampered. */
    class Refused(val reason: String) : SecurityException(reason)

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = Base64.getDecoder().decode(s)

    fun newIdentity(): Identity {
        val edPk = ByteArray(32); val edSk = ByteArray(64); val xPk = ByteArray(32); val xSk = ByteArray(32)
        check(ls.cryptoSignKeypair(edPk, edSk) && ls.cryptoKxKeypair(xPk, xSk)) { "libsodium could not make keys" }
        val id = ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        return Identity(id, edPk, edSk, xPk, xSk)
    }

    fun fingerprint(edPk: ByteArray, xPk: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(edPk + xPk).take(6).joinToString("") { "%02X".format(it) }.chunked(4).joinToString("-")

    /** The phone is the kx client, the laptop the server. */
    fun clientKeys(me: Identity, laptopXpk: ByteArray) = Keys(ByteArray(32), ByteArray(32)).also { check(ls.cryptoKxClientSessionKeys(it.rx, it.tx, me.xPk, me.xSk, laptopXpk)) { "key agreement failed" } }
    /** For tests that play the laptop. */
    fun serverKeys(me: Identity, phoneXpk: ByteArray) = Keys(ByteArray(32), ByteArray(32)).also { check(ls.cryptoKxServerSessionKeys(it.rx, it.tx, me.xPk, me.xSk, phoneXpk)) { "key agreement failed" } }

    private fun signInput(e: JSONObject) = "${e.getInt("v")}|${e.getString("sender_id")}|${e.getLong("seq")}|${e.getLong("ts")}|${e.getString("nonce")}|${e.getString("ciphertext")}".toByteArray()

    fun seal(me: Identity, tx: ByteArray, seq: Long, obj: JSONObject, ts: Long = System.currentTimeMillis()): JSONObject {
        val nonce = ls.randomBytesBuf(24)
        val ad = "2|${me.deviceId}|$seq|$ts".toByteArray()
        val m = obj.toString().toByteArray()
        val c = ByteArray(m.size + 16); val cLen = LongArray(1)
        check(ls.cryptoAeadXChaCha20Poly1305IetfEncrypt(c, cLen, m, m.size.toLong(), ad, ad.size.toLong(), null, nonce, tx)) { "encryption failed" }
        val env = JSONObject().put("v", 2).put("sender_id", me.deviceId).put("seq", seq).put("ts", ts).put("nonce", b64(nonce)).put("ciphertext", b64(c.copyOf(cLen[0].toInt())))
        val sig = ByteArray(64); val input = signInput(env)
        check(ls.cryptoSignDetached(sig, input, input.size.toLong(), me.edSk)) { "signing failed" }
        return env.put("sig", b64(sig))
    }

    /** The decrypted object, or throws [Refused]. Replay (seq) is the caller's check. */
    fun open(env: JSONObject, signerEdPk: ByteArray, rx: ByteArray, now: Long = System.currentTimeMillis(), maxSkewMs: Long = MAX_SKEW_MS): JSONObject {
        val sig: ByteArray; val input: ByteArray
        try {
            if (env.optInt("v") != 2) throw Refused("bad-envelope")
            sig = unb64(env.getString("sig")); input = signInput(env)
        } catch (e: Refused) { throw e } catch (e: Exception) { throw Refused("bad-envelope") }
        if (sig.size != 64 || !ls.cryptoSignVerifyDetached(sig, input, input.size, signerEdPk)) throw Refused("bad-signature")
        if (kotlin.math.abs(now - env.getLong("ts")) > maxSkewMs) throw Refused("stale")
        try {
            val c = unb64(env.getString("ciphertext")); val nonce = unb64(env.getString("nonce"))
            val ad = "2|${env.getString("sender_id")}|${env.getLong("seq")}|${env.getLong("ts")}".toByteArray()
            val m = ByteArray(c.size - 16); val mLen = LongArray(1)
            check(ls.cryptoAeadXChaCha20Poly1305IetfDecrypt(m, mLen, null, c, c.size.toLong(), ad, ad.size.toLong(), nonce, rx))
            return JSONObject(String(m, 0, mLen[0].toInt()))
        } catch (e: Exception) { throw Refused("tampered") }
    }

    /** HMAC-SHA256 hex over the parts joined with '|', keyed by the one-time pairing secret. Shows we hold it without sending it. */
    fun proof(secret: ByteArray, vararg parts: String): String =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret, "HmacSHA256")) }.doFinal(parts.joinToString("|").toByteArray()).joinToString("") { "%02x".format(it) }

    /** The only form a domain takes in the audit and threat logs: a short hash, never the text. */
    fun indicator(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}
