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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeMode
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.PersianStrings

/**
 * Shared dynamic backdrop capture handle allowing floating chrome, sheets, and dialogs
 * to sample and dynamically blur the live rendered content beneath them (API 31+).
 */
class FocusBackdropState(val layer: GraphicsLayer) {
    var originInRoot: Offset = Offset.Zero
    var hasRecordedContent: Boolean = false
    var isRecording: Boolean = false
    var recordedWidth: Int = 0
    var recordedHeight: Int = 0
    var lastRecordUptimeMs: Long = 0L

    fun reset() {
        hasRecordedContent = false
        recordedWidth = 0
        recordedHeight = 0
        isRecording = false
        lastRecordUptimeMs = 0L
    }
}

@Composable
fun rememberFocusBackdropState(): FocusBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { FocusBackdropState(layer) }
}

val LocalGlassTokens = compositionLocalOf { DarkGlassTokens }
val LocalAppStrings = compositionLocalOf<AppStrings> { PersianStrings }
val LocalAppLanguage = compositionLocalOf { AppLanguage.FA }
val LocalReduceMotion = compositionLocalOf { false }
val LocalPerformanceMode = compositionLocalOf { com.example.domain.PerformanceMode.BALANCED }
val LocalHapticsEnabled = compositionLocalOf { true }
val LocalBlurEnabled = compositionLocalOf { true }
val LocalBackdropState = compositionLocalOf<FocusBackdropState?> { null }

private val FocusLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimarySoft,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = LightTileBg,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LightBgAlt,
    onTertiaryContainer = LightTextPrimary,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightGlassSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightBgAlt,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightTileBg,
    surfaceContainer = LightTileBg,
    surfaceContainerHigh = LightBgAlt,
    surfaceContainerHighest = LightSubtleDivider,
    outline = LightGlassBorder,
    outlineVariant = LightSubtleDivider,
    error = StatusDangerLight,
    onError = Color.White
)

private val FocusDarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF14211D),
    primaryContainer = DarkPrimarySoft,
    onPrimaryContainer = DarkTextPrimary,
    secondary = DarkAccent,
    onSecondary = Color(0xFF14211D),
    secondaryContainer = DarkTileBg,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkTertiary,
    onTertiary = Color(0xFF212121),
    tertiaryContainer = DarkBgAlt,
    onTertiaryContainer = DarkTextPrimary,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkGlassSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkBgAlt,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF1B1B1B),
    surfaceContainerLow = DarkGlassSurface,
    surfaceContainer = DarkGlassStrong,
    surfaceContainerHigh = DarkTileBg,
    surfaceContainerHighest = DarkGlassBorder,
    outline = DarkGlassBorder,
    outlineVariant = DarkSubtleDivider,
    error = StatusDangerDark,
    onError = Color(0xFF2B1414)
)

private val FocusShapes = Shapes(
    extraSmall = RoundedCornerShape(FocusRadius.sm),
    small = RoundedCornerShape(FocusRadius.pill),
    medium = RoundedCornerShape(FocusRadius.md),
    large = RoundedCornerShape(FocusRadius.xl),
    extraLarge = RoundedCornerShape(FocusRadius.hero)
)

@Composable
fun FocusSyncTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.FA,
    reduceMotion: Boolean = false,
    hapticsEnabled: Boolean = true,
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
    val colorScheme = if (useDark) FocusDarkScheme else FocusLightScheme
    val isPersian = language == AppLanguage.FA
    val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = if (isPersian) PersianStrings else EnglishStrings
    val typography = remember(isPersian) { buildFocusSyncTypography(isPersian) }

    CompositionLocalProvider(
        LocalGlassTokens provides tokens,
        LocalAppStrings provides strings,
        LocalAppLanguage provides language,
        LocalLayoutDirection provides layoutDirection,
        LocalReduceMotion provides reduceMotion,
        LocalHapticsEnabled provides hapticsEnabled,
        LocalBlurEnabled provides blurEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = FocusShapes,
            content = content
        )
    }
}
