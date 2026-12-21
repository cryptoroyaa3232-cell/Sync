package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.LocalMotionTier
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MotionTier
import kotlinx.coroutines.delay

/**
 * Lightweight GPU-only staggered entrance animation for cards, tiles, and list sections.
 * Automatically adapts to LocalMotionTier (spring on FULL, crisp ease on BALANCED, instant on LITE).
 */
fun Modifier.staggeredEntrance(
    index: Int,
    offsetYPx: Float = 26f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    if (reduceMotion || !tier.allowsEntrances) return@composed this

    val progress = remember(index) { Animatable(0f) }
    LaunchedEffect(index, tier) {
        val staggerStep = if (tier == MotionTier.FULL) 34L else 20L
        val staggerMs = (index.coerceIn(0, 8) * staggerStep)
        if (staggerMs > 0L) delay(staggerMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = if (tier.allowsSpringBounce) {
                spring(dampingRatio = 0.78f, stiffness = 420f)
            } else {
                tween(durationMillis = 190, easing = FastOutSlowInEasing)
            }
        )
    }

    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * if (tier == MotionTier.FULL) offsetYPx else offsetYPx * 0.6f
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
    val tier = LocalMotionTier.current
    if (reduceMotion || !tier.allowsEntrances) return@composed this

    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key, tier) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = if (tier.allowsSpringBounce) {
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            } else {
                tween(durationMillis = 200, easing = FastOutSlowInEasing)
            }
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
 * Subtle fade + slide transition respecting LocalMotionTier.
 */
fun Modifier.fadeSlideTransition(
    visible: Boolean,
    offsetYPx: Float = 16f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible, reduceMotion, tier) {
        if (reduceMotion || !tier.allowsEntrances) {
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

/**
 * Continuous GPU-only breathing pulse for live online/sync indicators.
 * Automatically disabled on BALANCED and LITE tiers to protect battery and frame pacing.
 */
fun Modifier.livePulse(
    enabled: Boolean = true,
    minScale: Float = 0.92f,
    maxScale: Float = 1.18f,
    minAlpha: Float = 0.55f,
    durationMs: Int = 1200
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    if (!enabled || reduceMotion || !tier.allowsContinuousPulse) return@composed this

    val inf = rememberInfiniteTransition(label = "live_pulse")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_phase"
    )
    graphicsLayer {
        val s = minScale + (maxScale - minScale) * phase
        scaleX = s
        scaleY = s
        alpha = minAlpha + (1f - minAlpha) * phase
    }
}

/**
 * Subtle tactile press-scale feedback driven purely on graphicsLayer.
 */
fun Modifier.pressScaleFeedback(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    if (reduceMotion || !tier.allowsEntrances) return@composed this

    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (tier.allowsSpringBounce) {
            spring(dampingRatio = 0.72f, stiffness = 560f)
        } else {
            tween(durationMillis = 120)
        },
        label = "press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Tier-aware animated counter for hero metrics and dashboard numbers.
 */
@Composable
fun rememberAnimatedCount(target: Int, durationMs: Int = 550): Int {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    if (reduceMotion || !tier.allowsCounters) return target
    val value by animateIntAsState(
        targetValue = target,
        animationSpec = tween(
            durationMillis = if (tier == MotionTier.FULL) durationMs else (durationMs * 0.65f).toInt(),
            easing = FastOutSlowInEasing
        ),
        label = "animated_count"
    )
    return value
}

/**
 * Tier-aware animated progress float for rings and usage bars.
 */
@Composable
fun rememberAnimatedProgress(target: Float, durationMs: Int = 620): Float {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    val clamped = target.coerceIn(0f, 1f)
    if (reduceMotion || !tier.allowsCounters) return clamped
    val value by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (tier.allowsSpringBounce) {
            spring(dampingRatio = 0.84f, stiffness = 210f)
        } else {
            tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
        },
        label = "animated_progress"
    )
    return value
}

/**
 * Centralized haptic helper that honors the user's hapticsEnabled preference.
 */
class FocusHaptics(
    private val enabled: Boolean,
    private val feedback: androidx.compose.ui.hapticfeedback.HapticFeedback
) {
    fun tap() {
        if (enabled) feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }

    fun tick() {
        if (enabled) feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }

    fun toggle() {
        if (enabled) feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }

    fun success() {
        if (enabled) feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }

    fun error() {
        if (enabled) feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberFocusHaptics(): FocusHaptics {
    val enabled = com.example.ui.theme.LocalHapticsEnabled.current
    val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    return remember(enabled, feedback) { FocusHaptics(enabled, feedback) }
}

/**
 * Soft GPU-only radial breathing glow drawn behind hero rings, lock crests, and shields.
 * Automatically renders a subtle static halo (or no-op) when reduceMotion is active or tier is LITE.
 */
fun Modifier.ambientBreathingGlow(
    color: androidx.compose.ui.graphics.Color,
    enabled: Boolean = true,
    radiusFactor: Float = 0.72f,
    minAlpha: Float = 0.08f,
    maxAlpha: Float = 0.24f,
    durationMs: Int = 2600
): Modifier = composed {
    if (!enabled) return@composed this
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    val animate = !reduceMotion && tier != MotionTier.LITE

    val phase = if (animate) {
        val inf = rememberInfiniteTransition(label = "ambient_glow")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow_phase"
        ).value
    } else {
        0.4f
    }

    drawBehind {
        val radius = (size.minDimension * radiusFactor) * (0.94f + 0.10f * phase)
        if (radius > 1f) {
            val alpha = minAlpha + (maxAlpha - minAlpha) * phase
            drawCircle(
                brush = androidx.compose.ui.graphics.Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), androidx.compose.ui.graphics.Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }
    }
}

/**
 * Soft horizontal shimmer loading sweep for skeleton placeholders.
 */
fun Modifier.shimmerPlaceholder(enabled: Boolean = true): Modifier = composed {
    if (!enabled) return@composed this
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    val tokens = com.example.ui.theme.LocalGlassTokens.current
    val base = if (tokens.isDark) {
        androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f)
    } else {
        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.06f)
    }
    val highlight = if (tokens.isDark) {
        androidx.compose.ui.graphics.Color.White.copy(alpha = 0.15f)
    } else {
        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.12f)
    }
    if (reduceMotion || tier == MotionTier.LITE) {
        return@composed drawBehind { drawRect(base) }
    }
    val inf = rememberInfiniteTransition(label = "shimmer")
    val progress by inf.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    drawBehind {
        val w = size.width.coerceAtLeast(1f)
        val startX = w * (progress - 0.35f)
        val endX = w * (progress + 0.35f)
        drawRect(
            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = androidx.compose.ui.geometry.Offset(startX, 0f),
                end = androidx.compose.ui.geometry.Offset(endX, size.height * 0.25f)
            )
        )
    }
}

/**
 * Clean rounded shimmer skeleton card for loading usage reports or app lists smoothly.
 */
@Composable
fun ShimmerCardPlaceholder(
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(84f)
) {
    val tokens = com.example.ui.theme.LocalGlassTokens.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(com.example.ui.theme.FocusRadius.xl)
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(tokens.tileSurface)
            .shimmerPlaceholder(true)
    )
}
