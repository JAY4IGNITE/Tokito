package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.teamtokito.tokito.R
import com.teamtokito.tokito.security.Permission
import com.teamtokito.tokito.security.Rbac
import com.teamtokito.tokito.security.ScanGuardActivity
import com.teamtokito.tokito.sync.ThreatSync
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** While the screen is open and a laptop is paired, pick up its changes this often. */
private const val POLL_MS = 5_000L

/** Pair with the laptop agent, block a domain on both, and see what was synced. */
@Composable
fun DeviceSyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var tick by remember { mutableIntStateOf(0) }
    var code by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var busy by remember { mutableStateOf(false) }

    val paired = remember(tick) { ThreatSync.pairedWith(context) }
    val blocked = remember(tick) { ThreatSync.blockedDomains(context) }
    val history = remember(tick) { ThreatSync.history(context).take(50) }
    val prints = remember(tick) { ThreatSync.fingerprints(context) }
    val lastSync = remember(tick) { ThreatSync.lastSyncTime(context) }
    val lastHost = remember(tick) { ThreatSync.lastConnectedHost(context) }
    val peerPort = remember(tick) { ThreatSync.peerPort(context) }
    val canBlock = Rbac.can(context, Permission.ManageBlocklist)
    val canSync = Rbac.can(context, Permission.ManageSync)
    val forbidden = context.getString(R.string.rl_forbidden)
    val synced = context.getString(R.string.ds_synced)

    fun run(block: suspend () -> Result<*>) {
        if (busy) return
        busy = true
        scope.launch {
            val r = block()
            busy = false
            val err = r.exceptionOrNull()?.message
            message = if (err != null) err to true else synced to false
            if (r.isSuccess) haptics.confirm() else haptics.reject()
            tick++
        }
    }

    // While the screen is open and a laptop is paired, pick up its changes every few seconds.
    LaunchedEffect(paired) {
        while (paired != null && Rbac.can(context, Permission.ManageSync)) {
            val prevDomains = ThreatSync.blockedDomains(context)
            val prevHistoryTop = ThreatSync.history(context).firstOrNull()?.id
            ThreatSync.sync(context)
                .onSuccess {
                    val changed = ThreatSync.blockedDomains(context) != prevDomains ||
                        ThreatSync.history(context).firstOrNull()?.id != prevHistoryTop
                    if (changed) tick++
                    if (message?.second == true) message = null
                }
                .onFailure { message = (it.message ?: synced) to true }
            delay(POLL_MS)
        }
    }

    LargeTitleScaffold(
        title = context.getString(R.string.ds_title),
        subtitle = { LargeTitleSubtitle(paired?.let { context.getString(R.string.ds_paired_with, it) } ?: context.getString(R.string.ds_not_paired)) },
        onBack = onBack
    ) {
        message?.let { (m, isError) ->
            item(key = "msg") {
                val tint = if (isError) colors.danger else colors.accentText
                Text(
                    m,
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

        if (paired == null) {
            insetSection("pair", header = context.getString(R.string.ds_pair_h), footer = context.getString(R.string.ds_pair_f)) {
                row("scan") {
                    InsetRow(
                        title = context.getString(R.string.ds_scan), icon = AppleSymbols.QrCode, chevron = true,
                        onClick = { if (canSync) ScanGuardActivity.open(context) else message = forbidden to true }
                    )
                }
            }
            item(key = "paste") {
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.gutter).padding(top = Space.l), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s)) {
                    TokitoTextField(value = code, onValueChange = { code = it }, placeholder = context.getString(R.string.ds_code_ph), singleLine = false)
                    PrimaryButton(text = context.getString(R.string.ds_pair), enabled = code.isNotBlank() && !busy, onClick = {
                        if (!canSync) { message = forbidden to true; return@PrimaryButton }
                        run {
                            ThreatSync.pair(context, code).fold(
                                onSuccess = {
                                    code = ""
                                    ThreatSync.sync(context).fold(
                                        onSuccess = { Result.success(it) },
                                        onFailure = { syncErr ->
                                            Result.failure(IllegalStateException(context.getString(R.string.ds_paired_only, syncErr.message ?: "")))
                                        }
                                    )
                                },
                                onFailure = { Result.failure(it) }
                            )
                        }
                    })
                }
            }
        } else {
            insetSection("laptop", header = context.getString(R.string.ds_laptop_h), footer = prints?.let { context.getString(R.string.ds_fingerprints, it.first, it.second) }) {
                row("status") {
                    val syncSummary = if (lastSync > 0L) {
                        context.getString(R.string.ds_last_sync, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(lastSync)))
                    } else {
                        context.getString(R.string.ds_never_synced)
                    }
                    val addr = if (lastHost != null && peerPort != null) "$lastHost:$peerPort" else null
                    InsetRow(
                        title = syncSummary,
                        subtitle = addr?.let { "${context.getString(R.string.ds_host_label)}: $it" },
                        icon = if (lastSync > 0L) AppleSymbols.CheckCircle else AppleSymbols.Clock,
                        iconTint = if (lastSync > 0L) colors.success else colors.textMid
                    )
                }
                row("syncnow") {
                    InsetRow(
                        title = context.getString(R.string.ds_sync_now), icon = AppleSymbols.ArrowCounterClockwise, enabled = !busy,
                        onClick = { if (canSync) run { ThreatSync.sync(context) } else message = forbidden to true }
                    )
                }
                row("unpair") {
                    InsetRow(
                        title = context.getString(R.string.ds_unpair), icon = AppleSymbols.Block, destructive = true,
                        onClick = { if (canSync) { ThreatSync.unpair(context); tick++ } else message = forbidden to true }
                    )
                }
            }
        }

        insetSection("block", header = context.getString(R.string.ds_blocked_h, blocked.size), footer = if (canBlock) null else context.getString(R.string.ds_read_only)) {
            blocked.forEach { d ->
                row("d-$d") {
                    InsetRow(
                        title = d, icon = AppleSymbols.ShieldAlert, iconTint = colors.danger,
                        trailing = {
                            LinkButton(text = context.getString(R.string.ds_unblock), onClick = {
                                if (canBlock) run { ThreatSync.unblock(context, d) } else message = forbidden to true
                            })
                        }
                    )
                }
            }
        }
        item(key = "add") {
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.gutter).padding(top = Space.xxl), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s)) {
                TokitoTextField(value = domain, onValueChange = { domain = it }, placeholder = context.getString(R.string.ds_domain_ph), keyboardType = KeyboardType.Uri)
                PrimaryButton(text = context.getString(R.string.ds_block), enabled = domain.isNotBlank() && !busy, onClick = {
                    if (!canBlock) { message = forbidden to true; return@PrimaryButton }
                    val d = domain
                    run { ThreatSync.block(context, d).also { if (it.isSuccess) domain = "" } }
                })
            }
        }

        insetSection("history", header = context.getString(R.string.ds_history_h)) {
            if (history.isEmpty()) row("none") { InsetRow(title = context.getString(R.string.ds_history_none)) }
            history.forEach { e ->
                row("h-${e.id}") {
                    if (e.kind == "seen") {
                        val levelLabel = context.getString(if (e.action == "danger") R.string.ds_level_danger else R.string.ds_level_caution)
                        InsetRow(
                            title = "${context.getString(R.string.ds_flagged)} ${e.value}",
                            subtitle = listOf(context.getString(R.string.ds_local), levelLabel, DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(e.ts))).joinToString(" · "),
                            icon = AppleSymbols.ShieldAlert,
                            iconTint = if (e.action == "danger") colors.danger else colors.warning
                        )
                    } else {
                        val what = if (e.value.isEmpty()) e.reason else "${if (e.action == "add") context.getString(R.string.ds_blocked) else context.getString(R.string.ds_unblocked)} ${e.value}"
                        val dir = context.getString(if (e.direction == "in") R.string.ds_dir_in else R.string.ds_dir_out, e.peerName)
                        val status = context.getString(when (e.status) { "applied" -> R.string.ds_status_applied; "failed" -> R.string.ds_status_failed; else -> R.string.ds_status_rejected })
                        InsetRow(
                            title = what,
                            subtitle = listOf(status, dir, "${e.latencyMs} ms", DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(e.ts))).plus(listOfNotNull(e.reason.takeIf { it.isNotEmpty() && e.value.isNotEmpty() })).joinToString(" · "),
                            iconTint = if (e.status == "applied") colors.textMid else colors.danger
                        )
                    }
                }
            }
        }
    }
}
