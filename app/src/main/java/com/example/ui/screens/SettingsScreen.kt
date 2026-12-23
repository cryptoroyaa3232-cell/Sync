package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryProfile
import com.example.domain.PerformanceMode
import com.example.domain.PerformanceModeResolver
import com.example.domain.ResolvedPerformanceState
import com.example.ui.components.PerformanceModesSection
import com.example.data.model.AppLanguage
import com.example.data.model.DeviceMode
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.OfflinePolicy
import com.example.data.model.PermissionStatuses
import com.example.data.model.SyncState
import com.example.data.model.ThemeMode
import com.example.ui.components.AppUpdateCard
import com.example.ui.components.ExtensionQuotaCard
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.FocusSyncPill
import com.example.ui.components.FocusToggleRow
import com.example.ui.components.GeminiApiKeyCard
import com.example.ui.components.HapticSettingsCard
import com.example.ui.components.ProtectionStatusCard
import com.example.ui.components.staggeredEntrance
import com.example.ui.haptics.HapticIntensity
import com.example.ui.haptics.HapticSettings
import com.example.update.UpdateCheckState
import com.example.ui.i18n.formatTimeOfDay
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Security
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private enum class SettingsPage {
    HUB,
    AI_ASSISTANT,
    APPEARANCE,
    WELLBEING,
    BATTERY_SYNC,
    PERMISSIONS,
    EXTERNAL_TIME,
    PRIVACY
}

