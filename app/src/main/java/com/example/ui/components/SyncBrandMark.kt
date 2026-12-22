package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.domain.PerformanceMode
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/**
 * Sync's unified minimalist "Converging Streams" brand mark.
 * Two balanced streams enter from opposite corners and meet calmly at the center node.
 * Works cleanly in full-color and monochrome modes with zero per-frame object allocations.
 */
@Composable
fun SyncBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    monochrome: Boolean = false,
    tint: Color? = null,
    convergenceProgress: Float = 1f,
    contentDescription: String? = "Sync",
) {
    val tokens = LocalGlassTokens.current
    val primaryStreamColor = tint ?: tokens.primary
    val secondaryStreamColor = when {
        tint != null -> tint
        monochrome -> tokens.textPrimary
        else -> tokens.textPrimary
    }
    val nodeColor = tint ?: tokens.primary

    val upperPath = remember { Path() }
    val lowerPath = remember { Path() }
    val clamped = convergenceProgress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .size(size)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                }
            )
    ) {
        val w = this.size.width
        val h = this.size.height
        val s = minOf(w, h) / 108f
        val strokeW = (10.5f * s).coerceAtLeast(1.8f)

        // Subtle outward offset while animating convergence during launch reveal
        val drift = (1f - clamped) * (14f * s)
        val alpha = (0.2f + 0.8f * clamped).coerceIn(0f, 1f)

        upperPath.reset()
        upperPath.moveTo(22f * s - drift, 48f * s - drift * 0.4f)
        upperPath.cubicTo(
            24.5f * s - drift * 0.6f, 27.5f * s - drift * 0.3f,
            40.5f * s, 15.5f * s,
            54f * s, 18.5f * s
        )
        upperPath.cubicTo(
            69.5f * s, 21.8f * s,
            77.5f * s, 35.0f * s,
            65.5f * s, 46.5f * s
        )
        upperPath.cubicTo(
            60.5f * s, 51.0f * s,
            56.8f * s, 52.8f * s,
            54f * s, 54f * s
        )

        lowerPath.reset()
        lowerPath.moveTo(86f * s + drift, 60f * s + drift * 0.4f)
        lowerPath.cubicTo(
            83.5f * s + drift * 0.6f, 80.5f * s + drift * 0.3f,
            67.5f * s, 92.5f * s,
            54f * s, 89.5f * s
        )
        lowerPath.cubicTo(
            38.5f * s, 86.2f * s,
            30.5f * s, 73.0f * s,
            42.5f * s, 61.5f * s
        )
        lowerPath.cubicTo(
            47.5f * s, 57.0f * s,
            51.2f * s, 55.2f * s,
            54f * s, 54f * s
        )

        val strokeStyle = Stroke(
            width = strokeW,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        drawPath(path = upperPath, color = primaryStreamColor.copy(alpha = alpha), style = strokeStyle)
        drawPath(path = lowerPath, color = secondaryStreamColor.copy(alpha = alpha), style = strokeStyle)
        drawCircle(
            color = nodeColor.copy(alpha = alpha),
            radius = (9.6f * s * (0.4f + 0.6f * clamped)).coerceAtLeast(1.5f),
            center = Offset(54f * s, 54f * s),
        )
    }
}

/**
 * Non-blocking, calm launch reveal overlay (700–920ms total).
 * Never delays ready content arbitrarily, never loops, and exits instantly
 * under Reduce Motion or Ultra Battery Saver.
 */
@Composable
fun SyncLaunchRevealOverlay(
    performanceMode: PerformanceMode,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val reduceMotion = LocalReduceMotion.current
    val skipAnimation = reduceMotion || performanceMode == PerformanceMode.ULTRA_BATTERY_SAVER

    val convergence = remember { Animatable(if (skipAnimation) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(skipAnimation) {
        if (skipAnimation) {
            onFinished()
            return@LaunchedEffect
        }
        // Calm converging entrance (~520ms), brief balanced rest (~180ms), soft dissolve (~220ms)
        convergence.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (performanceMode == PerformanceMode.OPTIMIZED) 340 else 520,
                easing = FocusMotion.liquidEase,
            )
        )
        delay(if (performanceMode == PerformanceMode.OPTIMIZED) 90L else 180L)
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = if (performanceMode == PerformanceMode.OPTIMIZED) 150 else 220,
                easing = FocusMotion.liquidEase,
            )
        )
        onFinished()
    }

    if (skipAnimation) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(tokens.background)
            .testTag("sync_launch_reveal_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SyncBrandMark(
                size = 76.dp,
                convergenceProgress = convergence.value,
                contentDescription = "Sync",
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Sync",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                modifier = Modifier.graphicsLayer {
                    alpha = convergence.value.coerceIn(0f, 1f)
                },
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isFa) "تعادل خود را پیدا کنید" else "Find Your Balance",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                modifier = Modifier.graphicsLayer {
                    alpha = (convergence.value * 0.9f).coerceIn(0f, 1f)
                },
            )
        }
    }
}

/**
 * Minimal Living Balance Ring for the Dashboard.
 * Single-pass Canvas with zero idle GPU loop; updates strictly on value/mode changes.
 */
@Composable
fun LivingBalanceRing(
    progress: Float,
    color: Color,
    trackColor: Color,
    performanceMode: PerformanceMode,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val target = progress.coerceIn(0f, 1f)
    val shouldAnimate = !reduceMotion && performanceMode != PerformanceMode.ULTRA_BATTERY_SAVER
    val animatedProgress by animateFloatAsState(
        targetValue = target,
        animationSpec = if (shouldAnimate) {
            tween(
                durationMillis = when (performanceMode) {
                    PerformanceMode.MAXIMUM_ENFORCEMENT -> 260
                    PerformanceMode.BALANCED -> 420
                    PerformanceMode.OPTIMIZED -> 220
                    PerformanceMode.ULTRA_BATTERY_SAVER -> 0
                },
                easing = FocusMotion.liquidEase,
            )
        } else {
            tween(durationMillis = 0)
        },
        label = "living_balance_ring_progress",
    )
    val displayed = if (shouldAnimate) animatedProgress else target

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(
                width = (size.width - strokePx).coerceAtLeast(1f),
                height = (size.height - strokePx).coerceAtLeast(1f),
            )
            // Hairline quiet track ring
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            // Calm balance sweep arc (omits glow/particles for minimal energy use)
            if (displayed > 0.002f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * displayed,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}
