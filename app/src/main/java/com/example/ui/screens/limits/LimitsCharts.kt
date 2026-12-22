package com.example.ui.screens.limits

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.WellbeingAppCategory
import com.example.ui.components.FocusAppIcon
import com.example.ui.components.pressableScale
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion

/**
 * Unified warm-neutral wellbeing chart palette backed directly by LocalGlassTokens
 * so Light/Dark cream, stone, charcoal, and ivory tones stay cohesive across every screen.
 */
object WellbeingPalette {
    val selectedBlue = Color(0xFF4B5563)
    val addGreen = Color(0xFF2E7D52)
    val segmentColors = listOf(
        Color(0xFF111827),
        Color(0xFF4B5563),
        Color(0xFF9CA3AF),
        Color(0xFFD1D5DB)
    )

    @Composable
    fun accent(): Color = LocalGlassTokens.current.primary

    @Composable
    fun onAccent(): Color = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary

    @Composable
    fun chartSegments(): List<Color> = if (LocalGlassTokens.current.isDark) {
        listOf(
            Color(0xFFE6E1D8),
            Color(0xFFB0A99F),
            Color(0xFF7D776E),
            Color(0xFF545049)
        )
    } else {
        listOf(
            Color(0xFF111827),
            Color(0xFF4B5563),
            Color(0xFF9CA3AF),
            Color(0xFFD1D5DB)
        )
    }

    @Composable
    fun pageBackground(): Color = LocalGlassTokens.current.background

    @Composable
    fun cardSurface(): Color = LocalGlassTokens.current.glassSurface

    @Composable
    fun subtleSurface(): Color = LocalGlassTokens.current.tileSurface

    @Composable
    fun hairlineDivider(): Color = LocalGlassTokens.current.divider

    @Composable
    fun primaryText(): Color = LocalGlassTokens.current.textPrimary

    @Composable
    fun secondaryText(): Color = LocalGlassTokens.current.textSecondary

    @Composable
    fun progressTrack(): Color = LocalGlassTokens.current.trackColor
}

fun WellbeingAppCategory.iconVector(): ImageVector = when (this) {
    WellbeingAppCategory.SOCIAL -> Icons.Rounded.Groups
    WellbeingAppCategory.COMMUNICATION -> Icons.Rounded.ChatBubble
    WellbeingAppCategory.GAMES -> Icons.Rounded.SportsEsports
    WellbeingAppCategory.ENTERTAINMENT -> Icons.Rounded.TheaterComedy
    WellbeingAppCategory.AUDIO -> Icons.Rounded.MusicNote
    WellbeingAppCategory.VIDEO -> Icons.Rounded.PlayArrow
    WellbeingAppCategory.PRODUCTIVITY -> Icons.Rounded.Work
    WellbeingAppCategory.EDUCATION -> Icons.Rounded.School
    WellbeingAppCategory.BROWSERS -> Icons.Rounded.Language
    WellbeingAppCategory.FINANCE -> Icons.Rounded.AccountBalance
    WellbeingAppCategory.HEALTH -> Icons.Rounded.Favorite
    WellbeingAppCategory.TOOLS -> Icons.Rounded.Build
}

@Composable
fun WellbeingCategoryIcon(
    category: WellbeingAppCategory,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        category.accentColor,
                        category.accentColor.copy(alpha = 0.78f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = category.iconVector(),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.54f)
        )
    }
}

@Composable
fun WellbeingRuleIconBadge(
    rule: LimitTimerRule,
    apps: List<InstalledAppInfo>,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val totalCount = (rule.packageIds.size + rule.categories.size).coerceAtLeast(1)
    Box(modifier = modifier.size(size + 4.dp), contentAlignment = Alignment.Center) {
        when {
            rule.categories.isNotEmpty() -> {
                WellbeingCategoryIcon(category = rule.categories.first(), size = size)
            }
            rule.packageIds.isNotEmpty() -> {
                val firstPkg = rule.packageIds.first()
                val label = apps.firstOrNull { it.packageId == firstPkg }?.label ?: rule.name.ifBlank { "A" }
                FocusAppIcon(packageId = firstPkg, label = label, size = size)
            }
            else -> {
                WellbeingCategoryIcon(category = WellbeingAppCategory.TOOLS, size = size)
            }
        }
        if (totalCount > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(WellbeingPalette.primaryText())
                    .border(1.5.dp, WellbeingPalette.cardSurface(), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = totalCount.coerceAtMost(99).toString(),
                    color = WellbeingPalette.cardSurface(),
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Collision-free thick Donut Chart (min 196.dp, 16.dp stroke default) with Liquid Glass colors.
 * Use [WellbeingDonutGauge] to automatically enforce the safe inner text inset (strokeWidth + 14.dp).
 */
@Composable
fun WellbeingDonutChart(
    slices: List<Pair<Long, Color>>,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 16.dp
) {
    val reduceMotion = LocalReduceMotion.current
    val track = WellbeingPalette.progressTrack()
    val total = slices.sumOf { it.first.coerceAtLeast(0L) }.toFloat()
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = FocusMotion.emphasizedTween(reduceMotion),
        label = "donut_progress"
    )

    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        val topLeft = Offset(inset, inset)

        if (total <= 0f) {
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Butt)
            )
            return@Canvas
        }

        var startAngle = -90f
        slices.filter { it.first > 0L }.forEach { (value, color) ->
            val sweep = (value.toFloat() / total) * 360f * animProgress
            drawArc(
                color = color,
                startAngle = startAngle,
                sweepAngle = sweep.coerceAtLeast(1.5f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Butt)
            )
            startAngle += sweep
        }
    }
}

