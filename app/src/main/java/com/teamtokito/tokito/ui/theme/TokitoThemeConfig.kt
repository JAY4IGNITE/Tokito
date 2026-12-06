package com.teamtokito.tokito.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AccentPreset(val label: String, val swatch: Color) {
    DEEP_SAPPHIRE("Deep Sapphire", Color(0xFF2563EB)),
    EMERALD_PINE("Emerald Pine", Color(0xFF0E9F6E)),
    MONOCHROME("Monochrome", Color(0xFF6E7681)),
    DYNAMIC_SYSTEM("System Dynamic", Color(0xFF6750A4)),
    RUBY_CRIMSON("Ruby Crimson", Color(0xFFD93B4E)),
    TOKITO_GOLD("Amber Gold", Color(0xFFC98A12))
}

enum class FontPreset(val label: String) {
    INTER("Inter"),
    PLUS_JAKARTA_SANS("Plus Jakarta Sans"),
    OUTFIT("Outfit"),
    SYSTEM("System Default")
}

enum class GlassComponent {
    NAV_BAR,
    HEADER,
    OVERLAY,
    COMPOSER
}

/**
 * Liquid Glass & visual customization config, modeled after Echo-Music's GlassEffectConfig.
 */
@Immutable
data class GlassEffectConfig(
    val globalEnabled: Boolean = true,
    val vibrancy: Float = 1.0f,
    /** Blur in dp applied to floating glass pills and bars. */
    val blurRadius: Float = 12f,
    /** 0..1, mapped to 0..48dp of AGSL lens refraction height. */
    val lensHeight: Float = 0.45f,
    /** 0..1, mapped to 0..48dp of AGSL lens refraction amount. */
    val lensAmount: Float = 0.45f,
    val chromaticAberration: Boolean = true,
    val depthEffect: Boolean = true,
    val surfaceOpacity: Float = 0.42f,
    val navBarEnabled: Boolean = true,
    val headerEnabled: Boolean = true,
    val overlayEnabled: Boolean = true,
    val floatingNavBar: Boolean = true,
    val collapseNavBarOnScroll: Boolean = true,
    val translucentCards: Boolean = true
) {
    fun isEnabledFor(component: GlassComponent): Boolean =
        globalEnabled && when (component) {
            GlassComponent.NAV_BAR -> navBarEnabled
            GlassComponent.HEADER -> headerEnabled
            GlassComponent.OVERLAY -> overlayEnabled
            GlassComponent.COMPOSER -> navBarEnabled
        }
}

@Immutable
data class TokitoThemeConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pureBlack: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.DEEP_SAPPHIRE,
    val fontPreset: FontPreset = FontPreset.INTER,
    val glass: GlassEffectConfig = GlassEffectConfig()
)

@Stable
class TokitoThemeController(private val prefs: SharedPreferences) {
    var config by mutableStateOf(load(prefs))
        private set

    fun update(transform: (TokitoThemeConfig) -> TokitoThemeConfig) {
        val next = transform(config)
        config = next
        save(prefs, next)
    }

    fun resetDefaults() {
        val defaults = TokitoThemeConfig()
        config = defaults
        save(prefs, defaults)
    }

