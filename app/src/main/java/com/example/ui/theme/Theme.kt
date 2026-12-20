package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeMode
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.PersianStrings

val LocalGlassTokens = compositionLocalOf { DarkGlassTokens }
val LocalAppStrings = compositionLocalOf<AppStrings> { PersianStrings }
val LocalAppLanguage = compositionLocalOf { AppLanguage.FA }
val LocalReduceMotion = compositionLocalOf { false }
val LocalBlurEnabled = compositionLocalOf { true }

private val FocusSyncLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0EAFF),
    onPrimaryContainer = Color(0xFF0F2D7A),
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = LightTertiary,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightGlassSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightBgAlt,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF1F4F8),
    surfaceContainerHigh = Color(0xFFEAEFF5),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = LightGlassBorder,
    outlineVariant = LightSubtleDivider,
    error = StatusDangerLight,
    onError = Color.White
)

private val FocusSyncDarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF081B43),
    primaryContainer = Color(0xFF1A2D52),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = DarkAccent,
    onSecondary = Color(0xFF042233),
    secondaryContainer = Color(0xFF143144),
    onSecondaryContainer = Color(0xFFCCF0FF),
    tertiary = DarkTertiary,
    onTertiary = Color(0xFF171342),
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkGlassSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkBgAlt,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF090D12),
    surfaceContainerLow = DarkGlassSurface,
    surfaceContainer = DarkGlassStrong,
    surfaceContainerHigh = Color(0xFF222A37),
    surfaceContainerHighest = Color(0xFF2A3443),
    outline = DarkGlassBorder,
    outlineVariant = DarkSubtleDivider,
    error = StatusDangerDark,
    onError = Color(0xFF330606)
)

private val FocusSyncShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun FocusSyncTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.FA,
    reduceMotion: Boolean = false,
    blurEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val tokens = if (useDark) DarkGlassTokens else LightGlassTokens
    val colorScheme = if (useDark) FocusSyncDarkScheme else FocusSyncLightScheme
    val isPersian = language == AppLanguage.FA
    val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = if (isPersian) PersianStrings else EnglishStrings

    CompositionLocalProvider(
        LocalGlassTokens provides tokens,
        LocalAppStrings provides strings,
        LocalAppLanguage provides language,
        LocalLayoutDirection provides layoutDirection,
        LocalReduceMotion provides reduceMotion,
        LocalBlurEnabled provides blurEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildFocusSyncTypography(isPersian),
            shapes = FocusSyncShapes,
            content = content
        )
    }
}
