package com.example.ui.components

import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.model.SyncState
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Unified Design System ambient canvas with subtle layered Cobalt, Teal, and Violet radial glows.
 */
@Composable
fun FocusSurfaceBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    GlassAmbientCanvas(modifier = modifier, content = content)
}

/**
 * Standard Focus Liquid Glass card (default 24.dp radius, soft frost translucency, specular rim,
 * hover/focus cobalt border, soft shadow, and tactile 0.985f spring press scaling).
 */
@Composable
fun FocusCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusRadius.xl,
    contentPadding: Dp = FocusSpacing.lg,
    containerColor: Color = Color.Unspecified,
    glassTier: GlassTier = GlassTier.SUBTLE,
    onClick: (() -> Unit)? = null,
    accentBorderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (containerColor != Color.Unspecified && glassTier == GlassTier.NONE) {
        val tokens = LocalGlassTokens.current
        val shape = RoundedCornerShape(cornerRadius)
        val reduceMotion = LocalReduceMotion.current
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        val isFocused by interactionSource.collectIsFocusedAsState()
        val borderColor = when {
            isFocused -> tokens.primary
            isHovered && onClick != null -> tokens.hoverBorder
            accentBorderColor != null -> accentBorderColor
            else -> tokens.glassBorder
        }
        Surface(
            modifier = modifier
                .shadow(
                    elevation = 4.dp,
                    shape = shape,
                    ambientColor = Color(0xFF1C1B19).copy(alpha = if (tokens.isDark) 0.30f else 0.08f),
                    spotColor = Color(0xFF1C1B19).copy(alpha = if (tokens.isDark) 0.30f else 0.08f)
                )
                .then(
                    if (onClick != null) {
                        Modifier
                            .pressableScale(interactionSource, reduceMotion)
                            .focusable(interactionSource = interactionSource)
                    } else Modifier
                )
                .clip(shape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.16f)),
                            onClick = onClick
                        )
                    } else Modifier
                ),
            shape = shape,
            color = containerColor,
            border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
        return
    }
    GlassCardSurface(
        modifier = modifier,
        tier = if (glassTier == GlassTier.NONE) GlassTier.SUBTLE else glassTier,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        accentBorderColor = accentBorderColor,
        enableBackdropBlur = false,
        onClick = onClick,
        content = content
    )
}

/**
 * Grouped Liquid Glass container card with flush full-bleed rows and aligned hairline dividers.
 */
@Composable
fun FocusGroupCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusRadius.xl,
    containerColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val shape = RoundedCornerShape(cornerRadius)
    val fill = if (containerColor != Color.Unspecified) {
        Brush.verticalGradient(listOf(containerColor, containerColor))
    } else {
        glassFillBrush(tokens, GlassTier.SUBTLE)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 4.dp,
                shape = shape,
                ambientColor = Color(0xFF1C1B19).copy(alpha = if (tokens.isDark) 0.30f else 0.08f),
                spotColor = Color(0xFF1C1B19).copy(alpha = if (tokens.isDark) 0.30f else 0.08f)
            )
            .clip(shape)
            .background(brush = fill, shape = shape)
            .border(width = 1.dp, color = tokens.glassBorder, shape = shape)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun FocusRowDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = FocusSpacing.lg,
    endIndent: Dp = FocusSpacing.lg
) {
    val tokens = LocalGlassTokens.current
    androidx.compose.material3.HorizontalDivider(
        color = tokens.divider,
        modifier = modifier.padding(start = startIndent, end = endIndent)
    )
}

/**
 * Primary pill-shaped CTA button with the signature Cobalt → Teal gradient (#2563EB -> #0D9488).
 */
@Composable
fun FocusPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(FocusRadius.md)
    val bgColor = if (enabled) tokens.primary else tokens.textMuted.copy(alpha = 0.24f)
    val contentTint = if (enabled) MaterialTheme.colorScheme.onPrimary else tokens.textMuted
    Box(
        modifier = modifier
            .height(height)
            .minimumInteractiveComponentSize()
            .then(
                if (enabled) Modifier
                    .shadow(
                        elevation = 3.dp,
                        shape = shape,
                        ambientColor = Color(0xFF1C1B19).copy(alpha = if (tokens.isDark) 0.35f else 0.14f),
                        spotColor = Color(0xFF1C1B19).copy(alpha = if (tokens.isDark) 0.35f else 0.16f)
                    )
                    .pressableScale(interactionSource, reduceMotion)
                else Modifier
            )
            .clip(shape)
            .background(color = bgColor, shape = shape)
            .then(
                if (isFocused) Modifier.border(2.dp, contentTint.copy(alpha = 0.65f), shape) else Modifier
            )
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = contentTint.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides contentTint
            ) {
                content()
            }
        }
    }
}

