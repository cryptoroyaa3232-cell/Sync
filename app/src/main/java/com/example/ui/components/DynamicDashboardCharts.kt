package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DashboardAccentKind
import com.example.domain.DashboardChartType
import com.example.domain.DynamicChartModel
import com.example.domain.LabeledValue
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalReduceMotion

@Composable
fun resolveDashboardAccent(kind: DashboardAccentKind): Color {
    val tokens = LocalGlassTokens.current
    return when (kind) {
        DashboardAccentKind.PRIMARY -> tokens.primary
        DashboardAccentKind.ONLINE -> tokens.online
        DashboardAccentKind.WARNING -> tokens.warning
        DashboardAccentKind.DANGER -> tokens.danger
        DashboardAccentKind.ACCENT -> tokens.accent
    }
}

/**
 * Dispatches any of the 10 calm minimalist native Canvas chart renderers.
 * Zero infinite animations, zero neon glow, strictly mode-aware motion.
 */
@Composable
fun DynamicDashboardChart(
    chartType: DashboardChartType,
    model: DynamicChartModel,
    accent: Color,
    isFa: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    when (chartType) {
        DashboardChartType.BALANCE_RING -> CalmBalanceRingChart(
            ratio = model.primaryRatio,
            centerValue = model.centerValue,
            centerLabel = if (isFa) model.centerLabelFa else model.centerLabelEn,
            accent = accent,
            compact = compact,
            modifier = modifier,
        )
        DashboardChartType.FOCUS_SESSION_ARC -> FocusSessionArcChart(
            ratio = model.primaryRatio,
            centerValue = model.centerValue,
            centerLabel = if (isFa) model.centerLabelFa else model.centerLabelEn,
            accent = accent,
            compact = compact,
            modifier = modifier,
        )
        DashboardChartType.HOURLY_PEAK_BARS -> HourlyPeakSparkBars(
            hourlyMinutes = model.hourlyBars,
            peakIndex = model.peakHourIndex,
            accent = accent,
            compact = compact,
            modifier = modifier,
        )
        DashboardChartType.WEEKLY_GOAL_BARS -> WeeklyGoalBarsChart(
            weeklyMinutes = model.weeklyBars,
            goalMin = model.dailyGoalMin,
            accent = accent,
            isFa = isFa,
            compact = compact,
            modifier = modifier,
        )
        DashboardChartType.CUMULATIVE_PACE_LINE -> CumulativePaceLineChart(
            actual = model.cumulativeActual,
            budget = model.cumulativeBudget,
            accent = accent,
            isFa = isFa,
            compact = compact,
            modifier = modifier,
        )
        DashboardChartType.APP_SHARE_DONUT -> AppShareDonutChart(
            slices = model.appSlices,
            accent = accent,
            isFa = isFa,
            compact = compact,
            modifier = modifier,
        )
        DashboardChartType.USAGE_DELTA_LOLLIPOP -> UsageDeltaLollipopChart(
            leftLabel = if (isFa) model.deltaLeftLabelFa else model.deltaLeftLabelEn,
            leftValue = model.deltaLeftValue,
            rightLabel = if (isFa) model.deltaRightLabelFa else model.deltaRightLabelEn,
            rightValue = model.deltaRightValue,
            accent = accent,
            modifier = modifier,
        )
        DashboardChartType.UNLOCK_RHYTHM_TIMELINE -> UnlockRhythmTimelineChart(
            bins = model.unlockBins,
            accent = accent,
            isFa = isFa,
            modifier = modifier,
        )
        DashboardChartType.STREAK_CALENDAR_STRIP -> StreakCalendarStripChart(
            dots = model.streakDots,
            accent = accent,
            isFa = isFa,
            modifier = modifier,
        )
        DashboardChartType.DEVICE_DISTRIBUTION_BARS -> DeviceDistributionBarsChart(
            bars = model.distributionBars,
            accent = accent,
            isFa = isFa,
            modifier = modifier,
        )
    }
}

