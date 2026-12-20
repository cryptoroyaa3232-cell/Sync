package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FocusBackdropState
import com.example.ui.theme.FocusBlur
import com.example.ui.theme.FocusElevation
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.GlassTier
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalBackdropState
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion

@RequiresApi(Build.VERSION_CODES.S)
private fun createSafeBlurRenderEffect(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect? {
    if (!radiusPx.isFinite() || radiusPx <= 0.5f) return null
    val clamped = radiusPx.coerceIn(1f, 20f)
    return RenderEffect
        .createBlurEffect(clamped, clamped, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()
}

private const val BACKDROP_MIN_RECORD_INTERVAL_MS = 32L

/**
 * Records the live rendered subtree into [backdropState] at a throttled cadence (~30Hz) while
 * ALWAYS rendering the live foreground content directly every frame so 120Hz scrolling stays
 * completely fluid. Never call [DynamicBlurBackdrop] inside this subtree or in a separate
 * Dialog/Window.
 */
fun Modifier.backdropSource(
    backdropState: FocusBackdropState,
    enabled: Boolean,
    pauseRecording: Boolean = false
): Modifier = this
    .onGloballyPositioned { coords ->
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdropState.originInRoot = coords.positionInRoot()
        }
    }
    .drawWithContent {
        val canRecord = enabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !backdropState.isRecording &&
            !backdropState.layer.isReleased &&
            size.width >= 1f &&
            size.height >= 1f
        if (!canRecord) {
            backdropState.reset()
            drawContent()
            return@drawWithContent
        }
        val nowMs = android.os.SystemClock.uptimeMillis()
        val w = size.width.toInt().coerceAtLeast(1)
        val h = size.height.toInt().coerceAtLeast(1)
        val sizeChanged = w != backdropState.recordedWidth || h != backdropState.recordedHeight
        val shouldRecordNow = !backdropState.hasRecordedContent ||
            sizeChanged ||
            (!pauseRecording && (nowMs - backdropState.lastRecordUptimeMs) >= BACKDROP_MIN_RECORD_INTERVAL_MS)

        if (!shouldRecordNow) {
            // Keep foreground at full 120fps without repeating the offscreen recording pass
            drawContent()
            return@drawWithContent
        }

        var recordedOk = false
        backdropState.isRecording = true
        try {
            backdropState.layer.record(size = IntSize(w, h)) {
                this@drawWithContent.drawContent()
            }
            backdropState.recordedWidth = w
            backdropState.recordedHeight = h
            backdropState.hasRecordedContent = true
            backdropState.lastRecordUptimeMs = nowMs
            recordedOk = true
        } catch (_: Throwable) {
            backdropState.reset()
        } finally {
            backdropState.isRecording = false
        }
        if (recordedOk && !backdropState.layer.isReleased) {
            try {
                drawLayer(backdropState.layer)
            } catch (_: Throwable) {
                backdropState.reset()
                drawContent()
            }
        } else {
            drawContent()
        }
    }

/**
 * Renders a cached, coordinate-aligned GPU RenderEffect blur behind a sibling glass surface on
 * Android 12+ within the same window. Gracefully renders nothing on older API levels, when
 * adaptive blur is disabled, or before valid content has been recorded.
 */
@Composable
fun DynamicBlurBackdrop(
    blurRadius: Dp = FocusBlur.strong,
    modifier: Modifier = Modifier,
    enabled: Boolean = LocalBlurEnabled.current,
    backdropState: FocusBackdropState? = LocalBackdropState.current
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !enabled || backdropState == null) return

    val density = LocalDensity.current
    val quantizedRadius = with(density) { blurRadius.toPx() }.coerceIn(0f, 20f).toInt().toFloat()
    if (!quantizedRadius.isFinite() || quantizedRadius <= 0.5f) return

    val cachedEffect = remember(quantizedRadius) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            createSafeBlurRenderEffect(quantizedRadius)
        } else null
    } ?: return

    val surfaceOrigin = remember { floatArrayOf(0f, 0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                surfaceOrigin[0] = pos.x
                surfaceOrigin[1] = pos.y
            }
            .graphicsLayer {
                renderEffect = cachedEffect
                clip = true
            }
            .drawWithContent {
                if (
                    !backdropState.hasRecordedContent ||
                    backdropState.isRecording ||
                    backdropState.layer.isReleased ||
                    backdropState.recordedWidth <= 0 ||
                    backdropState.recordedHeight <= 0
                ) {
                    return@drawWithContent
                }
                val dx = backdropState.originInRoot.x - surfaceOrigin[0]
                val dy = backdropState.originInRoot.y - surfaceOrigin[1]
                if (!dx.isFinite() || !dy.isFinite()) return@drawWithContent
                try {
                    translate(left = dx, top = dy) {
                        drawLayer(backdropState.layer)
                    }
                } catch (_: Throwable) {
                    backdropState.reset()
                }
            }
    )
}

/**
 * Applies tactile spring press scaling (0.985f) using cubic-bezier(0.22, 1, 0.36, 1) easing.
 */
