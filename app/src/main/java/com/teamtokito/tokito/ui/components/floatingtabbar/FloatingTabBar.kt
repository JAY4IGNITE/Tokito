@file:OptIn(ExperimentalSharedTransitionApi::class)

/*
 * FloatingTabBar v1.0.1 by Elyes Mansour
 * https://github.com/elyesmansour/compose-floating-tab-bar
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Vendored from the v1.0.1 tag: the published AAR is compiled against
 * Compose 1.8 and crashes with NoSuchMethodError on
 * SharedTransitionScope.sharedElement under the Compose version this app uses.
 * Compiling the source here keeps it binary-compatible.
 *
 * Local modifications on top of v1.0.1:
 * - Package renamed.
 * - InlineBar/ExpandedBar use Row/Column instead of ConstraintLayout, and the
 *   tab pill + standalone tab cluster is centered (iOS 26 style) instead of
 *   being pinned to opposite screen edges.
 * - The inline/expanded AnimatedContent is center-aligned so the collapse
 *   animation morphs around the center instead of the start edge.
 */

package com.teamtokito.tokito.ui.components.floatingtabbar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A floating tab bar that can transition between inline and expanded states.
 *
 * @param isInline controls the FloatingTabBar's inline state
 * @param selectedTabKey the key of the currently selected tab
 * @param modifier the modifier to be applied to the tab bar
 * @param colors the colors used by the tab bar components
 * @param shapes the shapes used by the tab bar components
 * @param sizes the sizes and spacing used by the tab bar components
 * @param elevations the elevation values used by the tab bar components
 * @param tabBarContentModifier modifier applied to the tab bar sections containing the grouped tabs
 *   and standalone tab. It is applied after the default styling (background, shadow, clip) but
 *   before any content padding.
 * @param inlineAccessory the accessory composable that appears in inline state (e.g., compact media
 *   player)
 * @param expandedAccessory the accessory composable that appears in expanded state (e.g., full
 *   media player)
 * @param contentKey optional key that when changed retriggers the content lambda
 * @param content the content defining the tabs
 */
