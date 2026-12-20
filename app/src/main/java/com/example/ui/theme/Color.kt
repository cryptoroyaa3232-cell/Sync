package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Focus Centralized Palette — Light (Warm Neutral: Cream · Warm Stone · Charcoal Ink)
val LightBg = Color(0xFFF6F4EF)
val LightBgAlt = Color(0xFFE9E4DC)
val LightTileBg = Color(0xFFEFECE6)
val LightGlassSurface = Color(0xFFFFFFFF)
val LightGlassStrong = Color(0xFFFAF8F4)
val LightGlassBorder = Color(0xFFE5E0D7)
val LightPrimary = Color(0xFF24221F)
val LightPrimaryActive = Color(0xFF1A1816)
val LightPrimarySoft = Color(0xFFEAE6DF)
val LightAccent = Color(0xFF6B655D)
val LightTertiary = Color(0xFF8B847A)
val LightTextPrimary = Color(0xFF1C1B19)
val LightTextSecondary = Color(0xFF57534E)
val LightTextMuted = Color(0xFF78716C)
val LightSubtleDivider = Color(0xFFEAE5DC)

// Focus Centralized Palette — Dark (Warm Graphite: Espresso Charcoal · Warm Taupe · Ivory)
val DarkBg = Color(0xFF141311)
val DarkBgAlt = Color(0xFF262420)
val DarkTileBg = Color(0xFF262420)
val DarkGlassSurface = Color(0xFF1E1D1A)
val DarkGlassStrong = Color(0xFF24221E)
val DarkGlassBorder = Color(0xFF2E2C27)
val DarkPrimary = Color(0xFFF2EFE9)
val DarkPrimaryActive = Color(0xFFE6E1D8)
val DarkPrimarySoft = Color(0xFF2A2823)
val DarkAccent = Color(0xFFB0A99F)
val DarkTertiary = Color(0xFF8A8379)
val DarkTextPrimary = Color(0xFFF5F2EC)
val DarkTextSecondary = Color(0xFFB5AFA6)
val DarkTextMuted = Color(0xFF857F76)
val DarkSubtleDivider = Color(0xFF2A2824)

// Muted, warm-harmonized semantic status colors
val StatusOnlineLight = Color(0xFF3F7D58)
val StatusOnlineDark = Color(0xFF68A87E)
val StatusWarningLight = Color(0xFFB7791F)
val StatusWarningDark = Color(0xFFD9A441)
val StatusDangerLight = Color(0xFFB84A3E)
val StatusDangerDark = Color(0xFFD97265)

// Backwards-compatible aliases
val StatusOnline = StatusOnlineDark
val StatusWarning = StatusWarningDark
val StatusDanger = StatusDangerDark

/**
 * Multi-tier frosted warm-neutral surface depth levels.
 * - NONE: Solid warm card surface.
 * - SUBTLE: Soft frosted card with crisp hairline border.
 * - MEDIUM: Focal/hero card with gentle warm highlight.
 * - STRONG: Floating chrome, dialogs & overlays with live backdrop blur (API 31+).
 */
enum class GlassTier {
    NONE,
    SUBTLE,
    MEDIUM,
    STRONG
}

@Immutable
data class GlassTokens(
    val isDark: Boolean,
    val background: Color,
    val backgroundAlt: Color,
    val tileSurface: Color,
    val glassSurface: Color,
    val glassStrong: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    // Tiered frosted surface fills
    val glassSubtleFill: Color,
    val glassSubtleFillBottom: Color,
    val glassMediumFill: Color,
    val glassMediumFillBottom: Color,
    val glassStrongFill: Color,
    val glassStrongFillBottom: Color,
    // Specular rim gradient stops
    val specularBorderTop: Color,
    val specularBorderBottom: Color,
    // Ultra-subtle warm atmospheric tints
    val ambientPrimary: Color,
    val ambientSecondary: Color,
    val ambientTertiary: Color,
    // Core semantic roles
    val primary: Color,
    val primaryActive: Color,
    val primarySoft: Color,
    val accent: Color,
    val tertiary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val online: Color,
    val warning: Color,
    val danger: Color,
    val hoverBorder: Color,
    val trackColor: Color
) {
    val primaryGradient: Brush
        get() = Brush.linearGradient(
            colors = listOf(primary, accent)
        )

    val chartHighlightGradient: Brush
        get() = Brush.verticalGradient(
            colors = listOf(primary, accent)
        )
}

