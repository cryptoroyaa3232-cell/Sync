package com.example.ui.screens.limits

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.WellbeingAppCategory
import com.example.ui.components.FocusAppIcon

/**
 * Clean Samsung Digital Wellbeing-inspired surface tokens respecting Light and Dark mode.
 * Flat white cards on light neutral gray background — zero heavy shadows, zero glass effects.
 */
object WellbeingPalette {
    val selectedBlue = Color(0xFF2F7CF6)
    val addGreen = Color(0xFF10B981)
    val segmentColors = listOf(
        Color(0xFF3B82F6),
        Color(0xFF14B8A6),
        Color(0xFF34D399),
        Color(0xFF94A3B8)
    )

    @Composable
    fun pageBackground(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF0E1116)
        else Color(0xFFF3F4F6)

    @Composable
    fun cardSurface(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF171C23)
        else Color(0xFFFFFFFF)

    @Composable
    fun subtleSurface(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF212832)
        else Color(0xFFF0F2F5)

    @Composable
    fun hairlineDivider(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF28313E)
        else Color(0xFFE8EBF0)

    @Composable
    fun primaryText(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFFF1F5F9)
        else Color(0xFF111827)

    @Composable
    fun secondaryText(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF94A3B8)
        else Color(0xFF6B7280)

    @Composable
    fun progressTrack(): Color =
        if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF2A3442)
        else Color(0xFFE5E7EB)

    private fun Color.luminanceIsDark(): Boolean =
        (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f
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
            .background(category.accentColor),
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
 * Clean thick donut chart matching the Samsung Digital Wellbeing screen time card.
 */
@Composable
fun WellbeingDonutChart(
    slices: List<Pair<Long, Color>>,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 18.dp
) {
    val track = WellbeingPalette.progressTrack()
    val total = slices.sumOf { it.first.coerceAtLeast(0L) }.toFloat()
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 550),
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
                sweepAngle = sweep.coerceAtLeast(1f),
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
 * Clean semi-circular goal arc gauge matching the Samsung Digital Wellbeing Screen Time Goal card.
 */
@Composable
fun ScreenTimeGoalArc(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 18.dp,
    arcColor: Color? = null
) {
    val track = WellbeingPalette.progressTrack()
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 600),
        label = "goal_arc_progress"
    )
    val activeColor = arcColor ?: when {
        clamped >= 1f -> Color(0xFFEF4444)
        clamped >= 0.85f -> Color(0xFFF59E0B)
        else -> WellbeingPalette.selectedBlue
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
                color = activeColor,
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