@Composable
fun FloatingTabBar(
  isInline: Boolean,
  selectedTabKey: Any?,
  modifier: Modifier = Modifier,
  tabBarContentModifier: Modifier = Modifier,
  inlineAccessory:
    (@Composable
    SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
    null,
  expandedAccessory:
    (@Composable
    SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
    null,
  colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
  shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
  sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
  elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
  contentKey: Any? = null,
  swipeableTabCount: Int? = null,
  content: FloatingTabBarScope.() -> Unit,
) {
  val scrollConnection =
    rememberFloatingTabBarScrollConnection(
      initialIsInline = isInline,
      inlineBehavior = FloatingTabBarInlineBehavior.Never,
    )

  LaunchedEffect(isInline) {
    if (isInline) scrollConnection.inline() else scrollConnection.expand()
  }

  FloatingTabBar(
    selectedTabKey = selectedTabKey,
    scrollConnection = scrollConnection,
    modifier = modifier,
    tabBarContentModifier = tabBarContentModifier,
    inlineAccessory = inlineAccessory,
    expandedAccessory = expandedAccessory,
    colors = colors,
    shapes = shapes,
    sizes = sizes,
    elevations = elevations,
    contentKey = contentKey,
    swipeableTabCount = swipeableTabCount,
    content = content,
  )
}

/**
 * A floating tab bar that transitions between inline and expanded states based on scroll behavior.
 *
 * @param selectedTabKey the key of the currently selected tab
 * @param scrollConnection the scroll connection that handles state transitions
 * @param modifier the modifier to be applied to the tab bar
 * @param colors the colors used by the tab bar components
 * @param shapes the shapes used by the tab bar components
 * @param sizes the sizes and spacing used by the tab bar components
 * @param elevations the elevation values used by the tab bar components
 * @param tabBarContentModifier modifier applied to the tab bar sections containing the grouped tabs
 *   and standalone tab. It is applied after the default styling (background, shadow, clip) but
 *   before any content padding.
 * @param inlineAccessory the accessory composable that appears in inline state (e.g., compact media
 *   player)
 * @param expandedAccessory the accessory composable that appears in expanded state (e.g., full
 *   media player)
 * @param contentKey optional key that when changed retriggers the content lambda
 * @param content the content defining the tabs
 */
@Composable
fun FloatingTabBar(
  selectedTabKey: Any?,
  scrollConnection: FloatingTabBarScrollConnection,
  modifier: Modifier = Modifier,
  tabBarContentModifier: Modifier = Modifier,
  inlineAccessory:
    (@Composable
    SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
    null,
  expandedAccessory:
    (@Composable
    SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
    null,
  colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
  shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
  sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
  elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
  contentKey: Any? = null,
  swipeableTabCount: Int? = null,
  content: FloatingTabBarScope.() -> Unit,
) {
  val scope = remember(contentKey) { FloatingTabBarScopeImpl().apply { content() } }
  val selectedIndex = scope.tabs.indexOfFirst { it.key == selectedTabKey }.takeIf { it >= 0 } ?: 0
  val indicatorIndexAnim = remember { Animatable(selectedIndex.toFloat()) }
  var isDraggingTab by remember { mutableStateOf(false) }
  LaunchedEffect(selectedIndex, isDraggingTab) {
    if (!isDraggingTab) {
      indicatorIndexAnim.animateTo(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
      )
    }
  }

  val isAccessoryShared = inlineAccessory != null && expandedAccessory != null

  SharedTransitionLayout(modifier = modifier) {
    AnimatedContent(
      targetState = scrollConnection.isInline,
      transitionSpec = {
        fadeIn(tween(140, easing = FastOutSlowInEasing))
          .togetherWith(fadeOut(tween(110, easing = FastOutSlowInEasing)))
      },
      contentAlignment = Alignment.BottomCenter,
    ) { isInline ->
      if (isInline) {
        InlineBar(
          scope = scope,
          selectedTabKey = selectedTabKey,
          accessory = inlineAccessory,
          isAccessoryShared = isAccessoryShared,
          onInlineTabClick = { scrollConnection.expand() },
          colors = colors,
          shapes = shapes,
          sizes = sizes,
          elevations = elevations,
          tabBarContentModifier = tabBarContentModifier,
          animatedVisibilityScope = this@AnimatedContent,
        )
      } else {
        ExpandedBar(
          scope = scope,
          selectedTabKey = selectedTabKey,
          indicatorIndexAnim = indicatorIndexAnim,
          accessory = expandedAccessory,
          isAccessoryShared = isAccessoryShared,
          colors = colors,
          shapes = shapes,
          sizes = sizes,
          elevations = elevations,
          tabBarContentModifier = tabBarContentModifier,
          swipeableTabCount = swipeableTabCount,
          onDraggingChange = { isDraggingTab = it },
          animatedVisibilityScope = this@AnimatedContent,
        )
      }
    }
  }
}

/**
 * A [NestedScrollConnection] that handles scroll events to transition between inline and expanded
 * states.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded).
 * @param scrollThresholdPx The minimum scroll distance in pixels required to trigger a state
 *   change.
 * @param inlineBehavior Defines when the tab bar should transition to inline state.
 */
class FloatingTabBarScrollConnection(
  initialIsInline: Boolean = false,
  private val scrollThresholdPx: Float,
  private val inlineBehavior: FloatingTabBarInlineBehavior =
    FloatingTabBarInlineBehavior.OnScrollDown,
) : NestedScrollConnection {
  var isInline by mutableStateOf(initialIsInline)
    private set

  private var accumulatedScroll = 0f

  fun expand() {
    isInline = false
    accumulatedScroll = 0f
  }

  fun inline() {
    isInline = true
    accumulatedScroll = 0f
  }

  // After the list has taken what it can: a page too short to scroll must not collapse the bar, and a
  // list already at its end must not flicker it. Only distance the content really moved counts.
  override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
    // Only respond to real finger drags; ignore programmatic scrolls like Ask auto-scroll.
    if (source != NestedScrollSource.UserInput || inlineBehavior == FloatingTabBarInlineBehavior.Never) {
      return Offset.Zero
    }

    val scrollDelta = consumed.y
    if (scrollDelta == 0f) return Offset.Zero

    // Reset accumulated scroll if changing direction
    if ((accumulatedScroll > 0 && scrollDelta < 0) || (accumulatedScroll < 0 && scrollDelta > 0)) {
      accumulatedScroll = 0f
    }

    // Accumulate scroll
    accumulatedScroll += scrollDelta

    when (inlineBehavior) {
      FloatingTabBarInlineBehavior.OnScrollDown -> {
        // Check if we've scrolled enough to trigger state change
        if (accumulatedScroll <= -scrollThresholdPx && !isInline) {
          // Scrolling down enough - transition to inline mode
          isInline = true
          accumulatedScroll = 0f // Reset after state change
        } else if (accumulatedScroll >= scrollThresholdPx && isInline) {
          // Scrolling up enough - transition to expanded mode
          isInline = false
          accumulatedScroll = 0f // Reset after state change
        }
      }
      FloatingTabBarInlineBehavior.OnScrollUp -> {
        // Check if we've scrolled enough to trigger state change
        if (accumulatedScroll >= scrollThresholdPx && !isInline) {
          // Scrolling up enough - transition to inline mode
          isInline = true
          accumulatedScroll = 0f // Reset after state change
        } else if (accumulatedScroll <= -scrollThresholdPx && isInline) {
          // Scrolling down enough - transition to expanded mode
          isInline = false
          accumulatedScroll = 0f // Reset after state change
        }
      }
      FloatingTabBarInlineBehavior.Never -> {
        // Already handled above, but included for completeness
      }
    }

    return Offset.Zero // Don't consume the scroll, let it pass through
  }
}

/**
 * Creates and remembers a [FloatingTabBarScrollConnection] instance.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded). Default is false.
 * @param scrollThreshold The minimum scroll distance required to trigger a state change. Default is
 *   50.dp.
 * @param inlineBehavior Defines when the tab bar should transition to inline state. Default is
 *   [FloatingTabBarInlineBehavior.OnScrollDown].
 * @return A remembered [FloatingTabBarScrollConnection] instance.
 */
@Composable
fun rememberFloatingTabBarScrollConnection(
  initialIsInline: Boolean = false,
  scrollThreshold: Dp = 50.dp,
  inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown,
): FloatingTabBarScrollConnection =
  with(LocalDensity.current) {
    val scrollThresholdPx = scrollThreshold.toPx()
    remember(scrollThresholdPx, inlineBehavior, initialIsInline) {
      FloatingTabBarScrollConnection(initialIsInline, scrollThresholdPx, inlineBehavior)
    }
  }

/** Defines when the floating tab bar should transition to inline state. */
enum class FloatingTabBarInlineBehavior {
  /** Never transition to inline - it stays in expanded state */
  Never,

  /** Transition to inline when scrolling down */
  OnScrollDown,

  /** Transition to inline when scrolling up */
  OnScrollUp,
}

interface FloatingTabBarScope {
  /**
   * Adds a regular tab to the floating tab bar.
   *
   * @param key Unique identifier for the tab
   * @param title Composable content for the tab title
   * @param icon Composable content for the tab icon
   * @param onClick Callback invoked when the tab is clicked
   * @param indication Optional indication provider for touch feedback, defaults to
   *   LocalIndication.current
   */
  fun tab(
    key: Any,
    title: @Composable () -> Unit,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    indication: (@Composable () -> Indication)? = { LocalIndication.current },
  )

  /**
   * Adds a standalone tab to the floating tab bar.
   *
   * Note: Calling this method more than once will override the previous standalone tab value.
   *
   * @param key Unique identifier for the standalone tab
   * @param icon Composable content for the tab icon
   * @param onClick Callback invoked when the tab is clicked
   * @param indication Optional indication provider for touch feedback, defaults to
   *   LocalIndication.current
   */
  fun standaloneTab(
    key: Any,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    indication: (@Composable () -> Indication)? = { LocalIndication.current },
  )
}

@Composable
private fun SharedTransitionScope.InlineBar(
  scope: FloatingTabBarScopeImpl,
  selectedTabKey: Any?,
  accessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)?,
  isAccessoryShared: Boolean,
  onInlineTabClick: () -> Unit,
  colors: FloatingTabBarColors,
  shapes: FloatingTabBarShapes,
  sizes: FloatingTabBarSizes,
  elevations: FloatingTabBarElevations,
  tabBarContentModifier: Modifier,
  animatedVisibilityScope: AnimatedVisibilityScope,
) {
  val inlineTab = scope.getInlineTab(selectedTabKey)
  val standaloneTab = scope.standaloneTab
  val hasInlineTab = inlineTab != null

  // With an accessory the row spans the full width ([tab][accessory][standalone],
  // iOS 26 Apple Music style); without one, the cluster is packed and centered.
  Row(
    horizontalArrangement = Arrangement.spacedBy(sizes.componentSpacing),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier.fillMaxWidth()
        .then(if (accessory == null) Modifier.wrapContentWidth() else Modifier)
        .height(58.dp),
  ) {
    if (hasInlineTab) {
      InlineTab(
        inlineTab = inlineTab,
        onInlineTabClick = onInlineTabClick,
        shapes = shapes,
        sizes = sizes,
        colors = colors,
        elevations = elevations,
        animatedVisibilityScope = animatedVisibilityScope,
        tabBarContentModifier = tabBarContentModifier,
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
      )
    }

    if (accessory != null) {
      InlineAccessory(
        accessory = accessory,
        isAccessoryShared = isAccessoryShared,
        shapes = shapes,
        colors = colors,
        elevations = elevations,
        animatedVisibilityScope = animatedVisibilityScope,
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }

    if (standaloneTab != null) {
      InlineStandaloneTab(
        standaloneTab = standaloneTab,
        shapes = shapes,
        colors = colors,
        elevations = elevations,
        animatedVisibilityScope = animatedVisibilityScope,
        tabBarContentModifier = tabBarContentModifier,
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
      )
    }
  }
}

@Composable
private fun SharedTransitionScope.InlineTab(
  inlineTab: FloatingTabBarTab,
  onInlineTabClick: () -> Unit,
  shapes: FloatingTabBarShapes,
  sizes: FloatingTabBarSizes,
  colors: FloatingTabBarColors,
  elevations: FloatingTabBarElevations,
  animatedVisibilityScope: AnimatedVisibilityScope,
  modifier: Modifier,
  tabBarContentModifier: Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .sharedElement(
          sharedContentState = rememberSharedContentState("tabGroup"),
          animatedVisibilityScope = animatedVisibilityScope,
          boundsTransform = BarBoundsTransform,
          zIndexInOverlay = 1f,
        )
        .tabPressScale(interactionSource)
        .shadow(shape = shapes.tabBarShape, elevation = elevations.inlineElevation)
        .background(color = colors.backgroundColor, shape = shapes.tabBarShape)
        .clip(shapes.tabBarShape)
        .then(tabBarContentModifier)
        .combinedClickable(
          onClick = {
            onInlineTabClick()
            inlineTab.onClick()
          },
          onLongClick = inlineTab.onLongClick,
          indication = inlineTab.indication?.invoke(),
          interactionSource = interactionSource,
        )
        .padding(sizes.tabBarContentPadding),
  ) {
    Box(
      Modifier.fillMaxSize()
        .sharedElement(
          sharedContentState = rememberSharedContentState("selectedIndicator"),
          animatedVisibilityScope = animatedVisibilityScope,
          boundsTransform = BarBoundsTransform,
          zIndexInOverlay = 1.5f,
        )
        .clip(shapes.tabShape)
        .background(colors.selectedIndicatorColor),
    )
    Tab(
      icon = {
        Box(
          Modifier.sharedElement(
            sharedContentState = rememberSharedContentState("tab#${inlineTab.key}-icon"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = BarBoundsTransform,
            zIndexInOverlay = 2f,
          ),
        ) {
          inlineTab.icon()
        }
      },
      title = { inlineTab.title() },
      isInline = true,
    )
  }
}

@Composable
private fun SharedTransitionScope.InlineStandaloneTab(
  standaloneTab: FloatingTabBarTab,
  shapes: FloatingTabBarShapes,
  colors: FloatingTabBarColors,
  elevations: FloatingTabBarElevations,
  animatedVisibilityScope: AnimatedVisibilityScope,
  modifier: Modifier,
  tabBarContentModifier: Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  Tab(
    icon = standaloneTab.icon,
    title = standaloneTab.title,
    isInline = true,
    isStandalone = true,
    modifier =
      modifier
        .sharedElement(
          sharedContentState = rememberSharedContentState("standaloneTab"),
          animatedVisibilityScope = animatedVisibilityScope,
          boundsTransform = BarBoundsTransform,
          zIndexInOverlay = 1f,
        )
        .tabPressScale(interactionSource)
        .shadow(shape = shapes.standaloneTabShape, elevation = elevations.inlineElevation)
        .background(color = colors.backgroundColor, shape = shapes.standaloneTabShape)
        .clip(shapes.standaloneTabShape)
        .then(tabBarContentModifier)
        .combinedClickable(
          onClick = standaloneTab.onClick,
          onLongClick = standaloneTab.onLongClick,
          indication = standaloneTab.indication?.invoke(),
          interactionSource = interactionSource,
        ),
  )
}

@Composable
private fun SharedTransitionScope.InlineAccessory(
  accessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)?,
  isAccessoryShared: Boolean,
  colors: FloatingTabBarColors,
  shapes: FloatingTabBarShapes,
  elevations: FloatingTabBarElevations,
  animatedVisibilityScope: AnimatedVisibilityScope,
  modifier: Modifier,
) {
  accessory?.let { accessory ->
    Box(
      modifier =
        modifier.then(
          if (isAccessoryShared) {
            Modifier.sharedElement(
              sharedContentState = rememberSharedContentState("accessory"),
              animatedVisibilityScope = animatedVisibilityScope,
            )
          } else {
            Modifier.animateEnterExitAccessory(
              sharedTransitionScope = this,
              animatedVisibilityScope = animatedVisibilityScope,
            )
          },
        ),
    ) {
      accessory(
        Modifier.fillMaxSize()
          .shadow(shape = shapes.accessoryShape, elevation = elevations.inlineElevation)
          .background(color = colors.accessoryBackgroundColor, shapes.accessoryShape)
          .clip(shapes.accessoryShape),
        animatedVisibilityScope,
      )
    }
  }
}

@Composable
private fun SharedTransitionScope.ExpandedBar(
  scope: FloatingTabBarScopeImpl,
  selectedTabKey: Any?,
  indicatorIndexAnim: Animatable<Float, *>,
  accessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)?,
  isAccessoryShared: Boolean,
  colors: FloatingTabBarColors,
  shapes: FloatingTabBarShapes,
  sizes: FloatingTabBarSizes,
  elevations: FloatingTabBarElevations,
  tabBarContentModifier: Modifier,
  swipeableTabCount: Int?,
  onDraggingChange: (Boolean) -> Unit,
  animatedVisibilityScope: AnimatedVisibilityScope,
) {
  val standaloneTab = scope.standaloneTab
  val hasTabGroup = scope.tabs.isNotEmpty()

  // The accessory spans the full width above the tab row; the tab pill and the
  // standalone tab are packed together and centered (iOS 26 style).
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(sizes.componentSpacing),
    modifier =
      if (accessory != null) Modifier.widthIn(max = 480.dp).fillMaxWidth()
      else Modifier.wrapContentWidth(),
  ) {
    if (accessory != null) {
      ExpandedAccessory(
        accessory = accessory,
        isAccessoryShared = isAccessoryShared,
        shapes = shapes,
        colors = colors,
        elevations = elevations,
        animatedVisibilityScope = animatedVisibilityScope,
        modifier = Modifier.fillMaxWidth().height(56.dp),
      )
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(sizes.componentSpacing),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.height(58.dp),
    ) {
      if (hasTabGroup) {
        ExpandedTabs(
          scope = scope,
          selectedTabKey = selectedTabKey,
          indicatorIndexAnim = indicatorIndexAnim,
          swipeableTabCount = swipeableTabCount,
          onDraggingChange = onDraggingChange,
          shapes = shapes,
          sizes = sizes,
          colors = colors,
          elevations = elevations,
          animatedVisibilityScope = animatedVisibilityScope,
          tabBarContentModifier = tabBarContentModifier,
          modifier = Modifier.weight(1f, fill = false).fillMaxHeight(),
        )
      }

      if (standaloneTab != null) {
        ExpandedStandaloneTab(
          standaloneTab = standaloneTab,
          shapes = shapes,
          colors = colors,
          elevations = elevations,
          animatedVisibilityScope = animatedVisibilityScope,
          tabBarContentModifier = tabBarContentModifier,
          modifier = Modifier.width(58.dp).fillMaxHeight(),
        )
      }
    }
  }
}

