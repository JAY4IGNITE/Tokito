package com.teamtokito.tokito.account

import android.content.Context
import android.content.SharedPreferences
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.teamtokito.tokito.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AuthUser(
    val uid: String,
    val email: String?,
    val isEmailVerified: Boolean
)

enum class AuthErrorCode {
    WeakPassword,
    UserCollision,
    InvalidUser,
    InvalidCredentials,
    EmailNotConfirmed,
    Network,
    Other
}

class AuthException(val code: AuthErrorCode, message: String) : Exception(message)

/**
 * Manages the user's Supabase Auth session (email/password + Google Credential Manager)
 * and supplies verified bearer tokens to [Backend].
 */
object SessionManager {
    private const val PREFS = "tokito_supabase_session"
    private const val KEY_ACCESS_TOKEN = "access_token"
    private const val KEY_REFRESH_TOKEN = "refresh_token"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_UID = "uid"
    private const val KEY_EMAIL = "email"
    private const val KEY_VERIFIED = "verified"

    private const val CONNECT_MS = 15_000
    private const val READ_MS = 25_000
    private val refreshMutex = Mutex()

    private var prefs: SharedPreferences? = null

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
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        if (!isConfigured) {
            currentUser = null
            Backend.idTokenProvider = null
            return
        }
        val uid = p.getString(KEY_UID, null)
        val accessToken = p.getString(KEY_ACCESS_TOKEN, null)
        if (!uid.isNullOrBlank() && !accessToken.isNullOrBlank()) {
            currentUser = AuthUser(
                uid = uid,
                email = p.getString(KEY_EMAIL, null),
                isEmailVerified = p.getBoolean(KEY_VERIFIED, false)
            )
        }
        Backend.idTokenProvider = {
            if (verified) getAccessToken(forceRefresh = false) else null
        }
    }

    suspend fun signInWithEmail(email: String, password: String): AuthUser {
        val payload = JSONObject()
            .put("email", email)
            .put("password", password)
        val response = requestJson("/auth/v1/token?grant_type=password", "POST", payload)
        return applySessionResponse(response)
    }

    suspend fun signUpWithEmail(email: String, password: String): AuthUser {
        val payload = JSONObject()
            .put("email", email)
            .put("password", password)
        val response = requestJson("/auth/v1/signup", "POST", payload)
        return if (response.has("access_token")) {
            applySessionResponse(response)
        } else {
            val userObj = response.optJSONObject("user") ?: response
            val user = parseUser(userObj)
            if (!user.isEmailVerified) {
                clearSession()
            } else {
                currentUser = user
            }
            user
        }
    }

    suspend fun sendPasswordResetEmail(email: String) {
        val payload = JSONObject().put("email", email)
        requestJson("/auth/v1/recover", "POST", payload)
    }

    suspend fun resendVerificationEmail(email: String) {
        val payload = JSONObject()
            .put("type", "signup")
            .put("email", email)
        requestJson("/auth/v1/resend", "POST", payload)
    }

    suspend fun google(context: Context): AuthUser {
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(context).getCredential(context, request)
        val idToken = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        val payload = JSONObject()
            .put("provider", "google")
            .put("id_token", idToken)
        val response = requestJson("/auth/v1/token?grant_type=id_token", "POST", payload)
        return applySessionResponse(response)
    }

    suspend fun reloadUser(): AuthUser? {
        val token = getAccessToken(forceRefresh = false) ?: return null
        val userObj = requestJson("/auth/v1/user", "GET", body = null, bearerToken = token)
        val user = parseUser(userObj)
        currentUser = user
        prefs?.edit()
            ?.putString(KEY_UID, user.uid)
            ?.putString(KEY_EMAIL, user.email)
            ?.putBoolean(KEY_VERIFIED, user.isEmailVerified)
            ?.apply()
        return user
    }

    suspend fun getAccessToken(forceRefresh: Boolean = false): String? = refreshMutex.withLock {
        val p = prefs ?: return null
        val access = p.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val refresh = p.getString(KEY_REFRESH_TOKEN, null)
        val expiresAt = p.getLong(KEY_EXPIRES_AT, 0L)
        val nowSeconds = System.currentTimeMillis() / 1000L
        if (!forceRefresh && expiresAt > nowSeconds + 30L) {
            return access
        }
        if (refresh.isNullOrBlank()) {
            return if (forceRefresh) null else access
        }
        return try {
            val payload = JSONObject().put("refresh_token", refresh)
            val refreshed = requestJson("/auth/v1/token?grant_type=refresh_token", "POST", payload)
            applySessionResponse(refreshed)
            prefs?.getString(KEY_ACCESS_TOKEN, null)
        } catch (_: AuthException) {
            clearSession()
            null
        }
    }

    fun signOut() {
        clearSession()
    }

    private fun clearSession() {
        currentUser = null
        prefs?.edit()?.clear()?.apply()
    }

    private fun applySessionResponse(json: JSONObject): AuthUser {
        val accessToken = json.optString("access_token", "")
        val refreshToken = json.optString("refresh_token", "")
        val expiresIn = json.optLong("expires_in", 3600L)
        val expiresAt = (System.currentTimeMillis() / 1000L) + expiresIn
        val userObj = json.optJSONObject("user")
            ?: throw AuthException(AuthErrorCode.Other, "Missing user in auth response.")
        val user = parseUser(userObj)
        if (accessToken.isBlank()) {
            throw AuthException(AuthErrorCode.Other, "Missing access token in auth response.")
        }
        currentUser = user
        prefs?.edit()
            ?.putString(KEY_ACCESS_TOKEN, accessToken)
            ?.putString(KEY_REFRESH_TOKEN, refreshToken)
            ?.putLong(KEY_EXPIRES_AT, expiresAt)
            ?.putString(KEY_UID, user.uid)
            ?.putString(KEY_EMAIL, user.email)
            ?.putBoolean(KEY_VERIFIED, user.isEmailVerified)
            ?.apply()
        return user
    }

    private fun parseUser(userObj: JSONObject): AuthUser {
        val uid = userObj.optString("id", "")
        val email = userObj.optString("email", "").takeIf { it.isNotBlank() }
        val confirmedAt = userObj.optString("email_confirmed_at", "").takeIf { it.isNotBlank() && it != "null" }
            ?: userObj.optString("confirmed_at", "").takeIf { it.isNotBlank() && it != "null" }
        return AuthUser(uid = uid, email = email, isEmailVerified = confirmedAt != null)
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
                if (bearerToken != null) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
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
            if (code !in 200..299) {
                throw mapError(json, code)
            }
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
            errorCode == "weak_password" || lowerMsg.contains("password should be at least") -> AuthErrorCode.WeakPassword
            errorCode == "user_already_exists" || errorCode == "email_exists" || lowerMsg.contains("already registered") -> AuthErrorCode.UserCollision
            errorCode == "email_not_confirmed" || lowerMsg.contains("email not confirmed") -> AuthErrorCode.EmailNotConfirmed
            errorCode == "user_not_found" || errorCode == "user_banned" -> AuthErrorCode.InvalidUser
            errorCode == "invalid_credentials" || errorCode == "invalid_grant" || lowerMsg.contains("invalid login") -> AuthErrorCode.InvalidCredentials
            statusCode == 0 -> AuthErrorCode.Network
            else -> AuthErrorCode.Other
        }
        return AuthException(mapped, msg.ifBlank { "Authentication failed ($statusCode)." })
    }
}