    companion object {
        private const val KEY_THEME_MODE = "ui_theme_mode"
        private const val KEY_PURE_BLACK = "ui_pure_black"
        private const val KEY_ACCENT_PRESET = "ui_accent_preset_v3"
        private const val KEY_FONT_PRESET = "ui_font_preset"
        private const val KEY_GLASS_GLOBAL = "ui_glass_global"
        private const val KEY_GLASS_VIBRANCY = "ui_glass_vibrancy"
        private const val KEY_GLASS_BLUR = "ui_glass_blur"
        private const val KEY_GLASS_LENS_HEIGHT = "ui_glass_lens_height"
        private const val KEY_GLASS_LENS_AMOUNT = "ui_glass_lens_amount"
        private const val KEY_GLASS_CHROMATIC = "ui_glass_chromatic"
        private const val KEY_GLASS_DEPTH = "ui_glass_depth"
        private const val KEY_GLASS_OPACITY = "ui_glass_opacity"
        private const val KEY_GLASS_NAV = "ui_glass_nav"
        private const val KEY_GLASS_HEADER = "ui_glass_header"
        private const val KEY_GLASS_OVERLAY = "ui_glass_overlay"
        private const val KEY_FLOATING_NAV = "ui_floating_nav"
        private const val KEY_COLLAPSE_NAV = "ui_collapse_nav"
        private const val KEY_TRANSLUCENT_CARDS = "ui_translucent_cards"

        fun load(prefs: SharedPreferences): TokitoThemeConfig {
            val mode = ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)) { ThemeMode.SYSTEM }
            val accent = AccentPreset.entries.getOrElse(prefs.getInt(KEY_ACCENT_PRESET, AccentPreset.DEEP_SAPPHIRE.ordinal)) { AccentPreset.DEEP_SAPPHIRE }
            val font = FontPreset.entries.getOrElse(prefs.getInt(KEY_FONT_PRESET, FontPreset.INTER.ordinal)) { FontPreset.INTER }
            return TokitoThemeConfig(
                themeMode = mode,
                pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false),
                accentPreset = accent,
                fontPreset = font,
                glass = GlassEffectConfig(
                    globalEnabled = prefs.getBoolean(KEY_GLASS_GLOBAL, true),
                    vibrancy = prefs.getFloat(KEY_GLASS_VIBRANCY, 1.0f).coerceIn(0f, 2f),
                    blurRadius = prefs.getFloat(KEY_GLASS_BLUR, 12f).coerceIn(0f, 32f),
                    lensHeight = prefs.getFloat(KEY_GLASS_LENS_HEIGHT, 0.45f).coerceIn(0f, 1f),
                    lensAmount = prefs.getFloat(KEY_GLASS_LENS_AMOUNT, 0.45f).coerceIn(0f, 1f),
                    chromaticAberration = prefs.getBoolean(KEY_GLASS_CHROMATIC, true),
                    depthEffect = prefs.getBoolean(KEY_GLASS_DEPTH, true),
                    surfaceOpacity = prefs.getFloat(KEY_GLASS_OPACITY, 0.42f).coerceIn(0.1f, 0.9f),
                    navBarEnabled = prefs.getBoolean(KEY_GLASS_NAV, true),
                    headerEnabled = prefs.getBoolean(KEY_GLASS_HEADER, true),
                    overlayEnabled = prefs.getBoolean(KEY_GLASS_OVERLAY, true),
                    floatingNavBar = prefs.getBoolean(KEY_FLOATING_NAV, true),
                    collapseNavBarOnScroll = prefs.getBoolean(KEY_COLLAPSE_NAV, true),
                    translucentCards = prefs.getBoolean(KEY_TRANSLUCENT_CARDS, true)
                )
            )
        }

        fun save(prefs: SharedPreferences, config: TokitoThemeConfig) {
            prefs.edit()
                .putInt(KEY_THEME_MODE, config.themeMode.ordinal)
                .putBoolean(KEY_PURE_BLACK, config.pureBlack)
                .putInt(KEY_ACCENT_PRESET, config.accentPreset.ordinal)
                .putInt(KEY_FONT_PRESET, config.fontPreset.ordinal)
                .putBoolean(KEY_GLASS_GLOBAL, config.glass.globalEnabled)
                .putFloat(KEY_GLASS_VIBRANCY, config.glass.vibrancy)
                .putFloat(KEY_GLASS_BLUR, config.glass.blurRadius)
                .putFloat(KEY_GLASS_LENS_HEIGHT, config.glass.lensHeight)
                .putFloat(KEY_GLASS_LENS_AMOUNT, config.glass.lensAmount)
                .putBoolean(KEY_GLASS_CHROMATIC, config.glass.chromaticAberration)
                .putBoolean(KEY_GLASS_DEPTH, config.glass.depthEffect)
                .putFloat(KEY_GLASS_OPACITY, config.glass.surfaceOpacity)
                .putBoolean(KEY_GLASS_NAV, config.glass.navBarEnabled)
                .putBoolean(KEY_GLASS_HEADER, config.glass.headerEnabled)
                .putBoolean(KEY_GLASS_OVERLAY, config.glass.overlayEnabled)
                .putBoolean(KEY_FLOATING_NAV, config.glass.floatingNavBar)
                .putBoolean(KEY_COLLAPSE_NAV, config.glass.collapseNavBarOnScroll)
                .putBoolean(KEY_TRANSLUCENT_CARDS, config.glass.translucentCards)
                .apply()
        }
    }
}

val LocalThemeConfig = staticCompositionLocalOf { TokitoThemeConfig() }
val LocalThemeController = staticCompositionLocalOf<TokitoThemeController?> { null }

@Composable
fun rememberTokitoThemeController(context: Context): TokitoThemeController {
    val prefs = androidx.compose.runtime.remember(context) {
        context.applicationContext.getSharedPreferences("tokito_prefs", Context.MODE_PRIVATE)
    }
    return androidx.compose.runtime.remember(prefs) { TokitoThemeController(prefs) }
}
