package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp

/**
 * Unified Design System tokens for Focus Liquid Glass.
 * Single source of truth for spacing, radii, elevation, blur depth, and spring/bezier motion.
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
    val bottomBarClearance = 128.dp
}

object FocusRadius {
    /** Nested badges, compact chips, icon boxes, progress tracks. */
    val sm = 14.dp
    /** Capsule controls: buttons, inputs, segmented items. */
    val md = 24.dp
    /** Intermediate grouped surfaces and list rows. */
    val lg = 24.dp
    /** Standard cards and content blocks. */
    val xl = 28.dp
    /** Sheets, dialogs, hero cards, and modal containers. */
    val hero = 28.dp
    /** True full-capsule pill radius for buttons, chips, badges, nav bar, and tracks. */
    val pill = 999.dp
}

object FocusElevation {
    val flat = 0.dp
    val card = 4.dp
    val glass = 8.dp
    val chrome = 16.dp
    val dialog = 20.dp
}

object FocusBlur {
    val subtle = 8.dp
    val medium = 12.dp
    val strong = 14.dp
}

object FocusMotion {
    const val FAST_MS = 120
    const val STANDARD_MS = 190
    const val CAPSULE_MS = 180
    const val EMPHASIZED_MS = 240
    const val SHIMMER_MS = 1000
    const val PRESS_SCALE = 0.975f

    /** Crisp ease-out curve for quick opacity & color transitions at 120Hz. */
    val liquidEase = CubicBezierEasing(0.20f, 0.95f, 0.30f, 1f)

    /** True high-stiffness spring tuned for zero-jank 120fps settling. */
    fun <T> standardSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.88f, stiffness = 700f)

    fun <T> expressiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.78f, stiffness = 560f)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.90f, stiffness = 1100f)

    fun <T> capsuleSlide(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.86f, stiffness = 760f)

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = FAST_MS, easing = liquidEase)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = STANDARD_MS, easing = liquidEase)

    fun <T> emphasizedTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = EMPHASIZED_MS, easing = liquidEase)
}
