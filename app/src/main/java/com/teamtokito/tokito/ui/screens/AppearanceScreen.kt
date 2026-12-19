package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.ui.semantics.*

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.JellyRadio
import com.teamtokito.tokito.ui.components.JellyRadioItem
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.SegmentedTabs
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.isGlassSupported
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.FontPreset
import com.teamtokito.tokito.ui.theme.LocalThemeConfig
import com.teamtokito.tokito.ui.theme.LocalThemeController
import com.teamtokito.tokito.ui.theme.ThemeMode
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.metricNumber
import kotlin.math.roundToInt

/**
 * Appearance & Liquid Glass Studio (inspired by Echo-Music's AppearanceSettings + GlassEffectSettings).
 * Changes apply immediately across the entire app via [LocalThemeController].
 */
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val colors = Tokito.colors
    val config = LocalThemeConfig.current
    val controller = LocalThemeController.current
    val haptics = rememberHaptics()
    val glassSupported = isGlassSupported()
    var showGlassTuning by remember { mutableStateOf(false) }

    LargeTitleScaffold(
        title = T.s(R.string.ap_title),
        subtitle = { LargeTitleSubtitle(T.s(R.string.ap_sub)) },
        onBack = onBack,
        actions = {
            LinkButton(
                text = T.s(R.string.c_reset),
                onClick = {
                    controller?.resetDefaults()
                    haptics.confirm()
                }
            )
        }
    ) {
        // Live interactive preview card (Echo-Music AppearancePreviewCard style)
        item(key = "preview-card") {
            AppearancePreviewCard(
                modifier = Modifier
                    .padding(horizontal = Space.gutter)
                    .padding(top = Space.s, bottom = Space.m)
            )
        }

        // Theme Mode
        insetSection(
            key = "theme",
            header = T.s(R.string.ap_theme)
        ) {
            row("mode") {
                Column(modifier = Modifier.padding(Space.m)) {
                    SegmentedTabs(
                        options = ThemeMode.entries.map { it.label },
                        selectedIndex = config.themeMode.ordinal,
                        onSelect = { idx ->
                            controller?.update { it.copy(themeMode = ThemeMode.entries[idx]) }
                        }
                    )
                }
            }
        }

        // Typography
        insetSection(
            key = "typography",
            header = T.s(R.string.ap_typo)
        ) {
            row("font-family", Inset.iconInset) {
                Column(modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        modifier = Modifier.padding(vertical = Space.xs)
                    ) {
                        Icon(AppleSymbols.TextFormat, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text(T.s(R.string.ap_font), style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
                    }
                    JellyRadio(
                        items = remember { FontPreset.entries.map { JellyRadioItem(it.name, it.label) } },
                        selectedValue = config.fontPreset.name,
                        onSelect = { _, index ->
                            controller?.update { it.copy(fontPreset = FontPreset.entries[index]) }
                        },
                        swell = 0.04f,
                        barge = 2.dp,
                        jelly = 0f,
                        bounce = 0.08f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Navigation & Surface Style
        insetSection(
            key = "navigation",
            header = T.s(R.string.ap_nav)
        ) {
            row("floating-bar", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.ap_pill),
                    subtitle = T.s(R.string.ap_pill_d),
                    icon = AppleSymbols.DockBottom,
                    iconTint = colors.accent,
                    trailing = {
                        SquishSwitch(
                            checked = config.glass.floatingNavBar,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(glass = it.glass.copy(floatingNavBar = on)) }
                            }
                        )
                    }
                )
            }
            if (config.glass.floatingNavBar) {
                row("collapse-scroll", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.ap_collapse),
                        subtitle = T.s(R.string.ap_collapse_d),
                        icon = AppleSymbols.ChevronDown,
                        iconTint = colors.info,
                        trailing = {
                            SquishSwitch(
                                checked = config.glass.collapseNavBarOnScroll,
                                onCheckedChange = { on ->
                                    controller?.update { it.copy(glass = it.glass.copy(collapseNavBarOnScroll = on)) }
                                }
                            )
                        }
                    )
                }
            }
            row("translucent-cards", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.ap_cards),
                    subtitle = T.s(R.string.ap_cards_d),
                    icon = AppleSymbols.Layers,
                    iconTint = colors.success,
                    trailing = {
                        SquishSwitch(
                            checked = config.glass.translucentCards,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(glass = it.glass.copy(translucentCards = on)) }
                            }
                        )
                    }
                )
            }
        }

        // Liquid Glass Engine Controls
        insetSection(
            key = "liquid-glass",
            header = T.s(R.string.ap_glass)
        ) {
            row("glass-master", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.ap_glass_on),
                    subtitle = if (glassSupported) T.s(R.string.ap_glass_d) else T.s(R.string.ap_glass_na),
                    icon = AppleSymbols.Sparkles,
                    iconTint = colors.accent,
                    enabled = glassSupported,
                    trailing = {
                        SquishSwitch(
                            checked = config.glass.globalEnabled && glassSupported,
                            enabled = glassSupported,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(glass = it.glass.copy(globalEnabled = on)) }
                            }
                        )
                    }
                )
            }
            if (glassSupported && config.glass.globalEnabled) {
                row("glass-tune-toggle", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.ap_tune),
                        subtitle = if (showGlassTuning) T.s(R.string.ap_tune_hide) else T.s(R.string.ap_tune_show),
                        icon = AppleSymbols.Sparkles,
                        iconTint = colors.textMid,
                        trailing = {
                            Icon(
                                imageVector = AppleSymbols.ChevronDown,
                                contentDescription = null,
                                tint = colors.textMid,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = if (showGlassTuning) 180f else 0f }
                            )
                        },
                        onClick = { showGlassTuning = !showGlassTuning }
                    )
                }
                if (showGlassTuning) {
                row("glass-blur") {
                    GlassSliderRow(
                        title = T.s(R.string.ap_blur),
                        valueLabel = "${config.glass.blurRadius.roundToInt()} dp",
                        value = config.glass.blurRadius,
                        range = 0f..28f,
                        onValueChange = { v -> controller?.update { it.copy(glass = it.glass.copy(blurRadius = v)) } }
                    )
                }
                row("glass-opacity") {
                    GlassSliderRow(
                        title = T.s(R.string.ap_tint),
                        valueLabel = "${(config.glass.surfaceOpacity * 100).roundToInt()}%",
                        value = config.glass.surfaceOpacity,
                        range = 0.15f..0.85f,
                        onValueChange = { v -> controller?.update { it.copy(glass = it.glass.copy(surfaceOpacity = v)) } }
                    )
                }
                row("glass-vibrancy") {
                    GlassSliderRow(
                        title = T.s(R.string.ap_vibrancy),
                        valueLabel = String.format("%.1fx", 1f + 0.5f * config.glass.vibrancy),
                        value = config.glass.vibrancy,
                        range = 0f..2f,
                        onValueChange = { v -> controller?.update { it.copy(glass = it.glass.copy(vibrancy = v)) } }
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    row("glass-lens") {
                        GlassSliderRow(
                            title = T.s(R.string.ap_lens),
                            valueLabel = "${(config.glass.lensAmount * 100).roundToInt()}%",
                            value = config.glass.lensAmount,
                            range = 0f..1f,
                            onValueChange = { v ->
                                controller?.update { it.copy(glass = it.glass.copy(lensAmount = v, lensHeight = v)) }
                            }
                        )
                    }
                    row("glass-chromatic", Inset.iconInset) {
                        InsetRow(
                            title = T.s(R.string.ap_chroma),
                            subtitle = T.s(R.string.ap_chroma_d),
                            icon = AppleSymbols.Eye,
                            iconTint = colors.info,
                            trailing = {
                                SquishSwitch(
                                    checked = config.glass.chromaticAberration,
                                    onCheckedChange = { on ->
                                        controller?.update { it.copy(glass = it.glass.copy(chromaticAberration = on)) }
                                    }
                                )
                            }
                        )
                    }
                }
                row("glass-surfaces", Inset.iconInset) {
                    InsetRow(
                        title = T.s(R.string.ap_voice),
                        subtitle = T.s(R.string.ap_voice_d),
                        icon = AppleSymbols.Layers,
                        iconTint = colors.accent,
                        trailing = {
                            SquishSwitch(
                                checked = config.glass.overlayEnabled,
                                onCheckedChange = { on ->
                                    controller?.update { it.copy(glass = it.glass.copy(overlayEnabled = on)) }
                                }
                            )
                        }
                    )
                }
                }
            }
        }

        insetSection(key = "reset") {
            row("reset-row", Inset.iconInset) {
                InsetRow(
                    title = T.s(R.string.ap_default),
                    icon = AppleSymbols.ArrowCounterClockwise,
                    iconTint = colors.textMid,
                    onClick = {
                        controller?.resetDefaults()
                        haptics.confirm()
                    }
                )
            }
        }
    }
}

