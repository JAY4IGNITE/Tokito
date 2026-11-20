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
import androidx.compose.ui.unit.dp

/**
 * Material 3 color scheme projection of Tokito Modern Fluid Flat Design System.
 */
private fun TokitoColors.toScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accentFill,
        onPrimary = onAccent, // Ink #050508 on Yellow #F0B31C
        primaryContainer = accentWash,
        onPrimaryContainer = onAccent,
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
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surfaceRaised,
        surfaceTint = surface,
        outline = separator,
        outlineVariant = separator,
        error = danger,
        onError = onAccent,
        scrim = scrim
    )
}

/**
 * Corner scale:
 *  - Buttons: 14dp radius
 *  - Grouped lists: 16dp radius
 *  - Cards: 20dp radius
 */
val TokitoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp), // Buttons 50px tall with 14px radius
    large = RoundedCornerShape(16.dp),  // Grouped lists 16px radius
    extraLarge = RoundedCornerShape(20.dp) // Cards 20px radius
)

val CardShape = RoundedCornerShape(20.dp)
val GroupedListShape = RoundedCornerShape(16.dp)
val ButtonShape = RoundedCornerShape(14.dp)

@Composable
fun TokitoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkTokitoColors else LightTokitoColors
    CompositionLocalProvider(LocalTokitoColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toScheme(),
            typography = TokitoTypography,
            shapes = TokitoShapes,
            content = content
        )
    }
}