@Composable
private fun SharedTransitionScope.ExpandedAccessory(
  accessory: @Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit,
  isAccessoryShared: Boolean,
  colors: FloatingTabBarColors,
  shapes: FloatingTabBarShapes,
  elevations: FloatingTabBarElevations,
  animatedVisibilityScope: AnimatedVisibilityScope,
  modifier: Modifier,
) {
  Box(
    modifier =
      modifier.then(
        if (isAccessoryShared) {
          Modifier.sharedElement(
            sharedContentState = rememberSharedContentState("accessory"),
            animatedVisibilityScope = animatedVisibilityScope,
          )
        } else {
          Modifier.animateEnterExitAccessory(
            sharedTransitionScope = this,
            animatedVisibilityScope = animatedVisibilityScope,
          )
        },
      ),
  ) {
    accessory(
      Modifier.shadow(shape = shapes.accessoryShape, elevation = elevations.expandedElevation)
        .background(color = colors.accessoryBackgroundColor, shapes.accessoryShape)
        .clip(shapes.accessoryShape),
      animatedVisibilityScope,
    )
  }
}

@Composable
private fun SharedTransitionScope.ExpandedTabs(
  scope: FloatingTabBarScopeImpl,
  selectedTabKey: Any?,
  indicatorIndexAnim: Animatable<Float, *>,
  swipeableTabCount: Int?,
  onDraggingChange: (Boolean) -> Unit,
  shapes: FloatingTabBarShapes,
  sizes: FloatingTabBarSizes,
  colors: FloatingTabBarColors,
  elevations: FloatingTabBarElevations,
  animatedVisibilityScope: AnimatedVisibilityScope,
  modifier: Modifier,
  tabBarContentModifier: Modifier,
) {
  val inlineTab = scope.getInlineTab(selectedTabKey)
  val density = LocalDensity.current
  val coroutineScope = rememberCoroutineScope()
  val maxTabSlotWidth = 76.dp
  val tabCount = scope.tabs.size.coerceAtLeast(1)
  val swipeCount = (swipeableTabCount ?: scope.tabs.size).coerceIn(1, tabCount)
  val flickThresholdPx = with(density) { 24.dp.toPx() }
  var stepPxState by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
  val latestScope by rememberUpdatedState(scope)
  val latestSelectedKey by rememberUpdatedState(selectedTabKey)
  val maxPillWidth =
    maxTabSlotWidth * tabCount + sizes.tabSpacing * (tabCount - 1).coerceAtLeast(0) + 8.dp
  val maxPillWidthPx = with(density) { maxPillWidth.roundToPx() }
  val tabSpacingPx = with(density) { sizes.tabSpacing.roundToPx() }
  val tabHeightPx = with(density) { 50.dp.roundToPx() }
  val hasTabs = scope.tabs.isNotEmpty()

  Box(
    contentAlignment = Alignment.CenterStart,
    modifier =
      modifier
        .widthIn(max = maxPillWidth)
        .sharedElement(
          sharedContentState = rememberSharedContentState("tabGroup"),
          animatedVisibilityScope = animatedVisibilityScope,
          boundsTransform = BarBoundsTransform,
          zIndexInOverlay = 1f,
        )
        .shadow(shape = shapes.tabBarShape, elevation = elevations.expandedElevation)
        .background(color = colors.backgroundColor, shape = shapes.tabBarShape)
        .clip(shapes.tabBarShape)
        .then(tabBarContentModifier)
        .padding(sizes.tabBarContentPadding),
  ) {
    Layout(
      modifier = Modifier
        .fillMaxWidth()
        .height(50.dp)
        .pointerInput(swipeCount) {
          if (swipeCount <= 1) return@pointerInput
          var dragStartIndex = 0f
          var dragTotalPx = 0f
          var lastDispatchedIndex = 0
          detectHorizontalDragGestures(
            onDragStart = {
              onDraggingChange(true)
              val currentIdx = latestScope.tabs.indexOfFirst { it.key == latestSelectedKey }
                .takeIf { it >= 0 } ?: 0
              dragStartIndex = indicatorIndexAnim.value.coerceIn(0f, (swipeCount - 1).toFloat())
              dragTotalPx = 0f
              lastDispatchedIndex = currentIdx.coerceIn(0, swipeCount - 1)
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              dragTotalPx += dragAmount
              val maxIdx = (swipeCount - 1).toFloat()
              val target = (dragStartIndex + dragTotalPx / stepPxState).coerceIn(0f, maxIdx)
              coroutineScope.launch { indicatorIndexAnim.snapTo(target) }
              val nearest = target.roundToInt().coerceIn(0, swipeCount - 1)
              if (nearest != lastDispatchedIndex) {
                lastDispatchedIndex = nearest
                latestScope.tabs.getOrNull(nearest)?.onClick?.invoke()
              }
            },
            onDragEnd = {
              val startRounded = dragStartIndex.roundToInt().coerceIn(0, swipeCount - 1)
              if (lastDispatchedIndex == startRounded && abs(dragTotalPx) > flickThresholdPx) {
                val dir = if (dragTotalPx > 0f) 1 else -1
                val flickTarget = (startRounded + dir).coerceIn(0, swipeCount - 1)
                if (flickTarget != startRounded) {
                  latestScope.tabs.getOrNull(flickTarget)?.onClick?.invoke()
                }
              }
              onDraggingChange(false)
            },
            onDragCancel = {
              onDraggingChange(false)
            },
          )
        },
      content = {
        if (hasTabs) {
          Box(
            Modifier
              .sharedElement(
                sharedContentState = rememberSharedContentState("selectedIndicator"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = BarBoundsTransform,
                zIndexInOverlay = 1.5f,
              )
              .clip(shapes.tabShape)
              .background(colors.selectedIndicatorColor),
          )
        }

        scope.tabs.forEach { tab ->
          val interactionSource = remember(tab.key) { MutableInteractionSource() }
          Tab(
            isSelected = (tab.key == selectedTabKey),
            icon = {
              Box(
                modifier =
                  if (tab.key == inlineTab?.key) {
                    Modifier.sharedElement(
                      sharedContentState = rememberSharedContentState("tab#${tab.key}-icon"),
                      animatedVisibilityScope = animatedVisibilityScope,
                      boundsTransform = BarBoundsTransform,
                      zIndexInOverlay = 2f,
                    )
                  } else {
                    Modifier.animateEnterExitTab(
                      sharedTransitionScope = this@ExpandedTabs,
                      animatedVisibilityScope = animatedVisibilityScope,
                    )
                  },
              ) {
                tab.icon()
              }
            },
            title = {
              Box(
                Modifier.animateEnterExitTab(
                  sharedTransitionScope = this@ExpandedTabs,
                  animatedVisibilityScope = animatedVisibilityScope,
                ),
              ) {
                tab.title()
              }
            },
            isInline = false,
            modifier =
              Modifier.skipToLookaheadSize()
                .tabPressScale(interactionSource)
                .clip(shapes.tabShape)
                .combinedClickable(
                  onClick = tab.onClick,
                  onLongClick = tab.onLongClick,
                  indication = tab.indication?.invoke(),
                  interactionSource = interactionSource,
                )
                .padding(sizes.tabExpandedContentPadding),
          )
        }
      },
    ) { measurables, constraints ->
      if (!hasTabs) return@Layout layout(constraints.minWidth, tabHeightPx) {}
      val indicatorMeasurable = measurables.first()
      val tabMeasurables = measurables.drop(1)
      val count = tabMeasurables.size.coerceAtLeast(1)
      val totalWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else maxPillWidthPx
      val tabWidth = ((totalWidth - tabSpacingPx * (count - 1)) / count).coerceAtLeast(1)
      val fixedHeight = tabHeightPx.coerceIn(constraints.minHeight, constraints.maxHeight)
      val childConstraints = Constraints.fixed(tabWidth, fixedHeight)
      val indicatorPlaceable = indicatorMeasurable.measure(childConstraints)
      val tabPlaceables = tabMeasurables.map { it.measure(childConstraints) }
      val stepPx = tabWidth + tabSpacingPx
      stepPxState = stepPx.toFloat().coerceAtLeast(1f)
      val indicatorX =
        (indicatorIndexAnim.value * stepPx)
          .roundToInt()
          .coerceIn(0, (totalWidth - tabWidth).coerceAtLeast(0))
      layout(totalWidth, fixedHeight) {
        indicatorPlaceable.placeRelative(indicatorX, 0)
        tabPlaceables.forEachIndexed { index, placeable ->
          placeable.placeRelative(index * stepPx, 0)
        }
      }
    }
  }
}

@Composable
private fun SharedTransitionScope.ExpandedStandaloneTab(
  standaloneTab: FloatingTabBarTab,
  shapes: FloatingTabBarShapes,
  colors: FloatingTabBarColors,
  elevations: FloatingTabBarElevations,
  animatedVisibilityScope: AnimatedVisibilityScope,
  modifier: Modifier,
  tabBarContentModifier: Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  Tab(
    icon = standaloneTab.icon,
    title = standaloneTab.title,
    isInline = false,
    isStandalone = true,
    modifier =
      modifier
        .sharedElement(
          sharedContentState = rememberSharedContentState("standaloneTab"),
          animatedVisibilityScope = animatedVisibilityScope,
          boundsTransform = BarBoundsTransform,
          zIndexInOverlay = 1f,
        )
        .tabPressScale(interactionSource)
        .shadow(shape = shapes.standaloneTabShape, elevation = elevations.expandedElevation)
        .background(color = colors.backgroundColor, shape = shapes.standaloneTabShape)
        .clip(shapes.standaloneTabShape)
        .then(tabBarContentModifier)
        .combinedClickable(
          onClick = standaloneTab.onClick,
          onLongClick = standaloneTab.onLongClick,
          indication = standaloneTab.indication?.invoke(),
          interactionSource = interactionSource,
        ),
  )
}

@Composable
private fun Tab(
  icon: @Composable () -> Unit,
  title: @Composable () -> Unit,
  isInline: Boolean,
  modifier: Modifier = Modifier,
  isStandalone: Boolean = false,
  isSelected: Boolean = false,
) {
  if (isStandalone || isInline) {
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
      icon()
    }
  } else {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = modifier.height(50.dp).widthIn(min = 44.dp),
    ) {
      icon()
      Box(Modifier.padding(top = 2.dp)) { title() }
    }
  }
}

