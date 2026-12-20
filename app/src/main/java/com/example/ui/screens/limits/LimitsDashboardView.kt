package com.example.ui.screens.limits

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.PolicyListType
import com.example.data.model.SharedQuota
import com.example.ui.components.FocusAppIcon
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import kotlin.math.roundToInt

/**
 * Samsung Digital Wellbeing-inspired Limits Dashboard.
 * Flat white rounded cards on a soft neutral gray canvas with clean hierarchy and zero glass/blur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LimitsDashboardView(
    installedApps: List<InstalledAppInfo>,
    limitRules: List<LimitTimerRule>,
    quotas: List<SharedQuota>,
    usageSummary: LocalAppUsageSummary,
    dailyGoalMinutes: Long,
    onSetDailyGoal: (Long) -> Unit,
    onCreateTimer: () -> Unit,
    onCreateWithPresetType: (PolicyListType) -> Unit,
    onEditTimer: (LimitTimerRule) -> Unit,
    onOpenActiveLimits: () -> Unit,
    onOpenAppSelectionForNew: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val isFa = lang == AppLanguage.FA
    var showGoalEditor by remember { mutableStateOf(false) }

    val totalToday = usageSummary.totalMinutesToday
    val goalRemaining = (dailyGoalMinutes - totalToday).coerceAtLeast(0L)
    val goalProgress = if (dailyGoalMinutes > 0L) (totalToday.toFloat() / dailyGoalMinutes.toFloat()).coerceIn(0f, 1f) else 0f

    val topApps = remember(installedApps, usageSummary.perAppMinutes) {
        installedApps
            .map { app -> app to (usageSummary.perAppMinutes[app.packageId] ?: app.todayMinutes) }
            .filter { it.second > 0L }
            .sortedByDescending { it.second }
            .take(3)
    }

    val donutSlices = remember(topApps, totalToday) {
        val topSum = topApps.sumOf { it.second }
        val other = (totalToday - topSum).coerceAtLeast(0L)
        buildList {
            topApps.forEachIndexed { idx, (_, min) ->
                add(min to WellbeingPalette.segmentColors.getOrElse(idx) { Color(0xFF94A3B8) })
            }
            if (other > 0L) add(other to Color(0xFFB8C0CC))
        }
    }

    val topCategories = remember(installedApps, usageSummary.perAppMinutes) {
        installedApps
            .groupBy { it.displayCategory }
            .map { (cat, apps) ->
                val mins = apps.sumOf { usageSummary.perAppMinutes[it.packageId] ?: it.todayMinutes }
                val names = apps
                    .sortedByDescending { usageSummary.perAppMinutes[it.packageId] ?: it.todayMinutes }
                    .take(4)
                    .map { it.label }
                Triple(cat, mins, names)
            }
            .filter { it.second > 0L }
            .sortedByDescending { it.second }
            .take(3)
    }

    val activeRules = remember(limitRules) { limitRules.filter { it.enabled } }
    val scheduledRulesCount = remember(activeRules) { activeRules.count { it.schedules.isNotEmpty() } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(WellbeingPalette.pageBackground())
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Minimal Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "محدودیت‌ها" else "Limits",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = WellbeingPalette.primaryText()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCreateTimer,
                        modifier = Modifier.testTag("limits_add_timer_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (isFa) "ایجاد محدودیت جدید" else "Add limit",
                            tint = WellbeingPalette.primaryText()
                        )
                    }
                    IconButton(
                        onClick = onOpenActiveLimits,
                        modifier = Modifier.testTag("limits_view_all_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = if (isFa) "مدیریت محدودیت‌ها" else "Manage limits",
                            tint = WellbeingPalette.primaryText()
                        )
                    }
                }
            }
        }

        // Quick Screen-Time Goal Banner (like reference top card)
        item {
            WellbeingCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (totalToday >= dailyGoalMinutes) {
                            if (isFa) "به سقف هدف روزانه رسیدید" else "Daily screen time goal reached"
                        } else {
                            if (isFa) "زمان باقی‌مانده از هدف امروز" else "Remaining in today's goal"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WellbeingPalette.selectedBlue
                    )
                    Text(
                        text = if (isFa) {
                            "${formatDuration(goalRemaining, strings)} از ${formatDuration(dailyGoalMinutes, strings)} باقی مانده"
                        } else {
                            "${formatDuration(goalRemaining, strings)} left of ${formatDuration(dailyGoalMinutes, strings)}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = WellbeingPalette.secondaryText()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = onCreateTimer,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WellbeingPalette.subtleSurface(),
                            contentColor = WellbeingPalette.primaryText()
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("limits_quick_create_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFa) "ایجاد محدودیت جدید" else "Set new timer",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Screen time today + Donut chart + Top 3 apps
        item {
            WellbeingCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = if (isFa) "زمان استفاده امروز" else "Screen time today",
                        style = MaterialTheme.typography.labelLarge,
                        color = WellbeingPalette.secondaryText()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = formatDuration(totalToday, strings),
                                fontSize = 32.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = WellbeingPalette.primaryText()
                            )
                            Text(
                                text = if (isFa) "${activeRules.size} محدودیت فعال" else "${activeRules.size} active timers",
                                style = MaterialTheme.typography.bodySmall,
                                color = WellbeingPalette.secondaryText()
                            )
                        }
                        WellbeingDonutChart(
                            slices = donutSlices,
                            modifier = Modifier.size(104.dp),
                            strokeWidth = 17.dp
                        )
                    }

                    if (topApps.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            topApps.forEachIndexed { idx, (app, mins) ->
                                val barColor = WellbeingPalette.segmentColors.getOrElse(idx) { Color(0xFF94A3B8) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(barColor)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    FocusAppIcon(
                                        packageId = app.packageId,
                                        label = app.label,
                                        size = 24.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WellbeingPalette.primaryText(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatDuration(mins, strings),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WellbeingPalette.primaryText()
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = if (isFa) "با فعال‌سازی دسترسی مصرف، پرمصرف‌ترین برنامه‌ها نمایش داده می‌شوند."
                            else "Grant Usage Access to see your most used apps today.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WellbeingPalette.secondaryText()
                        )
                    }
                }
            }
        }

        // Most used app categories card
        if (topCategories.isNotEmpty()) {
            item {
                WellbeingCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = if (isFa) "دسته‌بندی‌های پرمصرف" else "Most used app categories",
                            style = MaterialTheme.typography.labelLarge,
                            color = WellbeingPalette.secondaryText()
                        )
                        topCategories.forEachIndexed { idx, (cat, mins, names) ->
                            val barColor = WellbeingPalette.segmentColors.getOrElse(idx) { cat.accentColor }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(barColor)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isFa) cat.labelFa else cat.labelEn,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WellbeingPalette.primaryText()
                                    )
                                    Text(
                                        text = names.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WellbeingPalette.secondaryText(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatDuration(mins, strings),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WellbeingPalette.primaryText()
                                )
                            }
                            if (idx < topCategories.lastIndex) {
                                HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                            }
                        }
                    }
                }
            }
        }

        // App timers card
        item {
            WellbeingCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "محدودیت‌های فعال" else "App timers",
                            style = MaterialTheme.typography.labelLarge,
                            color = WellbeingPalette.secondaryText()
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenActiveLimits)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("limits_view_list_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isFa) "مشاهده لیست" else "View list",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = WellbeingPalette.primaryText()
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = WellbeingPalette.primaryText(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (activeRules.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = WellbeingPalette.secondaryText(),
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (isFa) "هنوز محدودیت فعالی نساخته‌اید" else "No active app timers yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WellbeingPalette.secondaryText()
                            )
                            OutlinedButton(
                                onClick = onOpenAppSelectionForNew,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("limits_empty_add_button")
                            ) {
                                Text(if (isFa) "انتخاب برنامه و ساخت محدودیت" else "Select apps & set timer")
                            }
                        }
                    } else {
                        activeRules.take(4).forEachIndexed { idx, rule ->
                            val consumed = computeRuleConsumedMinutes(rule, installedApps, quotas, usageSummary)
                            val remaining = if (rule.dailyLimitMinutes > 0L) (rule.dailyLimitMinutes - consumed).coerceAtLeast(0L) else 0L
                            val progress = when {
                                rule.listType == PolicyListType.ALWAYS_BLOCKED -> 1f
                                rule.listType == PolicyListType.ALWAYS_ALLOWED -> 0f
                                rule.dailyLimitMinutes > 0L -> (consumed.toFloat() / rule.dailyLimitMinutes.toFloat()).coerceIn(0f, 1f)
                                else -> 0f
                            }
                            val animProgress by animateFloatAsState(
                                targetValue = progress,
                                animationSpec = tween(420),
                                label = "timer_row_progress"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onEditTimer(rule) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                WellbeingRuleIconBadge(
                                    rule = rule,
                                    apps = installedApps,
                                    size = 38.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = rule.displayTitle(installedApps, isFa),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = WellbeingPalette.primaryText(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = when (rule.listType) {
                                                PolicyListType.ALWAYS_BLOCKED -> if (isFa) "مسدود" else "Blocked"
                                                PolicyListType.ALWAYS_ALLOWED -> if (isFa) "مجاز" else "Allowed"
                                                else -> if (isFa) "${formatDuration(remaining, strings)} باقی" else "${formatDuration(remaining, strings)} left"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (remaining == 0L && rule.listType != PolicyListType.ALWAYS_ALLOWED) Color(0xFFEF4444) else WellbeingPalette.primaryText()
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { animProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                        color = when {
                                            rule.listType == PolicyListType.ALWAYS_BLOCKED -> Color(0xFFEF4444)
                                            progress >= 0.9f -> Color(0xFFF59E0B)
                                            else -> WellbeingPalette.selectedBlue
                                        },
                                        trackColor = WellbeingPalette.progressTrack(),
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                            if (idx < activeRules.take(4).lastIndex) {
                                HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                            }
                        }
                    }
                }
            }
        }

        // Screen time goal arc gauge card (matching reference!)
        item {
            WellbeingCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isFa) "هدف زمان صفحه" else "Screen time goal",
                        style = MaterialTheme.typography.labelLarge,
                        color = WellbeingPalette.secondaryText(),
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ScreenTimeGoalArc(
                            progress = goalProgress,
                            modifier = Modifier.size(width = 220.dp, height = 140.dp),
                            strokeWidth = 18.dp
                        )
                        Column(
                            modifier = Modifier.padding(top = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = formatDuration(goalRemaining, strings),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = WellbeingPalette.primaryText()
                            )
                            Text(
                                text = if (isFa) "باقی‌مانده" else "Remaining",
                                style = MaterialTheme.typography.bodySmall,
                                color = WellbeingPalette.secondaryText()
                            )
                        }
                    }
                    Surface(
                        onClick = { showGoalEditor = true },
                        shape = RoundedCornerShape(999.dp),
                        color = WellbeingPalette.subtleSurface(),
                        modifier = Modifier.testTag("limits_goal_pill")
                    ) {
                        Text(
                            text = if (isFa) "هدف ${formatDuration(dailyGoalMinutes, strings)}"
                            else "Goal ${formatDuration(dailyGoalMinutes, strings)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = WellbeingPalette.primaryText(),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }

        // Active Schedules & Advanced Tools (clean, uncluttered)
        item {
            WellbeingCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isFa) "ابزارهای پیشرفته و زمان‌بندی" else "Schedules & advanced controls",
                        style = MaterialTheme.typography.labelLarge,
                        color = WellbeingPalette.secondaryText()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            icon = Icons.Rounded.Schedule,
                            label = if (isFa) "$scheduledRulesCount زمان‌بندی" else "$scheduledRulesCount scheduled",
                            onClick = onOpenActiveLimits,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionTile(
                            icon = Icons.Rounded.Block,
                            label = if (isFa) "لیست سیاه" else "Blacklist",
                            onClick = { onCreateWithPresetType(PolicyListType.ALWAYS_BLOCKED) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            icon = Icons.Rounded.CheckCircle,
                            label = if (isFa) "لیست سفید" else "Whitelist",
                            onClick = { onCreateWithPresetType(PolicyListType.ALWAYS_ALLOWED) },
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionTile(
                            icon = Icons.Rounded.Lock,
                            label = if (isFa) "حالت سخت‌گیرانه" else "Strict mode",
                            onClick = onCreateTimer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(WellbeingPalette.subtleSurface())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = null,
                            tint = WellbeingPalette.selectedBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isFa) "سهمیه مشترک چنددستگاهی و حالت آفلاین فعال است."
                            else "Shared multi-device quotas & offline enforcement active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WellbeingPalette.secondaryText()
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(FocusSpacing.bottomBarClearance)) }
    }

    if (showGoalEditor) {
        ScreenTimeGoalSheet(
            currentGoalMinutes = dailyGoalMinutes,
            onDismiss = { showGoalEditor = false },
            onSave = { minutes ->
                onSetDailyGoal(minutes)
                showGoalEditor = false
            }
        )
    }
}

@Composable
fun WellbeingCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = WellbeingPalette.cardSurface(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(modifier = Modifier.padding(18.dp)) {
            content()
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(WellbeingPalette.subtleSurface())
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = WellbeingPalette.selectedBlue,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = WellbeingPalette.primaryText(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenTimeGoalSheet(
    currentGoalMinutes: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val lang = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val isFa = lang == AppLanguage.FA
    var sliderVal by remember { mutableFloatStateOf(currentGoalMinutes.toFloat().coerceIn(30f, 600f)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = WellbeingPalette.cardSurface()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (isFa) "هدف زمان صفحه روزانه" else "Daily screen time goal",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = WellbeingPalette.primaryText()
            )
            Text(
                text = formatDuration(sliderVal.roundToInt().toLong(), strings),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = WellbeingPalette.selectedBlue
            )
            Slider(
                value = sliderVal,
                onValueChange = { sliderVal = (it / 15f).roundToInt() * 15f },
                valueRange = 30f..600f
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(120L, 180L, 240L, 300L).forEach { preset ->
                    Surface(
                        onClick = { sliderVal = preset.toFloat() },
                        shape = RoundedCornerShape(999.dp),
                        color = if (sliderVal.roundToInt().toLong() == preset) WellbeingPalette.selectedBlue else WellbeingPalette.subtleSurface(),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = formatDuration(preset, strings),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sliderVal.roundToInt().toLong() == preset) Color.White else WellbeingPalette.primaryText()
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { onSave(sliderVal.roundToInt().toLong()) },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WellbeingPalette.selectedBlue),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isFa) "ذخیره هدف" else "Save goal", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

fun computeRuleConsumedMinutes(
    rule: LimitTimerRule,
    apps: List<InstalledAppInfo>,
    quotas: List<SharedQuota>,
    usageSummary: LocalAppUsageSummary
): Long {
    val pkgs = rule.effectivePackages(apps)
    if (pkgs.isEmpty()) return 0L
    return pkgs.sumOf { pkg ->
        val remote = quotas.firstOrNull { it.packageId == pkg }?.consumedMinutes ?: 0L
        val local = usageSummary.perAppMinutes[pkg] ?: 0L
        maxOf(remote, local)
    }
}
