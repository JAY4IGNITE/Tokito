package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.ui.semantics.*
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateContentSize
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teamtokito.tokito.automation.PermissionChecker
import com.teamtokito.tokito.backup.BackupManager
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.BrowserRouter
import com.teamtokito.tokito.security.findActivity
import com.teamtokito.tokito.services.TtsEngine
import com.teamtokito.tokito.services.VoiceManager
import com.teamtokito.tokito.services.VoiceModel
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Avatar
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.SearchField
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.TokitoLogo
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.LocalThemeConfig
import com.teamtokito.tokito.ui.theme.Tokito

/** How much of each kind of thing is stored, and how to clear it. */
class StoredCounts(
    val commitments: Int,
    val tasks: Int,
    val found: Int,
    val known: Int,
    val messages: Int,
    val did: Int
)

class ClearActions(
    val found: () -> Unit,
    val known: () -> Unit,
    val messages: () -> Unit,
    val did: () -> Unit,
    val everything: () -> Unit
)

/**
 * Settings: grouped rows in the iOS manner. Each group says in its footer what it is for; every
 * row reads label -> current answer. Clearing data is one tap on the row that shows how much there
 * is, then a confirmation.
 */
@Composable
fun SettingsScreen(
    profileName: String?,
    counts: StoredCounts,
    clear: ClearActions,
    ttsEngine: TtsEngine? = null,
    onOpenProfile: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAppearance: () -> Unit = {},
    onOpenEmail: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenRoles: () -> Unit = {},
    onOpenProtection: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val themeConfig = LocalThemeConfig.current
    val haptics = rememberHaptics()
    var searchQuery by remember { mutableStateOf("") }
    val q = searchQuery.trim().lowercase()
    fun matches(vararg terms: String): Boolean = q.isEmpty() || terms.any { it.lowercase().contains(q) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var appLock by remember { mutableStateOf(AppLock.isEnabled(context)) }
    var lockAfter by remember { mutableStateOf(AppLock.lockAfterMs(context)) }
    var lockMenuExpanded by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var activeVoice by remember { mutableStateOf(VoiceManager.getActiveVoice(context)) }

    // Permission state is re-read whenever the screen resumes (e.g. back from system Settings).
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val lockAvailable = remember(refresh) { AppLock.isAvailable(context) }
    val listener = remember(refresh) { PermissionChecker.hasNotificationListenerPermission(context) }
    val calendar = remember(refresh) { PermissionChecker.isGranted(context, android.Manifest.permission.WRITE_CALENDAR) }
    val linkOpener = remember(refresh) { BrowserRouter.isLinkOpener(context) }
    val browsers = remember(refresh) { BrowserRouter.installedBrowsers(context) }
    var safeBrowser by remember(refresh) { mutableStateOf(BrowserRouter.preferredBrowser(context)) }
    val upiApps = remember(refresh) { com.teamtokito.tokito.security.UpiRouter.installedUpiApps(context) }
    var defaultUpiPkg by remember(refresh) { mutableStateOf(com.teamtokito.tokito.security.UpiRouter.preferredUpiPackage(context)) }
    var pickingUpi by remember { mutableStateOf(false) }
    var pickingBrowser by remember { mutableStateOf(false) }
    var showStoredDetails by remember { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    val voiceScope = androidx.compose.runtime.rememberCoroutineScope()
    val canChangeSettings = remember(refresh) {
        com.teamtokito.tokito.security.Rbac.can(context, com.teamtokito.tokito.security.Permission.ChangeSettings)
    }
    var dnsOn by remember(refresh) { mutableStateOf(com.teamtokito.tokito.net.DnsGuardService.isOn(context)) }
    val dnsBlockedCount = remember(refresh, dnsOn) { com.teamtokito.tokito.net.DnsGuardService.blockedCount(context) }
    fun verifyDnsStarted() {
        voiceScope.launch {
            repeat(6) {
                delay(200)
                val active = com.teamtokito.tokito.net.DnsGuardService.isOn(context)
                if (active) {
                    dnsOn = true
                    refresh++
                    return@launch
                }
            }
            dnsOn = com.teamtokito.tokito.net.DnsGuardService.isOn(context)
            refresh++
        }
    }

    fun openAppInfo() {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
        } catch (e: Exception) {
            com.teamtokito.tokito.ui.components.Messages.show(T.s(R.string.st_cant_open))
        }
    }

    // If the system will no longer show the dialog ("don't ask again"), go to App info instead.
    var requested by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (!granted) {
            val activity = context.findActivity()
            val permission = requested
            if (activity != null && permission != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
                openAppInfo()
            }
        }
    }
    fun request(permission: String) {
        requested = permission
        launcher.launch(permission)
    }

    var showLanguageDialog by remember { mutableStateOf(false) }
    val dnsConsent = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) {
            com.teamtokito.tokito.net.DnsGuardService.start(context)
            verifyDnsStarted()
        } else {
            dnsOn = com.teamtokito.tokito.net.DnsGuardService.isOn(context)
        }
    }
    val voicePreview = remember { com.teamtokito.tokito.voice.NeuralTts(context) }
    var previewingNeuralDir by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { voicePreview.release() } }
    var voiceGender by remember { mutableStateOf(com.teamtokito.tokito.voice.VoiceCatalog.gender(context)) }
    if (showLanguageDialog) {
        val selected = com.teamtokito.tokito.ui.AppLanguage.current(context)
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.language_title), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    com.teamtokito.tokito.ui.AppLanguage.options.forEach { option ->
                        val isSelected = option.code == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.tick()
                                    showLanguageDialog = false
                                    if (!isSelected) {
                                        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                                            .filterIsInstance<android.app.Activity>().firstOrNull()
                                            ?.let { com.teamtokito.tokito.ui.AppLanguage.set(it, option.code) }
                                    }
                                }
                                .padding(horizontal = Space.xs, vertical = Space.s),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = colors.accent,
                                    unselectedColor = colors.textMid
                                )
                            )
                            Spacer(Modifier.width(Space.m))
                            Text(
                                option.nativeName.ifEmpty { androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.language_system) },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = colors.textHigh
                            )
                        }
                    }
                }
            },
            confirmButton = { LinkButton(text = T.s(R.string.c_done), onClick = { showLanguageDialog = false }) }
        )
    }

    LargeTitleScaffold(
        title = T.s(R.string.am_settings),
        onBack = onBack
    ) {
        item(key = "settings-search") {
            SearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = T.s(R.string.st_search),
                modifier = Modifier.padding(horizontal = Space.gutter).padding(top = Space.xs, bottom = Space.xs)
            )
        }

        val showProfile = matches("profile", "personal", "details", "id", "autofill", "backup", "appearance", "theme", "glass", "liquid", "font", "language", "hindi", "telugu", "english", "भाषा", "భాష")
        val showSyncRow = matches("sync", "laptop", "block", "devices")
        val showProtectionRow = matches("protection", "scam", "model", "accuracy", "speed", "trusted")
        val showRolesRow = matches("roles", "users", "family", "admin", "audit", "privacy")
        val showReplayRow = matches("onboarding", "tour", "replay", "welcome")
        val showProtectionSection = showSyncRow || showProtectionRow || showRolesRow || showReplayRow
        val showWebProtection = matches("web protection", "dns", "vpn", "phishing", "all apps", "block")
        val showVoiceMode = matches("voice", "voices", "male", "female", "speak", "आवाज़", "స్వరం")
        val showSecurity = matches("security", "app lock", "lock", "fingerprint", "biometric", "timer")
        val showAccess = matches("access", "capture", "deadlines", "notifications", "microphone", "calendar", "permissions")
        val showLinks = matches("links", "linkguard", "scanguard", "qr", "upi", "payment", "browser", "safe browsing", "google")
        val showModels = matches("on this phone", "language model", "llm", "listening", "voice", "tts", "stt", "speech", "email", "gmail", "mail")
        val showStored = matches("stored", "clear", "commitments", "tasks", "found", "knows", "did", "conversation", "storage", "data")
        val showErase = matches("erase", "delete", "reset", "wipe")
        val showAbout = matches("about", "tokito", "version")

        if (showProfile) {
            insetSection(key = "profile") {
                if (matches("profile", "local account", profileName.orEmpty())) {
                    row("profile", separatorInset = Inset.iconInset) {
                        InsetRow(
                            title = profileName?.takeIf { it.isNotBlank() } ?: T.s(R.string.st_profile),
                            subtitle = com.teamtokito.tokito.account.SessionManager.currentUser?.takeIf { it.isEmailVerified }?.email ?: T.s(R.string.st_guest),
                            leading = { Avatar(
                                initial = profileName, size = 44.dp, fallback = AppleSymbols.Person,
                                photoUrl = com.teamtokito.tokito.account.SessionManager.currentUser?.photoUrl
                            ) }
                        )
                    }
                }
                if (matches("appearance", "theme", "liquid glass", "glass", "dark", "oled", "font", "color")) {
                    row("appearance", separatorInset = Inset.iconInset) {
                        InsetRow(
                            title = T.s(R.string.st_appearance),
                            subtitle = "${themeConfig.themeMode.label} · ${if (themeConfig.glass.globalEnabled) T.s(R.string.st_glass_on) else T.s(R.string.st_solid)}",
                            icon = AppleSymbols.Appearance,
                            iconTint = colors.accent,
                            value = themeConfig.themeMode.label,
                            chevron = true,
                            onClick = onOpenAppearance
                        )
                    }
                }
                if (matches("language", "hindi", "telugu", "english", "भाषा", "భాష")) {
                    row("language", separatorInset = Inset.iconInset) {
                        val current = com.teamtokito.tokito.ui.AppLanguage.current(context)
                        InsetRow(
                            title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.language_title),
                            subtitle = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.language_sub),
                            icon = AppleSymbols.Globe,
                            iconTint = colors.accent,
                            value = com.teamtokito.tokito.ui.AppLanguage.options.first { it.code == current }
                                .nativeName.ifEmpty { androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.language_system) },
                            chevron = true,
                            onClick = { showLanguageDialog = true }
                        )
                    }
                }
                if (matches("personal", "details", "id", "documents", "autofill")) {
                    row("personal", separatorInset = Inset.iconInset) {
                        InsetRow(
                            title = T.s(R.string.am_personal),
                            subtitle = T.s(R.string.st_personal_d),
                            icon = AppleSymbols.PersonCard,
                            iconTint = colors.accent,
                            chevron = true,
                            onClick = onOpenProfile
                        )
                    }
                }
                if (matches("backup", "encrypted", "restore", "cloud")) {
                    row("backup", separatorInset = Inset.iconInset) {
                        val last = remember(refresh) { BackupManager.status(context).lastBackupAt }
                        InsetRow(
                            title = T.s(R.string.am_backup),
                            subtitle = T.s(R.string.st_e2e),
                            icon = AppleSymbols.Cloud,
                            iconTint = colors.info,
                            value = when {
                                !com.teamtokito.tokito.account.Backend.isConfigured -> T.s(R.string.st_unavailable)
                                !com.teamtokito.tokito.account.SessionManager.verified -> T.s(R.string.auth_signin)
                                last == 0L -> T.s(R.string.st_never)
                                else -> relativeTime(last)
                            },
                            chevron = true,
                            onClick = onOpenBackup
                        )
                    }
                }
            }
        }

        if (showProtectionSection) {
            insetSection(key = "protection") {
                if (showSyncRow) row("sync", separatorInset = Inset.iconInset) {
                    InsetRow(
                        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.st_sync_title),
                        subtitle = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.st_sync_sub),
                        icon = AppleSymbols.ShieldAlert, iconTint = colors.accent, chevron = true, onClick = onOpenSync
                    )
                }
                if (showProtectionRow) row("protection", separatorInset = Inset.iconInset) {
                    InsetRow(
                        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pr_title),
                        subtitle = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.st_protection_sub),
                        icon = AppleSymbols.Shield, iconTint = colors.accent, chevron = true, onClick = onOpenProtection
                    )
                }
                if (showRolesRow) row("roles", separatorInset = Inset.iconInset) {
                    InsetRow(
                        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.rl_title),
                        subtitle = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.st_roles_sub),
                        icon = AppleSymbols.Person, iconTint = colors.accent, chevron = true, onClick = onOpenRoles
                    )
                }
                if (showReplayRow) row("replay", separatorInset = Inset.iconInset) {
                    InsetRow(
                        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.st_replay),
                        icon = AppleSymbols.ArrowCounterClockwise, iconTint = colors.accent, onClick = onReplayOnboarding
                    )
                }
            }
        }

        if (showWebProtection) {
            insetSection(key = "webprotection", footer = com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.dns_footer)) {
                row("dns", separatorInset = Inset.iconInset) {
                    InsetRow(
                        title = com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.dns_title),
                        subtitle = if (dnsOn) com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.dns_on_sub, dnsBlockedCount)
                                   else com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.dns_off_sub),
                        icon = AppleSymbols.Shield, iconTint = if (dnsOn) colors.accent else colors.textMid,
                        trailing = {
                            SquishSwitch(checked = dnsOn, onCheckedChange = { want ->
                                if (!com.teamtokito.tokito.security.Rbac.require(context, com.teamtokito.tokito.security.Permission.ChangeSettings)) {
                                    com.teamtokito.tokito.ui.components.Messages.show(com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.rl_forbidden))
                                } else if (!want) {
                                    com.teamtokito.tokito.net.DnsGuardService.stop(context)
                                    dnsOn = false
                                } else {
                                    val consent = com.teamtokito.tokito.net.DnsGuardService.consentIntent(context)
                                    if (consent == null) {
                                        com.teamtokito.tokito.net.DnsGuardService.start(context)
                                        verifyDnsStarted()
                                    } else {
                                        dnsConsent.launch(consent)
                                    }
                                }
                            })
                        }
                    )
                }
            }
        }

        if (showVoiceMode) {
            insetSection(key = "voicemode", header = com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.vm_voices_h), footer = com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.vm_voices_f)) {
                row("voice-gender") {
                    Column(modifier = Modifier.padding(Space.m)) {
                        com.teamtokito.tokito.ui.components.SegmentedTabs(
                            options = listOf(
                                T.s(R.string.vm_female),
                                T.s(R.string.vm_male)
                            ),
                            selectedIndex = if (voiceGender == com.teamtokito.tokito.voice.VoiceGender.Female) 0 else 1,
                            onSelect = { idx ->
                                if (!com.teamtokito.tokito.security.Rbac.require(context, com.teamtokito.tokito.security.Permission.ChangeSettings)) {
                                    com.teamtokito.tokito.ui.components.Messages.show(T.s(R.string.rl_forbidden))
                                } else {
                                    val next = if (idx == 0) com.teamtokito.tokito.voice.VoiceGender.Female else com.teamtokito.tokito.voice.VoiceGender.Male
                                    voiceGender = next
                                    com.teamtokito.tokito.voice.VoiceCatalog.setGender(context, next)
                                    haptics.tick()
                                }
                            }
                        )
                    }
                }
                com.teamtokito.tokito.voice.VoiceCatalog.all.filter { it.gender == voiceGender }.forEach { v ->
                    row("voice-${v.dir}", separatorInset = Inset.iconInset) {
                        val langName = com.teamtokito.tokito.ui.T.s(when (v.lang) {
                            com.teamtokito.tokito.voice.VoiceLang.EN -> com.teamtokito.tokito.R.string.vm_lang_en
                            com.teamtokito.tokito.voice.VoiceLang.HI -> com.teamtokito.tokito.R.string.vm_lang_hi
                            com.teamtokito.tokito.voice.VoiceLang.TE -> com.teamtokito.tokito.R.string.vm_lang_te
                        })
                        val isPlaying = previewingNeuralDir == v.dir
                        InsetRow(
                            title = v.name,
                            subtitle = langName,
                            icon = AppleSymbols.Speaker,
                            iconTint = if (isPlaying) colors.accent else colors.textMid,
                            trailing = {
                                IconButton(onClick = {
                                    if (isPlaying) {
                                        voicePreview.stop()
                                        previewingNeuralDir = null
                                    } else {
                                        haptics.tick()
                                        previewingNeuralDir = v.dir
                                        voiceScope.launch {
                                            voicePreview.stop()
                                            if (voicePreview.available(v)) {
                                                voicePreview.speak(com.teamtokito.tokito.voice.VoiceCatalog.sample(v.lang), v)
                                            } else {
                                                com.teamtokito.tokito.ui.components.Messages.show(com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.vm_no_voice))
                                            }
                                            if (previewingNeuralDir == v.dir) previewingNeuralDir = null
                                        }
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (isPlaying) AppleSymbols.Speaker else AppleSymbols.PlayFill,
                                        contentDescription = if (isPlaying) T.s(R.string.st_stop_preview) else T.s(R.string.st_preview, v.name),
                                        tint = colors.accent
                                    )
                                }
                            },
                            onClick = {
                                haptics.tick()
                                previewingNeuralDir = v.dir
                                voiceScope.launch {
                                    voicePreview.stop()
                                    if (voicePreview.available(v)) {
                                        voicePreview.speak(com.teamtokito.tokito.voice.VoiceCatalog.sample(v.lang), v)
                                    } else {
                                        com.teamtokito.tokito.ui.components.Messages.show(com.teamtokito.tokito.ui.T.s(com.teamtokito.tokito.R.string.vm_no_voice))
                                    }
                                    if (previewingNeuralDir == v.dir) previewingNeuralDir = null
                                }
                            }
                        )
                    }
                }
            }
        }

        if (q.isNotEmpty() && !showProfile && !showProtectionSection && !showWebProtection && !showVoiceMode && !showSecurity && !showAccess && !showLinks && !showModels && !showStored && !showErase && !showAbout) {
            item(key = "settings-empty") {
                EmptyState(
                    icon = AppleSymbols.Search,
                    title = T.s(R.string.st_nomatch),
                    message = T.s(R.string.st_nomatch_d, searchQuery)
                )
            }
        }

        if (showSecurity) {
            insetSection(
                key = "security",
                header = T.s(R.string.st_security)
            ) {
                row("applock", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.st_applock),
                        subtitle = if (!lockAvailable) T.s(R.string.st_applock_unavail) else null,
                        icon = AppleSymbols.Lock,
                        iconTint = if (lockAvailable) colors.accent else colors.textMid,
                        enabled = lockAvailable && canChangeSettings,
                        trailing = {
                            SquishSwitch(
                                checked = appLock,
                                enabled = lockAvailable,
                                onCheckedChange = { on ->
                                    if (!com.teamtokito.tokito.security.Rbac.require(context, com.teamtokito.tokito.security.Permission.ChangeSettings)) {
                                        com.teamtokito.tokito.ui.components.Messages.show(T.s(R.string.rl_forbidden))
                                    } else {
                                        AppLock.setEnabled(context, on)
                                        appLock = on
                                    }
                                }
                            )
                        }
                    )
                }
                if (appLock) {
                    row("lockafter", Inset.iconInset) {
                        InsetRow(
                            title = T.s(R.string.st_lock),
                            icon = AppleSymbols.Clock,
                            iconTint = colors.textMid,
                            onClick = {
                                haptics.tick()
                                lockMenuExpanded = true
                            },
                            trailing = {
                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = lockAfterLabel(lockAfter),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textMid
                                        )
                                        AppleUpDownChevrons(tint = colors.textMid)
                                    }
                                    DropdownMenu(
                                        expanded = lockMenuExpanded,
                                        onDismissRequest = { lockMenuExpanded = false },
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = colors.surface,
                                        modifier = Modifier
                                            .widthIn(min = 216.dp)
                                            .border(0.75.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                    ) {
                                        lockTimingOptions().forEachIndexed { index, (ms, label) ->
                                            val selected = lockAfter == ms
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        haptics.confirm()
                                                        AppLock.setLockAfterMs(context, ms)
                                                        lockAfter = ms
                                                        lockMenuExpanded = false
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier.size(16.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = AppleSymbols.Checkmark,
                                                            contentDescription = T.s(R.string.c_selected),
                                                            tint = colors.accent,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                    ),
                                                    color = if (selected) colors.textHigh else colors.textHigh.copy(alpha = 0.9f)
                                                )
                                            }
                                            if (index < lockTimingOptions().lastIndex) {
                                                HorizontalDivider(color = colors.separator, thickness = 0.5.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showAccess) {
            insetSection(key = "capture", header = T.s(R.string.st_capture)) {
                row("deadlines", Inset.iconInset) { CapturePreference(T.s(R.string.st_find), "watch_deadlines") }
            }
            insetSection(
                key = "access",
                header = T.s(R.string.st_access)
            ) {
                row("listener", Inset.iconInset) {
                    PermissionRow(T.s(R.string.pm_notif_h), T.s(R.string.st_notif_d), AppleSymbols.Bell, listener) {
                        PermissionChecker.openSettingsSafely(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    }
                }
                row("calendar", Inset.iconInset) {
                    PermissionRow(T.s(R.string.pm_cal), T.s(R.string.st_cal_d), AppleSymbols.Calendar, calendar) { request(android.Manifest.permission.WRITE_CALENDAR) }
                }
            }
        }

        if (showLinks) {
            insetSection(
                key = "links",
                header = T.s(R.string.st_links),
                footer = T.s(R.string.st_links_f)
            ) {
                row("notificationLinks", Inset.iconInset) {
                    CapturePreference(T.s(R.string.ob_links_t), "check_notification_links")
                }
                row("guard", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.pm_links),
                        icon = AppleSymbols.Shield,
                        iconTint = if (linkOpener) colors.accent else colors.textMid,
                        value = if (linkOpener) T.s(R.string.c_on) else null,
                        onClick = {
                            roleLauncher.launch(
                                if (linkOpener) BrowserRouter.defaultAppsSettingsIntent() else BrowserRouter.becomeLinkOpenerIntent(context)
                            )
                        },
                        trailing = if (linkOpener) null else {
                            { LinkButton(text = T.s(R.string.st_turn_on), onClick = { roleLauncher.launch(BrowserRouter.becomeLinkOpenerIntent(context)) }) }
                        }
                    )
                }
                row("browser", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.st_open_in),
                        icon = AppleSymbols.OpenExternal,
                        iconTint = colors.info,
                        value = safeBrowser?.label ?: T.s(R.string.st_nobrowser),
                        chevron = browsers.size > 1,
                        onClick = if (browsers.size > 1) ({ pickingBrowser = true }) else null
                    )
                }
                row("scanguard-open", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.st_open_sg),
                        subtitle = T.s(R.string.st_open_sg_d),
                        icon = AppleSymbols.QrCode,
                        iconTint = colors.accent,
                        chevron = true,
                        onClick = { com.teamtokito.tokito.security.ScanGuardActivity.open(context) }
                    )
                }
                row("scanguard-upi", Inset.iconInset) {
                    val activeLabel = upiApps.firstOrNull { it.packageName == defaultUpiPkg }?.label ?: T.s(R.string.st_ask_every)
                    InsetRow(
                        title = T.s(R.string.st_upi),
                        subtitle = T.s(R.string.st_upi_d),
                        icon = AppleSymbols.Bolt,
                        iconTint = colors.accent,
                        value = activeLabel,
                        chevron = true,
                        onClick = { pickingUpi = true }
                    )
                }
            }
        }

        if (showModels) {
            insetSection(
                key = "models",
                header = T.s(R.string.st_onphone),
                footer = T.s(R.string.st_onphone_f)
            ) {
                row("emails-hub", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.st_emails),
                        subtitle = T.s(R.string.st_gmail),
                        icon = AppleSymbols.Envelope,
                        iconTint = colors.accent,
                        chevron = true,
                        onClick = onOpenEmail
                    )
                }
                row("stt", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.st_speech),
                        subtitle = T.s(R.string.st_speech_d),
                        icon = AppleSymbols.Waveform,
                        iconTint = colors.info,
                        value = if (android.speech.SpeechRecognizer.isRecognitionAvailable(context)) T.s(R.string.st_speech_android) else T.s(R.string.st_unavailable)
                    )
                }
                row("llm-plus", Inset.iconInset) {
                    val dl by com.teamtokito.tokito.models.ModelDownloader.state.collectAsState()
                    var plusInstalled by remember(dl) { mutableStateOf(com.teamtokito.tokito.models.ModelCatalog.isInstalled(context, com.teamtokito.tokito.models.ModelCatalog.ID_GEMMA)) }
                    val running = dl as? com.teamtokito.tokito.models.DownloadState.Running
                    InsetRow(
                        title = T.s(R.string.st_plus),
                        subtitle = when {
                            running != null -> T.s(R.string.st_plus_cancel)
                            dl is com.teamtokito.tokito.models.DownloadState.Failed -> T.s(R.string.st_plus_failed)
                            plusInstalled -> T.s(R.string.st_plus_remove)
                            else -> T.s(R.string.st_plus_d)
                        },
                        icon = AppleSymbols.Waveform,
                        iconTint = colors.accent,
                        value = when {
                            running != null -> "${running.done * 100 / running.total}%"
                            plusInstalled -> T.s(R.string.st_plus_on)
                            else -> "2.5 GB"
                        },
                        onClick = {
                            val app = context.applicationContext as com.teamtokito.tokito.TokitoApp
                            when {
                                running != null -> com.teamtokito.tokito.models.ModelDownloader.cancel(context)
                                plusInstalled -> confirm = T.s(R.string.st_plus_q) to {
                                    com.teamtokito.tokito.models.ModelDownloader.delete(context)
                                    voiceScope.launch {
                                        app.extractionEngine?.let { it.unloadModel(); it.activeModelPath = com.teamtokito.tokito.models.ModelCatalog.getActiveModelPath(context) }
                                        plusInstalled = false
                                    }
                                    Unit
                                }
                                else -> com.teamtokito.tokito.models.ModelDownloader.start(context) {
                                    app.extractionEngine?.let { it.unloadModel(); it.activeModelPath = com.teamtokito.tokito.models.ModelCatalog.getActiveModelPath(context) }
                                }
                            }
                        }
                    )
                }
                row("tts", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.st_voice),
                        subtitle = "${activeVoice.name} · ${activeVoice.persona}",
                        icon = AppleSymbols.Speaker,
                        iconTint = colors.success,
                        value = activeVoice.name,
                        chevron = true,
                        onClick = { showVoiceSheet = true }
                    )
                }
            }
        }

        if (showStored) {
            val totalStored = counts.commitments + counts.tasks + counts.found + counts.known + counts.did + counts.messages
            insetSection(
                key = "stored",
                header = T.s(R.string.st_data)
            ) {
                row("stored-summary") {
                    InsetRow(
                        title = T.s(R.string.st_stored),
                        subtitle = if (showStoredDetails) T.s(R.string.st_tap_clear) else T.s(R.string.st_saved_items, totalStored),
                        onClick = { showStoredDetails = !showStoredDetails }
                    )
                }
                if (showStoredDetails) {
                    row("commitments") { InsetRow(title = T.s(R.string.st_need_you), value = "${counts.commitments}") }
                    row("tasks") { InsetRow(title = T.s(R.string.st_tasks), value = "${counts.tasks}") }
                    row("found") { StoredRow(T.s(R.string.st_notifs_found), counts.found) { confirm = T.s(R.string.st_notifs_q) to clear.found } }
                    row("known") { StoredRow(T.s(R.string.st_memories), counts.known) { confirm = T.s(R.string.st_memories_q) to clear.known } }
                    row("did") { StoredRow(T.s(R.string.st_actions), counts.did) { confirm = T.s(R.string.st_actions_q) to clear.did } }
                    row("messages") { StoredRow(T.s(R.string.ask_convs), counts.messages) { confirm = T.s(R.string.st_convs_q) to clear.messages } }
                }
            }
        }

        if (showErase) {
            insetSection(key = "erase") {
                row("erase") {
                    InsetRow(title = T.s(R.string.st_erase), destructive = true, onClick = {
                        if (!com.teamtokito.tokito.security.Rbac.require(context, com.teamtokito.tokito.security.Permission.ChangeSettings)) {
                            com.teamtokito.tokito.ui.components.Messages.show(T.s(R.string.rl_forbidden))
                        } else {
                            confirm = T.s(R.string.st_erase_q) to clear.everything
                        }
                    })
                }
            }
        }

        if (showAbout) {
            insetSection(key = "about", header = T.s(R.string.st_about)) {
                row("version") {
                    InsetRow(
                        title = "Tokito",
                        subtitle = T.s(R.string.st_assistant),
                        leading = {
                            TokitoLogo(
                                colors = colors,
                                modifier = Modifier.size(44.dp)
                            )
                        },
                        value = T.s(R.string.st_version, com.teamtokito.tokito.BuildConfig.VERSION_NAME)
                    )
                }
            }
        }
    }

    if (pickingUpi) {
        AlertDialog(
            onDismissRequest = { pickingUpi = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(T.s(R.string.st_upi), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    InsetRow(
                        title = T.s(R.string.st_ask_every),
                        onClick = {
                            com.teamtokito.tokito.security.UpiRouter.setPreferredUpiPackage(context, null)
                            defaultUpiPkg = null
                            haptics.tick()
                            pickingUpi = false
                        },
                        trailing = if (defaultUpiPkg == null) {
                            { androidx.compose.material3.Icon(AppleSymbols.Checkmark, contentDescription = T.s(R.string.c_selected), tint = colors.accent) }
                        } else null
                    )
                    upiApps.forEach { app ->
                        InsetRow(
                            title = app.label,
                            onClick = {
                                com.teamtokito.tokito.security.UpiRouter.setPreferredUpiPackage(context, app.packageName)
                                defaultUpiPkg = app.packageName
                                haptics.tick()
                                pickingUpi = false
                            },
                            trailing = if (app.packageName == defaultUpiPkg) {
                                { androidx.compose.material3.Icon(AppleSymbols.Checkmark, contentDescription = T.s(R.string.c_selected), tint = colors.accent) }
                            } else null
                        )
                    }
                    if (upiApps.isEmpty()) {
                        Text(
                            T.s(R.string.st_no_upi),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMid,
                            modifier = Modifier.padding(top = Space.s)
                        )
                    }
                }
            },
            confirmButton = { LinkButton(text = T.s(R.string.c_done), onClick = { pickingUpi = false }) }
        )
    }

    if (pickingBrowser) {
        AlertDialog(
            onDismissRequest = { pickingBrowser = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(T.s(R.string.st_open_in), style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    browsers.forEach { b ->
                        InsetRow(
                            title = b.label,
                            onClick = {
                                BrowserRouter.setPreferredBrowser(context, b.packageName)
                                safeBrowser = b
                                haptics.tick()
                                pickingBrowser = false
                            },
                            trailing = if (b.packageName == safeBrowser?.packageName) {
                                { androidx.compose.material3.Icon(AppleSymbols.Checkmark, contentDescription = T.s(R.string.c_selected), tint = colors.accent) }
                            } else null
                        )
                    }
                }
            },
            confirmButton = { LinkButton(text = T.s(R.string.c_done), onClick = { pickingBrowser = false }) }
        )
    }

    val pending = confirm
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(pending.first, style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = { Text(T.s(R.string.st_undone), style = MaterialTheme.typography.bodyMedium, color = colors.textMid) },
            confirmButton = {
                LinkButton(text = T.s(R.string.c_clear), color = colors.danger, style = MaterialTheme.typography.titleLarge, onClick = {
                    pending.second()
                    haptics.confirm()
                    confirm = null
                })
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirm = null }) }
        )
    }

    if (showVoiceSheet) {
        VoiceSelectionSheet(
            activeVoice = activeVoice,
            ttsEngine = ttsEngine,
            onDismiss = { showVoiceSheet = false },
            onSelectVoice = { voice ->
                VoiceManager.setActiveVoice(context, voice.id)
                ttsEngine?.applyVoice(voice)
                activeVoice = voice
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    reason: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    granted: Boolean,
    onAllow: () -> Unit
) {
    val colors = Tokito.colors
    InsetRow(
        title = title,
        subtitle = reason,
        icon = icon,
        iconTint = if (granted) colors.accent else colors.textMid,
        value = if (granted) T.s(R.string.c_on) else null,
        onClick = if (granted) null else onAllow,
        trailing = if (granted) null else { { LinkButton(text = T.s(R.string.c_allow), onClick = onAllow) } }
    )
}

@Composable
private fun StoredRow(title: String, count: Int, onClear: () -> Unit) {
    InsetRow(
        title = title,
        value = "$count",
        enabled = count > 0,
        onClick = if (count > 0) onClear else null
    )
}

private fun lockTimingOptions(): List<Pair<Long, String>> = listOf(
    0L to T.s(R.string.st_immediately),
    60_000L to T.s(R.string.st_after1),
    300_000L to T.s(R.string.st_after5),
    900_000L to T.s(R.string.st_after15)
)

private fun lockAfterLabel(ms: Long): String =
    lockTimingOptions().firstOrNull { it.first == ms }?.second
        ?: if (ms <= 0L) T.s(R.string.st_immediately) else T.s(R.string.st_afterN, ms / 60_000L)

@Composable
private fun AppleUpDownChevrons(tint: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val up = Path().apply {
            moveTo(w * 0.24f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.76f, h * 0.36f)
        }
        val down = Path().apply {
            moveTo(w * 0.24f, h * 0.64f)
            lineTo(w * 0.50f, h * 0.86f)
            lineTo(w * 0.76f, h * 0.64f)
        }
        drawPath(up, tint, style = stroke)
        drawPath(down, tint, style = stroke)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VoiceSelectionSheet(
    activeVoice: VoiceModel,
    ttsEngine: TtsEngine?,
    onDismiss: () -> Unit,
    onSelectVoice: (VoiceModel) -> Unit
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val voices = remember { VoiceManager.voices }
    var previewingVoiceId by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = {
            ttsEngine?.stop()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = colors.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(colors.fill, RoundedCornerShape(2.dp))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.l)
        ) {
            Text(
                T.s(R.string.st_voice_models),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textHigh
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                T.s(R.string.st_voice_system_d),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid
            )
            Spacer(Modifier.height(Space.m))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .animateContentSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                voices.forEach { voice ->
                    val isSelected = voice.id == activeVoice.id
                    val isPreviewing = previewingVoiceId == voice.id && ttsEngine?.isSpeaking == true

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Space.fieldRadius))
                            .background(if (isSelected) colors.accentWash else colors.cardTranslucent)
                            .border(
                                width = if (isSelected) 1.dp else 0.75.dp,
                                color = if (isSelected) colors.accent else colors.cardBorder,
                                shape = RoundedCornerShape(Space.fieldRadius)
                            )
                            .clickable {
                                haptics.confirm()
                                onSelectVoice(voice)
                                previewingVoiceId = voice.id
                                ttsEngine?.previewVoice(voice) {
                                    previewingVoiceId = null
                                }
                            }
                            .padding(horizontal = Space.m, vertical = Space.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    voice.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textHigh
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) colors.accentFill else colors.fill)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        voice.persona,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) colors.onAccent else colors.textMid
                                    )
                                }
                                if (voice.isRecommended) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.accentTint)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            T.s(R.string.c_default),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accentText
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                voice.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMid
                            )
                        }

                        Spacer(Modifier.width(Space.s))

                        IconButton(
                            onClick = {
                                if (isPreviewing) {
                                    ttsEngine.stop()
                                    previewingVoiceId = null
                                } else {
                                    previewingVoiceId = voice.id
                                    haptics.tick()
                                    ttsEngine?.previewVoice(voice) {
                                        previewingVoiceId = null
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isPreviewing) AppleSymbols.Speaker else AppleSymbols.PlayFill,
                                contentDescription = T.s(R.string.st_preview, voice.name),
                                tint = if (isSelected) colors.accent else colors.textMid
                            )
                        }

                        if (isSelected) {
                            Icon(
                                AppleSymbols.CheckCircle,
                                contentDescription = T.s(R.string.st_active_voice),
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturePreference(title: String, key: String) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("tokito_prefs", 0)
    var enabled by remember(key) { mutableStateOf(prefs.getBoolean(key, true)) }
    InsetRow(title = title, trailing = {
        SquishSwitch(
            checked = enabled,
            onCheckedChange = {
                if (!com.teamtokito.tokito.security.Rbac.require(context, com.teamtokito.tokito.security.Permission.ChangeSettings)) {
                    com.teamtokito.tokito.ui.components.Messages.show(T.s(R.string.rl_forbidden))
                } else {
                    prefs.edit().putBoolean(key, it).apply()
                    enabled = it
                }
            },
            modifier = Modifier.semantics { contentDescription = title }
        )
    })
}