/**
 * A custom modifier that provides smooth enter/exit animations without clipping shadows or other
 * content. This is an alternative to animateEnterExit that uses
 * renderInSharedTransitionScopeOverlay to prevent clipping.
 */
@Composable
private fun Modifier.animateEnterExitAccessory(
  sharedTransitionScope: SharedTransitionScope,
  animatedVisibilityScope: AnimatedVisibilityScope,
): Modifier =
  with(sharedTransitionScope) {
    with(animatedVisibilityScope) {
      val animatedAlpha by transition.animateFloat { targetState ->
        when (targetState) {
          EnterExitState.Visible -> 1f
          else -> 0f
        }
      }

      this@animateEnterExitAccessory.renderInSharedTransitionScopeOverlay()
        .graphicsLayer(
          compositingStrategy = CompositingStrategy.ModulateAlpha,
          alpha = animatedAlpha,
        )
    }
  }

private val BarBoundsTransform = BoundsTransform { _, _ ->
  spring(dampingRatio = 0.90f, stiffness = 520f)
}

@Composable
private fun Modifier.tabPressScale(interactionSource: InteractionSource): Modifier {
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.93f else 1f,
      animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f),
      label = "tabPressScale",
    )
  return this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

/** A custom modifier that provides crisp enter/exit animations with fade and subtle scale. */
@Composable
private fun Modifier.animateEnterExitTab(
  sharedTransitionScope: SharedTransitionScope,
  animatedVisibilityScope: AnimatedVisibilityScope,
): Modifier =
  with(sharedTransitionScope) {
    with(animatedVisibilityScope) {
      val animatedAlpha by
        transition.animateFloat(
          transitionSpec = {
            if (targetState == EnterExitState.Visible) {
              tween(durationMillis = 130, easing = FastOutSlowInEasing)
            } else {
              tween(durationMillis = 85, easing = FastOutSlowInEasing)
            }
          },
          label = "tabAlpha",
        ) { targetState ->
          when (targetState) {
            EnterExitState.Visible -> 1f
            else -> 0f
          }
        }

      val animatedScale by
        transition.animateFloat(
          transitionSpec = {
            if (targetState == EnterExitState.Visible) {
              spring(dampingRatio = 0.9f, stiffness = 520f)
            } else {
              tween(durationMillis = 95, easing = FastOutSlowInEasing)
            }
          },
          label = "tabScale",
        ) { targetState ->
          when (targetState) {
            EnterExitState.Visible -> 1f
            else -> 0.94f
          }
        }

      this@animateEnterExitTab
        .graphicsLayer(
          compositingStrategy = CompositingStrategy.ModulateAlpha,
          alpha = animatedAlpha,
          scaleX = animatedScale,
          scaleY = animatedScale,
        )
    }
  }

