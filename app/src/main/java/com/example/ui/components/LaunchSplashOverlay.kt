package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PerformanceMode
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/**
 * Single unified calm launch splash using Sync's converging-streams brand mark.
 * Non-blocking, zero expanding glow/ring loops, and skips instantly under Reduce Motion
 * or Ultra Battery Saver.
 */
@Composable
fun LaunchSplashOverlay(
    readyToDismiss: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    performanceMode: PerformanceMode = LocalPerformanceMode.current,
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val reduceMotion = LocalReduceMotion.current
    val tier = com.example.ui.theme.LocalMotionTier.current
    val skipAnimation = reduceMotion ||
        tier == com.example.ui.theme.MotionTier.LITE ||
        performanceMode == PerformanceMode.ULTRA_BATTERY_SAVER ||
        performanceMode == PerformanceMode.OPTIMIZED

    val convergence = remember { Animatable(if (skipAnimation) 1f else 0f) }
    val exitAlpha = remember { Animatable(1f) }

    LaunchedEffect(skipAnimation) {
        if (skipAnimation) return@LaunchedEffect
        val enterMs = FocusMotion.durationFor(220, performanceMode, reduceMotion = false)
        convergence.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = enterMs.coerceAtLeast(100), easing = FocusMotion.liquidEase),
        )
    }

    LaunchedEffect(readyToDismiss, skipAnimation) {
        if (!readyToDismiss) return@LaunchedEffect
        if (skipAnimation) {
            onFinished()
            return@LaunchedEffect
        }
        val exitMs = FocusMotion.durationFor(120, performanceMode, reduceMotion = false)
        exitAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = exitMs.coerceAtLeast(60), easing = FocusMotion.liquidEase),
        )
        onFinished()
    }

    if (skipAnimation && readyToDismiss) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(tokens.background)
            .testTag("launch_splash_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SyncBrandMark(
                size = 76.dp,
                convergenceProgress = convergence.value,
                contentDescription = strings.appName,
            )

            Spacer(Modifier.height(14.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    val t = convergence.value.coerceIn(0f, 1f)
                    alpha = t
                    translationY = (1f - t) * 14f
                },
            ) {
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                )
            }
        }
    }
}
