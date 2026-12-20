package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/**
 * Lightweight GPU-only staggered entrance animation for cards, tiles, and list sections.
 * Runs exclusively on graphicsLayer (alpha + translationY) with zero layout invalidation.
 */
fun Modifier.staggeredEntrance(
    index: Int,
    offsetYPx: Float = 26f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) return@composed this

    val progress = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        val staggerMs = (index.coerceIn(0, 8) * 32L)
        if (staggerMs > 0L) delay(staggerMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = 420f
            )
        )
    }

    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * offsetYPx
    }
}

/**
 * Crisp GPU-only scale-in pop for key hero elements and badges.
 */
fun Modifier.heroPopEntrance(
    key: Any? = Unit,
    initialScale: Float = 0.92f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) return@composed this

    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    graphicsLayer {
        val p = progress.value
        val s = initialScale + (1f - initialScale) * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f)
    }
}

/**
 * Subtle continuous breathing pulse using GPU alpha/scale only (ideal for splash logo / live dot).
 */
fun Modifier.fadeSlideTransition(
    visible: Boolean,
    offsetYPx: Float = 16f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(if (visible) 1f else 0f)
        } else {
            progress.animateTo(
                targetValue = if (visible) 1f else 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * offsetYPx
    }
}