private class FloatingTabBarScopeImpl : FloatingTabBarScope {
  val tabs = mutableStateListOf<FloatingTabBarTab>()
  var standaloneTab: FloatingTabBarTab? by mutableStateOf(null)
    private set

  private var inlineTab: FloatingTabBarTab? = null

  fun getInlineTab(selectedTabKey: Any?): FloatingTabBarTab? {
    return if (selectedTabKey != standaloneTab?.key) {
      val selectedTab = tabs.find { it.key == selectedTabKey }
      if (selectedTab != null) {
        inlineTab = selectedTab
        selectedTab
      } else {
        inlineTab ?: tabs.firstOrNull()
      }
    } else {
      inlineTab ?: tabs.firstOrNull()
    }
  }

  override fun tab(
    key: Any,
    title: @Composable () -> Unit,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    indication: (@Composable () -> Indication)?,
  ) {
    tabs.add(
      FloatingTabBarTab(
        key = key,
        title = title,
        icon = icon,
        onClick = onClick,
        onLongClick = onLongClick,
        indication = indication,
      ),
    )
  }

  override fun standaloneTab(
    key: Any,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    indication: (@Composable () -> Indication)?,
  ) {
    standaloneTab =
      FloatingTabBarTab(
        key = key,
        title = {},
        icon = icon,
        onClick = onClick,
        onLongClick = onLongClick,
        indication = indication,
      )
  }
}