@Composable
fun SettingsScreen(
    userEmail: String,
    userName: String,
    userPhotoUrl: String = "",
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
    resolvedPerformanceState: ResolvedPerformanceState? = null,
    onSelectPerformanceMode: (PerformanceMode) -> Unit = {},
    onClearPerfManualOverride: () -> Unit = {},
    onSetPerfAutoConsent: (Boolean) -> Unit = {},
    onSetPerfBatteryRules: (Boolean, Int, Int, Boolean, PerformanceMode) -> Unit = { _, _, _, _, _ -> },
    onSetPerfSchedule: (Boolean, Int, Int, PerformanceMode, PerformanceMode) -> Unit = { _, _, _, _, _ -> },
    onResetPerformanceModes: () -> Unit = {},
    onSetReduceMotion: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit = {},
    onSetHapticIntensity: (HapticIntensity) -> Unit = {},
    onSetHapticsInteractive: (Boolean) -> Unit = {},
    onSetHapticsOutcome: (Boolean) -> Unit = {},
    onSetHapticsSharedTime: (Boolean) -> Unit = {},
    onSetHapticsSync: (Boolean) -> Unit = {},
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
    onGrantAccessibility: () -> Unit = {},
    onSetTamperGuardEnabled: (Boolean) -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onForceSync: () -> Unit,
    onRefreshReservations: () -> Unit = {},
    onDeleteReports: () -> Unit,
    onDeleteAccountData: () -> Unit,
    onSignOut: () -> Unit,
    isProtectionActive: Boolean = false,
    extensionQuotaState: ExtensionQuotaState = ExtensionQuotaState(),
    onSaveExtensionQuotas: (Map<ExtensionTier, Int>) -> Unit = {},
    deviceMode: DeviceMode = DeviceMode.PERSONAL,
    geminiApiKey: String = "",
    geminiModel: String = "gemini-2.5-flash",
    isTestingGeminiKey: Boolean = false,
    geminiTestOk: Boolean? = null,
    geminiTestMessage: String? = null,
    onSaveGeminiKey: (String, String) -> Unit = { _, _ -> },
    onTestGeminiKey: (String, String) -> Unit = { _, _ -> },
    onClearGeminiKey: () -> Unit = {},
    onOpenGeminiAssistant: () -> Unit = {},
    availableGeminiModels: List<com.example.ai.GeminiModelInfo> = com.example.ai.GeminiAgentController.FALLBACK_MODELS,
    isLoadingGeminiModels: Boolean = false,
    geminiModelsError: String? = null,
    onFetchGeminiModels: (String) -> Unit = {},
    isSearchingOnlineModels: Boolean = false,
    onSearchOnlineGeminiModels: (String) -> Unit = {},
    geminiApiKeys: List<com.example.data.local.GeminiKeyEntry> = emptyList(),
    activeGeminiKeyIndex: Int = 0,
    onAddGeminiKey: (String, String) -> Unit = { _, _ -> },
    onRemoveGeminiKey: (String) -> Unit = {},
    onActivateGeminiKey: (String) -> Unit = {},
    hardwareSpecs: com.example.ui.theme.DeviceHardwareSpecs = com.example.ui.theme.DeviceHardwareSpecs(),
    onSetMotionTierPreference: (com.example.ui.theme.MotionTierPreference) -> Unit = {},
    onRequestRoleSwitch: () -> Unit = {},
    onRequestChangePin: () -> Unit = {},
    hasParentPin: Boolean = false,
    appLockEnabled: Boolean = false,
    biometricEnabled: Boolean = true,
    biometricAvailable: Boolean = false,
    strictDelayEnabled: Boolean = true,
    isDeviceAdminActive: Boolean = false,
    onSetAppLockEnabled: (Boolean) -> Unit = {},
    onSetBiometricEnabled: (Boolean) -> Unit = {},
    onSetStrictDelayEnabled: (Boolean) -> Unit = {},
    onToggleDeviceAdmin: (Boolean) -> Unit = {},
    openAiKeyInitially: Boolean = false,
    openPerformanceInitially: Boolean = false,
    openPermissionsInitially: Boolean = false,
    openExternalTimeInitially: Boolean = false,
    appVersionName: String = "2.0.0",
    updateRepoSlug: String = "cryptoroyaa3232-cell/Sync",
    updateLastCheckMs: Long = 0L,
    updateState: UpdateCheckState = UpdateCheckState.Idle,
    onCheckUpdateNow: () -> Unit = {},
    onSaveUpdateRepo: (String) -> Unit = {},
    onOpenUpdateUrl: (String) -> Unit = {},
    onOpenReleasesPage: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    dataManagementSlot: (@Composable () -> Unit)? = null,
    externalTimeSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = prefs.language == AppLanguage.FA
    val layoutDirection = LocalLayoutDirection.current
    val dirSign = if (layoutDirection == LayoutDirection.Rtl) -1 else 1

    var page by remember(openAiKeyInitially, openPerformanceInitially, openPermissionsInitially, openExternalTimeInitially) {
        mutableStateOf(
            when {
                openAiKeyInitially -> SettingsPage.AI_ASSISTANT
                openPerformanceInitially -> SettingsPage.BATTERY_SYNC
                openPermissionsInitially -> SettingsPage.PERMISSIONS
                openExternalTimeInitially -> SettingsPage.EXTERNAL_TIME
                else -> SettingsPage.HUB
            }
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBedtimePicker by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    BackHandler(enabled = page != SettingsPage.HUB) {
        page = SettingsPage.HUB
    }

    val topTitle = when (page) {
        SettingsPage.HUB -> strings.settingsTitle
        SettingsPage.AI_ASSISTANT -> if (isFa) "دستیار جمینای و کلید API" else "Gemini Assistant & Key"
        SettingsPage.APPEARANCE -> if (isFa) "ظاهر و زبان برنامه" else "Appearance & language"
        SettingsPage.WELLBEING -> strings.bedtimeTitle
        SettingsPage.BATTERY_SYNC -> if (isFa) "همگام‌سازی و باتری" else "Sync & battery"
        SettingsPage.PERMISSIONS -> if (isFa) "مجوزها و ضدتقلب" else strings.permissionsTitle
        SettingsPage.EXTERNAL_TIME -> if (isFa) "اتصال به مدیریت زمان خارجی" else "External Time Management"
        SettingsPage.PRIVACY -> strings.privacySection
    }

    Column(
        modifier = modifier
            .fillMaxSize()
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
                SettingsPage.AI_ASSISTANT -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            GeminiApiKeyCard(
                                savedApiKey = geminiApiKey,
                                savedModel = geminiModel,
                                isTesting = isTestingGeminiKey,
                                testResultOk = geminiTestOk,
                                testResultMessage = geminiTestMessage,
                                onSaveKey = onSaveGeminiKey,
                                onTestKey = onTestGeminiKey,
                                onClearKey = onClearGeminiKey,
                                onOpenAssistant = onOpenGeminiAssistant,
                                availableModels = availableGeminiModels,
                                isLoadingModels = isLoadingGeminiModels,
                                modelsError = geminiModelsError,
                                onFetchModels = onFetchGeminiModels,
                                isSearchingOnline = isSearchingOnlineModels,
                                onSearchOnlineRecommended = onSearchOnlineGeminiModels,
                                apiKeys = geminiApiKeys,
                                activeKeyIndex = activeGeminiKeyIndex,
                                onAddKey = onAddGeminiKey,
                                onRemoveKey = onRemoveGeminiKey,
                                onActivateKey = onActivateGeminiKey
                            )
                        }
                    }
                }

                SettingsPage.HUB -> {
                    val langLabel = if (isFa) "فارسی" else "English"
                    val themeLabel = when (prefs.themeMode) {
                        ThemeMode.SYSTEM -> strings.themeSystem
                        ThemeMode.LIGHT -> strings.themeLight
                        ThemeMode.DARK -> strings.themeDark
                    }
                    val syncStatusText = when (syncState) {
                        SyncState.ONLINE -> strings.syncOnline
                        SyncState.OFFLINE -> strings.syncOffline
                        SyncState.SYNCING -> strings.syncSyncing
                        SyncState.SYNC_PENDING -> strings.syncPendingFmt.format(pendingQueueCount)
                        SyncState.SYNC_FAILED -> strings.syncFailed
                    }
                    val policyLabel = when (prefs.offlinePolicy) {
                        OfflinePolicy.STRICT -> strings.offlineStrict
                        OfflinePolicy.FLEXIBLE -> strings.offlineFlexible
                    }
                    val roleLabel = when (deviceMode) {
                        DeviceMode.PARENT -> if (isFa) "گوشی والد (مدیریت)" else "Parent Phone"
                        DeviceMode.CHILD -> if (isFa) "گوشی کودک (تحت کنترل)" else "Child Phone"
                        DeviceMode.PERSONAL -> if (isFa) "استفاده شخصی" else "Personal Mode"
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Full User Profile Card (Google photo avatar / initials fallback + role badge)
                        item {
                            SettingsCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.example.ui.components.UserAvatar(
                                        displayName = userName.ifBlank {
                                            if (isSignedIn) strings.appName else strings.localOfflineAccountLabel
                                        },
                                        photoUrl = userPhotoUrl,
                                        size = 54.dp,
                                        borderColor = if (isSignedIn) tokens.online.copy(alpha = 0.55f) else tokens.primary.copy(alpha = 0.30f),
                                        contentDescription = userName
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = userName.ifBlank {
                                                if (isSignedIn) strings.appName else strings.localOfflineAccountLabel
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isSignedIn && userEmail.isNotBlank()) userEmail
                                            else if (isFa) "حالت آفلاین محلی" else "Local offline mode",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSignedIn) tokens.online.copy(alpha = 0.14f) else tokens.primarySoft,
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            Text(
                                                text = if (isSignedIn) "$roleLabel • ${if (isFa) "همگام گوگل" else "Google Sync"}" else roleLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSignedIn) tokens.online else tokens.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (isSignedIn) {
                                        Surface(
                                            shape = RoundedCornerShape(FocusRadius.pill),
                                            color = tokens.danger.copy(alpha = 0.12f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(FocusRadius.pill))
                                                .clickable(onClick = onSignOut)
                                                .testTag("sign_out_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                                    contentDescription = null,
                                                    tint = tokens.danger,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = strings.signOut,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.danger
                                                )
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = onSignOut,
                                            shape = RoundedCornerShape(FocusRadius.pill),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("settings_sign_in_button")
                                        ) {
                                            Text(if (isFa) "ورود" else "Sign in")
                                        }
                                    }
                                }
                            }
                        }

                        // Primary grouped minimal settings section (zero duplicate PIN cards, calm dividers)
                        item {
                            val isPinMandatory = deviceMode == DeviceMode.CHILD
                            val pinActive = hasParentPin && (isPinMandatory || appLockEnabled)
                            SettingsCard {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    SettingsListRow(
                                        icon = Icons.Rounded.Palette,
                                        title = if (isFa) "ظاهر و زبان برنامه" else "Appearance & language",
                                        subtitle = "$themeLabel · $langLabel",
                                        onClick = { page = SettingsPage.APPEARANCE },
                                        tag = "settings_nav_appearance"
                                    )
                                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsListRow(
                                        icon = Icons.Rounded.Bedtime,
                                        title = strings.bedtimeTitle,
                                        subtitle = if (isFa) "خواب، یادآور استراحت و هدف روزانه" else "Bedtime, breaks & daily goal",
                                        onClick = { page = SettingsPage.WELLBEING },
                                        tag = "settings_nav_wellbeing"
                                    )
                                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsListRow(
                                        icon = Icons.Rounded.Sync,
                                        title = if (isFa) "عملکرد، باتری و همگام‌سازی" else "Performance & battery modes",
                                        subtitle = "$policyLabel · $syncStatusText · ${(resolvedPerformanceState?.activeMode ?: prefs.performanceMode).shortTitle(isFa)}",
                                        onClick = { page = SettingsPage.BATTERY_SYNC },
                                        tag = "settings_nav_battery_sync"
                                    )
                                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsListRow(
                                        icon = Icons.Rounded.AdminPanelSettings,
                                        title = if (isFa) "دستگاه‌ها و نقش خانواده" else "Devices & family role",
                                        subtitle = roleLabel,
                                        onClick = onRequestRoleSwitch,
                                        tag = "settings_nav_family_role"
                                    )
                                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsListRow(
                                        icon = Icons.Rounded.Shield,
                                        title = if (isFa) "امنیت، رمز والد و مجوزها" else "Security, PIN & permissions",
                                        subtitle = if (isFa) {
                                            "${permissionStatuses.grantedCount}/${permissionStatuses.totalCount} مجوز · " +
                                                (if (pinActive) "قفل فعال" else "قفل خاموش")
                                        } else {
                                            "${permissionStatuses.grantedCount}/${permissionStatuses.totalCount} perms · " +
                                                (if (pinActive) "PIN ON" else "PIN OFF")
                                        },
                                        onClick = { page = SettingsPage.PERMISSIONS },
                                        tag = "settings_nav_permissions"
                                    )
                                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsListRow(
                                        icon = Icons.Rounded.OpenInNew,
                                        title = if (isFa) "اتصال به مدیریت زمان خارجی" else "External Time Management",
                                        subtitle = if (isFa) {
                                            if (prefs.externalTimeEnabled) "فعال · SAF، اشتراک‌گذاری و HTTPS" else "اختیاری · خاموش"
                                        } else {
                                            if (prefs.externalTimeEnabled) "Enabled · SAF, Intent & HTTPS" else "Optional · Off"
                                        },
                                        onClick = { page = SettingsPage.EXTERNAL_TIME },
                                        tag = "settings_nav_external_time"
                                    )
                                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                    SettingsListRow(
                                        icon = Icons.Rounded.Lock,
                                        title = strings.privacySection,
                                        subtitle = if (isFa) "پشتیبان رمزگذاری‌شده، حذف گزارش و داده‌ها" else "Encrypted backup & data controls",
                                        onClick = { page = SettingsPage.PRIVACY },
                                        tag = "settings_nav_privacy"
                                    )
                                }
                            }
                        }

                        // Collapsed-by-default Advanced & About section (keeps Gemini, Updates & Change PIN reachable cleanly)
                        item(key = "settings_advanced_section") {
                            var advancedExpanded by remember { mutableStateOf(false) }
                            SettingsCard {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    SettingsListRow(
                                        icon = Icons.Rounded.Tune,
                                        title = if (isFa) "تنظیمات پیشرفته و درباره برنامه" else "Advanced & About",
                                        subtitle = if (advancedExpanded) {
                                            if (isFa) "بستن بخش پیشرفته" else "Tap to collapse"
                                        } else {
                                            if (isFa) "جمینای، تغییر رمز، به‌روزرسانی · نسخه $appVersionName"
                                            else "Gemini, PIN, updates · v$appVersionName"
                                        },
                                        onClick = { advancedExpanded = !advancedExpanded },
                                        tag = "settings_advanced_toggle"
                                    )
                                    AnimatedVisibility(visible = advancedExpanded) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                            SettingsListRow(
                                                icon = Icons.Rounded.AutoAwesome,
                                                title = if (isFa) "دستیار جمینای و کلید API" else "Gemini Assistant & Key",
                                                subtitle = if (geminiApiKey.isNotBlank()) {
                                                    if (isFa) "کلید فعال" else "API key configured"
                                                } else {
                                                    if (isFa) "افزودن یا مدیریت کلید API" else "Add or manage API key"
                                                },
                                                onClick = { page = SettingsPage.AI_ASSISTANT },
                                                tag = "settings_nav_gemini"
                                            )
                                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                            SettingsListRow(
                                                icon = Icons.Rounded.Lock,
                                                title = if (isFa) "تغییر رمز والد" else "Change Parent PIN",
                                                subtitle = if (isFa) "به‌روزرسانی رمز محافظت از تنظیمات" else "Update settings lock PIN",
                                                onClick = onRequestChangePin,
                                                tag = "settings_nav_parent_pin"
                                            )
                                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                                AppUpdateCard(
                                                    currentVersion = appVersionName,
                                                    repoSlug = updateRepoSlug,
                                                    lastCheckMs = updateLastCheckMs,
                                                    updateState = updateState,
                                                    onCheckNow = onCheckUpdateNow,
                                                    onSaveRepo = onSaveUpdateRepo,
                                                    onOpenUrl = onOpenUpdateUrl,
                                                    onOpenReleasesPage = onOpenReleasesPage
                                                )
                                            }
                                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                com.example.ui.components.SyncBrandMark(
                                                    size = 28.dp,
                                                    contentDescription = strings.appName
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${strings.appName} · v$appVersionName",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = tokens.textPrimary
                                                    )
                                                    Text(
                                                        text = if (isFa) "تعادل خود را پیدا کنید" else "Find Your Balance",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = tokens.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(92.dp)) }
                    }
                }

                // EXACT Sub-page: ظاهر و تجربه کاربری (00:11)
                SettingsPage.APPEARANCE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsCard {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text(
                                        text = strings.appearanceSection,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                    val themes = listOf(
                                        ThemeMode.SYSTEM to strings.themeSystem,
                                        ThemeMode.LIGHT to strings.themeLight,
                                        ThemeMode.DARK to strings.themeDark
                                    )
                                    PillOptionGroup(
                                        options = themes.map { it.second },
                                        selectedIndex = themes.indexOfFirst { it.first == prefs.themeMode }.coerceAtLeast(0),
                                        onSelect = { idx -> onSetThemeMode(themes[idx].first) }
                                    )

                                    Spacer(modifier = Modifier.height(2.dp))

                                    Text(
                                        text = strings.languageSection,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        listOf(AppLanguage.FA to "فارسی", AppLanguage.EN to "English").forEach { (lang, label) ->
                                            val selected = prefs.language == lang
                                            Surface(
                                                shape = RoundedCornerShape(FocusRadius.pill),
                                                color = if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(FocusRadius.pill))
                                                    .clickable { onSetLanguage(lang) }
                                                    .testTag(if (lang == AppLanguage.FA) "lang_fa_pill" else "lang_en_pill")
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 12.dp)
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    FocusToggleRow(
                                        title = strings.reduceMotionLabel,
                                        checked = prefs.reduceMotion,
                                        onCheckedChange = onSetReduceMotion
                                    )
                                    HapticSettingsCard(
                                        settings = HapticSettings(
                                            enabled = prefs.hapticsEnabled,
                                            intensity = prefs.hapticIntensity,
                                            interactiveEnabled = prefs.hapticsInteractive,
                                            outcomeEnabled = prefs.hapticsOutcome,
                                            sharedTimeEnabled = prefs.hapticsSharedTime,
                                            syncEnabled = prefs.hapticsSync
                                        ),
                                        isFa = isFa,
                                        onSetEnabled = onSetHapticsEnabled,
                                        onSetIntensity = onSetHapticIntensity,
                                        onSetInteractive = onSetHapticsInteractive,
                                        onSetOutcome = onSetHapticsOutcome,
                                        onSetSharedTime = onSetHapticsSharedTime,
                                        onSetSync = onSetHapticsSync
                                    )
                                    FocusToggleRow(
                                        title = if (isFa) "سطوح شیشه‌ای تطبیقی" else "Adaptive tinted surfaces",
                                        subtitle = if (isFa) "روی حالت‌های متعادل/کامل فعال است و روی حالت سبک یا ذخیره باتری ساده می‌شود"
                                        else "Active on Balanced/Full tiers; flat solid on Lite or Power Saver",
                                        checked = prefs.blurEnabled,
                                        onCheckedChange = onSetBlurEnabled
                                    )

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    // Hardware-Adaptive Smart Motion Engine selector
                                    val liveSpecs = hardwareSpecs.copy(isPowerSaveMode = isSystemPowerSaveMode)
                                    val activeTier = com.example.ui.theme.resolveMotionTier(
                                        specs = liveSpecs,
                                        preference = prefs.motionTierPreference,
                                        reduceMotion = prefs.reduceMotion
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isFa) "موتور انیمیشن هوشمند" else "Smart Motion Engine",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.textPrimary
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = tokens.primarySoft
                                            ) {
                                                Text(
                                                    text = if (isFa) activeTier.labelFa else activeTier.labelEn,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.primary,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isFa) {
                                                "سخت‌افزار: ${liveSpecs.ramGb} گیگ رم • ${liveSpecs.refreshRateHz} هرتز • ${liveSpecs.cpuCores} هسته" +
                                                    if (liveSpecs.isPowerSaveMode) " • ذخیره باتری فعال" else ""
                                            } else {
                                                "Hardware: ${liveSpecs.ramGb}GB RAM • ${liveSpecs.refreshRateHz}Hz • ${liveSpecs.cpuCores} cores" +
                                                    if (liveSpecs.isPowerSaveMode) " • Power Save" else ""
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            com.example.ui.theme.MotionTierPreference.entries.forEach { prefOption ->
                                                val selected = prefs.motionTierPreference == prefOption
                                                Surface(
                                                    shape = RoundedCornerShape(FocusRadius.pill),
                                                    color = if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(FocusRadius.pill))
                                                        .clickable { onSetMotionTierPreference(prefOption) }
                                                        .testTag("motion_tier_${prefOption.name.lowercase()}")
                                                ) {
                                                    Text(
                                                        text = if (isFa) prefOption.labelFa.substringBefore(" ") else prefOption.labelEn.substringBefore(" "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // EXACT Sub-page: برنامه خواب و استراحت شبانه (00:15)
                SettingsPage.WELLBEING -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsCard {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FocusToggleRow(
                                        title = strings.bedtimeTitle,
                                        subtitle = if (isFa) "فعال‌سازی محدودیت خودکار در بازه خواب" else "Pause non-essential apps during sleep",
                                        checked = prefs.bedtimeEnabled,
                                        onCheckedChange = {
                                            onSetBedtimeConfig(it, prefs.bedtimeStartMin, prefs.bedtimeEndMin, prefs.bedtimeDndEnabled)
                                        }
                                    )
                                    Surface(
                                        onClick = { showBedtimePicker = true },
                                        shape = RoundedCornerShape(FocusRadius.lg),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("bedtime_time_range_button")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = if (isFa) "ساعت خواب و بیداری" else "Sleep schedule",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    text = if (isFa) "برای تغییر زمان ضربه بزنید" else "Tap to adjust with wheel picker",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.textSecondary
                                                )
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = tokens.primary.copy(alpha = 0.12f)
                                            ) {
                                                Text(
                                                    text = "${formatTimeOfDay(prefs.bedtimeStartMin)} – ${formatTimeOfDay(prefs.bedtimeEndMin)}",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.primary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                    FocusToggleRow(
                                        title = strings.bedtimeDndLabel,
                                        checked = prefs.bedtimeDndEnabled,
                                        onCheckedChange = {
                                            onSetBedtimeConfig(prefs.bedtimeEnabled, prefs.bedtimeStartMin, prefs.bedtimeEndMin, it)
                                        }
                                    )
                                    FocusToggleRow(
                                        title = strings.mindfulPauseLabel,
                                        subtitle = strings.mindfulPauseDesc,
                                        checked = prefs.mindfulPauseEnabled,
                                        onCheckedChange = onSetMindfulPauseEnabled
                                    )

                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.dailyFocusGoalTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "${prefs.dailyFocusGoalMinutes} ${strings.minutesShort}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.primary
                                        )
                                    }
                                    Slider(
                                        value = prefs.dailyFocusGoalMinutes.toFloat().coerceIn(30f, 240f),
                                        onValueChange = { raw ->
                                            val snapped = ((raw / 15f).roundToLong() * 15L).coerceIn(30L, 240L)
                                            onSetDailyFocusGoalMinutes(snapped)
                                        },
                                        valueRange = 30f..240f,
                                        steps = 13,
                                        colors = SliderDefaults.colors(
                                            thumbColor = tokens.primary,
                                            activeTrackColor = tokens.primary
                                        )
                                    )
                                }
                            }
                        }
                        item {
                            ExtensionQuotaCard(
                                quotaState = extensionQuotaState,
                                onSaveQuotas = onSaveExtensionQuotas
                            )
                        }
                    }
                }

                // Sync & Battery Profile Sub-page
                SettingsPage.BATTERY_SYNC -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            val effectivePerfState = resolvedPerformanceState ?: remember(prefs, isSystemPowerSaveMode) {
                                PerformanceModeResolver.resolve(
                                    rawSettings = prefs.toPerformanceAutomationSettings(),
                                    batteryPct = null,
                                    isCharging = false,
                                    isSystemPowerSave = isSystemPowerSaveMode,
                                    currentMinuteOfDay = java.util.Calendar.getInstance().let {
                                        it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE)
                                    },
                                )
                            }
                            PerformanceModesSection(
                                prefs = prefs,
                                resolvedState = effectivePerfState,
                                onSelectMode = onSelectPerformanceMode,
                                onClearManualOverride = onClearPerfManualOverride,
                                onSetAutoConsent = onSetPerfAutoConsent,
                                onSetBatteryRules = onSetPerfBatteryRules,
                                onSetSchedule = onSetPerfSchedule,
                                onResetToDefaults = onResetPerformanceModes,
                            )
                        }

                        item {
                            SettingsCard {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        strings.offlinePolicyLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary
                                    )
                                    val policies = listOf(
                                        OfflinePolicy.STRICT to strings.offlineStrict,
                                        OfflinePolicy.FLEXIBLE to strings.offlineFlexible
                                    )
                                    PillOptionGroup(
                                        options = policies.map { it.second },
                                        selectedIndex = policies.indexOfFirst { it.first == prefs.offlinePolicy }.coerceAtLeast(0),
                                        onSelect = { onSetOfflinePolicy(policies[it].first) }
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FocusSyncPill(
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
                                                color = tokens.textSecondary
                                            )
                                        }
                                    }
                                    if (!lastSyncError.isNullOrBlank() && syncState == SyncState.SYNC_FAILED) {
                                        Text(text = lastSyncError, style = MaterialTheme.typography.bodySmall, color = tokens.danger)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onForceSync,
                                            shape = RoundedCornerShape(FocusRadius.pill),
                                            modifier = Modifier.testTag("settings_sync_now_button")
                                        ) {
                                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.syncNow)
                                        }
                                        OutlinedButton(onClick = onRefreshReservations, shape = RoundedCornerShape(FocusRadius.pill)) {
                                            Text(strings.refreshReservations)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Permissions Sub-page
                SettingsPage.PERMISSIONS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            ProtectionStatusCard(
                                isProtectionActive = isProtectionActive,
                                permissionStatuses = permissionStatuses,
                                onOpenSettings = onGrantUsageAccess
                            )
                        }
                        item {
                            SettingsCard {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    PermissionActionRow(
                                        icon = Icons.Rounded.Shield,
                                        title = if (isFa) "سرویس دسترسی‌پذیری (بلاک آنی)" else "Accessibility Service (Instant lock)",
                                        description = if (isFa) "بستن فوری برنامه‌های مسدود زیر ۰.۱ ثانیه و جلوگیری از دستکاری قفل سخت‌گیرانه"
                                        else "Instant <0.1s app blocking and optional strict-lock tamper protection",
                                        granted = permissionStatuses.accessibilityService,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = { showAccessibilityDisclosure = true },
                                        tag = "perm_accessibility"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    PermissionActionRow(
                                        icon = Icons.Rounded.QueryStats,
                                        title = strings.usageAccessLabel,
                                        description = strings.usageAccessDesc,
                                        granted = permissionStatuses.usageAccess,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantUsageAccess,
                                        tag = "perm_usage_access"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    PermissionActionRow(
                                        icon = Icons.Rounded.Notifications,
                                        title = strings.notifPermLabel,
                                        description = strings.notifPermDesc,
                                        granted = permissionStatuses.notifications,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onRequestNotifPermission,
                                        tag = "perm_notifications"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    PermissionActionRow(
                                        icon = Icons.Rounded.Layers,
                                        title = strings.overlayPermLabel,
                                        description = strings.overlayPermDesc,
                                        granted = permissionStatuses.overlay,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantOverlayAccess,
                                        tag = "perm_overlay"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    PermissionActionRow(
                                        icon = Icons.Rounded.BatteryChargingFull,
                                        title = strings.batteryPermLabel,
                                        description = strings.batteryPermDesc,
                                        granted = permissionStatuses.batteryUnrestricted,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantBatteryUnrestricted,
                                        tag = "perm_battery"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    PermissionActionRow(
                                        icon = Icons.Rounded.Alarm,
                                        title = strings.exactAlarmPermLabel,
                                        description = strings.exactAlarmPermDesc,
                                        granted = permissionStatuses.exactAlarms,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantExactAlarms,
                                        tag = "perm_exact_alarms"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    PermissionActionRow(
                                        icon = Icons.Rounded.DoNotDisturbOn,
                                        title = strings.dndPermLabel,
                                        description = strings.dndPermDesc,
                                        granted = permissionStatuses.dndAccess,
                                        okLabel = strings.permissionsOk,
                                        missingLabel = strings.permissionsMissing,
                                        onClick = onGrantDndAccess,
                                        tag = "perm_dnd"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
                                            Column {
                                                Text(strings.openAppSettingsLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                                                Text(strings.openAppSettingsDesc, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                                            }
                                        }
                                        IconButton(onClick = onOpenAppSettings, modifier = Modifier.testTag("open_app_settings_button")) {
                                            Icon(Icons.Rounded.OpenInNew, contentDescription = strings.openAppSettingsLabel, tint = tokens.primary)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SettingsCard {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    FocusToggleRow(
                                        title = strings.notificationsToggle,
                                        checked = prefs.notificationsEnabled,
                                        onCheckedChange = onSetNotificationsEnabled
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    FocusToggleRow(
                                        title = strings.breakReminderToggle,
                                        checked = prefs.breakRemindersEnabled,
                                        onCheckedChange = onSetBreakRemindersEnabled
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    FocusToggleRow(
                                        title = if (isFa) "محافظ ضد دستکاری تنظیمات و ساعت" else "Settings, data & clock guard",
                                        subtitle = if (isFa) "مسدودسازی تنظیمات، پاک‌کردن داده، توقف اجباری و تغییر ساعت گوشی"
                                        else "Blocks Settings, Clear Data, Force Stop, and Date/Time changes",
                                        checked = prefs.tamperGuardEnabled,
                                        onCheckedChange = onSetTamperGuardEnabled
                                    )
                                }
                            }
                        }
                        item {
                            val isChildMode = deviceMode == DeviceMode.CHILD
                            val effectivePinLock = hasParentPin && (isChildMode || appLockEnabled)
                            SettingsCard {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = tokens.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = if (isFa) "امنیت و ضد دورزدن" else "Security & Anti-Bypass",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = tokens.textPrimary
                                        )
                                    }

                                    FocusToggleRow(
                                        title = if (isFa) "قفل پین روی تمام بخش‌های برنامه" else "App-wide PIN lock",
                                        subtitle = when {
                                            isChildMode -> if (isFa) "در حالت کودک اجباری است و قابل خاموش کردن نیست" else "Mandatory in Child mode"
                                            !hasParentPin -> if (isFa) "برای فعال‌سازی، ابتدا یک رمز ۴ تا ۶ رقمی تعیین کنید" else "Tap to set a 4–6 digit PIN first"
                                            else -> if (isFa) "قفل خودکار هنگام ورود و بازگشت از پس‌زمینه + تمام عملیات حساس" else "Locks app entry, resume, and sensitive actions"
                                        },
                                        checked = effectivePinLock,
                                        onCheckedChange = { enable ->
                                            if (enable && !hasParentPin) {
                                                onRequestChangePin()
                                            } else {
                                                onSetAppLockEnabled(enable)
                                            }
                                        }
                                    )

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(FocusRadius.lg))
                                            .clickable(onClick = onRequestChangePin)
                                            .padding(vertical = 8.dp, horizontal = 4.dp)
                                            .testTag("security_set_pin_row"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(20.dp))
                                            Column {
                                                Text(
                                                    text = if (hasParentPin) {
                                                        if (isFa) "تغییر رمز پین" else "Change PIN"
                                                    } else {
                                                        if (isFa) "تعیین رمز پین" else "Set PIN"
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    text = if (hasParentPin) {
                                                        if (isFa) "رمز ۴ تا ۶ رقمی فعال است" else "4–6 digit PIN configured"
                                                    } else {
                                                        if (isFa) "هنوز رمزی تنظیم نشده است" else "No PIN set yet"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textSecondary
                                                )
                                            }
                                        }
                                        FocusStatusBadge(
                                            text = if (hasParentPin) (if (isFa) "فعال" else "Set") else (if (isFa) "تنظیم" else "Setup"),
                                            color = if (hasParentPin) tokens.online else tokens.warning,
                                            onClick = onRequestChangePin
                                        )
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    FocusToggleRow(
                                        title = if (isFa) "باز کردن با اثر انگشت / بیومتریک" else "Biometric / Fingerprint unlock",
                                        subtitle = if (biometricAvailable) {
                                            if (isFa) "در کنار پین برای ورود سریع‌تر" else "Use fingerprint or face alongside PIN"
                                        } else {
                                            if (isFa) "سنسور بیومتریک روی این دستگاه ثبت نشده است" else "No biometric enrolled on this device"
                                        },
                                        checked = biometricEnabled && biometricAvailable,
                                        onCheckedChange = { enable ->
                                            if (biometricAvailable) onSetBiometricEnabled(enable)
                                        }
                                    )

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    FocusToggleRow(
                                        title = if (isFa) "تأخیر امنیتی ۵ دقیقه‌ای" else "5-minute strict rule cooldown",
                                        subtitle = if (isFa) "قبل از حذف یا خاموش کردن قوانین سخت‌گیرانه باید ۵ دقیقه صبر شود"
                                        else "Requires waiting 5 minutes before removing strict rules",
                                        checked = strictDelayEnabled,
                                        onCheckedChange = onSetStrictDelayEnabled
                                    )

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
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
                                                imageVector = Icons.Rounded.HourglassTop,
                                                contentDescription = null,
                                                tint = if (isDeviceAdminActive) tokens.online else tokens.warning,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(20.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = if (isFa) "محافظ حذف برنامه (Device Admin)" else "Uninstall guard (Device Admin)",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    text = if (isFa) {
                                                        "جلوگیری از حذف سریع یا ناخواسته Focus توسط سیستم"
                                                    } else {
                                                        "Prevents quick or unauthorized uninstallation of Focus"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textSecondary
                                                )
                                            }
                                        }
                                        FocusStatusBadge(
                                            text = if (isDeviceAdminActive) {
                                                if (isFa) "فعال" else "Active"
                                            } else {
                                                if (isFa) "فعال‌سازی" else "Enable"
                                            },
                                            color = if (isDeviceAdminActive) tokens.online else tokens.warning,
                                            onClick = { onToggleDeviceAdmin(!isDeviceAdminActive) },
                                            modifier = Modifier.testTag("perm_device_admin_button")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsPage.EXTERNAL_TIME -> {
                    externalTimeSlot?.invoke()
                }

                // Privacy Sub-page
                SettingsPage.PRIVACY -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            SettingsCard {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text(strings.privacyPromise, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = onDeleteReports, shape = RoundedCornerShape(FocusRadius.pill)) {
                                            Text(strings.deleteReports)
                                        }
                                        Button(
                                            onClick = { showDeleteConfirm = true },
                                            shape = RoundedCornerShape(FocusRadius.pill),
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.danger)
                                        ) {
                                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.deleteAccount)
                                        }
                                    }
                                }
                            }
                        }
                        if (dataManagementSlot != null) {
                            item { dataManagementSlot() }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.deleteAccount) },
            text = { Text(strings.deleteConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccountData()
                    },
                    shape = RoundedCornerShape(FocusRadius.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.danger)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showBedtimePicker) {
        val bedtimePresets = remember(isFa) {
            listOf(
                com.example.ui.components.TimeRangePreset(if (isFa) "۲۲ تا ۶" else "22:00–06:00", 22 * 60, 6 * 60),
                com.example.ui.components.TimeRangePreset(if (isFa) "۲۳ تا ۷" else "23:00–07:00", 23 * 60, 7 * 60),
                com.example.ui.components.TimeRangePreset(if (isFa) "۰۰ تا ۸" else "00:00–08:00", 0, 8 * 60)
            )
        }
        com.example.ui.components.OneUiTimeRangeSheet(
            title = if (isFa) "تنظیم ساعت خواب" else "Bedtime schedule",
            initialStartMin = prefs.bedtimeStartMin,
            initialEndMin = prefs.bedtimeEndMin,
            presets = bedtimePresets,
            showDaysSelector = false,
            onDismiss = { showBedtimePicker = false },
            onSave = { startMin, endMin, _ ->
                onSetBedtimeConfig(prefs.bedtimeEnabled, startMin, endMin, prefs.bedtimeDndEnabled)
                showBedtimePicker = false
            }
        )
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = {
                Text(
                    text = if (isFa) "توضیح استفاده از سرویس دسترسی‌پذیری" else "Accessibility Service Disclosure",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isFa) {
                        "برنامه Focus از سرویس دسترسی‌پذیری صرفاً برای تشخیص نام برنامه در حال اجرا جهت مسدودسازی آنی (زیر ۰.۱ ثانیه)، هدایت به صفحه اصلی و جلوگیری از دستکاری تنظیمات در حالت قفل سخت‌گیرانه استفاده می‌کند.\n\nهیچ پیام، رمز عبور یا متن تایپ‌شده‌ای خوانده یا ذخیره نمی‌شود."
                    } else {
                        "Focus uses the Accessibility Service solely to detect the currently opened app package for instant (<0.1s) blocking, returning to the Home screen, and optional anti-tamper protection during strict locks.\n\nNo personal messages, passwords, or typed text are read or stored."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        onGrantAccessibility()
                    },
                    shape = RoundedCornerShape(FocusRadius.pill),
                    modifier = Modifier.testTag("accessibility_disclosure_agree")
                ) {
                    Text(if (isFa) "موافقم و ادامه" else "Agree & continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    com.example.ui.components.FocusGroupCard(cornerRadius = FocusRadius.xl) {
        content()
    }
}

@Composable
private fun SettingsFloatingRowCard(
    icon: ImageVector,
    gradientStart: Color,
    gradientEnd: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = LocalGlassTokens.current
    com.example.ui.components.FocusCard(
        cornerRadius = FocusRadius.xl,
        contentPadding = 16.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.tileSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = tokens.textMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PillOptionGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    tagPrefix: String? = null
) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(FocusRadius.pill),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Surface(
                    shape = RoundedCornerShape(FocusRadius.pill),
                    color = if (selected) tokens.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(FocusRadius.pill))
                        .clickable { onSelect(idx) }
                        .then(if (tagPrefix != null) Modifier.testTag("${tagPrefix}$idx") else Modifier)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                    )
                }
            }
        }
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
            .clickable(onClick = onClick)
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
                tint = if (granted) tokens.online else tokens.textSecondary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }
        FocusStatusBadge(
            text = if (granted) okLabel else missingLabel,
            color = if (granted) tokens.online else tokens.warning,
            onClick = onClick,
            modifier = Modifier.testTag(tag)
        )
    }
}
