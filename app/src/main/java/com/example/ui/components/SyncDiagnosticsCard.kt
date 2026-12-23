package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.data.model.AppLanguage
import com.example.data.model.DeviceMode
import com.example.data.model.PolicyAckRecord
import com.example.data.model.PolicyAckState
import com.example.network.LanSyncEngine
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Deduplicates discovered LAN peer hosts and saved managed device LAN addresses
 * so the same physical phone is never counted twice.
 */
fun countUniqueLanPeers(
    discoveredHosts: List<String>,
    managedAddresses: List<String>
): Int {
    val unique = LinkedHashSet<String>()
    for (raw in discoveredHosts) {
        val (host, _) = LanSyncEngine.parseHostPort(raw, LanSyncEngine.DEFAULT_PORT)
        if (host.isNotBlank()) unique.add(host.lowercase(Locale.ROOT))
    }
    for (raw in managedAddresses) {
        val (host, _) = LanSyncEngine.parseHostPort(raw, LanSyncEngine.DEFAULT_PORT)
        if (host.isNotBlank()) unique.add(host.lowercase(Locale.ROOT))
    }
    return unique.size
}

/**
 * Lightweight, expandable live diagnostics HUD for hybrid Cloud + LAN P2P lock synchronization.
 * Surfaces real transport health (no false green), deduplicated peer count, last sync timestamp,
 * active error reasons, ping source/latency, all 3 permission blockers, and direct fix actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncDiagnosticsCard(
    cloudOnline: Boolean,
    lanServerRunning: Boolean,
    discoveredLanPeerCount: Int,
    pendingQueueCount: Int,
    pingLatencyMs: Long?,
    isPinging: Boolean,
    policyAcks: List<PolicyAckRecord>,
    deviceMode: DeviceMode,
    enforceSharedLocksOnSelf: Boolean,
    accessibilityEnabled: Boolean,
    overlayEnabled: Boolean,
    usageAccessEnabled: Boolean,
    onToggleEnforceSelf: (Boolean) -> Unit,
    onPingTest: () -> Unit,
    onForcePushAll: () -> Unit,
    onFixAccessibility: () -> Unit,
    onFixOverlay: () -> Unit,
    isSignedIn: Boolean = true,
    isSyncing: Boolean = false,
    lastSyncEpochMs: Long = 0L,
    lastSyncError: String? = null,
    lanError: String? = null,
    lastPingTransport: String? = null,
    lastPingError: String? = null,
    onFixUsageAccess: () -> Unit = {},
    onSignInClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val hasBlocker = !accessibilityEnabled || !overlayEnabled || !usageAccessEnabled
    val activeError = listOfNotNull(
        lastSyncError?.takeIf { it.isNotBlank() },
        lanError?.takeIf { it.isNotBlank() },
        lastPingError?.takeIf { it.isNotBlank() }
    ).firstOrNull()
    val enforcedCount = remember(policyAcks) { policyAcks.count { it.state == PolicyAckState.ENFORCED } }
    val failedCount = remember(policyAcks) { policyAcks.count { it.state == PolicyAckState.FAILED } }
    val hasRealConnection = cloudOnline || discoveredLanPeerCount > 0

    var expanded by remember(hasBlocker, activeError != null) {
        mutableStateOf(hasBlocker || activeError != null)
    }

    val statusColor = when {
        hasBlocker || failedCount > 0 || activeError != null -> MaterialTheme.colorScheme.error
        hasRealConnection -> tokens.online
        lanServerRunning -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    val lastSyncText = remember(lastSyncEpochMs, isFa) {
        if (lastSyncEpochMs <= 0L) null
        else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(lastSyncEpochMs))
    }

    val pingSourceLabel = when (lastPingTransport) {
        "LAN" -> if (isFa) "LAN" else "LAN"
        "CLOUD" -> if (isFa) "ابر" else "Cloud"
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasBlocker || failedCount > 0 || activeError != null) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                tokens.glassBorder
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("sync_diagnostics_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (always 48.dp+ touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("sync_diagnostics_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "وضعیت زنده همگام‌سازی و عیب‌یابی" else "Live Sync & Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    val summaryText = buildString {
                        val cloudLabel = when {
                            !isSignedIn -> if (isFa) "بدون حساب گوگل" else "Signed out"
                            isSyncing -> if (isFa) "در حال همگام‌سازی" else "Syncing"
                            cloudOnline -> if (isFa) "ابر متصل" else "Cloud OK"
                            else -> if (isFa) "ابر آفلاین" else "Cloud offline"
                        }
                        append(cloudLabel)
                        append(" • ")
                        append(
                            if (isFa) "همتای محلی: $discoveredLanPeerCount"
                            else "LAN peers: $discoveredLanPeerCount"
                        )
                        if (pingLatencyMs != null) {
                            append(" • ${pingLatencyMs}ms")
                            if (pingSourceLabel != null) append(" ($pingSourceLabel)")
                        }
                        if (enforcedCount > 0) {
                            append(if (isFa) " • $enforcedCount قفل‌شده" else " • $enforcedCount enforced")
                        }
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasBlocker || failedCount > 0 || activeError != null) MaterialTheme.colorScheme.error else tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = tokens.textSecondary
                )
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = tokens.glassBorder)

                    // Live transport pills
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val (cloudPillLabel, cloudPillIcon, cloudPillTint) = when {
                            !isSignedIn -> Triple(
                                if (isFa) "وارد نشده (آفلاین)" else "Signed out",
                                Icons.Rounded.CloudOff,
                                MaterialTheme.colorScheme.error
                            )
                            isSyncing -> Triple(
                                if (isFa) "در حال همگام‌سازی..." else "Syncing...",
                                Icons.Rounded.Sync,
                                tokens.primary
                            )
                            cloudOnline -> Triple(
                                if (isFa) "ابر متصل" else "Cloud Live",
                                Icons.Rounded.CloudDone,
                                tokens.online
                            )
                            else -> Triple(
                                if (isFa) "ابر قطع / آفلاین" else "Cloud Offline",
                                Icons.Rounded.CloudOff,
                                MaterialTheme.colorScheme.error
                            )
                        }
                        DiagPill(label = cloudPillLabel, icon = cloudPillIcon, tint = cloudPillTint)

                        val (lanLabel, lanIcon, lanTint) = when {
                            discoveredLanPeerCount > 0 -> Triple(
                                if (isFa) "وای‌فای محلی ($discoveredLanPeerCount همتا)" else "LAN P2P ($discoveredLanPeerCount)",
                                Icons.Rounded.Wifi,
                                tokens.online
                            )
                            lanServerRunning -> Triple(
                                if (isFa) "سرور محلی روشن (بدون همتا)" else "LAN ready (0 peers)",
                                Icons.Rounded.Wifi,
                                MaterialTheme.colorScheme.tertiary
                            )
                            else -> Triple(
                                if (isFa) "شبکه محلی خاموش" else "LAN Off",
                                Icons.Rounded.WifiOff,
                                tokens.textSecondary
                            )
                        }
                        DiagPill(label = lanLabel, icon = lanIcon, tint = lanTint)

                        if (pendingQueueCount > 0) {
                            DiagPill(
                                label = if (isFa) "$pendingQueueCount در صف آفلاین" else "$pendingQueueCount queued",
                                icon = Icons.Rounded.ErrorOutline,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (lastSyncText != null) {
                            DiagPill(
                                label = if (isFa) "آخرین همگام‌سازی: $lastSyncText" else "Last sync: $lastSyncText",
                                icon = Icons.Rounded.Schedule,
                                tint = tokens.textSecondary
                            )
                        }
                        if (pingLatencyMs != null) {
                            DiagPill(
                                label = buildString {
                                    append(if (isFa) "پینگ: ${pingLatencyMs}ms" else "Ping: ${pingLatencyMs}ms")
                                    if (pingSourceLabel != null) append(" ($pingSourceLabel)")
                                },
                                icon = Icons.Rounded.NetworkPing,
                                tint = tokens.primary
                            )
                        }
                    }

                    // Active real error box (Cloud / LAN / Ping)
                    if (activeError != null) {
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.md),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("diag_active_error_box")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = activeError,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Direct sign-in button when cloud is signed out
                    if (!isSignedIn && onSignInClick != null) {
                        OutlinedButton(
                            onClick = onSignInClick,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("diag_sign_in_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFa) "ورود با گوگل برای همگام‌سازی ابری" else "Sign in with Google for Cloud Sync",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Self-check permission blockers (all 3 required permissions)
                    if (hasBlocker) {
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.md),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isFa) "هشدار: برای اعمال فوری قفل، این مجوزها باید فعال باشند:"
                                    else "Action needed for instant lock enforcement:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!accessibilityEnabled) {
                                        OutlinedButton(
                                            onClick = onFixAccessibility,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("diag_fix_accessibility")
                                        ) {
                                            Text(
                                                text = if (isFa) "فعال‌سازی دسترسی‌پذیری" else "Enable Accessibility",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (!overlayEnabled) {
                                        OutlinedButton(
                                            onClick = onFixOverlay,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("diag_fix_overlay")
                                        ) {
                                            Text(
                                                text = if (isFa) "مجوز نمایش روی برنامه" else "Enable Overlay",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (!usageAccessEnabled) {
                                        OutlinedButton(
                                            onClick = onFixUsageAccess,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("diag_fix_usage_access")
                                        ) {
                                            Text(
                                                text = if (isFa) "مجوز میزان استفاده" else "Enable Usage Access",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bidirectional self-enforce toggle when in PARENT mode
                    if (deviceMode == DeviceMode.PARENT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FocusRadius.md))
                                .background(tokens.tileSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isFa) "قفل دوطرفه روی همین گوشی" else "Enforce shared locks on this phone",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = if (isFa) "اگر خاموش باشد، این گوشی فقط نقش کنترل‌کننده دارد."
                                    else "When off, this Parent phone stays controller-only.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                            Switch(
                                checked = enforceSharedLocksOnSelf,
                                onCheckedChange = onToggleEnforceSelf,
                                modifier = Modifier.testTag("diag_toggle_self_enforce")
                            )
                        }
                    }

                    // Action buttons: Ping Test + Force Push All
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPingTest,
                            enabled = !isPinging,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diag_ping_button")
                        ) {
                            if (isPinging) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.NetworkPing, contentDescription = null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFa) "تست پینگ" else "Ping Test",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = onForcePushAll,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diag_force_push_button")
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFa) "ارسال فوری همه" else "Force Push All",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    // Recent Live Delivery ACKs or helpful empty state
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isFa) "تأییدیه زنده قفل روی دستگاه‌ها" else "Live per-device lock ACKs",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        if (policyAcks.isEmpty()) {
                            Text(
                                text = if (isFa) "هنوز تأییدیه‌ای از دستگاه دیگر دریافت نشده است. پس از اتصال و زدن «ارسال فوری همه» وضعیت هر قانون اینجا نمایش داده می‌شود."
                                else "No device acknowledgements yet. Connect a peer and tap Force Push All to verify live delivery.",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        } else {
                            policyAcks.take(6).forEach { ack ->
                                AckRow(ack = ack, isFa = isFa)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
    }
}

@Composable
private fun AckRow(ack: PolicyAckRecord, isFa: Boolean) {
    val tokens = LocalGlassTokens.current
    val (stateLabel, stateColor) = when (ack.state) {
        PolicyAckState.ENFORCED -> (if (isFa) "قفل‌شده" else "Enforced") to tokens.online
        PolicyAckState.DELIVERED -> (if (isFa) "دریافت‌شده" else "Delivered") to tokens.primary
        PolicyAckState.SENT -> (if (isFa) "ارسال‌شده" else "Sent") to MaterialTheme.colorScheme.tertiary
        PolicyAckState.SKIPPED_TARGET -> (if (isFa) "غیرهدف" else "Skipped") to tokens.textSecondary
        else -> (if (isFa) "ناموفق" else "Failed") to MaterialTheme.colorScheme.error
    }
    val timeText = remember(ack.updatedAtEpochMs) {
        if (ack.updatedAtEpochMs <= 0L) "" else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ack.updatedAtEpochMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FocusRadius.sm))
            .background(tokens.tileSurface)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (ack.state == PolicyAckState.ENFORCED) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = stateColor,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${ack.packageId.substringAfterLast('.')} • ${ack.deviceName.ifBlank { ack.deviceId.take(8) }}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (ack.reason.isNotBlank()) {
                Text(
                    text = ack.reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (ack.transport.isNotBlank()) "$stateLabel (${ack.transport})" else stateLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = stateColor
            )
            if (timeText.isNotBlank()) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }
    }
}