private data class FloatingTabBarTab(
  val key: Any,
  val title: @Composable () -> Unit,
  val icon: @Composable () -> Unit,
  val onClick: () -> Unit,
  val onLongClick: (() -> Unit)? = null,
  val indication: (@Composable () -> Indication)?,
)

/** Represents the colors used in [FloatingTabBar]. */
@Immutable
data class FloatingTabBarColors(
  val backgroundColor: Color,
  val accessoryBackgroundColor: Color,
  val selectedIndicatorColor: Color = Color.White.copy(alpha = 0.25f),
)

/** Represents the shapes used in [FloatingTabBar]. */
@Immutable
data class FloatingTabBarShapes(
  val tabBarShape: Shape,
  val tabShape: Shape,
  val standaloneTabShape: Shape,
  val accessoryShape: Shape,
)

/** Represents the elevations used in [FloatingTabBar]. */
@Immutable
data class FloatingTabBarElevations(
  val inlineElevation: Dp,
  val expandedElevation: Dp,
)

/** Represents the sizes and spacing used in [FloatingTabBar]. */
@Immutable
data class FloatingTabBarSizes(
  val tabBarContentPadding: PaddingValues,
  val tabInlineContentPadding: PaddingValues,
  val tabExpandedContentPadding: PaddingValues,
  val componentSpacing: Dp,
  val tabSpacing: Dp,
)

