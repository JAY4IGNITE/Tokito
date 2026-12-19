package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.AutomationHistory
import com.teamtokito.tokito.ui.components.ActivityRingMetric
import com.teamtokito.tokito.ui.components.AppMenuButton
import com.teamtokito.tokito.ui.components.AppleActivityCard
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.CommitmentRow
import com.teamtokito.tokito.ui.components.CommitmentTextInset
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.HeaderStyle
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.NotificationStack
import com.teamtokito.tokito.ui.components.NotificationStackItem
import com.teamtokito.tokito.ui.components.SegmentedTabs
import com.teamtokito.tokito.ui.components.ShortcutPillTile
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SwipeAction
import com.teamtokito.tokito.ui.components.SwipeActionBox
import com.teamtokito.tokito.ui.components.UrgentBadge
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.skeletonSection
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoColors
import com.teamtokito.tokito.ui.theme.metricNumber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/**
 * Today: what needs your attention and what Tokito handled for you.
 */
@Composable
fun TodayScreen(
    events: List<CapturedEvent>,
    onDone: (CapturedEvent) -> Unit,
    onOpenUrgent: () -> Unit = {},
    onOpenAsk: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    loading: Boolean = false
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val listState = rememberLazyListState()
    val (capture, access) = rememberCaptureHealth()
    val now = rememberMinute()
    val today = remember(now) { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date()) }
    val (urgent, rest) = remember(events) { partitionUrgentEvents(events) }
    val sourceNames = rememberSourceAppNames(events)
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }

    val sUrgent = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_urgent)
    val sNeeds = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_needs)
    val sComing = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_coming)
    LargeTitleScaffold(
        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.tab_today),
        eyebrow = today,
        listState = listState,
        subtitle = {
            if (!capture || !access) androidx.compose.material3.Text(
                if (!capture) androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_paused) else androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_access_off),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = colors.textMid
            ) else if (!loading) TodayCounts(total = events.size, urgent = urgent.size)
        },
        actions = {
            AppMenuButton()
        }
    ) {
        if (loading) {
            skeletonSection("today-loading", rows = 3)
            return@LargeTitleScaffold
        }

        // Concise 2-column quick summary pills (Echo-Music Library style)
        item(key = "quick-summary") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.s, bottom = Space.xs),
                horizontalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                ShortcutPillTile(
                    title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_urgent),
                    count = "${urgent.size}",
                    icon = AppleSymbols.Bell,
                    tint = if (urgent.isNotEmpty()) colors.accent else colors.textHigh,
                    highlighted = urgent.isNotEmpty(),
                    onClick = {
                        haptics.tick()
                        onOpenUrgent()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val showFilterTabs = events.isNotEmpty() && ((urgent.isNotEmpty() && rest.isNotEmpty()) || filterIndex != 0)
        if (showFilterTabs) {
            item(key = "today-filter") {
                SegmentedTabs(
                    options = listOf(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_all), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_urgent), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_coming)),
                    selectedIndex = filterIndex,
                    onSelect = { filterIndex = it },
                    modifier = Modifier
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.s)
                )
            }
        }

        val showEmptyState = !capture || !access || events.isEmpty() ||
            (filterIndex == 1 && urgent.isEmpty()) ||
            (filterIndex == 2 && rest.isEmpty())
        if (showEmptyState) {
            item(key = "empty") {
                val cardShape = RoundedCornerShape(Space.cardRadius)
                val borderBrush = Brush.verticalGradient(
                    0f to colors.specular.copy(alpha = if (colors.isDark) 0.22f else 0.85f),
                    0.45f to colors.cardBorder,
                    1f to colors.cardBorder
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Space.gutter)
                        .clip(cardShape)
                        .background(colors.cardTranslucent)
                        .border(0.75.dp, borderBrush, cardShape)
                        .padding(bottom = Space.m),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptyState(
                        icon = if (!capture || !access) AppleSymbols.Bell else AppleSymbols.CheckCircle,
                        title = when {
                            !capture -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_resume)
                            !access -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_find)
                            filterIndex == 1 -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_no_urgent)
                            filterIndex == 2 -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_no_upcoming)
                            else -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_nothing)
                        },
                        message = when {
                            !capture -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_m_resume)
                            !access -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_m_access)
                            filterIndex == 1 && rest.isNotEmpty() -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_m_hp_rest, rest.size)
                            filterIndex == 1 -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_m_hp)
                            filterIndex == 2 && urgent.isNotEmpty() -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_m_all_urgent, urgent.size)
                            else -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_m_new)
                        }
                    )
                    if (!capture || !access) {
                        com.teamtokito.tokito.ui.components.PrimaryButton(
                            androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_open_settings),
                            onOpenSettings,
                            Modifier.padding(horizontal = Space.l)
                        )
                        Spacer(Modifier.height(Space.xs))
                    } else if (filterIndex != 0 && events.isNotEmpty()) {
                        com.teamtokito.tokito.ui.components.SecondaryButton(
                            androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_show_all, events.size),
                            {
                                haptics.tick()
                                filterIndex = 0
                            }
                        )
                        Spacer(Modifier.height(Space.xs))
                    }
                    com.teamtokito.tokito.ui.components.LinkButton(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_ask_tokito), onOpenAsk)
                }
            }
        }

        val showUrgent = filterIndex == 0 || filterIndex == 1
        val showRest = filterIndex == 0 || filterIndex == 2

        if (showUrgent) {
            commitmentSection("urgent", sUrgent, urgent, sourceNames, onDone)
        }
        if (showRest) {
            commitmentSection(
                "coming-up",
                if (urgent.isEmpty() || filterIndex == 2) sNeeds else sComing,
                rest,
                sourceNames,
                onDone
            )
        }

    }
}

