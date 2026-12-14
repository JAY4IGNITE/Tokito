package com.teamtokito.tokito.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.teamtokito.tokito.db.entities.AutomationHistory
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.HeaderStyle
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.skeletonSection
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoColors

/**
 * What Tokito did: every action it took for you, newest first, grouped by day.
 * Supports clearing history safely with confirmation.
 */
@Composable
fun HistoryScreen(
    history: List<AutomationHistory>,
    loading: Boolean = false,
    onClearHistory: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val failed = remember(history) { history.count { outcomeOf(it.result) == Outcome.Failed } }
    val now = rememberMinute()
    val byDay = remember(history, now) { history.groupBy { dayBucket(it.executedAt, now) } }
    var confirmClear by remember { mutableStateOf(false) }

    LargeTitleScaffold(
        title = "What Tokito did",
        subtitle = {
            LargeTitleSubtitle(
                when {
                    history.isEmpty() -> "Nothing yet"
                    failed == 0 -> "${history.size} actions, all went through"
                    else -> "${history.size} actions · $failed didn't go through"
                }
            )
        },
        actions = {
            if (history.isNotEmpty()) {
                LinkButton(
                    text = "Clear",
                    color = colors.danger,
                    onClick = {
                        haptics.tick()
                        confirmClear = true
                    }
                )
            }
        },
        onBack = onBack
    ) {
        if (loading) {
            skeletonSection("history-loading", rows = 4)
            return@LargeTitleScaffold
        }
        if (history.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppleSymbols.History,
                    title = "Nothing yet",
                    message = "When Tokito opens an app, sets a reminder or sends something for you, it shows up here."
                )
            }
        }
        byDay.forEach { (day, items) ->
            insetSection(
                key = "day-$day",
                header = day,
                headerStyle = HeaderStyle.Caption
            ) {
                rows(items, key = { it.id }, separatorInset = Inset.iconInset) { item ->
                    val (icon, tint, statusLabel) = historyOutcomeLook(outcomeOf(item.result), colors)
                    val desc = remember(item, statusLabel) {
                        listOfNotNull(
                            actionDetail(item),
                            if (item.userConfirmed) "Confirmed" else null,
                            statusLabel
                        ).joinToString(" · ")
                    }
                    InsetRow(
                        title = humaniseAction(item.actionType),
                        subtitle = desc.ifBlank { null },
                        subtitleLines = 2,
                        icon = icon,
                        iconTint = tint,
                        value = relativeTime(item.executedAt, now),
                        valueColor = colors.textMid
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text("Clear action history?") },
            text = { Text("This removes all recorded activity from Recent activity and history.") },
            confirmButton = {
                LinkButton(
                    text = "Clear",
                    color = colors.danger,
                    onClick = {
                        confirmClear = false
                        haptics.confirm()
                        onClearHistory()
                    }
                )
            },
            dismissButton = {
                LinkButton(text = "Cancel", onClick = { confirmClear = false })
            }
        )
    }
}

private fun historyOutcomeLook(outcome: Outcome, colors: TokitoColors): Triple<ImageVector, Color, String?> = when (outcome) {
    Outcome.Success -> Triple(AppleSymbols.CheckCircle, colors.success, null)
    Outcome.Failed -> Triple(AppleSymbols.ExclamationCircle, colors.danger, "Failed")
    Outcome.Cancelled -> Triple(AppleSymbols.Block, colors.warning, "Cancelled")
    Outcome.Pending -> Triple(AppleSymbols.Alarm, colors.textMid, "Pending")
    Outcome.Other -> Triple(AppleSymbols.InfoCircle, colors.info, null)
}