/** Contains the default values used by [FloatingTabBar]. */
object FloatingTabBarDefaults {
  /**
   * Creates a [FloatingTabBarColors] that represents the default colors used in a [FloatingTabBar].
   *
   * @param backgroundColor the color used for the tab bar background
   * @param accessoryBackgroundColor the color used for the accessory background
   */
  @Composable
  fun colors(
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    accessoryBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    selectedIndicatorColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
  ): FloatingTabBarColors =
    FloatingTabBarColors(
      backgroundColor = backgroundColor,
      accessoryBackgroundColor = accessoryBackgroundColor,
      selectedIndicatorColor = selectedIndicatorColor,
    )

  /**
   * Creates a [FloatingTabBarShapes] that represents the default shapes used in a [FloatingTabBar].
   *
   * @param tabBarShape the shape used to clip the tab bar
   * @param tabShape the shape used to clip individual tabs. Can be useful for example to control
   *   the click ripple effect shape
   * @param standaloneTabShape the shape used to clip the standalone tab
   * @param accessoryShape the shape used to clip the accessory container
   */
  @Composable
  fun shapes(
    tabBarShape: Shape = RoundedCornerShape(100),
    tabShape: Shape = RoundedCornerShape(100),
    standaloneTabShape: Shape = CircleShape,
    accessoryShape: Shape = RoundedCornerShape(100),
  ): FloatingTabBarShapes =
    FloatingTabBarShapes(
      tabBarShape = tabBarShape,
      tabShape = tabShape,
      standaloneTabShape = standaloneTabShape,
      accessoryShape = accessoryShape,
    )