/**
 * Donut chart + strictly constrained center label overlay (inset: strokeWidth + 14.dp, clipped).
 * Automatically shrinks center text > 10 chars (e.g. Persian "8 ساعت 16 دقیقه") to 13.sp.
 */
@Composable
fun WellbeingDonutGauge(
    slices: List<Pair<Long, Color>>,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    chartSize: Dp = 196.dp,
    strokeWidth: Dp = 16.dp,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val safeSize = chartSize.coerceAtLeast(196.dp)
    val isLongText = centerValue.length > 10

    Box(
        modifier = modifier
            .size(safeSize)
            .then(if (onClick != null) Modifier.pressableScale(interactionSource, reduceMotion) else Modifier)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.16f)),
                        onClick = onClick
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        WellbeingDonutChart(
            slices = slices,
            strokeWidth = strokeWidth,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(strokeWidth + 14.dp)
                .clip(CircleShape)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    text = centerValue,
                    style = if (isLongText) {
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                    } else {
                        MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
                    },
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = if (isLongText) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (centerLabel.isNotBlank()) {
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
 * Semi-circular goal arc gauge (216.dp wide, 14.dp stroke) with cobalt -> teal gradient
 * and warning/danger threshold coloring.
 */
@Composable
fun ScreenTimeGoalArc(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 14.dp,
    arcColor: Color? = null
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val track = WellbeingPalette.progressTrack()
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = FocusMotion.emphasizedTween(reduceMotion),
        label = "goal_arc_progress"
    )
    val tierBucket = when {
        arcColor != null -> -1
        clamped >= 1f -> 2
        clamped >= 0.85f -> 1
        else -> 0
    }
    val activeBrush = remember(arcColor, tierBucket, tokens) {
        when (tierBucket) {
            -1 -> androidx.compose.ui.graphics.SolidColor(arcColor!!)
            2 -> Brush.horizontalGradient(listOf(tokens.danger, tokens.warning))
            1 -> Brush.horizontalGradient(listOf(tokens.warning, tokens.accent))
            else -> Brush.horizontalGradient(listOf(tokens.primary, tokens.accent))
        }
    }

    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val diameter = minOf(size.width, size.height * 1.8f) - strokePx
        val left = (size.width - diameter) / 2f
        val top = strokePx / 2f
        val arcSize = Size(diameter, diameter)

        drawArc(
            color = track,
            startAngle = 155f,
            sweepAngle = 230f,
            useCenter = false,
            topLeft = Offset(left, top),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        if (animated > 0.01f) {
            drawArc(
                brush = activeBrush,
                startAngle = 155f,
                sweepAngle = 230f * animated,
                useCenter = false,
                topLeft = Offset(left, top),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Goal Arc with strictly constrained center content inside the hollow beneath the arc.
 */
@Composable
fun ScreenTimeGoalGauge(
    progress: Float,
    centerValue: String,
    centerSubtitle: String,
    modifier: Modifier = Modifier,
    arcWidth: Dp = 216.dp,
    strokeWidth: Dp = 14.dp,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val isLongText = centerValue.length > 10
    Box(
        modifier = modifier
            .width(arcWidth)
            .height(148.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        ScreenTimeGoalArc(
            progress = progress,
            strokeWidth = strokeWidth,
            modifier = Modifier
                .width(arcWidth)
                .height(148.dp)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
                .widthIn(max = arcWidth - strokeWidth * 2 - 44.dp)
                .clipToBounds()
        ) {
            Text(
                text = centerValue,
                style = if (isLongText) {
                    MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    )
                } else {
                    MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
                },
                color = tokens.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = if (isLongText) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (centerSubtitle.isNotBlank()) {
                Text(
                    text = centerSubtitle,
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