@Composable
private fun GlassSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val colors = Tokito.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Inset.textInset, vertical = Space.m)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), color = colors.textHigh)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge.metricNumber(), color = colors.accentText)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colors.accentFill,
                activeTrackColor = colors.accentFill,
                inactiveTrackColor = colors.fill
            )
        )
    }
}

@Composable
private fun AppearancePreviewCard(modifier: Modifier = Modifier) {
    val colors = Tokito.colors
    val config = LocalThemeConfig.current
    val shape = RoundedCornerShape(Space.featureRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 188.dp)
            .clip(shape)
            .background(colors.background)
            .border(0.5.dp, colors.cardBorder, shape)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val wash = Brush.verticalGradient(
                        0f to colors.ambientPrimary,
                        0.55f to colors.ambientSecondary.copy(alpha = 0.35f),
                        1f to Color.Transparent
                    )
                    val step = 16.dp.toPx()
                    val dotStroke = 1.8.dp.toPx()
                    val dotColor = if (colors.isDark) Color(0xFFF7EFE6) else Color(0xFF0F2E35)
                    val limitW = this.size.width
                    val limitY = this.size.height * 0.72f
                    val xs = buildList {
                        var x = step * 0.5f
                        while (x < limitW) { add(x); x += step }
                    }
                    val rows = buildList {
                        var y = step * 0.5f
                        while (y < limitY) {
                            val fade = (1f - y / limitY).coerceIn(0f, 1f)
                            val a = (if (colors.isDark) 0.06f else 0.07f) * fade
                            if (a > 0.004f) add(a to xs.map { Offset(it, y) })
                            y += step
                        }
                    }
                    onDrawBehind {
                        drawRect(brush = wash)
                        rows.forEach { (alpha, points) ->
                            drawPoints(
                                points = points,
                                pointMode = PointMode.Points,
                                color = dotColor.copy(alpha = alpha),
                                strokeWidth = dotStroke,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 188.dp)
                .padding(Space.l),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TranslucentCard(
                shape = RoundedCornerShape(20.dp),
                padding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(AppleSymbols.Calendar, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = config.accentPreset.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textHigh
                        )
                    }
                    Text(
                        text = if (config.glass.globalEnabled) T.s(R.string.ap_glass_font, config.fontPreset.label) else T.s(R.string.ap_solid_font, config.fontPreset.label),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMid
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = T.s(R.string.ap_preview),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMid
                )
            }

            Spacer(Modifier.height(Space.m))

            // Mini Floating Glass Pill Bar preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (config.glass.globalEnabled) {
                                colors.glassTint.copy(alpha = config.glass.surfaceOpacity.coerceIn(0.25f, 0.85f))
                            } else {
                                colors.glassFallback
                            }
                        )
                        .border(0.5.dp, colors.specular.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.2f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Today", style = MaterialTheme.typography.labelSmall, color = colors.accent, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Ask", style = MaterialTheme.typography.labelSmall, color = colors.textMid)
                    Text("Library", style = MaterialTheme.typography.labelSmall, color = colors.textMid)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.accentFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppleSymbols.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
