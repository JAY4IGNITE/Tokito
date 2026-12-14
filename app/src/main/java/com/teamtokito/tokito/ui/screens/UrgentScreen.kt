package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.ChipButton
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.HeaderStyle
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SearchField
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.skeletonSection
import com.teamtokito.tokito.ui.theme.Tokito

/**
 * Dedicated Urgent commitments screen: surfaces high-priority deadlines and
 * alerts requiring immediate action, grouped cleanly by day with search, inline
 * triage actions, swipe-to-complete, and batch completion.
 */
@Composable
fun UrgentScreen(
    events: List<CapturedEvent>,
    onDone: (CapturedEvent) -> Unit,
    onMarkAllDone: (List<CapturedEvent>) -> Unit,
    onOpenAsk: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    loading: Boolean = false
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val (capture, access) = rememberCaptureHealth()
    val (urgent, rest) = remember(events) { partitionUrgentEvents(events) }
    val sourceNames = rememberSourceAppNames(urgent)
    var query by rememberSaveable { mutableStateOf("") }
    var confirmDoneAll by remember { mutableStateOf(false) }

    val shown = remember(urgent, query, sourceNames) {
        filterUrgentEvents(urgent, query, sourceNames)
    }
    val now = rememberMinute()
    val byDay = remember(shown, now) { shown.groupBy { dayBucket(it.timestamp, now) } }
    val appCount = remember(urgent) { urgent.map { it.sourceApp }.distinct().size }

    LargeTitleScaffold(
        title = "Urgent",
        subtitle = {
            LargeTitleSubtitle(
                when {
                    !capture -> "Commitment capture paused"
                    !access -> "Notification access is off"
                    urgent.isEmpty() -> "Nothing high-priority right now"
                    rest.isNotEmpty() -> "${urgent.size} high-priority · ${rest.size} upcoming"
                    urgent.size == 1 -> "1 item needs your immediate attention"
                    else -> "${urgent.size} items need your immediate attention"
                }
            )
        },
        actions = {
            if (urgent.isNotEmpty()) {
                LinkButton(
                    text = "Done all",
                    color = colors.danger,
                    onClick = {
                        haptics.tick()
                        confirmDoneAll = true
                    }
                )
            }
        },
        onBack = onBack
    ) {
        if (loading) {
            skeletonSection("urgent-loading", rows = 4)
            return@LargeTitleScaffold
        }

        if (urgent.isNotEmpty()) {
            item(key = "urgent-summary-card") {
                TranslucentCard(
                    modifier = Modifier
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.s, bottom = Space.xs),
                    shape = RoundedCornerShape(Space.cardRadius),
                    padding = PaddingValues(Space.m)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.xs)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.danger)
                                )
                                Text(
                                    text = "Priority focus",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textHigh
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Across $appCount ${if (appCount == 1) "app" else "apps"} · Tap any item for reply, alarm or calendar",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMid
                            )
                        }
                        ChipButton(
                            label = "Ask",
                            icon = AppleSymbols.ChatBubble,
                            tint = colors.accent,
                            onClick = {
                                haptics.tick()
                                onOpenAsk()
                            }
                        )
                    }
                }
            }

            if (urgent.size >= 3 || query.isNotEmpty()) {
                item(key = "urgent-search") {
                    SearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Search urgent items & apps",
                        modifier = Modifier
                            .padding(horizontal = Space.gutter)
                            .padding(top = Space.s, bottom = Space.xs)
                    )
                }
            }
        }

        if (shown.isEmpty()) {
            item(key = "urgent-empty") {
                TranslucentCard(
                    modifier = Modifier.padding(Space.gutter),
                    shape = RoundedCornerShape(Space.cardRadius),
                    padding = PaddingValues(bottom = Space.m)
                ) {
                    val isSearchEmpty = urgent.isNotEmpty() && query.isNotBlank()
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyState(
                            icon = when {
                                !capture || !access -> AppleSymbols.Bell
                                isSearchEmpty -> AppleSymbols.Search
                                else -> AppleSymbols.CheckCircle
                            },
                            title = when {
                                !capture -> "Resume commitments"
                                !access -> "Find urgent alerts automatically"
                                isSearchEmpty -> "No matching urgent items"
                                else -> "No urgent commitments"
                            },
                            message = when {
                                !capture -> "Turn on Find commitments in Settings to collect new deadlines."
                                !access -> "Allow notification access so Tokito can catch urgent items as they arrive."
                                isSearchEmpty -> "Try searching by app name, person, category, or keyword."
                                rest.isNotEmpty() -> "Everything high-priority is handled. You still have ${rest.size} upcoming items on Today."
                                else -> "High-priority deadlines, alerts, and bills will appear here as they arrive."
                            }
                        )
                        when {
                            !capture || !access -> {
                                PrimaryButton(
                                    "Open settings",
                                    onOpenSettings,
                                    Modifier.padding(horizontal = Space.l)
                                )
                                Spacer(Modifier.height(Space.xs))
                            }
                            isSearchEmpty -> {
                                LinkButton("Clear search", onClick = { query = "" })
                            }
                            rest.isNotEmpty() && onBack != null -> {
                                SecondaryButton("Review upcoming (${rest.size})", onClick = {
                                    haptics.tick()
                                    onBack()
                                })
                                Spacer(Modifier.height(Space.xs))
                            }
                        }
                        if (!isSearchEmpty) {
                            LinkButton("Ask Tokito", onOpenAsk)
                        }
                    }
                }
            }
        } else {
            byDay.forEach { (day, items) ->
                commitmentSection(
                    key = "urgent-day-$day",
                    header = day,
                    events = items,
                    sourceNames = sourceNames,
                    onDone = onDone,
                    headerStyle = HeaderStyle.Caption
                )
            }
        }
    }

    if (confirmDoneAll) {
        AlertDialog(
            onDismissRequest = { confirmDoneAll = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text("Mark all urgent items done?", color = colors.textHigh) },
            text = {
                Text(
                    "This clears all ${urgent.size} urgent commitments from your active queue.",
                    color = colors.textMid
                )
            },
            confirmButton = {
                LinkButton(
                    text = "Done all",
                    color = colors.danger,
                    onClick = {
                        confirmDoneAll = false
                        haptics.confirm()
                        onMarkAllDone(urgent)
                    }
                )
            },
            dismissButton = {
                LinkButton(text = "Cancel", onClick = { confirmDoneAll = false })
            }
        )
    }
}
