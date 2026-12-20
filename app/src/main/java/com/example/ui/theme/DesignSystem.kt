package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp

/**
 * Unified Design System tokens for Focus.
 * Single source of truth for spacing, radii, elevation, blur depth, and spring motion.
 */
object FocusSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val screenHorizontal = 16.dp
    val screenVertical = 12.dp
    val sectionGap = 16.dp
    val bottomBarClearance = 104.dp
}

object FocusRadius {
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val hero = 28.dp
    val pill = 999.dp
}

object FocusElevation {
    val flat = 0.dp
    val card = 0.dp
    val glass = 6.dp
    val chrome = 14.dp
    val dialog = 18.dp
}

object FocusBlur {
    val subtle = 10.dp
    val medium = 18.dp
    val strong = 26.dp
}

object FocusMotion {
    const val FAST_MS = 180
    const val STANDARD_MS = 260
    const val EMPHASIZED_MS = 380
    const val SHIMMER_MS = 1200
    const val PRESS_SCALE = 0.975f

    fun <T> standardSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    fun <T> expressiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh)

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = FAST_MS)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = STANDARD_MS)

    fun <T> emphasizedTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = EMPHASIZED_MS)
}
