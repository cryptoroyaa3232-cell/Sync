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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.PolicyListType
import com.example.data.model.SharedQuota
import com.example.ui.components.ExtensionQuotaCard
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
    extensionQuotaState: ExtensionQuotaState = ExtensionQuotaState(),
    onSaveExtensionQuotas: (Map<ExtensionTier, Int>) -> Unit = {},
    scrollToTopTrigger: Int = 0,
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

    val segments = WellbeingPalette.chartSegments()
    val otherColor = if (com.example.ui.theme.LocalGlassTokens.current.isDark) Color(0xFF3E3B35) else Color(0xFFDCD6CC)
    val donutSlices = remember(topApps, totalToday, segments, otherColor) {
        val topSum = topApps.sumOf { it.second }
        val other = (totalToday - topSum).coerceAtLeast(0L)
        buildList {
            topApps.forEachIndexed { idx, (_, min) ->
                add(min to segments.getOrElse(idx) { otherColor })
            }
            if (other > 0L) add(other to otherColor)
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Video Frame 00:01 Header: bold title + solid green "+ محدودیت جدید" pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "محدودیت برنامه‌ها" else "App limits",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = WellbeingPalette.primaryText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onCreateTimer,
                    shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WellbeingPalette.accent(),
                        contentColor = WellbeingPalette.onAccent()
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("limits_quick_create_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFa) "محدودیت جدید" else "New limit",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Video Card 1: Centered thick multi-segment donut + Most used apps inside same card
        item {
            WellbeingCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        WellbeingDonutGauge(
                            slices = donutSlices,
                            centerValue = formatDuration(totalToday, strings),
                            centerLabel = if (isFa) "مصرف امروز" else "Used today",
                            chartSize = 196.dp,
                            strokeWidth = 16.dp
                        )
                    }

                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (isFa) "پرمصرف‌ترین برنامه‌ها" else "Most used apps",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = WellbeingPalette.primaryText()
                        )
                        if (topApps.isNotEmpty()) {
                            topApps.forEachIndexed { idx, (app, mins) ->
                                val barColor = segments.getOrElse(idx) { otherColor }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(barColor)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    FocusAppIcon(
                                        packageId = app.packageId,
                                        label = app.label,
                                        size = 32.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = WellbeingPalette.primaryText(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatDuration(mins, strings),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = WellbeingPalette.accent()
                                    )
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
        }

        // Video Card 2: Screen time goal arc gauge immediately below Card 1
        item {
            WellbeingCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "هدف زمان صفحه‌نمایش" else "Screen time goal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = WellbeingPalette.primaryText()
                        )
                        Surface(
                            onClick = { showGoalEditor = true },
                            shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                            color = WellbeingPalette.subtleSurface(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("limits_goal_pill")
                        ) {
                            Text(
                                text = if (isFa) "ویرایش" else "Edit",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = WellbeingPalette.primaryText(),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        ScreenTimeGoalGauge(
                            progress = goalProgress,
                            centerValue = formatDuration(dailyGoalMinutes, strings),
                            centerSubtitle = if (isFa) "سقف روزانه" else "Daily limit",
                            arcWidth = 216.dp,
                            strokeWidth = 14.dp,
                            onClick = { showGoalEditor = true }
                        )
                    }
                    Text(
                        text = if (totalToday >= dailyGoalMinutes) {
                            if (isFa) "به سقف هدف روزانه رسیدید" else "Daily screen time goal reached"
                        } else {
                            if (isFa) "${formatDuration(goalRemaining, strings)} از هدف امروز باقی مانده"
                            else "${formatDuration(goalRemaining, strings)} remaining in today's goal"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = WellbeingPalette.secondaryText()
                    )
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
                            val barColor = segments.getOrElse(idx) { otherColor }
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
                                .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.sm))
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
                                shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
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
                                    .clip(RoundedCornerShape(24.dp))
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
                                            color = if (remaining == 0L && rule.listType != PolicyListType.ALWAYS_ALLOWED) com.example.ui.theme.LocalGlassTokens.current.danger else WellbeingPalette.primaryText()
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { animProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.sm)),
                                        color = when {
                                            rule.listType == PolicyListType.ALWAYS_BLOCKED -> com.example.ui.theme.LocalGlassTokens.current.danger
                                            progress >= 0.9f -> com.example.ui.theme.LocalGlassTokens.current.warning
                                            else -> WellbeingPalette.accent()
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

        // (Screen time goal arc card moved immediately below Card 1 to match video frame 00:01)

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
                            .clip(RoundedCornerShape(999.dp))
                            .background(WellbeingPalette.subtleSurface())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = null,
                            tint = WellbeingPalette.accent(),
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

        item {
            ExtensionQuotaCard(
                quotaState = extensionQuotaState,
                onSaveQuotas = onSaveExtensionQuotas
            )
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
    com.example.ui.components.FocusCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = com.example.ui.theme.FocusRadius.xl,
        contentPadding = 18.dp,
        onClick = onClick
    ) {
        content()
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
            .clip(RoundedCornerShape(999.dp))
            .background(WellbeingPalette.subtleSurface())
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = WellbeingPalette.accent(),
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
                color = WellbeingPalette.accent()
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
                        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                        color = if (sliderVal.roundToInt().toLong() == preset) WellbeingPalette.accent() else WellbeingPalette.subtleSurface(),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = formatDuration(preset, strings),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sliderVal.roundToInt().toLong() == preset) WellbeingPalette.onAccent() else WellbeingPalette.primaryText()
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { onSave(sliderVal.roundToInt().toLong()) },
                shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WellbeingPalette.accent(),
                    contentColor = WellbeingPalette.onAccent()
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isFa) "ذخیره هدف" else "Save goal", fontWeight = FontWeight.SemiBold)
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
