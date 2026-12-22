package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.domain.PerformanceMode
import com.example.ui.theme.DarkGlassTokens
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.LightGlassTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class VisualMotionAndThemeTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    @Test
    fun darkAndLightPalettesMatchCalmDesignTokensAndMeetContrast() {
        // Dark theme — calm charcoal + sage-teal
        assertEquals(Color(0xFF212121), DarkGlassTokens.background)
        assertEquals(Color(0xFF2B2B2B), DarkGlassTokens.glassSurface)
        assertEquals(Color(0xFF303030), DarkGlassTokens.tileSurface)
        assertEquals(Color(0xFFECECEC), DarkGlassTokens.textPrimary)
        assertEquals(Color(0xFF8ABFAE), DarkGlassTokens.primary)
        assertEquals(Color(0xFF3A3A3A), DarkGlassTokens.divider)

        // Light theme — warm natural white + calm sage
        assertEquals(Color(0xFFF7F8F5), LightGlassTokens.background)
        assertEquals(Color(0xFFFFFFFF), LightGlassTokens.glassSurface)
        assertEquals(Color(0xFF252A27), LightGlassTokens.textPrimary)
        assertEquals(Color(0xFF648F7D), LightGlassTokens.primary)
        assertEquals(Color(0xFFE7EBE7), LightGlassTokens.divider)

        // WCAG AA (>= 4.5:1) for primary body text & >= 3.0:1 for secondary text
        assertTrue(contrastRatio(DarkGlassTokens.textPrimary, DarkGlassTokens.background) >= 10f)
        assertTrue(contrastRatio(DarkGlassTokens.textSecondary, DarkGlassTokens.glassSurface) >= 4.5f)
        assertTrue(contrastRatio(LightGlassTokens.textPrimary, LightGlassTokens.background) >= 10f)
        assertTrue(contrastRatio(LightGlassTokens.textSecondary, LightGlassTokens.glassSurface) >= 4.5f)
        assertTrue(contrastRatio(DarkGlassTokens.primary, DarkGlassTokens.background) >= 4.5f)
    }

    @Test
    fun motionSystemAdaptsDurationsToAllFourModesAndReduceMotion() {
        val base = 200
        val bal = FocusMotion.durationFor(base, PerformanceMode.BALANCED, reduceMotion = false)
        val max = FocusMotion.durationFor(base, PerformanceMode.MAXIMUM_ENFORCEMENT, reduceMotion = false)
        val opt = FocusMotion.durationFor(base, PerformanceMode.OPTIMIZED, reduceMotion = false)
        val ultra = FocusMotion.durationFor(base, PerformanceMode.ULTRA_BATTERY_SAVER, reduceMotion = false)

        assertEquals(200, bal)
        assertTrue(max < bal)
        assertTrue(opt < max)
        assertEquals(0, ultra)

        // Reduce Motion always forces instant 0ms across every mode
        PerformanceMode.entries.forEach { mode ->
            assertEquals(0, FocusMotion.durationFor(base, mode, reduceMotion = true))
        }
    }
}