  /**
   * Creates a [FloatingTabBarSizes] that represents the default sizes used in a [FloatingTabBar].
   *
   * @param tabBarContentPadding the padding applied to the tab bar content. This also applies to
   *   the standalone tab content.
   * @param tabInlineContentPadding the padding applied to tabs in inline state
   * @param tabExpandedContentPadding the padding applied to tabs in expanded state
   * @param componentSpacing the spacing between components
   * @param tabSpacing the spacing between tabs in expanded state
   */
  @Composable
  fun sizes(
    tabBarContentPadding: PaddingValues = PaddingValues(4.dp),
    tabInlineContentPadding: PaddingValues = PaddingValues(10.dp),
    tabExpandedContentPadding: PaddingValues = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
    componentSpacing: Dp = 10.dp,
    tabSpacing: Dp = 2.dp,
  ): FloatingTabBarSizes =
    FloatingTabBarSizes(
      tabBarContentPadding = tabBarContentPadding,
      tabInlineContentPadding = tabInlineContentPadding,
      tabExpandedContentPadding = tabExpandedContentPadding,
      componentSpacing = componentSpacing,
      tabSpacing = tabSpacing,
    )

  /**
   * Creates a [FloatingTabBarElevations] that represents the default elevations used in a
   * [FloatingTabBar].
   *
   * @param inlineElevation the elevation used for tabs in inline state
   * @param expandedElevation the elevation used for tabs in expanded state
   */
  @Composable
  fun elevations(
    inlineElevation: Dp = 6.dp,
    expandedElevation: Dp = 12.dp,
  ): FloatingTabBarElevations =
    FloatingTabBarElevations(
      inlineElevation = inlineElevation,
      expandedElevation = expandedElevation,
    )
}
