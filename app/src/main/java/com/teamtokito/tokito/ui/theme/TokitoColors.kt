package com.teamtokito.tokito.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Tokito Modern Fluid Flat Design System:
 * Native iOS feel with flat surfaces, hairline separators, generous whitespace, no heavy shadows.
 *
 * Brand Palette (Yellow is the ONLY accent; no blue or purple accents):
 *  - Yellow #F0B31C: primary fills, active tab (dark), mascot, urgent badge, progress, toggles
 *  - Deep gold #B9860A: active tab (light), icons, large accents
 *  - Dark gold #8A6200: small accent text and links on light backgrounds
 *  - Ink #050508: dark background, and the label colour on every yellow fill (never white on yellow)
 *  - Yellow tint: #FCF1D0 (light) / #2A2208 (dark), for chips and badges
 *
 * Neutrals:
 *  - Light: background #F6F4EE, card #FFFFFF, raised #FBFAF6, separator #E6E3DA, text #0B0B0F, secondary #5C5C66, tertiary #8A8A93
 *  - Dark: background #050508, card #0F0F14, raised #17171E, separator #1F1F27, text #F5F5F7, secondary #A0A0AB, tertiary #6B6B76
 *
 * Status (used only for status, always with an icon or label):
 *  - Success #34C759 / #30D158
 *  - Warning #FF7A1A / #FF9F0A (red-orange, so it never reads as brand yellow)
 *  - Danger #FF3B30 / #FF453A
 *  - Info #007AFF / #0A84FF
 *
 * Ratio: about 85% neutrals, 10% yellow, 5% status.
 */

// Brand Constants
val BrandYellow = Color(0xFFF0B31C)
val DeepGold = Color(0xFFB9860A)
val DarkGold = Color(0xFF8A6200)
val Ink = Color(0xFF050508)
val YellowTintLight = Color(0xFFFCF1D0)
val YellowTintDark = Color(0xFF2A2208)

// Fluid Accent Gradient (#F7C948 > #F0B31C > #B9860A on ink)
val GradientStart = Color(0xFFF7C948)
val GradientMid = Color(0xFFF0B31C)
val GradientEnd = Color(0xFFB9860A)

@Immutable
data class TokitoColors(
    val isDark: Boolean,
    /** Page background: Light #F6F4EE, Dark #050508 Ink. */
    val background: Color,
    /** Cards and groups: Light #FFFFFF, Dark #0F0F14. */
    val surface: Color,
    /** Inputs, chips and raised surfaces: Light #FBFAF6, Dark #17171E. */
    val surfaceRaised: Color,
    /** Pressed-row highlight and quiet control fills. */
    val fill: Color,
    /** 0.5px hairline separators: Light #E6E3DA, Dark #1F1F27. */
    val separator: Color,
    /** High-emphasis text: Light #0B0B0F, Dark #F5F5F7. */
    val textHigh: Color,
    /** Mid-emphasis / secondary text: Light #5C5C66, Dark #A0A0AB. */
    val textMid: Color,
    /** Low-emphasis / tertiary text: Light #8A8A93, Dark #6B6B76. */
    val textLow: Color,
    /** Active tab and icons: Deep gold #B9860A in light, Yellow #F0B31C in dark. */
    val accent: Color,
    /** Primary fills: Yellow #F0B31C. */
    val accentFill: Color,
    /** Pressed shade / large accent: Dark gold #8A6200 in light, Deep gold #B9860A in dark. */
    val accentDeep: Color,
    /** Accent text & links: Dark gold #8A6200 on light, Yellow #F0B31C on dark. */
    val accentText: Color,
    /** Label on yellow fill: ALWAYS Ink #050508 (never white on yellow). */
    val onAccent: Color,
    /** Yellow tint for chips, badges, secondary button: #FCF1D0 light, #2A2208 dark. */
    val accentTint: Color,
    /** Yellow tint wash for selections. */
    val accentWash: Color,
    /** Status Success: #34C759 light / #30D158 dark. */
    val success: Color,
    /** Status Warning: #FF7A1A light / #FF9F0A dark (red-orange). */
    val warning: Color,
    /** Status Danger: #FF3B30 light / #FF453A dark. */
    val danger: Color,
    /** Status Info: #007AFF light / #0A84FF dark (used only for status). */
    val info: Color,
    /** Compatibility alias pointing to Deep Gold / Yellow (no purple accents). */
    val purple: Color,
    /** Frosted material tint: 72% surface. */
    val glassTint: Color,
    /** Opaque fallback when blur is unavailable. */
    val glassFallback: Color,
    /** Secondary text on glass with high contrast. */
    val glassTextMid: Color,
    /** Specular 0.5px hairline highlight. */
    val specular: Color,
    /** Flat style: transparent shadow. */
    val shadow: Color,
    val scrim: Color
)

