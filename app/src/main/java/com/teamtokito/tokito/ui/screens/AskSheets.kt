@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.teamtokito.tokito.ui.components.SquishSwitch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.automation.ChatSettings
import com.teamtokito.tokito.automation.ContextBudgetPreset
import com.teamtokito.tokito.automation.ContextWindowReport
import com.teamtokito.tokito.automation.ResponseStyle
import com.teamtokito.tokito.automation.TemperaturePreset
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.models.ModelItem
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.IconWell
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.StatusPill
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatThreadSummary(
    val threadId: String,
    val title: String,
    val lastMessage: String,
    val messageCount: Int,
    val updatedAt: Long
)

fun buildChatThreadSummaries(history: List<ChatHistoryEntity>): List<ChatThreadSummary> {
    if (history.isEmpty()) return emptyList()
    return history
        .groupBy { it.threadId.ifBlank { ChatHistoryEntity.DEFAULT_THREAD_ID } }
        .map { (tid, items) ->
            val sorted = items.sortedWith(compareBy<ChatHistoryEntity> { it.timestamp }.thenBy { it.id })
            val explicitTitle = sorted.firstOrNull { it.threadTitle.isNotBlank() }?.threadTitle
            val firstUser = sorted.firstOrNull { it.role == "user" }?.message?.trim()
            val title = (explicitTitle ?: firstUser ?: T.s(R.string.as_conv))
                .replace(Regex("\\s+"), " ")
                .take(48)
            val lastMsg = sorted.last().message.replace(Regex("\\s+"), " ").trim().take(90)
            ChatThreadSummary(
                threadId = tid,
                title = title,
                lastMessage = lastMsg,
                messageCount = sorted.size,
                updatedAt = sorted.last().timestamp
            )
        }
        .sortedByDescending { it.updatedAt }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextWindowSheet(
    report: ContextWindowReport,
    settings: ChatSettings,
    compactedSummary: String?,
    hasTurnsToCompact: Boolean,
    onUpdateSettings: (ChatSettings) -> Unit,
    onCompactNow: () -> Unit,
    onNewChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = Tokito.colors
    var draftPrompt by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }

    val barTint = when {
        report.utilizationRatio >= 0.90f -> colors.danger
        report.utilizationRatio >= 0.72f -> colors.warning
        else -> colors.accent
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconWell(icon = AppleSymbols.Sparkles, tint = barTint, size = 36.dp)
                    Column {
                        Text(T.s(R.string.as_controls), style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
                        Text(
                            text = T.s(R.string.as_memstyle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMid
                        )
                    }
                }
                StatusPill(text = "${report.utilizationPercent}%", tint = barTint)
            }

            var showAdvanced by remember { mutableStateOf(false) }

            // Clean Memory Usage Meter
            TranslucentCard(
                containerColor = colors.surfaceRaised,
                borderColor = colors.cardBorder,
                shape = RoundedCornerShape(20.dp),
                padding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = T.s(R.string.as_convmem),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textHigh
                        )
                        Text(
                            text = T.s(R.string.as_turns, report.includedTurns, report.totalTurns),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMid
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(report.utilizationRatio.coerceAtLeast(0.03f))
                                .clip(CircleShape)
                                .background(barTint)
                        )
                    }
                    if (!compactedSummary.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = compactedSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMid,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        SheetActionPill(
                            label = T.s(R.string.as_sum),
                            tint = colors.accentText,
                            enabled = hasTurnsToCompact,
                            onClick = onCompactNow,
                            modifier = Modifier.weight(1f)
                        )
                        SheetActionPill(
                            label = T.s(R.string.as_new_chat),
                            tint = colors.textHigh,
                            enabled = true,
                            onClick = {
                                onNewChat()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Response Style
            PresetSelectorRow(
                title = T.s(R.string.as_style),
                options = ResponseStyle.entries.map { it.label to (settings.responseStyle == it) },
                onSelect = { idx -> onUpdateSettings(settings.copy(responseStyle = ResponseStyle.entries[idx])) }
            )

            // Personal Context Grounding
            TranslucentCard(
                containerColor = colors.surfaceRaised,
                borderColor = colors.cardBorder,
                shape = RoundedCornerShape(20.dp),
                padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                SettingSwitchRow(
                    title = T.s(R.string.as_use_notes),
                    subtitle = T.s(R.string.as_use_notes_d),
                    checked = settings.autoIncludePersonalContext,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoIncludePersonalContext = it)) }
                )
            }

            // Collapsible Advanced Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = T.s(R.string.as_adv),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textMid
                )
                Icon(
                    imageVector = AppleSymbols.ChevronDown,
                    contentDescription = if (showAdvanced) T.s(R.string.as_adv_hide) else T.s(R.string.as_adv_show),
                    tint = colors.textMid,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = if (showAdvanced) 180f else 0f }
                )
            }

            if (showAdvanced) {
                PresetSelectorRow(
                    title = T.s(R.string.as_creativity),
                    options = TemperaturePreset.entries.map { it.label to (settings.temperaturePreset == it) },
                    onSelect = { idx -> onUpdateSettings(settings.copy(temperaturePreset = TemperaturePreset.entries[idx])) }
                )

                PresetSelectorRow(
                    title = T.s(R.string.as_memlimit),
                    options = ContextBudgetPreset.entries.map { it.label to (settings.contextBudget == it) },
                    onSelect = { idx -> onUpdateSettings(settings.copy(contextBudget = ContextBudgetPreset.entries[idx])) }
                )

                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(T.s(R.string.as_custom), style = MaterialTheme.typography.labelLarge, color = colors.textHigh)
                        if (draftPrompt != settings.systemPrompt) {
                            LinkButton(
                                text = T.s(R.string.c_save),
                                color = colors.accentText,
                                onClick = { onUpdateSettings(settings.copy(systemPrompt = draftPrompt.trim())) }
                            )
                        }
                    }
                    TokitoTextField(
                        value = draftPrompt,
                        onValueChange = { draftPrompt = it },
                        placeholder = T.s(R.string.as_custom_ph),
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        onImeAction = { onUpdateSettings(settings.copy(systemPrompt = draftPrompt.trim())) }
                    )
                }

                TranslucentCard(
                    containerColor = colors.surfaceRaised,
                    borderColor = colors.cardBorder,
                    shape = RoundedCornerShape(20.dp),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    SettingSwitchRow(
                        title = T.s(R.string.as_autosum),
                        subtitle = T.s(R.string.as_autosum_d),
                        checked = settings.compactOlderTurnsAutomatically,
                        onCheckedChange = { onUpdateSettings(settings.copy(compactOlderTurnsAutomatically = it)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadedChatHistorySheet(
    history: List<ChatHistoryEntity>,
    activeThreadId: String,
    onSelectThread: (String) -> Unit,
    onDeleteThread: (String) -> Unit,
    onNewChat: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = Tokito.colors
    var searchQuery by remember { mutableStateOf("") }
    var confirmClearDialog by remember { mutableStateOf(false) }

    val threads = remember(history, searchQuery) {
        val all = buildChatThreadSummaries(history)
        if (searchQuery.isBlank()) all
        else {
            val matchingThreadIds = history
                .filter { it.message.contains(searchQuery, ignoreCase = true) || it.threadTitle.contains(searchQuery, ignoreCase = true) }
                .map { it.threadId.ifBlank { ChatHistoryEntity.DEFAULT_THREAD_ID } }
                .toSet()
            all.filter { it.threadId in matchingThreadIds }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = Space.l)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.gutter, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(T.s(R.string.ask_convs), style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
                    Text(T.s(R.string.as_threads, threads.size, history.size), style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinkButton(
                        text = T.s(R.string.as_new_chat),
                        color = colors.accentText,
                        onClick = {
                            onNewChat()
                            onDismiss()
                        }
                    )
                    if (history.isNotEmpty()) {
                        LinkButton(
                            text = T.s(R.string.as_clear_all),
                            color = colors.danger,
                            onClick = { confirmClearDialog = true }
                        )
                    }
                }
            }

            if (history.isNotEmpty()) {
                Box(modifier = Modifier.padding(horizontal = Space.gutter, vertical = Space.xs)) {
                    TokitoTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = T.s(R.string.as_search)
                    )
                }
            }

            if (threads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) T.s(R.string.as_none) else T.s(R.string.as_nomatch, searchQuery),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMid
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 460.dp)
                        .padding(horizontal = Space.gutter)
                ) {
                    items(threads, key = { it.threadId }) { thread ->
                        val isActive = thread.threadId == activeThreadId
                        val timeStr = remember(thread.updatedAt) {
                            SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(thread.updatedAt))
                        }
                        TranslucentCard(
                            modifier = Modifier.padding(vertical = 4.dp),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = if (isActive) colors.accentWash else colors.surfaceRaised,
                            borderColor = if (isActive) colors.accent.copy(alpha = 0.5f) else colors.cardBorder,
                            padding = PaddingValues(12.dp),
                            onClick = {
                                onSelectThread(thread.threadId)
                                onDismiss()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = thread.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textHigh,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isActive) {
                                        StatusPill(text = T.s(R.string.c_open), tint = colors.accent)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = timeStr, style = MaterialTheme.typography.labelSmall, color = colors.textLow)
                                    Icon(
                                        imageVector = AppleSymbols.Trash,
                                        contentDescription = T.s(R.string.as_del),
                                        tint = colors.textLow,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteThread(thread.threadId) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = thread.lastMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMid,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = T.s(R.string.as_msgs, thread.messageCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textLow
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClearDialog) {
        AlertDialog(
            onDismissRequest = { confirmClearDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text(T.s(R.string.as_clear_q)) },
            text = { Text(T.s(R.string.as_clear_msg)) },
            confirmButton = {
                LinkButton(
                    text = T.s(R.string.as_clear_all),
                    color = colors.danger,
                    onClick = {
                        confirmClearDialog = false
                        onClearAll()
                        onDismiss()
                    }
                )
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmClearDialog = false }) }
        )
    }
}

@Composable
private fun TokenStatBadge(label: String, value: String) {
    val colors = Tokito.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = colors.textHigh)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.textMid)
    }
}

@Composable
private fun SheetActionPill(
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .pressScale(interaction, 0.95f)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface.copy(alpha = if (enabled) 1f else 0.55f))
            .border(0.75.dp, colors.cardBorder, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button
            ) {
                haptics.tick()
                onClick()
            }
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) tint else colors.textLow,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PresetSelectorRow(
    title: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit
) {
    val colors = Tokito.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textHigh)
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEachIndexed { idx, (label, selected) ->
                val shape = CircleShape
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) colors.accentWash else colors.surfaceRaised)
                        .border(0.75.dp, if (selected) colors.accent else colors.cardBorder, shape)
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (selected) colors.accentText else colors.textMid
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textHigh)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textMid)
        }
        SquishSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
