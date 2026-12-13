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

// =============================================================================
// CodeSlots (ported from React Bits <CodeSlots />)
// =============================================================================

enum class CodeSlotsStatus { Idle, Error, Success }

/**
 * Animated OTP code slot input ported from React Bits `<CodeSlots />`.
 *
 * Digits land with a spring-driven center fill and vertical rise; `Error` drains filled slots
 * from last to first under [dangerColor] and clears the code; `Success` merges fills into a
 * center-outward [accentColor] wash with an animated checkmark.
 */
@Composable
fun CodeSlots(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    length: Int = 6,
    onComplete: (String) -> Unit = {},
    status: CodeSlotsStatus = CodeSlotsStatus.Idle,
    mask: Boolean = false,
    caret: Boolean = true,
    disabled: Boolean = false,
    autoFocus: Boolean = false,
    accentColor: Color = Tokito.colors.accentFill,
    inkColor: Color = Tokito.colors.textHigh,
    slotColor: Color = Tokito.colors.fill,
    digitColor: Color = Tokito.colors.onAccent,
    dangerColor: Color = Tokito.colors.danger,
    slotSize: Dp = 44.dp,
    gap: Dp = 8.dp,
    radius: Dp = 12.dp,
    bounce: Float = 0.2f,
    settleMs: Int = 300,
    rise: Dp = 8.dp,
    cascadeMs: Long = 20L
) {
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    val cleanValue = remember(value, length) { value.filter { it.isDigit() }.take(length) }
    val activeIndex = remember(cleanValue, length) {
        if (cleanValue.length >= length) length - 1 else cleanValue.length
    }

    val slotScales = remember(length) { List(length) { Animatable(if (it < cleanValue.length) 1f else 0f) } }
    val slotDrops = remember(length) { List(length) { Animatable(if (status == CodeSlotsStatus.Success) 1f else 0f) } }
    val openWash = remember { Animatable(if (status == CodeSlotsStatus.Success) 1f else 0f) }
    val checkAnim = remember { Animatable(if (status == CodeSlotsStatus.Success) 1f else 0f) }

    var prevCode by remember { mutableStateOf(cleanValue) }
    var draining by remember { mutableStateOf(false) }

    val slotHeight = slotSize * 1.18f
    val clampedRadius = radius.coerceAtMost(slotSize / 2)
    val slotShape = RoundedCornerShape(clampedRadius)
    val risePx = with(density) { rise.toPx() }
    val sinkPx = with(density) { (slotHeight * 0.5f).toPx() }
    val digitFontSize = (slotSize.value * 0.5f).sp
    val springDamping = (1f - bounce.coerceIn(0f, 0.5f)).coerceIn(0.4f, 1f)

    // Drive individual slot landing / clearing when cleanValue changes
    LaunchedEffect(cleanValue, status, reduce) {
        if (status == CodeSlotsStatus.Error) return@LaunchedEffect
        val landing = mutableListOf<Int>()
        val leaving = mutableListOf<Int>()
        for (i in 0 until length) {
            val nowChar = cleanValue.getOrNull(i)
            val oldChar = prevCode.getOrNull(i)
            if (nowChar != oldChar) {
                if (nowChar != null) landing += i else leaving += i
            }
        }
        prevCode = cleanValue
        val step = if (reduce || status == CodeSlotsStatus.Success) 0L else cascadeMs
        landing.forEachIndexed { idx, slotIdx ->
            launch {
                if (step > 0L && idx > 0) delay(idx * step)
                if (reduce) {
                    slotScales[slotIdx].snapTo(1f)
                } else {
                    slotScales[slotIdx].snapTo(0f)
                    slotScales[slotIdx].animateTo(1f, spring(dampingRatio = springDamping, stiffness = Spring.StiffnessMedium))
                }
            }
        }
        leaving.reversed().forEachIndexed { idx, slotIdx ->
            launch {
                if (step > 0L && idx > 0) delay(idx * step)
                if (reduce) slotScales[slotIdx].snapTo(0f)
                else slotScales[slotIdx].animateTo(0f, spring(dampingRatio = springDamping, stiffness = Spring.StiffnessMedium))
            }
        }
    }

    // Drive success wash & error drain
    LaunchedEffect(status, reduce) {
        when (status) {
            CodeSlotsStatus.Success -> {
                haptics.confirm()
                if (reduce) {
                    openWash.snapTo(1f)
                    slotDrops.forEach { it.snapTo(1f) }
                    checkAnim.snapTo(1f)
                } else {
                    launch { openWash.animateTo(1f, tween(300)) }
                    slotDrops.forEachIndexed { k, d ->
                        launch {
                            delay(60L + k * 30L)
                            d.animateTo(1f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium))
                        }
                    }
                    delay(280L)
                    checkAnim.animateTo(1f, spring(dampingRatio = springDamping, stiffness = Spring.StiffnessMedium))
                }
            }
            CodeSlotsStatus.Error -> {
                haptics.reject()
                val filledIndices = (0 until length).filter { it < cleanValue.length }.reversed()
                if (filledIndices.isNotEmpty()) {
                    draining = true
                    val step = if (reduce) 0L else cascadeMs
                    filledIndices.forEachIndexed { k, slotIdx ->
                        launch {
                            if (step > 0L && k > 0) delay(k * step)
                            if (reduce) slotScales[slotIdx].snapTo(0f)
                            else slotScales[slotIdx].animateTo(0f, spring(dampingRatio = springDamping, stiffness = Spring.StiffnessMedium))
                        }
                    }
                    delay(if (reduce) 300L else (filledIndices.size - 1) * step + settleMs.toLong())
                    draining = false
                    prevCode = ""
                    onValueChange("")
                }
            }
            CodeSlotsStatus.Idle -> {
                if (openWash.value > 0f) {
                    if (reduce) {
                        openWash.snapTo(0f)
                        checkAnim.snapTo(0f)
                        slotDrops.forEach { it.snapTo(0f) }
                    } else {
                        launch { checkAnim.animateTo(0f, tween(150)) }
                        launch {
                            delay(60L)
                            openWash.animateTo(0f, tween(200))
                        }
                        slotDrops.forEach { d ->
                            launch {
                                delay(100L)
                                d.animateTo(0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium))
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(autoFocus) {
        if (autoFocus) focusRequester.requestFocus()
    }

    val caretTransition = rememberInfiniteTransition(label = "csCaret")
    val caretBlink by caretTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1000
                1f at 0
                1f at 499
                0f at 500
                0f at 999
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "csCaretBlink"
    )

    val rowWidth = slotSize * length + gap * (length - 1)

    Box(
        modifier = modifier
            .width(rowWidth)
            .height(slotHeight)
            .alpha(if (disabled) 0.5f else 1f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !disabled
            ) {
                focusRequester.requestFocus()
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Hidden input capturing numeric typing, paste, and autofill
        BasicTextField(
            value = cleanValue,
            onValueChange = { raw ->
                if (disabled || draining || status == CodeSlotsStatus.Success) return@BasicTextField
                val digits = raw.filter { it.isDigit() }.take(length)
                if (digits != cleanValue) {
                    haptics.tick()
                    onValueChange(digits)
                    if (digits.length == length && cleanValue.length < length) {
                        onComplete(digits)
                    }
                }
            },
            enabled = !disabled && status != CodeSlotsStatus.Success,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .alpha(0f)
        )

        // Slots row
        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until length) {
                val ch = cleanValue.getOrNull(i)?.let { if (mask) "•" else it.toString() }
                val isActive = focused && i == activeIndex && status != CodeSlotsStatus.Success
                val slotBg = when {
                    status == CodeSlotsStatus.Error -> lerp(slotColor, dangerColor, 0.20f)
                    isActive -> lerp(slotColor, inkColor, 0.08f)
                    else -> slotColor
                }
                val fillTint = if (status == CodeSlotsStatus.Error) dangerColor else accentColor
                val t = slotScales[i].value
                val d = slotDrops[i].value
                val digitAlpha = t.coerceIn(0f, 1f) * (1f - (d / 0.6f).coerceIn(0f, 1f))
                val digitOffsetY = (1f - t) * risePx + d.coerceAtLeast(0f) * sinkPx

                Box(
                    modifier = Modifier
                        .size(slotSize, slotHeight)
                        .clip(slotShape)
                        .background(slotBg)
                        .then(
                            if (isActive && status == CodeSlotsStatus.Idle) {
                                Modifier.border(1.25.dp, accentColor.copy(alpha = 0.65f), slotShape)
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (t > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = t.coerceAtLeast(0f)
                                    scaleY = t.coerceAtLeast(0f)
                                }
                                .clip(slotShape)
                                .background(fillTint)
                        )
                    }
                    if (ch != null) {
                        Text(
                            text = ch,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = digitFontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = digitColor,
                            modifier = Modifier.graphicsLayer {
                                translationY = digitOffsetY
                                alpha = digitAlpha
                            }
                        )
                    }
                    if (caret && isActive && !disabled && status != CodeSlotsStatus.Success && (status == CodeSlotsStatus.Error || ch == null)) {
                        Box(
                            modifier = Modifier
                                .width(1.75.dp)
                                .height(slotHeight * 0.48f)
                                .graphicsLayer { alpha = if (reduce) 1f else caretBlink }
                                .background(inkColor)
                        )
                    }
                }
            }
        }

        // Success wash + checkmark overlay
        val washFrac = openWash.value.coerceIn(0f, 1f)
        if (washFrac > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = washFrac
                        transformOrigin = TransformOrigin.Center
                    }
                    .clip(slotShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                val c = checkAnim.value
                Icon(
                    imageVector = AppleSymbols.Checkmark,
                    contentDescription = "Code accepted",
                    tint = digitColor,
                    modifier = Modifier
                        .size(slotSize * 0.6f)
                        .graphicsLayer {
                            translationY = (1f - c) * with(density) { 8.dp.toPx() }
                            val s = 0.85f + 0.15f * c.coerceAtLeast(0f)
                            scaleX = s
                            scaleY = s
                            alpha = c.coerceIn(0f, 1f)
                        }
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

// =============================================================================
// VoicePill (ported from React Bits <VoicePill />)
// =============================================================================

enum class VoicePillShape { Pill, Rounded }

enum class VoicePillMode { Auto, Hold, Toggle }

enum class VoicePillStopReason { Release, Tap, Key, Cancel, Disabled }

private val VOICE_SYLLABLES = arrayOf(
    floatArrayOf(0.10f, 0.16f, 0.90f),
    floatArrayOf(0.30f, 0.12f, 0.70f),
    floatArrayOf(0.50f, 0.20f, 1.00f),
    floatArrayOf(0.95f, 0.14f, 0.80f),
    floatArrayOf(1.15f, 0.10f, 0.60f),
    floatArrayOf(1.30f, 0.22f, 0.95f),
    floatArrayOf(1.90f, 0.16f, 0.85f),
    floatArrayOf(2.12f, 0.12f, 0.70f),
    floatArrayOf(2.30f, 0.18f, 0.90f),
    floatArrayOf(2.55f, 0.10f, 0.50f),
    floatArrayOf(3.05f, 0.24f, 1.00f),
    floatArrayOf(3.40f, 0.12f, 0.75f),
    floatArrayOf(3.60f, 0.16f, 0.90f)
)



private fun formatVoiceClock(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/**
 * Expandable voice dictation pill ported from React Bits `<VoicePill />`.
 *
 * At rest, shows a compact mic icon. When listening, expands leftward into a capsule with a
 * scrolling level waveform, elapsed timer, rounded-square stop mark, and slide-left-to-cancel.
 */
@Composable
fun VoicePill(
    listening: Boolean,
    onStart: () -> Unit,
    onStop: (reason: VoicePillStopReason, durationMs: Long) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Tokito.colors.accent,
    iconColor: Color = Tokito.colors.textMid,
    background: Color = Tokito.colors.fill,
    size: Dp = 36.dp,
    shape: VoicePillShape = VoicePillShape.Pill,
    reach: Dp = 8.dp,
    showTime: Boolean = true,
    waveform: Boolean = true,
    slideToCancel: Boolean = true,
    cancelDistance: Dp = 64.dp,
    attackMs: Int = 40,
    releaseMs: Int = 240,
    sensitivity: Float = 1f,
    floor: Float = 0.1f,
    openDurationMs: Int = 200,
    pressScaleFactor: Float = 0.95f,
    mode: VoicePillMode = VoicePillMode.Auto,
    holdAfterMs: Long = 300L,
    levelProvider: (() -> Float)? = null,
    disabled: Boolean = false
) {
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    val density = LocalDensity.current

    var pressed by remember { mutableStateOf(false) }
    var slideOffsetPx by remember { mutableFloatStateOf(0f) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var startedAtMs by remember { mutableLongStateOf(0L) }

    val waveHistory = remember { mutableStateListOf<Float>() }
    var waveTick by remember { mutableIntStateOf(0) }
    var waveAcc by remember { mutableFloatStateOf(0f) }
    var env by remember { mutableFloatStateOf(0f) }

    val listeningLatest by rememberUpdatedState(listening)
    val onStartLatest by rememberUpdatedState(onStart)
    val onStopLatest by rememberUpdatedState(onStop)
    val levelProviderLatest by rememberUpdatedState(levelProvider)

    val cancelDistPx = with(density) { cancelDistance.toPx() }.coerceAtLeast(1f)
    val cancelProgress = if (slideToCancel) ((-slideOffsetPx) / cancelDistPx).coerceIn(0f, 1f) else 0f

    val radius = if (shape == VoicePillShape.Rounded) size * 0.29f else size / 2f
    val pillShape = RoundedCornerShape(radius)
    val timeSizeSp = maxOf(10f, size.value * 0.36f).sp
    val clockW = if (showTime) (maxOf(10f, size.value * 0.36f) * 2.5f + 4f).dp else 0.dp
    val waveW = if (waveform) size * 1.9f else 0.dp
    val extraW = if (listening) reach + clockW + waveW else 0.dp

    val animatedWidth by animateDpAsState(
        targetValue = size + extraW,
        animationSpec = tween(if (reduce) 1 else openDurationMs),
        label = "vpWidth"
    )
    val btnScale by animateFloatAsState(
        targetValue = if (pressed && !reduce) pressScaleFactor else 1f,
        animationSpec = tween(if (reduce) 1 else 160),
        label = "vpPress"
    )
    val micAlpha by animateFloatAsState(
        targetValue = if (listening) 0f else 1f,
        animationSpec = tween(if (reduce) 1 else 200),
        label = "vpMic"
    )
    val stopScale by animateFloatAsState(
        targetValue = if (listening) 1f else 0.6f,
        animationSpec = tween(if (reduce) 1 else 200),
        label = "vpStopScale"
    )

    // Frame loop while listening: updates elapsed clock, envelope smoothing, and waveform history
    LaunchedEffect(listening) {
        if (!listening) {
            waveHistory.clear()
            waveTick = 0
            waveAcc = 0f
            env = 0f
            elapsedMs = 0L
            slideOffsetPx = 0f
            return@LaunchedEffect
        }
        val t0 = System.currentTimeMillis()
        startedAtMs = t0
        var last = t0
        while (listeningLatest) {
            delay(16L)
            val now = System.currentTimeMillis()
            val dt = ((now - last) / 1000f).coerceIn(0.001f, 0.05f)
            last = now
            elapsedMs = now - t0

            val raw = levelProviderLatest?.invoke() ?: 0f
            val target = (raw * sensitivity).coerceIn(0f, 1f)
            val tau = (if (target > env) attackMs else releaseMs).coerceAtLeast(1) / 1000f
            env += (target - env) * (1f - exp(-dt / tau))

            waveAcc = maxOf(waveAcc, env)
            waveTick = (waveTick + 1) % 4
            if (waveTick == 0) {
                waveHistory.add(waveAcc)
                waveAcc = 0f
                if (waveHistory.size > 80) waveHistory.removeAt(0)
            }
        }
    }

    LaunchedEffect(disabled) {
        if (disabled && listeningLatest) {
            onStopLatest(VoicePillStopReason.Disabled, (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L))
        }
    }

    val scope = rememberCoroutineScope()
    val contentAlpha = if (listening) (1f - cancelProgress).coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier
            .width(animatedWidth)
            .height(size)
            .alpha(if (disabled) 0.55f else 1f)
            .graphicsLayer {
                scaleX = btnScale
                scaleY = btnScale
            }
            .clip(pillShape)
            .background(background)
            .semantics {
                role = Role.Button
                contentDescription = if (listening) "Stop dictation" else "Dictate"
                stateDescription = if (listening) "Listening" else "Idle"
            }
            .pointerInput(disabled, listening, mode, slideToCancel) {
                if (disabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        val downAt = System.currentTimeMillis()
                        val wasListening = listeningLatest
                        if (!wasListening) {
                            haptics.press()
                            onStartLatest()
                        }
                        val released = tryAwaitRelease()
                        pressed = false
                        if (!released) return@detectTapGestures
                        val held = System.currentTimeMillis() - downAt
                        val isHold = mode == VoicePillMode.Hold || (mode == VoicePillMode.Auto && held >= holdAfterMs)
                        if (!wasListening) {
                            if (isHold && listeningLatest) {
                                haptics.tick()
                                onStopLatest(VoicePillStopReason.Release, (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L))
                            }
                        } else if (listeningLatest) {
                            haptics.tick()
                            val reason = if (held < holdAfterMs) VoicePillStopReason.Tap else VoicePillStopReason.Release
                            onStopLatest(reason, (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L))
                        }
                    }
                )
            }
            .pointerInput(disabled, listening, slideToCancel) {
                if (disabled || !slideToCancel) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { slideOffsetPx = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!listeningLatest) return@detectHorizontalDragGestures
                        change.consume()
                        val next = (slideOffsetPx + dragAmount).coerceIn(-(cancelDistPx + with(density) { 24.dp.toPx() }), 0f)
                        slideOffsetPx = next
                        if ((-next) >= cancelDistPx) {
                            slideOffsetPx = 0f
                            haptics.reject()
                            onStopLatest(VoicePillStopReason.Cancel, (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L))
                        }
                    },
                    onDragEnd = { slideOffsetPx = 0f },
                    onDragCancel = { slideOffsetPx = 0f }
                )
            },
        contentAlignment = Alignment.CenterEnd
    ) {
        if (listening && slideToCancel && cancelProgress > 0.02f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .graphicsLayer { alpha = cancelProgress },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = AppleSymbols.ChevronLeft,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = timeSizeSp, fontWeight = FontWeight.Medium),
                    color = accentColor,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = slideOffsetPx },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            if (listening && waveform && waveW > 0.dp) {
                Canvas(
                    modifier = Modifier
                        .width(waveW)
                        .height(size * 0.64f)
                        .padding(start = 6.dp)
                        .graphicsLayer { alpha = contentAlpha }
                ) {
                    val bw = 2.dp.toPx()
                    val step = 3.dp.toPx()
                    val shift = (waveTick / 4f) * step
                    val count = waveHistory.size
                    for (i in 0 until count) {
                        val v = waveHistory[count - 1 - i]
                        val x = this.size.width - (i + 1) * step - shift
                        if (x + bw < 0f) break
                        val h = maxOf(bw, (floor + (1f - floor) * v) * this.size.height)
                        val t = ((x + bw / 2f) / (this.size.width * 0.55f)).coerceIn(0f, 1f)
                        val fade = t * t * (3f - 2f * t)
                        drawRoundRect(
                            color = accentColor.copy(alpha = (0.35f + 0.65f * v) * fade),
                            topLeft = Offset(x, (this.size.height - h) / 2f),
                            size = Size(bw, h),
                            cornerRadius = CornerRadius(bw / 2f, bw / 2f)
                        )
                    }
                }
            }
            if (listening && showTime) {
                Box(
                    modifier = Modifier
                        .width(clockW)
                        .graphicsLayer { alpha = contentAlpha },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatVoiceClock(elapsedMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = timeSizeSp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = accentColor,
                        maxLines = 1
                    )
                }
            }
            // Mic / Stop glyph
            Box(
                modifier = Modifier.size(size),
                contentAlignment = Alignment.Center
            ) {
                if (micAlpha > 0.01f) {
                    Icon(
                        imageVector = AppleSymbols.Mic,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier
                            .size(size * 0.54f)
                            .graphicsLayer {
                                alpha = micAlpha
                                val s = 0.7f + 0.3f * micAlpha
                                scaleX = s
                                scaleY = s
                            }
                    )
                }
                if (listening) {
                    val stopSize = size * 0.32f
                    Box(
                        modifier = Modifier
                            .size(stopSize)
                            .graphicsLayer {
                                alpha = 1f - micAlpha
                                scaleX = stopScale
                                scaleY = stopScale
                            }
                            .clip(RoundedCornerShape(percent = 22))
                            .background(accentColor)
                    )
                }
            }
        }
    }
}

// =============================================================================
// AnimatedList (ported from React Bits <AnimatedList />)
// =============================================================================

enum class AnimatedListAnimation { Pop, Slide, Fade, None }

data class AnimatedListItem(
    val id: Any,
    val title: String,
    val description: String? = null,
    val meta: String? = null,
    val icon: ImageVector? = null,
    val iconTint: Color? = null
)

/**
 * Staggered animated list ported from React Bits `<AnimatedList />`.
 *
 * Renders a frosted panel of rows that enter with a staggered pop, slide, or fade spring,
 * with a crisp selection ring on the active row.
 */
@Composable
fun AnimatedList(
    items: List<AnimatedListItem>,
    modifier: Modifier = Modifier,
    onItemSelect: (AnimatedListItem, Int) -> Unit = { _, _ -> },
    initialSelectedIndex: Int = -1,
    animation: AnimatedListAnimation = AnimatedListAnimation.Pop,
    staggerMs: Long = 50L,
    frame: Boolean = true,
    accentColor: Color = Tokito.colors.accent,
    radius: Dp = 14.dp,
    gap: Dp = 8.dp
) {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    val haptics = rememberHaptics()
    var selected by remember(items.size) { mutableIntStateOf(initialSelectedIndex) }

    val frameRadius = radius + 12.dp
    val frameShape = RoundedCornerShape(frameRadius)
    val itemShape = RoundedCornerShape(radius)
    val leadShape = RoundedCornerShape((radius - 4.dp).coerceAtLeast(8.dp))

    val containerModifier = if (frame) {
        modifier
            .fillMaxWidth()
            .clip(frameShape)
            .background(colors.cardTranslucent)
            .border(0.75.dp, colors.cardBorder, frameShape)
            .padding(10.dp)
    } else {
        modifier.fillMaxWidth()
    }

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selected
            val enterAnim = remember(item.id) { Animatable(if (reduce || animation == AnimatedListAnimation.None) 1f else 0f) }

            LaunchedEffect(item.id, animation, reduce) {
                if (reduce || animation == AnimatedListAnimation.None) {
                    enterAnim.snapTo(1f)
                } else {
                    if (index > 0 && staggerMs > 0L) delay(index * staggerMs)
                    enterAnim.animateTo(
                        1f,
                        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                    )
                }
            }

            val p = enterAnim.value
            val (transY, scale) = when (animation) {
                AnimatedListAnimation.Pop -> ((1f - p) * 12f) to (0.85f + 0.15f * p)
                AnimatedListAnimation.Slide -> ((1f - p) * 28f) to (0.98f + 0.02f * p)
                AnimatedListAnimation.Fade -> ((1f - p) * 4f) to 1f
                AnimatedListAnimation.None -> 0f to 1f
            }

            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (pressed && !reduce) 0.98f else 1f,
                animationSpec = tween(140),
                label = "alPress"
            )
            val ringAlpha by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = tween(180),
                label = "alRing"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = transY
                        scaleX = scale * pressScale
                        scaleY = scale * pressScale
                        alpha = p.coerceIn(0f, 1f)
                    }
                    .clip(itemShape)
                    .background(if (isSelected) accentColor.copy(alpha = 0.10f) else colors.surfaceRaised)
                    .border(
                        width = if (isSelected) 1.25.dp else 0.5.dp,
                        color = if (isSelected) accentColor.copy(alpha = 0.65f * ringAlpha) else colors.cardBorder,
                        shape = itemShape
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button
                    ) {
                        haptics.tick()
                        selected = index
                        onItemSelect(item, index)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.icon != null) {
                    val tint = item.iconTint ?: accentColor
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(leadShape)
                            .background(tint.copy(alpha = if (colors.isDark) 0.16f else 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textHigh,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.description.isNullOrBlank()) {
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMid,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!item.meta.isNullOrBlank()) {
                    Text(
                        text = item.meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMid,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// =============================================================================
// PaperConfetti (ported from React Bits <PaperConfetti />)
// =============================================================================

enum class ConfettiShape { Rect, Square, Circle, Strip }

private class ConfettiPiece(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var pitch: Float,
    var yaw: Float,
    var roll: Float,
    var spinX: Float,
    var spinY: Float,
    var spinZ: Float,
    val w: Float,
    val h: Float,
    val frontColor: Color,
    val backColor: Color,
    val shape: ConfettiShape,
    val metal: Boolean,
    val drag: Float,
    var age: Float = 0f,
    val life: Float
)

/**
 * 3D-tumbling paper & metallic confetti cannons ported from React Bits `<PaperConfetti />`.
 *
 * Fires dual angled cannons from the bottom corners with aerodynamic drag, flutter torque,
 * shaded back faces, and specular metallic sheen, then notifies [onFinished] once cleared.
 */
@Composable
fun PaperConfetti(
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(
        Tokito.colors.accentFill,
        Tokito.colors.accent,
        Color.White,
        Tokito.colors.accentDeep,
        Tokito.colors.info
    ),
    shapes: List<ConfettiShape> = ConfettiShape.entries,
    count: Int = 160,
    sizeScale: Float = 1f,
    power: Float = 1f,
    spreadDeg: Float = 38f,
    gravity: Float = 1f,
    flutter: Float = 1f,
    onFinished: () -> Unit = {}
) {
    val reduce = rememberReducedMotion()
    val density = LocalDensity.current
    val onFinishedLatest by rememberUpdatedState(onFinished)

    if (reduce) {
        LaunchedEffect(Unit) { onFinishedLatest() }
        return
    }

    var viewSize by remember { mutableStateOf(Size.Zero) }
    val pieces = remember { mutableListOf<ConfettiPiece>() }
    var frameTick by remember { mutableIntStateOf(0) }
    var spawned by remember { mutableStateOf(false) }

    LaunchedEffect(viewSize, spawned) {
        if (viewSize.width <= 1f || viewSize.height <= 1f || spawned) return@LaunchedEffect
        spawned = true

        val width = viewSize.width
        val height = viewSize.height
        val palette = colors.ifEmpty { listOf(Color.White) }
        val shapeList = shapes.ifEmpty { listOf(ConfettiShape.Rect) }
        val basePx = with(density) { (11f * sizeScale.coerceAtLeast(0.2f)).dp.toPx() }
        val strength = power.coerceAtLeast(0.1f) * minOf(2600f, 900f + height * 1.35f) * with(density) { 1.dp.toPx() }

        fun spawnCannon(originX: Float, originY: Float, angleDeg: Float, n: Int) {
            val a0 = angleDeg * PI.toFloat() / 180f
            val cone = spreadDeg * PI.toFloat() / 180f
            repeat(n) {
                val dir = a0 + (Random.nextFloat() - 0.5f) * cone
                val spd = strength * (0.45f + Random.nextFloat() * 0.75f)
                val lift = (Random.nextFloat() - 0.5f) * 0.9f
                val shape = shapeList[Random.nextInt(shapeList.size)]
                val scale = basePx * (0.75f + Random.nextFloat() * 0.5f)
                val (pw, ph) = when (shape) {
                    ConfettiShape.Strip -> scale * 3.2f to scale * 0.38f
                    ConfettiShape.Square, ConfettiShape.Circle -> scale * 0.95f to scale * 0.95f
                    ConfettiShape.Rect -> scale * 1.35f to scale * 0.70f
                }
                val c = palette[Random.nextInt(palette.size)]
                val metal = Random.nextFloat() < 0.28f
                val shade = if (metal) 0.86f else 0.93f
                val back = Color(c.red * shade, c.green * shade, c.blue * shade, c.alpha)

                pieces += ConfettiPiece(
                    x = originX + (Random.nextFloat() - 0.5f) * 12f,
                    y = originY + (Random.nextFloat() - 0.5f) * 12f,
                    z = (Random.nextFloat() - 0.5f) * 120f,
                    vx = cos(dir) * spd,
                    vy = sin(dir) * spd,
                    vz = lift * spd * 0.35f,
                    pitch = Random.nextFloat() * 2f * PI.toFloat(),
                    yaw = Random.nextFloat() * 2f * PI.toFloat(),
                    roll = Random.nextFloat() * 360f,
                    spinX = (Random.nextFloat() - 0.5f) * 14f,
                    spinY = (Random.nextFloat() - 0.5f) * 14f,
                    spinZ = (Random.nextFloat() - 0.5f) * 420f,
                    w = pw,
                    h = ph,
                    frontColor = c,
                    backColor = back,
                    shape = shape,
                    metal = metal,
                    drag = 0.85f + Random.nextFloat() * 0.3f,
                    life = 3.2f + Random.nextFloat() * 1.4f
                )
            }
        }

        val half = (count * 0.5f).roundToInt().coerceAtLeast(1)
        spawnCannon(-10f, height + 10f, -62f, half)
        spawnCannon(width + 10f, height + 10f, -118f, half)

        val gPx = 980f * gravity.coerceAtLeast(0f) * with(density) { 1.dp.toPx() }
        val focal = height / 2f / tan(35f * PI.toFloat() / 360f)
        var lastNs = 0L

        while (pieces.isNotEmpty()) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1f / 60f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = ns

                val it = pieces.iterator()
                while (it.hasNext()) {
                    val p = it.next()
                    p.age += dt
                    val rt = ((p.age - 0.18f) / 0.7f).coerceIn(0f, 1f)
                    val carry = rt * rt * (3f - 2f * rt)
                    val d = p.drag * (0.012f + 0.988f * carry)
                    val flutterK = flutter.coerceAtLeast(0f)

                    // Aerodynamic drag & gravity
                    p.vx -= p.vx * (0.35f + 0.85f * d) * dt
                    p.vy += (gPx * (0.12f + 0.88f * carry) - p.vy * (0.25f + 0.75f * d)) * dt
                    p.vz -= p.vz * 0.5f * dt

                    p.x += (p.vx + sin(p.age * 7f + p.yaw) * 28f * flutterK) * dt
                    p.y += p.vy * dt
                    p.z = (p.z + p.vz * dt).coerceAtMost(focal * 0.55f)

                    val damp = kotlin.math.exp(-dt * 0.85f)
                    p.spinX *= damp
                    p.spinY *= damp
                    p.spinZ *= damp
                    p.pitch += p.spinX * dt
                    p.yaw += p.spinY * dt
                    p.roll += p.spinZ * dt

                    if (p.y > height + 80f || p.age >= p.life) {
                        it.remove()
                    }
                }
                frameTick++
            }
        }
        onFinishedLatest()
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewSize = Size(it.width.toFloat(), it.height.toFloat()) }
    ) {
        val tick = frameTick // subscribe to frame updates
        if (tick < 0 || pieces.isEmpty()) return@Canvas
        val focal = size.height / 2f / tan(35f * PI.toFloat() / 360f)
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f

        for (p in pieces) {
            val fade = ((p.life - p.age) / 0.7f).coerceIn(0f, 1f)
            if (fade <= 0.01f) continue
            val k = focal / (focal - p.z).coerceAtLeast(1f)
            val sx = cx + (p.x - cx) * k
            val sy = cy + (p.y - cy) * k

            val cosP = cos(p.pitch)
            val cosY = cos(p.yaw)
            val facing = cosP * cosY
            val baseColor = if (facing >= 0f) p.frontColor else p.backColor
            val sheen = if (p.metal) (0.75f + 0.25f * abs(facing)) else (0.85f + 0.15f * abs(facing))
            val color = Color(
                red = (baseColor.red * sheen).coerceIn(0f, 1f),
                green = (baseColor.green * sheen).coerceIn(0f, 1f),
                blue = (baseColor.blue * sheen).coerceIn(0f, 1f),
                alpha = fade
            )

            val pw = (p.w * k * abs(cosY).coerceAtLeast(0.18f)).coerceAtLeast(2f)
            val ph = (p.h * k * abs(cosP).coerceAtLeast(0.18f)).coerceAtLeast(2f)

            rotate(degrees = p.roll, pivot = Offset(sx, sy)) {
                when (p.shape) {
                    ConfettiShape.Circle -> drawCircle(
                        color = color,
                        radius = minOf(pw, ph) / 2f,
                        center = Offset(sx, sy)
                    )
                    else -> drawRect(
                        color = color,
                        topLeft = Offset(sx - pw / 2f, sy - ph / 2f),
                        size = Size(pw, ph)
                    )
                }
            }
        }
    }
}
