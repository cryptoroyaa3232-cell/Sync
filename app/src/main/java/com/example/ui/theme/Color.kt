package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Material 3 Expressive Inspired — Light Palette (Clean Alabaster + Royal Indigo + Calm Teal)
val LightBg = Color(0xFFF6F8FC)
val LightBgAlt = Color(0xFFECEFF6)
val LightGlassSurface = Color(0xFFFFFFFF)
val LightGlassStrong = Color(0xFFFFFFFF)
val LightGlassBorder = Color(0xFFDFE5EF)
val LightPrimary = Color(0xFF2563EB)
val LightAccent = Color(0xFF0D9488)
val LightTertiary = Color(0xFF6D28D9)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF475569)
val LightSubtleDivider = Color(0xFFE6ECF4)

// Material 3 Expressive Inspired — Dark Palette (Deep Graphite + Luminous Sky Indigo + Teal)
val DarkBg = Color(0xFF0E1218)
val DarkBgAlt = Color(0xFF1B222C)
val DarkGlassSurface = Color(0xFF161C24)
val DarkGlassStrong = Color(0xFF1C242F)
val DarkGlassBorder = Color(0xFF293342)
val DarkPrimary = Color(0xFF7CA8FF)
val DarkAccent = Color(0xFF4FD1C5)
val DarkTertiary = Color(0xFFB79CFF)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFF94A3B8)
val DarkSubtleDivider = Color(0xFF232C3A)

// Semantic status colors
val StatusOnlineLight = Color(0xFF15803D)
val StatusOnlineDark = Color(0xFF34D399)
val StatusWarningLight = Color(0xFFB45309)
val StatusWarningDark = Color(0xFFFBBF24)
val StatusDangerLight = Color(0xFFB91C1C)
val StatusDangerDark = Color(0xFFF87171)

// Backwards-compatible aliases
val StatusOnline = StatusOnlineDark
val StatusWarning = StatusWarningDark
val StatusDanger = StatusDangerDark

@Immutable
data class GlassTokens(
    val isDark: Boolean,
    val background: Color,
    val backgroundAlt: Color,
    val glassSurface: Color,
    val glassStrong: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val primary: Color,
    val accent: Color,
    val tertiary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val online: Color,
    val warning: Color,
    val danger: Color
)

typealias FocusTokens = GlassTokens

val LightGlassTokens = GlassTokens(
    isDark = false,
    background = LightBg,
    backgroundAlt = LightBgAlt,
    glassSurface = LightGlassSurface,
    glassStrong = LightGlassStrong,
    glassBorder = LightGlassBorder,
    glassHighlight = LightGlassBorder,
    primary = LightPrimary,
    accent = LightAccent,
    tertiary = LightTertiary,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    divider = LightSubtleDivider,
    online = StatusOnlineLight,
    warning = StatusWarningLight,
    danger = StatusDangerLight
)

val DarkGlassTokens = GlassTokens(
    isDark = true,
    background = DarkBg,
    backgroundAlt = DarkBgAlt,
    glassSurface = DarkGlassSurface,
    glassStrong = DarkGlassStrong,
    glassBorder = DarkGlassBorder,
    glassHighlight = DarkGlassBorder,
    primary = DarkPrimary,
    accent = DarkAccent,
    tertiary = DarkTertiary,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    divider = DarkSubtleDivider,
    online = StatusOnlineDark,
    warning = StatusWarningDark,
    danger = StatusDangerDark
)
