package com.teamtokito.tokito.ui.screens

import android.content.Context
import android.util.Patterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamtokito.tokito.account.AuthErrorCode
import com.teamtokito.tokito.account.AuthException
import com.teamtokito.tokito.account.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class AuthMode(val title: String) {
    Login("Sign in"),
    Register("Create account"),
    Reset("Reset password")
}

class AuthViewModel : ViewModel() {
    var mode by mutableStateOf(AuthMode.Login)
        private set
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var passwordVisible by mutableStateOf(false)
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf("")
        private set
    var failed by mutableStateOf(false)
        private set

    fun switchMode(next: AuthMode) {
        if (busy) return
        mode = next
        password = ""
        passwordVisible = false
        notice = ""
        failed = false
    }

    fun reset() {
        if (busy) return
        mode = AuthMode.Login
        password = ""
        passwordVisible = false
        notice = ""
        failed = false
    }

    fun submit(
        context: Context,
        google: Boolean = false,
        onAuthenticated: (Boolean) -> Unit
    ) {
        if (!SessionManager.isConfigured) return
        if (busy) return
        val address = email.trim()
        if (!google && !Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
            failed = true
            notice = "Enter a valid email address."
            return
        }
        val activeMode = mode
        busy = true
        failed = false
        notice = ""
        viewModelScope.launch {
            try {
                if (!google && activeMode == AuthMode.Reset) {
                    SessionManager.sendPasswordResetEmail(address)
                    mode = AuthMode.Login
                    password = ""
                    passwordVisible = false
                    failed = false
                    notice = "If an account exists, check your email for the reset link."
                    return@launch
                }

                val user = when {
                    google -> SessionManager.google(context)
                    activeMode == AuthMode.Register -> SessionManager.signUpWithEmail(address, password)
                    else -> SessionManager.signInWithEmail(address, password)
                }

                if (user.isEmailVerified) {
                    SessionManager.getAccessToken(forceRefresh = true)
                    password = ""
                    onAuthenticated(activeMode == AuthMode.Register)
                } else {
                    if (activeMode != AuthMode.Register) {
                        runCatching { SessionManager.resendVerificationEmail(address) }
                    }
                    SessionManager.signOut()
                    mode = AuthMode.Login
                    password = ""
                    passwordVisible = false
                    failed = false
                    notice = "Open the verification link in your email, then sign in. Sign in again to resend it."
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: GetCredentialCancellationException) {
                failed = false
                notice = "Sign-in cancelled."
            } catch (e: AuthException) {
                when (e.code) {
                    AuthErrorCode.EmailNotConfirmed -> {
                        runCatching { SessionManager.resendVerificationEmail(address) }
                        SessionManager.signOut()
                        mode = AuthMode.Login
                        password = ""
                        passwordVisible = false
                        failed = false
                        notice = "Open the verification link in your email, then sign in. Sign in again to resend it."
                    }
                    AuthErrorCode.WeakPassword -> {
                        failed = true
                        notice = "Choose a stronger password (at least 6 characters)."
                    }
                    AuthErrorCode.UserCollision -> {
                        failed = true
                        notice = "An account already exists with this email. Sign in instead."
                    }
                    AuthErrorCode.InvalidUser -> {
                        failed = true
                        notice = "No account found with this email, or it has been disabled."
                    }
                    AuthErrorCode.InvalidCredentials -> {
                        failed = true
                        notice = "Invalid email or password. Check your details and try again."
                    }
                    AuthErrorCode.Network -> {
                        failed = true
                        notice = "Could not connect. Check your internet connection and try again."
                    }
                    AuthErrorCode.Other -> {
                        failed = true
                        notice = e.message ?: "Could not complete this request. Check your details and connection, then try again."
                    }
                }
            } catch (_: Exception) {
                failed = true
                notice = "Could not complete this request. Check your details and connection, then try again."
            } finally {
                busy = false
            }
        }
    }
}
