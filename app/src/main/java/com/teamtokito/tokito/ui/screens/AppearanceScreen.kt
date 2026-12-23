package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.ui.semantics.*

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Theme, font, and the optional glass look. Changes apply at once across the app. */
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
