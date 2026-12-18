package com.teamtokito.tokito.email

import android.content.Context
import com.teamtokito.tokito.BuildConfig
import com.teamtokito.tokito.security.Vault
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Hardware-backed encrypted persistence for per-account OAuth tokens (Tink AES-256-GCM [Vault]).
 * The OAuth client IDs are not secrets and are not asked of users: they are set once, by whoever
 * builds the app, in local.properties (GOOGLE_OAUTH_CLIENT_ID, MICROSOFT_OAUTH_CLIENT_ID).
 */
object EmailTokenStore {

    private const val REFRESH_BUFFER_SEC = 60L

    fun tokenFileName(accountId: String): String {
        val safe = accountId.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "default" }
        return "email_tok_$safe"
    }

    fun isExpiringSoon(tokens: EmailTokens, nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean =
        tokens.expiresAtEpochSec <= nowEpochSec + REFRESH_BUFFER_SEC

    fun saveTokens(context: Context, accountId: String, tokens: EmailTokens) {
        val json = JSONObject()
            .put("accessToken", tokens.accessToken)
            .put("refreshToken", tokens.refreshToken ?: "")
            .put("expiresAtEpochSec", tokens.expiresAtEpochSec)
            .toString()
        Vault.write(context, tokenFileName(accountId), json.toByteArray(StandardCharsets.UTF_8))
    }

    fun loadTokens(context: Context, accountId: String): EmailTokens? {
        val bytes = runCatching { Vault.read(context, tokenFileName(accountId)) }.getOrNull() ?: return null
        val json = runCatching { JSONObject(String(bytes, StandardCharsets.UTF_8)) }.getOrNull() ?: return null
        val access = json.optString("accessToken").trim()
        if (access.isEmpty()) return null
        val refresh = json.optString("refreshToken").trim().takeIf { it.isNotEmpty() }
        val expires = json.optLong("expiresAtEpochSec", 0L)
        return EmailTokens(access, refresh, expires)
    }

    fun deleteTokens(context: Context, accountId: String) {
        runCatching { Vault.delete(context, tokenFileName(accountId)) }
    }

    fun getClientId(provider: EmailProvider): String = when (provider) {
        EmailProvider.GMAIL -> BuildConfig.GOOGLE_OAUTH_CLIENT_ID.trim()
        EmailProvider.OUTLOOK -> BuildConfig.MICROSOFT_OAUTH_CLIENT_ID.trim()
    }
}
