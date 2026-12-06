package com.teamtokito.tokito.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Material 3 color scheme projection of Tokito's Glassmorphic Design System.
 */
private fun TokitoColors.toScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accentFill,
        onPrimary = onAccent,
        primaryContainer = accentWash,
        onPrimaryContainer = textHigh,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = fill,
        onSecondaryContainer = textHigh,
        tertiary = accentText,
        background = background,
        onBackground = textHigh,
        surface = surface,
        onSurface = textHigh,
        surfaceVariant = surfaceRaised,
        onSurfaceVariant = textMid,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceRaised,
        surfaceContainerHighest = surfaceRaised,
        surfaceTint = surface,
        outline = separator,
        outlineVariant = cardBorder,
        error = danger,
        onError = onAccent,
        scrim = scrim
    )
}

/**
 * Corner scale aligned with Echo-Music's softer geometry:
 *  - Chips / Badges: 10dp
 *  - Buttons / Inputs: 16dp
 *  - Grouped lists / Cards: 24dp
 *  - Dialogs / Hero cards: 28dp
 */
val TokitoShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TokitoTheme(
    config: TokitoThemeConfig = LocalThemeConfig.current,
    darkTheme: Boolean = when (config.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    },
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colors = resolveTokitoColors(darkTheme = darkTheme, config = config, context = context)
    val typography = tokitoTypography(config.fontPreset)
    CompositionLocalProvider(
        LocalTokitoColors provides colors,
        LocalThemeConfig provides config
    ) {
        MaterialTheme(
            colorScheme = colors.toScheme(),
            typography = typography,
            shapes = TokitoShapes,
            content = content
        )
    }
}
