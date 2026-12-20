package com.teamtokito.tokito.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import androidx.compose.runtime.getValue

/*
 * Grouped translucent card lists inspired by Echo-Music's Material3SettingsGroup & iOS Settings:
 *  - Outer top/bottom corners: 24dp
 *  - Inner row corners: 6dp with 2.5dp vertical separation for crisp layered depth
 *  - Translucent surface fill (cardTranslucent) with subtle 0.5dp specular border
 */
object Inset {
    /** Outer grouped card corner radius (Echo-Music 24dp standard). */
    val corner = Space.cardRadius
    /** Inner segmented cell corner radius. */
    val innerCorner = 8.dp
    /** Gap between segmented cells in a group. */
    val cellGap = 2.5.dp
    /** Standard row touch target height. */
    val rowMinHeight = 56.dp
    /** Standard rounded-square icon well. */
    val iconWell = 32.dp
    /** Separator start when a row has no icon. */
    val textInset = 16.dp
    /** Separator start past an icon well: 16 + 30 + 12 = 58dp. */
    val iconInset = 58.dp
}

enum class HeaderStyle {
    Caption,
    Prominent
}

private data class CellPosition(val first: Boolean, val last: Boolean) {
    fun shape(): Shape = RoundedCornerShape(
        topStart = if (first) Inset.corner else Inset.innerCorner,
        topEnd = if (first) Inset.corner else Inset.innerCorner,
        bottomStart = if (last) Inset.corner else Inset.innerCorner,
        bottomEnd = if (last) Inset.corner else Inset.innerCorner
    )
}

val LocalInsetCellShape = staticCompositionLocalOf<Shape> { RoundedCornerShape(Inset.corner) }

class InsetSectionScope internal constructor() {
    internal class Cell(val key: Any, val separatorInset: Dp, val content: @Composable () -> Unit)
    internal val cells = mutableListOf<Cell>()

    fun row(key: Any, separatorInset: Dp = Inset.textInset, content: @Composable () -> Unit) {
        cells += Cell(key, separatorInset, content)
    }

    fun <T> rows(
        items: List<T>,
        key: (T) -> Any,
        separatorInset: Dp = Inset.textInset,
        content: @Composable (T) -> Unit
    ) {
        items.forEach { item -> row(key(item), separatorInset) { content(item) } }
    }
}

fun LazyListScope.insetSection(
    key: String,
    header: String? = null,
    headerStyle: HeaderStyle = HeaderStyle.Caption,
    headerAction: Pair<String, () -> Unit>? = null,
    footer: String? = null,
    content: InsetSectionScope.() -> Unit
) {
    val scope = InsetSectionScope().apply(content)
    if (header != null) {
        item(key = "$key:header") { SectionHeader(header, headerStyle, headerAction) }
    } else {
        item(key = "$key:gap") { Spacer(Modifier.height(Space.l)) }
    }
    scope.cells.forEachIndexed { index, cell ->
        val position = CellPosition(first = index == 0, last = index == scope.cells.lastIndex)
        item(key = "$key:${cell.key}") {
            InsetCell(position, cell.content)
            if (!position.last) {
                Spacer(Modifier.height(Inset.cellGap))
            }
        }
    }
    if (footer != null) {
        item(key = "$key:footer") { SectionFooter(footer) }
    }
}

@Composable
fun InsetGroup(
    modifier: Modifier = Modifier,
    header: String? = null,
    headerStyle: HeaderStyle = HeaderStyle.Caption,
    footer: String? = null,
    content: InsetSectionScope.() -> Unit
) {
    val scope = InsetSectionScope().apply(content)
    Column(modifier = modifier.fillMaxWidth()) {
        if (header != null) SectionHeader(header, headerStyle, null) else Spacer(Modifier.height(Space.l))
        scope.cells.forEachIndexed { index, cell ->
            val position = CellPosition(index == 0, index == scope.cells.lastIndex)
            InsetCell(position, cell.content)
            if (!position.last) {
                Spacer(Modifier.height(Inset.cellGap))
            }
        }
        if (footer != null) SectionFooter(footer)
    }
}

