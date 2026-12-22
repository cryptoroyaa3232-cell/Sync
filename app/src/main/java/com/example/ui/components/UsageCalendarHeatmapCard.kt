package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.CalendarAggregator
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

/**
 * Visual Usage Calendar Heatmap integrated directly inside AnalyticsScreen.
 * Uses 5-tier intensity shading paired with numeric day/intensity labels (never color alone)
 * and clearly distinguishes total device screen time from shared account balance minutes.
 */
@Composable
fun UsageCalendarHeatmapCard(
    dayInputs: List<CalendarAggregator.DayUsageInput>,
    isFa: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val dispatchHaptic = rememberHapticDispatcher()
    var daysRange by remember { mutableIntStateOf(30) }
    var selectedDateKey by remember { mutableStateOf<String?>(null) }

    val summary = remember(dayInputs, daysRange) {
        CalendarAggregator.buildTrailingHeatmap(
            inputs = dayInputs,
            days = daysRange,
            endEpochMs = System.currentTimeMillis()
        )
    }
    val selectedCell = remember(summary, selectedDateKey) {
        summary.cells.firstOrNull { it.dateKey == selectedDateKey }
            ?: summary.cells.lastOrNull()
    }

    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("usage_calendar_heatmap_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = tokens.primary)
                    Text(
                        text = if (isFa) "تقویم حرارتی مصرف" else "Usage Calendar Heatmap",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(7, 30, 90).forEach { range ->
                    FilterChip(
                        selected = daysRange == range,
                        onClick = {
                            if (daysRange != range) dispatchHaptic(HapticEvent.SELECTION, null)
                            daysRange = range
                        },
                        label = { Text(if (isFa) "$range روز" else "${range}d") },
                        modifier = Modifier.testTag("heatmap_range_$range")
                    )
                }
            }

            // Explicit distinction: total device time vs shared account balance
            Text(
                text = if (isFa) {
                    "مجموع زمان دستگاه: ${formatDuration(summary.totalDeviceMinutesSum, strings)} • میانگین روزانه: ${formatDuration(summary.periodAverageMinutes, strings)} (جدا از تراز مشترک حساب)"
                } else {
                    "Device total: ${formatDuration(summary.totalDeviceMinutesSum, strings)} • Avg/day: ${formatDuration(summary.periodAverageMinutes, strings)} (separate from shared balance)"
                },
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary
            )

            // 7-column calendar grid
            val rows = remember(summary.cells) { summary.cells.chunked(7) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        week.forEach { cell ->
                            val isSelected = selectedCell?.dateKey == cell.dateKey
                            val fillColor = when (cell.intensityLevel) {
                                0 -> tokens.tileSurface
                                1 -> tokens.primary.copy(alpha = 0.22f)
                                2 -> tokens.primary.copy(alpha = 0.44f)
                                3 -> tokens.warning.copy(alpha = 0.65f)
                                else -> tokens.danger.copy(alpha = 0.78f)
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(fillColor)
                                    .clickable {
                                        if (selectedDateKey != cell.dateKey) {
                                            dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                            selectedDateKey = cell.dateKey
                                        }
                                    }
                                    .testTag("heatmap_cell_${cell.dateKey}")
                            ) {
                                Surface(
                                    color = androidx.compose.ui.graphics.Color.Transparent,
                                    border = if (isSelected) BorderStroke(1.5.dp, tokens.textPrimary) else null,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.matchParentSize()
                                ) {}
                                Text(
                                    text = cell.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected || cell.intensityLevel >= 3) FontWeight.Bold else FontWeight.Normal,
                                    color = if (cell.intensityLevel >= 3) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        repeat((7 - week.size).coerceAtLeast(0)) {
                            Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                }
            }

            // Accessible intensity legend (text + color)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                (0..4).forEach { lvl ->
                    val swatchColor = when (lvl) {
                        0 -> tokens.tileSurface
                        1 -> tokens.primary.copy(alpha = 0.22f)
                        2 -> tokens.primary.copy(alpha = 0.44f)
                        3 -> tokens.warning.copy(alpha = 0.65f)
                        else -> tokens.danger.copy(alpha = 0.78f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(swatchColor)
                        )
                        Text(
                            text = CalendarAggregator.intensityLabel(lvl, isFa),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }

            // Day drill-down summary
            selectedCell?.let { cell ->
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.tileSurface,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${cell.dateKey} • ${CalendarAggregator.intensityLabel(cell.intensityLevel, isFa)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        if (!cell.hasRecordedData) {
                            Text(
                                text = if (isFa) "داده‌ای برای این روز ثبت نشده است." else "No usage recorded for this day.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        } else {
                            Text(
                                text = if (isFa) {
                                    "مصرف دستگاه: ${formatDuration(cell.totalDeviceMinutes, strings)} • سهمیه مشترک: ${formatDuration(cell.sharedAccountMinutes, strings)}"
                                } else {
                                    "Device: ${formatDuration(cell.totalDeviceMinutes, strings)} • Shared balance used: ${formatDuration(cell.sharedAccountMinutes, strings)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (isFa) {
                                    "اجراها: ${cell.launches} • تمرکز: ${cell.focusMinutes}د • تمدیدها: ${cell.overrideCount}"
                                } else {
                                    "Launches: ${cell.launches} • Focus: ${cell.focusMinutes}m • Overrides: ${cell.overrideCount}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                            val deltaAvg = cell.deltaVsPeriodAverageMinutes
                            Text(
                                text = if (isFa) {
                                    "نسبت به میانگین دوره: ${if (deltaAvg >= 0) "+" else ""}${deltaAvg} دقیقه"
                                } else {
                                    "Vs period average: ${if (deltaAvg >= 0) "+" else ""}${deltaAvg}m"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (deltaAvg > 0) tokens.warning else tokens.online
                            )
                        }
                    }
                }
            }
        }
    }
}
