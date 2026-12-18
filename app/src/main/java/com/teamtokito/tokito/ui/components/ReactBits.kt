package com.teamtokito.tokito.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/**
 * Word-by-word reveal for text that just arrived, the way a streamed answer reads. A single Text
 * with per-word alpha, so wrapping and selection behave like plain text. With [animate] false, or
 * under reduced motion, the text is shown at once.
 */
@Composable
fun WordRevealText(
    text: String,
    animate: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    color: Color = LocalContentColor.current,
    perWordMs: Int = 28,
    maxMs: Int = 900,
    onRevealed: () -> Unit = {}
) {
    val reduce = rememberReducedMotion()
    val words = remember(text) { text.split(' ') }
    // Fully revealed is words + 2: each word takes two steps to reach full strength.
    val revealed = words.size + 2f
    val progress = remember(text) { Animatable(if (animate && !reduce) 0f else revealed) }
    LaunchedEffect(text, animate) {
        if (!animate || reduce || progress.value >= revealed) {
            if (animate) onRevealed()
            return@LaunchedEffect
        }
        val duration = (words.size * perWordMs).coerceAtMost(maxMs)
        // An opacity sweep across words: linear time, so the reading pace is steady.
        progress.animateTo(revealed, Motion.fade(duration, easing = LinearEasing))
        onRevealed()
    }
    val p = progress.value
    val annotated = if (p >= revealed) {
        AnnotatedString(text)
    } else {
        buildAnnotatedString {
            words.forEachIndexed { i, word ->
                val a = ((p - i) / 2f).coerceIn(0f, 1f)
                pushStyle(SpanStyle(color = color.copy(alpha = color.alpha * a)))
                append(word)
                if (i < words.lastIndex) append(' ')
                pop()
            }
        }
    }
    Text(text = annotated, modifier = modifier, style = style, color = color)
}

private fun onColorFor(bg: Color): Color =
    if (bg.luminance() >= 0.45f) Color(0xFF111111) else Color.White

// =============================================================================
// SpringCheck (ported from React Bits <SpringCheck />)
// =============================================================================

enum class SpringCheckStrike { Left, Center, Right, None }

private fun springCheckZeta(bounce: Float): Float =
    if (bounce <= 0f) 1f
    else (-ln(bounce.toDouble()) / sqrt(PI * PI + ln(bounce.toDouble()) * ln(bounce.toDouble()))).toFloat()

/**
 * Animated checkbox indicator from React Bits `<SpringCheck />`:
 * center-outward fill swell, overshoot box bounce, and progressive tick path draw.
 */
