package com.teamtokito.tokito

import android.content.ContextWrapper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.teamtokito.tokito.ui.theme.*
import org.junit.Test

class ContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
    }

    private fun readable(a: Color, b: Color, label: String = "") {
        val ratio = contrast(a, b)
        check(ratio >= 4.5f) { "$label ($a on $b) contrast=${"%.2f".format(ratio)} < 4.5" }
    }

    @Test
    fun readableTextAndActions() {
        for (theme in listOf(LightTokitoColors, DarkTokitoColors)) {
            val modeLabel = if (theme.isDark) "Dark" else "Light"
            for ((name, fg) in listOf(
                "textHigh" to theme.textHigh,
                "textMid" to theme.textMid,
                "textLow" to theme.textLow,
                "accentText" to theme.accentText,
                "danger" to theme.danger,
                "success" to theme.success,
                "warning" to theme.warning
            )) {
                for (bg in listOf(theme.background, theme.surface, theme.surfaceRaised)) {
                    readable(fg, bg, "$modeLabel $name")
                }
            }
            readable(theme.onAccent, theme.accentFill, "$modeLabel onAccent/accentFill")
        }
    }

    @Test
    fun brandPresetMeetsContrastAcrossModes() {
        val stubContext = ContextWrapper(null)
        for (preset in AccentPreset.entries) {
            for ((dark, pureBlack) in listOf(false to false, true to false, true to true)) {
                val cfg = TokitoThemeConfig(accentPreset = preset, pureBlack = pureBlack)
                val theme = resolveTokitoColors(dark, cfg, stubContext)
                readable(theme.onAccent, theme.accentFill, "${preset.name} dark=$dark onAccent/accentFill")
                for (bg in listOf(theme.background, theme.surface, theme.surfaceRaised)) {
                    readable(theme.accentText, bg, "${preset.name} dark=$dark black=$pureBlack accentText")
                    readable(theme.textHigh, bg, "${preset.name} dark=$dark black=$pureBlack textHigh")
                    readable(theme.textMid, bg, "${preset.name} dark=$dark black=$pureBlack textMid")
                }
            }
        }
    }
}
