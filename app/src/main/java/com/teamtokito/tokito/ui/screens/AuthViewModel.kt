package com.teamtokito.tokito.ui.screens

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.compose.runtime.mutableStateOf
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamtokito.tokito.account.AuthErrorCode
import com.teamtokito.tokito.account.AuthException
import com.teamtokito.tokito.account.AuthLink
import com.teamtokito.tokito.account.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

enum class AuthMode(@androidx.annotation.StringRes val titleRes: Int) {
    Login(com.teamtokito.tokito.R.string.auth_signin),
    Register(com.teamtokito.tokito.R.string.auth_create_account),
    Reset(com.teamtokito.tokito.R.string.auth_reset_pw),
    NewPassword(com.teamtokito.tokito.R.string.auth_newpw);

    val title: String get() = com.teamtokito.tokito.ui.T.s(titleRes)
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

    /** The reset link went out; the screen shows a confirmation instead of the form. */
    var resetSent by mutableStateOf(false)
        private set

    /** Seconds left before another sign-in attempt is allowed (after repeated failures). */
    var lockSeconds by mutableStateOf(0)
        private set

    private var failedAttempts = 0

    val passwordProblem: String?
        get() = when {
            password.length < SessionManager.MIN_PASSWORD -> "Use at least ${SessionManager.MIN_PASSWORD} characters."
            password.all { it.isDigit() } -> "Add a letter or symbol."
            else -> null
        }

    fun switchMode(next: AuthMode) {
        if (busy) return
        if (mode == AuthMode.NewPassword) SessionManager.cancelRecovery()
        mode = next
        password = ""
        passwordVisible = false
        notice = ""
        failed = false
        resetSent = false
    }

    fun reset() {
        switchMode(AuthMode.Login)
    }

    /** An emailed link opened the app. [done] runs once it has been dealt with. */
    fun handleLink(uri: Uri, onAuthenticated: (Boolean) -> Unit, done: () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                when (val link = SessionManager.handleAuthLink(uri)) {
                    is AuthLink.Recovery -> {
                        mode = AuthMode.NewPassword
                        email = link.email.orEmpty()
                        password = ""
                        notice = ""
                        failed = false
                        done()
                    }
                    is AuthLink.SignedIn -> {
                        done()
                        if (link.user.isEmailVerified) onAuthenticated(false)
                    }
                    is AuthLink.Failed -> {
                        mode = AuthMode.Login
                        failed = true
                        notice = link.message
                        done()
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    private fun startLock() {
        failedAttempts = 0
        lockSeconds = LOCK_SECONDS
        viewModelScope.launch {
            while (lockSeconds > 0) {
                delay(1000)
                lockSeconds -= 1
            }
        }
    }

    fun submit(
        context: Context,
        google: Boolean = false,
        onAuthenticated: (Boolean) -> Unit
    ) {
        if (!SessionManager.isConfigured || busy) return
        if (google && !SessionManager.googleEnabled) {
            fail("Google sign-in isn't set up in this build.")
            return
        }
        if (lockSeconds > 0 && !google) return
        val address = email.trim()
        val activeMode = mode
        if (!google && activeMode != AuthMode.NewPassword && !Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
            failed = true
            notice = "Enter a valid email address."
            return
        }
        if (!google && (activeMode == AuthMode.Register || activeMode == AuthMode.NewPassword)) {
            passwordProblem?.let {
                failed = true
                notice = it
                return
            }
        }
        busy = true
        failed = false
        notice = ""
        viewModelScope.launch {
            try {
                if (!google && activeMode == AuthMode.Reset) {
                    SessionManager.sendPasswordResetEmail(address)
                    resetSent = true
                    return@launch
                }

                if (!google && activeMode == AuthMode.NewPassword) {
                    SessionManager.completeRecovery(password)
                    password = ""
                    onAuthenticated(false)
                    return@launch
                }

                val user = when {
                    google -> SessionManager.google(context)
                    activeMode == AuthMode.Register -> SessionManager.signUpWithEmail(address, password)
                    else -> SessionManager.signInWithEmail(address, password)
                }

                if (user.isEmailVerified) {
                    failedAttempts = 0
                    password = ""
                    onAuthenticated(activeMode == AuthMode.Register)
                } else {
                    if (activeMode != AuthMode.Register) {
                        runCatching { SessionManager.resendVerificationEmail(address) }
                    }
                    SessionManager.signOut()
                    verificationNotice()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: GetCredentialCancellationException) {
                failed = false
                notice = ""
            } catch (_: NoCredentialException) {
                failed = true
                notice = "No Google account found on this phone. Add one in Settings, then try again."
            } catch (e: AuthException) {
                when (e.code) {
                    AuthErrorCode.EmailNotConfirmed -> {
                        runCatching { SessionManager.resendVerificationEmail(address) }
                        SessionManager.signOut()
                        verificationNotice()
                    }
                    AuthErrorCode.WeakPassword -> fail("Choose a stronger password.")
                    AuthErrorCode.UserCollision -> fail("An account with this email already exists. Sign in instead.")
                    AuthErrorCode.InvalidUser, AuthErrorCode.InvalidCredentials -> {
                        // One message for both, so the screen never confirms which emails have accounts.
                        if (activeMode == AuthMode.NewPassword) {
                            fail(e.message ?: "This reset link has expired. Request a new one.")
                        } else {
                            fail("Email or password is incorrect.")
                            if (++failedAttempts >= MAX_ATTEMPTS) startLock()
                        }
                    }
                    AuthErrorCode.RateLimited -> fail("Too many attempts. Wait a few minutes and try again.")
                    AuthErrorCode.Network -> fail("Can't connect. Check your internet connection and try again.")
                    AuthErrorCode.Other -> fail(e.message ?: "Something went wrong. Try again.")
                }
            } catch (_: Exception) {
                fail("Something went wrong. Try again.")
            } finally {
                busy = false
            }
        }
    }

    private fun verificationNotice() {
        mode = AuthMode.Login
        password = ""
        passwordVisible = false
        failed = false
        notice = "Confirm your email first. We sent a link to ${email.trim()}."
    }

    private fun fail(message: String) {
        failed = true
        notice = message
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCK_SECONDS = 30
    }
}
