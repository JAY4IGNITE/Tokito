package com.teamtokito.tokito.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.account.Backend
import com.teamtokito.tokito.backup.BackupManager
import com.teamtokito.tokito.security.SecureScreen
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/**
 * Backup, laid out like WhatsApp's: when the last backup ran, back up now, the backup password,
 * automatic backups, and restore. Everything leaves the phone encrypted with a key derived from
 * the password; the footer says so plainly, including that a forgotten password cannot be reset.
 */
@Composable
fun BackupScreen(
    onBack: (() -> Unit)? = null,
    vm: BackupViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    SecureScreen()
    val context = LocalContext.current
    val colors = Tokito.colors
    val haptics = rememberHaptics()

    val session = com.teamtokito.tokito.account.SessionManager
    if (session.auth == null || !Backend.isConfigured) {
        LargeTitleScaffold(title = "Backup", onBack = onBack) {
            item {
                Text("Cloud backup is unavailable in this build. Your local data is still on this phone.",
                    modifier = Modifier.padding(Space.l), color = colors.textMid)
            }
        }
        return
    }
    if (!vm.signedIn) {
        AuthScreen(
            onAuthenticated = { vm.onAuthenticated() },
            onSkip = { onBack?.invoke() },
            bannerMessage = vm.error
        )
        return
    }

    val status = vm.status
    val hasPassword = vm.hasPassword
    val serverMeta = vm.serverMeta
    val serverChecked = vm.serverChecked
    val working = vm.working
    val error = vm.error
    val lookupError = vm.lookupError

    var settingPassword by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var pickingFrequency by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm.signedIn) {
        if (vm.signedIn && !vm.serverChecked && vm.working == null) {
            vm.refreshServerMeta()
        }
    }

    LargeTitleScaffold(
        title = "Backup",
        subtitle = { LargeTitleSubtitle("End-to-end encrypted") },
        actions = { LinkButton("Sign out", { vm.signOut() }, enabled = working == null) },
        onBack = onBack
    ) {
        insetSection(
            key = "last",
            header = "Last backup",
            footer = "Back up your conversation, what Tokito knows, your personal details and documents. " +
                "Everything is encrypted on this phone before it is uploaded."
        ) {
            row("when", Inset.iconInset) {
                InsetRow(
                    title = "This phone",
                    icon = AppleSymbols.CloudUpload,
                    iconTint = colors.accent,
                    value = if (status.lastBackupAt == 0L) "Never" else SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(status.lastBackupAt)),
                    subtitle = if (status.lastBackupSize > 0) Formatter.formatShortFileSize(context, status.lastBackupSize) else null
                )
            }
            row("server", Inset.iconInset) {
                val m = serverMeta
                InsetRow(
                    title = "On the server",
                    icon = AppleSymbols.CloudDownload,
                    iconTint = colors.info,
                    value = when {
                        !Backend.isConfigured -> "Not set up"
                        lookupError -> "Unavailable"
                        !serverChecked -> "Checking…"
                        m == null -> "None"
                        else -> runCatching { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date.from(Instant.parse(m.createdAt))) }.getOrDefault("Saved")
                    },
                    subtitle = m?.let { "${Formatter.formatShortFileSize(context, it.size)} · ${it.device}" }
                )
            }
            row("now") {
                Column(Modifier.padding(Space.m)) {
                    val w = working
                    if (w != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.m),
                            modifier = Modifier.padding(vertical = Space.s)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                            Text(w, style = MaterialTheme.typography.bodyMedium, color = colors.textHigh)
                        }
                    } else {
                        PrimaryButton(
                            text = "Back up now",
                            enabled = Backend.isConfigured && serverChecked,
                            onClick = {
                                if (hasPassword) {
                                    vm.backUpNow(onSuccess = { haptics.confirm() }, onFailure = { haptics.reject() })
                                } else {
                                    settingPassword = true
                                }
                            }
                        )
                    }
                    if (lookupError && Backend.isConfigured) {
                        LinkButton("Retry", { vm.clearError(); vm.refreshServerMeta() }, enabled = working == null)
                    }
                    error?.let {
                        Spacer(Modifier.height(Space.s))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.danger,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                }
            }
        }

        insetSection(
            key = "encryption",
            header = "Encryption",
            footer = "Your backup is locked with this password before it leaves your phone. Tokito and its servers never " +
                "see the password or your data, so nobody can reset it for you. If you forget it, the backup can't be restored."
        ) {
            row("password", Inset.iconInset) {
                InsetRow(
                    title = "Backup password",
                    icon = AppleSymbols.Key,
                    iconTint = colors.warning,
                    value = if (hasPassword) "On" else "Not set",
                    chevron = true,
                    enabled = working == null,
                    onClick = { settingPassword = true }
                )
            }
        }

        insetSection(key = "auto", header = "Automatic backups") {
            row("frequency", Inset.iconInset) {
                InsetRow(
                    title = "Back up",
                    icon = AppleSymbols.Clock,
                    iconTint = colors.accent,
                    value = status.frequency.name,
                    chevron = true,
                    enabled = hasPassword && working == null && Backend.isConfigured,
                    onClick = { pickingFrequency = true }
                )
            }
            row("wifi", Inset.iconInset) {
                InsetRow(
                    title = "Only on Wi-Fi",
                    icon = AppleSymbols.Wifi,
                    iconTint = colors.info,
                    trailing = {
                        SquishSwitch(checked = status.wifiOnly, onCheckedChange = {
                            vm.updateSchedule(status.frequency, it)
                        })
                    }
                )
            }
        }

        insetSection(key = "restore", header = "Restore", footer = "Replaces what's on this phone with your backup. Tokito restarts afterwards.") {
            row("restore", Inset.iconInset) {
                InsetRow(
                    title = "Restore from backup",
                    icon = AppleSymbols.CloudDownload,
                    iconTint = colors.success,
                    enabled = serverMeta != null && working == null,
                    onClick = if (serverMeta != null) ({ restoring = true }) else null
                )
            }
            row("delete") {
                InsetRow(
                    title = "Delete backup from server",
                    destructive = true,
                    enabled = serverMeta != null && working == null,
                    onClick = if (serverMeta != null) ({ confirmDelete = true }) else null
                )
            }
        }
    }

    if (settingPassword) {
        PasswordSetupDialog(
            changing = hasPassword,
            onDismiss = { settingPassword = false },
            onSet = { pw ->
                settingPassword = false
                vm.setBackupPasswordAndUpload(
                    password = pw,
                    onSuccess = { haptics.confirm() },
                    onFailure = { haptics.reject() }
                )
            }
        )
    }

    if (restoring) {
        RestoreDialog(
            onDismiss = { restoring = false },
            onRestore = { pw, done ->
                vm.restore(
                    password = pw,
                    onWrongOrFailed = { message -> haptics.reject(); done(message) },
                    onSuccess = { haptics.confirm() }
                )
            }
        )
    }

    if (pickingFrequency) {
        AlertDialog(
            onDismissRequest = { pickingFrequency = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text("Back up automatically", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    BackupManager.Frequency.entries.forEach { f ->
                        InsetRow(
                            title = f.name,
                            onClick = {
                                vm.updateSchedule(f, status.wifiOnly)
                                pickingFrequency = false
                            },
                            value = if (f == status.frequency) "✓" else null,
                            valueColor = colors.accent
                        )
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text("Delete your backup?", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = { Text("The encrypted backup is erased from the server. What's on this phone stays.", style = MaterialTheme.typography.bodyMedium, color = colors.textMid) },
            confirmButton = {
                LinkButton(text = "Delete", color = colors.danger, style = MaterialTheme.typography.titleLarge, onClick = {
                    confirmDelete = false
                    vm.deleteBackup(onSuccess = { haptics.confirm() }, onFailure = { haptics.reject() })
                })
            },
            dismissButton = { LinkButton(text = "Cancel", onClick = { confirmDelete = false }) }
        )
    }
}

@Composable
private fun PasswordSetupDialog(changing: Boolean, onDismiss: () -> Unit, onSet: (String) -> Unit) {
    val colors = Tokito.colors
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val ok = pw.length >= 8 && pw == confirm
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surface,
        icon = { androidx.compose.material3.Icon(AppleSymbols.Lock, contentDescription = null, tint = colors.accent) },
        title = { Text(if (changing) "New backup password" else "Create a backup password", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
        text = {
            Column {
                Text(
                    "Nobody can reset this password, including Tokito. If you forget it, you won't be able to restore your backup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid
                )
                Spacer(Modifier.height(Space.m))
                TokitoTextField(pw, { pw = it }, "At least 8 characters", keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation())
                Spacer(Modifier.height(Space.s))
                TokitoTextField(confirm, { confirm = it }, "Type it again", keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation())
                if (confirm.isNotEmpty() && pw != confirm) {
                    Spacer(Modifier.height(Space.xs))
                    Text("The passwords don't match.", style = MaterialTheme.typography.bodySmall, color = colors.danger)
                }
            }
        },
        confirmButton = { LinkButton(text = "Save", enabled = ok, style = MaterialTheme.typography.titleLarge, onClick = { onSet(pw) }) },
        dismissButton = { LinkButton(text = "Cancel", onClick = onDismiss) }
    )
}

/** Asks for the backup password and runs [onRestore]; shows its error message on failure. */
@Composable
fun RestoreDialog(onDismiss: () -> Unit, onRestore: (String, (String) -> Unit) -> Unit) {
    val colors = Tokito.colors
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surface,
        title = { Text("Restore your backup", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
        text = {
            Column {
                Text("Enter the password you set when you backed up. What's on this phone will be replaced.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
                Spacer(Modifier.height(Space.m))
                TokitoTextField(pw, { pw = it; error = null }, "Backup password", keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation())
                if (busy) {
                    Spacer(Modifier.height(Space.s))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent
                        )
                        Text(
                            "Restoring…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMid
                        )
                    }
                }
                error?.let {
                    Spacer(Modifier.height(Space.s))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.danger)
                }
            }
        },
        confirmButton = {
            LinkButton(text = "Restore", enabled = pw.isNotEmpty() && !busy, style = MaterialTheme.typography.titleLarge, onClick = {
                busy = true
                onRestore(pw) { message ->
                    busy = false
                    error = message
                }
            })
        },
        dismissButton = { LinkButton(text = "Cancel", enabled = !busy, onClick = onDismiss) }
    )
}
