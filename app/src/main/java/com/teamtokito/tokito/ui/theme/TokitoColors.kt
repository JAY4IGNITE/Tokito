package com.teamtokito.tokito.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/*
 * Tokito Glassmorphic Color System:
 * Restrained architectural neutrals paired with a single rich signature accent (Ruby Crimson by
 * default, replacing yellow), clean translucent surfaces, and subtle tonal backdrop depth.
 */

// Rich Signature Constants
val RubyPrimaryLight = Color(0xFFD93B4E)
val RubyDeepLight = Color(0xFFA82434)
val RubyTextLight = Color(0xFFB52B3B)
val RubyPrimaryDark = Color(0xFFEF5D6E)
val RubyFillDark = Color(0xFFE0485A)
val RubyDeepDark = Color(0xFFB83242)

// Legacy compatibility constants (used only by Splash/Amber preset)
val BrandYellow = Color(0xFFD93B4E)
val DeepGold = Color(0xFFA82434)
val DarkGold = Color(0xFF8C1D2B)
val Ink = Color(0xFF0A0B10)
val GradientStart = Color(0xFFF2707E)
val GradientMid = Color(0xFFD93B4E)
val GradientEnd = Color(0xFFA82434)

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
    background = Color(0xFFECEFF5),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF4F6FA),
    cardTranslucent = Color(0xEBFFFFFF),
    cardBorder = Color(0x220F1117),
    fill = Color(0x140F1117),
    separator = Color(0xFFE0E4EC),
    textHigh = Color(0xFF0E1117),
    textMid = Color(0xFF525A68),
    textLow = Color(0xFF868F9E),
    accent = RubyPrimaryLight,
    accentFill = RubyPrimaryLight,
    accentDeep = RubyDeepLight,
    accentText = RubyTextLight,
    onAccent = Color.White,
    accentTint = Color(0xFFFBE9EC),
    accentWash = Color(0xFFF8DCE1),
    success = Color(0xFF1F9D55),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    info = Color(0xFF2563EB),
    purple = RubyPrimaryLight,
    glassTint = Color(0xD9FFFFFF),
    glassFallback = Color(0xF7FFFFFF),
    glassTextMid = Color(0xFF474E5B),
    specular = Color(0xCCFFFFFF),
    ambientPrimary = Color(0x1AD93B4E),
    ambientSecondary = Color(0x143B82F6),
    shadow = Color(0x1A090B10),
    scrim = Color(0x4D0A0B10)
)

val DarkTokitoColors = TokitoColors(
    isDark = true,
    background = Color(0xFF0B0D13),
    surface = Color(0xFF141822),
    surfaceRaised = Color(0xFF1C2130),
    cardTranslucent = Color(0xCC161A25),
    cardBorder = Color(0x24FFFFFF),
    fill = Color(0x21F4F5F7),
    separator = Color(0xFF222736),
    textHigh = Color(0xFFF5F6FA),
    textMid = Color(0xFFA0A8B8),
    textLow = Color(0xFF697182),
    accent = RubyPrimaryDark,
    accentFill = RubyFillDark,
    accentDeep = RubyDeepDark,
    accentText = RubyPrimaryDark,
    onAccent = Color.White,
    accentTint = Color(0xFF2A1419),
    accentWash = Color(0xFF361920),
    success = Color(0xFF30D158),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFFF453A),
    info = Color(0xFF3B82F6),
    purple = RubyPrimaryDark,
    glassTint = Color(0xCC171B26),
    glassFallback = Color(0xF5151924),
    glassTextMid = Color(0xFFB8C0CE),
    specular = Color(0x42FFFFFF),
    ambientPrimary = Color(0x26E0485A),
    ambientSecondary = Color(0x241E2B45),
    shadow = Color(0x66000000),
    scrim = Color(0x80050608)
)

