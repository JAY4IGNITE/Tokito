package com.teamtokito.tokito.ui.screens

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import com.teamtokito.tokito.ui.components.appear
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teamtokito.tokito.automation.PermissionChecker
import com.teamtokito.tokito.security.BrowserRouter
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito

/**
 * First run. One grouped list of what Tokito needs and why, each row turning from androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_allow) to androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_on)
 * in place as the grant lands (with a confirm haptic on that frame). Continue unlocks once the
 * three required grants are in; "Not now" lets someone look around first.
 */
@Composable
fun PermissionsOnboardingScreen(
    onAllPermissionsGranted: () -> Unit
) {
    val context = LocalContext.current

    var hasNotification by remember { mutableStateOf(PermissionChecker.hasNotificationListenerPermission(context)) }
    // Optional here, but required on Android 13+ for reminders and LinkGuard alerts.
    var hasPostNotifications by remember { mutableStateOf(PermissionChecker.hasPostNotificationsPermission(context)) }
    var checksLinks by remember { mutableStateOf(BrowserRouter.isLinkOpener(context)) }
    var hasContacts by remember { mutableStateOf(PermissionChecker.isGranted(context, Manifest.permission.READ_CONTACTS)) }
    var hasCalendar by remember { mutableStateOf(PermissionChecker.isGranted(context, Manifest.permission.READ_CALENDAR)) }

    fun refresh() {
        hasNotification = PermissionChecker.hasNotificationListenerPermission(context)
        hasPostNotifications = PermissionChecker.hasPostNotificationsPermission(context)
        checksLinks = BrowserRouter.isLinkOpener(context)
        hasContacts = PermissionChecker.isGranted(context, Manifest.permission.READ_CONTACTS)
        hasCalendar = PermissionChecker.isGranted(context, Manifest.permission.READ_CALENDAR)
    }

    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCalendar = it }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasContacts = it }
    val postLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPostNotifications = it }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    // Listener and accessibility grants happen in system Settings; re-check on return.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }



    val ready = hasNotification


    val colors = Tokito.colors

    val s_pm_notif_h = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_notif_h)
    val s_pm_notif_f = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_notif_f)
    val s_pm_opt_h = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_opt_h)
    val s_pm_opt_f = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_opt_f)
    LargeTitleScaffold(
        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_title),
        subtitle = {
            LargeTitleSubtitle(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_sub))
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.glassFallback.copy(alpha = 0.94f))
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.m, bottom = Space.s),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PrimaryButton(
                        text = if (ready) androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_continue) else androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_limited),
                        enabled = true,
                        onClick = {
                            refresh()
                            onAllPermissionsGranted()
                        }
                    )
                    Spacer(Modifier.height(Space.xs))

                }
            }
        }
    ) {
        item(key = "permissions-hero") {
            Box(Modifier.fillMaxWidth().padding(vertical = Space.l), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .appear(0)
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppleSymbols.Shield, contentDescription = null, tint = colors.accent, modifier = Modifier.size(36.dp))
                }
            }
        }
        insetSection(
            key = "required",
            header = s_pm_notif_h,
            footer = s_pm_notif_f
        ) {
            row("listener", Inset.iconInset) {
                GrantRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_na_t), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_na_d), AppleSymbols.Bell, hasNotification) {
                    PermissionChecker.openSettingsSafely(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                }
            }
        }
        insetSection(
            key = "optional",
            header = s_pm_opt_h,
            footer = s_pm_opt_f
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                row("post", Inset.iconInset) {
                    GrantRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_show_n), null, AppleSymbols.Bell, hasPostNotifications) {
                        postLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            row("contacts", Inset.iconInset) {
                GrantRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_contacts), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_contacts_d), AppleSymbols.Person, hasContacts) {
                    contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            }
            row("calendar", Inset.iconInset) {
                GrantRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_cal), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_cal_d), AppleSymbols.Bell, hasCalendar) {
                    calendarLauncher.launch(Manifest.permission.READ_CALENDAR)
                }
            }
            row("links", Inset.iconInset) {
                GrantRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_links), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.pm_links_d), AppleSymbols.Shield, checksLinks) {
                    roleLauncher.launch(BrowserRouter.becomeLinkOpenerIntent(context))
                }
            }
        }
    }
}

/** A grant: what it is, why, and androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_allow) that becomes androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_on) where it was tapped. */
@Composable
private fun GrantRow(title: String, reason: String?, icon: ImageVector, granted: Boolean, onAllow: () -> Unit) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var wasGranted by remember { mutableStateOf(granted) }
    LaunchedEffect(granted) {
        if (granted && !wasGranted) haptics.confirm()
        wasGranted = granted
    }
    InsetRow(
        title = title,
        subtitle = reason,
        icon = icon,
        iconTint = if (granted) colors.success else colors.accent,
        onClick = if (granted) null else onAllow,
        trailing = {
            Box(
                modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = Space.touch),
                contentAlignment = Alignment.CenterEnd
            ) {
                AnimatedContent(
                    targetState = granted,
                    transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade(120)) },
                    label = "grant"
                ) { on ->
                    if (on) {
                        Text(
                            androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_on),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.success
                        )
                    } else {
                        LinkButton(text = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_allow), onClick = onAllow)
                    }
                }
            }
        }
    )
}
