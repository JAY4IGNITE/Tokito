package com.teamtokito.tokito.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.metricNumber
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Copies [text] to the system clipboard; Android 12 and older get a brief Toast. */
fun copyToClipboard(context: Context, text: String, label: String = "Tokito") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    // Android 13+ shows its own "copied" confirmation; a second one on top would be noise.
    if (android.os.Build.VERSION.SDK_INT < 33) Messages.show("Copied to clipboard")
}

/** 4pt spacing scale. */
object Space {
    val xxs = 2.dp
    val section = 40.dp
    val hero = 48.dp
    val touch = 48.dp
    /** Height of every text field and the primary buttons. */
    val field = 56.dp
    val cardRadius = 24.dp
    val featureRadius = 24.dp
    val fieldRadius = 16.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    /** Side margin of every screen: 16dp standard. */
    val gutter = 16.dp
}

/**
 * Translucent layered card following Echo-Music's card grammar:
 * soft translucent container + 24dp radius + subtle 0.5dp specular hairline + flat 0dp elevation.
 */
@Composable
fun TranslucentCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Space.featureRadius),
    containerColor: Color = Tokito.colors.cardTranslucent,
    borderColor: Color = Tokito.colors.cardBorder,
    padding: PaddingValues = PaddingValues(Space.l),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        if (pressed && onClick != null) Tokito.colors.fill else containerColor,
        Motion.snappy(),
        label = "cardBg"
    )
    val borderBrush = Brush.verticalGradient(
        0f to Tokito.colors.specular.copy(alpha = if (Tokito.colors.isDark) 0.24f else 0.9f),
        0.4f to borderColor,
        1f to borderColor
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScale(interaction, 0.985f) else Modifier)
            .clip(shape)
            .background(bg)
            .border(0.75.dp, borderBrush, shape)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                ) else Modifier
            )
            .padding(padding),
        content = content
    )
}

/**
 * Echo-Music-inspired 2-column pill shortcut tile (like Liked / Downloaded / Cached in Echo Library).
 * Displays an icon, concise label, and optional numeric count badge.
 */
@Composable
fun ShortcutPillTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: String? = null,
    tint: Color = Tokito.colors.accent,
    highlighted: Boolean = false
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val baseFill = if (highlighted) colors.accentWash else colors.cardTranslucent
    val bg by animateColorAsState(if (pressed) colors.fill else baseFill, Motion.snappy(), label = "tileBg")
    val border = if (highlighted) {
        Brush.verticalGradient(0f to colors.accent.copy(alpha = 0.55f), 1f to colors.accent.copy(alpha = 0.35f))
    } else {
        Brush.verticalGradient(
            0f to colors.specular.copy(alpha = if (colors.isDark) 0.22f else 0.85f),
            0.45f to colors.cardBorder,
            1f to colors.cardBorder
        )
    }

    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .pressScale(interaction, 0.97f)
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, border, CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.l, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) colors.accent else tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(Space.s))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textHigh,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = count,
                style = MaterialTheme.typography.labelMedium.metricNumber(),
                color = if (highlighted) colors.accentText else colors.textMid,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** Quiet, architectural empty state without noisy badge halos. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = Tokito.colors
    val padH = if (compact) Space.l else Space.xxxl
    val padV = if (compact) Space.l else Space.xxxl
    val iconSize = if (compact) 26.dp else 34.dp
    val iconGap = if (compact) Space.s else Space.m
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = padH, vertical = padV),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = colors.textLow, modifier = Modifier.size(iconSize))
        Spacer(Modifier.height(iconGap))
        Text(
            title,
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            color = colors.textHigh,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Space.xs))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textMid, textAlign = TextAlign.Center)
    }
}

// ---------------------------------------------------------------- Buttons

@Composable
private fun CapsuleButton(
    text: String,
    onClick: () -> Unit,
    container: Color,
    contentColor: Color,
    modifier: Modifier,
    enabled: Boolean,
    icon: ImageVector?,
    fill: Boolean,
    borderColor: Color? = null,
    shape: Shape = RoundedCornerShape(16.dp)
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = when {
        !enabled -> 0.4f
        pressed -> 0.78f
        else -> 1f
    }
    Row(
        modifier = modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = 56.dp)
            .pressScale(interaction, pressed = 0.97f)
            .clip(shape)
            .background(container.copy(alpha = container.alpha * alpha))
            .then(if (borderColor != null) Modifier.border(0.5.dp, borderColor, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.l, vertical = Space.s),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor.copy(alpha = alpha), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.s))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor.copy(alpha = alpha),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    fill: Boolean = true
) = CapsuleButton(text, onClick, Tokito.colors.accentFill, Tokito.colors.onAccent, modifier, enabled, icon, fill)

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    fill: Boolean = false
) = CapsuleButton(
    text, onClick,
    Tokito.colors.accentTint,
    Tokito.colors.accentText,
    modifier, enabled, icon, fill,
    borderColor = Tokito.colors.accent.copy(alpha = if (Tokito.colors.isDark) 0.28f else 0.20f)
)

