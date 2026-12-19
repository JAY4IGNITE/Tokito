package com.teamtokito.tokito.account

import android.content.Context
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.teamtokito.tokito.BuildConfig
import com.teamtokito.tokito.security.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

data class AuthUser(
    val uid: String,
    val email: String?,
    val isEmailVerified: Boolean,
    /** Google profile picture URL, when the account has one. */
    val photoUrl: String? = null
)

enum class AuthErrorCode {
    WeakPassword,
    UserCollision,
    InvalidUser,
    InvalidCredentials,
    EmailNotConfirmed,
    RateLimited,
    Network,
    Other
}

class AuthException(val code: AuthErrorCode, message: String, val status: Int = 0) : Exception(message)

/** What an email link (password reset, verification) turned out to be. */
sealed interface AuthLink {
    /** Reset link: the user may now choose a new password via [SessionManager.completeRecovery]. */
    data class Recovery(val email: String?) : AuthLink
    data class SignedIn(val user: AuthUser) : AuthLink
    data class Failed(val message: String) : AuthLink
}

/**
 * The user's Supabase Auth session (email/password, Google, reset and verification links) and the
 * bearer tokens [Backend] sends.
 *
 * The session lives in the [Vault] (AES-256-GCM, key in the Android Keystore), never in plain
 * preferences, and the file is device-only: backups skip it. A refresh failure signs the user out
 * only when the server rejects the refresh token; a dropped connection keeps the session.
 */
object SessionManager {
    private const val LEGACY_PREFS = "tokito_supabase_session"

    /** Device-only: the "session_" prefix keeps it out of backups (see BackupManager.isLocalOnly). */
    const val SESSION_FILE = "session_supabase"
    const val MIN_PASSWORD = 8
    const val REDIRECT_URL = "com.teamtokito.tokito://auth"

    private const val CONNECT_MS = 15_000
    private const val READ_MS = 25_000
    private const val REFRESH_MARGIN_S = 60L
    private val refreshMutex = Mutex()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Tokens(val access: String, val refresh: String?, val expiresAt: Long)

    @Volatile private var appContext: Context? = null
    @Volatile private var tokens: Tokens? = null

    /** A reset link's session: held in memory only until the new password is set. */
    @Volatile private var recovery: Tokens? = null

    private fun baseUrl(): String = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    private fun apiKey(): String = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()

    val isConfigured: Boolean
        get() = baseUrl().isNotBlank() && apiKey().isNotBlank()

    @Volatile
    var currentUser: AuthUser? = null
        private set

    val verified: Boolean
        get() = currentUser?.isEmailVerified == true

    val googleEnabled: Boolean
        get() = isConfigured && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    fun initialize(context: Context) {
        val app = context.applicationContext
        appContext = app
        // Older builds kept the session in plain preferences; remove it.
        runCatching { app.deleteSharedPreferences(LEGACY_PREFS) }
        Backend.idTokenProvider = null
        if (!isConfigured) {
            currentUser = null
            return
        }
        val saved = runCatching { Vault.read(app, SESSION_FILE) }.getOrNull()
            ?.let { runCatching { JSONObject(String(it, Charsets.UTF_8)) }.getOrNull() }
        val access = saved?.optString("access").orEmpty()
        val uid = saved?.optString("uid").orEmpty()
        if (saved != null && access.isNotBlank() && uid.isNotBlank()) {
            tokens = Tokens(access, saved.optString("refresh").takeIf { it.isNotBlank() }, saved.optLong("exp"))
            currentUser = AuthUser(
                uid, saved.optString("email").takeIf { it.isNotBlank() }, saved.optBoolean("verified"),
                saved.optString("photo").takeIf { it.isNotBlank() }
            )
        } else {
            runCatching { Vault.delete(app, SESSION_FILE) }
        }
        Backend.idTokenProvider = { if (verified) getAccessToken(forceRefresh = false) else null }
    }

    suspend fun signInWithEmail(email: String, password: String): AuthUser {
        val payload = JSONObject().put("email", email).put("password", password)
        return applySessionResponse(requestJson("/auth/v1/token?grant_type=password", "POST", payload))
    }

    suspend fun signUpWithEmail(email: String, password: String): AuthUser {
        val payload = JSONObject().put("email", email).put("password", password)
        val response = requestJson("/auth/v1/signup?redirect_to=${Uri.encode(REDIRECT_URL)}", "POST", payload)
        return if (response.has("access_token")) {
            applySessionResponse(response)
        } else {
            val user = parseUser(response.optJSONObject("user") ?: response)
            if (user.isEmailVerified) currentUser = user else clearSession()
            user
        }
    }

