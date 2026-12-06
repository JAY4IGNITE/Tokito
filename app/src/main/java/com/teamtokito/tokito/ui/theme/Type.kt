package com.teamtokito.tokito.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.R
import kotlin.math.exp

private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

private fun googleFontFamily(name: String): FontFamily {
    val gf = GoogleFont(name)
    return FontFamily(
        Font(googleFont = gf, fontProvider = provider, weight = FontWeight.Normal),
        Font(googleFont = gf, fontProvider = provider, weight = FontWeight.Medium),
        Font(googleFont = gf, fontProvider = provider, weight = FontWeight.SemiBold),
        Font(googleFont = gf, fontProvider = provider, weight = FontWeight.Bold)
    )
}

val InterFamily = googleFontFamily("Inter")
val PlusJakartaSansFamily = googleFontFamily("Plus Jakarta Sans")
val OutfitFamily = googleFontFamily("Outfit")

fun fontFamilyFor(preset: FontPreset): FontFamily = when (preset) {
    FontPreset.INTER -> InterFamily
    FontPreset.PLUS_JAKARTA_SANS -> PlusJakartaSansFamily
    FontPreset.OUTFIT -> OutfitFamily
    FontPreset.SYSTEM -> FontFamily.Default
}

/** Dynamic tracking: tight at display/title sizes, slightly open at caption sizes. */
private fun tracking(size: Float): TextUnit = (size * (-0.0223f + 0.185f * exp(-0.1745f * size))).sp

private fun style(family: FontFamily, size: Float, leading: Float, weight: FontWeight) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = leading.sp,
    letterSpacing = tracking(size)
)

fun tokitoTypography(preset: FontPreset = FontPreset.INTER): Typography {
    val display = fontFamilyFor(preset)
    val body = if (preset == FontPreset.OUTFIT) InterFamily else display
    return Typography(
        displayLarge = style(display, 34f, 40f, FontWeight.Bold),      // Large Title 34/40
        displaySmall = style(display, 30f, 36f, FontWeight.SemiBold),  // Expressive section header
        headlineLarge = style(display, 28f, 34f, FontWeight.SemiBold), // Title 1 28/34
        headlineMedium = style(display, 22f, 28f, FontWeight.SemiBold),// Title 2 22/28
        headlineSmall = style(display, 20f, 25f, FontWeight.SemiBold), // Title 3 20/25
        titleLarge = style(display, 17f, 22f, FontWeight.SemiBold),    // Headline 17/22
        titleMedium = style(display, 16f, 21f, FontWeight.SemiBold),   // Callout
        titleSmall = style(display, 15f, 20f, FontWeight.Medium),      // Subhead (emphasised)
        bodyLarge = style(body, 16.5f, 22f, FontWeight.Normal),        // Body
        bodyMedium = style(body, 14.5f, 20f, FontWeight.Normal),       // Subhead
        bodySmall = style(body, 13f, 18f, FontWeight.Normal),          // Footnote
        labelLarge = style(body, 14.5f, 20f, FontWeight.SemiBold),     // Buttons & tabs
        labelMedium = style(body, 12f, 16f, FontWeight.Medium),        // Caption / Eyebrow
        labelSmall = style(body, 11f, 14f, FontWeight.Medium)          // Micro label
    )
}

val TokitoTypography = tokitoTypography(FontPreset.INTER)

/** Tabular figures for dynamic numerical metrics. */
fun TextStyle.metricNumber(): TextStyle = copy(fontFeatureSettings = "tnum")