val LightTokitoColors = TokitoColors(
    isDark = false,
    background = Color(0xFFF6F4EE),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFFBFAF6),
    fill = Color(0x140B0B0F), // ~8% neutral wash
    separator = Color(0xFFE6E3DA),
    textHigh = Color(0xFF0B0B0F),
    textMid = Color(0xFF5C5C66),
    textLow = Color(0xFF8A8A93),
    accent = DeepGold, // Active tab light, icons, large accents (#B9860A)
    accentFill = BrandYellow, // Primary fill (#F0B31C)
    accentDeep = DarkGold, // Pressed shade (#8A6200)
    accentText = DarkGold, // Small accent text and links on light (#8A6200)
    onAccent = Ink, // Ink #050508 on every yellow fill (never white on yellow)
    accentTint = YellowTintLight, // #FCF1D0
    accentWash = YellowTintLight,
    success = Color(0xFF34C759),
    warning = Color(0xFFFF7A1A), // Red-orange so it never reads as brand yellow
    danger = Color(0xFFFF3B30),
    info = Color(0xFF007AFF),
    purple = DeepGold, // Aligned to brand gold
    glassTint = Color(0xB8FFFFFF), // 72% white surface
    glassFallback = Color(0xFFFFFFFF),
    glassTextMid = Color(0xFF5C5C66),
    specular = Color(0x66E6E3DA),
    shadow = Color(0x00000000), // Flat, no heavy shadows
    scrim = Color(0x4D050508)
)

val DarkTokitoColors = TokitoColors(
    isDark = true,
    background = Ink, // #050508 Ink
    surface = Color(0xFF0F0F14), // #0F0F14 card
    surfaceRaised = Color(0xFF17171E), // #17171E raised
    fill = Color(0x1FF5F5F7), // ~12% neutral wash
    separator = Color(0xFF1F1F27), // #1F1F27 separator
    textHigh = Color(0xFFF5F5F7), // #F5F5F7 text
    textMid = Color(0xFFA0A0AB), // #A0A0AB secondary
    textLow = Color(0xFF6B6B76), // #6B6B76 tertiary
    accent = BrandYellow, // Active tab dark, mascot, urgent badge, progress, toggles (#F0B31C)
    accentFill = BrandYellow, // Primary fill (#F0B31C)
    accentDeep = DeepGold, // Pressed shade (#B9860A)
    accentText = BrandYellow, // Accent text and links on dark
    onAccent = Ink, // Ink #050508 on every yellow fill (never white on yellow)
    accentTint = YellowTintDark, // #2A2208
    accentWash = YellowTintDark,
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A), // Red-orange dark
    danger = Color(0xFFFF453A),
    info = Color(0xFF0A84FF),
    purple = BrandYellow, // Aligned to brand yellow
    glassTint = Color(0xB80F0F14), // 72% dark surface
    glassFallback = Color(0xFF0F0F14),
    glassTextMid = Color(0xFFA0A0AB),
    specular = Color(0x26F5F5F7),
    shadow = Color(0x00000000), // Flat, no heavy shadows
    scrim = Color(0x80050508)
)

val LocalTokitoColors = staticCompositionLocalOf { DarkTokitoColors }

/** Entry point for design tokens: `Tokito.colors.textHigh`. */
object Tokito {
    val colors: TokitoColors
        @Composable @ReadOnlyComposable get() = LocalTokitoColors.current
}

/** Semantic helpers so every screen maps data to colour the same way without purple or blue accents. */
fun TokitoColors.category(category: String?): Color = when (category?.lowercase()) {
    "work", "office", "project" -> accent
    "academic", "college", "branch", "study" -> accentText
    "personal", "person", "family" -> success
    "finance", "payment", "bill" -> warning
    else -> textMid
}

fun TokitoColors.urgency(urgency: String?): Color = when (urgency?.lowercase()) {
    "high" -> accentFill // Brand Yellow #F0B31C for urgent badge
    "medium" -> warning
    else -> success
}