    /** Sends the reset link. The reply is the same whether or not the account exists. */
    suspend fun sendPasswordResetEmail(email: String) {
        val payload = JSONObject().put("email", email)
        requestJson("/auth/v1/recover?redirect_to=${Uri.encode(REDIRECT_URL)}", "POST", payload)
    }

    suspend fun resendVerificationEmail(email: String) {
        val payload = JSONObject().put("type", "signup").put("email", email)
        requestJson("/auth/v1/resend?redirect_to=${Uri.encode(REDIRECT_URL)}", "POST", payload)
    }

    /**
     * Reads the tokens Supabase puts in the link's fragment (`#access_token=...&type=recovery`).
     * A link without tokens comes back as [AuthLink.Failed].
     */
    suspend fun handleAuthLink(uri: Uri): AuthLink {
        val params = (uri.encodedFragment ?: uri.encodedQuery).orEmpty()
            .split('&').filter { it.contains('=') }
            .associate { Uri.decode(it.substringBefore('=')) to Uri.decode(it.substringAfter('=')) }
        params["error_description"]?.let { return AuthLink.Failed(it.replace('+', ' ')) }
        val access = params["access_token"].orEmpty()
        if (access.isBlank()) return AuthLink.Failed("This link isn't valid. Request a new one.")
        val refresh = params["refresh_token"]?.takeIf { it.isNotBlank() }
        val expiresAt = nowSeconds() + (params["expires_in"]?.toLongOrNull() ?: 3600L)
        return try {
            val user = parseUser(requestJson("/auth/v1/user", "GET", body = null, bearerToken = access))
            if (params["type"] == "recovery") {
                recovery = Tokens(access, refresh, expiresAt)
                AuthLink.Recovery(user.email)
            } else {
                store(Tokens(access, refresh, expiresAt), user)
                AuthLink.SignedIn(user)
            }
        } catch (e: AuthException) {
            AuthLink.Failed(
                if (e.code == AuthErrorCode.Network) "Couldn't reach the server. Open the link again when you're online."
                else "This link has expired. Request a new one."
            )
        }
    }

    /** Sets the new password using the reset link's session, then signs the user in. */
    suspend fun completeRecovery(newPassword: String): AuthUser {
        val t = recovery
            ?: throw AuthException(AuthErrorCode.InvalidCredentials, "This reset link has expired. Request a new one.")
        requestJson("/auth/v1/user", "PUT", JSONObject().put("password", newPassword), bearerToken = t.access)
        val user = parseUser(requestJson("/auth/v1/user", "GET", body = null, bearerToken = t.access))
        recovery = null
        store(t, user)
        return user
    }

    fun cancelRecovery() {
        recovery = null
    }

