package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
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
        title = T.s(R.string.c_urgent),
        subtitle = {
            LargeTitleSubtitle(
                when {
                    !capture -> T.s(R.string.td_paused)
                    !access -> T.s(R.string.td_access_off)
                    urgent.isEmpty() -> T.s(R.string.ur_nothing)
                    rest.isNotEmpty() -> T.s(R.string.ur_counts, urgent.size, rest.size)
                    urgent.size == 1 -> T.s(R.string.ur_one)
                    else -> T.s(R.string.ur_many, urgent.size)
                }
            )
        },
        actions = {
            if (urgent.isNotEmpty()) {
                LinkButton(
                    text = T.s(R.string.ur_done_all),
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
                                    text = T.s(R.string.ur_focus),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textHigh
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = T.s(R.string.ur_across, appCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMid
                            )
                        }
                        ChipButton(
                            label = T.s(R.string.tab_ask),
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
                        placeholder = T.s(R.string.ur_search),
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
                                !capture -> T.s(R.string.td_resume)
                                !access -> T.s(R.string.ur_find_auto)
                                isSearchEmpty -> T.s(R.string.ur_nomatch)
                                else -> T.s(R.string.td_no_urgent)
                            },
                            message = when {
                                !capture -> T.s(R.string.ur_m_resume)
                                !access -> T.s(R.string.ur_m_access)
                                isSearchEmpty -> T.s(R.string.ur_m_search)
                                rest.isNotEmpty() -> T.s(R.string.ur_m_handled, rest.size)
                                else -> T.s(R.string.ur_m_empty)
                            }
                        )
                        when {
                            !capture || !access -> {
                                PrimaryButton(
                                    T.s(R.string.td_open_settings),
                                    onOpenSettings,
                                    Modifier.padding(horizontal = Space.l)
                                )
                                Spacer(Modifier.height(Space.xs))
                            }
                            isSearchEmpty -> {
                                LinkButton(T.s(R.string.ur_clear_search), onClick = { query = "" })
                            }
                            rest.isNotEmpty() && onBack != null -> {
                                SecondaryButton(T.s(R.string.ur_review, rest.size), onClick = {
                                    haptics.tick()
                                    onBack()
                                })
                                Spacer(Modifier.height(Space.xs))
                            }
                        }
                        if (!isSearchEmpty) {
                            LinkButton(T.s(R.string.c_ask_tokito), onOpenAsk)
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
            title = { Text(T.s(R.string.ur_q), color = colors.textHigh) },
            text = {
                Text(
                    T.s(R.string.ur_q_msg, urgent.size),
                    color = colors.textMid
                )
            },
            confirmButton = {
                LinkButton(
                    text = T.s(R.string.ur_done_all),
                    color = colors.danger,
                    onClick = {
                        confirmDoneAll = false
                        haptics.confirm()
                        onMarkAllDone(urgent)
                    }
                )
            },
            dismissButton = {
                LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmDoneAll = false })
            }
        )
    }
}
