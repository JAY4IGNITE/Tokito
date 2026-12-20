package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Actions exposed in the top-right profile & settings menu across root tabs. */
class AppMenuActions(
    val profileName: String? = null,
    val onPersonalDetails: () -> Unit,
    val onBackup: () -> Unit,
    val onAppearance: () -> Unit,
    val onSettings: () -> Unit
)

val LocalAppMenu = staticCompositionLocalOf<AppMenuActions?> { null }

/**
 * Circular glass-styled menu button (inspired by Echo-Music's outlined circular settings/more button).
 */
@Composable
fun AppMenuButton() {
    val actions = LocalAppMenu.current ?: return
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    var open by remember { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier
                .size(40.dp)
                .pressScale(interaction, pressed = 0.92f)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                    haptics.tick()
                    open = true
                }
                .semantics { contentDescription = T.s(R.string.am_menu) },
            contentAlignment = Alignment.Center
        ) {
            val initial = actions.profileName?.trim()?.takeIf { it.isNotEmpty() }
            val photoUrl = com.teamtokito.tokito.account.SessionManager.currentUser?.photoUrl
            if (initial != null || photoUrl != null) {
                Avatar(initial = initial, size = 34.dp, fallback = AppleSymbols.Person, photoUrl = photoUrl)
            } else {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardTranslucent)
                        .border(0.5.dp, colors.cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppleSymbols.Person, contentDescription = null, tint = colors.textHigh, modifier = Modifier.size(18.dp))
                }
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = MaterialTheme.shapes.large,
            containerColor = colors.surface,
            modifier = Modifier.widthIn(min = 230.dp)
        ) {
            MenuItem(T.s(R.string.am_personal), AppleSymbols.PersonCard, colors.textHigh) { open = false; actions.onPersonalDetails() }
            MenuItem(T.s(R.string.am_backup), AppleSymbols.Cloud, colors.textHigh) { open = false; actions.onBackup() }
            MenuItem(T.s(R.string.am_appearance), AppleSymbols.Appearance, colors.textHigh) { open = false; actions.onAppearance() }
            HorizontalDivider(color = colors.separator, thickness = 0.5.dp)
            MenuItem(T.s(R.string.am_settings), AppleSymbols.Gear, colors.textHigh) { open = false; actions.onSettings() }
        }
    }
}

@Composable
private fun MenuItem(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    labelColor: Color = Tokito.colors.textHigh,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge, color = labelColor) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = iconTint) },
        onClick = onClick
    )
}
