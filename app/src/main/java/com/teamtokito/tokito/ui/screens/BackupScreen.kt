package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Backup, laid out like WhatsApp's: when the last backup ran, back up now, the backup password,
 * automatic backups, and restore. Everything leaves the phone encrypted with a key derived from
 * the password; the footer says so plainly, including that a forgotten password cannot be reset.
 */
@Composable
fun BackupScreen(
    onBack: (() -> Unit)? = null,
    onSkip: (() -> Unit)? = null,
    vm: BackupViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    SecureScreen()
    val context = LocalContext.current
    val colors = Tokito.colors
    val haptics = rememberHaptics()

    val session = com.teamtokito.tokito.account.SessionManager
    if (!session.isConfigured || !Backend.isConfigured) {
        LargeTitleScaffold(title = T.s(R.string.am_backup), onBack = onBack) {
            item {
                Text(T.s(R.string.bk_unavail),
                    modifier = Modifier.padding(Space.l), color = colors.textMid)
            }
        }
        return
    }
    if (!vm.signedIn) {
        AuthScreen(
            onAuthenticated = { vm.onAuthenticated() },
            onSkip = { (onSkip ?: onBack)?.invoke() },
            bannerMessage = vm.error,
            onBack = onSkip ?: onBack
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
    // A phone without the backup key next to an existing backup is a new phone: offer the old data.
    val newPhone = serverMeta != null && !hasPassword
    LaunchedEffect(newPhone) { if (newPhone) restoring = true }
    val setPassword = { if (newPhone) restoring = true else settingPassword = true }

    LargeTitleScaffold(
        title = T.s(R.string.am_backup),
        subtitle = { LargeTitleSubtitle(T.s(R.string.st_e2e)) },
        actions = {
            if (onSkip != null) LinkButton(T.s(if (hasPassword) R.string.c_continue else R.string.c_skip), onSkip, enabled = working == null)
            else LinkButton(T.s(R.string.bk_sign_out), { vm.signOut() }, enabled = working == null)
        },
        onBack = onBack
    ) {
        insetSection(
            key = "last",
            header = T.s(R.string.bk_last)
        ) {
            row("when", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.bk_phone),
                    icon = AppleSymbols.CloudUpload,
                    iconTint = colors.accent,
                    value = if (status.lastBackupAt == 0L) T.s(R.string.st_never) else SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(status.lastBackupAt)),
                    subtitle = if (status.lastBackupSize > 0) Formatter.formatShortFileSize(context, status.lastBackupSize) else null
                )
            }
            row("server", Inset.iconInset) {
                val m = serverMeta
                InsetRow(
                    title = T.s(R.string.bk_server),
                    icon = AppleSymbols.CloudDownload,
                    iconTint = colors.info,
                    value = when {
                        !Backend.isConfigured -> T.s(R.string.bk_notsetup)
                        lookupError -> T.s(R.string.st_unavailable)
                        !serverChecked -> T.s(R.string.bk_checking)
                        m == null -> T.s(R.string.bk_none)
                        else -> runCatching { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date.from(Instant.parse(m.createdAt))) }.getOrDefault(T.s(R.string.bk_saved))
                    },
                    subtitle = m?.let { Formatter.formatShortFileSize(context, it.size) }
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
                            text = T.s(R.string.bk_now),
                            enabled = Backend.isConfigured && serverChecked,
                            onClick = {
                                if (hasPassword) {
                                    vm.backUpNow(onSuccess = { haptics.confirm() }, onFailure = { haptics.reject() })
                                } else {
                                    setPassword()
                                }
                            }
                        )
                    }
                    if (lookupError && Backend.isConfigured) {
                        LinkButton(T.s(R.string.ai_retry), { vm.clearError(); vm.refreshServerMeta() }, enabled = working == null)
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
            header = T.s(R.string.bk_enc)
        ) {
            row("password", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.bk_pw),
                    icon = AppleSymbols.Key,
                    iconTint = colors.warning,
                    value = if (hasPassword) T.s(R.string.c_on) else T.s(R.string.bk_notset),
                    chevron = true,
                    enabled = working == null,
                    onClick = { setPassword() }
                )
            }
        }

        insetSection(key = "auto", header = T.s(R.string.bk_auto_h)) {
            row("frequency", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.bk_backup),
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
                    title = T.s(R.string.bk_wifi),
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

        insetSection(key = "restore", header = T.s(R.string.bk_restore_b)) {
            row("restore", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.bk_restore),
                    icon = AppleSymbols.CloudDownload,
                    iconTint = colors.success,
                    enabled = serverMeta != null && working == null,
                    onClick = if (serverMeta != null) ({ restoring = true }) else null
                )
            }
            row("delete") {
                InsetRow(
                    title = T.s(R.string.bk_delete),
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
            title = { Text(T.s(R.string.bk_auto), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    BackupManager.Frequency.entries.forEach { f ->
                        InsetRow(
                            title = f.name,
                            onClick = {
                                vm.updateSchedule(f, status.wifiOnly)
                                pickingFrequency = false
                            },
                            trailing = if (f == status.frequency) {
                                { Icon(AppleSymbols.Checkmark, contentDescription = T.s(R.string.c_selected), tint = colors.accent) }
                            } else null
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
            title = { Text(T.s(R.string.bk_del_q), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = { Text(T.s(R.string.bk_del_msg), style = MaterialTheme.typography.bodyMedium, color = colors.textMid) },
            confirmButton = {
                LinkButton(text = T.s(R.string.c_delete), color = colors.danger, style = MaterialTheme.typography.titleLarge, onClick = {
                    confirmDelete = false
                    vm.deleteBackup(onSuccess = { haptics.confirm() }, onFailure = { haptics.reject() })
                })
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmDelete = false }) }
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
        title = { Text(if (changing) T.s(R.string.bk_newpw) else T.s(R.string.bk_createpw), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
        text = {
            Column {
                Text(
                    T.s(R.string.bk_pw_warn),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid
                )
                Spacer(Modifier.height(Space.m))
                TokitoTextField(pw, { pw = it }, T.s(R.string.bk_8), keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation())
                Spacer(Modifier.height(Space.s))
                TokitoTextField(confirm, { confirm = it }, T.s(R.string.bk_again), keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation())
                if (confirm.isNotEmpty() && pw != confirm) {
                    Spacer(Modifier.height(Space.xs))
                    Text(T.s(R.string.bk_nomatch), style = MaterialTheme.typography.bodySmall, color = colors.danger)
                }
            }
        },
        confirmButton = { LinkButton(text = T.s(R.string.c_save), enabled = ok, style = MaterialTheme.typography.titleLarge, onClick = { onSet(pw) }) },
        dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = onDismiss) }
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
        title = { Text(T.s(R.string.bk_restore_t), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
        text = {
            Column {
                Text(T.s(R.string.bk_restore_d),
                    style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
                Spacer(Modifier.height(Space.m))
                TokitoTextField(pw, { pw = it; error = null }, T.s(R.string.bk_pw), keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation())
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
                            T.s(R.string.bk_restoring),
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
            LinkButton(text = T.s(R.string.bk_restore_b), enabled = pw.isNotEmpty() && !busy, style = MaterialTheme.typography.titleLarge, onClick = {
                busy = true
                onRestore(pw) { message ->
                    busy = false
                    error = message
                }
            })
        },
        dismissButton = { LinkButton(text = T.s(R.string.c_cancel), enabled = !busy, onClick = onDismiss) }
    )
}
