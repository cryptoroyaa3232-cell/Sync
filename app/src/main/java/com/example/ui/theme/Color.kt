package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Sync "Balance in Motion" Palette — Light (Warm Natural White · Soft Hairlines · Calm Sage)
val LightBg = Color(0xFFF7F8F5)
val LightBgAlt = Color(0xFFEEF1EC)
val LightTileBg = Color(0xFFF2F4F0)
val LightGlassSurface = Color(0xFFFFFFFF)
val LightGlassStrong = Color(0xFFFFFFFF)
val LightGlassBorder = Color(0xFFE7EBE7)
val LightPrimary = Color(0xFF648F7D)
val LightPrimaryActive = Color(0xFF527968)
val LightPrimarySoft = Color(0xFFE6EFEA)
val LightAccent = Color(0xFF8DB5A1)
val LightTertiary = Color(0xFF6F7771)
val LightTextPrimary = Color(0xFF252A27)
val LightTextSecondary = Color(0xFF6F7771)
val LightTextMuted = Color(0xFF929A94)
val LightSubtleDivider = Color(0xFFE7EBE7)

// Sync "Balance in Motion" Palette — Dark (Calm Charcoal inspired by ChatGPT dark UI · Sage-Teal Accent)
val DarkBg = Color(0xFF212121)
val DarkBgAlt = Color(0xFF2B2B2B)
val DarkTileBg = Color(0xFF303030)
val DarkGlassSurface = Color(0xFF2B2B2B)
val DarkGlassStrong = Color(0xFF303030)
val DarkGlassBorder = Color(0xFF3A3A3A)
val DarkPrimary = Color(0xFF8ABFAE)
val DarkPrimaryActive = Color(0xFF739E91)
val DarkPrimarySoft = Color(0xFF2A3B36)
val DarkAccent = Color(0xFF739E91)
val DarkTertiary = Color(0xFFA1A1AA)
val DarkTextPrimary = Color(0xFFECECEC)
val DarkTextSecondary = Color(0xFFA1A1AA)
val DarkTextMuted = Color(0xFF71717A)
val DarkSubtleDivider = Color(0xFF3A3A3A)

// Semantic status colors balanced for readability on Light & Calm Charcoal Dark modes
val StatusOnlineLight = Color(0xFF4E8A6E)
val StatusOnlineDark = Color(0xFF81B89A)
val StatusWarningLight = Color(0xFFB5893D)
val StatusWarningDark = Color(0xFFD6B77A)
val StatusDangerLight = Color(0xFFC25E5E)
val StatusDangerDark = Color(0xFFD98787)

// Backwards-compatible aliases
val StatusOnline = StatusOnlineDark
val StatusWarning = StatusWarningDark
val StatusDanger = StatusDangerDark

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
    val glassSubtleFill: Color,
    val glassSubtleFillBottom: Color,
    val glassMediumFill: Color,
    val glassMediumFillBottom: Color,
    val glassStrongFill: Color,
    val glassStrongFillBottom: Color,
    val specularBorderTop: Color,
    val specularBorderBottom: Color,
    val ambientPrimary: Color,
    val ambientSecondary: Color,
    val ambientTertiary: Color,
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
    // Solid-tone calm brushes (minimalist — no flashy multi-stop gradients)
    val primaryGradient: Brush = Brush.linearGradient(colors = listOf(primary, primary))
    val chartHighlightGradient: Brush = Brush.verticalGradient(colors = listOf(primary, accent))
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
    glassHighlight = Color(0xFFFFFFFF),
    glassSubtleFill = LightGlassSurface,
    glassSubtleFillBottom = LightGlassSurface,
    glassMediumFill = LightTileBg,
    glassMediumFillBottom = LightTileBg,
    glassStrongFill = LightGlassStrong,
    glassStrongFillBottom = LightGlassStrong,
    specularBorderTop = LightGlassBorder,
    specularBorderBottom = LightGlassBorder,
    ambientPrimary = LightPrimarySoft,
    ambientSecondary = LightBgAlt,
    ambientTertiary = LightBgAlt,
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
    hoverBorder = LightPrimary.copy(alpha = 0.40f),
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
    glassHighlight = Color(0xFF3A3A3A),
    glassSubtleFill = DarkGlassSurface,
    glassSubtleFillBottom = DarkGlassSurface,
    glassMediumFill = DarkGlassStrong,
    glassMediumFillBottom = DarkGlassStrong,
    glassStrongFill = DarkGlassStrong,
    glassStrongFillBottom = DarkGlassStrong,
    specularBorderTop = DarkGlassBorder,
    specularBorderBottom = DarkSubtleDivider,
    ambientPrimary = DarkPrimarySoft,
    ambientSecondary = DarkBgAlt,
    ambientTertiary = DarkBgAlt,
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
    hoverBorder = DarkPrimary.copy(alpha = 0.45f),
    trackColor = DarkBgAlt
)