@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    fill: Boolean = false
) = CapsuleButton(
    text, onClick,
    Tokito.colors.danger.copy(alpha = if (Tokito.colors.isDark) 0.18f else 0.12f),
    Tokito.colors.danger,
    modifier, enabled, icon, fill
)

@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Tokito.colors.accentText,
    style: TextStyle = MaterialTheme.typography.bodyLarge
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = Space.touch)
            .pressScale(interaction, pressed = 0.95f)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.xs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = style,
            color = if (!enabled) Tokito.colors.textLow else color.copy(alpha = if (pressed) 0.5f else 1f),
            maxLines = 1
        )
    }
}

@Composable
fun UrgentBadge(
    text: String = "Urgent",
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.danger.copy(alpha = if (colors.isDark) 0.22f else 0.12f))
            .border(0.5.dp, colors.danger.copy(alpha = 0.3f), CircleShape)
            .padding(horizontal = Space.s, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.danger,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Circular glass-styled action button for top bars (Echo-Music Home/Library top bar style).
 */
@Composable
fun BarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Tokito.colors.textHigh,
    highlighted: Boolean = false
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(Space.touch)
            .pressScale(interaction, 0.92f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (pressed) colors.fill else colors.cardTranslucent)
                .border(
                    width = if (highlighted) 1.dp else 0.5.dp,
                    color = if (highlighted) colors.accent.copy(alpha = 0.65f) else colors.cardBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint.copy(alpha = if (pressed) 0.6f else 1f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun Avatar(
    initial: String?,
    size: Dp = 32.dp,
    fallback: ImageVector? = null,
    photoUrl: String? = null
) {
    val colors = Tokito.colors
    val photo = rememberAvatarPhoto(photoUrl)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.accentWash)
            .border(0.5.dp, colors.accent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!initial.isNullOrBlank()) {
            Text(
                initial.take(1).uppercase(),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize * (size.value / 32f)),
                color = colors.accent
            )
        } else if (fallback != null) {
            Icon(fallback, contentDescription = null, tint = colors.accent, modifier = Modifier.size(size * 0.56f))
        }
        photo?.let {
            androidx.compose.foundation.Image(
                bitmap = it,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Downloads the profile picture once (in-memory cache for the process) and returns null until it is ready. */
@Composable
private fun rememberAvatarPhoto(url: String?): androidx.compose.ui.graphics.ImageBitmap? {
    if (url.isNullOrBlank()) return null
    val bitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(AvatarPhotoCache[url], url) {
        if (value != null) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                java.net.URL(url).openStream().use { android.graphics.BitmapFactory.decodeStream(it) }
                    ?.asImageBitmap()
            }.getOrNull()
        }?.also { AvatarPhotoCache[url] = it }
    }
    return bitmap
}

private val AvatarPhotoCache = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

@Composable
fun StatusPill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = if (Tokito.colors.isDark) 0.2f else 0.12f))
            .border(0.5.dp, tint.copy(alpha = 0.28f), CircleShape)
            .padding(horizontal = Space.s, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun ChipButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = Tokito.colors.accent
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) colors.fill else colors.cardTranslucent, Motion.snappy(), label = "chip")
    Row(
        modifier = modifier
            .heightIn(min = Space.touch)
            .pressScale(interaction, pressed = 0.98f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.5.dp, colors.cardBorder, CircleShape)
            .padding(horizontal = Space.l, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.s))
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textHigh, maxLines = 1)
    }
}