typealias FocusTokens = GlassTokens

val LightGlassTokens = GlassTokens(
    isDark = false,
    background = LightBg,
    backgroundAlt = LightBgAlt,
    tileSurface = LightTileBg,
    glassSurface = LightGlassSurface,
    glassStrong = LightGlassStrong,
    glassBorder = LightGlassBorder,
    glassHighlight = Color(0xFFFFFFFF).copy(alpha = 0.94f),
    glassSubtleFill = Color(0xFFFFFFFF).copy(alpha = 0.92f),
    glassSubtleFillBottom = Color(0xFFFAF8F4).copy(alpha = 0.88f),
    glassMediumFill = Color(0xFFFFFFFF).copy(alpha = 0.88f),
    glassMediumFillBottom = Color(0xFFF6F4EF).copy(alpha = 0.82f),
    glassStrongFill = Color(0xFFFFFFFF).copy(alpha = 0.80f),
    glassStrongFillBottom = Color(0xFFF4F1EB).copy(alpha = 0.84f),
    specularBorderTop = Color(0xFFFFFFFF).copy(alpha = 0.95f),
    specularBorderBottom = LightGlassBorder.copy(alpha = 0.90f),
    ambientPrimary = Color(0xFFE8E1D5).copy(alpha = 0.42f),
    ambientSecondary = Color(0xFFDFD8CC).copy(alpha = 0.34f),
    ambientTertiary = Color(0xFFEBE6DC).copy(alpha = 0.28f),
    primary = LightPrimary,
    primaryActive = LightPrimaryActive,
    primarySoft = LightPrimarySoft,
    accent = LightAccent,
    tertiary = LightTertiary,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    divider = LightSubtleDivider,
    online = StatusOnlineLight,
    warning = StatusWarningLight,
    danger = StatusDangerLight,
    hoverBorder = LightPrimary.copy(alpha = 0.26f),
    trackColor = LightBgAlt
)

val DarkGlassTokens = GlassTokens(
    isDark = true,
    background = DarkBg,
    backgroundAlt = DarkBgAlt,
    tileSurface = DarkTileBg,
    glassSurface = DarkGlassSurface,
    glassStrong = DarkGlassStrong,
    glassBorder = DarkGlassBorder,
    glassHighlight = Color(0xFFF5F2EC).copy(alpha = 0.10f),
    glassSubtleFill = Color(0xFF1E1D1A).copy(alpha = 0.92f),
    glassSubtleFillBottom = Color(0xFF1B1A17).copy(alpha = 0.88f),
    glassMediumFill = Color(0xFF23211E).copy(alpha = 0.86f),
    glassMediumFillBottom = Color(0xFF1C1B18).copy(alpha = 0.80f),
    glassStrongFill = Color(0xFF1F1E1B).copy(alpha = 0.80f),
    glassStrongFillBottom = Color(0xFF262420).copy(alpha = 0.84f),
    specularBorderTop = Color(0xFFF5F2EC).copy(alpha = 0.12f),
    specularBorderBottom = DarkGlassBorder.copy(alpha = 0.80f),
    ambientPrimary = Color(0xFF2E2A23).copy(alpha = 0.36f),
    ambientSecondary = Color(0xFF26231D).copy(alpha = 0.30f),
    ambientTertiary = Color(0xFF211F1B).copy(alpha = 0.24f),
    primary = DarkPrimary,
    primaryActive = DarkPrimaryActive,
    primarySoft = DarkPrimarySoft,
    accent = DarkAccent,
    tertiary = DarkTertiary,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    divider = DarkSubtleDivider,
    online = StatusOnlineDark,
    warning = StatusWarningDark,
    danger = StatusDangerDark,
    hoverBorder = DarkPrimary.copy(alpha = 0.30f),
    trackColor = DarkBgAlt
)
