package com.teamtokito.tokito.ui.screens

import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.teamtokito.tokito.R
import com.teamtokito.tokito.automation.PermissionChecker
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.net.DnsGuardService
import com.teamtokito.tokito.security.BrowserRouter
import com.teamtokito.tokito.ui.T
import com.teamtokito.tokito.ui.components.ActivityRingMetric
import com.teamtokito.tokito.ui.components.AppMenuButton
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.CommitmentRow
import com.teamtokito.tokito.ui.components.CommitmentTextInset
import com.teamtokito.tokito.ui.components.HeaderStyle
import com.teamtokito.tokito.ui.components.IconWell
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SwipeAction
import com.teamtokito.tokito.ui.components.SwipeActionBox
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.skeletonSection
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoColors
import com.teamtokito.tokito.ui.theme.metricNumber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Today: what needs you, then whether this phone is protected. */
@Composable
fun TodayScreen(
    events: List<CapturedEvent>,
    onDone: (CapturedEvent) -> Unit,
    onOpenUrgent: () -> Unit = {},
    onOpenProtection: () -> Unit = {},
    onOpenAsk: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    loading: Boolean = false
) {
    val context = LocalContext.current
    val (capture, access) = rememberCaptureHealth()
    val now = rememberMinute()
    val today = remember(now) { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date()) }
    val (urgent, rest) = remember(events) { partitionUrgentEvents(events) }
    val sourceNames = rememberSourceAppNames(events)
    var checksLinks by remember { mutableStateOf(BrowserRouter.isLinkOpener(context)) }
    var webOn by remember { mutableStateOf(DnsGuardService.isOn(context)) }
    val prefs = remember { context.getSharedPreferences("tokito_prefs", 0) }
    var checksMessages by remember { mutableStateOf(prefs.getBoolean("check_notification_links", true)) }
    LifecycleResumeEffect(context) {
        checksLinks = BrowserRouter.isLinkOpener(context)
        webOn = DnsGuardService.isOn(context)
        checksMessages = prefs.getBoolean("check_notification_links", true)
        onPauseOrDispose { }
    }
    val linkRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        checksLinks = BrowserRouter.isLinkOpener(context)
    }

    val sUrgent = stringResource(R.string.c_urgent)
    val sComing = stringResource(R.string.td_coming)
    val sNeeds = stringResource(R.string.td_needs)
    val sSeeAll = stringResource(R.string.lb_see_all)
    val sProtection = stringResource(R.string.td_protection)
    val sOn = stringResource(R.string.c_on)
    val sOff = stringResource(R.string.c_off)
    LargeTitleScaffold(
        title = stringResource(R.string.tab_today),
        subtitle = {
            Text(
                if (loading || events.isEmpty()) today else today + " · " + T.s(R.string.td_need_you, events.size),
                style = MaterialTheme.typography.bodyMedium.metricNumber(),
                color = Tokito.colors.textMid
            )
        },
        actions = { AppMenuButton() }
    ) {
        if (loading) {
            skeletonSection("today-loading", rows = 3)
            return@LargeTitleScaffold
        }

        if (!capture || !access) {
            item(key = "setup") {
                TodayCard(
                    icon = AppleSymbols.Bell,
                    title = stringResource(if (!capture) R.string.td_resume else R.string.td_find),
                    message = stringResource(if (!capture) R.string.td_m_resume else R.string.td_m_access)
                ) {
                    PrimaryButton(
                        text = stringResource(if (!capture) R.string.td_open_settings else R.string.td_allow_access),
                        onClick = {
                            if (!capture) onOpenSettings()
                            else PermissionChecker.openSettingsSafely(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        }
                    )
                }
            }
        } else if (events.isEmpty()) {
            item(key = "empty") {
                TodayCard(
                    icon = AppleSymbols.CheckCircle,
                    title = stringResource(R.string.td_caught_up),
                    message = stringResource(R.string.td_m_new)
                ) {
                    SecondaryButton(text = stringResource(R.string.c_ask_tokito), icon = AppleSymbols.ChatBubble, onClick = onOpenAsk)
                }
            }
        }

        commitmentSection("urgent", sUrgent, urgent, sourceNames, onDone, headerAction = sSeeAll to onOpenUrgent)
        commitmentSection("coming-up", if (urgent.isEmpty()) sNeeds else sComing, rest, sourceNames, onDone)

        insetSection(key = "protection", header = sProtection, headerStyle = HeaderStyle.Prominent) {
            row("links", Inset.iconInset) {
                StatusRow(stringResource(R.string.pm_links), AppleSymbols.OpenExternal, checksLinks, sOn, sOff) {
                    linkRole.launch(if (checksLinks) BrowserRouter.defaultAppsSettingsIntent() else BrowserRouter.becomeLinkOpenerIntent(context))
                }
            }
            row("web", Inset.iconInset) {
                StatusRow(stringResource(R.string.dns_title), AppleSymbols.Globe, webOn, sOn, sOff, onOpenSettings)
            }
            row("scam", Inset.iconInset) {
                StatusRow(stringResource(R.string.td_scam), AppleSymbols.ShieldCheck, checksMessages && access, sOn, sOff) {
                    when {
                        !access -> PermissionChecker.openSettingsSafely(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        !checksMessages -> onOpenSettings()
                        else -> onOpenProtection()
                    }
                }
            }
        }
    }
}

/** One protection: its name, whether it is on, and a tap to change it. */
@Composable
private fun StatusRow(title: String, icon: ImageVector, on: Boolean, onText: String, offText: String, onClick: () -> Unit) {
    val colors = Tokito.colors
    InsetRow(
        title = title,
        icon = icon,
        iconTint = if (on) colors.success else colors.textMid,
        value = if (on) onText else offText,
        valueColor = if (on) colors.success else colors.textMid,
        chevron = true,
        onClick = onClick
    )
}

/** The one thing Today has to say when there is no list to show. */
@Composable
private fun TodayCard(icon: ImageVector, title: String, message: String, action: @Composable () -> Unit) {
    val colors = Tokito.colors
    TranslucentCard(modifier = Modifier.padding(horizontal = Space.gutter).padding(top = Space.s), padding = PaddingValues(Space.xl)) {
        IconWell(icon, colors.accent, size = 48.dp)
        Spacer(Modifier.height(Space.l))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
        Spacer(Modifier.height(Space.xs))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
        Spacer(Modifier.height(Space.l))
        action()
    }
}

internal fun LazyListScope.commitmentSection(
    key: String,
    header: String,
    events: List<CapturedEvent>,
    sourceNames: Map<Int, String>,
    onDone: (CapturedEvent) -> Unit,
    headerStyle: HeaderStyle = HeaderStyle.Prominent,
    headerAction: Pair<String, () -> Unit>? = null
) {
    insetSection(key = key, header = header, headerStyle = headerStyle, headerAction = headerAction) {
        rows(events, key = { it.id }, separatorInset = CommitmentTextInset) { event ->
            SwipeActionBox(
                startAction = SwipeAction(
                    label = T.s(R.string.c_done),
                    icon = AppleSymbols.CheckCircle,
                    tint = Tokito.colors.success,
                    removes = true,
                    onCommit = { onDone(event) }
                )
            ) {
                CommitmentRow(event = event, sourceName = sourceNames[event.id].orEmpty(), onDone = { onDone(event) })
            }
        }
    }
}

internal fun partitionUrgentEvents(events: List<CapturedEvent>): Pair<List<CapturedEvent>, List<CapturedEvent>> =
    events.partition { it.urgency.equals("high", ignoreCase = true) }

internal fun filterUrgentEvents(
    events: List<CapturedEvent>,
    query: String,
    sourceNames: Map<Int, String>
): List<CapturedEvent> {
    val q = query.trim()
    if (q.isEmpty()) return events
    return events.filter { event ->
        listOfNotNull(
            event.extractedWhat,
            event.extractedWho,
            event.extractedWhen,
            event.category,
            event.rawText,
            sourceNames[event.id]
        ).any { field -> field.contains(q, ignoreCase = true) }
    }
}

@Composable
internal fun rememberCaptureHealth(): Pair<Boolean, Boolean> {
    val context = LocalContext.current
    var capture by remember {
        androidx.compose.runtime.mutableStateOf(
            context.getSharedPreferences("tokito_prefs", 0).getBoolean("watch_deadlines", true)
        )
    }
    var access by remember {
        androidx.compose.runtime.mutableStateOf(
            com.teamtokito.tokito.automation.PermissionChecker.hasNotificationListenerPermission(context)
        )
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(context) {
        capture = context.getSharedPreferences("tokito_prefs", 0).getBoolean("watch_deadlines", true)
        access = com.teamtokito.tokito.automation.PermissionChecker.hasNotificationListenerPermission(context)
        onPauseOrDispose { }
    }
    return capture to access
}

@Composable
internal fun rememberSourceAppNames(events: List<CapturedEvent>): Map<Int, String> {
    val context = LocalContext.current
    val initial = remember(events) {
        buildMap {
            events.forEach { e ->
                cachedAppLabel(e.sourceApp)?.let { put(e.id, it) }
            }
        }
    }
    val resolved by androidx.compose.runtime.produceState(initial, events) {
        val uncached = events.any { cachedAppLabel(it.sourceApp) == null }
        if (!uncached) {
            value = initial
            return@produceState
        }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val names = events.map { it.sourceApp }.distinct().associateWith { appLabel(context, it) }
            events.associate { it.id to names.getValue(it.sourceApp) }
        }
    }
    return resolved
}

/**
 * Computes real Today's Activity ring metrics from actual handled actions and pending commitments,
 * avoiding synthetic minimum targets like 5 or 3 when counts are zero.
 */
internal fun buildTodayActivityMetrics(
    handledCount: Int,
    pendingCount: Int,
    urgentCount: Int,
    colors: TokitoColors
): List<ActivityRingMetric> {
    val safeHandled = handledCount.coerceAtLeast(0)
    val safePending = pendingCount.coerceAtLeast(0)
    val safeUrgent = urgentCount.coerceIn(0, safePending)
    val totalWorkload = safeHandled + safePending
    return listOf(
        ActivityRingMetric(
            labelRes = R.string.lr_handled,
            current = safeHandled,
            target = totalWorkload,
            color = colors.success
        ),
        ActivityRingMetric(
            labelRes = R.string.td_pending,
            current = safePending,
            target = totalWorkload,
            color = colors.accent
        ),
        ActivityRingMetric(
            labelRes = R.string.c_urgent,
            current = safeUrgent,
            target = safePending,
            color = colors.danger
        )
    )
}

