package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.db.entities.NotificationEntity
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Dot
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.JellyRadio
import com.teamtokito.tokito.ui.components.JellyRadioItem
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SwipeAction
import com.teamtokito.tokito.ui.components.SwipeActionBox
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.category
import androidx.compose.animation.animateColorAsState

/** Callbacks the Library screens share. */
class LibraryActions(
    val onMarkHandled: (NotificationEntity) -> Unit,
    val onDeleteNotification: (NotificationEntity) -> Unit,
    val onSaveMemory: (existing: Memory?, key: String, value: String, category: String) -> Unit,
    val onDeleteMemory: (Memory) -> Unit
)

/** The app's own icon, as Notification Center shows it. Falls back to its initial. */
@Composable
fun AppIcon(packageName: String, size: Dp = Inset.iconWell) {
    val context = LocalContext.current
    val bitmap = androidx.compose.runtime.produceState<ImageBitmap?>(null, packageName) {
        value = withContextIcon(context, packageName)
    }.value
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)))
    } else {
        val colors = Tokito.colors
        Box(
            modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(colors.fill),
            contentAlignment = Alignment.Center
        ) {
            Text(packageName.substringAfterLast(".").take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = colors.textMid)
        }
    }
}

/**
 * A notification Tokito found. App icon, app and time on the first line, then what it said.
 * New (not yet handled) ones carry an accent dot, like unread mail. Tap to read it in full.
 * Swipe right to mark handled, left to delete.
 */
@Composable
fun NotificationRow(notification: NotificationEntity, actions: LibraryActions, removesWhenHandled: Boolean = false) {
    val colors = Tokito.colors
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val app by androidx.compose.runtime.produceState(notification.packageName, notification.packageName) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { appLabel(context, notification.packageName) }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        if (pressed) colors.fill else androidx.compose.ui.graphics.Color.Transparent,
        if (pressed) Motion.snappy() else Motion.standard(),
        label = "notifRowBg"
    )
    SwipeActionBox(
        startAction = if (notification.processed) null else SwipeAction(
            label = T.s(R.string.lr_handled),
            icon = AppleSymbols.Checkmark,
            tint = colors.success,
            removes = removesWhenHandled,
            onCommit = { actions.onMarkHandled(notification) }
        ),
        endAction = SwipeAction(
            label = T.s(R.string.c_delete),
            icon = AppleSymbols.Trash,
            tint = colors.danger,
            removes = true,
            onCommit = { actions.onDeleteNotification(notification) }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowBg)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = if (expanded) T.s(R.string.lr_less) else T.s(R.string.lr_all)
                ) { expanded = !expanded }
                .semantics { stateDescription = if (notification.processed) T.s(R.string.lr_handled) else T.s(R.string.lr_new) }
                .padding(horizontal = Inset.textInset, vertical = Space.m),
            verticalAlignment = Alignment.Top
        ) {
            AppIcon(notification.packageName)
            Spacer(Modifier.width(Space.m))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(app, style = MaterialTheme.typography.labelMedium, color = colors.textMid, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(relativeTime(notification.postTime), style = MaterialTheme.typography.labelMedium, color = colors.textMid)
                    if (!notification.processed) {
                        Spacer(Modifier.width(6.dp))
                        Dot(colors.accent)
                    }
                }
                Text(
                    notification.rawTitle.ifBlank { app },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textHigh,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (notification.rawText.isNotBlank()) {
                    Text(
                        notification.rawText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMid,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Something Tokito knows about you. Tap to edit, swipe left to forget. */
@Composable
fun MemoryRow(memory: Memory, actions: LibraryActions, onEdit: (Memory) -> Unit, showCategory: Boolean = true) {
    val colors = Tokito.colors
    SwipeActionBox(
        endAction = SwipeAction(
            label = T.s(R.string.lr_forget),
            icon = AppleSymbols.Trash,
            tint = colors.danger,
            removes = true,
            onCommit = { actions.onDeleteMemory(memory) }
        )
    ) {
        InsetRow(
            title = memory.key,
            subtitle = memory.value,
            subtitleLines = 3,
            value = if (showCategory) memory.category.titleCase() else null,
            valueColor = colors.category(memory.category),
            chevron = true,
            onClick = { onEdit(memory) }
        )
    }
}

private val DefaultCategories = listOf("note", "person", "project", "college", "branch")

/** Add or edit something Tokito knows in a spacious glass-styled bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryEditor(
    initial: Memory?,
    knownCategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (key: String, value: String, category: String) -> Unit
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var key by remember { mutableStateOf(initial?.key.orEmpty()) }
    var value by remember { mutableStateOf(initial?.value.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "note") }
    val options = (DefaultCategories + knownCategories).distinct()
    val canSave = key.isNotBlank() && value.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.l)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (initial != null) T.s(R.string.lr_edit) else T.s(R.string.lr_know),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textHigh
                )
                LinkButton(text = T.s(R.string.c_cancel), color = colors.textMid, onClick = onDismiss)
            }
            Spacer(Modifier.height(Space.m))
            TokitoTextField(value = key, onValueChange = { key = it }, placeholder = T.s(R.string.lr_what_ph), label = T.s(R.string.lr_what))
            Spacer(Modifier.height(Space.m))
            TokitoTextField(value = value, onValueChange = { value = it }, placeholder = T.s(R.string.lr_ans_ph), label = T.s(R.string.lr_answer), singleLine = false)
            Spacer(Modifier.height(Space.m))
            Text(T.s(R.string.lr_kind), style = MaterialTheme.typography.labelMedium, color = colors.textMid, modifier = Modifier.padding(start = Space.xs))
            Spacer(Modifier.height(Space.xs))
            JellyRadio(
                items = remember(options) { options.map { JellyRadioItem(it, it.titleCase()) } },
                selectedValue = category,
                onSelect = { value, _ -> category = value },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(Space.xl))
            PrimaryButton(
                text = if (initial != null) T.s(R.string.lr_save_changes) else T.s(R.string.lr_save_fact),
                enabled = canSave,
                onClick = {
                    haptics.confirm()
                    onSave(key.trim(), value.trim(), category)
                }
            )
        }
    }
}

/** A selectable capsule: filled with the accent wash when chosen. */
@Composable
fun ChoiceCapsule(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) colors.accentWash else colors.fill, Motion.standard(), label = "choiceBg")
    val fg by animateColorAsState(if (selected) colors.accent else colors.textHigh, Motion.standard(), label = "choiceFg")
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .pressScale(interaction, 0.95f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab) {
                haptics.tick()
                onClick()
            }
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            modifier = Modifier
                .clip(CircleShape)
                .background(bg)
                .padding(horizontal = Space.m, vertical = Space.s)
        )
    }
}

private val iconCache = android.util.LruCache<String, ImageBitmap>(64)
private suspend fun withContextIcon(context: android.content.Context, pkg: String) =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        iconCache.get(pkg) ?: runCatching {
            context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
                .also { iconCache.put(pkg, it) }
        }.getOrNull()
    }
