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
    const val FAST_MS = 120          // 100-160ms touch & micro feedback
    const val STANDARD_MS = 190      // 150-220ms state changes
    const val CAPSULE_MS = 200       // 180-260ms nav transitions
    const val EMPHASIZED_MS = 260    // 180-280ms cards & sections
    const val MAJOR_MS = 340         // 300-400ms max major transitions
    const val SHIMMER_MS = 1150
    const val PRESS_SCALE = 0.97f

    /** Crisp ease-out curve for quick opacity & color transitions at 60-120Hz. */
    val liquidEase = CubicBezierEasing(0.20f, 0.92f, 0.30f, 1f)

    /** High-stiffness critically-damped spring with zero excessive bounce. */
    fun <T> standardSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.88f, stiffness = 680f)

    fun <T> expressiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.82f, stiffness = 540f)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.92f, stiffness = 1050f)

    fun <T> capsuleSlide(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(dampingRatio = 0.88f, stiffness = 740f)

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = FAST_MS, easing = liquidEase)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = STANDARD_MS, easing = liquidEase)

    fun <T> emphasizedTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = EMPHASIZED_MS, easing = liquidEase)

    fun <T> majorTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = MAJOR_MS, easing = liquidEase)

    /** Calm mode-aware duration helper used across micro, navigation, data, and state transitions. */
    fun durationFor(
        baseMs: Int,
        mode: com.example.domain.PerformanceMode,
        reduceMotion: Boolean,
    ): Int = when {
        reduceMotion || mode == com.example.domain.PerformanceMode.ULTRA_BATTERY_SAVER -> 0
        mode == com.example.domain.PerformanceMode.OPTIMIZED -> (baseMs * 0.6f).toInt().coerceAtLeast(80)
        mode == com.example.domain.PerformanceMode.MAXIMUM_ENFORCEMENT -> (baseMs * 0.85f).toInt().coerceAtLeast(90)
        else -> baseMs
    }

    fun <T> microTween(
        mode: com.example.domain.PerformanceMode,
        reduceMotion: Boolean,
    ): FiniteAnimationSpec<T> {
        val ms = durationFor(FAST_MS, mode, reduceMotion)
        return if (ms <= 0) snap() else tween(durationMillis = ms, easing = liquidEase)
    }

    fun <T> navTween(
        mode: com.example.domain.PerformanceMode,
        reduceMotion: Boolean,
    ): FiniteAnimationSpec<T> {
        val ms = durationFor(CAPSULE_MS, mode, reduceMotion)
        return if (ms <= 0) snap() else tween(durationMillis = ms, easing = liquidEase)
    }

    fun <T> dataTween(
        mode: com.example.domain.PerformanceMode,
        reduceMotion: Boolean,
    ): FiniteAnimationSpec<T> {
        val ms = durationFor(STANDARD_MS, mode, reduceMotion)
        return if (ms <= 0) snap() else tween(durationMillis = ms, easing = liquidEase)
    }
}
