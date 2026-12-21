package com.example.ui.screens.limits

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.PolicyListType
import com.example.data.model.TimerSchedule
import com.example.data.model.WellbeingAppCategory
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import kotlin.math.roundToInt

/**
 * Samsung Digital Wellbeing-inspired Set Timer screen:
 * - Bold "Set timer" header.
 * - Main crisp white card: Apps & categories, Timer name, Daily limit, App timer alerts.
 * - Standalone "+ Add schedule" white rounded pill card + list of schedules.
 * - Collapsed "Advanced settings" card (Weekly limit, Launch limit, List type, Strict mode, Shared quota).
 * - Floating bottom pill bar: Cancel | Save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetTimerView(
    installedApps: List<InstalledAppInfo>,
    draftRule: LimitTimerRule,
    onDraftChange: (LimitTimerRule) -> Unit,
    onOpenAppSelection: () -> Unit,
    onCancel: () -> Unit,
    onSave: (LimitTimerRule) -> Unit,
    onRequestOverride: ((packageId: String, minutes: Long, reason: String) -> Unit)? = null,
    availableDevices: List<com.example.data.model.DeviceRecord> = emptyList(),
    currentDeviceId: String = "",
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val isFa = lang == AppLanguage.FA

    var showAlertsSheet by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<TimerSchedule?>(null) }
    var showNewScheduleSheet by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showDurationSheet by remember { mutableStateOf(false) }

    val selectionSummary = remember(draftRule.packageIds, draftRule.categories, installedApps, isFa) {
        val catNames = draftRule.categories.map { if (isFa) it.labelFa else it.labelEn }
        val appNames = draftRule.packageIds.map { pkg ->
            appsLabelOrFallback(installedApps, pkg)
        }
        val all = (catNames + appNames).distinct()
        when {
            all.isEmpty() -> if (isFa) "هیچ‌کدام" else "None"
            all.size <= 3 -> all.joinToString(if (isFa) "، " else ", ")
            else -> all.take(2).joinToString(if (isFa) "، " else ", ") + " +${all.size - 2}"
        }
    }

    val alertsSummary = remember(draftRule.alertMinutesBefore, isFa) {
        if (draftRule.alertMinutesBefore.isEmpty()) {
            if (isFa) "بدون هشدار" else "No alerts"
        } else {
            val joined = draftRule.alertMinutesBefore.sorted().joinToString(if (isFa) "، " else ", ") { m ->
                if (isFa) "$m دقیقه" else if (m == 1) "1 minute" else "$m minutes"
            }
            if (isFa) "$joined قبل" else "$joined before"
        }
    }

    val canSave = draftRule.packageIds.isNotEmpty() || draftRule.categories.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = if (isFa) "تنظیم محدودیت" else "Set timer",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = WellbeingPalette.primaryText(),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            // Main unified white card matching reference screenshot
            item {
                Surface(
                    shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
                    color = WellbeingPalette.cardSurface(),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Row 1: Apps and app categories
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenAppSelection)
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                                .testTag("set_timer_apps_row")
                        ) {
                            Text(
                                text = if (isFa) "برنامه‌ها و دسته‌بندی‌ها" else "Apps and app categories",
                                style = MaterialTheme.typography.bodySmall,
                                color = WellbeingPalette.secondaryText()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = selectionSummary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = WellbeingPalette.primaryText(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        HorizontalDivider(
                            color = WellbeingPalette.hairlineDivider(),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )

                        // Row 2: App timer name
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            if (draftRule.name.isEmpty()) {
                                Text(
                                    text = if (isFa) "نام محدودیت" else "App timer name",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = WellbeingPalette.secondaryText()
                                )
                            }
                            BasicTextField(
                                value = draftRule.name,
                                onValueChange = { onDraftChange(draftRule.copy(name = it.take(50))) },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = WellbeingPalette.primaryText(),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(WellbeingPalette.accent()),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("set_timer_name_input")
                            )
                        }

                        HorizontalDivider(
                            color = WellbeingPalette.hairlineDivider(),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )

                        // Row 3: Daily limit duration — One UI 9 large tap target + quick pill presets
                        if (draftRule.listType == PolicyListType.LIMITED || draftRule.listType == PolicyListType.FOCUS_ALLOWED) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showDurationSheet = true }
                                    .padding(horizontal = 20.dp, vertical = 16.dp)
                                    .testTag("set_timer_duration_row"),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (isFa) "سقف مصرف روزانه" else "Daily limit",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = WellbeingPalette.primaryText(),
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = if (isFa) "برای چرخ‌دنده دقیق ضربه بزنید" else "Tap for precision wheel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WellbeingPalette.secondaryText()
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = WellbeingPalette.accent().copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = formatDuration(draftRule.dailyLimitMinutes, strings),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            color = WellbeingPalette.accent(),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(0L, 15L, 30L, 60L, 120L).forEach { preset ->
                                        val active = draftRule.dailyLimitMinutes == preset
                                        val label = when {
                                            preset == 0L -> if (isFa) "فوری" else "0m"
                                            preset < 60L -> if (isFa) "${preset}د" else "${preset}m"
                                            else -> if (isFa) "${preset / 60}س" else "${preset / 60}h"
                                        }
                                        Surface(
                                            onClick = {
                                                onDraftChange(
                                                    draftRule.copy(
                                                        dailyLimitMinutes = preset,
                                                        weeklyLimitMinutes = (preset * 7L).coerceAtMost(10080L)
                                                    )
                                                )
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (active) WellbeingPalette.accent() else WellbeingPalette.subtleSurface(),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (active) WellbeingPalette.onAccent() else WellbeingPalette.primaryText()
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = WellbeingPalette.hairlineDivider(),
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }

                        // Row 4: App timer alerts (matching reference screenshot blue subtitle!)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAlertsSheet = true }
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                                .testTag("set_timer_alerts_row")
                        ) {
                            Text(
                                text = if (isFa) "هشدارهای محدودیت" else "App timer alerts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = WellbeingPalette.primaryText()
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = alertsSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WellbeingPalette.accent()
                            )
                        }
                    }
                }
            }

            // Standalone "+ Add schedule" white rounded pill card matching reference!
            item {
                Surface(
                    onClick = { showNewScheduleSheet = true },
                    shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
                    color = WellbeingPalette.cardSurface(),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("add_schedule_pill_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = WellbeingPalette.accent(),
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = if (isFa) "افزودن برنامه زمانی" else "Add schedule",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = WellbeingPalette.primaryText()
                        )
                    }
                }
            }

            // Configured schedules list
            if (draftRule.schedules.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
                        color = WellbeingPalette.cardSurface(),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            draftRule.schedules.forEachIndexed { idx, sch ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingSchedule = sch }
                                        .padding(horizontal = 20.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = WellbeingPalette.accent(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sch.formattedRange(),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WellbeingPalette.primaryText()
                                        )
                                        Text(
                                            text = sch.formattedDays(isFa),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WellbeingPalette.secondaryText()
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            onDraftChange(draftRule.copy(schedules = draftRule.schedules.filterNot { it.id == sch.id }))
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = if (isFa) "حذف" else "Delete",
                                            tint = WellbeingPalette.secondaryText()
                                        )
                                    }
                                }
                                if (idx < draftRule.schedules.lastIndex) {
                                    HorizontalDivider(
                                        color = WellbeingPalette.hairlineDivider(),
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Collapsed Advanced settings card (keeps main Set Timer clean!)
            item {
                Surface(
                    shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
                    color = WellbeingPalette.cardSurface(),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvanced = !showAdvanced }
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                                .testTag("set_timer_advanced_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isFa) "تنظیمات پیشرفته" else "Advanced settings",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = WellbeingPalette.primaryText()
                            )
                            Icon(
                                imageVector = if (showAdvanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = WellbeingPalette.secondaryText()
                            )
                        }

                        AnimatedVisibility(
                            visible = showAdvanced,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                HorizontalDivider(color = WellbeingPalette.hairlineDivider())

                                // Limit type (Limited / Blacklist / Whitelist / Focus Allowed)
                                Text(
                                    text = if (isFa) "نوع قانون" else "Rule type",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = WellbeingPalette.secondaryText()
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PolicyListType.entries.forEach { type ->
                                        FilterChip(
                                            selected = draftRule.listType == type,
                                            onClick = { onDraftChange(draftRule.copy(listType = type)) },
                                            label = { Text(if (isFa) type.labelFa else type.labelEn) }
                                        )
                                    }
                                }

                                // Weekly limit
                                Column {
                                    Text(
                                        text = if (isFa) "سقف هفتگی: ${formatDuration(draftRule.weeklyLimitMinutes, strings)}"
                                        else "Weekly limit: ${formatDuration(draftRule.weeklyLimitMinutes, strings)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = WellbeingPalette.primaryText()
                                    )
                                    Slider(
                                        value = draftRule.weeklyLimitMinutes.toFloat().coerceIn(30f, 2520f),
                                        onValueChange = { onDraftChange(draftRule.copy(weeklyLimitMinutes = (it / 30f).roundToInt() * 30L)) },
                                        valueRange = 30f..2520f
                                    )
                                }

                                // App Launch Limit
                                Column {
                                    Text(
                                        text = if (isFa) {
                                            if (draftRule.maxLaunchesPerDay == 0L) "محدودیت دفعات باز کردن: نامحدود"
                                            else "محدودیت دفعات باز کردن: ${draftRule.maxLaunchesPerDay} بار در روز"
                                        } else {
                                            if (draftRule.maxLaunchesPerDay == 0L) "App launch limit: Unlimited"
                                            else "App launch limit: ${draftRule.maxLaunchesPerDay} / day"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = WellbeingPalette.primaryText()
                                    )
                                    Slider(
                                        value = draftRule.maxLaunchesPerDay.toFloat().coerceIn(0f, 100f),
                                        onValueChange = { onDraftChange(draftRule.copy(maxLaunchesPerDay = it.roundToInt().toLong())) },
                                        valueRange = 0f..100f
                                    )
                                }

                                // 3-way per-rule multi-device sync scope selector
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isFa) "نحوه اعمال روی چند گوشی (همگام‌سازی)" else "Multi-device sync scope",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = WellbeingPalette.primaryText()
                                    )
                                    val activeScope = draftRule.syncScope
                                    Text(
                                        text = when (activeScope) {
                                            com.example.data.model.PolicySyncScope.SHARED_ALL ->
                                                if (isFa) "مصرف همه گوشی‌ها روی همین اکانت با هم جمع می‌شود (مثلاً یوتیوب روزی ۲ ساعت در مجموع)."
                                                else "Usage combines across all phones on this account (e.g., 2h YouTube total)."
                                            com.example.data.model.PolicySyncScope.SEPARATE_PER_DEVICE ->
                                                if (isFa) "هر گوشی سهمیه کامل خودش را به‌صورت جداگانه دارد."
                                                else "Each phone gets the full quota independently."
                                            com.example.data.model.PolicySyncScope.LOCAL_ONLY ->
                                                if (isFa) "این قانون فقط روی همین گوشی اعمال می‌شود."
                                                else "This rule applies only to this phone."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WellbeingPalette.secondaryText()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        com.example.data.model.PolicySyncScope.entries.forEach { scope ->
                                            val selected = activeScope == scope
                                            Surface(
                                                shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.pill),
                                                color = if (selected) WellbeingPalette.accent() else WellbeingPalette.subtleSurface(),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.pill))
                                                    .clickable {
                                                        onDraftChange(
                                                            draftRule.copy(
                                                                syncScope = scope,
                                                                sharedQuota = scope == com.example.data.model.PolicySyncScope.SHARED_ALL
                                                            )
                                                        )
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                                    Text(
                                                        text = if (isFa) scope.labelFa else scope.labelEn,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else WellbeingPalette.primaryText(),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Specific target device selector chips (All / Specific Phone(s) / This Phone Only)
                                    if (availableDevices.isNotEmpty() || currentDeviceId.isNotBlank()) {
                                        Text(
                                            text = if (isFa) "گوشی‌های هدف قفل" else "Target phones for lock",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = WellbeingPalette.primaryText(),
                                            modifier = Modifier.padding(top = 6.dp)
                                        )
                                        val isAll = draftRule.targetDeviceIds.isEmpty() &&
                                            draftRule.syncScope != com.example.data.model.PolicySyncScope.LOCAL_ONLY
                                        val isOnlyThis = currentDeviceId.isNotBlank() &&
                                            draftRule.targetDeviceIds == listOf(currentDeviceId)
                                        androidx.compose.foundation.lazy.LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            item {
                                                androidx.compose.material3.FilterChip(
                                                    selected = isAll,
                                                    onClick = {
                                                        onDraftChange(
                                                            draftRule.copy(
                                                                targetDeviceIds = emptyList(),
                                                                syncScope = com.example.data.model.PolicySyncScope.SHARED_ALL,
                                                                sharedQuota = true
                                                            )
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = if (isFa) "همه گوشی‌ها" else "All phones",
                                                            fontWeight = if (isAll) FontWeight.Bold else FontWeight.Medium
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("target_device_all")
                                                )
                                            }
                                            if (currentDeviceId.isNotBlank()) {
                                                item {
                                                    androidx.compose.material3.FilterChip(
                                                        selected = isOnlyThis,
                                                        onClick = {
                                                            onDraftChange(
                                                                draftRule.copy(
                                                                    targetDeviceIds = listOf(currentDeviceId),
                                                                    syncScope = com.example.data.model.PolicySyncScope.LOCAL_ONLY,
                                                                    sharedQuota = false
                                                                )
                                                            )
                                                        },
                                                        label = {
                                                            Text(
                                                                text = if (isFa) "فقط همین گوشی" else "This phone only",
                                                                fontWeight = if (isOnlyThis) FontWeight.Bold else FontWeight.Medium
                                                            )
                                                        },
                                                        modifier = Modifier
                                                            .height(48.dp)
                                                            .testTag("target_device_self")
                                                    )
                                                }
                                            }
                                            availableDevices
                                                .filter { it.id.isNotBlank() && !it.revoked }
                                                .forEach { dev ->
                                                    val checked = dev.id in draftRule.targetDeviceIds
                                                    item(key = dev.id) {
                                                        androidx.compose.material3.FilterChip(
                                                            selected = checked,
                                                            onClick = {
                                                                val nextSet = draftRule.targetDeviceIds.toMutableSet()
                                                                if (checked) nextSet.remove(dev.id) else nextSet.add(dev.id)
                                                                onDraftChange(
                                                                    draftRule.copy(
                                                                        targetDeviceIds = nextSet.toList(),
                                                                        syncScope = when {
                                                                            nextSet.isEmpty() -> com.example.data.model.PolicySyncScope.SHARED_ALL
                                                                            nextSet.size == 1 && nextSet.first() == currentDeviceId -> com.example.data.model.PolicySyncScope.LOCAL_ONLY
                                                                            else -> com.example.data.model.PolicySyncScope.SEPARATE_PER_DEVICE
                                                                        },
                                                                        sharedQuota = nextSet.isEmpty()
                                                                    )
                                                                )
                                                            },
                                                            label = {
                                                                Text(
                                                                    text = dev.deviceName.ifBlank { dev.model.ifBlank { dev.id.take(6) } },
                                                                    fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium
                                                                )
                                                            },
                                                            modifier = Modifier
                                                                .height(48.dp)
                                                                .testTag("target_device_${dev.id}")
                                                        )
                                                    }
                                                }
                                        }
                                    }
                                }

                                // Strict Mode toggle
                                AdvancedToggleLine(
                                    title = if (isFa) "حالت سخت‌گیرانه (Strict Mode)" else "Strict Mode",
                                    subtitle = if (isFa) "قفل محدودیت تا پایان بازه زمانی" else "Prevents bypassing or relaxing until reset",
                                    checked = draftRule.strictLocked,
                                    onCheckedChange = { onDraftChange(draftRule.copy(strictLocked = it)) }
                                )

                                // Holiday exemption
                                AdvancedToggleLine(
                                    title = if (isFa) "معافیت روزهای تعطیل" else "Exempt holidays",
                                    subtitle = if (isFa) "در روزهای تعطیل محدودیت نرم‌تر شود" else "Pause daily limit on holidays",
                                    checked = draftRule.holidayExempt,
                                    onCheckedChange = { onDraftChange(draftRule.copy(holidayExempt = it)) }
                                )

                                if (onRequestOverride != null && draftRule.packageIds.isNotEmpty() && !draftRule.strictLocked) {
                                    OutlinedButton(
                                        onClick = {
                                            onRequestOverride(
                                                draftRule.packageIds.first(),
                                                5L,
                                                if (isFa) "نیاز فوری" else "Urgent need"
                                            )
                                        },
                                        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.pill),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isFa) "درخواست مجوز اضطراری ۵ دقیقه‌ای" else "Request 5m emergency override")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Cancel | Save pill bar matching reference screenshot!
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.pill),
                color = WellbeingPalette.cardSurface(),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 320.dp)
                    .height(54.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.pill),
                        ambientColor = Color(0xFF111827).copy(alpha = 0.10f),
                        spotColor = Color(0xFF111827).copy(alpha = 0.14f)
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("set_timer_cancel_button")
                    ) {
                        Text(
                            text = if (isFa) "انصراف" else "Cancel",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = WellbeingPalette.primaryText()
                        )
                    }
                    VerticalDivider(
                        modifier = Modifier.height(22.dp),
                        color = WellbeingPalette.hairlineDivider()
                    )
                    TextButton(
                        onClick = { if (canSave) onSave(draftRule) },
                        enabled = canSave,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("set_timer_save_button")
                    ) {
                        Text(
                            text = if (isFa) "ذخیره" else "Save",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canSave) WellbeingPalette.accent() else WellbeingPalette.secondaryText().copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }

    if (showAlertsSheet) {
        AlertsPickerSheet(
            selectedAlerts = draftRule.alertMinutesBefore.toSet(),
            onDismiss = { showAlertsSheet = false },
            onSave = { next ->
                onDraftChange(draftRule.copy(alertMinutesBefore = next.sorted()))
                showAlertsSheet = false
            }
        )
    }

    if (showNewScheduleSheet) {
        ScheduleEditorSheet(
            initialSchedule = null,
            onDismiss = { showNewScheduleSheet = false },
            onSave = { sch ->
                onDraftChange(draftRule.copy(schedules = draftRule.schedules + sch))
                showNewScheduleSheet = false
            }
        )
    }

    editingSchedule?.let { target ->
        ScheduleEditorSheet(
            initialSchedule = target,
            onDismiss = { editingSchedule = null },
            onSave = { updated ->
                onDraftChange(
                    draftRule.copy(
                        schedules = draftRule.schedules.map { if (it.id == target.id) updated else it }
                    )
                )
                editingSchedule = null
            },
            onDelete = {
                onDraftChange(draftRule.copy(schedules = draftRule.schedules.filterNot { it.id == target.id }))
                editingSchedule = null
            }
        )
    }

    if (showDurationSheet) {
        com.example.ui.components.OneUiDurationPickerSheet(
            currentMinutes = draftRule.dailyLimitMinutes,
            onDismiss = { showDurationSheet = false },
            onSave = { mins ->
                onDraftChange(
                    draftRule.copy(
                        dailyLimitMinutes = mins,
                        weeklyLimitMinutes = (mins * 7L).coerceAtMost(10080L)
                    )
                )
                showDurationSheet = false
            }
        )
    }
}

@Composable
private fun AdvancedToggleLine(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = WellbeingPalette.primaryText()
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = WellbeingPalette.secondaryText()
            )
        }
        com.example.ui.components.FocusToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescriptionLabel = title
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertsPickerSheet(
    selectedAlerts: Set<Int>,
    onDismiss: () -> Unit,
    onSave: (Set<Int>) -> Unit
) {
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val options = listOf(1, 5, 10, 15, 30)
    var current by remember { mutableStateOf(selectedAlerts) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = WellbeingPalette.cardSurface()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isFa) "هشدار قبل از پایان سهمیه" else "App timer alerts",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = WellbeingPalette.primaryText(),
                modifier = Modifier.padding(bottom = 6.dp)
            )
            options.forEach { mins ->
                val checked = mins in current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            current = if (checked) current - mins else current + mins
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            current = if (it) current + mins else current - mins
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = WellbeingPalette.accent(),
                            checkmarkColor = WellbeingPalette.onAccent()
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isFa) "$mins دقیقه قبل" else if (mins == 1) "1 minute before" else "$mins minutes before",
                        style = MaterialTheme.typography.bodyLarge,
                        color = WellbeingPalette.primaryText()
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { onSave(current) },
                shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WellbeingPalette.accent(),
                    contentColor = WellbeingPalette.onAccent()
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isFa) "تأیید" else "Done", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun appsLabelOrFallback(apps: List<InstalledAppInfo>, pkg: String): String =
    apps.firstOrNull { it.packageId == pkg }?.label ?: pkg.substringAfterLast('.')
