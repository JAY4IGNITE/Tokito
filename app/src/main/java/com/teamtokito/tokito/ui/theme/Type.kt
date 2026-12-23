package com.teamtokito.tokito.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.R
import kotlin.math.exp

/** Inter (SIL Open Font License), one variable file inside the APK. Other scripts fall back to the system font. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val InterFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font(R.font.inter, weight = w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
    }
)

fun fontFamilyFor(preset: FontPreset): FontFamily = when (preset) {
    FontPreset.INTER -> InterFamily
    FontPreset.SYSTEM -> FontFamily.Default
}

/** Dynamic tracking: tight at display/title sizes, slightly open at caption sizes. */
private fun tracking(size: Float): TextUnit =
    // Hindi and Telugu letters join: tightening them breaks the shapes and makes words measure too narrow and wrap mid-word.
    if (java.util.Locale.getDefault().language in setOf("hi", "te")) 0.sp
    else (size * (-0.0223f + 0.185f * exp(-0.1745f * size))).sp

private fun style(family: FontFamily, size: Float, leading: Float, weight: FontWeight) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = leading.sp,
    letterSpacing = tracking(size)
)

fun tokitoTypography(preset: FontPreset = FontPreset.INTER): Typography {
    val display = fontFamilyFor(preset)
    return Typography(
        displayLarge = style(display, 30f, 36f, FontWeight.Bold),      // Tab title
        displaySmall = style(display, 30f, 36f, FontWeight.SemiBold),  // Expressive section header
        headlineLarge = style(display, 28f, 34f, FontWeight.Bold), // Title 1 28/34
        headlineMedium = style(display, 22f, 28f, FontWeight.SemiBold),// Title 2 22/28
        headlineSmall = style(display, 18f, 24f, FontWeight.SemiBold), // Title 3 20/25
        titleLarge = style(display, 18f, 24f, FontWeight.SemiBold),    // Headline 17/22
        titleMedium = style(display, 16f, 21f, FontWeight.SemiBold),   // Callout
        titleSmall = style(display, 15f, 20f, FontWeight.Medium),      // Subhead (emphasised)
        bodyLarge = style(display, 16f, 24f, FontWeight.Normal),        // Body
        bodyMedium = style(display, 14f, 20f, FontWeight.Normal),       // Subhead
        bodySmall = style(display, 13f, 18f, FontWeight.Normal),          // Footnote
        labelLarge = style(display, 16f, 22f, FontWeight.SemiBold),     // Buttons & tabs
        labelMedium = style(display, 12f, 16f, FontWeight.Medium),        // Caption / Eyebrow
        labelSmall = style(display, 12f, 16f, FontWeight.Medium)          // Micro label
    )
}

/** Tabular figures for dynamic numerical metrics. */
fun TextStyle.metricNumber(): TextStyle = copy(fontFeatureSettings = "tnum")