@Composable
private fun CalmBalanceRingChart(
    ratio: Float,
    centerValue: String,
    centerLabel: String,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val mode = LocalPerformanceMode.current
    val reduceMotion = LocalReduceMotion.current
    val ringSize = if (compact) 112.dp else 164.dp

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        LivingBalanceRing(
            progress = ratio,
            color = accent,
            trackColor = tokens.trackColor,
            performanceMode = if (reduceMotion) com.example.domain.PerformanceMode.ULTRA_BATTERY_SAVER else mode,
            strokeWidth = if (compact) 8.dp else 10.dp,
            modifier = Modifier.size(ringSize),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = centerValue,
                    style = (if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
                        .copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FocusSessionArcChart(
    ratio: Float,
    centerValue: String,
    centerLabel: String,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val mode = LocalPerformanceMode.current
    val reduceMotion = LocalReduceMotion.current
    val animProgress by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f),
        animationSpec = FocusMotion.dataTween(mode, reduceMotion),
        label = "focus_arc_progress",
    )
    val h = if (compact) 92.dp else 128.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(h),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(h)
                .padding(horizontal = 24.dp, vertical = 6.dp),
        ) {
            val strokePx = if (compact) 10.dp.toPx() else 12.dp.toPx()
            val arcW = (size.width - strokePx).coerceAtLeast(1f)
            val arcH = (size.height * 2f - strokePx).coerceAtLeast(1f)
            val diameter = minOf(arcW, arcH)
            val left = (size.width - diameter) / 2f
            val top = size.height - diameter / 2f - strokePx / 2f
            drawArc(
                color = tokens.trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(diameter, diameter),
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (animProgress > 0.004f) {
                drawArc(
                    color = accent,
                    startAngle = 180f,
                    sweepAngle = 180f * animProgress,
                    useCenter = false,
                    topLeft = Offset(left, top),
                    size = Size(diameter, diameter),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            Text(
                text = centerValue,
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
            )
        }
    }
}

@Composable
private fun HourlyPeakSparkBars(
    hourlyMinutes: List<Long>,
    peakIndex: Int,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val data = if (hourlyMinutes.size >= 24) hourlyMinutes.take(24)
    else List(24) { idx -> hourlyMinutes.getOrElse(idx) { 0L } }
    val maxVal = (data.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val chartH = if (compact) 70.dp else 108.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartH),
        ) {
            drawLine(
                color = tokens.divider,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.4f,
            )
            val slotW = size.width / 24f
            val barW = (slotW * 0.54f).coerceIn(3f, 14f)
            data.forEachIndexed { idx, value ->
                val r = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = if (value == 0L) 4f else (r * (size.height - 6f)).coerceAtLeast(7f)
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = when {
                        idx == peakIndex && value > 0L -> accent
                        value == 0L -> tokens.divider
                        else -> accent.copy(alpha = 0.30f)
                    },
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00", "06", "12", "18", "23").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.textMuted,
                )
            }
        }
    }
}

@Composable
private fun WeeklyGoalBarsChart(
    weeklyMinutes: List<Long>,
    goalMin: Long,
    accent: Color,
    isFa: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val data = if (weeklyMinutes.size >= 7) weeklyMinutes.take(7)
    else List(7) { idx -> weeklyMinutes.getOrElse(idx) { 0L } }
    val safeGoal = goalMin.coerceAtLeast(30L)
    val maxVal = maxOf(data.maxOrNull() ?: 0L, safeGoal).coerceAtLeast(1L)
    val labels = if (isFa) listOf("ش", "ی", "د", "س", "چ", "پ", "ج") else listOf("M", "T", "W", "T", "F", "S", "S")
    val chartH = if (compact) 76.dp else 112.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartH),
        ) {
            val goalY = size.height - (safeGoal.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 0.96f) * size.height
            drawLine(
                color = tokens.textMuted.copy(alpha = 0.45f),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 1.4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
            )
            val slotW = size.width / 7f
            val barW = (slotW * 0.42f).coerceIn(10f, 26f)
            data.forEachIndexed { idx, value ->
                val r = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = if (value == 0L) 6f else (r * (size.height - 6f)).coerceAtLeast(8f)
                val x = idx * slotW + (slotW - barW) / 2f
                val isToday = idx == data.lastIndex
                drawRoundRect(
                    color = when {
                        isToday -> accent
                        value > safeGoal -> tokens.warning.copy(alpha = 0.72f)
                        value == 0L -> tokens.divider
                        else -> accent.copy(alpha = 0.34f)
                    },
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 3f, barW / 3f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            labels.forEachIndexed { idx, lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (idx == 6) FontWeight.Bold else FontWeight.Normal,
                    color = if (idx == 6) tokens.textPrimary else tokens.textMuted,
                )
            }
        }
    }
}

@Composable
private fun CumulativePaceLineChart(
    actual: List<Float>,
    budget: List<Float>,
    accent: Color,
    isFa: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val actualPath = remember { Path() }
    val budgetPath = remember { Path() }
    val chartH = if (compact) 74.dp else 108.dp

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartH),
        ) {
            val n = minOf(actual.size, budget.size).coerceAtLeast(2)
            val stepX = size.width / (n - 1).toFloat()
            actualPath.reset()
            budgetPath.reset()
            for (i in 0 until n) {
                val x = i * stepX
                val ay = size.height - actual.getOrElse(i) { 0f }.coerceIn(0f, 1f) * (size.height - 8f) - 4f
                val by = size.height - budget.getOrElse(i) { 0f }.coerceIn(0f, 1f) * (size.height - 8f) - 4f
                if (i == 0) {
                    actualPath.moveTo(x, ay)
                    budgetPath.moveTo(x, by)
                } else {
                    actualPath.lineTo(x, ay)
                    budgetPath.lineTo(x, by)
                }
            }
            drawPath(
                path = budgetPath,
                color = tokens.textMuted.copy(alpha = 0.50f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                ),
            )
            drawPath(
                path = actualPath,
                color = accent,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        ) {
            LegendDot(label = if (isFa) "مصرف واقعی" else "Actual", color = accent)
            LegendDot(label = if (isFa) "بودجه ایده‌آل" else "Ideal pace", color = tokens.textMuted)
        }
    }
}

