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
 * grouped list of personal facts (androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_knows)).
 */
@Composable
fun LibraryScreen(
    memories: List<Memory>,
    categories: List<String>,
    actions: LibraryActions,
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
    val known = remember(q, memories) { if (q.isEmpty()) memories else memories.filter { it.matches(q) } }

    val sUses = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_uses)
    val sKnows = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_knows)
    val sSeeAll = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_see_all)
    LargeTitleScaffold(
        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.tab_library),
        subtitle = {
            LargeTitleSubtitle(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_subtitle))
        },
        actions = {
            BarIconButton(
                icon = AppleSymbols.Plus,
                contentDescription = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_add_cd),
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
                placeholder = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_search),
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
                            title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_saved),
                            count = "${memories.size}",
                            icon = AppleSymbols.Bookmark,
                            tint = colors.textHigh,
                            onClick = onOpenKnows,
                            modifier = Modifier.weight(1f)
                        )
                        ShortcutPillTile(
                            title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_vault),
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
                            title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_emails),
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
            skeletonSection("knows-loading", rows = 2, withIcon = false)
            return@LargeTitleScaffold
        }
        if (q.isNotEmpty() && known.isEmpty()) {
            item(key = "no-results") {
                EmptyState(icon = AppleSymbols.Search, title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_no_results), message = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_no_match, q))
            }
        }

        if (known.isNotEmpty() || q.isEmpty()) {
            val shown = if (q.isEmpty()) known.take(PreviewCount) else known
            insetSection(
                key = "knows",
                header = sKnows,
                headerStyle = HeaderStyle.Prominent,
                headerAction = if (q.isEmpty() && memories.size > PreviewCount) sSeeAll to onOpenKnows else null,
                footer = if (memories.isEmpty()) null else sUses
            ) {
                if (shown.isEmpty()) {
                    row("none") {
                        EmptyState(
                            icon = AppleSymbols.Bookmark,
                            title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_nothing_yet),
                            message = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_empty_msg),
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

@Composable
fun KnowsScreen(memories: List<Memory>, categories: List<String>, actions: LibraryActions, loading: Boolean = false, onBack: (() -> Unit)? = null) {
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var adding by remember { mutableStateOf(false) }
    val shown = if (kind == null) memories else memories.filter { it.category == kind }
    val byKind = remember(shown) { shown.groupBy { it.category }.toSortedMap() }

    val sAll = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_all)
    LargeTitleScaffold(
        title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_knows),
        subtitle = { LargeTitleSubtitle(if (memories.isEmpty()) androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_nothing_yet) else androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_things, memories.size)) },
        onBack = onBack,
        actions = {
            BarIconButton(icon = AppleSymbols.Plus, contentDescription = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_add_cd), onClick = { adding = true })
        }
    ) {
        if (categories.size > 1) {
            item(key = "kinds") {
                val items = remember(categories) {
                    listOf(JellyRadioItem("__all__", sAll)) + categories.map { JellyRadioItem(it, it.titleCase()) }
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
                    title = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_nothing_yet),
                    message = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.lb_empty_msg)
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
