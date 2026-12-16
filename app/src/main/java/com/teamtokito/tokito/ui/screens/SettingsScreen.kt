package com.teamtokito.tokito.ui.screens

import androidx.compose.ui.semantics.*
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.teamtokito.tokito.security.SafeBrowsingClient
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
    onOpenModels: () -> Unit,
    onOpenEmail: () -> Unit = {},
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
    val mic = remember(refresh) { PermissionChecker.hasMicPermission(context) }
    val calendar = remember(refresh) { PermissionChecker.isGranted(context, android.Manifest.permission.WRITE_CALENDAR) }
    val linkOpener = remember(refresh) { BrowserRouter.isLinkOpener(context) }
    val browsers = remember(refresh) { BrowserRouter.installedBrowsers(context) }
    var safeBrowser by remember(refresh) { mutableStateOf(BrowserRouter.preferredBrowser(context)) }
    val upiApps = remember(refresh) { com.teamtokito.tokito.security.UpiRouter.installedUpiApps(context) }
    var defaultUpiPkg by remember(refresh) { mutableStateOf(com.teamtokito.tokito.security.UpiRouter.preferredUpiPackage(context)) }
    var pickingUpi by remember { mutableStateOf(false) }
    val activeModelName = remember(refresh) {
        val activeId = com.teamtokito.tokito.models.ModelCatalog.getActiveModelId(context)
        com.teamtokito.tokito.models.ModelCatalog.getModelById(activeId)?.name ?: "Rule-Based Regex"
    }
    var pickingBrowser by remember { mutableStateOf(false) }
    var showStoredDetails by remember { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }

    fun openAppInfo() {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open app settings", Toast.LENGTH_SHORT).show()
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

    LargeTitleScaffold(
        title = "Settings",
        onBack = onBack
    ) {
        item(key = "settings-search") {
            SearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search settings",
                modifier = Modifier.padding(horizontal = Space.gutter).padding(top = Space.xs, bottom = Space.xs)
            )
        }

        if (matches("profile", "personal", "details", "id", "autofill", "backup", "appearance", "theme", "glass", "liquid", "font")) {
            insetSection(key = "profile") {
                if (matches("profile", "local account", profileName.orEmpty())) {
                    row("profile", separatorInset = Inset.iconInset) {
                        InsetRow(
                            title = profileName?.takeIf { it.isNotBlank() } ?: "Personal Profile",
                            subtitle = com.teamtokito.tokito.account.SessionManager.auth?.currentUser?.takeIf { it.isEmailVerified }?.email ?: "Guest · On this phone",
                            leading = { Avatar(initial = profileName, size = 44.dp, fallback = AppleSymbols.Person) }
                        )
                    }
                }
                if (matches("appearance", "theme", "liquid glass", "glass", "dark", "oled", "font", "color")) {
                    row("appearance", separatorInset = Inset.iconInset) {
                        InsetRow(
                            title = "Appearance & Liquid Glass",
                            subtitle = "${themeConfig.themeMode.label} · ${if (themeConfig.glass.globalEnabled) "Glass On" else "Solid"}",
                            icon = AppleSymbols.Appearance,
                            iconTint = colors.accent,
                            value = themeConfig.themeMode.label,
                            chevron = true,
                            onClick = onOpenAppearance
                        )
                    }
                }
                if (matches("personal", "details", "id", "documents", "autofill")) {
                    row("personal", separatorInset = Inset.iconInset) {
                        InsetRow(
                            title = "Personal details",
                            subtitle = "ID documents and details for autofill",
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
                            title = "Backup",
                            subtitle = "End-to-end encrypted",
                            icon = AppleSymbols.Cloud,
                            iconTint = colors.info,
                            value = when {
                                !com.teamtokito.tokito.account.Backend.isConfigured -> "Unavailable"
                                !com.teamtokito.tokito.account.SessionManager.verified -> "Sign in"
                                last == 0L -> "Never"
                                else -> relativeTime(last)
                            },
                            chevron = true,
                            onClick = onOpenBackup
                        )
                    }
                }
            }
        }

        val showSecurity = matches("security", "app lock", "lock", "fingerprint", "biometric", "timer")
        val showAccess = matches("access", "notifications", "microphone", "calendar", "permissions")
        val showLinks = matches("links", "linkguard", "scanguard", "qr", "upi", "payment", "browser", "safe browsing", "google")
        val showModels = matches("on this phone", "language model", "llm", "listening", "voice", "tts", "stt", activeModelName, "email", "gmail", "outlook", "mail")
        val showStored = matches("stored", "clear", "commitments", "tasks", "found", "knows", "did", "conversation")
        val showErase = matches("erase", "delete", "reset", "wipe")
        val showAbout = matches("about", "tokito", "version", "sentinel")
        val showProfile = matches("profile", "personal", "details", "id", "autofill", "backup", "appearance", "theme", "glass", "liquid", "font")

        if (q.isNotEmpty() && !showProfile && !showSecurity && !showAccess && !showLinks && !showModels && !showStored && !showErase && !showAbout) {
            item(key = "settings-empty") {
                EmptyState(
                    icon = AppleSymbols.Search,
                    title = "No matching settings",
                    message = "Nothing in Settings matches \"$searchQuery\"."
                )
            }
        }

        if (showSecurity) {
            insetSection(
                key = "security",
                header = "Security"
            ) {
                row("applock", Inset.iconInset) {
                    InsetRow(
                        title = "App lock",
                        icon = AppleSymbols.Lock,
                        iconTint = colors.accent,
                        enabled = lockAvailable,
                        trailing = {
                            SquishSwitch(
                                checked = appLock,
                                enabled = lockAvailable,
                                onCheckedChange = { on ->
                                    AppLock.setEnabled(context, on)
                                    appLock = on
                                }
                            )
                        }
                    )
                }
                if (appLock) {
                    row("lockafter", Inset.iconInset) {
                        InsetRow(
                            title = "Lock",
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
                                        LockTimingOptions.forEachIndexed { index, (ms, label) ->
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
                                                            contentDescription = "Selected",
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
                                            if (index < LockTimingOptions.lastIndex) {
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
            insetSection(key = "capture", header = "Capture") {
                row("deadlines", Inset.iconInset) { CapturePreference("Find commitments", "watch_deadlines") }
            }
            insetSection(
                key = "access",
                header = "Access"
            ) {
                row("listener", Inset.iconInset) {
                    PermissionRow("Notifications", "Read what arrives, to find things you need to do", AppleSymbols.Bell, listener) {
                        PermissionChecker.openSettingsSafely(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    }
                }
                row("mic", Inset.iconInset) {
                    PermissionRow("Microphone", "Hear you when you tap the mic", AppleSymbols.Mic, mic) { request(android.Manifest.permission.RECORD_AUDIO) }
                }
                row("calendar", Inset.iconInset) {
                    PermissionRow("Calendar", "Add what it finds to your calendar", AppleSymbols.Calendar, calendar) { request(android.Manifest.permission.WRITE_CALENDAR) }
                }
            }
        }

        if (showLinks) {
            insetSection(
                key = "links",
                header = "Links",
                footer = if (SafeBrowsingClient.isConfigured)
                    "Tokito checks links it opens locally and may send URLs to Google Safe Browsing when online."
                else "Tokito checks links it opens on this device. Google Safe Browsing is unavailable."
            ) {
                row("notificationLinks", Inset.iconInset) {
                    CapturePreference("Check links in notifications", "check_notification_links")
                }
                row("guard", Inset.iconInset) {
                    InsetRow(
                        title = "Check links before they open",
                        icon = AppleSymbols.Shield,
                        iconTint = if (linkOpener) colors.accent else colors.textMid,
                        value = if (linkOpener) "On" else null,
                        onClick = {
                            roleLauncher.launch(
                                if (linkOpener) BrowserRouter.defaultAppsSettingsIntent() else BrowserRouter.becomeLinkOpenerIntent(context)
                            )
                        },
                        trailing = if (linkOpener) null else {
                            { LinkButton(text = "Turn on", onClick = { roleLauncher.launch(BrowserRouter.becomeLinkOpenerIntent(context)) }) }
                        }
                    )
                }
                row("browser", Inset.iconInset) {
                    InsetRow(
                        title = "Open safe links in",
                        icon = AppleSymbols.OpenExternal,
                        iconTint = colors.info,
                        value = safeBrowser?.label ?: "No browser found",
                        chevron = browsers.size > 1,
                        onClick = if (browsers.size > 1) ({ pickingBrowser = true }) else null
                    )
                }
                row("google", Inset.iconInset) {
                    InsetRow(
                        title = "Google Safe Browsing",
                        icon = AppleSymbols.Globe,
                        iconTint = colors.success,
                        value = if (SafeBrowsingClient.isConfigured) "On" else "Not set up"
                    )
                }
                row("scanguard-open", Inset.iconInset) {
                    InsetRow(
                        title = "Open ScanGuard scanner",
                        subtitle = "Scan QR codes safely, block malicious links, launch UPI",
                        icon = AppleSymbols.QrCode,
                        iconTint = colors.accent,
                        chevron = true,
                        onClick = { com.teamtokito.tokito.security.ScanGuardActivity.open(context) }
                    )
                }
                row("scanguard-upi", Inset.iconInset) {
                    val activeLabel = upiApps.firstOrNull { it.packageName == defaultUpiPkg }?.label ?: "Ask every time"
                    InsetRow(
                        title = "Default UPI payment app",
                        subtitle = "Used directly after verifying a UPI QR",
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
                header = "On this phone",
                footer = "Downloaded language models run on this phone."
            ) {
                row("llm", Inset.iconInset) {
                    InsetRow(
                        title = "AI models",
                        subtitle = "Choose or download offline models",
                        icon = AppleSymbols.Cpu,
                        iconTint = colors.accent,
                        value = activeModelName,
                        chevron = true,
                        onClick = onOpenModels
                    )
                }
                row("emails-hub", Inset.iconInset) {
                    InsetRow(
                        title = "Connected emails",
                        subtitle = "Gmail & Outlook on this phone",
                        icon = AppleSymbols.Envelope,
                        iconTint = colors.accent,
                        chevron = true,
                        onClick = onOpenEmail
                    )
                }
                row("stt", Inset.iconInset) {
                    InsetRow(
                        title = "Speech recognition",
                        subtitle = "Android speech services may use a network connection.",
                        icon = AppleSymbols.Waveform,
                        iconTint = colors.info,
                        value = if (android.speech.SpeechRecognizer.isRecognitionAvailable(context)) "Android" else "Unavailable"
                    )
                }
                row("tts", Inset.iconInset) {
                    InsetRow(
                        title = "Assistant voice",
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
                header = "Data & storage"
            ) {
                row("stored-summary") {
                    InsetRow(
                        title = "Stored on this phone",
                        subtitle = if (showStoredDetails) "Tap a row to clear" else "$totalStored saved items",
                        onClick = { showStoredDetails = !showStoredDetails }
                    )
                }
                if (showStoredDetails) {
                    row("commitments") { InsetRow(title = "Things that need you", value = "${counts.commitments}") }
                    row("tasks") { InsetRow(title = "Tasks and reminders", value = "${counts.tasks}") }
                    row("found") { StoredRow("Notifications found", counts.found) { confirm = "Clear notifications found?" to clear.found } }
                    row("known") { StoredRow("Saved memories", counts.known) { confirm = "Clear saved memories?" to clear.known } }
                    row("did") { StoredRow("Action history", counts.did) { confirm = "Clear action history?" to clear.did } }
                    row("messages") { StoredRow("Conversations", counts.messages) { confirm = "Clear conversations?" to clear.messages } }
                }
            }
        }

        if (showErase) {
            insetSection(key = "erase") {
                row("erase") {
                    InsetRow(title = "Erase all data", destructive = true, onClick = { confirm = "Erase all data?" to clear.everything })
                }
            }
        }

        if (showAbout) {
            insetSection(key = "about", header = "About") {
                row("version") {
                    InsetRow(
                        title = "Tokito",
                        subtitle = "Your personal assistant",
                        leading = {
                            TokitoLogo(
                                colors = colors,
                                modifier = Modifier.size(44.dp)
                            )
                        },
                        value = "Version ${com.teamtokito.tokito.BuildConfig.VERSION_NAME}"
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
            title = { Text("Default UPI payment app", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = {
                Column {
                    InsetRow(
                        title = "Ask every time",
                        onClick = {
                            com.teamtokito.tokito.security.UpiRouter.setPreferredUpiPackage(context, null)
                            defaultUpiPkg = null
                            haptics.tick()
                            pickingUpi = false
                        },
                        trailing = if (defaultUpiPkg == null) {
                            { androidx.compose.material3.Icon(AppleSymbols.Checkmark, contentDescription = "Selected", tint = colors.accent) }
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
                                { androidx.compose.material3.Icon(AppleSymbols.Checkmark, contentDescription = "Selected", tint = colors.accent) }
                            } else null
                        )
                    }
                    if (upiApps.isEmpty()) {
                        Text(
                            "No UPI app (PhonePe, Google Pay, Paytm, BHIM) detected yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMid,
                            modifier = Modifier.padding(top = Space.s)
                        )
                    }
                }
            },
            confirmButton = { LinkButton(text = "Done", onClick = { pickingUpi = false }) }
        )
    }

    if (pickingBrowser) {
        AlertDialog(
            onDismissRequest = { pickingBrowser = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text("Open safe links in", style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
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
                                { androidx.compose.material3.Icon(AppleSymbols.Checkmark, contentDescription = "Selected", tint = colors.accent) }
                            } else null
                        )
                    }
                }
            },
            confirmButton = { LinkButton(text = "Done", onClick = { pickingBrowser = false }) }
        )
    }

    val pending = confirm
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(pending.first, style = MaterialTheme.typography.titleLarge, color = colors.textHigh) },
            text = { Text("This can't be undone.", style = MaterialTheme.typography.bodyMedium, color = colors.textMid) },
            confirmButton = {
                LinkButton(text = "Clear", color = colors.danger, style = MaterialTheme.typography.titleLarge, onClick = {
                    pending.second()
                    haptics.confirm()
                    confirm = null
                })
            },
            dismissButton = { LinkButton(text = "Cancel", onClick = { confirm = null }) }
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
        value = if (granted) "On" else null,
        onClick = if (granted) null else onAllow,
        trailing = if (granted) null else { { LinkButton(text = "Allow", onClick = onAllow) } }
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

private val LockTimingOptions = listOf(
    0L to "Immediately",
    60_000L to "After 1 minute",
    300_000L to "After 5 minutes",
    900_000L to "After 15 minutes"
)

private fun lockAfterLabel(ms: Long): String =
    LockTimingOptions.firstOrNull { it.first == ms }?.second
        ?: if (ms <= 0L) "Immediately" else "After ${ms / 60_000L} minutes"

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
                "Voice Models",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textHigh
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                "Choose Tokito's speaking persona (inspired by ChatGPT & Claude). Tap the speaker to hear a preview.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMid
            )
            Spacer(Modifier.height(Space.m))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                voices.forEach { voice ->
                    val isSelected = voice.id == activeVoice.id
                    val isPreviewing = previewingVoiceId == voice.id && ttsEngine?.isSpeaking == true

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) colors.accentWash else colors.surfaceRaised)
                            .border(
                                width = if (isSelected) 1.dp else 0.5.dp,
                                color = if (isSelected) colors.accent else colors.separator,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                haptics.confirm()
                                onSelectVoice(voice)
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
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) colors.accent else colors.fill)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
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
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.accent.copy(alpha = 0.15f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            "Default",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent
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

                        // Audio preview button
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
                                contentDescription = "Preview ${voice.name}",
                                tint = if (isSelected) colors.accent else colors.textMid
                            )
                        }

                        if (isSelected) {
                            Icon(
                                AppleSymbols.CheckCircle,
                                contentDescription = "Active voice",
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
    val prefs = LocalContext.current.getSharedPreferences("tokito_prefs", 0)
    var enabled by remember(key) { mutableStateOf(prefs.getBoolean(key, true)) }
    InsetRow(title = title, trailing = {
        SquishSwitch(
            checked = enabled,
            onCheckedChange = {
                prefs.edit().putBoolean(key, it).apply()
                enabled = it
            },
            modifier = Modifier.semantics { contentDescription = title }
        )
    })
}