@Composable
fun SpringCheckBox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    disabled: Boolean = false,
    color: Color = Tokito.colors.textLow,
    fillColor: Color = Tokito.colors.accentFill,
    checkColor: Color = Tokito.colors.onAccent,
    boxSize: Dp = 26.dp,
    boxRadius: Dp = 9.dp,
    bounce: Float = 0.2f,
    progressOut: ((Float) -> Unit)? = null
) {
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduce && !disabled) 0.92f else 1f,
        animationSpec = tween(160),
        label = "scPress"
    )

    val t = remember { Animatable(if (checked) 1f else 0f) }
    val damping = (1f - springCheckZeta(bounce.coerceIn(0f, 0.5f))).coerceIn(0.35f, 1f)
    LaunchedEffect(checked, reduce) {
        val target = if (checked) 1f else 0f
        if (reduce) {
            t.snapTo(target)
        } else {
            t.animateTo(
                target,
                spring(dampingRatio = damping, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }
    progressOut?.invoke(t.value)

    val ringWidth = if (boxSize >= 24.dp) 2.dp else 1.5.dp
    val boxShape = RoundedCornerShape(boxRadius)
    val tickPath = remember { Path() }
    val tickMeasure = remember { PathMeasure() }
    val tickSegment = remember { Path() }

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !disabled,
                role = Role.Checkbox,
                onClick = {
                    haptics.confirm()
                    onCheckedChange(!checked)
                }
            )
            .semantics {
                stateDescription = if (checked) "Checked" else "Unchecked"
            },
        contentAlignment = Alignment.Center
    ) {
        val v = t.value
        val held = v.coerceIn(0f, 1f)
        val boxSwell = 1f + 0.35f * (v - 1f).coerceAtLeast(0f)
        val fillScale = v.coerceAtLeast(0f)

        Box(
            modifier = Modifier
                .size(boxSize)
                .graphicsLayer {
                    scaleX = pressScale * boxSwell
                    scaleY = pressScale * boxSwell
                }
                .clip(boxShape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rPx = boxRadius.toPx()
                val ringPx = ringWidth.toPx()
                // Subtle outer ring
                drawRoundRect(
                    color = color.copy(alpha = 0.34f),
                    topLeft = Offset(ringPx / 2f, ringPx / 2f),
                    size = Size(size.width - ringPx, size.height - ringPx),
                    cornerRadius = CornerRadius(rPx, rPx),
                    style = Stroke(width = ringPx)
                )
                // Center-outward fill swell
                if (fillScale > 0.001f) {
                    val w = size.width * fillScale
                    val h = size.height * fillScale
                    val left = (size.width - w) / 2f
                    val top = (size.height - h) / 2f
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(rPx * fillScale, rPx * fillScale)
                    )
                }
                // Progressive tick draw
                if (held > 0.02f) {
                    tickPath.reset()
                    tickPath.moveTo(size.width * 0.25f, size.height * 0.53f)
                    tickPath.lineTo(size.width * 0.43f, size.height * 0.70f)
                    tickPath.lineTo(size.width * 0.76f, size.height * 0.33f)
                    tickMeasure.setPath(tickPath, false)
                    tickSegment.reset()
                    tickMeasure.getSegment(0f, tickMeasure.length * held, tickSegment, true)
                    drawPath(
                        path = tickSegment,
                        color = checkColor,
                        style = Stroke(
                            width = (size.width * 0.11f).coerceAtLeast(2f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

// =============================================================================
// SquishSwitch (ported from React Bits <SquishSwitch />)
// =============================================================================

/**
 * Precision Apple-style toggle switch with a pure circular thumb, GPU sub-pixel glide,
 * position-locked track color morphing, and momentum-preserving spring physics.
 */
@Composable
fun SquishSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trackColor: Color = Tokito.colors.fill,
    trackOnColor: Color = Tokito.colors.accentFill,
    thumbColor: Color = Color.Unspecified,
    thumbOnColor: Color = Color.Unspecified,
    width: Dp = 51.dp,
    height: Dp = 31.dp,
    radius: Dp = 16.dp,
    @Suppress("UNUSED_PARAMETER") speed: Float = 50f,
    @Suppress("UNUSED_PARAMETER") stretch: Float = 0f,
    @Suppress("UNUSED_PARAMETER") colorDurationMs: Int = 220
) {
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val insetPx = with(density) { 2.dp.toPx() }
    val widthPx = with(density) { width.toPx() }
    val heightPx = with(density) { height.toPx() }
    val thumbPx = (heightPx - insetPx * 2f).coerceAtLeast(4f)
    val minX = insetPx
    val maxX = (widthPx - insetPx - thumbPx).coerceAtLeast(minX)
    val midX = (minX + maxX) / 2f

    val trackRadius = radius.coerceAtMost(height / 2)
    val appleSpring = remember {
        spring(dampingRatio = 0.82f, stiffness = 780f, visibilityThreshold = 0.05f)
    }

    val x = remember { Animatable(if (checked) maxX else minX) }
    var dragging by remember { mutableStateOf(false) }
    val checkedLatest by rememberUpdatedState(checked)
    val onCheckedLatest by rememberUpdatedState(onCheckedChange)

    LaunchedEffect(checked, dragging, minX, maxX, reduce) {
        if (dragging) return@LaunchedEffect
        val target = if (checked) maxX else minX
        if (reduce) {
            x.snapTo(target)
        } else {
            x.animateTo(targetValue = target, animationSpec = appleSpring)
        }
    }

    val progress = if (maxX > minX) {
        ((x.value - minX) / (maxX - minX)).coerceIn(0f, 1f)
    } else if (checked) {
        1f
    } else {
        0f
    }

    val resolvedThumbOff = if (thumbColor != Color.Unspecified) thumbColor else Color.White
    val resolvedThumbOn = if (thumbOnColor != Color.Unspecified) thumbOnColor else Color.White
    val resolvedTrackColor = lerp(trackColor, trackOnColor, progress)
    val resolvedThumbColor = lerp(resolvedThumbOff, resolvedThumbOn, progress)
    val rimAlpha = 0.14f * (1f - progress)

    Box(
        modifier = modifier
            .size(width, height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(trackRadius))
            .background(resolvedTrackColor)
            .border(0.65.dp, Color.White.copy(alpha = rimAlpha), RoundedCornerShape(trackRadius))
            .semantics {
                role = Role.Switch
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                stateDescription = if (checked) "On" else "Off"
                if (enabled) {
                    onClick {
                        haptics.tick()
                        onCheckedLatest(!checkedLatest)
                        true
                    }
                }
            }
            .pointerInput(enabled, minX, maxX, reduce) {
                if (!enabled) return@pointerInput
                val tracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    tracker.resetTracking()
                    tracker.addPosition(down.uptimeMillis, down.position)

                    var isHorizontalDrag = false
                    var dragStartThresholdCrossed = checkedLatest

                    val dragChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        change.consume()
                        isHorizontalDrag = true
                        dragging = true
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            x.stop()
                            val nx = (x.value + overSlop).coerceIn(minX, maxX)
                            x.snapTo(nx)
                        }
                    }

                    if (isHorizontalDrag && dragChange != null) {
                        dragStartThresholdCrossed = x.value > midX
                        val completed = horizontalDrag(dragChange.id) { change ->
                            val delta = change.positionChange().x
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val nx = (x.value + delta).coerceIn(minX, maxX)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                x.snapTo(nx)
                            }
                            val overMid = nx > midX
                            if (overMid != dragStartThresholdCrossed) {
                                dragStartThresholdCrossed = overMid
                                haptics.tick()
                            }
                        }

                        val vx = if (completed) tracker.calculateVelocity().x else 0f
                        val projected = x.value + vx * 0.06f
                        val finalChecked = projected > midX
                        dragging = false
                        if (finalChecked != checkedLatest) {
                            if (!completed) haptics.tick()
                            onCheckedLatest(finalChecked)
                        }
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            val target = if (finalChecked) maxX else minX
                            if (reduce) {
                                x.snapTo(target)
                            } else {
                                x.animateTo(
                                    targetValue = target,
                                    animationSpec = appleSpring,
                                    initialVelocity = vx
                                )
                            }
                        }
                    } else if (!isHorizontalDrag) {
                        // Wait cleanly for release without consuming vertical scroll
                        val upOrCancel = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (upOrCancel == null || (!upOrCancel.isConsumed && !upOrCancel.pressed)) {
                            haptics.tick()
                            onCheckedLatest(!checkedLatest)
                        } else {
                            while (true) {
                                val event = awaitPointerEvent()
                                val ptr = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (ptr.isConsumed) break
                                if (!ptr.pressed) {
                                    ptr.consume()
                                    haptics.tick()
                                    onCheckedLatest(!checkedLatest)
                                    break
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val thumbDp = with(density) { thumbPx.toDp() }
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = x.value
                    translationY = insetPx
                }
                .size(thumbDp)
                .shadow(
                    elevation = 3.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(CircleShape)
                .background(resolvedThumbColor)
                .border(0.5.dp, Color.Black.copy(alpha = 0.08f), CircleShape)
        )
    }
}

// =============================================================================
// Stepper (ported from React Bits <Stepper />)
// =============================================================================

enum class StepperIndicator { Numbers, Dots, Bars }

enum class StepperTransition { Slide, Fade, None }

data class StepperStep(
    val title: String? = null,
    val description: String? = null,
    val icon: ImageVector? = null,
    val content: @Composable () -> Unit
)

/**
 * Multi-step onboarding & flow stepper ported from React Bits `<Stepper />`.
 *
 * Features a framed frosted panel, animated sliding glider pill in the indicator track,
 * animated height and directional slide/fade transitions between steps, and Back/Continue footer.
 */
@Composable
fun Stepper(
    steps: List<StepperStep>,
    modifier: Modifier = Modifier,
    step: Int? = null,
    initialStep: Int = 1,
    onStepChange: (Int) -> Unit = {},
    onFinalStepCompleted: () -> Unit = {},
    indicator: StepperIndicator = StepperIndicator.Numbers,
    transition: StepperTransition = StepperTransition.Slide,
    linear: Boolean = false,
    disableStepIndicators: Boolean = false,
    showFooter: Boolean = true,
    backButtonText: String = "Back",
    nextButtonText: String = "Continue",
    completeButtonText: String = "Complete",
    backEnabled: Boolean = true,
    nextEnabled: Boolean = true,
    completedContent: (@Composable () -> Unit)? = null,
    accentColor: Color = Tokito.colors.accentFill,
    frame: Boolean = true,
    radius: Dp = 24.dp
) {
    if (steps.isEmpty()) return

    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val total = steps.size

    var internal by remember { mutableIntStateOf(initialStep.coerceIn(1, total + 1)) }
    val current = (step ?: internal).coerceIn(1, total + 1)
    val completed = current > total
    var reached by remember { mutableIntStateOf(current) }
    if (current > reached) reached = current

    val wellRadius = (radius - 8.dp).coerceAtLeast(6.dp)
    val tileRadius = (wellRadius - 4.dp).coerceAtLeast(4.dp)
    val frameShape = RoundedCornerShape(radius)
    val wellShape = RoundedCornerShape(wellRadius)
    val tileShape = RoundedCornerShape(tileRadius)
    val onAccent = onColorFor(accentColor)

    fun go(target: Int) {
        val next = target.coerceIn(1, total + 1)
        if (next == current) return
        if (step == null) internal = next
        haptics.tick()
        if (next > total) onFinalStepCompleted() else onStepChange(next)
    }

    fun reachable(number: Int): Boolean =
        !disableStepIndicators && number != current && (!linear || number <= minOf(reached, total))

    val panelModifier = if (frame) {
        modifier
            .fillMaxWidth()
            .clip(frameShape)
            .background(colors.cardTranslucent)
            .border(0.75.dp, colors.cardBorder, frameShape)
            .padding(8.dp)
    } else {
        modifier.fillMaxWidth()
    }

    Column(modifier = panelModifier) {
        // ---- Header Indicators
        when (indicator) {
            StepperIndicator.Dots -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (frame) 12.dp else 0.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    steps.forEachIndexed { index, _ ->
                        val number = index + 1
                        val active = number == current
                        val complete = completed || number < current
                        val scale by animateFloatAsState(
                            targetValue = if (active) 1.3f else 1f,
                            animationSpec = if (reduce) tween(1) else Motion.standard(),
                            label = "dotScale"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                active -> accentColor
                                complete -> colors.textMid
                                else -> colors.fill
                            },
                            animationSpec = tween(220),
                            label = "dotColor"
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    enabled = reachable(number),
                                    role = Role.Tab
                                ) { go(number) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .clip(RoundedCornerShape(50))
                                    .background(dotColor)
                            )
                        }
                    }
                }
            }

            StepperIndicator.Bars -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (frame) 12.dp else 0.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    steps.forEachIndexed { index, _ ->
                        val number = index + 1
                        val filled = completed || number <= current
                        val fillFraction by animateFloatAsState(
                            targetValue = if (filled) 1f else 0f,
                            animationSpec = if (reduce) tween(1) else Motion.standard(),
                            label = "barFill"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    enabled = reachable(number),
                                    role = Role.Tab
                                ) { go(number) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.fill)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = fillFraction
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .background(accentColor)
                                )
                            }
                        }
                    }
                }
            }

            StepperIndicator.Numbers -> {
                val segmentOffsets = remember(total) { MutableList(total) { 0f } }
                val segmentWidths = remember(total) { MutableList(total) { 0f } }
                var layoutTick by remember { mutableIntStateOf(0) }

                val activeIdx = (current.coerceAtMost(total) - 1).coerceAtLeast(0)
                val targetX = with(density) { segmentOffsets.getOrElse(activeIdx) { 0f }.toDp() }
                val targetW = with(density) { segmentWidths.getOrElse(activeIdx) { 0f }.toDp() }
                val gliderX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = if (reduce) tween(1) else Motion.standard(),
                    label = "gliderX"
                )
                val gliderW by animateDpAsState(
                    targetValue = targetW,
                    animationSpec = if (reduce) tween(1) else Motion.standard(),
                    label = "gliderW"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(wellShape)
                        .background(colors.fill)
                        .padding(4.dp)
                ) {
                    if (!completed && gliderW > 0.dp && layoutTick >= 0) {
                        Box(
                            modifier = Modifier
                                .offset(x = gliderX)
                                .width(gliderW)
                                .heightIn(min = Space.touch)
                                .clip(tileShape)
                                .background(colors.surfaceRaised)
                                .border(0.5.dp, colors.cardBorder, tileShape)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        steps.forEachIndexed { index, entry ->
                            val number = index + 1
                            val isComplete = completed || number < current
                            val isActive = number == current
                            val badgeBg by animateColorAsState(
                                targetValue = if (isComplete) accentColor else Color.Transparent,
                                animationSpec = tween(180),
                                label = "badgeBg"
                            )
                            val badgeFg = when {
                                isComplete -> onAccent
                                isActive -> colors.textHigh
                                else -> colors.textMid
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = Space.touch)
                                    .onGloballyPositioned { coords ->
                                        val px = coords.positionInParent().x
                                        val pw = coords.size.width.toFloat()
                                        if (segmentOffsets[index] != px || segmentWidths[index] != pw) {
                                            segmentOffsets[index] = px
                                            segmentWidths[index] = pw
                                            layoutTick++
                                        }
                                    }
                                    .clip(tileShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        enabled = reachable(number),
                                        role = Role.Tab
                                    ) { go(number) }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(badgeBg)
                                        .then(
                                            if (!isComplete) {
                                                Modifier.border(
                                                    width = if (isActive) 1.5.dp else 1.dp,
                                                    color = if (isActive) colors.textHigh else colors.cardBorder,
                                                    shape = RoundedCornerShape(50)
                                                )
                                            } else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isComplete -> Icon(
                                            imageVector = AppleSymbols.Checkmark,
                                            contentDescription = "Complete",
                                            tint = badgeFg,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        entry.icon != null -> Icon(
                                            imageVector = entry.icon,
                                            contentDescription = null,
                                            tint = badgeFg,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        else -> Text(
                                            text = "$number",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = badgeFg
                                        )
                                    }
                                }
                                if (!entry.title.isNullOrBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isActive || isComplete) colors.textHigh else colors.textMid,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- Body + Footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (frame) 12.dp else 0.dp,
                    end = if (frame) 12.dp else 0.dp,
                    top = 20.dp,
                    bottom = if (frame) 12.dp else 0.dp
                )
        ) {
            AnimatedContent(
                targetState = current,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(if (reduce) tween(1) else Motion.standard()),
                transitionSpec = {
                    val forward = targetState > initialState
                    when {
                        reduce || transition == StepperTransition.None ->
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        transition == StepperTransition.Fade ->
                            fadeIn(tween(240)) togetherWith fadeOut(tween(160))
                        else -> {
                            val dir = if (forward) 1 else -1
                            (slideInHorizontally(Motion.standard()) { it / 5 * dir } + fadeIn(tween(260, delayMillis = 60)))
                                .togetherWith(slideOutHorizontally(tween(180)) { -it / 5 * dir } + fadeOut(tween(140)))
                        }
                    }
                },
                label = "stepperContent"
            ) { targetStep ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (targetStep > total) {
                        completedContent?.invoke()
                    } else {
                        steps[targetStep - 1].content()
                    }
                }
            }

            if (showFooter && !completed) {
                val isLast = current == total
                val nextLabel = if (isLast) completeButtonText else nextButtonText
                val buttonRadius = (radius * 0.5f).coerceAtLeast(8.dp)
                val buttonShape = RoundedCornerShape(buttonRadius)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (current > 1) {
                        val backInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .heightIn(min = Space.touch)
                                .alpha(if (backEnabled) 1f else 0.4f)
                                .pressScale(backInteraction, 0.96f)
                                .clip(buttonShape)
                                .background(colors.surfaceRaised)
                                .border(0.5.dp, colors.cardBorder, buttonShape)
                                .clickable(
                                    interactionSource = backInteraction,
                                    indication = null,
                                    enabled = backEnabled,
                                    role = Role.Button
                                ) { go(current - 1) }
                                .padding(start = 10.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = AppleSymbols.ChevronLeft,
                                contentDescription = null,
                                tint = colors.textHigh,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = backButtonText,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textHigh,
                                maxLines = 1
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    val nextInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .heightIn(min = Space.touch)
                            .alpha(if (nextEnabled) 1f else 0.4f)
                            .pressScale(nextInteraction, 0.96f)
                            .clip(buttonShape)
                            .background(accentColor)
                            .clickable(
                                interactionSource = nextInteraction,
                                indication = null,
                                enabled = nextEnabled,
                                role = Role.Button
                            ) { go(current + 1) }
                            .padding(start = 14.dp, end = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = nextLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = onAccent,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = if (isLast) AppleSymbols.Checkmark else AppleSymbols.ArrowRight,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// JellyRadio (ported from React Bits <JellyRadio />)
// =============================================================================

enum class JellyRadioSize(val height: Dp, val fontSize: TextUnit, val horizontalPadding: Dp) {
    Sm(28.dp, 12.sp, 12.dp),
    Md(36.dp, 13.sp, 16.dp),
    Lg(44.dp, 14.sp, 20.dp)
}

data class JellyRadioItem(
    val value: String,
    val label: String = value,
    val icon: ImageVector? = null,
    val disabled: Boolean = false
)

/**
 * Tactile radio chip group ported from React Bits `<JellyRadio />`.
 *
 * The selected chip swells with a wide-before-tall jelly spring while neighboring chips barge
 * outward and shrink slightly, staggered by distance from the active chip.
 */
@Composable
fun JellyRadio(
    items: List<JellyRadioItem>,
    selectedValue: String,
    onSelect: (value: String, index: Int) -> Unit,
    modifier: Modifier = Modifier,
    chipColor: Color = Tokito.colors.cardTranslucent,
    activeColor: Color = Tokito.colors.accentFill,
    textColor: Color = Tokito.colors.textHigh,
    activeTextColor: Color = Tokito.colors.onAccent,
    size: JellyRadioSize = JellyRadioSize.Md,
    gap: Dp = 8.dp,
    radius: Dp = 18.dp,
    swell: Float = 0.2f,
    barge: Dp = 6.dp,
    shrink: Float = 0.05f,
    jelly: Float = 1f,
    bounce: Float = 0.25f,
    staggerMs: Long = 22L,
    stiffness: Float = 580f,
    disabled: Boolean = false
) {
    if (items.isEmpty()) return

    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current

    val at = items.indexOfFirst { it.value == selectedValue }.coerceAtLeast(0)
    val itemsKey = remember(items) { items.joinToString("|") { it.value } }
    val widthsPx = remember(itemsKey) { MutableList(items.size) { 0 } }
    val anims = remember(itemsKey) {
        List(items.size) {
            Triple(Animatable(0f), Animatable(1f), Animatable(1f))
        }
    }
    var measuredCount by remember(itemsKey) { mutableIntStateOf(0) }

    val bargePx = with(density) { barge.toPx() }
    val chipHeightPx = with(density) { size.height.toPx() }
    val maxWidthPx = widthsPx.maxOrNull()?.toFloat() ?: 0f
    val padXDp = with(density) { (ceil((maxWidthPx * swell * 1.3f) / 2f + bargePx) + 2f).toDp() }
    val padYDp = with(density) { (ceil((chipHeightPx * swell) / 2f) + 2f).toDp() }

    LaunchedEffect(at, measuredCount, itemsKey, swell, barge, shrink, jelly, bounce, staggerMs, stiffness, reduce) {
        val selW = widthsPx.getOrElse(at) { 0 }.toFloat()
        val push = (selW * swell) / 2f + bargePx
        anims.forEachIndexed { i, (xAnim, sxAnim, syAnim) ->
            val on = i == at
            val far = abs(i - at)
            val dir = (i - at).sign.toFloat()
            val targetX = dir * push
            val targetScale = if (on) 1f + swell else 1f - shrink

            if (reduce || measuredCount == 0) {
                xAnim.snapTo(targetX)
                sxAnim.snapTo(targetScale)
                syAnim.snapTo(targetScale)
            } else {
                val k = (stiffness * (1f - 0.12f * minOf(far, 3))).coerceAtLeast(80f)
                val baseDamping = (1f - bounce).coerceIn(0.25f, 1f)
                val sxDamping = (1f - minOf(0.85f, bounce + 0.3f * jelly)).coerceIn(0.15f, 1f)
                val delayMs = far * staggerMs

                launch {
                    if (delayMs > 0) delay(delayMs)
                    xAnim.animateTo(targetX, spring(dampingRatio = baseDamping, stiffness = k))
                }
                launch {
                    if (delayMs > 0) delay(delayMs)
                    sxAnim.animateTo(targetScale, spring(dampingRatio = sxDamping, stiffness = k * (1f + 0.24f * jelly)))
                }
                launch {
                    val syDelay = delayMs + (50f * jelly).toLong().coerceAtLeast(0L)
                    if (syDelay > 0) delay(syDelay)
                    syAnim.animateTo(targetScale, spring(dampingRatio = baseDamping, stiffness = k * (1f - 0.14f * jelly)))
                }
            }
        }
    }

    val chipShape = RoundedCornerShape(radius)

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .alpha(if (disabled) 0.5f else 1f)
            .padding(horizontal = padXDp, vertical = padYDp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, item ->
            val isSelected = i == at
            val isEnabled = !disabled && !item.disabled
            val (xAnim, sxAnim, syAnim) = anims[i]
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()

            val bg by animateColorAsState(
                targetValue = if (isSelected) activeColor else chipColor,
                animationSpec = tween(200),
                label = "jrBg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) activeTextColor else textColor,
                animationSpec = tween(200),
                label = "jrFg"
            )
            val pressScale by animateFloatAsState(
                targetValue = if (pressed && !reduce && isEnabled) 0.97f else 1f,
                animationSpec = tween(160),
                label = "jrPress"
            )

            Row(
                modifier = Modifier
                    .onSizeChanged { sz ->
                        if (widthsPx[i] != sz.width) {
                            widthsPx[i] = sz.width
                            measuredCount++
                        }
                    }
                    .graphicsLayer {
                        translationX = xAnim.value
                        scaleX = sxAnim.value * pressScale
                        scaleY = syAnim.value * pressScale
                    }
                    .height(size.height)
                    .alpha(if (!disabled && item.disabled) 0.4f else 1f)
                    .clip(chipShape)
                    .background(bg)
                    .then(
                        if (!isSelected) Modifier.border(0.5.dp, colors.cardBorder, chipShape)
                        else Modifier
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = isEnabled && !isSelected,
                        role = Role.RadioButton
                    ) {
                        haptics.tick()
                        onSelect(item.value, i)
                    }
                    .padding(horizontal = size.horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.icon != null) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size((size.fontSize.value + 2f).dp)
                    )
                }
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = size.fontSize,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Official 4-color Google "G" mark drawn with Compose Canvas.
 */
@Composable
fun GoogleLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.18f
        val pad = strokeW / 2f + w * 0.04f
        val arcSize = Size(w - pad * 2f, h - pad * 2f)
        val topLeft = Offset(pad, pad)

        // Red (top-left to top-right)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 212f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Yellow (left)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 148f,
            sweepAngle = 66f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Green (bottom)
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Blue (right arc + horizontal bar)
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 54f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        val barY = h * 0.5f
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(w * 0.50f, barY),
            end = Offset(w - pad + strokeW * 0.42f, barY),
            strokeWidth = strokeW,
            cap = StrokeCap.Butt
        )
    }
}

