package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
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
import com.teamtokito.tokito.ui.components.backdrop.backdrops.layerBackdrop
import com.teamtokito.tokito.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.teamtokito.tokito.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.Tokito
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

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
    backLabel: String = T.s(R.string.c_back),
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val colors = Tokito.colors
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomChrome = LocalBottomChrome.current
    val tabScrollConnection = LocalTabBarScrollConnection.current
    var titleHeightPx by remember { mutableIntStateOf(1) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomBarHeight: Dp = with(density) { bottomBarHeightPx.toDp() }

    val progressState = remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / titleHeightPx.toFloat()).coerceIn(0f, 1f)
        }
    }
    val showHeaderGlass by remember(listState) {
        derivedStateOf { progressState.value > 0.20f }
    }

    val simpleSurface = rememberReducedTransparency() || !com.teamtokito.tokito.ui.theme.LocalThemeConfig.current.glass.globalEnabled
    val parentGlass = LocalGlass.current
    val localHazeState = rememberHazeState()
    val localBackdrop = rememberLayerBackdrop()
    val localGlass = remember(localHazeState, localBackdrop) {
        GlassEnvironment(localHazeState, localBackdrop)
    }
    localGlass.suspended = parentGlass?.suspended == true

    // Always expand the floating tab pill cleanly when at the top of a screen.
    val atTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 4 }
    }
    LaunchedEffect(atTop, tabScrollConnection) {
        if (atTop) {
            tabScrollConnection?.expand()
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        // Screen-local backdrop layer so TopNavBar and bottomBar never collide across page transitions.
        val backdropMod = when {
            simpleSurface -> Modifier
            isGlassSupported() -> Modifier.layerBackdrop(localBackdrop)
            else -> Modifier.layerBackdrop(localBackdrop).hazeSource(localHazeState)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(backdropMod)
        ) {
            if (!simpleSurface) ArchitecturalBackdrop(
                topWash = colors.ambientPrimary,
                secondaryWash = colors.ambientSecondary,
                background = colors.background,
                scrollProgressProvider = { progressState.value },
                scrollOffsetPxProvider = {
                    (listState.firstVisibleItemIndex * titleHeightPx + listState.firstVisibleItemScrollOffset).toFloat()
                }
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp)
                    .fillMaxSize()
                    .then(if (bottomBar == null) Modifier.imePadding() else Modifier)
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
                            .graphicsLayer { alpha = 1f - smoothStep(0.35f, 0.78f, progressState.value) }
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

        // Top & Bottom Liquid Glass chrome bound strictly to this screen's local backdrop.
        CompositionLocalProvider(LocalGlass provides localGlass) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = statusTop + NavBarHeight),
                edge = GlassEdge.Bottom,
                progress = if (showHeaderGlass) 1f else 0f,
                progressProvider = if (showHeaderGlass) ({ smoothStep(0.20f, 1f, progressState.value) }) else null,
                component = GlassComponent.HEADER
            ) {
                // Back | title | actions share one row, so the title centres in what is left and
                // can never run under a crowded set of action buttons.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = statusTop)
                        .heightIn(min = NavBarHeight)
                        .padding(start = Space.gutter, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        NavBarBackButton(onClick = onBack, label = backLabel)
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textHigh,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = Space.xs)
                                .clearAndSetSemantics { }
                                .graphicsLayer { alpha = smoothStep(0.75f, 1f, progressState.value) }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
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
}

@Composable
private fun ArchitecturalBackdrop(
    topWash: Color,
    secondaryWash: Color,
    background: Color,
    scrollProgressProvider: () -> Float,
    scrollOffsetPxProvider: () -> Float
) {
    val isDark = Tokito.colors.isDark
    val pureBlack = isDark && background == Color.Black
    val baseTop = if (pureBlack) Color.Black else if (isDark) Color(0xFF0E181E) else Color(0xFFFCF7F1)
    val baseDeep = if (pureBlack) Color.Black else if (isDark) Color(0xFF0B1217) else Color(0xFFEFE4D7)
    val dotTint = if (isDark) Color(0xFFF7EFE6) else Color(0xFF0F2E35)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val canvasW = this.size.width
                val canvasH = this.size.height
                val baseBrush = Brush.verticalGradient(
                    0f to baseTop,
                    0.42f to background,
                    1f to baseDeep
                )
                val stepPx = 22.dp.toPx()
                val dotDiameterPx = 2.dp.toPx()
                val matrixLimitY = canvasH * 0.56f
                val startX = stepPx * 0.6f
                val rowXs = buildList {
                    var x = startX
                    while (x < canvasW) {
                        add(x)
                        x += stepPx
                    }
                }
                // Precompute immutable Offset points per horizontal row once per layout size.
                val cachedRows = buildList {
                    var y = 0f
                    while (y < matrixLimitY) {
                        val fade = (1f - (y / matrixLimitY)).coerceIn(0f, 1f)
                        val rowPoints = rowXs.map { x -> Offset(x, y) }
                        add(fade to rowPoints)
                        y += stepPx
                    }
                }

                val washHeight = canvasH * 0.38f
                val washBrush = Brush.verticalGradient(
                    0f to topWash.copy(alpha = (topWash.alpha * 1.15f).coerceIn(0f, 0.35f)),
                    0.55f to secondaryWash.copy(alpha = (secondaryWash.alpha * 0.65f).coerceIn(0f, 0.25f)),
                    1f to Color.Transparent,
                    startY = 0f,
                    endY = washHeight
                )

                onDrawBehind {
                    val scrollProgress = scrollProgressProvider().coerceIn(0f, 1f)
                    val scrollPx = scrollOffsetPxProvider().coerceAtLeast(0f)

                    drawRect(brush = baseBrush)

                    val washStrength = 1f - 0.45f * scrollProgress
                    drawRect(
                        brush = washBrush,
                        alpha = washStrength,
                        size = androidx.compose.ui.geometry.Size(canvasW, washHeight)
                    )

                    val parallaxShiftY = -(scrollPx * 0.22f) % stepPx
                    val baseDotAlpha = (if (isDark) 0.06f else 0.07f) * (1f - 0.35f * scrollProgress)
                    withTransform({ translate(top = parallaxShiftY) }) {
                        cachedRows.forEach { (fade, points) ->
                            val alpha = baseDotAlpha * fade
                            if (alpha > 0.004f) {
                                drawPoints(
                                    points = points,
                                    pointMode = PointMode.Points,
                                    color = dotTint.copy(alpha = alpha),
                                    strokeWidth = dotDiameterPx,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
    )
}

@Composable
fun NavBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = T.s(R.string.c_back)
) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Row(
        modifier = modifier
            .sizeIn(minHeight = Space.touch, minWidth = Space.touch)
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
            .padding(end = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            AppleSymbols.ChevronLeft,
            contentDescription = null,
            tint = colors.accent.copy(alpha = if (pressed) 0.55f else 1f),
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { translationX = (-3).dp.toPx() }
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