fun Modifier.pressableScale(
    interactionSource: MutableInteractionSource,
    reduceMotion: Boolean,
    targetScale: Float = FocusMotion.PRESS_SCALE
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = FocusMotion.pressSpring(reduceMotion),
        label = "glass_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Builds the frosted vertical fill brush for a given [GlassTier] and [GlassTokens].
 */
fun glassFillBrush(tokens: GlassTokens, tier: GlassTier): Brush = when (tier) {
    GlassTier.NONE -> Brush.verticalGradient(listOf(tokens.glassSurface, tokens.glassSurface))
    GlassTier.SUBTLE -> Brush.verticalGradient(listOf(tokens.glassSubtleFill, tokens.glassSubtleFillBottom))
    GlassTier.MEDIUM -> Brush.verticalGradient(listOf(tokens.glassMediumFill, tokens.glassMediumFillBottom))
    GlassTier.STRONG -> Brush.verticalGradient(listOf(tokens.glassStrongFill, tokens.glassStrongFillBottom))
}

/**
 * Builds the specular top-to-bottom highlight rim brush for crisp glass edges.
 */
fun specularBorderBrush(tokens: GlassTokens, accentBorderColor: Color? = null): Brush =
    if (accentBorderColor != null) {
        Brush.verticalGradient(
            listOf(
                accentBorderColor.copy(alpha = 0.72f),
                accentBorderColor.copy(alpha = 0.32f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                tokens.specularBorderTop,
                tokens.specularBorderBottom
            )
        )
    }

/**
 * Fixed multi-stop radial ambient atmosphere in Cobalt, Teal, and Violet drawn behind content
 * so soft Liquid Glass layers subtly refract cool color in both Light and Dark themes.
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
            .background(tokens.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val maxDim = maxOf(w, h)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.ambientPrimary, Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.08f),
                    radius = maxDim * 0.65f
                ),
                center = Offset(w * 0.14f, h * 0.08f),
                radius = maxDim * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.ambientSecondary, Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.30f),
                    radius = maxDim * 0.56f
                ),
                center = Offset(w * 0.88f, h * 0.30f),
                radius = maxDim * 0.56f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.ambientTertiary, Color.Transparent),
                    center = Offset(w * 0.45f, h * 0.88f),
                    radius = maxDim * 0.62f
                ),
                center = Offset(w * 0.45f, h * 0.88f),
                radius = maxDim * 0.62f
            )
        }
        content()
    }
}

/**
 * Reusable layered Liquid Glass card surface with optional live backdrop blur (API 31+),
 * specular gradient rim, hover/focus cobalt outline, soft depth shadow, ripple feedback,
 * and spring press scaling.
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
    val blurEnabled = LocalBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val baseShadowElevation = when (tier) {
        GlassTier.NONE -> FocusElevation.card
        GlassTier.SUBTLE -> if (isHovered || isFocused) 8.dp else 4.dp
        GlassTier.MEDIUM -> if (isHovered || isFocused) 12.dp else FocusElevation.glass
        GlassTier.STRONG -> FocusElevation.chrome
    }
    val shadowAlpha = if (tokens.isDark) 0.34f else 0.08f
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> tokens.primary
            isHovered && onClick != null -> tokens.hoverBorder
            accentBorderColor != null -> accentBorderColor
            else -> tokens.glassBorder
        },
        animationSpec = FocusMotion.fastTween(reduceMotion),
        label = "glass_card_border"
    )
    val borderWidth = if (isFocused) 2.dp else 1.dp

    val clickMod = if (onClick != null) {
        Modifier
            .pressableScale(interactionSource, reduceMotion)
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.16f)),
                onClick = onClick
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(
                if (baseShadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = baseShadowElevation,
                        shape = shape,
                        ambientColor = Color(0xFF111827).copy(alpha = if (tokens.isDark) shadowAlpha else 0.06f),
                        spotColor = Color(0xFF111827).copy(alpha = if (tokens.isDark) shadowAlpha else 0.06f)
                    )
                } else Modifier
            )
            .clip(shape)
            .then(clickMod),
        propagateMinConstraints = true
    ) {
        if (enableBackdropBlur && blurEnabled && tier != GlassTier.NONE) {
            DynamicBlurBackdrop(
                blurRadius = blurRadius,
                modifier = Modifier.matchParentSize()
            )
        }
        Box(
            modifier = Modifier
                .background(brush = glassFillBrush(tokens, tier), shape = shape)
                .border(
                    width = borderWidth,
                    brush = if (isFocused || (isHovered && onClick != null) || accentBorderColor != null) {
                        Brush.verticalGradient(listOf(borderColor, borderColor.copy(alpha = 0.55f)))
                    } else {
                        specularBorderBrush(tokens)
                    },
                    shape = shape
                )
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Animated frosted shimmer placeholder for loading states, automatically static under Reduce Motion.
 */
@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusRadius.md
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val base = if (tokens.isDark) Color(0xFF262420) else Color(0xFFEBEEF2)
    val highlight = if (tokens.isDark) Color(0xFF33302B) else Color(0xFFF4F5F7)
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