@Composable
private fun InsetCell(position: CellPosition, content: @Composable () -> Unit) {
    val colors = Tokito.colors
    val shape = position.shape()
    val borderBrush = if (position.first) {
        Brush.verticalGradient(
            0f to colors.specular.copy(alpha = if (colors.isDark) 0.22f else 0.85f),
            0.35f to colors.cardBorder,
            1f to colors.cardBorder
        )
    } else {
        Brush.verticalGradient(0f to colors.cardBorder, 1f to colors.cardBorder)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter)
            .clip(shape)
            .background(colors.cardTranslucent)
            .border(0.75.dp, borderBrush, shape)
    ) {
        CompositionLocalProvider(LocalInsetCellShape provides shape) { content() }
    }
}

@Composable
private fun SectionHeader(text: String, style: HeaderStyle, action: Pair<String, () -> Unit>?) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter)
            .padding(
                start = if (style == HeaderStyle.Caption) 8.dp else 2.dp,
                top = if (action != null) Space.l else if (style == HeaderStyle.Prominent) Space.xxl else Space.xl,
                bottom = if (action != null) Space.xs else Space.s
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (style == HeaderStyle.Prominent) {
            Text(
                text,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textHigh,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
        } else {
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textMid,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
        }
        if (action != null) {
            Spacer(Modifier.width(Space.s))
            LinkButton(text = action.first, onClick = action.second)
        }
    }
}

@Composable
private fun SectionFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Tokito.colors.textMid,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.gutter)
            .padding(start = 8.dp, end = 8.dp, top = Space.s)
    )
}

@Composable
fun InsetRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Tokito.colors.accent,
    value: String? = null,
    valueColor: Color = Tokito.colors.textMid,
    chevron: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    subtitleLines: Int = 2,
    titleLines: Int = 2,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(
        if (pressed && onClick != null) colors.fill else Color.Transparent,
        if (pressed) Motion.snappy() else Motion.standard(),
        label = "rowHighlight"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Inset.rowMinHeight)
            .background(highlight)
            // A row that hosts a switch is read as one item: the title, then the switch and its state.
            .then(if (onClick == null && trailing != null) Modifier.semantics(mergeDescendants = true) {} else Modifier)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                ) else Modifier
            )
            .padding(horizontal = Inset.textInset, vertical = if (subtitle != null) 12.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (destructive && icon == null) Arrangement.Center else Arrangement.Start
    ) {
        when {
            leading != null -> {
                leading()
                Spacer(Modifier.width(Space.m))
            }
            icon != null -> {
                IconWell(icon, iconTint, filled = false)
                Spacer(Modifier.width(Space.m))
            }
        }
        val titleColor = when {
            !enabled -> colors.textLow
            destructive -> colors.danger
            else -> colors.textHigh
        }
        if (destructive && icon == null && value == null && trailing == null) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor, textAlign = TextAlign.Center)
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = titleColor,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMid,
                        maxLines = subtitleLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (value != null) {
                Spacer(Modifier.width(Space.s))
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 156.dp)
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(Space.s))
                trailing()
            }
            if (chevron) {
                Spacer(Modifier.width(Space.xs))
                Icon(
                    AppleSymbols.ChevronRight,
                    contentDescription = null,
                    tint = colors.textLow,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** Tinted glass-style rounded-square icon well. */
@Composable
fun IconWell(
    icon: ImageVector,
    tint: Color,
    size: Dp = Inset.iconWell,
    filled: Boolean = false
) {
    val shape = RoundedCornerShape(size * 0.30f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(if (filled) tint else tint.copy(alpha = if (Tokito.colors.isDark) 0.18f else 0.12f))
            .then(
                if (!filled) Modifier.border(0.5.dp, tint.copy(alpha = 0.25f), shape) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) Color.White else tint,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}
