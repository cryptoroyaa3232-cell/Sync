package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Focus Centralized Palette — Light (Frosted Daylight: Cool Mist + Specular White Glass + Royal Blue / Amber / Emerald)
val LightBg = Color(0xFFF2F5F9)
val LightBgAlt = Color(0xFFE9EEF5)
val LightGlassSurface = Color(0xFFFFFFFF)
val LightGlassStrong = Color(0xFFFFFFFF)
val LightGlassBorder = Color(0xFFE3E8F0)
val LightPrimary = Color(0xFF2563EB)
val LightAccent = Color(0xFF10B981)
val LightTertiary = Color(0xFF6366F1)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF64748B)
val LightSubtleDivider = Color(0xFFEAEEF4)

// Focus Centralized Palette — Dark (Obsidian Glass: Deep Slate + Translucent Charcoal + Luminous Blue / Amber / Mint)
val DarkBg = Color(0xFF0D1117)
val DarkBgAlt = Color(0xFF1C2330)
val DarkGlassSurface = Color(0xFF161B22)
val DarkGlassStrong = Color(0xFF1E2530)
val DarkGlassBorder = Color(0xFF2A3442)
val DarkPrimary = Color(0xFF60A5FA)
val DarkAccent = Color(0xFF34D399)
val DarkTertiary = Color(0xFFA5B4FC)
val DarkTextPrimary = Color(0xFFF1F5F9)
val DarkTextSecondary = Color(0xFF94A3B8)
val DarkSubtleDivider = Color(0xFF252E3B)

// Semantic status colors
val StatusOnlineLight = Color(0xFF059669)
val StatusOnlineDark = Color(0xFF34D399)
val StatusWarningLight = Color(0xFFD97706)
val StatusWarningDark = Color(0xFFF59E0B)
val StatusDangerLight = Color(0xFFDC2626)
val StatusDangerDark = Color(0xFFF87171)

// Backwards-compatible aliases
val StatusOnline = StatusOnlineDark
val StatusWarning = StatusWarningDark
val StatusDanger = StatusDangerDark

/**
 * Multi-tier glassmorphism surface depth levels.
 * - NONE: Opaque standard M3 surface for ultra-dense rows & settings.
 * - SUBTLE: Level 1 soft frosted card with crisp hairline border.
 * - MEDIUM: Level 2 hero/focal card with specular vertical sheen.
 * - STRONG: Level 3 floating chrome, dialogs & overlays with live backdrop blur (API 31+).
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
    // Ambient background aura tints refracted by glass layers
    val ambientPrimary: Color,
    val ambientSecondary: Color,
    val ambientTertiary: Color,
    // Core semantic roles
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
    glassHighlight = Color(0xFFFFFFFF).copy(alpha = 0.92f),
    glassSubtleFill = Color(0xFFFFFFFF).copy(alpha = 0.88f),
    glassSubtleFillBottom = Color(0xFFF8FAFC).copy(alpha = 0.84f),
    glassMediumFill = Color(0xFFFFFFFF).copy(alpha = 0.80f),
    glassMediumFillBottom = Color(0xFFF1F5FB).copy(alpha = 0.72f),
    glassStrongFill = Color(0xFFFFFFFF).copy(alpha = 0.74f),
    glassStrongFillBottom = Color(0xFFEEF3FB).copy(alpha = 0.82f),
    specularBorderTop = Color(0xFFFFFFFF).copy(alpha = 0.96f),
    specularBorderBottom = Color(0xFFCBD5E1).copy(alpha = 0.55f),
    ambientPrimary = Color(0xFF3B82F6).copy(alpha = 0.13f),
    ambientSecondary = Color(0xFF10B981).copy(alpha = 0.10f),
    ambientTertiary = Color(0xFF6366F1).copy(alpha = 0.09f),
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
    glassHighlight = Color.White.copy(alpha = 0.18f),
    glassSubtleFill = Color(0xFF161B22).copy(alpha = 0.84f),
    glassSubtleFillBottom = Color(0xFF131820).copy(alpha = 0.78f),
    glassMediumFill = Color(0xFF1D2635).copy(alpha = 0.72f),
    glassMediumFillBottom = Color(0xFF141B24).copy(alpha = 0.66f),
    glassStrongFill = Color(0xFF1E2736).copy(alpha = 0.70f),
    glassStrongFillBottom = Color(0xFF111720).copy(alpha = 0.80f),
    specularBorderTop = Color.White.copy(alpha = 0.22f),
    specularBorderBottom = Color.White.copy(alpha = 0.06f),
    ambientPrimary = Color(0xFF3B82F6).copy(alpha = 0.20f),
    ambientSecondary = Color(0xFF10B981).copy(alpha = 0.14f),
    ambientTertiary = Color(0xFF6366F1).copy(alpha = 0.16f),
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
