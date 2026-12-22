package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FocusBackdropState
import com.example.ui.theme.FocusBlur
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.GlassRenderingMode
import com.example.ui.theme.GlassTier
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalBackdropState
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalGlassRenderingMode
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalMotionTier
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MotionTier

/**
 * Lightweight pass-through modifier avoiding expensive offscreen GraphicsLayer recording.
 */
fun Modifier.backdropSource(
    backdropState: FocusBackdropState,
    enabled: Boolean,
    pauseRecording: Boolean = false
): Modifier = this

/**
 * Intentionally empty — Adaptive Tinted Surfaces replace heavy real-time RenderEffect blur
 * to guarantee smooth 60/120Hz scrolling without GPU stall frames.
 */
@Composable
fun DynamicBlurBackdrop(
    blurRadius: Dp = FocusBlur.strong,
    modifier: Modifier = Modifier,
    enabled: Boolean = LocalBlurEnabled.current,
    backdropState: FocusBackdropState? = LocalBackdropState.current
) = Unit

/**
 * Unified GPU-only tactile press scale modifier calibrated to FocusMotion and MotionTier.
 */
fun Modifier.pressableScale(
    interactionSource: MutableInteractionSource,
    reduceMotion: Boolean,
    targetScale: Float = FocusMotion.PRESS_SCALE
): Modifier = if (reduceMotion) this else pressScaleFeedback(interactionSource, targetScale)

/**
 * Zero-gradient SolidColor fill brush for crisp high-contrast surfaces.
 */
fun glassFillBrush(tokens: GlassTokens, tier: GlassTier): Brush {
    val solid = when (tier) {
        GlassTier.NONE, GlassTier.SUBTLE -> tokens.glassSurface
        GlassTier.MEDIUM -> tokens.tileSurface
        GlassTier.STRONG -> tokens.glassStrongFill
    }
    return SolidColor(solid)
}

/**
 * Zero-gradient crisp hairline border brush.
 */
fun specularBorderBrush(tokens: GlassTokens, accentBorderColor: Color? = null): Brush =
    SolidColor(accentBorderColor ?: tokens.glassBorder)

/**
 * Lightweight flat background canvas (eliminates 3 full-screen radial gradient passes per frame).
 */
@Composable
fun GlassAmbientCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background),
        content = content
    )
}

/**
 * Adaptive layered card surface:
 * - ADAPTIVE_TINT (FULL/BALANCED tiers): refined tinted glass fill + crisp highlight rim, zero blur stalls.
 * - FLAT_SOLID (LITE/ReduceMotion/PowerSaver/Thermal): flat solid surface + simple hairline border.
 */
@Composable
fun GlassCardSurface(
    modifier: Modifier = Modifier,
    tier: GlassTier = GlassTier.SUBTLE,
    cornerRadius: Dp = FocusRadius.xl,
    contentPadding: Dp = 16.dp,
    accentBorderColor: Color? = null,
    enableBackdropBlur: Boolean = false,
    blurRadius: Dp = FocusBlur.medium,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val renderingMode = LocalGlassRenderingMode.current
    val shape: Shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val baseFill = when (tier) {
        GlassTier.NONE, GlassTier.SUBTLE -> tokens.glassSurface
        GlassTier.MEDIUM -> tokens.tileSurface
        GlassTier.STRONG -> tokens.glassStrongFill
    }
    val fillColor = remember(renderingMode, tokens, tier, baseFill) {
        if (renderingMode == GlassRenderingMode.ADAPTIVE_TINT && tier != GlassTier.NONE) {
            val tintAlpha = when (tier) {
                GlassTier.SUBTLE -> if (tokens.isDark) 0.045f else 0.025f
                GlassTier.MEDIUM -> if (tokens.isDark) 0.075f else 0.04f
                GlassTier.STRONG -> if (tokens.isDark) 0.11f else 0.055f
                GlassTier.NONE -> 0f
            }
            tokens.primary.copy(alpha = tintAlpha).compositeOver(baseFill)
        } else {
            baseFill
        }
    }
    val borderColor = remember(renderingMode, tokens, accentBorderColor, tier) {
        when {
            accentBorderColor != null -> accentBorderColor
            renderingMode == GlassRenderingMode.ADAPTIVE_TINT && tier != GlassTier.NONE -> {
                val rimAlpha = if (tokens.isDark) 0.20f else 0.14f
                tokens.glassHighlight.copy(alpha = rimAlpha).compositeOver(tokens.glassBorder)
            }
            else -> tokens.glassBorder
        }
    }

    val baseMod = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        modifier
            .pressableScale(interactionSource, reduceMotion)
            .clip(shape)
            .background(color = fillColor, shape = shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.14f)),
                onClick = onClick
            )
    } else {
        modifier
            .clip(shape)
            .background(color = fillColor, shape = shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
    }

    Column(
        modifier = baseMod.padding(contentPadding),
        content = content
    )
}

/**
 * Animated slate shimmer placeholder using drawWithCache + translation (zero per-frame Brush alloc).
 * Automatically static under Reduce Motion or MotionTier.LITE.
 */
@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusRadius.md
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val tier = LocalMotionTier.current
    val base = if (tokens.isDark) Color(0xFF1C2330) else Color(0xFFE5EAF0)
    val highlight = if (tokens.isDark) Color(0xFF283244) else Color(0xFFF3F6FA)
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    if (reduceMotion || tier == MotionTier.LITE) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(base)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "glass_shimmer")
    val progressState = transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = FocusMotion.SHIMMER_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val band = w * 0.7f
                val brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, highlight, Color.Transparent),
                    start = Offset.Zero,
                    end = Offset(band, size.height * 0.35f)
                )
                onDrawBehind {
                    drawRect(base)
                    val tx = (progressState.value - 0.35f) * w
                    withTransform({ translate(left = tx, top = 0f) }) {
                        drawRect(brush = brush, topLeft = Offset.Zero, size = Size(band, size.height))
                    }
                }
            }
    )
}
