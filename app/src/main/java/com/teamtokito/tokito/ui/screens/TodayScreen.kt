package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.AutomationHistory
import com.teamtokito.tokito.ui.components.AppMenuButton
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.CommitmentRow
import com.teamtokito.tokito.ui.components.CommitmentTextInset
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.FilterChipRow
import com.teamtokito.tokito.ui.components.HeaderStyle
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.ShortcutPillTile
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SwipeAction
import com.teamtokito.tokito.ui.components.SwipeActionBox
import com.teamtokito.tokito.ui.components.UrgentBadge
import com.teamtokito.tokito.ui.components.insetSection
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
    onOpenAsk: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    loading: Boolean = false
) {
    val colors = Tokito.colors
    val context = LocalContext.current
    val today = remember { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date()) }
    val urgent = events.filter { it.urgency.equals("high", ignoreCase = true) }
    val rest = events.filterNot { it.urgency.equals("high", ignoreCase = true) }
    val sourceNames = remember(events) { events.associate { it.id to appLabel(context, it.sourceApp) } }
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }

    LargeTitleScaffold(
        title = "Today",
        eyebrow = today,
        subtitle = { if (!loading) TodayCounts(total = events.size, urgent = urgent.size) },
        actions = {
            if (history.isNotEmpty()) {
                BarIconButton(
                    icon = AppleSymbols.History,
                    contentDescription = "Action history",
                    onClick = onOpenHistory
                )
            }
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
                    highlighted = filterIndex == 1,
                    onClick = { filterIndex = if (filterIndex == 1) 0 else 1 },
                    modifier = Modifier.weight(1f)
                )
                ShortcutPillTile(
                    title = "Activity",
                    count = "${history.size}",
                    icon = AppleSymbols.History,
                    tint = colors.textHigh,
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (events.isNotEmpty() && urgent.isNotEmpty() && rest.isNotEmpty()) {
            item(key = "today-filter") {
                FilterChipRow(
                    chips = TodayFilters,
                    selectedIndex = filterIndex,
                    onSelect = { filterIndex = it },
                    modifier = Modifier.padding(top = Space.s)
                )
            }
        }

        if (events.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppleSymbols.CheckCircle,
                    title = "Nothing needs you",
                    message = "Tokito reads your notifications on this phone and surfaces items that need action here."
                )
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
            val recent = history.take(3)
            insetSection(
                key = "did",
                header = "Recent activity",
                headerStyle = HeaderStyle.Prominent,
                headerAction = if (history.size > recent.size) "See all" to onOpenHistory else null
            ) {
                rows(recent, key = { it.id }, separatorInset = Inset.iconInset) { item ->
                    ActionRow(item, colors)
                }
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

private fun LazyListScope.commitmentSection(
    key: String,
    header: String,
    events: List<CapturedEvent>,
    sourceNames: Map<Int, String>,
    onDone: (CapturedEvent) -> Unit
) {
    if (events.isEmpty()) return
    insetSection(key = key, header = header, headerStyle = HeaderStyle.Prominent) {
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

/** One executed action: what, when, and the outcome only when it was not a plain success. */
@Composable
fun ActionRow(item: AutomationHistory, colors: TokitoColors) {
    val (icon, tint, label) = outcomeLook(outcomeOf(item.result), colors)
    InsetRow(
        title = humaniseAction(item.actionType),
        subtitle = listOfNotNull(
            relativeTime(item.executedAt) + if (item.userConfirmed) " · Confirmed by you" else "",
            actionDetail(item)
        ).joinToString("\n"),
        subtitleLines = 3,
        icon = icon,
        iconTint = tint,
        value = label,
        valueColor = tint
    )
}

private fun outcomeLook(outcome: Outcome, colors: TokitoColors): Triple<ImageVector, Color, String?> = when (outcome) {
    Outcome.Success -> Triple(AppleSymbols.CheckCircle, colors.success, null)
    Outcome.Failed -> Triple(AppleSymbols.ExclamationCircle, colors.danger, "Failed")
    Outcome.Cancelled -> Triple(Icons.Rounded.Block, colors.warning, "Cancelled")
    Outcome.Pending -> Triple(AppleSymbols.Alarm, colors.textMid, "Pending")
    Outcome.Other -> Triple(AppleSymbols.InfoCircle, colors.info, null)
}
