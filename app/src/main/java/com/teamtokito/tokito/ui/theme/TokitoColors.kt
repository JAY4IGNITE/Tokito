package com.teamtokito.tokito.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/*
 * Tokito colours: terracotta orange carries every action, selection and glow; everything else is
 * a warm neutral. No blue or teal.
 */

val BrandTerracotta = Color(0xFFD96B2B)
val BrandTerracottaBright = Color(0xFFE57F42)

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
    val brand: Color,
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
    cardTranslucent = Color(0xB8FFFCF8),
    cardBorder = Color(0x1A3A2418),
    fill = Color(0x143A2418),
    separator = Color(0xFFE6DACD),
    textHigh = Color(0xFF1A1310),
    textMid = Color(0xFF574A42),
    textLow = Color(0xFF65574E),
    accent = BrandTerracotta,
    accentFill = BrandTerracotta,
    accentDeep = Color(0xFFB35118),
    accentText = Color(0xFFA04310),
    onAccent = Color.Black,
    accentTint = Color(0xFFFAE5D6),
    accentWash = Color(0xFFF5D8C4),
    success = Color(0xFF14733C),
    warning = Color(0xFF8F4A00),
    danger = Color(0xFFB91C1C),
    info = Color(0xFF8A5A2B),
    brand = BrandTerracotta,
    glassTint = Color(0xD9FFFCF8),
    glassFallback = Color(0xFFFFFCF8),
    glassTextMid = Color(0xFF4F433B),
    specular = Color(0xCCFFFFFF),
    ambientPrimary = Color(0x4DE8884F),
    ambientSecondary = Color(0x40F2B27A),
    shadow = Color(0x1A1A1310),
    scrim = Color(0x661A1310)
)

val DarkTokitoColors = TokitoColors(
    isDark = true,
    background = Color(0xFF0F0B09),
    surface = Color(0xFF1C1613),
    surfaceRaised = Color(0xFF28201B),
    cardTranslucent = Color(0xA6241C18),
    cardBorder = Color(0x1FF7EFE6),
    fill = Color(0x1EF7EFE6),
    separator = Color(0xFF342A24),
    textHigh = Color(0xFFF7EFE6),
    textMid = Color(0xFFBDB0A6),
    textLow = Color(0xFFA09287),
    accent = BrandTerracottaBright,
    accentFill = BrandTerracottaBright,
    accentDeep = Color(0xFFA84C17),
    accentText = Color(0xFFF0986A),
    onAccent = Color.Black,
    accentTint = Color(0xFF2C1C14),
    accentWash = Color(0xFF3A2418),
    success = Color(0xFF4CCB74),
    warning = Color(0xFFEFA24A),
    danger = Color(0xFFFF8A80),
    info = Color(0xFFD9A877),
    brand = BrandTerracottaBright,
    glassTint = Color(0xB81C1613),
    glassFallback = Color(0xFF1C1613),
    glassTextMid = Color(0xFFC8BBB1),
    specular = Color(0x33F7EFE6),
    ambientPrimary = Color(0x52B8582A),
    ambientSecondary = Color(0x33A8642E),
    shadow = Color(0x80000000),
    scrim = Color(0x99080504)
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
            surface = Color.Black,
            surfaceRaised = Color(0xFF0B0B0D)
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
