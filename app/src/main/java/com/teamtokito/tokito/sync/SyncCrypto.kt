package com.teamtokito.tokito.sync

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM envelope shared with the laptop agent: base64(nonce(12) || ciphertext || tag(16)).
 * [aad] is the pairing id, so a message can't be replayed into a different pairing.
 */
object SyncCrypto {
    private val random = SecureRandom()

    fun seal(key: ByteArray, plain: String, aad: String): String {
        val nonce = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad.toByteArray())
        return Base64.getEncoder().encodeToString(nonce + cipher.doFinal(plain.toByteArray()))
    }

    /** Throws if the key, the pairing id or a single bit is wrong. */
    fun open(key: ByteArray, envelope: String, aad: String): String {
        val raw = Base64.getDecoder().decode(envelope)
        require(raw.size > 12 + 16) { "short envelope" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        cipher.updateAAD(aad.toByteArray())
        return String(cipher.doFinal(raw, 12, raw.size - 12))
    }

    /** The only form a domain takes in the audit and threat logs: a short hash, never the text. */
    fun indicator(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}
