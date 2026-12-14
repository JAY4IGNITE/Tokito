package com.teamtokito.tokito.email

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.teamtokito.tokito.email.EmailJson.num
import com.teamtokito.tokito.email.EmailJson.str
import com.teamtokito.tokito.security.AppLock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Direct-from-device OAuth2 Authorization Code + PKCE coordinator for Gmail and Microsoft Outlook.
 * Uses the system browser / Custom Tabs and stores tokens only in Tink AES-256-GCM [Vault].
 */
object EmailOAuthManager {

    const val REDIRECT_URI = "com.teamtokito.tokito://oauth2redirect"
    const val GMAIL_REDIRECT_URI = "com.teamtokito.tokito:/oauth2redirect"

    fun redirectUriFor(provider: EmailProvider): String =
        if (provider == EmailProvider.GMAIL) GMAIL_REDIRECT_URI else REDIRECT_URI
    private const val PREFS = "tokito_email_oauth_pending"
    private const val GMAIL_AUTH = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val GMAIL_TOKEN = "https://oauth2.googleapis.com/token"
    private const val OUTLOOK_AUTH = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
    private const val OUTLOOK_TOKEN = "https://login.microsoftonline.com/common/oauth2/v2.0/token"

    private const val GMAIL_SCOPE = "https://www.googleapis.com/auth/gmail.modify openid email profile"
    private const val OUTLOOK_SCOPE = "offline_access User.Read Mail.ReadWrite Mail.Send"

    @Volatile
    private var pendingCallback: CompletableDeferred<Result<String>>? = null
    private val refreshMutex = Mutex()

    fun randomUrlSafeToken(byteLen: Int = 32): String {
        val bytes = ByteArray(byteLen)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun pkceChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthUrl(
        provider: EmailProvider,
        clientId: String,
        state: String,
        challenge: String
    ): String {
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val base = if (provider == EmailProvider.GMAIL) GMAIL_AUTH else OUTLOOK_AUTH
        val scope = if (provider == EmailProvider.GMAIL) GMAIL_SCOPE else OUTLOOK_SCOPE
        val extra = if (provider == EmailProvider.GMAIL) "&access_type=offline&prompt=consent" else "&prompt=select_account"
        val redirect = redirectUriFor(provider)
        return "$base?client_id=${enc(clientId)}" +
            "&response_type=code" +
            "&redirect_uri=${enc(redirect)}" +
            "&scope=${enc(scope)}" +
            "&state=${enc(state)}" +
            "&code_challenge=${enc(challenge)}" +
            "&code_challenge_method=S256" +
            extra
    }

    suspend fun startConnect(context: Context, provider: EmailProvider): Result<String> {
        val clientId = EmailTokenStore.getClientId(context, provider)
        if (clientId.isBlank()) {
            return Result.failure(
                IllegalStateException("Missing ${provider.label} OAuth Client ID. Tap Configure OAuth IDs or add it in local.properties.")
            )
        }

        val verifier = randomUrlSafeToken(48)
        val state = randomUrlSafeToken(24)
        val challenge = pkceChallenge(verifier)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("provider", provider.name)
            .putString("verifier", verifier)
            .putString("state", state)
            .putString("clientId", clientId)
            .apply()

        val deferred = CompletableDeferred<Result<String>>()
        pendingCallback = deferred

        val url = buildAuthUrl(provider, clientId, state, challenge)
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("android.support.customtabs.extra.SESSION", null as Bundle?)
        }
        AppLock.beginExternalTask()
        return runCatching {
            context.startActivity(browserIntent)
            deferred.await()
        }.getOrElse { err ->
            AppLock.endExternalTask()
            pendingCallback = null
            Result.failure(err)
        }
    }

