package com.teamtokito.tokito

import android.os.Build
import com.teamtokito.tokito.ui.components.FULL_QUALITY_BLUR_DP
import com.teamtokito.tokito.ui.components.MIN_GLASS_RESOLUTION_SCALE
import com.teamtokito.tokito.ui.components.glassResolutionScale
import com.teamtokito.tokito.ui.components.glassSaturation
import com.teamtokito.tokito.ui.components.isGlassSupported
import com.teamtokito.tokito.ui.theme.AccentPreset
import com.teamtokito.tokito.ui.theme.FontPreset
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.GlassEffectConfig
import com.teamtokito.tokito.ui.theme.ThemeMode
import com.teamtokito.tokito.ui.theme.TokitoThemeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassAndThemeTest {

    @Test
    fun resolutionScale_scalesLinearlyDownToMin() {
        assertEquals(1f, glassResolutionScale(0f), 0.001f)
        assertEquals(MIN_GLASS_RESOLUTION_SCALE, glassResolutionScale(FULL_QUALITY_BLUR_DP), 0.001f)
        assertEquals(MIN_GLASS_RESOLUTION_SCALE, glassResolutionScale(24f), 0.001f)
    }

    @Test
    fun saturation_mapsVibrancyCorrectly() {
        assertEquals(1.0f, glassSaturation(0f), 0.001f)
        assertEquals(1.5f, glassSaturation(1f), 0.001f)
        assertEquals(2.0f, glassSaturation(2f), 0.001f)
        assertEquals(2.0f, glassSaturation(5f), 0.001f)
    }

    @Test
    fun isGlassSupported_requiresApi31() {
        assertFalse(isGlassSupported(Build.VERSION_CODES.R))
        assertTrue(isGlassSupported(Build.VERSION_CODES.S))
        assertTrue(isGlassSupported(Build.VERSION_CODES.TIRAMISU))
    }

    @Test
    fun glassEffectConfig_respectsMasterAndPerComponentToggles() {
        val disabledMaster = GlassEffectConfig(globalEnabled = false, navBarEnabled = true)
        assertFalse(disabledMaster.isEnabledFor(GlassComponent.NAV_BAR))
        assertFalse(disabledMaster.isEnabledFor(GlassComponent.HEADER))

        val selective = GlassEffectConfig(globalEnabled = true, navBarEnabled = false, headerEnabled = true)
        assertFalse(selective.isEnabledFor(GlassComponent.NAV_BAR))
        assertTrue(selective.isEnabledFor(GlassComponent.HEADER))
    }

    @Test
    fun defaultThemeConfig_usesLogoBrandPaletteAndFloatingGlass() {
        val defaults = TokitoThemeConfig()
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
        assertEquals(AccentPreset.TOKITO_BRAND, defaults.accentPreset)
        assertEquals(1, AccentPreset.entries.size)
        assertEquals(FontPreset.INTER, defaults.fontPreset)
        assertFalse(defaults.pureBlack)
        assertTrue(defaults.glass.globalEnabled)
        assertTrue(defaults.glass.floatingNavBar)
        assertTrue(defaults.glass.translucentCards)
    }
}
