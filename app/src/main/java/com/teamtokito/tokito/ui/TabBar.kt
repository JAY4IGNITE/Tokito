package com.teamtokito.tokito.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.RowScope
import com.teamtokito.tokito.R
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.Routes
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.GlassEdge
import com.teamtokito.tokito.ui.components.GlassSurface
import com.teamtokito.tokito.ui.components.LocalGlass
import com.teamtokito.tokito.ui.components.LocalTabBarScrollConnection
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBar
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBarDefaults
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBarInlineBehavior
import com.teamtokito.tokito.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.teamtokito.tokito.ui.components.isGlassSupported
import com.teamtokito.tokito.ui.components.liquidGlass
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.rememberReducedTransparency
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.LocalThemeConfig
import com.teamtokito.tokito.ui.theme.Tokito
import androidx.compose.runtime.getValue

enum class Tab(val route: String, @androidx.annotation.StringRes val labelRes: Int, val icon: ImageVector, val activeIcon: ImageVector) {
    Today(Routes.TODAY, com.teamtokito.tokito.R.string.tab_today, AppleSymbols.Calendar, AppleSymbols.CalendarFill),
    Ask(Routes.ASK, com.teamtokito.tokito.R.string.tab_ask, AppleSymbols.ChatBubble, AppleSymbols.ChatBubbleFill),
    Library(Routes.LIBRARY, com.teamtokito.tokito.R.string.tab_library, AppleSymbols.Stack, AppleSymbols.StackFill);

    val label: String
        @androidx.compose.runtime.Composable get() = androidx.compose.ui.res.stringResource(labelRes)
}

val TabBarHeight = 66.dp
val DockedBarHeight = 68.dp

