package com.teamtokito.tokito.ui.screens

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

private val TodayFilters = listOf("All", "Urgent", "Coming up")

/**
 * Today: what needs your attention and what Tokito handled for you.
 */
@Composable
fun TodayScreen(
    events: List<CapturedEvent>,
    history: List<AutomationHistory>,
    onDone: (CapturedEvent) -> Unit,
    onOpenHistory: () -> Unit,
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

    LargeTitleScaffold(
        title = "Today",
        eyebrow = today,
        listState = listState,
        subtitle = {
            if (!capture || !access) androidx.compose.material3.Text(
                if (!capture) "Commitment capture paused" else "Notification access is off",
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = colors.textMid
            ) else if (!loading) TodayCounts(total = events.size, urgent = urgent.size)
        },
        actions = {
            BarIconButton(
                icon = AppleSymbols.History,
                contentDescription = "Action history",
                onClick = onOpenHistory
            )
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
                    title = "Urgent",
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
                ShortcutPillTile(
                    title = "Activity",
                    count = "${history.size}",
                    icon = AppleSymbols.History,
                    tint = colors.textHigh,
                    onClick = {
                        haptics.tick()
                        onOpenHistory()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "activity-rings") {
            val metrics = remember(history.size, events.size, urgent.size, colors) {
                buildTodayActivityMetrics(
                    handledCount = history.size,
                    pendingCount = events.size,
                    urgentCount = urgent.size,
                    colors = colors
                )
            }
            val totalWorkload = history.size + events.size
            val activitySubtitle = if (totalWorkload == 0) {
                "No activity yet"
            } else {
                "${history.size} of $totalWorkload handled"
            }
            AppleActivityCard(
                title = "Today's Activity",
                subtitle = activitySubtitle,
                metrics = metrics,
                onClick = onOpenHistory,
                modifier = Modifier
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.s)
            )
        }

        val showFilterTabs = events.isNotEmpty() && ((urgent.isNotEmpty() && rest.isNotEmpty()) || filterIndex != 0)
        if (showFilterTabs) {
            item(key = "today-filter") {
                SegmentedTabs(
                    options = TodayFilters,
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
                            !capture -> "Resume commitments"
                            !access -> "Find deadlines in notifications"
                            filterIndex == 1 -> "No urgent commitments"
                            filterIndex == 2 -> "No upcoming commitments"
                            else -> "Nothing needs you"
                        },
                        message = when {
                            !capture -> "Turn on Find commitments in Settings to collect new items."
                            !access -> "Allow notification access to see new commitments here. You can still use Ask."
                            filterIndex == 1 && rest.isNotEmpty() -> "Nothing high-priority right now. You have ${rest.size} other pending items under All."
                            filterIndex == 1 -> "Nothing high-priority needs your attention right now."
                            filterIndex == 2 && urgent.isNotEmpty() -> "All ${urgent.size} pending commitments are marked Urgent."
                            else -> "New commitments will appear here as they arrive."
                        }
                    )
                    if (!capture || !access) {
                        com.teamtokito.tokito.ui.components.PrimaryButton(
                            "Open settings",
                            onOpenSettings,
                            Modifier.padding(horizontal = Space.l)
                        )
                        Spacer(Modifier.height(Space.xs))
                    } else if (filterIndex != 0 && events.isNotEmpty()) {
                        com.teamtokito.tokito.ui.components.SecondaryButton(
                            "Show all (${events.size})",
                            {
                                haptics.tick()
                                filterIndex = 0
                            }
                        )
                        Spacer(Modifier.height(Space.xs))
                    }
                    com.teamtokito.tokito.ui.components.LinkButton("Ask Tokito", onOpenAsk)
                }
            }
        }

        val showUrgent = filterIndex == 0 || filterIndex == 1
        val showRest = filterIndex == 0 || filterIndex == 2

        if (showUrgent) {
            commitmentSection("urgent", "Urgent", urgent, sourceNames, onDone)
        }
        if (showRest) {
            commitmentSection(
                "coming-up",
                if (urgent.isEmpty() || filterIndex == 2) "Needs you" else "Coming up",
                rest,
                sourceNames,
                onDone
            )
        }

        if (history.isNotEmpty()) {
            val recent = history.take(5)
            item(key = "recent-activity-stack") {
                NotificationStack(
                    title = "Recent activity",
                    items = recent.map { item ->
                        val (icon, tint, label) = outcomeLook(outcomeOf(item.result), colors)
                        NotificationStackItem(
                            id = item.id,
                            title = humaniseAction(item.actionType),
                            subtitle = actionDetail(item) ?: if (item.userConfirmed) "Confirmed action" else "Completed",
                            timestamp = relativeTime(item.executedAt),
                            badge = label,
                            accentColor = tint,
                            icon = icon
                        )
                    },
                    onItemClick = { onOpenHistory() },
                    modifier = Modifier
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.m, bottom = Space.s)
                )
            }
        }
    }
}

@Composable
private fun TodayCounts(total: Int, urgent: Int) {
    val colors = Tokito.colors
    val style = MaterialTheme.typography.bodyMedium
    if (total == 0) {
        Text("You're all caught up", style = style, color = colors.textMid)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$total need you",
            style = style.metricNumber(),
            color = colors.textMid
        )
        if (urgent > 0) {
            Spacer(Modifier.width(Space.s))
            UrgentBadge(text = "$urgent urgent")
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
                    label = "Done",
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
            relativeTime(item.executedAt) + if (item.userConfirmed) " · Confirmed" else "",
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
    Outcome.Failed -> Triple(AppleSymbols.ExclamationCircle, colors.danger, "Failed")
    Outcome.Cancelled -> Triple(AppleSymbols.Block, colors.warning, "Cancelled")
    Outcome.Pending -> Triple(AppleSymbols.Alarm, colors.textMid, "Pending")
    Outcome.Other -> Triple(AppleSymbols.InfoCircle, colors.info, null)
}
