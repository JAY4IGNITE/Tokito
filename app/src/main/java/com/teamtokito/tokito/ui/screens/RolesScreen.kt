package com.teamtokito.tokito.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.fragment.app.FragmentActivity
import com.teamtokito.tokito.R
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.AuditLog
import com.teamtokito.tokito.security.Permission
import com.teamtokito.tokito.security.Rbac
import com.teamtokito.tokito.security.Role
import com.teamtokito.tokito.security.findActivity
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Who is using this phone (owner, family member, admin), the privacy switch, and the admin's audit log. */
@Composable
fun RolesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var tick by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val role = remember(tick) { Rbac.current(context) }
    val canSettings = Rbac.can(role, Permission.ChangeSettings)
    var keepText by remember { mutableStateOf(com.teamtokito.tokito.security.Privacy.keepMessageText(context)) }
    val audit = remember(tick) { if (Rbac.can(role, Permission.ViewAuditLog)) AuditLog.entries(context).take(50) else emptyList() }
    val forbidden = context.getString(R.string.rl_forbidden)
    val unlockTitle = context.getString(R.string.rl_unlock_title)
    val unlockSub = context.getString(R.string.rl_unlock_sub)

    fun labelOf(r: Role) = when (r) {
        Role.Owner -> R.string.rl_owner
        Role.Family -> R.string.rl_family
        Role.Admin -> R.string.rl_admin
    }

    LargeTitleScaffold(
        title = context.getString(R.string.rl_title),
        subtitle = { LargeTitleSubtitle(context.getString(R.string.rl_current, context.getString(labelOf(role)))) },
        onBack = onBack
    ) {
        message?.let { msg ->
            item(key = "role-msg") {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter, vertical = Space.xs)
                        .clip(RoundedCornerShape(Space.fieldRadius))
                        .background(colors.danger.copy(alpha = 0.10f))
                        .padding(horizontal = Space.l, vertical = Space.m)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
        insetSection("roles", header = context.getString(R.string.rl_who_h), footer = context.getString(R.string.rl_who_f)) {
            Role.entries.forEach { r ->
                row("role-${r.name}", com.teamtokito.tokito.ui.components.Inset.iconInset) {
                    InsetRow(
                        title = context.getString(labelOf(r)),
                        subtitle = context.getString(when (r) { Role.Owner -> R.string.rl_owner_d; Role.Family -> R.string.rl_family_d; Role.Admin -> R.string.rl_admin_d }),
                        icon = AppleSymbols.Person,
                        iconTint = if (r == role) colors.accent else colors.textMid,
                        trailing = if (r == role) {
                            { Icon(AppleSymbols.Checkmark, contentDescription = context.getString(R.string.c_selected), tint = colors.accent) }
                        } else null,
                        onClick = {
                            if (r == role) return@InsetRow
                            scope.launch {
                                // Going up a level (Family to Owner, Owner to Admin) needs the device owner's fingerprint or PIN.
                                var verified = !Rbac.needsOwnerVerification(role, r)
                                if (!verified) {
                                    val activity = context.findActivity() as? FragmentActivity
                                    verified = activity != null &&
                                        AppLock.authenticate(activity, unlockTitle, unlockSub) == AppLock.Outcome.Unlocked
                                }
                                message = Rbac.switchTo(context, r, ownerVerified = verified)
                                if (message == null) haptics.confirm() else haptics.reject()
                                tick++
                            }
                        }
                    )
                }
            }
        }

        insetSection("privacy", header = context.getString(R.string.rl_privacy_h), footer = context.getString(R.string.rl_privacy_f)) {
            row("keep") {
                InsetRow(
                    title = context.getString(R.string.rl_keep_text), icon = AppleSymbols.Shield,
                    trailing = {
                        SquishSwitch(checked = keepText, onCheckedChange = {
                            if (canSettings) {
                                keepText = it
                                com.teamtokito.tokito.security.Privacy.setKeepMessageText(context, it)
                                AuditLog.record(context, "privacy.keep_text", if (it) "on" else "off", "")
                            } else { message = forbidden; AuditLog.record(context, "privacy.keep_text", "forbidden", "") }
                            tick++
                        })
                    }
                )
            }
        }

        if (audit.isNotEmpty() || Rbac.can(role, Permission.ViewAuditLog)) {
            insetSection("audit", header = context.getString(R.string.rl_audit_h)) {
                if (audit.isEmpty()) row("none") { InsetRow(title = context.getString(R.string.ds_history_none)) }
                audit.forEachIndexed { i, e ->
                    row("a$i-${e.ts}") {
                        InsetRow(
                            title = e.action,
                            subtitle = "${e.role} · ${e.outcome}${if (e.target.isNotEmpty()) " · #${e.target}" else ""} · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(e.ts))}",
                            iconTint = if (e.outcome == "ok") colors.success else colors.warning
                        )
                    }
                }
            }
        }
    }
}