@Composable
fun SegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val trackHeight = 44.dp
    val thumbInset = 4.dp
    val thumbShape = RoundedCornerShape(concentricRadius(trackHeight / 2, thumbInset))
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val count = options.size.coerceAtLeast(1)
    val segmentPx = widthPx.toFloat() / count
    val thumbX = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var measured by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val select by rememberUpdatedState(onSelect)
    val selectedNow by rememberUpdatedState(selectedIndex)

    LaunchedEffect(selectedIndex, segmentPx) {
        if (segmentPx <= 0f || dragging) return@LaunchedEffect
        val target = segmentPx * selectedIndex
        if (!measured) {
            thumbX.snapTo(target)
            measured = true
        } else {
            thumbX.animateTo(target, Motion.standard())
        }
    }

    val hovered = if (segmentPx > 0f) ((thumbX.value + segmentPx / 2f) / segmentPx).toInt().coerceIn(0, count - 1) else selectedIndex
    val activeIndex = if (dragging) hovered else selectedIndex

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight)
            .clip(CircleShape)
            .background(colors.cardTranslucent)
            .border(0.5.dp, colors.cardBorder, CircleShape)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(count) {
                val tracker = VelocityTracker()
                var raw = 0f
                var lastHover = -1
                fun seg() = size.width.toFloat() / count
                detectHorizontalDragGestures(
                    onDragStart = { down ->
                        dragging = down.x >= thumbX.value && down.x <= thumbX.value + seg()
                        if (dragging) {
                            tracker.resetTracking()
                            raw = thumbX.value
                            lastHover = ((raw + seg() / 2f) / seg()).toInt()
                            scope.launch { thumbX.stop() }
                        }
                    },
                    onHorizontalDrag = { change, delta ->
                        if (dragging) {
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val maxX = seg() * (count - 1)
                            raw += delta
                            val visual = when {
                                raw < 0f -> -rubberBand(-raw, seg())
                                raw > maxX -> maxX + rubberBand(raw - maxX, seg())
                                else -> raw
                            }
                            scope.launch { thumbX.snapTo(visual) }
                            val hover = ((visual + seg() / 2f) / seg()).toInt().coerceIn(0, count - 1)
                            if (hover != lastHover) {
                                lastHover = hover
                                haptics.tick()
                            }
                        }
                    },
                    onDragEnd = {
                        if (dragging) {
                            val v = tracker.calculateVelocity().x
                            val projected = thumbX.value + projectMomentum(v, decelerationRate = 0.99f)
                            val target = ((projected + seg() / 2f) / seg()).toInt().coerceIn(0, count - 1)
                            scope.launch { thumbX.animateTo(seg() * target, Motion.momentum(), initialVelocity = v) }
                            dragging = false
                            if (target != selectedNow) select(target)
                        }
                    },
                    onDragCancel = {
                        if (dragging) {
                            dragging = false
                            scope.launch { thumbX.animateTo(seg() * selectedNow, Motion.standard()) }
                        }
                    }
                )
            }
    ) {
        if (widthPx > 0) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbX.value.roundToInt(), 0) }
                    .width(with(density) { segmentPx.toDp() })
                    .fillMaxHeight()
                    .padding(thumbInset)
                    .clip(thumbShape)
                    .background(colors.accentWash)
                    .border(0.5.dp, colors.accent.copy(alpha = 0.35f), thumbShape)
            )
        }
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, option ->
                val selected = index == activeIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (index != selectedIndex) {
                                haptics.tick()
                                onSelect(index)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        option,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.accentText else colors.textMid,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TokitoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    leadingIcon: ImageVector? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    containerColor: Color = Tokito.colors.cardTranslucent,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = Tokito.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMid,
                modifier = Modifier.padding(start = Space.xs, bottom = Space.s)
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textHigh),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(onAny = { onImeAction() }),
            visualTransformation = visualTransformation,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                val shape = RoundedCornerShape(Space.fieldRadius)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // One height for every single-line field, with or without a trailing button.
                        .then(if (singleLine) Modifier.height(Space.field) else Modifier.heightIn(min = Space.field))
                        .clip(shape)
                        .background(containerColor)
                        .border(0.5.dp, colors.cardBorder, shape)
                        .padding(
                            start = Space.l,
                            end = if (trailing != null) Space.xs else Space.l,
                            top = if (singleLine) 0.dp else Space.l,
                            bottom = if (singleLine) 0.dp else Space.l
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (leadingIcon != null) {
                        Icon(leadingIcon, contentDescription = null, tint = colors.textMid, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(Space.m))
                    }
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.textLow)
                        }
                        inner()
                    }
                    trailing?.invoke()
                }
            }
        )
    }
}

/** Echo-Music-style 28dp pill search bar with subtle glass border and clear action. */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailingExtra: (@Composable () -> Unit)? = null
) {
    val colors = Tokito.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textHigh),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Space.touch)
                    .clip(RoundedCornerShape(28.dp))
                    .background(colors.cardTranslucent)
                    .border(0.5.dp, colors.cardBorder, RoundedCornerShape(28.dp))
                    .padding(start = Space.l, end = Space.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppleSymbols.Search, contentDescription = null, tint = colors.textMid, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.textMid)
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    BarIconButton(
                        icon = AppleSymbols.ClearCircle,
                        contentDescription = "Clear search",
                        onClick = { onValueChange("") },
                        tint = colors.textMid
                    )
                } else {
                    trailingExtra?.invoke()
                }
            }
        }
    )
}