fun resolveTokitoColors(
    darkTheme: Boolean,
    config: TokitoThemeConfig,
    context: Context
): TokitoColors {
    val base = if (darkTheme) DarkTokitoColors else LightTokitoColors

    val accented = when (config.accentPreset) {
        AccentPreset.RUBY_CRIMSON -> base
        AccentPreset.DEEP_SAPPHIRE -> {
            val fill = if (darkTheme) Color(0xFF3B82F6) else Color(0xFF2563EB)
            val deep = if (darkTheme) Color(0xFF2563EB) else Color(0xFF1D4ED8)
            val text = if (darkTheme) Color(0xFF60A5FA) else Color(0xFF1E40AF)
            val tint = if (darkTheme) Color(0xFF12213B) else Color(0xFFDBEAFE)
            base.copy(
                accent = text,
                accentFill = fill,
                accentDeep = deep,
                accentText = text,
                onAccent = Color.White,
                accentTint = tint,
                accentWash = tint,
                purple = fill,
                ambientPrimary = fill.copy(alpha = if (darkTheme) 0.14f else 0.08f)
            )
        }
        AccentPreset.EMERALD_PINE -> {
            val fill = if (darkTheme) Color(0xFF10B981) else Color(0xFF0E9F6E)
            val deep = Color(0xFF047857)
            val text = if (darkTheme) Color(0xFF34D399) else Color(0xFF065F46)
            val tint = if (darkTheme) Color(0xFF0C2920) else Color(0xFFD1FAE5)
            base.copy(
                accent = text,
                accentFill = fill,
                accentDeep = deep,
                accentText = text,
                onAccent = if (darkTheme) Ink else Color.White,
                accentTint = tint,
                accentWash = tint,
                purple = fill,
                ambientPrimary = fill.copy(alpha = if (darkTheme) 0.14f else 0.08f)
            )
        }
        AccentPreset.DYNAMIC_SYSTEM -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val dyn = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                val onPri = if (dyn.primary.luminance() > 0.55f) Ink else Color.White
                base.copy(
                    background = dyn.background,
                    surface = dyn.surfaceContainerLow,
                    surfaceRaised = dyn.surfaceContainerHigh,
                    cardTranslucent = dyn.surfaceContainer.copy(alpha = if (darkTheme) 0.72f else 0.80f),
                    cardBorder = dyn.outlineVariant.copy(alpha = 0.45f),
                    separator = dyn.outlineVariant,
                    textHigh = dyn.onBackground,
                    textMid = dyn.onSurfaceVariant,
                    accent = dyn.primary,
                    accentFill = dyn.primary,
                    accentDeep = dyn.secondary,
                    accentText = dyn.primary,
                    onAccent = onPri,
                    accentTint = dyn.primaryContainer,
                    accentWash = dyn.primaryContainer.copy(alpha = if (darkTheme) 0.55f else 0.75f),
                    purple = dyn.primary,
                    ambientPrimary = dyn.primary.copy(alpha = if (darkTheme) 0.14f else 0.08f)
                )
            } else {
                base
            }
        }
        AccentPreset.MONOCHROME -> {
            val fill = if (darkTheme) Color(0xFFE4E6EB) else Color(0xFF1A1D24)
            val onFill = if (darkTheme) Ink else Color.White
            val tint = if (darkTheme) Color(0xFF232630) else Color(0xFFE5E7EB)
            base.copy(
                accent = fill,
                accentFill = fill,
                accentDeep = if (darkTheme) Color(0xFFC5C9D3) else Color(0xFF333842),
                accentText = fill,
                onAccent = onFill,
                accentTint = tint,
                accentWash = tint,
                purple = fill,
                ambientPrimary = Color(0xFF6B7280).copy(alpha = if (darkTheme) 0.10f else 0.06f)
            )
        }
        AccentPreset.TOKITO_GOLD -> {
            val fill = Color(0xFFD49714)
            val deep = Color(0xFFA67308)
            val text = if (darkTheme) Color(0xFFEAB33B) else Color(0xFF8A5E00)
            val tint = if (darkTheme) Color(0xFF2A210B) else Color(0xFFFCF1D0)
            base.copy(
                accent = text,
                accentFill = fill,
                accentDeep = deep,
                accentText = text,
                onAccent = Ink,
                accentTint = tint,
                accentWash = tint,
                purple = fill,
                ambientPrimary = fill.copy(alpha = if (darkTheme) 0.14f else 0.08f)
            )
        }
    }

    val withPureBlack = if (darkTheme && config.pureBlack) {
        accented.copy(
            background = Color.Black,
            surface = Color(0xFF0A0A0E),
            surfaceRaised = Color(0xFF14141A),
            cardTranslucent = Color(0xB80E0E14),
            separator = Color(0xFF1B1C22),
            glassTint = Color(0xB80A0A0E),
            glassFallback = Color(0xF50A0A0E),
            ambientSecondary = Color(0xFF12131A)
        )
    } else {
        accented
    }

    return if (!config.glass.translucentCards) {
        withPureBlack.copy(cardTranslucent = withPureBlack.surface)
    } else {
        withPureBlack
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
