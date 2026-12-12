package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.teamtokito.tokito.db.entities.AutomationHistory
import com.teamtokito.tokito.ui.components.AnimatedList
import com.teamtokito.tokito.ui.components.AnimatedListAnimation
import com.teamtokito.tokito.ui.components.AnimatedListItem
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Space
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
    val failed = history.count { outcomeOf(it.result) == Outcome.Failed }
    val byDay = remember(history) { history.groupBy { dayBucket(it.executedAt) } }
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
            item(key = "day-header-$day") {
                Text(
                    text = day.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMid,
                    modifier = Modifier.padding(
                        start = Space.gutter + Space.s,
                        end = Space.gutter,
                        top = Space.l,
                        bottom = Space.xs
                    )
                )
            }
            item(key = "day-list-$day") {
                val listItems = remember(items, colors) {
                    items.map { item ->
                        val (icon, tint, statusLabel) = historyOutcomeLook(outcomeOf(item.result), colors)
                        val desc = listOfNotNull(
                            actionDetail(item),
                            if (item.userConfirmed) "Confirmed" else null,
                            statusLabel
                        ).joinToString(" · ")
                        AnimatedListItem(
                            id = item.id,
                            title = humaniseAction(item.actionType),
                            description = desc.ifBlank { null },
                            meta = relativeTime(item.executedAt),
                            icon = icon,
                            iconTint = tint
                        )
                    }
                }
                AnimatedList(
                    items = listItems,
                    animation = AnimatedListAnimation.Pop,
                    modifier = Modifier.padding(horizontal = Space.gutter)
                )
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
    Outcome.Cancelled -> Triple(Icons.Rounded.Block, colors.warning, "Cancelled")
    Outcome.Pending -> Triple(AppleSymbols.Alarm, colors.textMid, "Pending")
    Outcome.Other -> Triple(AppleSymbols.InfoCircle, colors.info, null)
}
