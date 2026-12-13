package com.teamtokito.tokito.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/*
 * Tokito Glassmorphic Color System:
 * Unified brand palette derived directly from the Tokito logo:
 *   - Primary:    #0F2E35 (Deep Teal)
 *   - Accent:     #D96B2B (Burnt Terracotta)
 *   - Background: #F7EFE6 (Warm Cream)
 *   - Surface:    #0B1217 (Obsidian Dark)
 */

// Brand Signature Constants
val BrandPrimary = Color(0xFF0F2E35)
val BrandPrimaryMutedLight = Color(0xFF3E5358)
val BrandPrimaryBrightDark = Color(0xFF4F8E98)
val BrandAccentLight = Color(0xFFD96B2B)
val BrandAccentDeepLight = Color(0xFFB35118)
val BrandAccentTextLight = Color(0xFFA64712)
val BrandAccentDark = Color(0xFFE57F42)
val BrandAccentFillDark = Color(0xFFD96B2B)
val BrandAccentDeepDark = Color(0xFFA84C17)
val BrandAccentTextDark = Color(0xFFEB8A4E)

val Ink = Color(0xFF0B1217)

@Immutable
data class TokitoColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val cardTranslucent: Color,
    val cardBorder: Color,
    val fill: Color,
    val separator: Color,
    val textHigh: Color,
    val textMid: Color,
    val textLow: Color,
    val accent: Color,
    val accentFill: Color,
    val accentDeep: Color,
    val accentText: Color,
    val onAccent: Color,
    val accentTint: Color,
    val accentWash: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    val purple: Color,
    val glassTint: Color,
    val glassFallback: Color,
    val glassTextMid: Color,
    val specular: Color,
    val ambientPrimary: Color,
    val ambientSecondary: Color,
    val shadow: Color,
    val scrim: Color
)

val LightTokitoColors = TokitoColors(
    isDark = false,
    background = Color(0xFFF7EFE6),
    surface = Color(0xFFFFFCF8),
    surfaceRaised = Color(0xFFEFE5D9),
    cardTranslucent = Color(0xEBFFFCF8),
    cardBorder = Color(0x220F2E35),
    fill = Color(0x140F2E35),
    separator = Color(0xFFE3D8CC),
    textHigh = Color(0xFF0B1217),
    textMid = BrandPrimaryMutedLight,
    textLow = Color(0xFF536367),
    accent = BrandAccentLight,
    accentFill = BrandAccentLight,
    accentDeep = BrandAccentDeepLight,
    accentText = BrandAccentTextLight,
    onAccent = Color.Black,
    accentTint = Color(0xFFFAE5D6),
    accentWash = Color(0xFFF5D8C4),
    success = Color(0xFF14733C),
    warning = Color(0xFF9E5200),
    danger = Color(0xFFB91C1C),
    info = BrandPrimary,
    purple = BrandPrimary,
    glassTint = Color(0xD9FFFCF8),
    glassFallback = Color(0xF7FFFCF8),
    glassTextMid = Color(0xFF3A4E53),
    specular = Color(0xCCFFFFFF),
    ambientPrimary = Color(0x18D96B2B),
    ambientSecondary = Color(0x140F2E35),
    shadow = Color(0x1A0B1217),
    scrim = Color(0x4D0B1217)
)

val DarkTokitoColors = TokitoColors(
    isDark = true,
    background = Color(0xFF0B1217),
    surface = Color(0xFF101B21),
    surfaceRaised = Color(0xFF15252C),
    cardTranslucent = Color(0xDF101B21),
    cardBorder = Color(0x24F7EFE6),
    fill = Color(0x1EF7EFE6),
    separator = Color(0xFF1A2A31),
    textHigh = Color(0xFFF7EFE6),
    textMid = Color(0xFFA9B7BA),
    textLow = Color(0xFF819499),
    accent = BrandAccentDark,
    accentFill = BrandAccentFillDark,
    accentDeep = BrandAccentDeepDark,
    accentText = BrandAccentTextDark,
    onAccent = Color.Black,
    accentTint = Color(0xFF281912),
    accentWash = Color(0xFF352016),
    success = Color(0xFF28B94E),
    warning = Color(0xFFE58F28),
    danger = Color(0xFFFF7A70),
    info = BrandPrimaryBrightDark,
    purple = BrandPrimary,
    glassTint = Color(0xDE101B21),
    glassFallback = Color(0xF70E171D),
    glassTextMid = Color(0xFFB5C2C5),
    specular = Color(0x3DF7EFE6),
    ambientPrimary = Color(0x24D96B2B),
    ambientSecondary = Color(0x280F2E35),
    shadow = Color(0x80000000),
    scrim = Color(0x9905080B)
)

fun resolveTokitoColors(
    darkTheme: Boolean,
    config: TokitoThemeConfig,
    @Suppress("UNUSED_PARAMETER") context: Context
): TokitoColors {
    val base = if (darkTheme) DarkTokitoColors else LightTokitoColors

    val withPureBlack = if (darkTheme && config.pureBlack) {
        base.copy(
            background = Color.Black,
            surface = Color(0xFF090E12),
            surfaceRaised = Color(0xFF101A20),
            cardTranslucent = Color(0xB80B1217),
            separator = Color(0xFF17242A),
            glassTint = Color(0xB8090E12),
            glassFallback = Color(0xF5090E12),
            ambientSecondary = Color(0xFF0F2228)
        )
    } else {
        base
    }

    val accessible = withPureBlack.copy(
        onAccent = if (withPureBlack.accentFill.luminance() > 0.179f) Color.Black else Color.White
    )
    return if (!config.glass.translucentCards) {
        accessible.copy(cardTranslucent = accessible.surface)
    } else {
        accessible
    }
}

val LocalTokitoColors = staticCompositionLocalOf { DarkTokitoColors }

object Tokito {
    val colors: TokitoColors
        @Composable @ReadOnlyComposable get() = LocalTokitoColors.current
}

fun TokitoColors.category(category: String?): Color = when (category?.lowercase()) {
    "work", "office", "project" -> accentText
    "academic", "college", "branch", "study" -> info
    "personal", "person", "family" -> success
    "finance", "payment", "bill" -> warning
    else -> textMid
}

fun TokitoColors.urgency(urgency: String?): Color = when (urgency?.lowercase()) {
    "high" -> danger
    "medium" -> warning
    else -> success
}
