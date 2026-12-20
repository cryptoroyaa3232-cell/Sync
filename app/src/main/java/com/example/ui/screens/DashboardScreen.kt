package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceRecord
import com.example.data.model.FocusProfile
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.RecommendationSource
import com.example.data.model.RecommendationStatus
import com.example.data.model.SharedQuota
import com.example.data.model.SmartRecommendation
import com.example.data.model.SyncState
import com.example.ui.components.FocusAppIcon
import com.example.ui.components.FocusBarChart
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusProgressRing
import com.example.ui.components.FocusScreenHeader
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.FocusSyncPill
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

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
    pendingQueueCount: Int,
    syncState: SyncState = SyncState.ONLINE,
    reservedQuotas: Map<String, Long> = emptyMap(),
    breakAlertPolicy: AppPolicy? = null,
    isAnalyzingRecs: Boolean,
    isSyncing: Boolean,
    focusSecondsLeft: Long,
    onGrantUsageAccess: () -> Unit,
    onForceSync: () -> Unit,
    onDismissBreakAlert: () -> Unit = {},
    onOpenFocus: () -> Unit,
    onQuickStartFocus: (Long) -> Unit = {},
    onOpenLimits: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onSelectProfile: (FocusProfile) -> Unit = {},
    onToggleBedtime: (Boolean) -> Unit = {},
    onPreviewShield: (AppPolicy) -> Unit,
    onAnalyzeHabits: () -> Unit,
    onApplyRecommendation: (SmartRecommendation) -> Unit,
    onDismissRecommendation: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current

    var mindfulTarget by remember { mutableStateOf<AppPolicy?>(null) }

    val activeFocus = focusSessions.firstOrNull {
        it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name
    }
    val enabledPolicies = policies.filter { it.enabled }
    val totalDailyQuotaMin = enabledPolicies.filter { it.dailyLimitMinutes > 0L }.sumOf { it.dailyLimitMinutes }
        .takeIf { it > 0L } ?: 240L
    val totalConsumedMin = quotas.sumOf { it.consumedMinutes }
        .takeIf { it > 0L } ?: usageSummary.totalMinutesToday
    val remainingMin = (totalDailyQuotaMin - totalConsumedMin).coerceAtLeast(0L)
    val usedRatio = (totalConsumedMin.toFloat() / totalDailyQuotaMin.toFloat()).coerceIn(0f, 1f)
    val newRecs = recommendations.filter { it.status == RecommendationStatus.NEW.name }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = FocusSpacing.screenHorizontal, vertical = FocusSpacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(FocusSpacing.md)
    ) {
        // Unified Home Header with Devices & Settings shortcuts (keeping bottom bar strictly 4 tabs)
        item {
            FocusScreenHeader(
                title = strings.appName,
                subtitle = strings.tagline,
                trailing = {
                    IconButton(
                        onClick = onOpenDevices,
                        modifier = Modifier.testTag("home_devices_button")
                    ) {
                        Icon(Icons.Filled.Devices, contentDescription = strings.navDevices, tint = tokens.textPrimary)
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = strings.navSettings, tint = tokens.textPrimary)
                    }
                }
            )
        }

        // Compact connectivity + quick refresh strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusSyncPill(
                    syncState = syncState,
                    pendingCount = pendingQueueCount,
                    onClick = onForceSync,
                    modifier = Modifier.testTag("dashboard_sync_pill")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FocusStatusBadge(
                        text = "${devices.size} ${strings.devicesCount}",
                        color = tokens.primary,
                        icon = Icons.Filled.Devices,
                        onClick = onOpenDevices
                    )
                    IconButton(
                        onClick = onForceSync,
                        modifier = Modifier.testTag("dashboard_refresh_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primary)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = strings.syncNow, tint = tokens.textSecondary)
                        }
                    }
                }
            }
        }

        // Offline mode notice
        item {
            AnimatedVisibility(visible = syncState == SyncState.OFFLINE) {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.md,
                    contentPadding = FocusSpacing.md,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    accentBorderColor = tokens.textSecondary.copy(alpha = 0.35f)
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
                    cornerRadius = FocusRadius.md,
                    contentPadding = FocusSpacing.md,
                    accentBorderColor = tokens.accent.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.breakReminderMsg} (${breakAlertPolicy.appLabel})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBreakAlert) {
                            Icon(Icons.Filled.Close, contentDescription = strings.dismiss, tint = tokens.textSecondary)
                        }
                    }
                }
            }
        }

        // UsageStats permission banner
        if (!hasUsagePermission) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorderColor = tokens.warning.copy(alpha = 0.55f),
                    contentPadding = FocusSpacing.lg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(tokens.warning.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = tokens.warning)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.usagePermBannerTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = strings.usagePermBannerBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(FocusSpacing.sm))
                    Button(
                        onClick = onGrantUsageAccess,
                        shape = RoundedCornerShape(FocusRadius.sm),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.warning),
                        modifier = Modifier.testTag("grant_usage_access_button")
                    ) {
                        Text(strings.grantAccess, color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }

        // Hero Screen Time Card
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.xl,
                contentPadding = FocusSpacing.xl
            ) {
                Text(
                    text = strings.dashboardHeroTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary
                )
                Spacer(modifier = Modifier.height(FocusSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FocusProgressRing(
                        progress = usedRatio,
                        centerValue = formatDuration(totalConsumedMin, strings),
                        centerLabel = strings.usedToday,
                        ringSize = 136.dp,
                        strokeWidth = 11.dp,
                        activeColor = if (usedRatio > 0.85f) tokens.danger else tokens.primary
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = FocusSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
                    ) {
                        HomeMetricTile(
                            label = strings.remaining,
                            value = formatDuration(remainingMin, strings),
                            color = if (remainingMin == 0L) tokens.danger else tokens.online
                        )
                        HomeMetricTile(
                            label = strings.unlocksTodayLabel,
                            value = "${usageSummary.unlockCountToday}",
                            color = tokens.accent
                        )
                        FocusStatusBadge(
                            text = "${enabledPolicies.size} ${strings.restrictedAppsTitle}",
                            color = tokens.tertiary,
                            icon = Icons.Filled.Shield,
                            onClick = onOpenLimits
                        )
                    }
                }
                Spacer(modifier = Modifier.height(FocusSpacing.md))
                LinearProgressIndicator(
                    progress = { usedRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(FocusRadius.pill)),
                    color = if (usedRatio > 0.85f) tokens.danger else tokens.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }

        // Smart Profile selector (Study / Work / Sleep / Personal)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(FocusSpacing.xs)) {
                Text(
                    text = strings.smartProfileTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
                ) {
                    FocusProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = prefs.activeProfile == profile,
                            onClick = { onSelectProfile(profile) },
                            label = {
                                Text(if (lang == AppLanguage.FA) profile.labelFa else profile.labelEn)
                            }
                        )
                    }
                }
            }
        }

        // Focus status + Quick Focus 1-tap presets
        item {
            FocusCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_focus_card"),
                onClick = onOpenFocus,
                accentBorderColor = if (activeFocus != null) tokens.accent.copy(alpha = 0.55f) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(FocusRadius.sm))
                                .background(
                                    (if (activeFocus != null) tokens.accent else tokens.primary).copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelfImprovement,
                                contentDescription = null,
                                tint = if (activeFocus != null) tokens.accent else tokens.primary
                            )
                        }
                        Column {
                            Text(
                                text = if (activeFocus != null) strings.activeFocusBanner else strings.noActiveFocus,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (activeFocus != null) {
                                    val mins = focusSecondsLeft / 60L
                                    val secs = focusSecondsLeft % 60L
                                    "${activeFocus.title} • %02d:%02d".format(mins, secs)
                                } else {
                                    strings.focusSubtitle
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    FocusStatusBadge(
                        text = if (activeFocus != null) strings.active else strings.startFocusNow,
                        color = if (activeFocus != null) tokens.online else tokens.primary,
                        icon = if (activeFocus == null) Icons.Filled.PlayArrow else null
                    )
                }
                if (activeFocus == null) {
                    Spacer(modifier = Modifier.height(FocusSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(FocusSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.quickFocusTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                        listOf(15L, 25L, 50L).forEach { mins ->
                            SuggestionChip(
                                onClick = { onQuickStartFocus(mins) },
                                label = { Text("$mins ${strings.minutesShort}") },
                                modifier = Modifier.testTag("quick_focus_${mins}_chip")
                            )
                        }
                    }
                }
            }
        }

        // Sleep & Bedtime compact control
        item {
            FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.md) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(FocusRadius.sm))
                                .background(tokens.tertiary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Bedtime, contentDescription = null, tint = tokens.tertiary)
                        }
                        Column {
                            Text(strings.bedtimeTitle, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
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
                    Switch(
                        checked = prefs.bedtimeEnabled,
                        onCheckedChange = onToggleBedtime,
                        modifier = Modifier.testTag("bedtime_toggle")
                    )
                }
            }
        }

        // Hourly usage chart
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                FocusSectionHeader(
                    title = strings.hourlyUsageTitle,
                    icon = Icons.Filled.Schedule
                )
                Spacer(modifier = Modifier.height(FocusSpacing.md))
                val bucketed = (0 until 12).map { i ->
                    val h1 = usageSummary.hourlyMinutes.getOrElse(i * 2) { 0L }
                    val h2 = usageSummary.hourlyMinutes.getOrElse(i * 2 + 1) { 0L }
                    h1 + h2
                }
                FocusBarChart(
                    values = bucketed,
                    labels = listOf("00", "04", "08", "12", "16", "20", "24"),
                    barColor = tokens.primary
                )
            }
        }

        // Restricted apps summary with real icons
        item {
            FocusSectionHeader(
                title = strings.restrictedAppsTitle,
                icon = Icons.Filled.Block,
                trailing = {
                    FocusStatusBadge(text = strings.navLimits, color = tokens.primary, onClick = onOpenLimits)
                }
            )
        }

        if (enabledPolicies.isEmpty()) {
            item {
                FocusEmptyState(
                    icon = Icons.Filled.Shield,
                    title = strings.noLimitsYet,
                    actionLabel = strings.addFirstLimit,
                    onAction = onOpenLimits
                )
            }
        } else {
            items(enabledPolicies.take(4), key = { it.id.ifBlank { it.packageId } }) { policy ->
                val quota = quotas.firstOrNull { it.packageId == policy.packageId }
                val used = quota?.consumedMinutes ?: usageSummary.perAppMinutes[policy.packageId] ?: 0L
                val limit = policy.dailyLimitMinutes.coerceAtLeast(1L)
                val ratio = (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                val barColor = when {
                    ratio >= 1f -> tokens.danger
                    ratio >= 0.8f -> tokens.warning
                    else -> tokens.primary
                }
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = FocusSpacing.md,
                    onClick = {
                        if (prefs.mindfulPauseEnabled && used < limit) mindfulTarget = policy
                        else onPreviewShield(policy)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md),
                            modifier = Modifier.weight(1f)
                        ) {
                            FocusAppIcon(packageId = policy.packageId, label = policy.appLabel, size = 40.dp)
                            Column {
                                Text(
                                    text = policy.appLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary
                                )
                                val reservedNote = if (syncState == SyncState.OFFLINE && policy.sharedQuota) {
                                    val r = reservedQuotas[policy.packageId] ?: 0L
                                    " • ${strings.reservedPoolLabel} $r ${strings.minutesShort}"
                                } else ""
                                Text(
                                    text = "${if (policy.sharedQuota) strings.sharedQuotaPool else strings.deviceSpecificLabel} • $used / $limit ${strings.minutesShort}$reservedNote",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                        if (used >= limit) {
                            FocusStatusBadge(text = strings.locked, color = tokens.danger)
                        } else {
                            FocusStatusBadge(text = "${limit - used} ${strings.minutesShort}", color = barColor)
                        }
                    }
                    Spacer(modifier = Modifier.height(FocusSpacing.sm))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(FocusRadius.pill)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
        }

        // Smart Recommendations
        item {
            FocusSectionHeader(
                title = strings.smartRecsTitle,
                icon = Icons.Filled.AutoAwesome,
                trailing = {
                    Button(
                        onClick = onAnalyzeHabits,
                        enabled = !isAnalyzingRecs,
                        shape = RoundedCornerShape(FocusRadius.pill),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("analyze_habits_button")
                    ) {
                        if (isAnalyzingRecs) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(strings.analyzeHabits, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            )
        }

        if (newRecs.isEmpty()) {
            item {
                FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.lg) {
                    Text(
                        text = strings.apiKeyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            items(newRecs.take(3), key = { it.id }) { rec ->
                FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.lg) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rec.title,
                            style = MaterialTheme.typography.titleSmall,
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
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onApplyRecommendation(rec) },
                            shape = RoundedCornerShape(FocusRadius.sm),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("apply_rec_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(strings.applyLimit)
                        }
                        OutlinedButton(
                            onClick = { onDismissRecommendation(rec.id) },
                            shape = RoundedCornerShape(FocusRadius.sm),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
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
            title = { Text(strings.mindfulPromptTitle) },
            text = { Text("${strings.mindfulPromptBody}\n\n${policy.appLabel}") },
            confirmButton = {
                Button(onClick = {
                    mindfulTarget = null
                    onPreviewShield(policy)
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { mindfulTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun HomeMetricTile(
    label: String,
    value: String,
    color: Color
) {
    val tokens = LocalGlassTokens.current
    FocusCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = FocusRadius.md,
        contentPadding = 10.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
