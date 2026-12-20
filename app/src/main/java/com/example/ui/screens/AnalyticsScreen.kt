package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceRecord
import com.example.data.model.GoalRecord
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.OverrideLog
import com.example.data.model.SharedQuota
import com.example.domain.FocusScoreCalculator
import com.example.domain.FocusScoreTier
import com.example.ui.components.FocusAppIcon
import com.example.ui.components.FocusBarChart
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusProgressRing
import com.example.ui.components.FocusScreenHeader
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    devices: List<DeviceRecord>,
    policies: List<AppPolicy>,
    quotas: List<SharedQuota>,
    goals: List<GoalRecord>,
    overrideLogs: List<OverrideLog> = emptyList(),
    usageSummary: LocalAppUsageSummary,
    prefs: AppPreferences = AppPreferences(),
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    var selectedRange by remember { mutableIntStateOf(1) } // 0 = Daily, 1 = Weekly, 2 = Monthly

    val totalAccountToday = quotas.sumOf { it.consumedMinutes }
        .takeIf { it > 0L } ?: usageSummary.totalMinutesToday
    val weeklySeries = usageSummary.weeklyDailyMinutes.ifEmpty { List(7) { 0L } }
    val weeklyTotal = weeklySeries.sum().coerceAtLeast(totalAccountToday)
    val avgDaily = when (selectedRange) {
        0 -> totalAccountToday
        1 -> (weeklySeries.sum() / weeklySeries.size.coerceAtLeast(1)).coerceAtLeast(totalAccountToday / 2L)
        else -> (weeklySeries.average().toLong()).coerceAtLeast(totalAccountToday / 2L)
    }
    val displayTotal = when (selectedRange) {
        0 -> totalAccountToday
        1 -> weeklyTotal
        else -> (weeklySeries.sum() * 4L).coerceAtLeast(totalAccountToday)
    }

    val dailyQuotaBudget = remember(policies) {
        policies.filter { it.enabled && it.dailyLimitMinutes > 0L }.sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: 240L
    }
    val scoreBreakdown = remember(usageSummary, dailyQuotaBudget, prefs, overrideLogs.size) {
        FocusScoreCalculator.calculate(
            usageSummary = usageSummary,
            dailyQuotaBudgetMinutes = dailyQuotaBudget,
            completedFocusMinutesToday = prefs.focusCompletedMinutesToday,
            dailyFocusGoalMinutes = prefs.dailyFocusGoalMinutes,
            overrideCountToday = overrideLogs.size,
            bedtimeEnabled = prefs.bedtimeEnabled
        )
    }
    val scoreColor = when (scoreBreakdown.tier) {
        FocusScoreTier.THRIVING -> tokens.online
        FocusScoreTier.STEADY -> tokens.primary
        FocusScoreTier.BUILDING -> tokens.warning
        FocusScoreTier.RESET -> tokens.accent
    }
    val scoreMessage = when (scoreBreakdown.tier) {
        FocusScoreTier.THRIVING -> strings.focusScoreThriving
        FocusScoreTier.STEADY -> strings.focusScoreSteady
        FocusScoreTier.BUILDING -> strings.focusScoreBuilding
        FocusScoreTier.RESET -> strings.focusScoreReset
    }

    val dayDelta = usageSummary.totalMinutesToday - usageSummary.yesterdayTotalMinutes
    val weekDelta = weeklyTotal - usageSummary.lastWeekTotalMinutes

    val topApps = remember(quotas, policies, usageSummary) {
        val map = mutableMapOf<String, Long>()
        usageSummary.perAppMinutes.forEach { (k, v) -> map[k] = v }
        quotas.forEach { q -> map[q.packageId] = maxOf(map[q.packageId] ?: 0L, q.consumedMinutes) }
        map.entries.sortedByDescending { it.value }.take(6)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = FocusSpacing.screenHorizontal, vertical = FocusSpacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(FocusSpacing.md)
    ) {
        item {
            FocusScreenHeader(
                title = strings.analyticsTitle,
                trailing = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = strings.navSettings, tint = tokens.textPrimary)
                    }
                }
            )
        }

        // Focus Score Hero Card
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.xl,
                contentPadding = FocusSpacing.xl
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FocusSpacing.lg)
                ) {
                    FocusProgressRing(
                        progress = scoreBreakdown.score / 100f,
                        centerValue = "${scoreBreakdown.score}",
                        centerLabel = "/ 100",
                        ringSize = 104.dp,
                        strokeWidth = 9.dp,
                        activeColor = scoreColor
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(FocusSpacing.xs)
                    ) {
                        Text(
                            text = strings.focusScoreTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = scoreMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                        OutlinedButton(
                            onClick = {
                                val text = if (lang == AppLanguage.FA) {
                                    "امتیاز تمرکز امروز من در FocusSync: ${scoreBreakdown.score}/100 • استریک: ${prefs.focusStreakDays} روز"
                                } else {
                                    "My FocusSync Focus Score today: ${scoreBreakdown.score}/100 • Streak: ${prefs.focusStreakDays} days"
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, strings.shareAchievement))
                                }
                            },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("share_achievement_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(strings.shareAchievement, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Segmented Time Range Selector
        item {
            val ranges = listOf(strings.rangeDaily, strings.rangeWeekly, strings.rangeMonthly)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ranges.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedRange == idx,
                        onClick = { selectedRange = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = ranges.size)
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }

        // Summary metrics + real comparison insights
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md)
            ) {
                FocusCard(modifier = Modifier.weight(1f), contentPadding = FocusSpacing.lg) {
                    Text(strings.totalAccountUsage, style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        formatDuration(displayTotal, strings),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary
                    )
                    if (usageSummary.yesterdayTotalMinutes > 0L && selectedRange == 0) {
                        val sign = if (dayDelta > 0) "+" else ""
                        Text(
                            "$sign${dayDelta} ${strings.minutesShort} ${strings.vsYesterdayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (dayDelta <= 0) tokens.online else tokens.warning
                        )
                    } else if (usageSummary.lastWeekTotalMinutes > 0L && selectedRange == 1) {
                        val sign = if (weekDelta > 0) "+" else ""
                        Text(
                            "$sign${weekDelta} ${strings.minutesShort} ${strings.vsLastWeekLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (weekDelta <= 0) tokens.online else tokens.warning
                        )
                    }
                }
                FocusCard(modifier = Modifier.weight(1f), contentPadding = FocusSpacing.lg) {
                    Text(strings.avgDailyUsage, style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        formatDuration(avgDaily, strings),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.accent
                    )
                }
            }
        }

        // Quick Wellbeing Telemetry Strip (Unlocks, App Launches, Night Usage)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
            ) {
                MiniStatCard(
                    icon = Icons.Filled.LockOpen,
                    label = strings.unlocksTodayLabel,
                    value = "${usageSummary.unlockCountToday}",
                    tint = tokens.primary,
                    modifier = Modifier.weight(1f)
                )
                MiniStatCard(
                    icon = Icons.Filled.OpenInBrowser,
                    label = strings.launchesTodayLabel,
                    value = "${usageSummary.totalLaunchesToday}",
                    tint = tokens.accent,
                    modifier = Modifier.weight(1f)
                )
                MiniStatCard(
                    icon = Icons.Filled.Bedtime,
                    label = strings.nightUsageLabel,
                    value = "${usageSummary.nightUsageMinutes}${if (lang == AppLanguage.FA) "د" else "m"}",
                    tint = tokens.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Trend chart
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                FocusSectionHeader(
                    title = when (selectedRange) {
                        0 -> strings.rangeDaily
                        1 -> strings.rangeWeekly
                        else -> strings.rangeMonthly
                    },
                    icon = Icons.Filled.BarChart
                )
                Spacer(modifier = Modifier.height(FocusSpacing.md))
                val values = when (selectedRange) {
                    0 -> (0 until 8).map { i -> usageSummary.hourlyMinutes.drop(i * 3).take(3).sum() }
                    1 -> weeklySeries
                    else -> List(4) { i -> weeklySeries.sum() / (1 + (i % 2)) }
                }
                val labels = when (selectedRange) {
                    0 -> listOf("00", "03", "06", "09", "12", "15", "18", "21")
                    1 -> if (lang == AppLanguage.FA) listOf("۶ر", "۵ر", "۴ر", "۳ر", "۲ر", "دیروز", "امروز")
                    else listOf("D-6", "D-5", "D-4", "D-3", "D-2", "Yest", "Today")
                    else -> if (lang == AppLanguage.FA) listOf("ه۱", "ه۲", "ه۳", "ه۴") else listOf("W1", "W2", "W3", "W4")
                }
                FocusBarChart(
                    values = values,
                    labels = labels,
                    barColor = tokens.primary,
                    highlightIndex = values.lastIndex
                )
            }
        }

        // Device comparison
        if (devices.isNotEmpty()) {
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    FocusSectionHeader(title = strings.deviceComparisonTitle, icon = Icons.Filled.Devices)
                    Spacer(modifier = Modifier.height(FocusSpacing.md))
                    val maxDevMin = devices.maxOfOrNull { it.todayUsageMinutes }?.coerceAtLeast(1L) ?: 1L
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        devices.forEach { d ->
                            val ratio = (d.todayUsageMinutes.toFloat() / maxDevMin.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(d.deviceName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                    Text(formatDuration(d.todayUsageMinutes, strings), style = MaterialTheme.typography.labelLarge, color = tokens.accent)
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(FocusRadius.pill)),
                                    color = tokens.accent,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top apps with real icons and launch counts
        if (topApps.isNotEmpty()) {
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    FocusSectionHeader(title = strings.topAppsTitle, icon = Icons.Filled.TrendingUp)
                    Spacer(modifier = Modifier.height(FocusSpacing.sm))
                    Column {
                        topApps.forEachIndexed { index, (pkg, min) ->
                            val label = policies.firstOrNull { it.packageId == pkg }?.appLabel ?: pkg.substringAfterLast('.')
                            val launches = usageSummary.perAppLaunches[pkg] ?: 0L
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    FocusAppIcon(packageId = pkg, label = label, size = 36.dp)
                                    Column {
                                        Text(label, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                                        if (launches > 0L) {
                                            Text(
                                                "$launches ${strings.launchesTodayLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textSecondary
                                            )
                                        }
                                    }
                                }
                                FocusStatusBadge(text = formatDuration(min, strings), color = tokens.primary)
                            }
                            if (index < topApps.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }

        // Goals & Achievements
        item {
            FocusSectionHeader(title = strings.goalsTitle, icon = Icons.Filled.EmojiEvents)
        }
        items(goals, key = { it.id }) { goal ->
            val title = goalLabel(goal.titleKey, lang)
            val progress = (goal.currentValue.toFloat() / goal.targetValue.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.md) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = if (goal.unlocked) tokens.online else tokens.warning,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Text(
                                "${goal.currentValue} / ${goal.targetValue} • ${goal.streakDays} ${strings.streakLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    if (goal.unlocked) {
                        FocusStatusBadge(text = strings.unlockedLabel, color = tokens.online)
                    }
                }
                Spacer(modifier = Modifier.height(FocusSpacing.sm))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(FocusRadius.pill)),
                    color = if (goal.unlocked) tokens.online else tokens.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }

        item { Spacer(modifier = Modifier.height(FocusSpacing.bottomBarClearance)) }
    }
}

@Composable
private fun MiniStatCard(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    FocusCard(
        modifier = modifier,
        cornerRadius = FocusRadius.md,
        contentPadding = FocusSpacing.md
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun goalLabel(key: String, lang: AppLanguage): String = when (key) {
    "goal_daily_under_5h" -> if (lang == AppLanguage.FA) "مصرف روزانه کمتر از ۵ ساعت" else "Under 5h daily screen time"
    "goal_social_under_30m" -> if (lang == AppLanguage.FA) "شبکه‌های اجتماعی کمتر از ۳۰ دقیقه" else "Social apps under 30 min"
    "goal_7day_streak" -> if (lang == AppLanguage.FA) "۷ روز متوالی رعایت محدودیت" else "7-day limit adherence streak"
    "goal_2_focus_sessions" -> if (lang == AppLanguage.FA) "دو جلسه تمرکز عمیق در روز" else "Complete 2 focus sessions daily"
    else -> key
}
