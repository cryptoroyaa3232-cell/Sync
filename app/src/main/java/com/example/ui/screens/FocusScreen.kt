package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceStatus
import com.example.data.model.FocusModeType
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.OverrideLog
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusGroupCard
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusProgressRing
import com.example.ui.components.FocusRowDivider
import com.example.ui.components.FocusScreenHeader
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.FocusToggleRow
import com.example.ui.components.ambientBreathingGlow
import com.example.ui.components.livePulse
import com.example.ui.components.rememberAnimatedCount
import com.example.ui.components.rememberAnimatedProgress
import com.example.ui.components.rememberFocusHaptics
import com.example.ui.components.staggeredEntrance
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    focusSessions: List<FocusSession>,
    devices: List<DeviceRecord>,
    policies: List<AppPolicy>,
    overrideLogs: List<OverrideLog>,
    focusSecondsLeft: Long,
    prefs: AppPreferences = AppPreferences(),
    onStartSession: (title: String, durationMin: Long, blocked: List<String>, essentials: List<String>, strict: Boolean, crossDevice: Boolean, deviceIds: List<String>) -> Unit,
    onUpdateSessionStatus: (FocusSession, FocusSessionStatus) -> Unit,
    onLogOverride: (packageId: String, durationMinutes: Long, reason: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val isFa = lang == AppLanguage.FA
    val haptics = rememberFocusHaptics()

    val activeSession = focusSessions.firstOrNull {
        it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name
    }
    val completedSessions = remember(focusSessions) {
        focusSessions.filter {
            it.status == FocusSessionStatus.COMPLETED.name || it.status == FocusSessionStatus.CANCELLED.name
        }
    }

    var prevActiveSessionId by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(activeSession?.id, completedSessions) {
        val prevId = prevActiveSessionId
        prevActiveSessionId = activeSession?.id
        if (prevId != null && activeSession?.id != prevId) {
            val finished = completedSessions.firstOrNull {
                it.id == prevId && it.status == FocusSessionStatus.COMPLETED.name
            }
            if (finished != null) {
                haptics.complete(dedupeKey = "focus_complete_${finished.id}")
            }
        }
    }

    var focusMode by remember { mutableStateOf(FocusModeType.POMODORO) }
    var selectedDuration by remember { mutableLongStateOf(25L) }
    var sessionTitle by remember { mutableStateOf("") }
    var crossDevice by remember { mutableStateOf(true) }
    var strictMode by remember { mutableStateOf(true) }
    var showOverrideDialog by remember { mutableStateOf(false) }
    var showStrictEndDialog by remember { mutableStateOf(false) }
    var showCustomDurationDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(
            horizontal = FocusSpacing.screenHorizontal,
            vertical = FocusSpacing.screenVertical
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            FocusScreenHeader(
                title = strings.focusTitle,
                subtitle = strings.focusSubtitle
            )
        }

        // EXACT Daily Focus Goal Card with warm flame square icon badge + streak pill
        item {
            val goal = prefs.dailyFocusGoalMinutes.coerceAtLeast(15L)
            val done = prefs.focusCompletedMinutesToday
            val ratio = (done.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
            val animatedRatio = rememberAnimatedProgress(ratio)
            val animatedStreak = rememberAnimatedCount(prefs.focusStreakDays.toInt())
            FocusCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(0),
                cornerRadius = FocusRadius.hero,
                contentPadding = 16.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FocusIconBadge(
                        icon = Icons.Rounded.LocalFireDepartment,
                        tint = tokens.warning,
                        size = 48.dp,
                        iconSize = 24.dp,
                        cornerRadius = 16.dp,
                        modifier = Modifier.ambientBreathingGlow(
                            color = tokens.warning,
                            enabled = prefs.focusStreakDays > 0L,
                            radiusFactor = 0.8f,
                            minAlpha = 0.08f,
                            maxAlpha = 0.22f
                        )
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.dailyFocusGoalTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.pill),
                                color = tokens.warning.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "$animatedStreak ${strings.streakLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.warning,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "${formatDuration(done, strings)} / ${formatDuration(goal, strings)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                        LinearProgressIndicator(
                            progress = { animatedRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(FocusRadius.pill)),
                            color = if (ratio >= 1f) tokens.online else tokens.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }
                }
            }
        }

        // EXACT Main Focus Stage Card: 3-pill mode switcher + clickable 230dp timer ring + title input + FlowRow chips + primary CTA
        item {
            val totalSeconds = if (activeSession != null) (activeSession.durationMinutes * 60L).coerceAtLeast(1L)
            else selectedDuration * 60L
            val displaySeconds = if (activeSession != null) focusSecondsLeft else selectedDuration * 60L
            val mins = displaySeconds / 60L
            val secs = displaySeconds % 60L
            val progress = if (activeSession != null) {
                1f - (displaySeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
            } else 0f

            FocusCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(1),
                cornerRadius = FocusRadius.hero,
                contentPadding = 16.dp,
                glassTier = GlassTier.MEDIUM
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (activeSession == null) {
                        // Pill capsule 3-mode switcher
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
                                FocusModeType.entries.forEach { mode ->
                                    val selected = focusMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(FocusRadius.pill),
                                        color = if (selected) tokens.primary else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(FocusRadius.pill))
                                            .clickable {
                                                haptics.tick()
                                                focusMode = mode
                                                if (mode == FocusModeType.CUSTOM) {
                                                    showCustomDurationDialog = true
                                                } else {
                                                    selectedDuration = mode.defaultMinutes
                                                }
                                            }
                                    ) {
                                        Text(
                                            text = if (isFa) mode.labelFa else mode.labelEn,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val isPausedBadge = activeSession.status == FocusSessionStatus.PAUSED.name
                        FocusStatusBadge(
                            text = if (isPausedBadge) {
                                if (isFa) "متوقف شده" else "Paused"
                            } else {
                                strings.activeFocusBanner
                            },
                            color = if (isPausedBadge) tokens.warning else tokens.online,
                            dotColor = if (isPausedBadge) tokens.warning else tokens.online,
                            modifier = Modifier.livePulse(enabled = !isPausedBadge, minScale = 0.97f, maxScale = 1.03f, minAlpha = 0.85f)
                        )
                    }

                    // Large clickable timer ring with soft ambient breathing glow while active
                    val isTimerActivelyRunning = activeSession != null && activeSession.status == FocusSessionStatus.ACTIVE.name
                    val ringAccent by animateColorAsState(
                        targetValue = if (activeSession?.status == FocusSessionStatus.PAUSED.name) tokens.warning else tokens.primary,
                        animationSpec = tween(320),
                        label = "focus_ring_color"
                    )
                    Box(
                        modifier = Modifier.ambientBreathingGlow(
                            color = ringAccent,
                            enabled = isTimerActivelyRunning,
                            radiusFactor = 0.65f,
                            minAlpha = 0.08f,
                            maxAlpha = 0.26f,
                            durationMs = 2800
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        FocusProgressRing(
                            progress = progress,
                            centerValue = "%02d:%02d".format(mins, secs),
                            centerLabel = activeSession?.title
                                ?: if (isFa) "برای تنظیم زمان لمس کنید" else "Tap to adjust time",
                            ringSize = 198.dp,
                            strokeWidth = 10.dp,
                            activeColor = ringAccent,
                            onClick = if (activeSession == null) ({
                                haptics.tap()
                                showCustomDurationDialog = true
                            }) else null
                        )
                    }

                    if (activeSession == null) {
                        OutlinedTextField(
                            value = sessionTitle,
                            onValueChange = { sessionTitle = it },
                            placeholder = {
                                Text(
                                    text = if (isFa) "عنوان جلسه (مثلاً مطالعه فصل ۳)" else strings.sessionTitleHint,
                                    color = tokens.textSecondary
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(FocusRadius.lg),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("focus_title_input")
                        )

                        // EXACT Duration Chip Grid (1, 2, 5, 15, 25, 45, 60, 90 + Custom)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1L, 2L, 5L, 15L, 25L, 45L, 60L, 90L).forEach { m ->
                                val selected = selectedDuration == m
                                Surface(
                                    shape = RoundedCornerShape(FocusRadius.pill),
                                    color = if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(FocusRadius.pill))
                                        .clickable {
                                            haptics.tick()
                                            selectedDuration = m
                                        }
                                ) {
                                    Text(
                                        text = "$m ${strings.minutesShort}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            // Custom duration chip
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.pill),
                                color = tokens.primary.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.30f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(FocusRadius.pill))
                                    .clickable {
                                        haptics.tap()
                                        showCustomDurationDialog = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = tokens.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isFa) "دلخواه ($selectedDuration ${strings.minutesShort})"
                                        else "Custom (${selectedDuration}m)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.primary
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                haptics.start()
                                val blocked = policies.filter { it.enabled }.map { it.packageId }
                                val devIds = if (crossDevice) devices.map { it.id } else emptyList()
                                val defaultLabel = if (isFa) focusMode.labelFa else focusMode.labelEn
                                onStartSession(
                                    sessionTitle.trim().ifBlank { defaultLabel },
                                    selectedDuration,
                                    blocked,
                                    emptyList(),
                                    strictMode,
                                    crossDevice,
                                    devIds
                                )
                            },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("start_focus_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                strings.startSession,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        val isPaused = activeSession.status == FocusSessionStatus.PAUSED.name
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isPaused) haptics.resume() else haptics.pause()
                                    onUpdateSessionStatus(
                                        activeSession,
                                        if (isPaused) FocusSessionStatus.ACTIVE else FocusSessionStatus.PAUSED
                                    )
                                },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("toggle_focus_pause_button")
                            ) {
                                AnimatedContent(
                                    targetState = isPaused,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.85f)) togetherWith
                                            (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.85f))
                                    },
                                    label = "focus_pause_morph"
                                ) { paused ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (paused) strings.resumeSession else strings.pauseSession)
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (activeSession.strictMode) haptics.warning() else haptics.impact()
                                    if (activeSession.strictMode) showStrictEndDialog = true
                                    else onUpdateSessionStatus(activeSession, FocusSessionStatus.CANCELLED)
                                },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("end_focus_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, tint = tokens.danger)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.endSession, color = tokens.danger)
                            }
                        }

                        TextButton(
                            onClick = { showOverrideDialog = true },
                            modifier = Modifier.testTag("emergency_override_button")
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.emergencyOverride, color = tokens.warning)
                        }
                    }
                }
            }
        }

        // Cross-device & Strict Mode grouped toggles
        if (activeSession == null) {
            item {
                FocusGroupCard(cornerRadius = FocusRadius.hero) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        FocusToggleRow(
                            title = strings.crossDeviceLabel,
                            checked = crossDevice,
                            onCheckedChange = { crossDevice = it }
                        )
                        FocusRowDivider(startIndent = 0.dp, endIndent = 0.dp)
                        FocusToggleRow(
                            title = strings.strictModeLabel,
                            checked = strictMode,
                            onCheckedChange = { strictMode = it }
                        )
                    }
                }
            }
        }

        // EXACT Synced Devices card with soft gray rows & green/gray pills
        if (devices.isNotEmpty()) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero,
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Devices, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = strings.syncedDevicesInFocus,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                        }
                        Text(
                            text = "${devices.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        devices.forEach { d ->
                            val isOnline = d.status == DeviceStatus.ONLINE.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(FocusRadius.md))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = d.deviceName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = d.model.ifBlank { d.role },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary
                                    )
                                }
                                FocusStatusBadge(
                                    text = if (isOnline) strings.online else strings.offline,
                                    color = if (isOnline) tokens.online else tokens.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // EXACT Recent Focus Sessions Card with soft green check circle badges
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.hero,
                contentPadding = 16.dp
            ) {
                FocusSectionHeader(title = strings.sessionHistoryTitle, icon = Icons.Rounded.History)
                Spacer(modifier = Modifier.height(12.dp))
                if (completedSessions.isEmpty()) {
                    FocusEmptyState(
                        icon = Icons.Rounded.History,
                        title = strings.noSessionsYet
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        completedSessions.take(5).forEach { s ->
                            val isDone = s.status == FocusSessionStatus.COMPLETED.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(FocusRadius.md))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background((if (isDone) tokens.online else tokens.textSecondary).copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = if (isDone) tokens.online else tokens.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = s.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "${s.durationMinutes} ${strings.minutesShort}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                }
                                FocusStatusBadge(
                                    text = if (isDone) (if (isFa) "تکمیل‌شده" else "Done")
                                    else (if (isFa) "لغو‌شده" else "Ended"),
                                    color = if (isDone) tokens.online else tokens.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // EXACT Emergency Override Log Card with soft tinted row
        if (overrideLogs.isNotEmpty()) {
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero,
                    contentPadding = 16.dp
                ) {
                    FocusSectionHeader(title = strings.overrideLogTitle, icon = Icons.Rounded.Warning)
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        overrideLogs.take(4).forEach { log ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(FocusRadius.md))
                                    .background(tokens.warning.copy(alpha = 0.10f))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = log.reason,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${log.durationMinutes}m",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.warning
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(FocusSpacing.bottomBarClearance)) }
    }

    if (showCustomDurationDialog) {
        var customMinutes by remember { mutableLongStateOf(selectedDuration.coerceIn(1L, 240L)) }
        AlertDialog(
            onDismissRequest = { showCustomDurationDialog = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(if (isFa) "تنظیم مدت جلسه" else "Set session duration") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$customMinutes ${strings.minutesShort}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { customMinutes = (customMinutes - 5L).coerceAtLeast(1L) },
                            shape = RoundedCornerShape(FocusRadius.pill)
                        ) { Text("-5") }
                        Button(
                            onClick = { customMinutes = (customMinutes + 5L).coerceAtMost(240L) },
                            shape = RoundedCornerShape(FocusRadius.pill)
                        ) { Text("+5") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10L, 25L, 45L, 90L).forEach { m ->
                            FilterChip(
                                selected = customMinutes == m,
                                onClick = { customMinutes = m },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                label = { Text("${m}m") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedDuration = customMinutes
                        showCustomDurationDialog = false
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDurationDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showOverrideDialog) {
        var reason by remember { mutableStateOf("") }
        var duration by remember { mutableLongStateOf(5L) }
        AlertDialog(
            onDismissRequest = { showOverrideDialog = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.emergencyOverride) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5L, 10L, 15L).forEach { m ->
                            FilterChip(
                                selected = duration == m,
                                onClick = { duration = m },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                label = { Text("$m ${strings.minutesShort}") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.overrideReasonLabel) },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLogOverride("focus_session", duration, reason.ifBlank { "Urgent request" })
                        showOverrideDialog = false
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showOverrideDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showStrictEndDialog && activeSession != null) {
        AlertDialog(
            onDismissRequest = { showStrictEndDialog = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.strictConfirmTitle) },
            text = { Text(strings.strictConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSessionStatus(activeSession, FocusSessionStatus.CANCELLED)
                        showStrictEndDialog = false
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.endSession) }
            },
            dismissButton = {
                TextButton(onClick = { showStrictEndDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
