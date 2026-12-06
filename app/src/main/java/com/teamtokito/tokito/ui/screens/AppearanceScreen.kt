package com.teamtokito.tokito.ui.screens

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LensBlur
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.Inset
import com.teamtokito.tokito.ui.components.InsetRow
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.SegmentedTabs
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.StatusPill
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.insetSection
import com.teamtokito.tokito.ui.components.isGlassSupported
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.AccentPreset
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

    LargeTitleScaffold(
        title = "Appearance",
        subtitle = { LargeTitleSubtitle("Liquid Glass, colors, and typography") },
        onBack = onBack,
        actions = {
            LinkButton(
                text = "Reset",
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

        // Theme Mode & OLED
        insetSection(
            key = "theme",
            header = "Theme",
            footer = "Pure Black uses true #000000 OLED backgrounds when dark mode is active."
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
            row("pure-black", Inset.iconInset) {
                InsetRow(
                    title = "Pure Black (OLED)",
                    subtitle = "True black background in dark theme",
                    icon = Icons.Rounded.Contrast,
                    iconTint = colors.accent,
                    trailing = {
                        Switch(
                            checked = config.pureBlack,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(pureBlack = on) }
                                haptics.tick()
                            }
                        )
                    }
                )
            }
        }

        // Accent Palette Presets
        insetSection(
            key = "accent",
            header = "Accent Palette",
            footer = "Ruby Crimson is the default palette. System Dynamic adapts to your wallpaper on Android 12+."
        ) {
            row("swatches") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Space.m, vertical = Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.m)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        if (preset == AccentPreset.DYNAMIC_SYSTEM && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                            return@forEach
                        }
                        val selected = config.accentPreset == preset
                        val interaction = remember { MutableInteractionSource() }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .pressScale(interaction, 0.94f)
                                .clickable(interactionSource = interaction, indication = null) {
                                    controller?.update { it.copy(accentPreset = preset) }
                                    haptics.tick()
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(preset.swatch)
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, colors.textHigh, CircleShape)
                                        else Modifier.border(0.5.dp, colors.cardBorder, CircleShape)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = if (preset == AccentPreset.TOKITO_GOLD || preset == AccentPreset.EMERALD_PINE) Color.Black else Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = preset.label.split(" ").last(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) colors.textHigh else colors.textMid,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        // Typography
        insetSection(
            key = "typography",
            header = "Typography",
            footer = "Choose the display typeface across headers, cards, and metrics."
        ) {
            row("font-family", Inset.iconInset) {
                Column(modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        modifier = Modifier.padding(vertical = Space.xs)
                    ) {
                        Icon(Icons.Rounded.FontDownload, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text("Font family", style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Space.s)
                    ) {
                        FontPreset.entries.forEach { preset ->
                            ChoiceCapsule(
                                label = preset.label,
                                selected = config.fontPreset == preset
                            ) {
                                controller?.update { it.copy(fontPreset = preset) }
                                haptics.tick()
                            }
                        }
                    }
                }
            }
        }

        // Navigation & Surface Style
        insetSection(
            key = "navigation",
            header = "Navigation & Surfaces",
            footer = "The Floating Pill Bar adopts Echo-Music's iOS 26 centered dock and morphs smoothly into a compact orb while scrolling."
        ) {
            row("floating-bar", Inset.iconInset) {
                InsetRow(
                    title = "Floating Pill Tab Bar",
                    subtitle = "Centered glass dock with Voice Orb",
                    icon = Icons.Rounded.Dock,
                    iconTint = colors.accent,
                    trailing = {
                        Switch(
                            checked = config.glass.floatingNavBar,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(glass = it.glass.copy(floatingNavBar = on)) }
                                haptics.tick()
                            }
                        )
                    }
                )
            }
            if (config.glass.floatingNavBar) {
                row("collapse-scroll", Inset.iconInset) {
                    InsetRow(
                        title = "Collapse on Scroll",
                        subtitle = "Shrinks tab pill while scrolling down",
                        icon = Icons.Rounded.UnfoldLess,
                        iconTint = colors.info,
                        trailing = {
                            Switch(
                                checked = config.glass.collapseNavBarOnScroll,
                                onCheckedChange = { on ->
                                    controller?.update { it.copy(glass = it.glass.copy(collapseNavBarOnScroll = on)) }
                                    haptics.tick()
                                }
                            )
                        }
                    )
                }
            }
            row("translucent-cards", Inset.iconInset) {
                InsetRow(
                    title = "Translucent Cards",
                    subtitle = "Soft layered surfaces with hairline borders",
                    icon = Icons.Rounded.ViewAgenda,
                    iconTint = colors.success,
                    trailing = {
                        Switch(
                            checked = config.glass.translucentCards,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(glass = it.glass.copy(translucentCards = on)) }
                                haptics.tick()
                            }
                        )
                    }
                )
            }
        }

        // Liquid Glass Engine Controls
        insetSection(
            key = "liquid-glass",
            header = "Liquid Glass",
            footer = if (glassSupported) {
                "Real-time backdrop blur, vibrancy, and AGSL lens refraction (Android 12+)."
            } else {
                "Hardware Liquid Glass requires Android 12 (API 31) or newer. Using frosted fallback."
            }
        ) {
            row("glass-master", Inset.iconInset) {
                InsetRow(
                    title = "Enable Liquid Glass",
                    subtitle = if (glassSupported) "Hardware-accelerated refraction & blur" else "Unavailable on this Android version",
                    icon = Icons.Rounded.BlurOn,
                    iconTint = colors.accent,
                    enabled = glassSupported,
                    trailing = {
                        Switch(
                            checked = config.glass.globalEnabled && glassSupported,
                            enabled = glassSupported,
                            onCheckedChange = { on ->
                                controller?.update { it.copy(glass = it.glass.copy(globalEnabled = on)) }
                                haptics.tick()
                            }
                        )
                    }
                )
            }
            if (glassSupported && config.glass.globalEnabled) {
                row("glass-blur") {
                    GlassSliderRow(
                        title = "Blur Radius",
                        valueLabel = "${config.glass.blurRadius.roundToInt()} dp",
                        value = config.glass.blurRadius,
                        range = 0f..28f,
                        onValueChange = { v -> controller?.update { it.copy(glass = it.glass.copy(blurRadius = v)) } }
                    )
                }
                row("glass-opacity") {
                    GlassSliderRow(
                        title = "Surface Tint Opacity",
                        valueLabel = "${(config.glass.surfaceOpacity * 100).roundToInt()}%",
                        value = config.glass.surfaceOpacity,
                        range = 0.15f..0.85f,
                        onValueChange = { v -> controller?.update { it.copy(glass = it.glass.copy(surfaceOpacity = v)) } }
                    )
                }
                row("glass-vibrancy") {
                    GlassSliderRow(
                        title = "Color Vibrancy",
                        valueLabel = String.format("%.1fx", 1f + 0.5f * config.glass.vibrancy),
                        value = config.glass.vibrancy,
                        range = 0f..2f,
                        onValueChange = { v -> controller?.update { it.copy(glass = it.glass.copy(vibrancy = v)) } }
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    row("glass-lens") {
                        GlassSliderRow(
                            title = "Lens Refraction",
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
                            title = "Chromatic Dispersion",
                            subtitle = "Subtle prism edge refraction on glass pills",
                            icon = Icons.Rounded.LensBlur,
                            iconTint = colors.info,
                            trailing = {
                                Switch(
                                    checked = config.glass.chromaticAberration,
                                    onCheckedChange = { on ->
                                        controller?.update { it.copy(glass = it.glass.copy(chromaticAberration = on)) }
                                        haptics.tick()
                                    }
                                )
                            }
                        )
                    }
                }
                row("glass-surfaces", Inset.iconInset) {
                    InsetRow(
                        title = "Apply to Voice Overlay",
                        subtitle = "Deep blur behind voice & camera mode",
                        icon = Icons.Rounded.Layers,
                        iconTint = colors.accent,
                        trailing = {
                            Switch(
                                checked = config.glass.overlayEnabled,
                                onCheckedChange = { on ->
                                    controller?.update { it.copy(glass = it.glass.copy(overlayEnabled = on)) }
                                    haptics.tick()
                                }
                            )
                        }
                    )
                }
            }
        }

        insetSection(key = "reset") {
            row("reset-row", Inset.iconInset) {
                InsetRow(
                    title = "Restore Default Appearance",
                    icon = Icons.Rounded.RestartAlt,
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
    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(188.dp)
            .clip(shape)
            .background(colors.background)
            .border(0.5.dp, colors.cardBorder, shape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to colors.ambientPrimary,
                    0.55f to colors.ambientSecondary.copy(alpha = 0.35f),
                    1f to Color.Transparent
                )
            )
            val step = 16.dp.toPx()
            val dotR = 0.9.dp.toPx()
            val dotColor = (if (colors.isDark) Color.White else Color(0xFF0F172A))
            var y = step * 0.5f
            while (y < size.height * 0.72f) {
                val fade = (1f - y / (size.height * 0.72f)).coerceIn(0f, 1f)
                val a = (if (colors.isDark) 0.06f else 0.07f) * fade
                var x = step * 0.5f
                while (x < size.width) {
                    drawCircle(color = dotColor.copy(alpha = a), radius = dotR, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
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
                        text = if (config.glass.globalEnabled) "Glass · ${config.fontPreset.label}" else "Solid · ${config.fontPreset.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMid
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Sample card with translucent layer & hairline edge",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMid
                )
            }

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
                        .background(colors.accentWash)
                        .border(0.5.dp, colors.accent.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppleSymbols.Mic, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