@Composable
private fun AppShareDonutChart(
    slices: List<LabeledValue>,
    accent: Color,
    isFa: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val palette = remember(accent, tokens) {
        listOf(accent, tokens.accent, tokens.online, tokens.warning, tokens.textMuted)
    }
    val safeSlices = if (slices.isEmpty()) listOf(LabeledValue(if (isFa) "بدون داده" else "No data", 1f)) else slices.take(5)
    val total = safeSlices.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f)
    val donutSize = if (compact) 76.dp else 108.dp

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Canvas(modifier = Modifier.size(donutSize)) {
            val strokePx = if (compact) 11.dp.toPx() else 14.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            if (slices.isEmpty()) {
                drawArc(
                    color = tokens.trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
            } else {
                var start = -90f
                safeSlices.forEachIndexed { idx, slice ->
                    val sweep = (slice.value / total) * 360f
                    drawArc(
                        color = palette[idx % palette.size],
                        startAngle = start,
                        sweepAngle = (sweep - 2.5f).coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    start += sweep
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            safeSlices.take(4).forEachIndexed { idx, slice ->
                val pct = if (slices.isEmpty()) 0 else ((slice.value / total) * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(palette[idx % palette.size]),
                        )
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageDeltaLollipopChart(
    leftLabel: String,
    leftValue: Float,
    rightLabel: String,
    rightValue: Float,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val maxV = maxOf(leftValue, rightValue, 1f)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalMetricBar(label = leftLabel, value = leftValue, maxValue = maxV, color = tokens.textMuted.copy(alpha = 0.55f))
        HorizontalMetricBar(label = rightLabel, value = rightValue, maxValue = maxV, color = accent)
    }
}

@Composable
private fun DeviceDistributionBarsChart(
    bars: List<LabeledValue>,
    accent: Color,
    isFa: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val safeBars = if (bars.isEmpty()) listOf(LabeledValue(if (isFa) "این گوشی" else "This device", 1f)) else bars.take(4)
    val maxV = maxOf(safeBars.maxOfOrNull { it.value } ?: 1f, 1f)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        safeBars.forEach { item ->
            HorizontalMetricBar(
                label = item.label,
                value = item.value,
                maxValue = maxV,
                color = if (item.secondary) tokens.textMuted.copy(alpha = 0.50f) else accent,
            )
        }
    }
}

@Composable
private fun HorizontalMetricBar(
    label: String,
    value: Float,
    maxValue: Float,
    color: Color,
) {
    val tokens = LocalGlassTokens.current
    val ratio = (value / maxValue.coerceAtLeast(1f)).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${value.toInt()}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(FocusRadius.pill))
                .background(tokens.trackColor),
        ) {
            if (ratio > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio.coerceAtLeast(0.04f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(FocusRadius.pill))
                        .background(color),
                )
            }
        }
    }
}

@Composable
private fun UnlockRhythmTimelineChart(
    bins: List<Int>,
    accent: Color,
    isFa: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val safeBins = if (bins.size >= 12) bins.take(12) else List(12) { idx -> bins.getOrElse(idx) { 0 } }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            safeBins.forEach { level ->
                val alpha = when (level) {
                    0 -> 0.14f
                    1 -> 0.34f
                    2 -> 0.56f
                    3 -> 0.78f
                    else -> 1f
                }
                val h = (12 + level * 8).dp
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(44.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(h)
                            .clip(RoundedCornerShape(FocusRadius.pill))
                            .background(if (level == 0) tokens.trackColor else accent.copy(alpha = alpha)),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isFa) "۰۰:۰۰" else "00:00",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = tokens.textMuted,
            )
            Text(
                text = if (isFa) "ریتم چک‌کردن در طول روز" else "Daily checking cadence",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
            )
            Text(
                text = if (isFa) "۲۳:۰۰" else "23:00",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = tokens.textMuted,
            )
        }
    }
}

@Composable
private fun StreakCalendarStripChart(
    dots: List<Boolean>,
    accent: Color,
    isFa: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val safeDots = if (dots.size >= 14) dots.take(14) else List(14) { idx -> dots.getOrElse(idx) { false } }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            safeDots.forEach { active ->
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) accent else tokens.trackColor),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isFa) "۱۴ روز گذشته" else "Past 14 days",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
            )
            Text(
                text = if (isFa) "${safeDots.count { it }} روز متوازن" else "${safeDots.count { it }} balanced days",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val tokens = LocalGlassTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
        )
    }
}
