package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp

/**
 * Unified Material 3 Expressive Design System tokens for FocusSync.
 * Single source of truth for spacing, radii, elevation, and motion across all screens.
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
    val bar = 2.dp
    val dialog = 6.dp
}

object FocusMotion {
    const val FAST_MS = 180
    const val STANDARD_MS = 260
    const val EMPHASIZED_MS = 380

    fun <T> standardSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    fun <T> expressiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = FAST_MS)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = STANDARD_MS)
}
