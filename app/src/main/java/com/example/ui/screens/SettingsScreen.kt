package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryProfile
import com.example.data.model.AppLanguage
import com.example.data.model.OfflinePolicy
import com.example.data.model.PermissionStatuses
import com.example.data.model.SyncState
import com.example.data.model.ThemeMode
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.components.FocusToggleRow
import com.example.ui.components.GlassPill
import com.example.ui.components.SyncStatusGlassPill
import com.example.ui.i18n.formatTimeOfDay
import com.example.ui.screens.limits.WellbeingPalette
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsPage {
    HUB,
    APPEARANCE,
    WELLBEING,
    BATTERY_SYNC,
    PERMISSIONS,
    PRIVACY
}

/**
 * Clean, uncluttered categorized Settings hub inspired by Samsung Digital Wellbeing & Material 3.
 * Keeps root view to a few scannable rows while moving detailed controls into focused sub-pages.
 */
@Composable
fun SettingsScreen(
    userEmail: String,
    userName: String,
    isSignedIn: Boolean = true,
    prefs: AppPreferences,
    hasUsagePermission: Boolean,
    hasNotifPermission: Boolean,
    permissionStatuses: PermissionStatuses = PermissionStatuses(
        usageAccess = hasUsagePermission,
        notifications = hasNotifPermission
    ),
    isSystemPowerSaveMode: Boolean = false,
    pendingQueueCount: Int,
    syncState: SyncState = SyncState.ONLINE,
    lastSyncEpochMs: Long = 0L,
    lastSyncError: String? = null,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetOfflinePolicy: (OfflinePolicy) -> Unit,
    onSetBatteryProfile: (BatteryProfile) -> Unit = {},
    onSetReduceMotion: (Boolean) -> Unit,
    onSetBlurEnabled: (Boolean) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetBreakRemindersEnabled: (Boolean) -> Unit,
    onSetMindfulPauseEnabled: (Boolean) -> Unit = {},
    onSetBedtimeConfig: (Boolean, Int, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onSetDailyFocusGoalMinutes: (Long) -> Unit = {},
    onGrantUsageAccess: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onGrantOverlayAccess: () -> Unit = {},
    onGrantBatteryUnrestricted: () -> Unit = {},
    onGrantExactAlarms: () -> Unit = {},
    onGrantDndAccess: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onForceSync: () -> Unit,
    onRefreshReservations: () -> Unit = {},
    onDeleteReports: () -> Unit,
    onDeleteAccountData: () -> Unit,
    onSignOut: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = prefs.language == AppLanguage.FA
    val layoutDirection = LocalLayoutDirection.current
    val dirSign = if (layoutDirection == LayoutDirection.Rtl) -1 else 1

    var page by remember { mutableStateOf(SettingsPage.HUB) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = page != SettingsPage.HUB) {
        page = SettingsPage.HUB
    }

    val topTitle = when (page) {
        SettingsPage.HUB -> strings.settingsTitle
        SettingsPage.APPEARANCE -> if (isFa) "ظاهر و زبان" else "Appearance & language"
        SettingsPage.WELLBEING -> if (isFa) "سلامت دیجیتال و خواب" else "Wellbeing & bedtime"
        SettingsPage.BATTERY_SYNC -> if (isFa) "باتری و همگام‌سازی" else "Battery & sync"
        SettingsPage.PERMISSIONS -> strings.permissionsTitle
        SettingsPage.PRIVACY -> strings.privacySection
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WellbeingPalette.pageBackground())
    ) {
        if (page != SettingsPage.HUB || onBack != null) {
            FocusSecondaryTopBar(
                title = topTitle,
                onBack = {
                    if (page != SettingsPage.HUB) page = SettingsPage.HUB
                    else onBack?.invoke()
                }
            )
        }

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (prefs.reduceMotion) {
                    fadeIn(FocusMotion.fastTween(true)) togetherWith fadeOut(FocusMotion.fastTween(true))
                } else if (targetState == SettingsPage.HUB) {
                    (slideInHorizontally(FocusMotion.standardSpring(false)) { -it / 6 * dirSign } + fadeIn(FocusMotion.fastTween(false))) togetherWith
                        (slideOutHorizontally(FocusMotion.standardSpring(false)) { it / 4 * dirSign } + fadeOut(FocusMotion.fastTween(false)))
                } else {
                    (slideInHorizontally(FocusMotion.standardSpring(false)) { it / 4 * dirSign } + fadeIn(FocusMotion.fastTween(false))) togetherWith
                        (slideOutHorizontally(FocusMotion.standardSpring(false)) { -it / 6 * dirSign } + fadeOut(FocusMotion.fastTween(false)))
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "settings_page_transition"
        ) { currentPage ->
            when (currentPage) {
                SettingsPage.HUB -> {
                    val allPermsOk = permissionStatuses.grantedCount == permissionStatuses.totalCount
                    val themeLabel = when (prefs.themeMode) {
                        ThemeMode.SYSTEM -> strings.themeSystem
                        ThemeMode.LIGHT -> strings.themeLight
                        ThemeMode.DARK -> strings.themeDark
                    }
                    val langLabel = if (isFa) "فارسی" else "English"
                    val batterySummary = buildString {
                        append(if (isFa) prefs.batteryProfile.labelFa else prefs.batteryProfile.labelEn)
                        if (isSystemPowerSaveMode) {
                            append(if (isFa) " • ذخیره انرژی سیستم فعال" else " • System saver on")
                        }
                    }
                    val wellbeingSummary = if (prefs.bedtimeEnabled) {
                        "${formatTimeOfDay(prefs.bedtimeStartMin)}–${formatTimeOfDay(prefs.bedtimeEndMin)} • ${prefs.dailyFocusGoalMinutes} ${strings.minutesShort}"
                    } else {
                        if (isFa) "هدف تمرکز: ${prefs.dailyFocusGoalMinutes} دقیقه" else "Focus goal: ${prefs.dailyFocusGoalMinutes}m"
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Compact Account Card
                        item {
                            SettingsGroupCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(WellbeingPalette.selectedBlue.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AccountCircle,
                                            contentDescription = null,
                                            tint = WellbeingPalette.selectedBlue,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = userName.ifBlank { "FocusSync" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WellbeingPalette.primaryText(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isSignedIn && userEmail.isNotBlank()) userEmail
                                            else if (isFa) "حالت محلی آفلاین" else "Local offline mode",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WellbeingPalette.secondaryText(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSignedIn) {
                                        TextButton(
                                            onClick = onSignOut,
                                            modifier = Modifier.testTag("sign_out_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.signOut)
                                        }
                                    } else {
                                        Button(
                                            onClick = onSignOut,
                                            shape = RoundedCornerShape(999.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("settings_sign_in_button")
                                        ) {
                                            Text(if (isFa) "ورود" else "Sign in")
                                        }
                                    }
                                }
                            }
                        }

                        // Battery & Performance Card (Clean & Highlighted)
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    icon = Icons.Rounded.BatterySaver,
                                    iconTint = Color(0xFF10B981),
                                    title = if (isFa) "باتری و همگام‌سازی" else "Battery & sync",
                                    subtitle = batterySummary,
                                    trailing = {
                                        val (syncTint, syncIcon) = when (syncState) {
                                            SyncState.ONLINE -> Color(0xFF10B981) to Icons.Rounded.CloudDone
                                            SyncState.SYNCING -> WellbeingPalette.selectedBlue to Icons.Rounded.Sync
                                            SyncState.SYNC_PENDING -> Color(0xFFF59E0B) to Icons.Rounded.Sync
                                            SyncState.SYNC_FAILED -> Color(0xFFEF4444) to Icons.Rounded.ErrorOutline
                                            SyncState.OFFLINE -> WellbeingPalette.secondaryText() to Icons.Rounded.CloudOff
                                        }
                                        Icon(syncIcon, contentDescription = null, tint = syncTint, modifier = Modifier.size(20.dp))
                                    },
                                    onClick = { page = SettingsPage.BATTERY_SYNC },
                                    tag = "settings_nav_battery_sync"
                                )
                                RowDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF10B981),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isFa) "بدون اجرا و اسکن مداوم پس‌زمینه • همگام‌سازی هوشمند بر اساس تغییر"
                                        else "Zero continuous background polling • Delta-only smart sync",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WellbeingPalette.secondaryText()
                                    )
                                }
                            }
                        }

                        // Core Preferences Card (Only 3 crisp rows!)
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    icon = Icons.Filled.Security,
                                    iconTint = if (allPermsOk) Color(0xFF10B981) else Color(0xFFF59E0B),
                                    title = strings.permissionsTitle,
                                    subtitle = if (allPermsOk) {
                                        if (isFa) "همه مجوزها فعال است" else "All permissions granted"
                                    } else {
                                        if (isFa) "برای مسدودسازی و دقت کامل بررسی کنید" else "Review for full accuracy"
                                    },
                                    trailing = {
                                        GlassPill(
                                            text = "${permissionStatuses.grantedCount}/${permissionStatuses.totalCount}",
                                            color = if (allPermsOk) tokens.online else tokens.warning
                                        )
                                    },
                                    onClick = { page = SettingsPage.PERMISSIONS },
                                    tag = "settings_nav_permissions"
                                )
                                RowDivider()
                                SettingsNavRow(
                                    icon = Icons.Filled.Bedtime,
                                    iconTint = Color(0xFF6366F1),
                                    title = if (isFa) "سلامت دیجیتال و خواب" else "Wellbeing & bedtime",
                                    subtitle = wellbeingSummary,
                                    onClick = { page = SettingsPage.WELLBEING },
                                    tag = "settings_nav_wellbeing"
                                )
                                RowDivider()
                                SettingsNavRow(
                                    icon = Icons.Filled.Palette,
                                    iconTint = WellbeingPalette.selectedBlue,
                                    title = if (isFa) "ظاهر و زبان" else "Appearance & language",
                                    subtitle = "$langLabel • $themeLabel",
                                    onClick = { page = SettingsPage.APPEARANCE },
                                    tag = "settings_nav_appearance"
                                )
                            }
                        }

                        // Privacy Card
                        item {
                            SettingsGroupCard {
                                SettingsNavRow(
                                    icon = Icons.Filled.PrivacyTip,
                                    iconTint = WellbeingPalette.secondaryText(),
                                    title = strings.privacySection,
                                    subtitle = if (isFa) "مدیریت گزارش‌ها و حذف اطلاعات" else "Manage reports & account data",
                                    onClick = { page = SettingsPage.PRIVACY },
                                    tag = "settings_nav_privacy"
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(28.dp)) }
                    }
                }

                SettingsPage.APPEARANCE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsGroupCard {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.Language, contentDescription = null, tint = WellbeingPalette.selectedBlue, modifier = Modifier.size(20.dp))
                                        Text(strings.languageSection, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = WellbeingPalette.primaryText())
                                    }
                                    val langs = listOf(AppLanguage.FA to "فارسی (RTL)", AppLanguage.EN to "English (LTR)")
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        langs.forEachIndexed { idx, (lang, label) ->
                                            SegmentedButton(
                                                selected = prefs.language == lang,
                                                onClick = { onSetLanguage(lang) },
                                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = langs.size),
                                                modifier = Modifier.testTag(if (lang == AppLanguage.FA) "lang_fa_pill" else "lang_en_pill")
                                            ) {
                                                Text(label, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SettingsGroupCard {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.Palette, contentDescription = null, tint = WellbeingPalette.selectedBlue, modifier = Modifier.size(20.dp))
                                        Text(strings.appearanceSection, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = WellbeingPalette.primaryText())
                                    }
                                    val themes = listOf(
                                        ThemeMode.SYSTEM to strings.themeSystem,
                                        ThemeMode.LIGHT to strings.themeLight,
                                        ThemeMode.DARK to strings.themeDark
                                    )
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        themes.forEachIndexed { idx, (mode, label) ->
                                            SegmentedButton(
                                                selected = prefs.themeMode == mode,
                                                onClick = { onSetThemeMode(mode) },
                                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = themes.size)
                                            ) {
                                                Text(label, maxLines = 1)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    FocusToggleRow(
                                        title = strings.reduceMotionLabel,
                                        subtitle = if (isFa) "کاهش مصرف GPU و انیمیشن‌های سنگین" else "Reduces GPU load & animations",
                                        checked = prefs.reduceMotion,
                                        onCheckedChange = onSetReduceMotion
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    FocusToggleRow(
                                        title = if (isFa) "افکت بلور کپسول ناوبری" else "Capsule backdrop blur",
                                        subtitle = if (isFa) "در حالت فوق‌اقتصادی برای صرفه‌جویی باتری خاموش می‌شود" else "Auto-disabled in Ultra Saver mode to save GPU battery",
                                        checked = prefs.blurEnabled,
                                        onCheckedChange = onSetBlurEnabled
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsPage.WELLBEING -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FocusToggleRow(
                                        title = strings.bedtimeTitle,
                                        subtitle = "${formatTimeOfDay(prefs.bedtimeStartMin)} – ${formatTimeOfDay(prefs.bedtimeEndMin)}",
                                        checked = prefs.bedtimeEnabled,
                                        onCheckedChange = {
                                            onSetBedtimeConfig(it, prefs.bedtimeStartMin, prefs.bedtimeEndMin, prefs.bedtimeDndEnabled)
                                        }
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    FocusToggleRow(
                                        title = strings.bedtimeDndLabel,
                                        checked = prefs.bedtimeDndEnabled,
                                        onCheckedChange = {
                                            onSetBedtimeConfig(prefs.bedtimeEnabled, prefs.bedtimeStartMin, prefs.bedtimeEndMin, it)
                                        }
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    FocusToggleRow(
                                        title = strings.mindfulPauseLabel,
                                        subtitle = strings.mindfulPauseDesc,
                                        checked = prefs.mindfulPauseEnabled,
                                        onCheckedChange = onSetMindfulPauseEnabled
                                    )
                                }
                            }
                        }
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.Flag, contentDescription = null, tint = WellbeingPalette.selectedBlue, modifier = Modifier.size(18.dp))
                                        Text(strings.dailyFocusGoalTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = WellbeingPalette.primaryText())
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(30L, 60L, 90L, 120L).forEach { mins ->
                                            FilterChip(
                                                selected = prefs.dailyFocusGoalMinutes == mins,
                                                onClick = { onSetDailyFocusGoalMinutes(mins) },
                                                label = { Text("$mins ${strings.minutesShort}") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsPage.BATTERY_SYNC -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Battery Optimization Profile Card
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(22.dp))
                                        Text(
                                            text = if (isFa) "پروفایل مصرف باتری" else "Battery profile",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WellbeingPalette.primaryText()
                                        )
                                    }
                                    val profiles = BatteryProfile.entries
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        profiles.forEachIndexed { idx, profile ->
                                            SegmentedButton(
                                                selected = prefs.batteryProfile == profile,
                                                onClick = { onSetBatteryProfile(profile) },
                                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = profiles.size),
                                                modifier = Modifier.testTag("battery_profile_${profile.name}")
                                            ) {
                                                Text(if (isFa) profile.labelFa else profile.labelEn, maxLines = 1)
                                            }
                                        }
                                    }
                                    val desc = when (prefs.batteryProfile) {
                                        BatteryProfile.ECO -> if (isFa) {
                                            "به‌روزرسانی آمار حداکثر هر ۶۰ ثانیه هنگام باز بودن اپ، تایمر در پس‌زمینه متوقف می‌شود و آپلود فقط هنگام تغییر واقعی مصرف انجام می‌گیرد."
                                        } else {
                                            "Stats refresh at most every 60s while foregrounded, ticker pauses in background, and cloud sync sends delta updates only."
                                        }
                                        BatteryProfile.BALANCED -> if (isFa) {
                                            "به‌روزرسانی هر ۳۰ ثانیه هنگام باز بودن برنامه با حفظ بهینه‌سازی پس‌زمینه و حافظه کش ۱۰ دقیقه‌ای برنامه‌ها."
                                        } else {
                                            "Refreshes every 30s in foreground while keeping background ticker paused and 10-min app icon/category caching."
                                        }
                                        BatteryProfile.ULTRA -> if (isFa) {
                                            "حداکثر صرفه‌جویی: به‌روزرسانی ۱۲۰ ثانیه‌ای، غیرفعال‌سازی خودکار بلور GPU و اسکن تاریخچه ۱۴ روزه برای کمترین مصرف انرژی."
                                        } else {
                                            "Max savings: 120s refresh, GPU capsule blur auto-off, and heavy 14-day history scans skipped."
                                        }
                                    }
                                    Text(text = desc, style = MaterialTheme.typography.bodySmall, color = WellbeingPalette.secondaryText())
                                    if (isSystemPowerSaveMode) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF10B981).copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = if (isFa) "حالت ذخیره باتری اندروید فعال است — بهینه‌سازی فوق‌اقتصادی به‌طور خودکار اعمال شد."
                                                else "Android Power Saver detected — extra battery savings applied automatically.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF047857),
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Offline Policy & Sync Diagnostics Card
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(strings.offlinePolicyLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = WellbeingPalette.primaryText())
                                    val policies = listOf(
                                        OfflinePolicy.STRICT to strings.offlineStrict,
                                        OfflinePolicy.FLEXIBLE to strings.offlineFlexible
                                    )
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        policies.forEachIndexed { idx, (policy, label) ->
                                            SegmentedButton(
                                                selected = prefs.offlinePolicy == policy,
                                                onClick = { onSetOfflinePolicy(policy) },
                                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = policies.size)
                                            ) {
                                                Text(label, maxLines = 1)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SyncStatusGlassPill(
                                            syncState = syncState,
                                            pendingCount = pendingQueueCount,
                                            onClick = onForceSync,
                                            modifier = Modifier.testTag("settings_sync_pill")
                                        )
                                        if (lastSyncEpochMs > 0L) {
                                            val formatted = remember(lastSyncEpochMs) {
                                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastSyncEpochMs))
                                            }
                                            Text(
                                                text = "${strings.lastSyncLabel} $formatted",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = WellbeingPalette.secondaryText()
                                            )
                                        }
                                    }
                                    if (!lastSyncError.isNullOrBlank() && syncState == SyncState.SYNC_FAILED) {
                                        Text(text = lastSyncError, style = MaterialTheme.typography.bodySmall, color = tokens.danger)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onForceSync,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.testTag("settings_sync_now_button")
                                        ) {
                                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.syncNow)
                                        }
                                        OutlinedButton(onClick = onRefreshReservations, shape = RoundedCornerShape(999.dp)) {
                                            Text(strings.refreshReservations)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsPage.PERMISSIONS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    PermissionActionRow(
                                        icon = Icons.Filled.QueryStats,
                                        title = strings.usageAccessLabel,
                                        description = strings.usageAccessDesc,
                                        granted = permissionStatuses.usageAccess,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantUsageAccess,
                                        tag = "perm_usage_access"
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    PermissionActionRow(
                                        icon = Icons.Filled.Notifications,
                                        title = strings.notifPermLabel,
                                        description = strings.notifPermDesc,
                                        granted = permissionStatuses.notifications,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onRequestNotifPermission,
                                        tag = "perm_notifications"
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    PermissionActionRow(
                                        icon = Icons.Filled.Layers,
                                        title = strings.overlayPermLabel,
                                        description = strings.overlayPermDesc,
                                        granted = permissionStatuses.overlay,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantOverlayAccess,
                                        tag = "perm_overlay"
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    PermissionActionRow(
                                        icon = Icons.Filled.BatteryChargingFull,
                                        title = strings.batteryPermLabel,
                                        description = strings.batteryPermDesc,
                                        granted = permissionStatuses.batteryUnrestricted,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantBatteryUnrestricted,
                                        tag = "perm_battery"
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    PermissionActionRow(
                                        icon = Icons.Filled.Alarm,
                                        title = strings.exactAlarmPermLabel,
                                        description = strings.exactAlarmPermDesc,
                                        granted = permissionStatuses.exactAlarms,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantExactAlarms,
                                        tag = "perm_exact_alarms"
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    PermissionActionRow(
                                        icon = Icons.Filled.DoNotDisturbOn,
                                        title = strings.dndPermLabel,
                                        description = strings.dndPermDesc,
                                        granted = permissionStatuses.dndAccess,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantDndAccess,
                                        tag = "perm_dnd"
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onOpenAppSettings)
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Filled.Tune, contentDescription = null, tint = WellbeingPalette.secondaryText(), modifier = Modifier.size(20.dp))
                                            Column {
                                                Text(strings.openAppSettingsLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = WellbeingPalette.primaryText())
                                                Text(strings.openAppSettingsDesc, style = MaterialTheme.typography.bodySmall, color = WellbeingPalette.secondaryText())
                                            }
                                        }
                                        IconButton(onClick = onOpenAppSettings, modifier = Modifier.testTag("open_app_settings_button")) {
                                            Icon(Icons.Filled.OpenInNew, contentDescription = strings.openAppSettingsLabel, tint = WellbeingPalette.selectedBlue)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    FocusToggleRow(
                                        title = strings.notificationsToggle,
                                        checked = prefs.notificationsEnabled,
                                        onCheckedChange = onSetNotificationsEnabled
                                    )
                                    HorizontalDivider(color = WellbeingPalette.hairlineDivider())
                                    FocusToggleRow(
                                        title = strings.breakReminderToggle,
                                        checked = prefs.breakRemindersEnabled,
                                        onCheckedChange = onSetBreakRemindersEnabled
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsPage.PRIVACY -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsGroupCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(strings.privacyPromise, style = MaterialTheme.typography.bodyMedium, color = WellbeingPalette.secondaryText())
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = onDeleteReports, shape = RoundedCornerShape(999.dp)) {
                                            Text(strings.deleteReports)
                                        }
                                        Button(
                                            onClick = { showDeleteConfirm = true },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.danger)
                                        ) {
                                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.deleteAccount)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteAccount) },
            text = { Text(strings.deleteConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccountData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.danger)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = WellbeingPalette.cardSurface(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = WellbeingPalette.hairlineDivider(),
        modifier = Modifier.padding(start = 58.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = WellbeingPalette.primaryText()
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = WellbeingPalette.secondaryText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = WellbeingPalette.secondaryText(),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    okLabel: String,
    missingLabel: String,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) tokens.online else WellbeingPalette.secondaryText(),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = WellbeingPalette.primaryText()
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = WellbeingPalette.secondaryText()
                )
            }
        }
        GlassPill(
            text = if (granted) okLabel else missingLabel,
            color = if (granted) tokens.online else tokens.warning,
            onClick = onClick,
            modifier = Modifier.testTag(tag)
        )
    }
}