/**
 * Tactile pill-shaped Toggle Switch: 48.dp wide x 28.dp tall, circular white thumb, #2F7CF6 active color.
 */
@Composable
fun FocusToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescriptionLabel: String? = null
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val layoutDirection = LocalLayoutDirection.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> tokens.textMuted.copy(alpha = 0.28f)
            checked -> if (tokens.isDark) tokens.online else tokens.primary
            tokens.isDark -> Color(0xFF3B3832)
            else -> Color(0xFFD8D2C8)
        },
        animationSpec = FocusMotion.fastTween(reduceMotion),
        label = "focus_switch_track"
    )
    // Start position (3.dp) vs end position (23.dp): 48 - 22 - 3 = 23.dp
    val thumbOffsetX by animateDpAsState(
        targetValue = if (checked) 23.dp else 3.dp,
        animationSpec = FocusMotion.standardSpring(reduceMotion),
        label = "focus_switch_thumb"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .semantics {
                if (!contentDescriptionLabel.isNullOrBlank()) {
                    contentDescription = contentDescriptionLabel
                }
                stateDescription = if (checked) "On" else "Off"
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(28.dp)
                .then(
                    if (isFocused) Modifier.border(2.dp, tokens.primary, RoundedCornerShape(999.dp))
                    else Modifier
                )
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor),
            contentAlignment = if (layoutDirection == LayoutDirection.Rtl) Alignment.CenterStart else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(22.dp)
                    .shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.18f))
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
fun FocusIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = FocusRadius.sm
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Rounded 40x40px gradient icon box used for colorful Settings rows and feature headers.
 */
@Composable
fun FocusGradientIconBox(
    icon: ImageVector,
    startColor: Color,
    endColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = FocusRadius.sm
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 3.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = startColor.copy(alpha = 0.30f),
                spotColor = endColor.copy(alpha = 0.25f)
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                brush = Brush.linearGradient(listOf(startColor, endColor))
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Unified header for all 4 top-level pages (Home, Limits, Focus, Statistics).
 */
@Composable
fun FocusScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = FocusSpacing.sm, bottom = FocusSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = tokens.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            trailing()
        }
    }
}

/**
 * Unified frosted top bar for secondary internal screens (Devices, Settings) with fixed Back button.
 */
@Composable
fun FocusSecondaryTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val tokens = LocalGlassTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(brush = glassFillBrush(tokens, GlassTier.SUBTLE))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = FocusSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("secondary_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.backToSafety,
                        tint = tokens.textPrimary
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
        androidx.compose.material3.HorizontalDivider(color = tokens.divider)
    }
}

/**
 * Compact semantic status badge / pill chip with guaranteed 48.dp touch target when interactive.
 */
