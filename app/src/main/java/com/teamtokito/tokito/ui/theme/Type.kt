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

/*
 * Tokito Typography:
 * Aligned with native iOS typography hierarchy using SF Pro / Inter.
 * Two weights only: Regular (FontWeight.Normal) and Semibold (FontWeight.SemiBold).
 *
 * Hierarchy:
 *  - Large title: 34/41 (Semibold)
 *  - Title 1: 28/34 (Semibold)
 *  - Title 2: 22/28 (Semibold)
 *  - Title 3: 20/25 (Semibold)
 *  - Headline: 17/22 (Semibold)
 *  - Body: 17/22 (Regular)
 *  - Subhead: 15/20 (Regular) / Subhead bold (Semibold)
 *  - Footnote: 13/18 (Regular)
 *  - Caption: 12/16 (Regular)
 *  - Date eyebrows: Caption 12/16, secondary colour, slight letter-spacing.
 */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

private val inter = GoogleFont("Inter")

val InterFamily = FontFamily(
    Font(googleFont = inter, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = inter, fontProvider = provider, weight = FontWeight.SemiBold)
)

/** Inter dynamic tracking: tight as type grows, slightly open at caption sizes. */
private fun tracking(size: Float): TextUnit = (size * (-0.0223f + 0.185f * exp(-0.1745f * size))).sp

private fun style(size: Float, leading: Float, weight: FontWeight) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = leading.sp,
    letterSpacing = tracking(size)
)

val TokitoTypography = Typography(
    displayLarge = style(34f, 41f, FontWeight.SemiBold),  // Large Title 34/41
    headlineLarge = style(28f, 34f, FontWeight.SemiBold), // Title 1 28/34
    headlineMedium = style(22f, 28f, FontWeight.SemiBold),// Title 2 22/28
    headlineSmall = style(20f, 25f, FontWeight.SemiBold), // Title 3 20/25
    titleLarge = style(17f, 22f, FontWeight.SemiBold),    // Headline 17/22
    titleMedium = style(16f, 21f, FontWeight.SemiBold),   // Callout (emphasised)
    titleSmall = style(15f, 20f, FontWeight.SemiBold),    // Subhead (emphasised)
    bodyLarge = style(17f, 22f, FontWeight.Normal),       // Body 17/22
    bodyMedium = style(15f, 20f, FontWeight.Normal),      // Subhead 15/20
    bodySmall = style(13f, 18f, FontWeight.Normal),       // Footnote 13/18
    labelLarge = style(15f, 20f, FontWeight.SemiBold),    // Buttons 50px tall
    labelMedium = style(12f, 16f, FontWeight.Normal),     // Caption 12/16
    labelSmall = style(11f, 14f, FontWeight.Normal)       // Mini Caption
)

/** Date eyebrow style: Caption 12/16, slight letter-spacing. */
val DateEyebrow = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.5.sp
)

/** Tabular figures for dynamic numerical metrics. */
fun TextStyle.metricNumber(): TextStyle = copy(fontFeatureSettings = "tnum")