    suspend fun google(context: Context): AuthUser {
        // Google gets the hash, Supabase gets the original, so a stolen ID token can't be replayed.
        val rawNonce = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val hashed = MessageDigest.getInstance("SHA-256").digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).setNonce(hashed).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(context).getCredential(context, request)
        val idToken = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        val payload = JSONObject()
            .put("provider", "google")
            .put("id_token", idToken)
            .put("nonce", rawNonce)
        return applySessionResponse(requestJson("/auth/v1/token?grant_type=id_token", "POST", payload))
    }

    suspend fun reloadUser(): AuthUser? {
        val token = getAccessToken(forceRefresh = false) ?: return null
        val user = parseUser(requestJson("/auth/v1/user", "GET", body = null, bearerToken = token))
        tokens?.let { store(it, user) }
        return user
    }

    suspend fun getAccessToken(forceRefresh: Boolean = false): String? = refreshMutex.withLock {
        val t = tokens ?: return null
        if (!forceRefresh && t.expiresAt > nowSeconds() + REFRESH_MARGIN_S) return t.access
        val refresh = t.refresh
        if (refresh.isNullOrBlank()) return if (t.expiresAt > nowSeconds()) t.access else null
        return try {
            val refreshed = requestJson(
                "/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token", refresh)
            )
            applySessionResponse(refreshed)
            tokens?.access
        } catch (e: AuthException) {
            if (e.code == AuthErrorCode.Network || e.status !in 400..403) {
                // Offline or server trouble: keep the session, use the token while it still works.
                t.access.takeIf { t.expiresAt > nowSeconds() }
            } else {
                clearSession()
                null
            }
        }
    }

    /** Signs out here at once and revokes the session on the server in the background. */
    fun signOut() {
        val token = tokens?.access
        clearSession()
        if (token != null && isConfigured) {
            ioScope.launch {
                runCatching { requestJson("/auth/v1/logout?scope=local", "POST", body = null, bearerToken = token) }
            }
        }
    }

    private fun nowSeconds() = System.currentTimeMillis() / 1000L

    private fun clearSession() {
        tokens = null
        recovery = null
        currentUser = null
        appContext?.let { runCatching { Vault.delete(it, SESSION_FILE) } }
    }

    private fun store(t: Tokens, user: AuthUser) {
        tokens = t
        currentUser = user
        val ctx = appContext ?: return
        val json = JSONObject()
            .put("access", t.access).put("refresh", t.refresh ?: "").put("exp", t.expiresAt)
            .put("uid", user.uid).put("email", user.email ?: "").put("verified", user.isEmailVerified).put("photo", user.photoUrl ?: "")
        runCatching { Vault.write(ctx, SESSION_FILE, json.toString().toByteArray(Charsets.UTF_8)) }
    }

    private fun applySessionResponse(json: JSONObject): AuthUser {
        val accessToken = json.optString("access_token", "")
        val userObj = json.optJSONObject("user")
            ?: throw AuthException(AuthErrorCode.Other, "Missing user in auth response.")
        if (accessToken.isBlank()) throw AuthException(AuthErrorCode.Other, "Missing access token in auth response.")
        val user = parseUser(userObj)
        val refresh = json.optString("refresh_token", "").takeIf { it.isNotBlank() }
        store(Tokens(accessToken, refresh, nowSeconds() + json.optLong("expires_in", 3600L)), user)
        return user
    }

    private fun parseUser(userObj: JSONObject): AuthUser {
        val uid = userObj.optString("id", "")
        val email = userObj.optString("email", "").takeIf { it.isNotBlank() }
        val confirmedAt = userObj.optString("email_confirmed_at", "").takeIf { it.isNotBlank() && it != "null" }
            ?: userObj.optString("confirmed_at", "").takeIf { it.isNotBlank() && it != "null" }
        val meta = userObj.optJSONObject("user_metadata")
        val photo = (meta?.optString("avatar_url", "").orEmpty().ifBlank { meta?.optString("picture", "").orEmpty() })
            .takeIf { it.startsWith("https://") }
        return AuthUser(uid = uid, email = email, isEmailVerified = confirmedAt != null, photoUrl = photo)
    }

    private suspend fun requestJson(
        path: String,
        method: String,
        body: JSONObject?,
        bearerToken: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            throw AuthException(AuthErrorCode.Other, "Cloud accounts are unavailable in this build.")
        }
        val conn = try {
            (URL(baseUrl() + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_MS
                readTimeout = READ_MS
                setRequestProperty("apikey", apiKey())
                setRequestProperty("Accept", "application/json")
                if (bearerToken != null) setRequestProperty("Authorization", "Bearer $bearerToken")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
        } catch (e: IOException) {
            throw AuthException(AuthErrorCode.Network, e.message ?: "Network error")
        }

        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { if (text.isBlank()) JSONObject() else JSONObject(text) }.getOrDefault(JSONObject())
            if (code !in 200..299) throw mapError(json, code)
            json
        } catch (e: AuthException) {
            throw e
        } catch (e: IOException) {
            throw AuthException(AuthErrorCode.Network, e.message ?: "Network error")
        } finally {
            conn.disconnect()
        }
    }

    private fun mapError(json: JSONObject, statusCode: Int): AuthException {
        val errorCode = json.optString("error_code", json.optString("error", "")).lowercase()
        val msg = json.optString("msg", json.optString("error_description", json.optString("message", "")))
        val lowerMsg = msg.lowercase()
        val mapped = when {
            statusCode == 429 || errorCode.contains("rate_limit") -> AuthErrorCode.RateLimited
            errorCode == "weak_password" || lowerMsg.contains("password should be at least") -> AuthErrorCode.WeakPassword
            errorCode == "user_already_exists" || errorCode == "email_exists" || lowerMsg.contains("already registered") -> AuthErrorCode.UserCollision
            errorCode == "email_not_confirmed" || lowerMsg.contains("email not confirmed") -> AuthErrorCode.EmailNotConfirmed
            errorCode == "user_not_found" || errorCode == "user_banned" -> AuthErrorCode.InvalidUser
            errorCode == "invalid_credentials" || errorCode == "invalid_grant" || lowerMsg.contains("invalid login") -> AuthErrorCode.InvalidCredentials
            statusCode == 0 -> AuthErrorCode.Network
            else -> AuthErrorCode.Other
        }
        return AuthException(mapped, msg.ifBlank { "Authentication failed ($statusCode)." }, statusCode)
    }
}
