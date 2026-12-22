package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceStatus
import com.example.data.model.FocusProfile
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.PermissionStatuses
import com.example.data.model.RecommendationSource
import com.example.data.model.RecommendationStatus
import com.example.data.model.SharedQuota
import com.example.data.model.SmartRecommendation
import com.example.data.model.SyncState
import com.example.ui.components.ProtectionStatusCard
import com.example.ui.components.FocusAppIcon
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusGroupCard
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusProgressRing
import com.example.ui.components.FocusRowDivider
import com.example.ui.components.FocusScreenHeader
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.FocusSyncPill
import com.example.ui.components.DailyTipsCard
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.components.ambientBreathingGlow
import com.example.ui.components.livePulse
import com.example.ui.components.pressScaleFeedback
import com.example.ui.components.rememberAnimatedCount
import com.example.ui.components.rememberFocusHaptics
import com.example.ui.components.staggeredEntrance
import com.example.update.ReleaseInfo
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    devices: List<DeviceRecord>,
    policies: List<AppPolicy>,
    quotas: List<SharedQuota>,
    focusSessions: List<FocusSession>,
    recommendations: List<SmartRecommendation>,
    usageSummary: LocalAppUsageSummary,
    prefs: AppPreferences = AppPreferences(),
    hasUsagePermission: Boolean,
    isProtectionActive: Boolean = false,
    permissionStatuses: PermissionStatuses = PermissionStatuses(usageAccess = hasUsagePermission),
    pendingQueueCount: Int,
    syncState: SyncState = SyncState.ONLINE,
    reservedQuotas: Map<String, Long> = emptyMap(),
    breakAlertPolicy: AppPolicy? = null,
    isAnalyzingRecs: Boolean,
    isSyncing: Boolean,
    focusSecondsFlow: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    focusSecondsLeft: Long = 0L,
    onGrantUsageAccess: () -> Unit,
    onForceSync: () -> Unit,
    onDismissBreakAlert: () -> Unit = {},
    onOpenFocus: () -> Unit,
    onQuickStartFocus: (Long) -> Unit = {},
    onOpenLimits: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit = {},
    resolvedPerformanceState: com.example.domain.ResolvedPerformanceState? = null,
    onOpenPerformanceModes: () -> Unit = onOpenSettings,
    onOpenAnalytics: () -> Unit = {},
    onOpenGeminiAssistant: () -> Unit = {},
    onOpenTimeGovernance: () -> Unit = {},
    onOpenRuleProfiles: () -> Unit = {},
    onSelectProfile: (FocusProfile) -> Unit = {},
    onToggleBedtime: (Boolean) -> Unit = {},
    onPreviewShield: (AppPolicy) -> Unit,
    onAnalyzeHabits: () -> Unit,
    onApplyRecommendation: (SmartRecommendation) -> Unit,
    onDismissRecommendation: (String) -> Unit,
    availableUpdate: ReleaseInfo? = null,
    onOpenUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    userName: String = "",
    userPhotoUrl: String = "",
    isSignedIn: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val isFa = lang == AppLanguage.FA
    val haptics = rememberFocusHaptics()

    var mindfulTarget by remember { mutableStateOf<AppPolicy?>(null) }

    val activeFocus = remember(focusSessions) {
        focusSessions.firstOrNull {
            it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name
        }
    }
    val enabledPolicies = remember(policies) { policies.filter { it.enabled } }
    val todayKey = remember { com.example.data.remote.FocusSyncRepository.todayDateKey() }
    val todayQuotas = remember(quotas, todayKey) {
        quotas.filter { it.dateKey == todayKey || it.dateKey.isBlank() }
    }
    val totalDailyQuotaMin = remember(enabledPolicies, prefs.dailyScreenTimeGoalMinutes) {
        enabledPolicies.filter { it.dailyLimitMinutes > 0L }.sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: prefs.dailyScreenTimeGoalMinutes.coerceAtLeast(60L)
    }
    val totalConsumedMin = remember(todayQuotas, usageSummary.totalMinutesToday) {
        todayQuotas.sumOf { it.consumedMinutes }
            .takeIf { it > 0L } ?: usageSummary.totalMinutesToday
    }
    val remainingMin = (totalDailyQuotaMin - totalConsumedMin).coerceAtLeast(0L)
    val usedRatio = (totalConsumedMin.toFloat() / totalDailyQuotaMin.toFloat()).coerceIn(0f, 1f)
    val usedPercent = (usedRatio * 100f).toInt().coerceIn(0, 100)
    val onlineCount = remember(devices) { devices.count { it.status == DeviceStatus.ONLINE.name } }
    val totalReservedMin = remember(reservedQuotas) { reservedQuotas.values.sum() }
    val newRecs = remember(recommendations) {
        recommendations.filter { it.status == RecommendationStatus.NEW.name }
    }

    val (peakHourIndex, peakHourMin) = remember(usageSummary.hourlyMinutes) {
        val idx = usageSummary.hourlyMinutes.indices.maxByOrNull { usageSummary.hourlyMinutes[it] } ?: 0
        idx to usageSummary.hourlyMinutes.getOrElse(idx) { 0L }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(
            horizontal = FocusSpacing.screenHorizontal,
            vertical = FocusSpacing.screenVertical
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Exact Top Header: FocusSync wordmark + tagline, compact Devices & Settings icon buttons
        item {
            FocusScreenHeader(
                title = strings.appName,
                subtitle = strings.tagline,
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.pill),
                        color = tokens.primarySoft,
                        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.25f))
                    ) {
                        IconButton(
                            onClick = onOpenGeminiAssistant,
                            modifier = Modifier.testTag("home_ai_button")
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = if (isFa) "دستیار جمینای" else "Gemini Assistant",
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.pill),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = onOpenDevices,
                            modifier = Modifier.testTag("home_devices_button")
                        ) {
                            Icon(
                                Icons.Rounded.Devices,
                                contentDescription = strings.navDevices,
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.pill),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            com.example.ui.components.UserAvatar(
                                displayName = userName.ifBlank { if (isSignedIn) strings.appName else strings.localOfflineAccountLabel },
                                photoUrl = userPhotoUrl,
                                size = 32.dp,
                                borderColor = if (isSignedIn) tokens.online.copy(alpha = 0.65f) else tokens.primary.copy(alpha = 0.30f),
                                contentDescription = strings.navSettings
                            )
                        }
                    }
                }
            )
        }

        // Organized 2-tier Status Hierarchy (no duplicate sync action, predictable order)
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tier 1: Essential live status (single sync trigger + devices + active mode)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FocusSyncPill(
                        syncState = syncState,
                        pendingCount = pendingQueueCount,
                        onClick = onForceSync,
                        modifier = Modifier.testTag("dashboard_sync_pill")
                    )
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.pill),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(FocusRadius.pill))
                            .clickable(onClick = onOpenDevices)
                            .testTag("dashboard_devices_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Devices,
                                contentDescription = null,
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isFa) "$onlineCount/${devices.size.coerceAtLeast(onlineCount)} دستگاه"
                                else "$onlineCount/${devices.size.coerceAtLeast(onlineCount)} online",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                    if (resolvedPerformanceState != null) {
                        com.example.ui.components.ActivePerformanceModePill(
                            resolvedState = resolvedPerformanceState,
                            onClick = onOpenPerformanceModes
                        )
                    }
                    if (totalReservedMin > 0L) {
                        FocusStatusBadge(
                            text = "${strings.reservedPoolLabel}: ${formatDuration(totalReservedMin, strings)}",
                            color = tokens.warning
                        )
                    }
                }

                // Tier 2: Secondary quick-access actions (organized separately from live status)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FocusStatusBadge(
                        text = if (isFa) "درخواست زمان و تاریخچه" else "Time Requests",
                        color = tokens.primary,
                        onClick = onOpenTimeGovernance,
                        modifier = Modifier.testTag("dashboard_time_governance_pill")
                    )
                    FocusStatusBadge(
                        text = if (isFa) "پروفایل‌های قوانین" else "Rule Profiles",
                        color = tokens.accent,
                        onClick = onOpenRuleProfiles,
                        modifier = Modifier.testTag("dashboard_rule_profiles_pill")
                    )
                    if (prefs.focusStreakDays > 0L) {
                        FocusStatusBadge(
                            text = if (isFa) "${prefs.focusStreakDays} روز پیوستگی" else "${prefs.focusStreakDays}d streak",
                            color = tokens.online,
                            onClick = onOpenFocus,
                            modifier = Modifier.testTag("dashboard_streak_pill")
                        )
                    }
                }
            }
        }

        // Optional GitHub Update Available Banner
        if (availableUpdate != null) {
            item(key = "update_banner") {
                UpdateAvailableBanner(
                    release = availableUpdate,
                    onOpenUpdate = onOpenUpdate,
                    onDismiss = onDismissUpdate,
                    modifier = Modifier.staggeredEntrance(0)
                )
            }
        }

        // Live Real-Protection Status Card
        item {
            ProtectionStatusCard(
                isProtectionActive = isProtectionActive,
                permissionStatuses = permissionStatuses,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.staggeredEntrance(1)
            )
        }

        // Offline notice
        item {
            AnimatedVisibility(visible = syncState == SyncState.OFFLINE) {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.lg,
                    contentPadding = 12.dp,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = strings.offlineModeActiveHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        // Break reminder alert
        if (breakAlertPolicy != null) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.lg,
                    contentPadding = 12.dp,
                    accentBorderColor = tokens.accent.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.breakReminderMsg} (${breakAlertPolicy.appLabel})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBreakAlert) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.dismiss, tint = tokens.textSecondary)
                        }
                    }
                }
            }
        }

        // Usage access permission banner
        if (!hasUsagePermission) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorderColor = tokens.warning.copy(alpha = 0.45f),
                    contentPadding = FocusSpacing.lg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FocusIconBadge(icon = Icons.Rounded.NotificationsActive, tint = tokens.warning, size = 44.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.usagePermBannerTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = strings.usagePermBannerBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onGrantUsageAccess,
                        shape = RoundedCornerShape(FocusRadius.pill),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.warning),
                        modifier = Modifier.testTag("grant_usage_access_button")
                    ) {
                        Text(strings.grantAccess, color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }

        // EXACT Hero Screen Time Card (Centered big ring + Remaining text + 3 soft metric tiles)
        item {
            val ringColor = when {
                usedRatio >= 0.85f -> tokens.warning
                else -> tokens.primary
            }
            FocusCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(2),
                cornerRadius = FocusRadius.hero,
                contentPadding = FocusSpacing.xl,
                glassTier = GlassTier.MEDIUM,
                onClick = onOpenAnalytics
            ) {
                val animatedUsedPercent = rememberAnimatedCount(usedPercent)
                val animatedConsumedMin = rememberAnimatedCount(totalConsumedMin.toInt()).toLong()
                val animatedRemainingMin = rememberAnimatedCount(remainingMin.toInt()).toLong()
                val animatedUnlocks = rememberAnimatedCount(usageSummary.unlockCountToday.toInt())
                val animatedLaunches = rememberAnimatedCount(usageSummary.totalLaunchesToday.toInt())

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    com.example.ui.components.LivingBalanceRing(
                        progress = usedRatio,
                        color = ringColor,
                        trackColor = tokens.trackColor,
                        performanceMode = resolvedPerformanceState?.activeMode ?: prefs.performanceMode,
                        strokeWidth = 10.dp,
                        modifier = Modifier.size(186.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "$animatedUsedPercent%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = formatDuration(animatedConsumedMin, strings),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = strings.usedToday,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.dashboardHeroTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatDuration(animatedRemainingMin, strings),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = strings.remaining,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3 soft gray stat tiles inside the Hero card
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroMiniTile(
                            label = strings.sharedQuotaPool,
                            value = formatDuration(totalDailyQuotaMin, strings),
                            onClick = {
                                haptics.tap()
                                onOpenLimits()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        HeroMiniTile(
                            label = strings.unlocksTodayLabel,
                            value = "$animatedUnlocks",
                            onClick = {
                                haptics.tap()
                                onOpenAnalytics()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        HeroMiniTile(
                            label = strings.launchesTodayLabel,
                            value = "$animatedLaunches",
                            onClick = {
                                haptics.tap()
                                onOpenAnalytics()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // EXACT Combined Quick Start + Bedtime Card
        item {
            val isRunning = activeFocus != null
            FocusGroupCard(cornerRadius = FocusRadius.hero) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f))
                        .clickable {
                            haptics.tap()
                            onOpenFocus()
                        }
                        .padding(18.dp)
                        .testTag("dashboard_focus_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = if (isRunning) tokens.online else tokens.primary,
                            modifier = Modifier
                                .size(20.dp)
                                .livePulse(enabled = isRunning, minScale = 0.94f, maxScale = 1.15f)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRunning) strings.activeFocusBanner
                                else if (isFa) "قفل و تمرکز سریع" else strings.quickFocusTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            if (isRunning) {
                                ActiveFocusCountdownSubtitle(
                                    title = activeFocus?.title.orEmpty(),
                                    focusSecondsFlow = focusSecondsFlow,
                                    fallbackSeconds = focusSecondsLeft,
                                    color = tokens.textSecondary
                                )
                            } else {
                                Text(
                                    text = if (isFa) "شروع یک‌لمسی قفل برنامه‌ها و تمرکز" else strings.noActiveFocus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                        if (isRunning) {
                            FocusStatusBadge(text = strings.active, color = tokens.online)
                        }
                    }

                    if (!isRunning) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(15L, 30L, 60L).forEach { mins ->
                                val chipInteraction = remember(mins) { MutableInteractionSource() }
                                Surface(
                                    shape = RoundedCornerShape(FocusRadius.md),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.18f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressScaleFeedback(chipInteraction, pressedScale = 0.94f)
                                        .clip(RoundedCornerShape(FocusRadius.md))
                                        .clickable(
                                            interactionSource = chipInteraction,
                                            indication = androidx.compose.material3.ripple(bounded = true)
                                        ) {
                                            haptics.start()
                                            onQuickStartFocus(mins)
                                        }
                                        .testTag("quick_focus_${mins}_chip")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = tokens.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "$mins ${strings.minutesShort}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                FocusRowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        FocusIconBadge(
                            icon = Icons.Rounded.Bedtime,
                            tint = tokens.tertiary,
                            size = 38.dp,
                            iconSize = 20.dp
                        )
                        Column {
                            Text(
                                text = strings.bedtimeTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = strings.bedtimeWindowFmt.format(
                                    prefs.bedtimeStartMin / 60,
                                    prefs.bedtimeStartMin % 60,
                                    prefs.bedtimeEndMin / 60,
                                    prefs.bedtimeEndMin % 60
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    com.example.ui.components.FocusToggleSwitch(
                        checked = prefs.bedtimeEnabled,
                        onCheckedChange = onToggleBedtime,
                        contentDescriptionLabel = strings.bedtimeTitle,
                        modifier = Modifier.testTag("bedtime_toggle")
                    )
                }
            }
        }

        // Rotating Persian/English Daily Focus Tip & Streak Card
        item(key = "daily_tip_card") {
            DailyTipsCard(
                streakDays = prefs.focusStreakDays,
                modifier = Modifier.staggeredEntrance(3)
            )
        }

        // EXACT Smart Profile Pill Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.smartProfileTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FocusProfile.entries.forEach { profile ->
                        val selected = prefs.activeProfile == profile
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.pill),
                            color = if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(RoundedCornerShape(FocusRadius.pill))
                                .clickable { onSelectProfile(profile) }
                        ) {
                            Text(
                                text = if (isFa) profile.labelFa else profile.labelEn,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        // EXACT Hourly Usage Trend Card with Peak Highlight Badge
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.hero,
                contentPadding = 18.dp,
                onClick = onOpenAnalytics
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.hourlyUsageTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    if (peakHourMin > 0L) {
                        Text(
                            text = "%02d:00 • ${formatDuration(peakHourMin, strings)}".format(peakHourIndex),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                HourlyPeakBarChart(
                    hourlyMinutes = usageSummary.hourlyMinutes,
                    peakIndex = peakHourIndex,
                    primaryColor = tokens.primary,
                    mutedColor = tokens.primary.copy(alpha = 0.24f),
                    gridColor = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        // Restricted apps summary
        item {
            FocusSectionHeader(
                title = strings.restrictedAppsTitle,
                icon = Icons.Rounded.Shield,
                trailing = {
                    FocusStatusBadge(
                        text = strings.navLimits,
                        color = tokens.primary,
                        onClick = onOpenLimits
                    )
                }
            )
        }

        if (enabledPolicies.isEmpty()) {
            item {
                FocusEmptyState(
                    icon = Icons.Rounded.Shield,
                    title = strings.noLimitsYet,
                    actionLabel = strings.addFirstLimit,
                    onAction = onOpenLimits
                )
            }
        } else {
            item {
                val preview = enabledPolicies.take(4)
                FocusGroupCard(cornerRadius = FocusRadius.hero) {
                    preview.forEachIndexed { idx, policy ->
                        val quota = todayQuotas.firstOrNull { it.packageId == policy.packageId }
                        val used = quota?.consumedMinutes ?: usageSummary.perAppMinutes[policy.packageId] ?: 0L
                        val isZeroBlock = policy.dailyLimitMinutes == 0L
                        val limit = policy.dailyLimitMinutes.coerceAtLeast(1L)
                        val ratio = if (isZeroBlock) 1f else (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                        val barColor = when {
                            isZeroBlock || used >= limit -> tokens.danger
                            ratio >= 0.8f -> tokens.warning
                            else -> tokens.primary
                        }
                        val remaining = (policy.dailyLimitMinutes - used).coerceAtLeast(0L)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (prefs.mindfulPauseEnabled && !isZeroBlock && used < limit) {
                                        mindfulTarget = policy
                                    } else {
                                        onPreviewShield(policy)
                                    }
                                }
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
                                    FocusAppIcon(packageId = policy.packageId, label = policy.appLabel, size = 40.dp)
                                    Column {
                                        Text(
                                            text = policy.appLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = if (isZeroBlock) {
                                                if (isFa) "مسدودسازی فوری (۰ دقیقه)" else "Instant block (0 min)"
                                            } else {
                                                "${if (policy.sharedQuota) strings.sharedQuotaPool else strings.deviceSpecificLabel} • $used / ${policy.dailyLimitMinutes} ${strings.minutesShort}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                FocusStatusBadge(
                                    text = if (isZeroBlock || remaining == 0L) strings.locked else "$remaining ${strings.minutesShort}",
                                    color = barColor
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(FocusRadius.pill)),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                        if (idx < preview.lastIndex) {
                            FocusRowDivider(startIndent = 68.dp)
                        }
                    }
                }
            }
        }

        // Smart Recommendations
        item {
            FocusSectionHeader(
                title = strings.smartRecsTitle,
                icon = Icons.Rounded.AutoAwesome,
                trailing = {
                    Button(
                        onClick = onAnalyzeHabits,
                        enabled = !isAnalyzingRecs,
                        shape = RoundedCornerShape(FocusRadius.pill),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("analyze_habits_button")
                    ) {
                        if (isAnalyzingRecs) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.analyzeHabits, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            )
        }

        if (newRecs.isEmpty()) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero,
                    onClick = onOpenGeminiAssistant
                ) {
                    Text(
                        text = strings.apiKeyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            items(newRecs.take(3), key = { it.id.ifBlank { "${it.suggestedPackageId}_${it.title}" } }) { rec ->
                FocusCard(modifier = Modifier.fillMaxWidth(), cornerRadius = FocusRadius.hero) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rec.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        FocusStatusBadge(
                            text = if (rec.source == RecommendationSource.GEMINI.name) strings.sourceGemini else strings.sourceLocal,
                            color = if (rec.source == RecommendationSource.GEMINI.name) tokens.accent else tokens.tertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = rec.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApplyRecommendation(rec) },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("apply_rec_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.applyLimit)
                        }
                        OutlinedButton(
                            onClick = { onDismissRecommendation(rec.id) },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.dismiss)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(FocusSpacing.bottomBarClearance)) }
    }

    mindfulTarget?.let { policy ->
        AlertDialog(
            onDismissRequest = { mindfulTarget = null },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.mindfulPromptTitle) },
            text = { Text("${strings.mindfulPromptBody}\n\n${policy.appLabel}") },
            confirmButton = {
                Button(
                    onClick = {
                        mindfulTarget = null
                        onPreviewShield(policy)
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { mindfulTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun HeroMiniTile(
    label: String,
    value: String,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(FocusRadius.md))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HourlyPeakBarChart(
    hourlyMinutes: List<Long>,
    peakIndex: Int,
    primaryColor: Color,
    mutedColor: Color,
    gridColor: Color
) {
    val data = if (hourlyMinutes.size >= 24) hourlyMinutes.take(24)
    else List(24) { i -> hourlyMinutes.getOrElse(i) { 0L } }
    val maxVal = (data.maxOrNull() ?: 0L).coerceAtLeast(1L)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
        ) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            // 2 subtle horizontal guide lines
            listOf(0.25f, 0.62f).forEach { frac ->
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height * frac),
                    end = Offset(size.width, size.height * frac),
                    strokeWidth = 1.5f,
                    pathEffect = dash
                )
            }
            // Baseline
            drawLine(
                color = gridColor,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.8f
            )
            val slotW = size.width / 24f
            val barW = (slotW * 0.56f).coerceIn(4f, 16f)
            data.forEachIndexed { i, value ->
                val ratio = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = if (value == 0L) 6f else (ratio * (size.height - 8f)).coerceAtLeast(8f)
                val left = i * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = when {
                        i == peakIndex && value > 0L -> primaryColor
                        value == 0L -> gridColor
                        else -> mutedColor
                    },
                    topLeft = Offset(left, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00", "04", "08", "12", "16", "20", "23").forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActiveFocusCountdownSubtitle(
    title: String,
    focusSecondsFlow: kotlinx.coroutines.flow.StateFlow<Long>?,
    fallbackSeconds: Long,
    color: Color
) {
    val seconds = if (focusSecondsFlow != null) {
        val state by focusSecondsFlow.collectAsStateWithLifecycle()
        state
    } else {
        fallbackSeconds
    }
    val mins = (seconds / 60L).coerceAtLeast(0L)
    val secs = (seconds % 60L).coerceAtLeast(0L)
    Text(
        text = "$title • %02d:%02d".format(mins, secs),
        style = MaterialTheme.typography.bodySmall,
        color = color
    )
}

