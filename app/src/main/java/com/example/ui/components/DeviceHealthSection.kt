package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.HealthActionType
import com.example.data.model.HealthSeverity
import com.example.data.model.PermissionStatuses
import com.example.domain.HealthMonitorEngine
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens

/**
 * Compact expandable Device Health Center card integrated cleanly into DevicesHubScreen.
 * Surfaces real permission states, sync freshness, queue backlog, battery alerts, and actionable deep links.
 */
@Composable
fun DeviceHealthCenterCard(
    deviceName: String,
    permissions: PermissionStatuses,
    batteryPct: Int,
    isCharging: Boolean,
    pendingQueueCount: Int,
    lastSyncEpochMs: Long,
    lastSyncError: String?,
    accessibilityRunning: Boolean,
    isFa: Boolean,
    onAction: (HealthActionType) -> Unit,
    remoteDevices: List<com.example.data.model.DeviceRecord> = emptyList(),
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val dispatchHaptic = rememberHapticDispatcher()
    var expanded by remember { mutableStateOf(false) }

    val health = remember(
        deviceName, permissions, batteryPct, isCharging,
        pendingQueueCount, lastSyncEpochMs, lastSyncError, accessibilityRunning
    ) {
        HealthMonitorEngine.evaluateLocalDevice(
            deviceId = "local",
            deviceName = deviceName,
            permissions = permissions,
            batteryPct = batteryPct,
            isCharging = isCharging,
            pendingQueueCount = pendingQueueCount,
            lastSyncEpochMs = lastSyncEpochMs,
            lastSyncError = lastSyncError,
            accessibilityRunning = accessibilityRunning,
            nowEpochMs = System.currentTimeMillis()
        )
    }

    val remoteHealthList = remember(remoteDevices) {
        val now = System.currentTimeMillis()
        remoteDevices.map { dev ->
            HealthMonitorEngine.evaluateRemoteDevice(device = dev, snapshot = null, nowEpochMs = now)
        }
    }

    val criticalKey = remember(health.issues) {
        health.issues
            .filter { it.severity == HealthSeverity.CRITICAL }
            .sortedBy { it.code }
            .joinToString("|") { it.code }
    }
    androidx.compose.runtime.LaunchedEffect(criticalKey) {
        if (criticalKey.isNotEmpty()) {
            dispatchHaptic(HapticEvent.WARNING, "health_critical_$criticalKey")
        }
    }

    val statusColor = when (health.severity) {
        HealthSeverity.HEALTHY -> tokens.online
        HealthSeverity.CRITICAL -> tokens.danger
        else -> tokens.warning
    }
    val statusIcon = when (health.severity) {
        HealthSeverity.HEALTHY -> Icons.Rounded.CheckCircle
        HealthSeverity.CRITICAL -> Icons.Rounded.BatteryAlert
        else -> Icons.Rounded.Warning
    }

    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable {
                dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                expanded = !expanded
            }
            .testTag("device_health_center_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HealthAndSafety,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (isFa) "مرکز سلامت دستگاه (${health.scorePct}%)" else "Device Health (${health.scorePct}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (isFa) {
                                "${health.severity.labelFa} • ${health.freshness.labelFa} • صف: $pendingQueueCount"
                            } else {
                                "${health.severity.labelEn} • ${health.freshness.labelEn} • Queue: $pendingQueueCount"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                }
                Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isFa) "جزئیات سلامت" else "Toggle health details",
                    tint = tokens.textSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (health.issues.isEmpty()) {
                        Text(
                            text = if (isFa) "تمام دسترسی‌ها، سرویس‌ها و وضعیت همگام‌سازی این گوشی سالم هستند."
                            else "All permissions, enforcement services, and sync state are healthy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.online
                        )
                    } else {
                        health.issues.forEach { issue ->
                            val issueColor = if (issue.severity == HealthSeverity.CRITICAL) tokens.danger else tokens.warning
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.md),
                                color = issueColor.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, issueColor.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isFa) issue.titleFa else issue.titleEn,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = issueColor
                                        )
                                        Text(
                                            text = if (isFa) issue.detailFa else issue.detailEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                    if (issue.action != HealthActionType.NONE) {
                                        OutlinedButton(
                                            onClick = {
                                                dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                                                onAction(issue.action)
                                            },
                                            modifier = Modifier.height(48.dp).testTag("health_action_${issue.code}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.size(4.dp))
                                            Text(
                                                text = if (issue.action == HealthActionType.RETRY_SYNC) {
                                                    if (isFa) "تلاش مجدد" else "Retry"
                                                } else {
                                                    if (isFa) "اصلاح" else "Fix"
                                                },
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (remoteHealthList.isNotEmpty()) {
                        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = if (isFa) "سلامت دستگاه‌های متصل (${remoteHealthList.size})" else "Linked Devices Health (${remoteHealthList.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textSecondary
                        )
                        remoteHealthList.forEach { rh ->
                            val rColor = when (rh.severity) {
                                HealthSeverity.HEALTHY -> tokens.online
                                HealthSeverity.CRITICAL -> tokens.danger
                                HealthSeverity.REVOKED -> tokens.textSecondary
                                else -> tokens.warning
                            }
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.md),
                                color = tokens.tileSurface,
                                border = BorderStroke(1.dp, rColor.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth().testTag("remote_health_${rh.deviceId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rh.deviceName} (${rh.scorePct}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = if (isFa) "${rh.severity.labelFa} • ${rh.freshness.labelFa}"
                                            else "${rh.severity.labelEn} • ${rh.freshness.labelEn}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rColor
                                        )
                                    }
                                    if (rh.issues.isNotEmpty()) {
                                        Text(
                                            text = if (isFa) "${rh.issues.size} مورد" else "${rh.issues.size} issue(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rColor,
                                            fontWeight = FontWeight.Bold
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
}
