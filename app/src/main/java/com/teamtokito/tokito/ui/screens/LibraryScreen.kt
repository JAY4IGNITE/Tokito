package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.db.entities.NotificationEntity
import com.teamtokito.tokito.ui.components.AppMenuButton
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.HeaderStyle
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.JellyRadio
import com.teamtokito.tokito.ui.components.JellyRadioItem
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.SearchField
import com.teamtokito.tokito.ui.components.SegmentedTabs
import com.teamtokito.tokito.ui.components.ShortcutPillTile
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.skeletonSection
import com.teamtokito.tokito.ui.theme.Tokito

private const val PreviewCount = 4

private fun NotificationEntity.matches(q: String) =
    rawTitle.contains(q, ignoreCase = true) || rawText.contains(q, ignoreCase = true) || packageName.contains(q, ignoreCase = true)

private fun Memory.matches(q: String) =
    key.contains(q, ignoreCase = true) || value.contains(q, ignoreCase = true) || category.contains(q, ignoreCase = true)

/**
 * Library: Echo-Music-inspired quick shortcut pill grid, capsule search bar, and translucent
 * grouped lists for captured notifications ("What Tokito found") and personal facts ("What Tokito knows").
 */
@Composable
fun LibraryScreen(
    notifications: List<NotificationEntity>,
    memories: List<Memory>,
    categories: List<String>,
    actions: LibraryActions,
    onOpenFound: () -> Unit,
    onOpenKnows: () -> Unit,
    onOpenVault: () -> Unit = {},
    onOpenEmail: () -> Unit = {},
    onOpenScanGuard: () -> Unit = {},
    loading: Boolean = false
) {
    val colors = Tokito.colors
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var adding by remember { mutableStateOf(false) }
    val q = query.trim()
    val found = remember(q, notifications) { if (q.isEmpty()) notifications else notifications.filter { it.matches(q) } }
    val known = remember(q, memories) { if (q.isEmpty()) memories else memories.filter { it.matches(q) } }
    val newCount = remember(notifications) { notifications.count { !it.processed } }
    val handledCount = notifications.size - newCount

    LargeTitleScaffold(
        title = "Library",
        subtitle = {
            LargeTitleSubtitle(
                if (newCount > 0) "$newCount you haven't dealt with" else "Everything Tokito has gathered"
            )
        },
        actions = {
            BarIconButton(
                icon = AppleSymbols.Plus,
                contentDescription = "Add something Tokito should know",
                tint = colors.textHigh,
                onClick = { adding = true }
            )
            AppMenuButton()
        }
    ) {
        item(key = "search") {
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search notifications, facts & apps",
                modifier = Modifier.padding(horizontal = Space.gutter).padding(top = Space.s)
            )
        }

        if (q.isEmpty()) {
            item(key = "quick-tiles") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter)
                        .padding(top = Space.m),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        ShortcutPillTile(
                            title = "New Alerts",
                            count = "$newCount",
                            icon = AppleSymbols.Bell,
                            tint = if (newCount > 0) colors.accent else colors.textHigh,
                            highlighted = newCount > 0,
                            onClick = onOpenFound,
                            modifier = Modifier.weight(1f)
                        )
                        ShortcutPillTile(
                            title = "Handled",
                            count = "$handledCount",
                            icon = AppleSymbols.CheckCircle,
                            tint = colors.textHigh,
                            onClick = onOpenFound,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        ShortcutPillTile(
                            title = "Saved Facts",
                            count = "${memories.size}",
                            icon = AppleSymbols.Bookmark,
                            tint = colors.textHigh,
                            onClick = onOpenKnows,
                            modifier = Modifier.weight(1f)
                        )
                        ShortcutPillTile(
                            title = "ID Vault",
                            icon = AppleSymbols.PersonCard,
                            tint = colors.textHigh,
                            onClick = onOpenVault,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        ShortcutPillTile(
                            title = "Emails",
                            icon = AppleSymbols.Envelope,
                            tint = colors.textHigh,
                            onClick = onOpenEmail,
                            modifier = Modifier.weight(1f)
                        )
                        ShortcutPillTile(
                            title = "ScanGuard",
                            icon = AppleSymbols.QrCode,
                            tint = colors.accent,
                            onClick = onOpenScanGuard,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (loading) {
            skeletonSection("found-loading", rows = 3)
            skeletonSection("knows-loading", rows = 2, withIcon = false)
            return@LargeTitleScaffold
        }
        if (q.isNotEmpty() && found.isEmpty() && known.isEmpty()) {
            item(key = "no-results") {
                EmptyState(icon = AppleSymbols.Search, title = "No results", message = "Nothing Tokito found or knows matches \"$q\".")
            }
        }

        if (found.isNotEmpty() || q.isEmpty()) {
            val shown = if (q.isEmpty()) found.take(PreviewCount) else found
            insetSection(
                key = "found",
                header = "What Tokito found",
                headerStyle = HeaderStyle.Prominent,
                headerAction = if (q.isEmpty() && notifications.size > PreviewCount) "See all" to onOpenFound else null,
                footer = if (notifications.isEmpty()) null else if (q.isEmpty()) "Swipe right when you've dealt with one, left to delete it." else null
            ) {
                if (shown.isEmpty()) {
                    row("none") {
                        EmptyState(
                            icon = AppleSymbols.Tray,
                            title = "Nothing yet",
                            message = "Notifications from your apps collect here once Tokito has access.",
                            compact = true
                        )
                    }
                } else {
                    rows(shown, key = { it.id }, separatorInset = Inset.iconInset) { NotificationRow(it, actions) }
                }
            }
        }

        if (known.isNotEmpty() || q.isEmpty()) {
            val shown = if (q.isEmpty()) known.take(PreviewCount) else known
            insetSection(
                key = "knows",
                header = "What Tokito knows",
                headerStyle = HeaderStyle.Prominent,
                headerAction = if (q.isEmpty() && memories.size > PreviewCount) "See all" to onOpenKnows else null,
                footer = if (memories.isEmpty()) null else "Tokito uses these when you ask about yourself."
            ) {
                if (shown.isEmpty()) {
                    row("none") {
                        EmptyState(
                            icon = AppleSymbols.Bookmark,
                            title = "Nothing yet",
                            message = "Tap + to tell Tokito your branch, your college, the people you work with.",
                            compact = true
                        )
                    }
                } else {
                    rows(shown, key = { it.id }) { MemoryRow(it, actions, onEdit = { m -> editing = m }) }
                }
            }
        }
    }

    if (adding || editing != null) {
        MemoryEditor(
            initial = editing,
            knownCategories = categories,
            onDismiss = { adding = false; editing = null },
            onSave = { key, value, category ->
                actions.onSaveMemory(editing, key, value, category)
                adding = false
                editing = null
            }
        )
    }
}

private val FoundFilters = listOf("All", "New", "Handled")

@Composable
fun FoundScreen(
    notifications: List<NotificationEntity>,
    actions: LibraryActions,
    loading: Boolean = false,
    onClearAll: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val shown = when (filter) {
        1 -> notifications.filter { !it.processed }
        2 -> notifications.filter { it.processed }
        else -> notifications
    }
    val newCount = notifications.count { !it.processed }
    val now = rememberMinute()
    val byDay = remember(shown, now) { shown.groupBy { dayBucket(it.postTime, now) } }

    LargeTitleScaffold(
        title = "What Tokito found",
        subtitle = { LargeTitleSubtitle(if (newCount == 0) "You've dealt with everything" else "$newCount you haven't dealt with") },
        actions = {
            if (notifications.isNotEmpty()) {
                LinkButton(
                    text = "Clear all",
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
        item(key = "filter") {
            SegmentedTabs(
                options = FoundFilters,
                selectedIndex = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(horizontal = Space.gutter).padding(top = Space.m)
            )
        }
        if (loading) {
            skeletonSection("found-all-loading", rows = 5)
            return@LargeTitleScaffold
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppleSymbols.Tray,
                    title = if (notifications.isEmpty()) "Nothing yet" else "Nothing here",
                    message = when (filter) {
                        1 -> "You've dealt with every notification Tokito found."
                        2 -> "Notifications you mark as handled collect here."
                        else -> "Notifications from your apps collect here once Tokito has access."
                    }
                )
            }
        }
        byDay.forEach { (day, items) ->
            insetSection(key = "found-$day", header = day) {
                rows(items, key = { it.id }, separatorInset = Inset.iconInset) { NotificationRow(it, actions, removesWhenHandled = filter == 1) }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = colors.surface,
            title = { Text("Clear everything Tokito found?") },
            text = { Text("This removes all ${notifications.size} captured notifications.") },
            confirmButton = {
                LinkButton(
                    text = "Clear all",
                    color = colors.danger,
                    onClick = {
                        confirmClear = false
                        haptics.confirm()
                        onClearAll()
                    }
                )
            },
            dismissButton = {
                LinkButton(text = "Cancel", onClick = { confirmClear = false })
            }
        )
    }
}

@Composable
fun KnowsScreen(memories: List<Memory>, categories: List<String>, actions: LibraryActions, loading: Boolean = false, onBack: (() -> Unit)? = null) {
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var adding by remember { mutableStateOf(false) }
    val shown = if (kind == null) memories else memories.filter { it.category == kind }
    val byKind = remember(shown) { shown.groupBy { it.category }.toSortedMap() }

    LargeTitleScaffold(
        title = "What Tokito knows",
        subtitle = { LargeTitleSubtitle(if (memories.isEmpty()) "Nothing yet" else "${memories.size} things about you") },
        onBack = onBack,
        actions = {
            BarIconButton(icon = AppleSymbols.Plus, contentDescription = "Add something Tokito should know", onClick = { adding = true })
        }
    ) {
        if (categories.size > 1) {
            item(key = "kinds") {
                val items = remember(categories) {
                    listOf(JellyRadioItem("__all__", "All")) + categories.map { JellyRadioItem(it, it.titleCase()) }
                }
                JellyRadio(
                    items = items,
                    selectedValue = kind ?: "__all__",
                    onSelect = { value, _ -> kind = if (value == "__all__") null else value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter)
                )
            }
        }
        if (loading) {
            skeletonSection("knows-all-loading", rows = 4, withIcon = false)
            return@LargeTitleScaffold
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppleSymbols.Bookmark,
                    title = "Nothing yet",
                    message = "Tap + to tell Tokito your branch, your college, the people you work with."
                )
            }
        }
        byKind.forEach { (category, items) ->
            insetSection(key = "kind-$category", header = category.titleCase()) {
                rows(items, key = { it.id }) { MemoryRow(it, actions, onEdit = { m -> editing = m }, showCategory = false) }
            }
        }
    }

    if (adding || editing != null) {
        MemoryEditor(
            initial = editing,
            knownCategories = categories,
            onDismiss = { adding = false; editing = null },
            onSave = { key, value, category ->
                actions.onSaveMemory(editing, key, value, category)
                adding = false
                editing = null
            }
        )
    }
}
