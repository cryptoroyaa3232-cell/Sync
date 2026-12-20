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
    val sm = 10.dp
    /** Unified Apple-curved controls: buttons, inputs, segmented items, KPI tiles. */
    val md = 14.dp
    /** Intermediate grouped surfaces and list rows. */
    val lg = 16.dp
    /** Standard cards and content blocks. */
    val xl = 20.dp
    /** Sheets, dialogs, floating nav bar, and modal containers. */
    val hero = 24.dp
    /** Semantic alias mapping legacy pill usages to the unified Apple button/chip curve. */
    val pill = 14.dp
}

object FocusElevation {
    val flat = 0.dp
    val card = 4.dp
    val glass = 8.dp
    val chrome = 16.dp
    val dialog = 20.dp
}

object FocusBlur {
    val subtle = 10.dp
    val medium = 18.dp
    val strong = 28.dp
}

object FocusMotion {
    const val FAST_MS = 180
    const val STANDARD_MS = 280
    const val CAPSULE_MS = 290
    const val EMPHASIZED_MS = 360
    const val SHIMMER_MS = 1200
    const val PRESS_SCALE = 0.985f

    /** Matches cubic-bezier(0.22, 1, 0.36, 1) tactile spring curve. */
    val liquidEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> standardSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = STANDARD_MS, easing = liquidEase)

    fun <T> expressiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = FAST_MS, easing = liquidEase)

    fun <T> capsuleSlide(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = CAPSULE_MS, easing = liquidEase)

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
