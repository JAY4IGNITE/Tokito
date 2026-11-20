package com.teamtokito.tokito.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.Routes
import com.teamtokito.tokito.ui.components.GlassEdge
import com.teamtokito.tokito.ui.components.GlassSurface
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito

enum class Tab(val route: String, val label: String, val icon: ImageVector, val activeIcon: ImageVector) {
    Today(Routes.TODAY, "Today", Icons.Outlined.Today, Icons.Rounded.Today),
    Ask(Routes.ASK, "Ask", Icons.Outlined.ChatBubbleOutline, Icons.Rounded.ChatBubble),
    Library(Routes.LIBRARY, "Library", Icons.AutoMirrored.Outlined.LibraryBooks, Icons.AutoMirrored.Rounded.LibraryBooks)
}

/** Standard Apple UITabBar height (49-52dp) plus system navigation insets. */
val TabBarHeight = 50.dp
val TabBarBottomGap = 0.dp

/**
 * Native iOS-style Tab Bar:
 *  - Docked to bottom of the viewport, full-width, with content scrolling underneath.
 *  - Frosted glass translucent material (Apple Thin Material) with a 0.5dp top hairline separator.
 *  - Equal distribution of tabs with standard iOS typography (10sp captions) and SF-style glyphs.
 *  - Integrated Voice Assistant action styled as a native Apple intelligence action.
 */
@Composable
fun TokitoTabBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val tabs = Tab.entries

    Column(modifier = modifier.fillMaxWidth()) {
        // iOS 0.5dp top hairline separator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.separator)
        )

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            edge = GlassEdge.Outline
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(TabBarHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selected
                    TabItem(
                        tab = tab,
                        selected = isSelected,
                        onClick = {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(tab)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Dedicated Apple-style Voice Assistant tab action
                VoiceTabItem(
                    onClick = {
                        haptics.press()
                        onMic()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TabItem(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val targetTint = when {
        selected -> colors.accent
        pressed -> colors.textHigh
        else -> colors.textMid
    }
    val tint by animateColorAsState(targetTint, Motion.snappy(), label = "tabTint")

    Column(
        modifier = modifier
            .fillMaxHeight()
            .pressScale(interaction, pressed = 0.94f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
                this.contentDescription = "${tab.label} tab"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) tab.activeIcon else tab.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun VoiceTabItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint by animateColorAsState(if (pressed) colors.accentDeep else colors.accent, Motion.snappy(), label = "voiceTint")

    Column(
        modifier = modifier
            .fillMaxHeight()
            .pressScale(interaction, pressed = 0.94f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = "Voice Assistant"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.accentWash),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Voice",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = tint,
            fontWeight = FontWeight.Medium
        )
    }
}
