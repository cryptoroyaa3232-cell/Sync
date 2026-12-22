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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.LocalGlassTokens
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
                FocusMotion.expressiveSpring(reduceMotion = false)
            } else {
                tween(durationMillis = FocusMotion.STANDARD_MS, easing = FocusMotion.liquidEase)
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
    initialScale: Float = 0.94f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    if (reduceMotion || !tier.allowsEntrances) return@composed this

    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key, tier) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = if (tier.allowsSpringBounce) {
                FocusMotion.expressiveSpring(reduceMotion = false)
            } else {
                tween(durationMillis = FocusMotion.STANDARD_MS, easing = FocusMotion.liquidEase)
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
                animationSpec = tween(durationMillis = FocusMotion.CAPSULE_MS, easing = FocusMotion.liquidEase)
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
            FocusMotion.pressSpring(reduceMotion = false)
        } else {
            tween(durationMillis = FocusMotion.FAST_MS, easing = FocusMotion.liquidEase)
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
 * Centralized haptic helper that delegates to [com.example.ui.haptics.HapticFeedbackManager]
 * so every screen respects master/category switches, intensity scaling, OS settings,
 * hardware capability, deduplication, and throttling through one unified engine.
 */
class FocusHaptics(
    private val enabled: Boolean,
    private val feedback: androidx.compose.ui.hapticfeedback.HapticFeedback,
    private val manager: com.example.ui.haptics.HapticFeedbackManager? = null
) {
    private fun emit(event: com.example.ui.haptics.HapticEvent, dedupeKey: String? = null) {
        if (!enabled) return
        if (manager != null) {
            manager.trigger(event, deduplicationKey = dedupeKey, composeFallback = feedback)
        } else {
            val type = if (event.priority <= 1) {
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
            } else {
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
            }
            feedback.performHapticFeedback(type)
        }
    }

    fun tap() = emit(com.example.ui.haptics.HapticEvent.LIGHT_TAP)

    fun tick() = emit(com.example.ui.haptics.HapticEvent.SELECTION)

    fun toggle() = emit(com.example.ui.haptics.HapticEvent.SELECTION)

    fun impact() = emit(com.example.ui.haptics.HapticEvent.MEDIUM_IMPACT)

    fun heavy() = emit(com.example.ui.haptics.HapticEvent.HEAVY_IMPACT)

    fun success(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.SUCCESS, dedupeKey)

    fun warning(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.WARNING, dedupeKey)

    fun error(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.ERROR, dedupeKey)

    fun start(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.START, dedupeKey)

    fun pause(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.PAUSE, dedupeKey)

    fun resume(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.RESUME, dedupeKey)

    fun complete(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.COMPLETE, dedupeKey)

    fun timeExhausted(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.TIME_EXHAUSTED, dedupeKey)

    fun timeGranted(dedupeKey: String? = null) = emit(com.example.ui.haptics.HapticEvent.TIME_GRANTED, dedupeKey)

    fun syncEvent(event: com.example.ui.haptics.HapticEvent, dedupeKey: String? = null) = emit(event, dedupeKey)
}

@Composable
fun rememberFocusHaptics(): FocusHaptics {
    val enabled = com.example.ui.theme.LocalHapticsEnabled.current
    val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    val manager = com.example.ui.haptics.LocalHapticFeedbackManager.current
    return remember(enabled, feedback, manager) { FocusHaptics(enabled, feedback, manager) }
}

/**
 * Soft GPU-only radial breathing glow drawn behind hero rings, lock crests, and shields.
 * Uses drawWithCache so the RadialGradient shader is allocated ONCE per size/color change,
 * NEVER per animation frame. Infinite animation runs strictly on MotionTier.FULL.
 */
fun Modifier.ambientBreathingGlow(
    color: Color,
    enabled: Boolean = true,
    radiusFactor: Float = 0.72f,
    minAlpha: Float = 0.08f,
    maxAlpha: Float = 0.24f,
    durationMs: Int = 2600
): Modifier = composed {
    if (!enabled) return@composed this
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    if (reduceMotion || tier == MotionTier.LITE) return@composed this

    val phaseState = if (tier.allowsContinuousPulse) {
        val inf = rememberInfiniteTransition(label = "ambient_glow")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow_phase"
        )
    } else {
        null
    }

    drawWithCache {
        val maxRadius = (size.minDimension * radiusFactor * 1.04f).coerceAtLeast(1f)
        val cachedBrush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = maxAlpha), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = maxRadius
        )
        onDrawBehind {
            val phase = phaseState?.value ?: 0.45f
            val alpha = ((minAlpha + (maxAlpha - minAlpha) * phase) / maxAlpha.coerceAtLeast(0.01f))
                .coerceIn(0f, 1f)
            val s = 0.90f + 0.14f * phase
            withTransform({
                scale(scaleX = s, scaleY = s, pivot = center)
            }) {
                drawCircle(
                    brush = cachedBrush,
                    radius = maxRadius,
                    center = center,
                    alpha = alpha
                )
            }
        }
    }
}

/**
 * Soft horizontal shimmer loading sweep using drawWithCache + canvas translation so the
 * LinearGradient brush is allocated ONCE per layout size instead of every frame.
 */
fun Modifier.shimmerPlaceholder(enabled: Boolean = true): Modifier = composed {
    if (!enabled) return@composed this
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    val tokens = LocalGlassTokens.current
    val base = if (tokens.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
    val highlight = if (tokens.isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.12f)
    if (reduceMotion || tier == MotionTier.LITE) {
        return@composed drawBehind { drawRect(base) }
    }
    val inf = rememberInfiniteTransition(label = "shimmer")
    val progressState = inf.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = FocusMotion.SHIMMER_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    drawWithCache {
        val w = size.width.coerceAtLeast(1f)
        val band = w * 0.7f
        val cachedBrush = Brush.linearGradient(
            colors = listOf(Color.Transparent, highlight, Color.Transparent),
            start = Offset(0f, 0f),
            end = Offset(band, size.height * 0.25f)
        )
        onDrawBehind {
            drawRect(base)
            val tx = (progressState.value - 0.35f) * w
            withTransform({ translate(left = tx, top = 0f) }) {
                drawRect(brush = cachedBrush, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(band, size.height))
            }
        }
    }
}

/**
 * Lightweight animated sync dot reflecting online/syncing/offline state with zero battery drain on LITE.
 */
@Composable
fun SyncStatusAnimatedIndicator(
    isOnline: Boolean,
    isSyncing: Boolean = false,
    pendingCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val targetColor = when {
        isSyncing -> tokens.primary
        !isOnline -> tokens.warning
        pendingCount > 0 -> tokens.accent
        else -> tokens.online
    }
    val dotColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = FocusMotion.STANDARD_MS),
        label = "sync_dot_color"
    )
    Box(
        modifier = modifier
            .size(10.dp)
            .livePulse(
                enabled = isSyncing || (isOnline && pendingCount == 0),
                minScale = if (isSyncing) 0.85f else 0.94f,
                maxScale = if (isSyncing) 1.32f else 1.15f,
                durationMs = if (isSyncing) 700 else 1500
            )
            .clip(CircleShape)
            .background(dotColor)
    )
}

/**
 * Clean rounded shimmer skeleton card for loading usage reports or app lists smoothly.
 */
@Composable
fun ShimmerCardPlaceholder(
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 84.dp
) {
    val tokens = LocalGlassTokens.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(com.example.ui.theme.FocusRadius.xl)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(tokens.tileSurface)
            .shimmerPlaceholder(true)
    )
}
