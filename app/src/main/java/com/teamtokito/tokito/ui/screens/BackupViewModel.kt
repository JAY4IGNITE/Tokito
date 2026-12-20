package com.teamtokito.tokito.ui.screens

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teamtokito.tokito.account.Backend
import com.teamtokito.tokito.account.BackendException
import com.teamtokito.tokito.account.BackupMeta
import com.teamtokito.tokito.account.SessionManager
import com.teamtokito.tokito.backup.BackupCrypto
import com.teamtokito.tokito.backup.BackupManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun stageLabel(stage: BackupManager.Stage, progress: Float): String = when (stage) {
    BackupManager.Stage.Preparing -> "Preparing"
    BackupManager.Stage.Encrypting -> "Encrypting on this phone"
    BackupManager.Stage.Uploading -> "Uploading ${(progress * 100).toInt()}%"
    BackupManager.Stage.Downloading -> "Downloading ${(progress * 100).toInt()}%"
    BackupManager.Stage.Decrypting -> "Decrypting"
    BackupManager.Stage.Restoring -> "Restoring"
}

class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext

    var signedIn by mutableStateOf(SessionManager.verified)
        private set
    var status by mutableStateOf(BackupManager.status(appContext))
        private set
    var hasPassword by mutableStateOf(BackupManager.hasPassword(appContext))
        private set
    var serverMeta by mutableStateOf<BackupMeta?>(null)
        private set
    var serverChecked by mutableStateOf(false)
        private set
    var lookupError by mutableStateOf(false)
        private set
    var working by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun syncAccountState() {
        signedIn = SessionManager.verified
        status = BackupManager.status(appContext)
        hasPassword = BackupManager.hasPassword(appContext)
    }

    fun onAuthenticated() {
        syncAccountState()
        error = null
        refreshServerMeta()
    }

    fun refreshServerMeta() {
        if (!Backend.isConfigured || !SessionManager.verified) return
        if (working != null) return
        viewModelScope.launch {
            serverChecked = false
            lookupError = false
            try {
                serverMeta = Backend.backupMeta()
                serverChecked = true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: BackendException) {
                lookupError = true
                handleAuthFailure(e)
            } catch (_: Exception) {
                lookupError = true
                error = "Cannot check backups. Check your connection or sign in again."
            }
        }
    }

    fun clearError() {
        error = null
    }

    fun setBackupPasswordAndUpload(password: String, onSuccess: () -> Unit, onFailure: () -> Unit) {
        if (working != null) return
        error = null
        working = "Securing your password"
        viewModelScope.launch {
            try {
                BackupManager.setPassword(appContext, password.toCharArray())
                hasPassword = true
                status = BackupManager.status(appContext)
                working = "Preparing"
                serverMeta = BackupManager.backUpNow(appContext) { stage, p ->
                    working = stageLabel(stage, p)
                }
                status = BackupManager.status(appContext)
                onSuccess()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: BackendException) {
                handleAuthFailure(e)
                onFailure()
            } catch (e: Exception) {
                error = e.message ?: "Backup failed."
                onFailure()
            } finally {
                working = null
            }
        }
    }

    fun backUpNow(onSuccess: () -> Unit, onFailure: () -> Unit) {
        if (working != null) return
        error = null
        working = "Preparing"
        viewModelScope.launch {
            try {
                serverMeta = BackupManager.backUpNow(appContext) { stage, p ->
                    working = stageLabel(stage, p)
                }
                status = BackupManager.status(appContext)
                onSuccess()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: BackendException) {
                handleAuthFailure(e)
                onFailure()
            } catch (e: Exception) {
                error = e.message ?: "Backup failed."
                onFailure()
            } finally {
                working = null
            }
        }
    }

    fun restore(password: String, onWrongOrFailed: (String) -> Unit, onSuccess: () -> Unit) {
        if (working != null) return
        error = null
        working = "Downloading 0%"
        viewModelScope.launch {
            try {
                BackupManager.restore(appContext, password.toCharArray()) { stage, p ->
                    working = stageLabel(stage, p)
                }
                onSuccess()
                BackupManager.restartApp(appContext)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: BackupCrypto.WrongPasswordException) {
                onWrongOrFailed("That password isn't right.")
            } catch (e: BackendException) {
                handleAuthFailure(e)
                onWrongOrFailed(e.message ?: "Restore failed.")
            } catch (e: Exception) {
                onWrongOrFailed(e.message ?: "Restore failed.")
            } finally {
                working = null
            }
        }
    }

    fun deleteBackup(onSuccess: () -> Unit, onFailure: () -> Unit) {
        if (working != null) return
        error = null
        working = "Deleting backup"
        viewModelScope.launch {
            try {
                Backend.deleteBackup()
                serverMeta = null
                // Otherwise the next automatic backup would put back what was just deleted.
                BackupManager.setSchedule(appContext, BackupManager.Frequency.Off, status.wifiOnly)
                status = BackupManager.status(appContext)
                onSuccess()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: BackendException) {
                handleAuthFailure(e)
                onFailure()
            } catch (e: Exception) {
                error = e.message ?: "Could not delete backup."
                onFailure()
            } finally {
                working = null
            }
        }
    }

    fun updateSchedule(frequency: BackupManager.Frequency, wifiOnly: Boolean) {
        if (working != null) return
        BackupManager.setSchedule(appContext, frequency, wifiOnly)
        status = BackupManager.status(appContext)
    }

    fun signOut() {
        if (working != null) return
        SessionManager.signOut()
        signedIn = false
        serverMeta = null
        serverChecked = false
        lookupError = false
        error = null
        status = BackupManager.status(appContext)
        hasPassword = false
    }

    private suspend fun handleAuthFailure(e: BackendException) {
        when (e.code) {
            // Still signed in but no token: the refresh couldn't reach the server, so keep the session.
            401 -> if (SessionManager.getAccessToken() == null && SessionManager.verified) {
                error = "Couldn't reach the backup server. Check your connection."
            } else {
                SessionManager.signOut()
                signedIn = false
                serverMeta = null
                serverChecked = false
                error = "Your session expired. Sign in again."
            }
            403 -> {
                runCatching { SessionManager.reloadUser() }
                if (!SessionManager.verified) {
                    SessionManager.signOut()
                    signedIn = false
                }
                error = "Verify your email address before syncing backups."
            }
            else -> {
                error = e.message
            }
        }
    }
}
