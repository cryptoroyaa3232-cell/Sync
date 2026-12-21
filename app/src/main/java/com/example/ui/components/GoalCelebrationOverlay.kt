package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class CelebrationEvent(
    val id: Long = System.currentTimeMillis(),
    val titleFa: String,
    val titleEn: String,
    val subtitleFa: String,
    val subtitleEn: String,
    val streakDays: Long = 0L,
    val isDailyGoalReached: Boolean = false
)

private data class SparkParticle(
    val angleRad: Float,
    val speed: Float,
    val sizeDp: Float,
    val colorIndex: Int,
    val rotationSeed: Float,
    val isCircle: Boolean
)

/**
 * Lightweight GPU-only confetti/spark celebration overlay triggered when a focus session finishes
 * or the daily focus goal reaches 100%. Tap anywhere to dismiss or wait for auto-dismiss.
 */
@Composable
fun GoalCelebrationOverlay(
    event: CelebrationEvent?,
    isFa: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val haptics = rememberFocusHaptics()

    val palette = remember(tokens.primary, tokens.online, tokens.warning, tokens.accent) {
        listOf(tokens.primary, tokens.online, tokens.warning, tokens.accent, Color(0xFFFF7A90))
    }

    val particles = remember(event?.id) {
        val rng = Random((event?.id ?: 0L).toInt())
        List(34) {
            SparkParticle(
                angleRad = (rng.nextFloat() * 2f * PI.toFloat()),
                speed = 0.45f + rng.nextFloat() * 0.85f,
                sizeDp = 5f + rng.nextFloat() * 6f,
                colorIndex = rng.nextInt(5),
                rotationSeed = rng.nextFloat() * 360f,
                isCircle = rng.nextBoolean()
            )
        }
    }

    val burst = remember(event?.id) { Animatable(0f) }

    LaunchedEffect(event?.id) {
        if (event != null) {
            haptics.success()
            if (reduceMotion) {
                burst.snapTo(1f)
                delay(2800L)
            } else {
                burst.snapTo(0f)
                burst.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing)
                )
                delay(2500L)
            }
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(tween(220)) + scaleIn(tween(280), initialScale = 0.90f),
        exit = fadeOut(tween(220)) + scaleOut(tween(200), targetScale = 0.94f),
        modifier = modifier
    ) {
        if (event != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("goal_celebration_overlay"),
                contentAlignment = Alignment.Center
            ) {
                if (!reduceMotion) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val t = burst.value
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxDist = size.minDimension * 0.48f
                        val alpha = (1f - t * t).coerceIn(0f, 1f)
                        particles.forEach { p ->
                            val dist = maxDist * p.speed * t
                            val gravity = size.height * 0.16f * (t * t)
                            val px = cx + cos(p.angleRad) * dist
                            val py = cy + sin(p.angleRad) * dist + gravity
                            val s = p.sizeDp.dp.toPx() * (1f - 0.35f * t)
                            val color = palette[p.colorIndex].copy(alpha = alpha)
                            if (p.isCircle) {
                                drawCircle(color = color, radius = s * 0.55f, center = Offset(px, py))
                            } else {
                                rotate(degrees = p.rotationSeed + t * 240f, pivot = Offset(px, py)) {
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(px - s, py - s * 0.45f),
                                        size = Size(s * 2f, s * 0.9f),
                                        cornerRadius = CornerRadius(s * 0.25f, s * 0.25f)
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(FocusRadius.hero),
                    color = tokens.glassSurface,
                    border = BorderStroke(
                        1.5.dp,
                        if (event.isDailyGoalReached) tokens.warning.copy(alpha = 0.55f)
                        else tokens.online.copy(alpha = 0.50f)
                    ),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .widthIn(max = 340.dp)
                        .ambientBreathingGlow(
                            color = if (event.isDailyGoalReached) tokens.warning else tokens.online,
                            enabled = true,
                            radiusFactor = 0.85f,
                            minAlpha = 0.12f,
                            maxAlpha = 0.28f
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (event.isDailyGoalReached) tokens.warning.copy(alpha = 0.16f)
                            else tokens.online.copy(alpha = 0.16f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (event.isDailyGoalReached) Icons.Rounded.LocalFireDepartment
                                    else Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = if (event.isDailyGoalReached) tokens.warning else tokens.online,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isFa) event.titleFa else event.titleEn,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isFa) event.subtitleFa else event.subtitleEn,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (event.streakDays > 0L) {
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.pill),
                                color = tokens.warning.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (isFa) "🔥 استریک فعلی: ${event.streakDays} روز"
                                    else "🔥 Current streak: ${event.streakDays} days",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.warning,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isFa) "برای ادامه لمس کنید" else "Tap anywhere to continue",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                }
            }
        }
    }
}
