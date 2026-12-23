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
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
 * The frame of every screen.
 *  - A tab ([onBack] is null) opens with a large title on the same line as its actions; the title
 *    moves into the top bar as you scroll.
 *  - A pushed screen shows its title in the bar beside the back button from the start, and has no tab
 *    bar under it, so all the room goes to content.
 */
@Composable
fun LargeTitleScaffold(
    title: String,
    modifier: Modifier = Modifier,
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
    val bottomChrome = if (onBack == null) LocalBottomChrome.current else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var actionsWidthPx by remember { mutableIntStateOf(0) }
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
            if (!simpleSurface) GlassAmbience()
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
                    top = statusTop + if (onBack == null) Space.s else NavBarHeight,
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
                            .padding(bottom = if (onBack == null || subtitle != null) Space.s else 0.dp)
                    ) {
                        if (onBack == null) Box(
                            Modifier.heightIn(min = Space.touch).padding(end = with(density) { actionsWidthPx.toDp() }),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                title,
                                style = MaterialTheme.typography.displayLarge,
                                color = colors.textHigh,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                        if (subtitle != null) subtitle()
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
                // Back | title | actions share one row, so the title can never run under the actions.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = statusTop)
                        .heightIn(min = NavBarHeight)
                        .padding(start = if (onBack == null) Space.gutter else Space.xs, end = Space.m),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        NavBarBackButton(onClick = onBack, label = backLabel)
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textHigh,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .then(
                                    if (onBack != null) Modifier.padding(horizontal = Space.xs).semantics { heading() }
                                    else Modifier.clearAndSetSemantics { }.graphicsLayer { alpha = smoothStep(0.75f, 1f, progressState.value) }
                                )
                        )
                    }
                    Row(
                        modifier = Modifier.onSizeChanged { actionsWidthPx = it.width },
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

/** Soft terracotta light behind the content: what the glass bars and cards blur and tint. */
@Composable
private fun GlassAmbience() {
    val colors = Tokito.colors
    Box(
        Modifier.fillMaxSize().drawWithCache {
            fun glow(color: Color, x: Float, y: Float, r: Float) =
                Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), Offset(size.width * x, size.height * y), size.width * r)
            val glows = listOf(
                glow(colors.ambientPrimary, 0.95f, 0.04f, 0.95f),
                glow(colors.ambientSecondary, 0.02f, 0.38f, 0.80f),
                glow(colors.ambientPrimary, 0.85f, 0.88f, 0.90f)
            )
            onDrawBehind {
                drawRect(colors.background)
                glows.forEach { drawRect(it) }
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

    Box(
        modifier = modifier
            .size(Space.touch)
            .pressScale(interaction, pressed = 0.92f)
            .clip(CircleShape)
            .background(if (pressed) colors.fill else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tick()
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(AppleSymbols.ChevronLeft, contentDescription = null, tint = colors.textHigh, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun LargeTitleSubtitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Tokito.colors.textMid)
}
