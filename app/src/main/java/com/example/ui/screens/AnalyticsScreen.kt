package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceRecord
import com.example.data.model.GoalRecord
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.OverrideLog
import com.example.data.model.SharedQuota
import com.example.domain.CalendarAggregator
import com.example.domain.FocusScoreCalculator
import com.example.domain.FocusScoreTier
import com.example.ui.components.UsageCalendarHeatmapCard
import com.example.ui.components.FocusAppIcon
import com.example.ui.components.FocusBarChart
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusGroupCard
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusProgressRing
import com.example.ui.components.FocusRowDivider
import com.example.ui.components.FocusScreenHeader
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalLayoutApi::class)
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
    scrollToTopTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val isFa = lang == AppLanguage.FA
    val context = LocalContext.current

    var selectedRange by remember { mutableIntStateOf(1) } // 0 = Daily, 1 = Weekly, 2 = Monthly

    val totalAccountToday = remember(quotas, usageSummary.totalMinutesToday) {
        quotas.sumOf { it.consumedMinutes }.takeIf { it > 0L } ?: usageSummary.totalMinutesToday
    }
    val weeklySeries = remember(usageSummary.weeklyDailyMinutes) {
        usageSummary.weeklyDailyMinutes.ifEmpty { List(7) { 0L } }
    }
    val weeklyTotal = remember(weeklySeries, totalAccountToday) {
        weeklySeries.sum().coerceAtLeast(totalAccountToday)
    }
    val avgDaily = remember(selectedRange, weeklySeries, totalAccountToday) {
        when (selectedRange) {
            0 -> totalAccountToday
            1 -> (weeklySeries.sum() / weeklySeries.size.coerceAtLeast(1)).coerceAtLeast(totalAccountToday / 2L)
            else -> (weeklySeries.average().toLong()).coerceAtLeast(totalAccountToday / 2L)
        }
    }
    val displayTotal = remember(selectedRange, weeklySeries, weeklyTotal, totalAccountToday) {
        when (selectedRange) {
            0 -> totalAccountToday
            1 -> weeklyTotal
            else -> (weeklySeries.sum() * 4L).coerceAtLeast(totalAccountToday)
        }
    }

    val dailyQuotaBudget = remember(policies, prefs.dailyScreenTimeGoalMinutes) {
        policies.filter { it.enabled && it.dailyLimitMinutes > 0L }.sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: prefs.dailyScreenTimeGoalMinutes.coerceAtLeast(60L)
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
        FocusScoreTier.RESET -> tokens.warning
    }
    val scoreMessage = when (scoreBreakdown.tier) {
        FocusScoreTier.THRIVING -> strings.focusScoreThriving
        FocusScoreTier.STEADY -> strings.focusScoreSteady
        FocusScoreTier.BUILDING -> strings.focusScoreBuilding
        FocusScoreTier.RESET -> strings.focusScoreReset
    }

    val dayDeltaPct = if (usageSummary.yesterdayTotalMinutes > 0L) {
        (((usageSummary.totalMinutesToday - usageSummary.yesterdayTotalMinutes).toFloat() /
            usageSummary.yesterdayTotalMinutes.toFloat()) * 100f).toInt()
    } else 0
    val weekDeltaPct = if (usageSummary.lastWeekTotalMinutes > 0L) {
        (((weeklyTotal - usageSummary.lastWeekTotalMinutes).toFloat() /
            usageSummary.lastWeekTotalMinutes.toFloat()) * 100f).toInt()
    } else 0

    val topApps = remember(quotas, policies, usageSummary) {
        val map = mutableMapOf<String, Long>()
        usageSummary.perAppMinutes.forEach { (k, v) -> map[k] = v }
        quotas.forEach { q -> map[q.packageId] = maxOf(map[q.packageId] ?: 0L, q.consumedMinutes) }
        map.entries.sortedByDescending { it.value }.take(6)
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(
            horizontal = FocusSpacing.screenHorizontal,
            vertical = FocusSpacing.screenVertical
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FocusScreenHeader(
                title = strings.analyticsTitle,
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.pill),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = strings.navSettings,
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )
        }

        // EXACT Centered Focus Score Card with Breakdown Pills + Share Button
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.hero,
                contentPadding = 22.dp,
                glassTier = GlassTier.MEDIUM
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FocusProgressRing(
                        progress = scoreBreakdown.score / 100f,
                        centerValue = "${scoreBreakdown.score}",
                        centerLabel = "/100",
                        ringSize = 176.dp,
                        strokeWidth = 12.dp,
                        activeColor = scoreColor
                    )

                    Text(
                        text = strings.focusScoreTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = scoreMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )

                    // EXACT Soft Blue Breakdown Factor Pills
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FactorPill(
                            label = "Focus Goal ${(scoreBreakdown.focusGoalFactor * 100).toInt()}%",
                            color = tokens.primary
                        )
                        FactorPill(
                            label = "Screen Time ${(scoreBreakdown.screenTimeFactor * 100).toInt()}%",
                            color = tokens.primary
                        )
                        FactorPill(
                            label = "Consistency ${(scoreBreakdown.consistencyFactor * 100).toInt()}%",
                            color = tokens.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    OutlinedButton(
                        onClick = {
                            val text = if (isFa) {
                                "امتیاز تمرکز امروز من در Focus: ${scoreBreakdown.score}/100 • استریک: ${prefs.focusStreakDays} روز"
                            } else {
                                "My Focus score today: ${scoreBreakdown.score}/100 • Streak: ${prefs.focusStreakDays} days"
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
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("share_achievement_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.textPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            strings.shareAchievement,
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }

        // EXACT Compact Start-Aligned Pill Range Switcher (Video Frame 00:04)
        item {
            val ranges = listOf(strings.rangeDaily, strings.rangeWeekly, strings.rangeMonthly)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.pill),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ranges.forEachIndexed { idx, label ->
                            val selected = selectedRange == idx
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.pill),
                                color = if (selected) tokens.primary else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(FocusRadius.pill))
                                    .clickable { selectedRange = idx }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Equal-height 2-Column KPI Cards with reserved comparison-delta slot
        item {
            val deltaPct = if (selectedRange == 0) dayDeltaPct else weekDeltaPct
            val deltaLabel = if (selectedRange == 0) strings.vsYesterdayLabel else strings.vsLastWeekLabel
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FocusCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 114.dp),
                    cornerRadius = FocusRadius.hero,
                    contentPadding = 18.dp
                ) {
                    Text(
                        text = strings.totalAccountUsage,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatDuration(displayTotal, strings),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (deltaPct != 0) {
                            "${if (deltaPct > 0) "+" else ""}$deltaPct% $deltaLabel"
                        } else {
                            "—"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            deltaPct == 0 -> tokens.textMuted
                            deltaPct <= 0 -> tokens.online
                            else -> tokens.warning
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FocusCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 114.dp),
                    cornerRadius = FocusRadius.hero,
                    contentPadding = 18.dp
                ) {
                    Text(
                        text = strings.avgDailyUsage,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatDuration(avgDaily, strings),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (weekDeltaPct != 0) {
                            "${if (weekDeltaPct > 0) "+" else ""}$weekDeltaPct% ${strings.vsLastWeekLabel}"
                        } else {
                            "—"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            weekDeltaPct == 0 -> tokens.textMuted
                            weekDeltaPct <= 0 -> tokens.online
                            else -> tokens.warning
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Equal-height Telemetry 3-up Row (Unlocks, Launches, Night Usage)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MiniStatCard(
                    icon = Icons.Rounded.LockOpen,
                    label = strings.unlocksTodayLabel,
                    value = "${usageSummary.unlockCountToday}",
                    tint = tokens.primary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MiniStatCard(
                    icon = Icons.Rounded.OpenInBrowser,
                    label = strings.launchesTodayLabel,
                    value = "${usageSummary.totalLaunchesToday}",
                    tint = tokens.accent,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MiniStatCard(
                    icon = Icons.Rounded.Bedtime,
                    label = strings.nightUsageLabel,
                    value = "${usageSummary.nightUsageMinutes}${if (isFa) "د" else "m"}",
                    tint = tokens.tertiary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // Trend chart card
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.hero
            ) {
                FocusSectionHeader(
                    title = when (selectedRange) {
                        0 -> strings.rangeDaily
                        1 -> strings.rangeWeekly
                        else -> strings.rangeMonthly
                    },
                    icon = Icons.Rounded.BarChart
                )
                Spacer(modifier = Modifier.height(14.dp))
                val values = remember(selectedRange, usageSummary.hourlyMinutes, weeklySeries) {
                    when (selectedRange) {
                        0 -> (0 until 8).map { i -> usageSummary.hourlyMinutes.drop(i * 3).take(3).sum() }
                        1 -> weeklySeries
                        else -> List(4) { i -> weeklySeries.sum() / (1 + (i % 2)) }
                    }
                }
                val labels = remember(selectedRange, isFa) {
                    when (selectedRange) {
                        0 -> listOf("00", "03", "06", "09", "12", "15", "18", "21")
                        1 -> if (isFa) listOf("۶ر", "۵ر", "۴ر", "۳ر", "۲ر", "دیروز", "امروز")
                        else listOf("D-6", "D-5", "D-4", "D-3", "D-2", "Yest", "Today")
                        else -> if (isFa) listOf("ه۱", "ه۲", "ه۳", "ه۴") else listOf("W1", "W2", "W3", "W4")
                    }
                }
                FocusBarChart(
                    values = values,
                    labels = labels,
                    barColor = tokens.primary,
                    highlightIndex = values.lastIndex,
                    valueFormatter = { mins -> formatDuration(mins, strings) }
                )
            }
        }

        // Device comparison card
        if (devices.isNotEmpty()) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero
                ) {
                    FocusSectionHeader(title = strings.deviceComparisonTitle, icon = Icons.Rounded.Devices)
                    Spacer(modifier = Modifier.height(14.dp))
                    val maxDevMin = devices.maxOfOrNull { it.todayUsageMinutes }?.coerceAtLeast(1L) ?: 1L
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        devices.forEach { d ->
                            val ratio = (d.todayUsageMinutes.toFloat() / maxDevMin.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(d.deviceName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                    Text(
                                        formatDuration(d.todayUsageMinutes, strings),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accent
                                    )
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

        // Top apps grouped card
        if (topApps.isNotEmpty()) {
            item {
                FocusGroupCard(cornerRadius = FocusRadius.hero) {
                    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
                        FocusSectionHeader(title = strings.topAppsTitle, icon = Icons.Rounded.TrendingUp)
                    }
                    topApps.forEachIndexed { index, (pkg, min) ->
                        val label = policies.firstOrNull { it.packageId == pkg }?.appLabel ?: pkg.substringAfterLast('.')
                        val launches = usageSummary.perAppLaunches[pkg] ?: 0L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                FocusAppIcon(packageId = pkg, label = label, size = 38.dp)
                                Column {
                                    Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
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
                            FocusRowDivider(startIndent = 66.dp)
                        }
                    }
                }
            }
        }

        // Goals & Achievements grouped card
        if (goals.isNotEmpty()) {
            item {
                FocusSectionHeader(title = strings.goalsTitle, icon = Icons.Rounded.EmojiEvents)
            }
            item {
                FocusGroupCard(cornerRadius = FocusRadius.hero) {
                    goals.forEachIndexed { idx, goal ->
                        val title = goalLabel(goal.titleKey, lang)
                        val progress = (goal.currentValue.toFloat() / goal.targetValue.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    FocusIconBadge(
                                        icon = Icons.Rounded.EmojiEvents,
                                        tint = if (goal.unlocked) tokens.online else tokens.warning,
                                        size = 38.dp,
                                        iconSize = 20.dp
                                    )
                                    Column {
                                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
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
                            Spacer(modifier = Modifier.height(10.dp))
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
                        if (idx < goals.lastIndex) FocusRowDivider(startIndent = 66.dp)
                    }
                }
            }
        }

        item(contentType = "usage_calendar_heatmap") {
            val heatmapInputs = remember(usageSummary, quotas, overrideLogs, prefs.focusCompletedMinutesToday) {
                val todayKey = CalendarAggregator.formatDateKey(System.currentTimeMillis())
                val weekly = usageSummary.weeklyDailyMinutes.ifEmpty { List(7) { 0L } }
                val sharedToday = quotas.sumOf { it.consumedMinutes }
                buildList {
                    for (i in weekly.indices) {
                        val offsetDays = (weekly.lastIndex - i).toLong()
                        val key = CalendarAggregator.formatDateKey(System.currentTimeMillis() - offsetDays * 86_400_000L)
                        val isToday = key == todayKey
                        add(
                            CalendarAggregator.DayUsageInput(
                                dateKey = key,
                                totalDeviceMinutes = if (isToday) maxOf(weekly[i], usageSummary.totalMinutesToday) else weekly[i],
                                sharedAccountMinutes = if (isToday) sharedToday else 0L,
                                perAppMinutes = if (isToday) usageSummary.perAppMinutes else emptyMap(),
                                launches = if (isToday) usageSummary.totalLaunchesToday else 0L,
                                focusMinutes = if (isToday) prefs.focusCompletedMinutesToday else 0L,
                                overrideCount = if (isToday) overrideLogs.size else 0
                            )
                        )
                    }
                }
            }
            UsageCalendarHeatmapCard(
                dayInputs = heatmapInputs,
                isFa = isFa
            )
        }

        item { Spacer(modifier = Modifier.height(FocusSpacing.bottomBarClearance)) }
    }
}

@Composable
private fun FactorPill(
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(FocusRadius.pill),
        color = color.copy(alpha = 0.11f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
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
        modifier = modifier.heightIn(min = 104.dp),
        cornerRadius = FocusRadius.xl,
        contentPadding = 14.dp
    ) {
        FocusIconBadge(icon = icon, tint = tint, size = 34.dp, iconSize = 18.dp, cornerRadius = 11.dp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