    suspend fun handleRedirectUri(context: Context, uri: Uri) {
        AppLock.endExternalTask()
        val deferred = pendingCallback
        pendingCallback = null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val expectedState = prefs.getString("state", null)
        val verifier = prefs.getString("verifier", null)
        val clientId = prefs.getString("clientId", null)
        val providerName = prefs.getString("provider", null)
        prefs.edit().clear().apply()

        val outcome: Result<String> = runCatching {
            val error = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
            if (!error.isNullOrBlank()) error("Sign-in cancelled or denied: $error")

            val gotState = uri.getQueryParameter("state")
            require(!expectedState.isNullOrBlank() && gotState == expectedState) {
                "OAuth state verification failed."
            }
            val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
                ?: error("Authorization code missing in redirect.")
            val provider = EmailProvider.valueOf(requireNotNull(providerName))
            val tokens = exchangeCode(provider, requireNotNull(clientId), requireNotNull(verifier), code)
            EmailRepository.completeAccountConnection(context, provider, tokens).getOrThrow()
        }
        deferred?.complete(outcome)
    }

    suspend fun ensureFreshAccessToken(context: Context, accountId: String, provider: EmailProvider): String? {
        val current = EmailTokenStore.loadTokens(context, accountId) ?: return null
        if (!EmailTokenStore.isExpiringSoon(current)) return current.accessToken
        val refresh = current.refreshToken ?: return current.accessToken
        return refreshMutex.withLock {
            val recheck = EmailTokenStore.loadTokens(context, accountId) ?: return@withLock null
            if (!EmailTokenStore.isExpiringSoon(recheck)) return@withLock recheck.accessToken
            val clientId = EmailTokenStore.getClientId(context, provider)
            if (clientId.isBlank()) return@withLock recheck.accessToken
            val refreshed = runCatching { refreshTokens(provider, clientId, refresh) }.getOrNull()
                ?: return@withLock null
            EmailTokenStore.saveTokens(context, accountId, refreshed)
            refreshed.accessToken
        }
    }

    private suspend fun exchangeCode(
        provider: EmailProvider,
        clientId: String,
        verifier: String,
        code: String
    ): EmailTokens {
        val tokenEndpoint = if (provider == EmailProvider.GMAIL) GMAIL_TOKEN else OUTLOOK_TOKEN
        val params = buildMap {
            put("client_id", clientId)
            put("grant_type", "authorization_code")
            put("code", code)
            put("redirect_uri", redirectUriFor(provider))
            put("code_verifier", verifier)
            if (provider == EmailProvider.OUTLOOK) put("scope", OUTLOOK_SCOPE)
        }
        return postFormForTokens(tokenEndpoint, params, existingRefresh = null)
    }

    private suspend fun refreshTokens(
        provider: EmailProvider,
        clientId: String,
        refreshToken: String
    ): EmailTokens {
        val tokenEndpoint = if (provider == EmailProvider.GMAIL) GMAIL_TOKEN else OUTLOOK_TOKEN
        val params = buildMap {
            put("client_id", clientId)
            put("grant_type", "refresh_token")
            put("refresh_token", refreshToken)
            if (provider == EmailProvider.OUTLOOK) put("scope", OUTLOOK_SCOPE)
        }
        return postFormForTokens(tokenEndpoint, params, existingRefresh = refreshToken)
    }

    private suspend fun postFormForTokens(
        endpoint: String,
        params: Map<String, String>,
        existingRefresh: String?
    ): EmailTokens = withContext(Dispatchers.IO) {
        val form = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(form.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw EmailApiException("OAuth token exchange failed ($code).", code)
            }
            val parsed = EmailJson.parseObject(body)
            val access = parsed.str("access_token").ifBlank {
                throw EmailApiException("Token response did not contain an access token.")
            }
            val refresh = parsed.str("refresh_token").ifBlank { existingRefresh.orEmpty() }.takeIf { it.isNotBlank() }
            val expiresIn = parsed.num("expires_in").takeIf { it > 0 } ?: 3600L
            EmailTokens(
                accessToken = access,
                refreshToken = refresh,
                expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
            )
        } finally {
            conn.disconnect()
        }
    }
}
