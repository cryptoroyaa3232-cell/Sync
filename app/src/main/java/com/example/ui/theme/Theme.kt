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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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

    fun reset() {
        hasRecordedContent = false
        recordedWidth = 0
        recordedHeight = 0
        isRecording = false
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
val LocalBlurEnabled = compositionLocalOf { true }
val LocalBackdropState = compositionLocalOf<FocusBackdropState?> { null }

private val FocusLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0EAFF),
    onPrimaryContainer = Color(0xFF0F2D7A),
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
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
    surfaceContainer = Color(0xFFF0F2F5),
    surfaceContainerHigh = Color(0xFFE8EBF0),
    surfaceContainerHighest = Color(0xFFDDE2EA),
    outline = LightGlassBorder,
    outlineVariant = LightSubtleDivider,
    error = StatusDangerLight,
    onError = Color.White
)

private val FocusDarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF062044),
    primaryContainer = Color(0xFF1A2D4A),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = DarkAccent,
    onSecondary = Color(0xFF052E1E),
    secondaryContainer = Color(0xFF123026),
    onSecondaryContainer = Color(0xFFBBF7D0),
    tertiary = DarkTertiary,
    onTertiary = Color(0xFF181548),
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkGlassSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkBgAlt,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF0A0D11),
    surfaceContainerLow = DarkGlassSurface,
    surfaceContainer = DarkGlassStrong,
    surfaceContainerHigh = Color(0xFF252D38),
    surfaceContainerHighest = Color(0xFF2E3846),
    outline = DarkGlassBorder,
    outlineVariant = DarkSubtleDivider,
    error = StatusDangerDark,
    onError = Color(0xFF330606)
)

private val FocusShapes = Shapes(
    small = RoundedCornerShape(FocusRadius.sm),
    medium = RoundedCornerShape(FocusRadius.md),
    large = RoundedCornerShape(FocusRadius.xl),
    extraLarge = RoundedCornerShape(FocusRadius.hero)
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
    val colorScheme = if (useDark) FocusDarkScheme else FocusLightScheme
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
            shapes = FocusShapes,
            content = content
        )
    }
}
