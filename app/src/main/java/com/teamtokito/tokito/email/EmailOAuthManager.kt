package com.teamtokito.tokito.email

import android.content.Context
import android.content.Intent
import android.net.Uri

import com.teamtokito.tokito.email.EmailJson.num
import com.teamtokito.tokito.email.EmailJson.str
import com.teamtokito.tokito.security.AppLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

    /** How long the browser sign-in may stay open before it is treated as abandoned. */
    private const val SIGN_IN_TIMEOUT_MS = 5 * 60_000L

    // Outlives any screen: a rotation or a back-press while the code is being exchanged must not
    // lose the sign-in, so the exchange never runs in an activity's scope.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** True when this build ships a client ID for [provider]. The app owner sets it; users never see it. */
    fun isConfigured(provider: EmailProvider): Boolean = EmailTokenStore.getClientId(provider).isNotBlank()

    suspend fun startConnect(context: Context, provider: EmailProvider): Result<String> {
        val clientId = EmailTokenStore.getClientId(provider)
        if (clientId.isBlank()) {
            return Result.failure(IllegalStateException("${provider.label} sign-in isn't available in this build."))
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
        pendingCallback?.complete(Result.failure(CancellationException("Replaced by a newer sign-in")))
        pendingCallback = deferred

        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(buildAuthUrl(provider, clientId, state, challenge))).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // The browser is another app, so leaving for it must not relock Tokito; the lock is
        // handed back below on every way out, including an abandoned sign-in.
        AppLock.beginExternalTask()
        return try {
            context.startActivity(browserIntent)
            withTimeoutOrNull(SIGN_IN_TIMEOUT_MS) { deferred.await() }
                ?: Result.failure(IllegalStateException("Sign-in timed out. Try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            AppLock.endExternalTask()
            // Only if still ours: a newer sign-in may already own the pending state.
            if (pendingCallback === deferred) {
                pendingCallback = null
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            }
        }
    }

    /** The user closed the browser without finishing; frees the waiting screen at once. */
    fun cancelPending() {
        pendingCallback?.complete(Result.failure(IllegalStateException("Sign-in cancelled.")))
    }

    /** Called by the redirect activity; returns at once, the exchange continues in [scope]. */
    fun onRedirect(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        scope.launch { handleRedirectUri(appContext, uri) }
    }

    suspend fun handleRedirectUri(context: Context, uri: Uri) {
        val deferred = pendingCallback
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val expectedState = prefs.getString("state", null)
        val verifier = prefs.getString("verifier", null)
        val clientId = prefs.getString("clientId", null)
        val providerName = prefs.getString("provider", null)
        // One use only: a replayed redirect finds nothing to match.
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
        if (outcome.isSuccess) runCatching { EmailSyncWorker.refresh(context) }
        deferred?.complete(outcome)
    }

    suspend fun ensureFreshAccessToken(context: Context, accountId: String, provider: EmailProvider): String? {
        val current = EmailTokenStore.loadTokens(context, accountId) ?: return null
        if (!EmailTokenStore.isExpiringSoon(current)) return current.accessToken
        val refresh = current.refreshToken ?: return current.accessToken
        return refreshMutex.withLock {
            val recheck = EmailTokenStore.loadTokens(context, accountId) ?: return@withLock null
            if (!EmailTokenStore.isExpiringSoon(recheck)) return@withLock recheck.accessToken
            val clientId = EmailTokenStore.getClientId(provider)
            if (clientId.isBlank()) return@withLock recheck.accessToken
            val refreshed = try {
                refreshTokens(provider, clientId, refresh)
            } catch (e: EmailApiException) {
                // 400/401: the user revoked access or the grant expired, so they must sign in again.
                if (e.httpCode == 400 || e.httpCode == 401) return@withLock null
                return@withLock recheck.accessToken
            } catch (e: java.io.IOException) {
                // Offline: try the old token; the call itself then reports the network error.
                return@withLock recheck.accessToken
            }
            EmailTokenStore.saveTokens(context, accountId, refreshed)
            refreshed.accessToken
        }
    }

    /** Tells Google to drop this app's access. Best effort: Microsoft offers no revoke call for phone apps. */
    suspend fun revoke(context: Context, accountId: String, provider: EmailProvider) {
        if (provider != EmailProvider.GMAIL) return
        val t = EmailTokenStore.loadTokens(context, accountId) ?: return
        val token = t.refreshToken ?: t.accessToken
        runCatching {
            postFormForTokens("https://oauth2.googleapis.com/revoke", mapOf("token" to token), null)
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