@Composable
private fun TodayCounts(total: Int, urgent: Int) {
    val colors = Tokito.colors
    val style = MaterialTheme.typography.bodyMedium
    if (total == 0) {
        Text(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.td_caught_up), style = style, color = colors.textMid)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = T.s(R.string.td_need_you, total),
            style = style.metricNumber(),
            color = colors.textMid
        )
        if (urgent > 0) {
            Spacer(Modifier.width(Space.s))
            UrgentBadge(text = T.s(R.string.td_n_urgent, urgent))
        }
    }
}

internal fun LazyListScope.commitmentSection(
    key: String,
    header: String,
    events: List<CapturedEvent>,
    sourceNames: Map<Int, String>,
    onDone: (CapturedEvent) -> Unit,
    headerStyle: HeaderStyle = HeaderStyle.Prominent
) {
    if (events.isEmpty()) return
    insetSection(key = key, header = header, headerStyle = headerStyle) {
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

/** One executed action: what, when, and the outcome only when it was not a plain success. */
@Composable
fun ActionRow(item: AutomationHistory, colors: TokitoColors) {
    val (icon, tint, label) = outcomeLook(outcomeOf(item.result), colors)
    InsetRow(
        title = humaniseAction(item.actionType),
        subtitle = listOfNotNull(
            relativeTime(item.executedAt) + if (item.userConfirmed) T.s(R.string.td_confirmed) else "",
            actionDetail(item)
        ).joinToString(" · "),
        subtitleLines = 2,
        icon = icon,
        iconTint = tint,
        value = label,
        valueColor = tint
    )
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
            label = "Handled",
            current = safeHandled,
            target = totalWorkload,
            color = colors.success
        ),
        ActivityRingMetric(
            label = "Pending",
            current = safePending,
            target = totalWorkload,
            color = colors.accent
        ),
        ActivityRingMetric(
            label = "Urgent",
            current = safeUrgent,
            target = safePending,
            color = colors.danger
        )
    )
}

private fun outcomeLook(outcome: Outcome, colors: TokitoColors): Triple<ImageVector, Color, String?> = when (outcome) {
    Outcome.Success -> Triple(AppleSymbols.CheckCircle, colors.success, null)
    Outcome.Failed -> Triple(AppleSymbols.ExclamationCircle, colors.danger, T.s(R.string.td_failed))
    Outcome.Cancelled -> Triple(AppleSymbols.Block, colors.warning, T.s(R.string.td_cancelled))
    Outcome.Pending -> Triple(AppleSymbols.Alarm, colors.textMid, "Pending")
    Outcome.Other -> Triple(AppleSymbols.InfoCircle, colors.info, null)
}
