package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Bundled real static weights for Vazirmatn (Persian) so SemiBold, Bold, and ExtraBold
 * render genuine thick strokes offline across every Android version.
 */
val VazirmatnFamily = FontFamily(
    Font(R.font.vazirmatn_400, FontWeight.Normal),
    Font(R.font.vazirmatn_500, FontWeight.Medium),
    Font(R.font.vazirmatn_600, FontWeight.SemiBold),
    Font(R.font.vazirmatn_700, FontWeight.Bold),
    Font(R.font.vazirmatn_800, FontWeight.ExtraBold)
)

/**
 * Bundled real static weights for Plus Jakarta Sans (English) paired with Vazirmatn.
 */
val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_400, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_500, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_600, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_700, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_800, FontWeight.ExtraBold)
)

fun buildFocusSyncTypography(isPersian: Boolean): Typography {
    val family = if (isPersian) VazirmatnFamily else PlusJakartaSansFamily
    // Never tighten letterSpacing on connected Persian/Arabic glyphs (tracking = 0)
    val displayTracking = if (isPersian) 0.sp else (-0.4).sp
    val headlineTracking = if (isPersian) 0.sp else (-0.2).sp
    val titleTracking = if (isPersian) 0.sp else (-0.1).sp
    val bodyTracking = 0.sp

    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 40.sp,
            lineHeight = 52.sp,
            letterSpacing = displayTracking,
            fontFeatureSettings = "tnum"
        ),
        displayMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 31.sp,
            lineHeight = 42.sp,
            letterSpacing = displayTracking,
            fontFeatureSettings = "tnum"
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp,
            lineHeight = 38.sp,
            letterSpacing = headlineTracking
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 33.sp,
            letterSpacing = headlineTracking,
            fontFeatureSettings = "tnum"
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 18.5.sp,
            lineHeight = 29.sp,
            letterSpacing = titleTracking
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 25.sp,
            letterSpacing = titleTracking
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            letterSpacing = bodyTracking
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 25.sp,
            letterSpacing = bodyTracking
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.5.sp,
            lineHeight = 22.sp,
            letterSpacing = bodyTracking
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 19.sp,
            letterSpacing = bodyTracking
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            letterSpacing = bodyTracking,
            fontFeatureSettings = "tnum"
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            letterSpacing = bodyTracking,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            letterSpacing = bodyTracking,
            fontFeatureSettings = "tnum"
        )
    )
}
