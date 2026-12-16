package com.teamtokito.tokito.ui.screens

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
            val title = (explicitTitle ?: firstUser ?: "Conversation")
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
fun ModelSwitcherSheet(
    activeModelId: String,
    isLlmLoaded: Boolean = false,
    busy: Boolean = false,
    onSelectModel: (ModelItem) -> Unit,
    onOpenModelManager: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = Tokito.colors
    val context = LocalContext.current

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
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconWell(icon = AppleSymbols.Cpu, tint = colors.accent, size = 36.dp)
                Column {
                    Text("Assistant Mode", style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
                    Text("Choose the on-device model & context engine", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
            }
            Spacer(Modifier.height(Space.xs))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                ModelCatalog.models
                    .filter(ModelCatalog::isSelectableAssistantMode)
                    .forEach { model ->
                        val isCurrent = model.id == activeModelId
                        val isInstalled = ModelCatalog.isInstalled(context, model.id)
                        TranslucentCard(
                            containerColor = if (isCurrent) colors.accentWash else colors.surfaceRaised,
                            borderColor = if (isCurrent) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                            shape = RoundedCornerShape(20.dp),
                            padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            onClick = { if (!busy) onSelectModel(model) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (model.isRuleBased) "Instant Mode" else model.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textHigh
                                        )
                                        if (isCurrent) {
                                            StatusPill(text = "Active", tint = colors.accent)
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    val statusText = when {
                                        isCurrent && isLlmLoaded -> "Loaded"
                                        isInstalled -> "Downloaded"
                                        else -> "Download required"
                                    }
                                    val detail = if (model.isRuleBased) {
                                        "Built-in · Instant actions · ${model.contextLengthTokens}t window"
                                    } else {
                                        "${model.formattedSize} · ${model.contextLengthTokens}t ctx · $statusText"
                                    }
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isInstalled || model.isRuleBased) colors.textMid else colors.warning
                                    )
                                }
                                if (isCurrent) {
                                    Icon(AppleSymbols.CheckCircle, contentDescription = "Active", tint = colors.accent, modifier = Modifier.size(20.dp))
                                } else if (!isInstalled && !model.isRuleBased) {
                                    Text("Download", style = MaterialTheme.typography.labelLarge, color = colors.accentText)
                                }
                            }
                        }
                    }
            }
            Spacer(Modifier.height(Space.xs))
            PrimaryButton(text = "Manage Offline Models", onClick = onOpenModelManager)
        }
    }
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
                        Text("Chat Controls", style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
                        Text(
                            text = "Memory & reply style",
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
                            text = "Conversation memory",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textHigh
                        )
                        Text(
                            text = "${report.includedTurns} of ${report.totalTurns} turns",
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
                            label = "Summarize",
                            tint = colors.accentText,
                            enabled = hasTurnsToCompact,
                            onClick = onCompactNow,
                            modifier = Modifier.weight(1f)
                        )
                        SheetActionPill(
                            label = "New Chat",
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
                title = "Reply style",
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
                    title = "Use saved notes & tasks",
                    subtitle = "Include relevant memories when answering",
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
                    text = "Advanced settings",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textMid
                )
                Icon(
                    imageVector = AppleSymbols.ChevronDown,
                    contentDescription = if (showAdvanced) "Hide advanced settings" else "Show advanced settings",
                    tint = colors.textMid,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = if (showAdvanced) 180f else 0f }
                )
            }

            if (showAdvanced) {
                PresetSelectorRow(
                    title = "Creativity",
                    options = TemperaturePreset.entries.map { it.label to (settings.temperaturePreset == it) },
                    onSelect = { idx -> onUpdateSettings(settings.copy(temperaturePreset = TemperaturePreset.entries[idx])) }
                )

                PresetSelectorRow(
                    title = "Memory limit",
                    options = ContextBudgetPreset.entries.map { it.label to (settings.contextBudget == it) },
                    onSelect = { idx -> onUpdateSettings(settings.copy(contextBudget = ContextBudgetPreset.entries[idx])) }
                )

                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Custom instructions", style = MaterialTheme.typography.labelLarge, color = colors.textHigh)
                        if (draftPrompt != settings.systemPrompt) {
                            LinkButton(
                                text = "Save",
                                color = colors.accentText,
                                onClick = { onUpdateSettings(settings.copy(systemPrompt = draftPrompt.trim())) }
                            )
                        }
                    }
                    TokitoTextField(
                        value = draftPrompt,
                        onValueChange = { draftPrompt = it },
                        placeholder = "e.g. Answer in bullet points…",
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
                        title = "Auto-summarize long chats",
                        subtitle = "Summarize older turns instead of dropping them",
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
                    Text("Conversations", style = MaterialTheme.typography.headlineMedium, color = colors.textHigh)
                    Text("${threads.size} threads · ${history.size} messages", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinkButton(
                        text = "New Chat",
                        color = colors.accentText,
                        onClick = {
                            onNewChat()
                            onDismiss()
                        }
                    )
                    if (history.isNotEmpty()) {
                        LinkButton(
                            text = "Clear All",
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
                        placeholder = "Search threads & messages…"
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
                        text = if (searchQuery.isBlank()) "No saved conversations yet." else "No conversations match \"$searchQuery\"",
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
                                        StatusPill(text = "Open", tint = colors.accent)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = timeStr, style = MaterialTheme.typography.labelSmall, color = colors.textLow)
                                    Icon(
                                        imageVector = AppleSymbols.Trash,
                                        contentDescription = "Delete thread",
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
                                text = "${thread.messageCount} messages",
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
            title = { Text("Clear All Conversations?") },
            text = { Text("This will permanently delete every saved thread and message from your phone's database.") },
            confirmButton = {
                LinkButton(
                    text = "Clear All",
                    color = colors.danger,
                    onClick = {
                        confirmClearDialog = false
                        onClearAll()
                        onDismiss()
                    }
                )
            },
            dismissButton = { LinkButton(text = "Cancel", onClick = { confirmClearDialog = false }) }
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
