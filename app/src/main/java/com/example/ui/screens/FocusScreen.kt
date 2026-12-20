package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceRecord
import com.example.data.model.FocusModeType
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.OverrideLog
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusProgressRing
import com.example.ui.components.FocusScreenHeader
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.FocusToggleRow
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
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

    val activeSession = focusSessions.firstOrNull {
        it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name
    }
    val completedSessions = remember(focusSessions) {
        focusSessions.filter {
            it.status == FocusSessionStatus.COMPLETED.name || it.status == FocusSessionStatus.CANCELLED.name
        }
    }

    var focusMode by remember { mutableStateOf(FocusModeType.POMODORO) }
    var selectedDuration by remember { mutableLongStateOf(25L) }
    var sessionTitle by remember { mutableStateOf("") }
    var crossDevice by remember { mutableStateOf(true) }
    var strictMode by remember { mutableStateOf(true) }
    var showOverrideDialog by remember { mutableStateOf(false) }
    var showStrictEndDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = FocusSpacing.screenHorizontal, vertical = FocusSpacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(FocusSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            FocusScreenHeader(
                title = strings.focusTitle,
                subtitle = strings.focusSubtitle
            )
        }

        // Daily Focus Goal & Streak card
        item {
            val goal = prefs.dailyFocusGoalMinutes.coerceAtLeast(15L)
            val done = prefs.focusCompletedMinutesToday
            val ratio = (done.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
            FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.md) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(18.dp))
                        Text(strings.dailyFocusGoalTitle, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    }
                    FocusStatusBadge(
                        text = "${prefs.focusStreakDays} ${strings.streakLabel}",
                        color = tokens.accent
                    )
                }
                Spacer(modifier = Modifier.height(FocusSpacing.sm))
                Text(
                    text = "$done / $goal ${strings.minutesShort}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(FocusRadius.pill)),
                    color = if (ratio >= 1f) tokens.online else tokens.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }

        // Expressive Focus Timer Card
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
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = FocusRadius.xl,
                contentPadding = FocusSpacing.xl
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(FocusSpacing.md)
                ) {
                    if (activeSession == null) {
                        val modes = FocusModeType.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = focusMode == mode,
                                    onClick = {
                                        focusMode = mode
                                        selectedDuration = mode.defaultMinutes
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                                ) {
                                    Text(if (lang == AppLanguage.FA) mode.labelFa else mode.labelEn, maxLines = 1)
                                }
                            }
                        }
                    }

                    FocusProgressRing(
                        progress = progress,
                        centerValue = "%02d:%02d".format(mins, secs),
                        centerLabel = activeSession?.title
                            ?: (if (lang == AppLanguage.FA) focusMode.labelFa else focusMode.labelEn),
                        ringSize = 196.dp,
                        strokeWidth = 12.dp,
                        activeColor = if (activeSession?.status == FocusSessionStatus.PAUSED.name) tokens.warning else tokens.primary
                    )

                    if (activeSession == null) {
                        OutlinedTextField(
                            value = sessionTitle,
                            onValueChange = { sessionTitle = it },
                            placeholder = { Text(strings.sessionTitleHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(FocusRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("focus_title_input")
                        )

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
                        ) {
                            listOf(15L, 25L, 45L, 60L, 90L).forEach { m ->
                                FilterChip(
                                    selected = selectedDuration == m,
                                    onClick = { selectedDuration = m },
                                    label = { Text("$m ${strings.minutesShort}") }
                                )
                            }
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            FocusToggleRow(
                                title = strings.crossDeviceLabel,
                                checked = crossDevice,
                                onCheckedChange = { crossDevice = it }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            FocusToggleRow(
                                title = strings.strictModeLabel,
                                checked = strictMode,
                                onCheckedChange = { strictMode = it }
                            )
                        }

                        Button(
                            onClick = {
                                val blocked = policies.filter { it.enabled }.map { it.packageId }
                                val devIds = if (crossDevice) devices.map { it.id } else emptyList()
                                val defaultLabel = if (lang == AppLanguage.FA) focusMode.labelFa else focusMode.labelEn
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
                            shape = RoundedCornerShape(FocusRadius.md),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_focus_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(strings.startSession, style = MaterialTheme.typography.titleSmall)
                        }
                    } else {
                        val isPaused = activeSession.status == FocusSessionStatus.PAUSED.name
                        Row(horizontalArrangement = Arrangement.spacedBy(FocusSpacing.md)) {
                            Button(
                                onClick = {
                                    onUpdateSessionStatus(
                                        activeSession,
                                        if (isPaused) FocusSessionStatus.ACTIVE else FocusSessionStatus.PAUSED
                                    )
                                },
                                shape = RoundedCornerShape(FocusRadius.sm),
                                modifier = Modifier.testTag("toggle_focus_pause_button")
                            ) {
                                Icon(if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (isPaused) strings.resumeSession else strings.pauseSession)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (activeSession.strictMode) showStrictEndDialog = true
                                    else onUpdateSessionStatus(activeSession, FocusSessionStatus.CANCELLED)
                                },
                                shape = RoundedCornerShape(FocusRadius.sm),
                                modifier = Modifier.testTag("end_focus_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, tint = tokens.danger)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(strings.endSession, color = tokens.danger)
                            }
                        }

                        TextButton(
                            onClick = { showOverrideDialog = true },
                            modifier = Modifier.testTag("emergency_override_button")
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(strings.emergencyOverride, color = tokens.warning)
                        }
                    }
                }
            }
        }

        // Synced devices list
        if (devices.isNotEmpty()) {
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    FocusSectionHeader(title = strings.syncedDevicesInFocus, icon = Icons.Filled.Devices)
                    Spacer(modifier = Modifier.height(FocusSpacing.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(FocusSpacing.sm)
                    ) {
                        devices.forEach { d ->
                            val participating = activeSession != null &&
                                (activeSession.crossDevice || d.id in activeSession.participatingDeviceIds)
                            FocusStatusBadge(
                                text = d.deviceName,
                                color = if (participating) tokens.online else tokens.textSecondary,
                                dotColor = if (participating) tokens.online else tokens.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // Recent sessions history
        item {
            FocusSectionHeader(title = strings.sessionHistoryTitle, icon = Icons.Filled.History)
        }
        if (completedSessions.isEmpty()) {
            item {
                FocusEmptyState(
                    icon = Icons.Filled.History,
                    title = strings.noSessionsYet
                )
            }
        } else {
            items(completedSessions.take(5), key = { it.id }) { s ->
                val isDone = s.status == FocusSessionStatus.COMPLETED.name
                FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.md) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Text(
                                "${s.durationMinutes} ${strings.minutesShort}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        FocusStatusBadge(
                            text = if (isDone) (if (lang == AppLanguage.FA) "تکمیل‌شده" else "Done")
                            else (if (lang == AppLanguage.FA) "لغو‌شده" else "Ended"),
                            color = if (isDone) tokens.online else tokens.textSecondary
                        )
                    }
                }
            }
        }

        // Emergency Override Audit Log
        if (overrideLogs.isNotEmpty()) {
            item {
                FocusSectionHeader(title = strings.overrideLogTitle, icon = Icons.Filled.Warning)
            }
            items(overrideLogs.take(4), key = { it.id }) { log ->
                FocusCard(modifier = Modifier.fillMaxWidth(), contentPadding = FocusSpacing.md) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.reason, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Text(log.packageId, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                        }
                        FocusStatusBadge(text = "${log.durationMinutes} ${strings.minutesShort}", color = tokens.warning)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(FocusSpacing.bottomBarClearance)) }
    }

    if (showOverrideDialog) {
        var reason by remember { mutableStateOf("") }
        var duration by remember { mutableLongStateOf(5L) }
        AlertDialog(
            onDismissRequest = { showOverrideDialog = false },
            title = { Text(strings.emergencyOverride) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5L, 10L, 15L).forEach { m ->
                            FilterChip(
                                selected = duration == m,
                                onClick = { duration = m },
                                label = { Text("$m ${strings.minutesShort}") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.overrideReasonLabel) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onLogOverride("focus_session", duration, reason.ifBlank { "Urgent request" })
                    showOverrideDialog = false
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showOverrideDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showStrictEndDialog && activeSession != null) {
        AlertDialog(
            onDismissRequest = { showStrictEndDialog = false },
            title = { Text(strings.strictConfirmTitle) },
            text = { Text(strings.strictConfirmBody) },
            confirmButton = {
                Button(onClick = {
                    onUpdateSessionStatus(activeSession, FocusSessionStatus.CANCELLED)
                    showStrictEndDialog = false
                }) { Text(strings.endSession) }
            },
            dismissButton = {
                TextButton(onClick = { showStrictEndDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
