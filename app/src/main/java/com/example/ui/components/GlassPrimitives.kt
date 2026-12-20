package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FocusBackdropState
import com.example.ui.theme.FocusBlur
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.GlassTier
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalBackdropState
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion

/**
 * High-speed pass-through modifier (replaces offscreen GraphicsLayer recording that dropped FPS to ~20).
 */
fun Modifier.backdropSource(
    backdropState: FocusBackdropState,
    enabled: Boolean,
    pauseRecording: Boolean = false
): Modifier = this

/**
 * Disabled live GPU RenderEffect blur so 120Hz scrolling stays lock-steady with zero frame drops.
 */
@Composable
fun DynamicBlurBackdrop(
    blurRadius: Dp = FocusBlur.strong,
    modifier: Modifier = Modifier,
    enabled: Boolean = LocalBlurEnabled.current,
    backdropState: FocusBackdropState? = LocalBackdropState.current
) {
    // Intentionally empty for 120 FPS performance.
}

/**
 * Lightweight zero-overhead press modifier (ripple provides instant 120 FPS feedback
 * without spawning dozens of animateFloatAsState / graphicsLayer coroutines per screen).
 */
fun Modifier.pressableScale(
    interactionSource: MutableInteractionSource,
    reduceMotion: Boolean,
    targetScale: Float = FocusMotion.PRESS_SCALE
): Modifier = this

/**
 * Solid high-contrast fill brush cached cheaply for 120 FPS rendering.
 */
fun glassFillBrush(tokens: GlassTokens, tier: GlassTier): Brush {
    val solid = when (tier) {
        GlassTier.NONE -> tokens.glassSurface
        GlassTier.SUBTLE -> tokens.glassSurface
        GlassTier.MEDIUM -> tokens.tileSurface
        GlassTier.STRONG -> tokens.glassStrongFill
    }
    return Brush.verticalGradient(listOf(solid, solid))
}

/**
 * Crisp 1dp hairline border brush matching the Obsidian-Slate palette.
 */
fun specularBorderBrush(tokens: GlassTokens, accentBorderColor: Color? = null): Brush {
    val color = accentBorderColor ?: tokens.glassBorder
    return Brush.verticalGradient(listOf(color, color))
}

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
 * Fast 120 FPS layered card surface: flat solid fill, crisp 1dp hairline border, zero blur/shadow overdraw.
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
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val fillColor = when (tier) {
        GlassTier.NONE, GlassTier.SUBTLE -> tokens.glassSurface
        GlassTier.MEDIUM -> tokens.tileSurface
        GlassTier.STRONG -> tokens.glassStrongFill
    }
    val borderColor = accentBorderColor ?: tokens.glassBorder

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
 * Animated slate shimmer placeholder for loading states, automatically static under Reduce Motion.
 */
@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusRadius.md
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val base = if (tokens.isDark) Color(0xFF1C2330) else Color(0xFFE5EAF0)
    val highlight = if (tokens.isDark) Color(0xFF283244) else Color(0xFFF3F6FA)
    val shape = RoundedCornerShape(cornerRadius)

    if (reduceMotion) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(base)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "glass_shimmer")
    val offsetX by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = FocusMotion.SHIMMER_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(base, highlight, base),
                    start = Offset(offsetX - 240f, 0f),
                    end = Offset(offsetX + 240f, 180f)
                )
            )
    )
}
