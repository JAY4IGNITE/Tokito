package com.teamtokito.tokito.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.Tokito

val LocalBottomChrome = staticCompositionLocalOf { 0.dp }
val LocalTabBarScrollConnection = staticCompositionLocalOf<FloatingTabBarScrollConnection?> { null }

private val NavBarHeight = 56.dp

/**
 * Tokito's Glassmorphic LargeTitleScaffold:
 * - Renders an ambient multi-radial atmospheric glow behind the living Tokito mascot so Liquid
 *   Glass controls refract rich color depth instead of flat solid backgrounds.
 * - Samples content via [glassBackdrop] and propagates scroll delta to [LocalTabBarScrollConnection]
 *   so the floating tab bar morphs cleanly on scroll.
 * - Materializes a Liquid Glass top navigation bar smoothly as the large title scrolls beneath it.
 */
@Composable
fun LargeTitleScaffold(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: (@Composable () -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val colors = Tokito.colors
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomChrome = LocalBottomChrome.current
    val tabScrollConnection = LocalTabBarScrollConnection.current
    var titleHeightPx by remember { mutableIntStateOf(1) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomBarHeight: Dp = with(density) { bottomBarHeightPx.toDp() }

    val progress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / titleHeightPx.toFloat()).coerceIn(0f, 1f)
        }
    }

    // Always expand the floating tab pill cleanly when at the top of a screen.
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 4) {
            tabScrollConnection?.expand()
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        // Unified backdrop layer sampled by all Liquid Glass controls (nav bar, floating tab bar, composer).
        Box(modifier = Modifier.fillMaxSize().glassBackdrop()) {
            ArchitecturalBackdrop(
                topWash = colors.ambientPrimary,
                secondaryWash = colors.ambientSecondary,
                background = colors.background
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (tabScrollConnection != null) Modifier.nestedScroll(tabScrollConnection)
                        else Modifier
                    ),
                contentPadding = PaddingValues(
                    top = statusTop + NavBarHeight,
                    bottom = (if (bottomBar != null) bottomBarHeight else bottomChrome) + Space.xxl
                )
            ) {
                item(key = "large-title") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { titleHeightPx = it.height.coerceAtLeast(1) }
                            .graphicsLayer { alpha = 1f - smoothStep(0.35f, 0.78f, progress) }
                            .padding(horizontal = Space.gutter)
                            .padding(top = Space.xs, bottom = Space.s)
                    ) {
                        if (eyebrow != null) {
                            Text(
                                eyebrow.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accentText
                            )
                            Spacer(Modifier.height(2.dp))
                        }
                        Text(
                            title,
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.textHigh,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (subtitle != null) {
                            Spacer(Modifier.height(Space.xs))
                            subtitle()
                        }
                    }
                }
                content()
            }
        }

        // Top Liquid Glass navigation bar that materializes as content scrolls underneath.
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusTop + NavBarHeight),
            edge = GlassEdge.Bottom,
            progress = smoothStep(0.20f, 1f, progress),
            component = GlassComponent.HEADER
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = statusTop)
                    .height(NavBarHeight)
                    .padding(horizontal = Space.m)
            ) {
                if (onBack != null) {
                    NavBarBackButton(
                        onClick = onBack,
                        label = backLabel,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textHigh,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = if (onBack != null) 82.dp else 96.dp)
                        .clearAndSetSemantics { }
                        .graphicsLayer { alpha = smoothStep(0.75f, 1f, progress) }
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        }

        if (bottomBar != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { bottomBarHeightPx = it.height }
            ) {
                bottomBar()
            }
        }
    }
}

@Composable
private fun ArchitecturalBackdrop(
    topWash: Color,
    secondaryWash: Color,
    background: Color
) {
    val isDark = Tokito.colors.isDark
    val baseMid = if (isDark) Color(0xFF10141E) else Color(0xFFF6F7FB)
    val baseDeep = if (isDark) Color(0xFF07090E) else Color(0xFFE7EBF3)
    Canvas(modifier = Modifier.fillMaxSize()) {
        // 1. Full-height smooth architectural gradient (no harsh horizontal band at the status bar)
        drawRect(
            brush = Brush.verticalGradient(
                0f to baseMid,
                0.45f to background,
                1f to baseDeep
            )
        )
        // 2. Wide, deeply diffused studio mesh accents so Liquid Glass surfaces refract real tonal depth
        drawCircle(
            brush = Brush.radialGradient(
                0f to secondaryWash.copy(alpha = if (isDark) 0.55f else 0.35f),
                0.55f to secondaryWash.copy(alpha = if (isDark) 0.18f else 0.10f),
                1f to Color.Transparent,
                center = Offset(size.width * 0.18f, size.height * 0.22f),
                radius = size.width * 0.95f
            ),
            radius = size.width * 0.95f,
            center = Offset(size.width * 0.18f, size.height * 0.22f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                0f to topWash.copy(alpha = if (isDark) 0.48f else 0.32f),
                0.5f to topWash.copy(alpha = if (isDark) 0.14f else 0.08f),
                1f to Color.Transparent,
                center = Offset(size.width * 0.88f, size.height * 0.62f),
                radius = size.width * 0.9f
            ),
            radius = size.width * 0.9f,
            center = Offset(size.width * 0.88f, size.height * 0.62f)
        )
    }
}

@Composable
fun NavBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Back"
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Row(
        modifier = modifier
            .height(44.dp)
            .pressScale(interaction, pressed = 0.94f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tick()
                onClick()
            }
            .semantics { contentDescription = label }
            .padding(horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            AppleSymbols.ChevronLeft,
            contentDescription = null,
            tint = colors.accent.copy(alpha = if (pressed) 0.55f else 1f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.accent.copy(alpha = if (pressed) 0.55f else 1f),
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun LargeTitleSubtitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Tokito.colors.textMid)
}