@Composable
fun FocusStatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    dotColor: Color? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(FocusRadius.sm)
    val interactiveMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .pressableScale(interactionSource, reduceMotion, targetScale = 0.96f)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = color.copy(alpha = 0.22f)),
                onClick = onClick
            )
    } else {
        Modifier.clip(shape)
    }
    Surface(
        modifier = modifier.then(interactiveMod),
        shape = shape,
        color = color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.20f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = color
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 5-state connectivity pill badge (Online, Offline, Syncing, Sync Pending, Sync Failed).
 */
@Composable
fun FocusSyncPill(
    syncState: SyncState,
    pendingCount: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val (label, color) = when (syncState) {
        SyncState.ONLINE -> strings.syncOnline to tokens.online
        SyncState.OFFLINE -> strings.syncOffline to tokens.textSecondary
        SyncState.SYNCING -> strings.syncSyncing to tokens.primary
        SyncState.SYNC_PENDING -> strings.syncPendingFmt.format(pendingCount) to tokens.warning
        SyncState.SYNC_FAILED -> strings.syncFailed to tokens.danger
    }
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(FocusRadius.sm)
    val clickMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .pressableScale(interactionSource, reduceMotion, targetScale = 0.96f)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = color.copy(alpha = 0.22f)),
                onClick = onClick
            )
    } else {
        Modifier.clip(shape)
    }
    Surface(
        modifier = modifier.then(clickMod),
        shape = shape,
        color = color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (syncState == SyncState.SYNCING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.6.dp,
                    color = color
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Collision-free animated Progress Ring (min 176.dp diameter, 12.dp stroke).
 * Center overlay is strictly bounded inside strokeWidth + 8.dp with clipping and automatically
 * downscales text > 10 characters (e.g., Persian "8 ساعت 16 دقیقه") to 13.sp so it never touches the ring.
 */
@Composable
fun FocusProgressRing(
    progress: Float,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    centerTopLabel: String? = null,
    ringSize: Dp = 176.dp,
    strokeWidth: Dp = 12.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val safeRingSize = ringSize.coerceAtLeast(156.dp)
    val safeProgress = progress.coerceIn(0f, 1f)
    val trackColor = tokens.trackColor
    val animatedSweep by animateFloatAsState(
        targetValue = safeProgress * 360f,
        animationSpec = FocusMotion.standardSpring(reduceMotion),
        label = "focus_ring_sweep"
    )
    val isLongText = centerValue.length > 10

    Box(
        modifier = modifier
            .size(safeRingSize)
            .then(if (onClick != null) Modifier.pressableScale(interactionSource, reduceMotion) else Modifier)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = activeColor.copy(alpha = 0.2f)),
                        role = Role.Button,
                        onClick = onClick
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (safeProgress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to activeColor,
                        0.5f to secondaryColor,
                        1f to activeColor
                    ),
                    startAngle = -90f,
                    sweepAngle = animatedSweep.coerceAtLeast(4f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(strokeWidth + 8.dp)
                .clip(CircleShape)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                if (!centerTopLabel.isNullOrBlank()) {
                    Text(
                        text = centerTopLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = centerValue,
                    style = when {
                        isLongText -> MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                        safeRingSize >= 200.dp -> MaterialTheme.typography.displayMedium
                        else -> MaterialTheme.typography.headlineMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = if (isLongText) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (centerLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = centerLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Interactive rounded Bar Chart: every bar is a real touch target that highlights with a
 * Cobalt → Teal vertical gradient and shows its exact value above the chart when tapped.
 */
@Composable
fun FocusBarChart(
    values: List<Long>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
    highlightIndex: Int = -1,
    valueFormatter: (Long) -> String = { it.toString() },
    onBarSelected: ((Int) -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val trackColor = tokens.trackColor
    val maxVal = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    var selectedIdx by remember(values) { mutableIntStateOf(highlightIndex) }
    val activeIdx = if (selectedIdx in values.indices) selectedIdx else highlightIndex

    val animFactor by animateFloatAsState(
        targetValue = 1f,
        animationSpec = FocusMotion.standardSpring(reduceMotion),
        label = "focus_bar_scale"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        if (activeIdx in values.indices) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val selectedLabel = labels.getOrNull(activeIdx).orEmpty()
                val formatted = valueFormatter(values[activeIdx])
                Surface(
                    shape = RoundedCornerShape(FocusRadius.sm),
                    color = tokens.primarySoft,
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = if (selectedLabel.isNotBlank()) "$selectedLabel • $formatted" else formatted,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .semantics { contentDescription = "Interactive usage chart" },
            verticalAlignment = Alignment.Bottom
        ) {
            values.forEachIndexed { idx, value ->
                val isSelected = idx == activeIdx
                val ratio = if (value <= 0L) 0.05f else (value.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
                val barHeightFraction by animateFloatAsState(
                    targetValue = (ratio * animFactor).coerceIn(0.05f, 1f),
                    animationSpec = FocusMotion.standardSpring(reduceMotion),
                    label = "bar_h_$idx"
                )
                val barBrush = when {
                    isSelected -> tokens.chartHighlightGradient
                    value == 0L -> Brush.verticalGradient(listOf(trackColor, trackColor))
                    else -> Brush.verticalGradient(
                        listOf(barColor.copy(alpha = 0.82f), barColor.copy(alpha = 0.45f))
                    )
                }
                val barLabel = labels.getOrNull(idx).orEmpty()
                val interactionSource = remember(idx) { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.14f)),
                            role = Role.Button,
                            onClick = {
                                selectedIdx = if (selectedIdx == idx) -1 else idx
                                onBarSelected?.invoke(idx)
                            }
                        )
                        .semantics {
                            contentDescription = if (barLabel.isNotBlank()) "$barLabel ${valueFormatter(value)}"
                            else valueFormatter(value)
                        }
                        .testTag("chart_bar_$idx"),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (isSelected) 0.72f else 0.56f)
                            .fillMaxHeight(barHeightFraction)
                            .then(
                                if (isSelected) Modifier.shadow(
                                    elevation = 4.dp,
                                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                                    ambientColor = tokens.primary.copy(alpha = 0.35f),
                                    spotColor = tokens.accent.copy(alpha = 0.30f)
                                ) else Modifier
                            )
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(barBrush)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(tokens.divider)
        )
        if (labels.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEachIndexed { idx, label ->
                    val isSelected = idx == activeIdx
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) tokens.primary else tokens.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

private val AppIconCache = LruCache<String, Drawable>(64)

private val IconFallbackGradients = listOf(
    Color(0xFF4A453E) to Color(0xFF6B655D),
    Color(0xFF5C5346) to Color(0xFF827768),
    Color(0xFF3F5246) to Color(0xFF627868),
    Color(0xFF5F4B43) to Color(0xFF876E63),
    Color(0xFF4E4C48) to Color(0xFF73706A),
    Color(0xFF6E5A47) to Color(0xFF968068),
    Color(0xFF3A3835) to Color(0xFF5B5751)
)

/**
 * Loads and caches real Android launcher icons asynchronously with a vibrant rounded-xl
 * gradient + initial letter fallback for uninstalled or cloud-synced apps.
 */
@Composable
fun FocusAppIcon(
    packageId: String,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val context = LocalContext.current
    var iconBitmap by remember(packageId) {
        mutableStateOf(
            AppIconCache.get(packageId)?.let { drawable ->
                runCatching { drawable.toBitmap(96, 96).asImageBitmap() }.getOrNull()
            }
        )
    }

    LaunchedEffect(packageId) {
        if (iconBitmap == null && packageId.isNotBlank()) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val d = context.packageManager.getApplicationIcon(packageId)
                    AppIconCache.put(packageId, d)
                    d.toBitmap(96, 96).asImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) iconBitmap = loaded
        }
    }

    val pair = remember(packageId, label) {
        val hash = abs((packageId + label).hashCode())
        IconFallbackGradients[hash % IconFallbackGradients.size]
    }
    val shape = RoundedCornerShape(FocusRadius.sm)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                brush = Brush.linearGradient(listOf(pair.first, pair.second))
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = iconBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = label,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = label.trim().take(1).uppercase().ifBlank { "A" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
    }
}

@Composable
fun FocusSectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(FocusRadius.sm))
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun FocusToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = { onCheckedChange(!checked) })
            .padding(vertical = FocusSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = FocusSpacing.md)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = tokens.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }
        FocusToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescriptionLabel = title
        )
    }
}

@Composable
fun FocusEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    FocusCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = FocusSpacing.xxl
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(FocusRadius.lg))
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                textAlign = TextAlign.Center
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(FocusSpacing.xs))
                FocusPrimaryButton(onClick = onAction) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun FocusLoadingState(message: String, modifier: Modifier = Modifier) {
    val tokens = LocalGlassTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(FocusSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FocusSpacing.md)
    ) {
        CircularProgressIndicator(strokeWidth = 3.dp, color = tokens.primary)
        GlassShimmerBox(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .height(14.dp),
            cornerRadius = FocusRadius.pill
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary
        )
    }
}

@Composable
fun FocusErrorState(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    FocusCard(
        modifier = modifier.fillMaxWidth(),
        accentBorderColor = tokens.danger.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md)
        ) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = tokens.danger)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(FocusSpacing.sm))
        FocusPrimaryButton(onClick = onRetry) {
            Text(retryLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}
