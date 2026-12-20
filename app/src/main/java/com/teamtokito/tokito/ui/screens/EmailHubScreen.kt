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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.EmailAccountEntity
import com.teamtokito.tokito.email.EmailComposeRequest
import com.teamtokito.tokito.email.EmailFolder
import com.teamtokito.tokito.email.EmailOAuthManager
import com.teamtokito.tokito.email.EmailProvider
import com.teamtokito.tokito.email.EmailRepository
import com.teamtokito.tokito.email.EmailThreatNotifier
import com.teamtokito.tokito.email.EmailThreatScanner
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.BarIconButton
import com.teamtokito.tokito.ui.components.ChipButton
import com.teamtokito.tokito.ui.components.EmptyState
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.SearchField
import com.teamtokito.tokito.ui.components.SecondaryButton
import com.teamtokito.tokito.ui.components.SegmentedTabs
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.StatusPill
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailHubScreen(onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.getDatabase(context).emailDao() }

    val accounts by remember { dao.observeAccounts() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var folderIdx by rememberSaveable { mutableIntStateOf(0) }
    val activeFolder = EmailFolder.entries[folderIdx]
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val allEmails by remember(activeFolder) {
        dao.observeEmailsAllAccounts(activeFolder.name)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val filteredEmails = remember(allEmails, selectedAccountId, searchQuery) {
        val q = searchQuery.trim()
        allEmails.filter { email ->
            val okAcc = selectedAccountId == null || email.accountId == selectedAccountId
            val okQ = q.isEmpty() ||
                email.subject.contains(q, ignoreCase = true) ||
                email.fromAddress.contains(q, ignoreCase = true) ||
                email.snippet.contains(q, ignoreCase = true) ||
                email.bodyText.contains(q, ignoreCase = true)
            okAcc && okQ
        }
    }

    var busy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var readingEmail by remember { mutableStateOf<CachedEmailEntity?>(null) }
    var showCompose by remember { mutableStateOf(false) }
    var composeInitialTo by remember { mutableStateOf("") }
    var composeInitialSubject by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<CachedEmailEntity?>(null) }
    var confirmDisconnect by remember { mutableStateOf<EmailAccountEntity?>(null) }
    var connecting by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }
    var alertsOn by remember { mutableStateOf(EmailThreatNotifier.isEnabled(context)) }
    val gmailReady = remember { EmailOAuthManager.isConfigured(EmailProvider.GMAIL) }

    fun connectProvider(provider: EmailProvider) {
        if (busy) return
        busy = true
        connecting = true
        statusBanner = null
        scope.launch {
            val res = EmailOAuthManager.startConnect(context, provider)
            busy = false
            connecting = false
            res.onSuccess { addr ->
                haptics.confirm()
                statusBanner = T.s(R.string.em_connected, addr, provider.label) to false
            }.onFailure { err ->
                haptics.reject()
                statusBanner = (err.message ?: T.s(R.string.em_conn_fail, provider.label)) to true
            }
        }
    }

    LargeTitleScaffold(
        title = T.s(R.string.lb_emails),
        subtitle = {
            LargeTitleSubtitle(
                if (accounts.isEmpty()) T.s(R.string.em_sub0)
                else T.s(R.string.em_sub_n, accounts.size)
            )
        },
        onBack = onBack,
        actions = {
            if (accounts.isNotEmpty()) {
                BarIconButton(
                    icon = AppleSymbols.ArrowCounterClockwise,
                    contentDescription = T.s(R.string.em_sync),
                    tint = colors.textHigh,
                    onClick = {
                        if (busy) return@BarIconButton
                        busy = true
                        statusBanner = null
                        scope.launch {
                            val (count, errors) = EmailRepository.syncAllAccounts(context, activeFolder)
                            busy = false
                            if (errors.isEmpty()) {
                                haptics.confirm()
                                statusBanner = T.s(R.string.em_synced, count, activeFolder.label.lowercase()) to false
                            } else {
                                haptics.reject()
                                statusBanner = errors.first() to true
                            }
                        }
                    }
                )
                BarIconButton(
                    icon = AppleSymbols.Plus,
                    contentDescription = T.s(R.string.em_write),
                    tint = colors.accent,
                    onClick = {
                        composeInitialTo = ""
                        composeInitialSubject = ""
                        showCompose = true
                    }
                )
                BarIconButton(
                    icon = AppleSymbols.Gear,
                    contentDescription = T.s(R.string.em_accounts_alerts),
                    tint = colors.textHigh,
                    onClick = { showAccounts = true }
                )
            }
        }
    ) {
        if (busy) {
            item(key = "email-busy") {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Space.gutter))
            }
        }
        if (connecting) {
            item(key = "email-connecting") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(T.s(R.string.em_finish), style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
                    LinkButton(text = T.s(R.string.c_cancel), onClick = { EmailOAuthManager.cancelPending() })
                }
            }
        }

        statusBanner?.let { (msg, isErr) ->
            item(key = "email-status") {
                val tint = if (isErr) colors.danger else colors.accentText
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter, vertical = Space.xs)
                        .clip(RoundedCornerShape(Space.fieldRadius))
                        .background(tint.copy(alpha = 0.10f))
                        .padding(horizontal = Space.l, vertical = Space.m)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }

        if (accounts.size > 1) {
            item(key = "email-account-filter") {
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter, vertical = Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    ChipButton(
                        label = T.s(R.string.c_all),
                        tint = if (selectedAccountId == null) colors.accent else colors.textMid,
                        onClick = { selectedAccountId = null }
                    )
                    accounts.forEach { acc ->
                        ChipButton(
                            label = acc.emailAddress,
                            tint = if (selectedAccountId == acc.id) colors.accent else colors.textMid,
                            onClick = { selectedAccountId = if (selectedAccountId == acc.id) null else acc.id }
                        )
                    }
                }
            }
        }

        if (accounts.isNotEmpty()) {
            item(key = "email-folders-search") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    SegmentedTabs(
                        options = EmailFolder.entries.map { it.label },
                        selectedIndex = folderIdx,
                        onSelect = { idx ->
                            folderIdx = idx
                            val f = EmailFolder.entries[idx]
                            scope.launch {
                                busy = true
                                EmailRepository.syncAllAccounts(context, f)
                                busy = false
                            }
                        }
                    )
                    SearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = T.s(R.string.em_search, activeFolder.label.lowercase())
                    )
                }
            }
        }


        if (accounts.isEmpty()) {
            item(key = "email-empty-accounts") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.xxxl, vertical = Space.xxxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.m)
                ) {
                    Box(
                        modifier = Modifier.size(72.dp).clip(CircleShape).background(colors.accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppleSymbols.Envelope, contentDescription = null, tint = colors.accent, modifier = Modifier.size(32.dp))
                    }
                    Text(T.s(R.string.em_connect), style = MaterialTheme.typography.titleLarge, color = colors.textHigh)
                    Text(
                        T.s(R.string.em_connect_d),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMid,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(Space.s))
                    if (gmailReady) {
                        PrimaryButton(text = T.s(R.string.em_connect), enabled = !busy, onClick = { connectProvider(EmailProvider.GMAIL) })
                        Text(
                            T.s(R.string.em_google_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMid,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    } else {
                        Text(
                            T.s(R.string.em_unavail),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMid,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        } else if (filteredEmails.isEmpty()) {
            item(key = "email-empty-list") {
                EmptyState(
                    icon = AppleSymbols.Envelope,
                    title = T.s(R.string.em_none, activeFolder.label),
                    message = T.s(R.string.em_none_d)
                )
            }
        } else {
            insetSection(key = "email-list", header = "${activeFolder.label} (${filteredEmails.size})") {
                rows(filteredEmails, key = { it.id }, separatorInset = Inset.iconInset) { item ->
                    val timeLabel = remember(item.receivedAt) {
                        SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(item.receivedAt))
                    }
                    InsetRow(
                        title = item.subject,
                        subtitle = when (item.threatLevel) {
                            EmailThreatScanner.DANGER -> T.s(R.string.em_likely, item.fromAddress.ifBlank { item.toAddresses })
                            EmailThreatScanner.SUSPICIOUS -> T.s(R.string.em_susp, item.fromAddress.ifBlank { item.toAddresses })
                            else -> "${item.fromAddress.ifBlank { item.toAddresses }} · ${item.snippet}"
                        },
                        icon = when {
                            item.threatLevel > 0 -> AppleSymbols.ShieldAlert
                            item.isUnread -> AppleSymbols.Envelope
                            else -> AppleSymbols.DocText
                        },
                        iconTint = when {
                            item.threatLevel == EmailThreatScanner.DANGER -> colors.danger
                            item.threatLevel == EmailThreatScanner.SUSPICIOUS -> colors.warning
                            item.isUnread -> colors.accent
                            else -> colors.textMid
                        },
                        value = timeLabel,
                        chevron = true,
                        onClick = { readingEmail = item }
                    )
                }
            }
        }
    }

    if (showAccounts) {
        AccountsSheet(
            accounts = accounts,
            alertsOn = alertsOn,
            canAdd = gmailReady && !busy,
            onAlerts = { on ->
                alertsOn = on
                EmailThreatNotifier.setEnabled(context, on)
                haptics.tick()
            },
            onAdd = {
                showAccounts = false
                connectProvider(EmailProvider.GMAIL)
            },
            onDisconnect = { acc ->
                showAccounts = false
                haptics.tick()
                confirmDisconnect = acc
            },
            onDismiss = { showAccounts = false }
        )
    }

    readingEmail?.let { mail ->
        ModalBottomSheet(
            onDismissRequest = { readingEmail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Space.gutter)
                    .padding(bottom = Space.l)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(text = mail.provider, tint = colors.accent)
                    if (mail.isUnread) StatusPill(text = T.s(R.string.em_unread), tint = colors.warning)
                    if (mail.threatLevel == EmailThreatScanner.DANGER) StatusPill(text = T.s(R.string.em_likely_s), tint = colors.danger, icon = AppleSymbols.ShieldAlert)
                    else if (mail.threatLevel == EmailThreatScanner.SUSPICIOUS) StatusPill(text = T.s(R.string.em_susp_s), tint = colors.warning, icon = AppleSymbols.ShieldAlert)
                }
                if (mail.threatLevel > 0) {
                    val tint = if (mail.threatLevel == EmailThreatScanner.DANGER) colors.danger else colors.warning
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(tint.copy(alpha = 0.12f))
                            .padding(Space.m)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        Text(
                            if (mail.threatLevel == EmailThreatScanner.DANGER) T.s(R.string.em_dont) else T.s(R.string.em_careful),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textHigh
                        )
                        mail.threatReasons.lines().filter { it.isNotBlank() }.forEach { reason ->
                            Text("• ${com.teamtokito.tokito.security.ReasonText.localize(reason)}", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                        }
                    }
                }
                Text(mail.subject, style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
                if (mail.fromAddress.isNotBlank()) {
                    Text(T.s(R.string.em_from, mail.fromAddress), style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
                if (mail.toAddresses.isNotBlank()) {
                    Text(T.s(R.string.em_to, mail.toAddresses), style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = mail.bodyText.ifBlank { mail.snippet },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textHigh
                )
                Spacer(Modifier.height(Space.m))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (mail.threatLevel > 0) PrimaryButton(
                            text = T.s(R.string.em_report),
                            onClick = {
                                readingEmail = null
                                busy = true
                                scope.launch {
                                    val res = EmailRepository.reportSpam(context, mail)
                                    busy = false
                                    res.onSuccess {
                                        haptics.confirm()
                                        statusBanner = T.s(R.string.em_moved_spam) to false
                                    }.onFailure {
                                        haptics.reject()
                                        statusBanner = (it.message ?: T.s(R.string.em_nomove_spam)) to true
                                    }
                                }
                            }
                        ) else PrimaryButton(
                            text = T.s(R.string.cr_reply),
                            onClick = {
                                val replyTarget = mail.fromAddress.substringAfter('<').substringBefore('>').trim()
                                composeInitialTo = replyTarget
                                composeInitialSubject = if (mail.subject.startsWith("Re:", ignoreCase = true)) mail.subject else "Re: ${mail.subject}"
                                readingEmail = null
                                showCompose = true
                            }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        SecondaryButton(
                            text = T.s(R.string.c_delete),
                            onClick = {
                                confirmDelete = mail
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCompose && accounts.isNotEmpty()) {
        ComposeEmailSheet(
            accounts = accounts,
            initialTo = composeInitialTo,
            initialSubject = composeInitialSubject,
            onDismiss = { showCompose = false },
            onSaveDraft = { acc, req ->
                showCompose = false
                busy = true
                scope.launch {
                    val res = EmailRepository.createDraft(context, acc.id, req)
                    busy = false
                    res.onSuccess {
                        haptics.confirm()
                        statusBanner = T.s(R.string.em_draft_ok, acc.emailAddress) to false
                    }.onFailure {
                        haptics.reject()
                        statusBanner = (it.message ?: T.s(R.string.em_draft_fail)) to true
                    }
                }
            },
            onSend = { acc, req ->
                showCompose = false
                busy = true
                scope.launch {
                    val res = EmailRepository.sendEmail(context, acc.id, req)
                    busy = false
                    res.onSuccess {
                        haptics.confirm()
                        statusBanner = T.s(R.string.em_sent, acc.emailAddress) to false
                    }.onFailure {
                        haptics.reject()
                        statusBanner = (it.message ?: T.s(R.string.em_send_fail)) to true
                    }
                }
            }
        )
    }

    confirmDelete?.let { mail ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = colors.surface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(T.s(R.string.em_trash_q), color = colors.textHigh) },
            text = { Text(T.s(R.string.em_trash_d, mail.subject, mail.provider), color = colors.textMid) },
            confirmButton = {
                LinkButton(
                    text = T.s(R.string.c_delete),
                    color = colors.danger,
                    onClick = {
                        confirmDelete = null
                        readingEmail = null
                        busy = true
                        scope.launch {
                            val res = EmailRepository.deleteEmail(context, mail)
                            busy = false
                            res.onSuccess {
                                haptics.confirm()
                                statusBanner = T.s(R.string.em_trashed, mail.subject) to false
                            }.onFailure {
                                haptics.reject()
                                statusBanner = (it.message ?: T.s(R.string.em_del_fail)) to true
                            }
                        }
                    }
                )
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmDelete = null }) }
        )
    }

    confirmDisconnect?.let { acc ->
        AlertDialog(
            onDismissRequest = { confirmDisconnect = null },
            containerColor = colors.surface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(T.s(R.string.em_disc_q), color = colors.textHigh) },
            text = { Text(T.s(R.string.em_disc_d, acc.emailAddress, acc.provider), color = colors.textMid) },
            confirmButton = {
                LinkButton(
                    text = T.s(R.string.em_disc),
                    color = colors.danger,
                    onClick = {
                        confirmDisconnect = null
                        if (selectedAccountId == acc.id) selectedAccountId = null
                        scope.launch {
                            EmailRepository.disconnectAccount(context, acc.id)
                            haptics.confirm()
                            statusBanner = T.s(R.string.em_disced, acc.emailAddress) to false
                        }
                    }
                )
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmDisconnect = null }) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposeEmailSheet(
    accounts: List<EmailAccountEntity>,
    initialTo: String,
    initialSubject: String,
    onDismiss: () -> Unit,
    onSaveDraft: (EmailAccountEntity, EmailComposeRequest) -> Unit,
    onSend: (EmailAccountEntity, EmailComposeRequest) -> Unit
) {
    val colors = Tokito.colors
    var accountIndex by remember { mutableIntStateOf(0) }
    val selectedAccount = accounts.getOrElse(accountIndex) { accounts.first() }
    var to by remember { mutableStateOf(initialTo) }
    var subject by remember { mutableStateOf(initialSubject) }
    var body by remember { mutableStateOf("") }
    var confirmSend by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.l)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            Text(T.s(R.string.em_new), style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)
            if (accounts.size > 1) androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                accounts.forEachIndexed { idx, acc ->
                    ChipButton(
                        label = acc.emailAddress,
                        tint = if (idx == accountIndex) Tokito.colors.accent else Tokito.colors.textMid,
                        onClick = { accountIndex = idx }
                    )
                }
            }
            TokitoTextField(value = to, onValueChange = { to = it }, label = T.s(R.string.em_to_label), placeholder = T.s(R.string.em_to_ph))
            TokitoTextField(value = subject, onValueChange = { subject = it }, label = T.s(R.string.em_subject), placeholder = T.s(R.string.em_subject_ph))
            TokitoTextField(value = body, onValueChange = { body = it }, label = T.s(R.string.em_message), placeholder = T.s(R.string.em_write_ph), singleLine = false)
            Spacer(Modifier.height(Space.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    SecondaryButton(
                        text = T.s(R.string.em_save_draft),
                        enabled = to.isNotBlank(),
                        onClick = { onSaveDraft(selectedAccount, EmailComposeRequest(to.trim(), subject.trim(), body.trim())) }
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    PrimaryButton(
                        text = T.s(R.string.c_send),
                        enabled = to.isNotBlank() && (subject.isNotBlank() || body.isNotBlank()),
                        onClick = { confirmSend = true }
                    )
                }
            }
        }
    }

    if (confirmSend) {
        AlertDialog(
            onDismissRequest = { confirmSend = false },
            containerColor = colors.surface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(T.s(R.string.em_send_q), color = colors.textHigh) },
            text = { Text(T.s(R.string.em_send_d, selectedAccount.emailAddress, to.trim()), color = colors.textMid) },
            confirmButton = {
                LinkButton(
                    text = T.s(R.string.em_send_now),
                    onClick = {
                        confirmSend = false
                        onSend(selectedAccount, EmailComposeRequest(to.trim(), subject.trim(), body.trim()))
                    }
                )
            },
            dismissButton = { LinkButton(text = T.s(R.string.c_cancel), onClick = { confirmSend = false }) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountsSheet(
    accounts: List<EmailAccountEntity>,
    alertsOn: Boolean,
    canAdd: Boolean,
    onAlerts: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onDisconnect: (EmailAccountEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = Tokito.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Space.gutter)
                .padding(bottom = Space.l)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.l)
        ) {
            Text(T.s(R.string.em_accounts), style = MaterialTheme.typography.headlineSmall, color = colors.textHigh)

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                accounts.forEach { acc ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(acc.emailAddress, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(acc.provider, style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                        }
                        LinkButton(text = T.s(R.string.em_disc), color = colors.danger, style = MaterialTheme.typography.bodyMedium, onClick = { onDisconnect(acc) })
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(T.s(R.string.em_alerts), style = MaterialTheme.typography.bodyLarge, color = colors.textHigh)
                    Text(T.s(R.string.em_alerts_d), style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                }
                androidx.compose.material3.Switch(checked = alertsOn, onCheckedChange = onAlerts)
            }

            SecondaryButton(text = T.s(R.string.em_add), enabled = canAdd, onClick = onAdd)
        }
    }
}
