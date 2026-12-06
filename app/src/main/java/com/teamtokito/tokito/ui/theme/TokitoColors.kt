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
 * Authoritative architectural graphite/porcelain neutrals paired with Deep Sapphire cobalt by default,
 * crisp hairline surfaces, and calibrated tonal depth (no synthetic neon blobs).
 */

// Rich Signature Constants (Sapphire Cobalt default)
val SapphirePrimaryLight = Color(0xFF1D5CE5)
val SapphireDeepLight = Color(0xFF1442B0)
val SapphireTextLight = Color(0xFF1749BF)
val SapphirePrimaryDark = Color(0xFF5E9BFF)
val SapphireFillDark = Color(0xFF2F7CF6)
val SapphireDeepDark = Color(0xFF1E5FD9)

// Optional Ruby Crimson constants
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
    background = Color(0xFFEEF1F6),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF5F7FB),
    cardTranslucent = Color(0xEBFFFFFF),
    cardBorder = Color(0x240E131D),
    fill = Color(0x140E131D),
    separator = Color(0xFFDDE2EC),
    textHigh = Color(0xFF0C1018),
    textMid = Color(0xFF4E5766),
    textLow = Color(0xFF838C9C),
    accent = SapphirePrimaryLight,
    accentFill = SapphirePrimaryLight,
    accentDeep = SapphireDeepLight,
    accentText = SapphireTextLight,
    onAccent = Color.White,
    accentTint = Color(0xFFE6EEFE),
    accentWash = Color(0xFFDCE7FD),
    success = Color(0xFF1F9D55),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    info = SapphirePrimaryLight,
    purple = SapphirePrimaryLight,
    glassTint = Color(0xD9FFFFFF),
    glassFallback = Color(0xF7FFFFFF),
    glassTextMid = Color(0xFF454D5C),
    specular = Color(0xCCFFFFFF),
    ambientPrimary = Color(0x181D5CE5),
    ambientSecondary = Color(0x1264748B),
    shadow = Color(0x1A090B10),
    scrim = Color(0x4D0A0B10)
)

val DarkTokitoColors = TokitoColors(
    isDark = true,
    background = Color(0xFF07090D),
    surface = Color(0xFF10141C),
    surfaceRaised = Color(0xFF181E2B),
    cardTranslucent = Color(0xCC131822),
    cardBorder = Color(0x26FFFFFF),
    fill = Color(0x21F4F5F7),
    separator = Color(0xFF202634),
    textHigh = Color(0xFFF4F6FA),
    textMid = Color(0xFF9EA7B8),
    textLow = Color(0xFF677082),
    accent = SapphirePrimaryDark,
    accentFill = SapphireFillDark,
    accentDeep = SapphireDeepDark,
    accentText = SapphirePrimaryDark,
    onAccent = Color.White,
    accentTint = Color(0xFF13233D),
    accentWash = Color(0xFF192F52),
    success = Color(0xFF30D158),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFFF453A),
    info = SapphirePrimaryDark,
    purple = SapphirePrimaryDark,
    glassTint = Color(0xCC141923),
    glassFallback = Color(0xF5121620),
    glassTextMid = Color(0xFFB6C0D0),
    specular = Color(0x44FFFFFF),
    ambientPrimary = Color(0x242F7CF6),
    ambientSecondary = Color(0x1A1E293B),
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
        AccentPreset.DEEP_SAPPHIRE -> base
        AccentPreset.RUBY_CRIMSON -> {
            val fill = if (darkTheme) RubyFillDark else RubyPrimaryLight
            val deep = if (darkTheme) RubyDeepDark else RubyDeepLight
            val text = if (darkTheme) RubyPrimaryDark else RubyTextLight
            val tint = if (darkTheme) Color(0xFF2A1419) else Color(0xFFF8DCE1)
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