/**
 * Floating iOS 26 Liquid Glass Tab Bar with SF-Symbol icons, zero-jitter icon-above-label
 * alignment, GPU-interpolated sliding active pill, and standalone circular Voice Orb.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TokitoTabBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    onScan: (() -> Unit)? = null,
    onMic: (() -> Unit)? = null
) {
    val colors = Tokito.colors
    val themeConfig = LocalThemeConfig.current
    val glassConfig = themeConfig.glass
    val haptics = rememberHaptics()
    val env = LocalGlass.current
    val reduced = rememberReducedTransparency()

    val showLabels = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f
    val useLiquidGlass = env != null &&
        isGlassSupported() &&
        !reduced &&
        glassConfig.isEnabledFor(GlassComponent.NAV_BAR) &&
        !env.suspended

    if (!glassConfig.floatingNavBar) {
        DockedTabBar(
            selected = selected,
            onSelect = onSelect,
            onScan = onScan,
            onMic = onMic,
            modifier = modifier
        )
        return
    }

    val scrollConnection = LocalTabBarScrollConnection.current ?: rememberFloatingTabBarScrollConnection(
        inlineBehavior = if (glassConfig.collapseNavBarOnScroll) {
            FloatingTabBarInlineBehavior.OnScrollDown
        } else {
            FloatingTabBarInlineBehavior.Never
        }
    )

    // Always restore the expanded 3-tab capsule cleanly when switching tabs.
    LaunchedEffect(selected.route) {
        scrollConnection.expand()
    }

    val pillShape = RoundedCornerShape(percent = 50)
    val tabBarContentModifier = if (useLiquidGlass) {
        Modifier.liquidGlass(
            config = glassConfig,
            shape = pillShape,
            applyEdgeEffects = true
        )
    } else {
        Modifier.border(0.5.dp, colors.cardBorder, pillShape)
    }

    val backgroundColor = if (useLiquidGlass) Color.Transparent else colors.glassFallback
    val selectedColor = colors.accentText
    val unselectedColor = colors.textMid
    val indicatorColor = if (colors.isDark) {
        colors.accent.copy(alpha = 0.18f)
    } else {
        colors.accent.copy(alpha = 0.14f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.2f to colors.background.copy(alpha = 0.82f),
                    1f to colors.background.copy(alpha = 0.94f)
                )
            )
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = Space.gutter, vertical = Space.s),
        contentAlignment = Alignment.BottomCenter
    ) {
        val latestSelected by rememberUpdatedState(selected)
        val latestOnSelect by rememberUpdatedState(onSelect)
        val latestOnScan by rememberUpdatedState(onScan)
        val latestOnMic by rememberUpdatedState(onMic)

        FloatingTabBar(
            selectedTabKey = selected.route,
            scrollConnection = scrollConnection,
            tabBarContentModifier = tabBarContentModifier,
            colors = FloatingTabBarDefaults.colors(
                backgroundColor = backgroundColor,
                accessoryBackgroundColor = backgroundColor,
                selectedIndicatorColor = indicatorColor
            ),
            elevations = if (useLiquidGlass) {
                FloatingTabBarDefaults.elevations(inlineElevation = 0.dp, expandedElevation = 0.dp)
            } else {
                FloatingTabBarDefaults.elevations(inlineElevation = 6.dp, expandedElevation = 10.dp)
            },
            swipeableTabCount = Tab.entries.size,
            contentKey = listOf(
                showLabels,
                onScan != null,
                onMic != null,
                useLiquidGlass,
                colors.isDark,
                colors.accent,
                colors.textMid,
                colors.glassFallback
            )
        ) {
            Tab.entries.forEach { tab ->
                tab(
                    key = tab.route,
                    title = {
                        val isSelected = tab == latestSelected
                        val targetTint = if (isSelected) selectedColor else unselectedColor
                        val tint by animateColorAsState(targetTint, Motion.standard(), label = "tabLabelTint")
                        if (showLabels) Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 12.sp),
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = {
                        val isSelected = tab == latestSelected
                        val targetTint = if (isSelected) selectedColor else unselectedColor
                        val tint by animateColorAsState(targetTint, Motion.standard(), label = "tabIconTint")
                        val emphasisScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.06f else 1f,
                            animationSpec = Motion.standard(),
                            label = "tabIconScale"
                        )
                        Crossfade(
                            targetState = isSelected,
                            animationSpec = Motion.fade(180),
                            label = "tabIconCrossfade"
                        ) { active ->
                            Icon(
                                imageVector = if (active) tab.activeIcon else tab.icon,
                                contentDescription = if (showLabels) null else tab.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = emphasisScale
                                        scaleY = emphasisScale
                                    }
                            )
                        }
                    },
                    onClick = {
                        if (tab != latestSelected) {
                            haptics.tick()
                            latestOnSelect(tab)
                        }
                    },
                    indication = null
                )
            }

            if (onScan != null) {
                tab(
                    key = "scan_guard",
                    title = {
                        if (showLabels) Text(
                            text = T.s(R.string.tb_scan),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 12.sp),
                            fontWeight = FontWeight.Medium,
                            color = unselectedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = {
                        Icon(
                            imageVector = AppleSymbols.QrCode,
                            contentDescription = if (showLabels) null else T.s(R.string.tb_scan_cd),
                            tint = unselectedColor,
                            modifier = Modifier.size(21.dp)
                        )
                    },
                    onClick = {
                        haptics.press()
                        latestOnScan?.invoke()
                    },
                    indication = null
                )
            }

            if (onMic != null) {
                standaloneTab(
                    key = "voice_orb",
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.brand),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppleSymbols.Mic,
                                contentDescription = T.s(R.string.vm_orb_cd),
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    onClick = {
                        haptics.press()
                        latestOnMic?.invoke()
                    },
                    indication = null
                )
            }

        }
    }
}

/** The standard bar: two tabs, voice in the middle, scan and the last tab. */
@Composable
private fun DockedTabBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onScan: (() -> Unit)?,
    onMic: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val tabItem: @Composable RowScope.(Tab) -> Unit = { tab ->
        DockedItem(
            icon = if (tab == selected) tab.activeIcon else tab.icon,
            label = tab.label,
            description = androidx.compose.ui.res.stringResource(R.string.tab_cd, tab.label),
            selected = tab == selected,
            role = Role.Tab,
            onClick = { haptics.tick(); onSelect(tab) }
        )
    }
    GlassSurface(modifier = modifier.fillMaxWidth(), edge = GlassEdge.Outline, component = GlassComponent.NAV_BAR) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .height(DockedBarHeight)
                .padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabItem(Tab.Today)
            tabItem(Tab.Ask)
            if (onMic != null) VoiceButton(onClick = { haptics.press(); onMic() })
            if (onScan != null) DockedItem(
                icon = AppleSymbols.QrCode,
                label = T.s(R.string.tb_scan),
                description = T.s(R.string.tb_scan_sg),
                selected = false,
                role = Role.Button,
                onClick = { haptics.press(); onScan() }
            )
            tabItem(Tab.Library)
        }
    }
}

@Composable
private fun RowScope.VoiceButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val label = T.s(R.string.vm_orb_cd)
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(interaction, pressed = 0.92f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Tokito.colors.brand), contentAlignment = Alignment.Center) {
            Icon(AppleSymbols.Mic, contentDescription = null, tint = Color.Black, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun RowScope.DockedItem(
    icon: ImageVector,
    label: String,
    description: String,
    selected: Boolean,
    role: Role,
    onClick: () -> Unit
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val tint by animateColorAsState(if (selected) colors.accentText else colors.textMid, Motion.snappy(), label = "tabTint")
    val pill by animateFloatAsState(if (selected) 1f else 0f, Motion.snappy(), label = "tabPill")
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(interaction, pressed = 0.94f)
            .clickable(interactionSource = interaction, indication = null, role = role, onClick = onClick)
            .semantics {
                if (role == Role.Tab) this.selected = selected
                contentDescription = description
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(width = 56.dp, height = 32.dp)
                    .graphicsLayer { alpha = pill; scaleX = 0.6f + 0.4f * pill }
                    .clip(CircleShape)
                    .background(colors.accentWash)
            )
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        if (LocalDensity.current.fontScale <= 1.3f) Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}
