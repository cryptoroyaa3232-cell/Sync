package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Focus Centralized Palette — Light (Crisp Pure White · Soft Cool Slate Cards · Charcoal Ink)
val LightBg = Color(0xFFFFFFFF)
val LightBgAlt = Color(0xFFEBF0F6)
val LightTileBg = Color(0xFFF4F6FA)
val LightGlassSurface = Color(0xFFF6F8FC)
val LightGlassStrong = Color(0xFFFFFFFF)
val LightGlassBorder = Color(0xFFE2E8F0)
val LightPrimary = Color(0xFF2563EB)
val LightPrimaryActive = Color(0xFF1D4ED8)
val LightPrimarySoft = Color(0xFFEBF2FF)
val LightAccent = Color(0xFF0EA5E9)
val LightTertiary = Color(0xFF64748B)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF475569)
val LightTextMuted = Color(0xFF64748B)
val LightSubtleDivider = Color(0xFFE2E8F0)

// Focus Centralized Palette — Dark (Refined Obsidian-Slate: Deep Navy-Black · Crisp Slate Cards · Bright Cobalt)
val DarkBg = Color(0xFF0B0E14)
val DarkBgAlt = Color(0xFF1C2330)
val DarkTileBg = Color(0xFF1C2330)
val DarkGlassSurface = Color(0xFF141922)
val DarkGlassStrong = Color(0xFF181F2B)
val DarkGlassBorder = Color(0xFF283244)
val DarkPrimary = Color(0xFF4F8EFF)
val DarkPrimaryActive = Color(0xFF3B7AF0)
val DarkPrimarySoft = Color(0xFF1A2942)
val DarkAccent = Color(0xFF38BDF8)
val DarkTertiary = Color(0xFF94A3B8)
val DarkTextPrimary = Color(0xFFF2F5FA)
val DarkTextSecondary = Color(0xFF9AA6B8)
val DarkTextMuted = Color(0xFF6F7D93)
val DarkSubtleDivider = Color(0xFF1E2634)

// Semantic status colors balanced for crisp Light & Obsidian-Slate Dark modes
val StatusOnlineLight = Color(0xFF059669)
val StatusOnlineDark = Color(0xFF34D399)
val StatusWarningLight = Color(0xFFD97706)
val StatusWarningDark = Color(0xFFFBBF24)
val StatusDangerLight = Color(0xFFDC2626)
val StatusDangerDark = Color(0xFFF87171)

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
    val primaryGradient: Brush
        get() = Brush.linearGradient(colors = listOf(primary, accent))

    val chartHighlightGradient: Brush
        get() = Brush.verticalGradient(colors = listOf(primary, accent))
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
    ambientSecondary = Color(0xFFE0F2FE),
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
    hoverBorder = LightPrimary.copy(alpha = 0.35f),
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
    glassHighlight = Color(0xFF324159),
    glassSubtleFill = DarkGlassSurface,
    glassSubtleFillBottom = DarkGlassSurface,
    glassMediumFill = DarkGlassStrong,
    glassMediumFillBottom = DarkGlassStrong,
    glassStrongFill = DarkGlassStrong,
    glassStrongFillBottom = DarkGlassStrong,
    specularBorderTop = DarkGlassBorder,
    specularBorderBottom = DarkSubtleDivider,
    ambientPrimary = DarkPrimarySoft,
    ambientSecondary = Color(0xFF132238),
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
