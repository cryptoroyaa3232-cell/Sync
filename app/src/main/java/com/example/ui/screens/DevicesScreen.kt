package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceGroup
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.HouseholdRecord
import com.example.data.model.PairingTokenRecord
import com.example.data.model.PresenceState
import com.example.data.model.RemoteCommand
import com.example.data.model.SharedQuota
import com.example.data.model.SyncedDeviceApp
import com.example.data.model.TamperEvent
import com.example.data.remote.FocusSyncRepository
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusGroupCard
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusRowDivider
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.livePulse
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay

@Composable
fun DevicesScreen(
    devices: List<DeviceRecord>,
    groups: List<DeviceGroup>,
    commands: List<RemoteCommand>,
    tamperEvents: List<TamperEvent>,
    currentDeviceId: String,
    household: HouseholdRecord? = null,
    currentDeviceRole: String = DeviceRole.MANAGER.name,
    sharedQuotas: List<SharedQuota> = emptyList(),
    activePairingToken: PairingTokenRecord? = null,
    isPairingBusy: Boolean = false,
    pairingError: String? = null,
    selectedDeviceApps: List<SyncedDeviceApp> = emptyList(),
    onGenerateInvite: (DeviceRole) -> Unit = {},
    onClearInvite: () -> Unit = {},
    onJoinHousehold: (rawInput: String, deviceName: String, onSuccess: () -> Unit) -> Unit = { _, _, _ -> },
    onClearPairingError: () -> Unit = {},
    onInspectDeviceApps: (String) -> Unit = {},
    onRenameDevice: (deviceId: String, newName: String) -> Unit,
    onCreateGroup: (name: String) -> Unit,
    onSendCommand: (deviceId: String, type: CommandType, payload: String) -> Unit,
    onRemoveDevice: (deviceId: String) -> Unit,
    isOnline: Boolean = true,
    pendingQueueCount: Int = 0,
    lastSyncEpochMs: Long = 0L,
    onSyncNow: (() -> Unit)? = null,
    onConfigureThisDevice: ((name: String, role: DeviceRole) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val isManager = CrossDeviceEngine.isManagerRole(currentDeviceRole)

    var selectedGroupId by remember { mutableStateOf("") }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DeviceRecord?>(null) }
    var removeTarget by remember { mutableStateOf<DeviceRecord?>(null) }
    var appPickerTarget by remember { mutableStateOf<DeviceRecord?>(null) }
    val dispatchHaptic = com.example.ui.haptics.rememberHapticDispatcher()
    var showThisDeviceConfig by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Refresh live online/offline presence clock every 30s ONLY while screen is STARTED
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            nowMs = System.currentTimeMillis()
            while (true) {
                delay(30_000L)
                nowMs = System.currentTimeMillis()
            }
        }
    }

    val filteredDevices = remember(devices, selectedGroupId) {
        if (selectedGroupId.isBlank()) devices else devices.filter { it.groupId == selectedGroupId }
    }
    val deviceNameById = remember(devices) {
        devices.associate { it.id to it.deviceName }
    }
    val todayKey = remember { FocusSyncRepository.todayDateKey() }
    val multiDeviceQuotas = remember(sharedQuotas, todayKey) {
        sharedQuotas
            .filter { (it.dateKey == todayKey || it.dateKey.isBlank()) && it.consumedMinutes > 0L }
            .sortedByDescending { it.consumedMinutes }
            .take(4)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (onBack != null) {
            FocusSecondaryTopBar(
                title = strings.devicesTitle,
                onBack = onBack,
                actions = {
                    if (isManager) {
                        IconButton(onClick = { showGroupDialog = true }, modifier = Modifier.testTag("add_group_button")) {
                            Icon(Icons.Rounded.Groups, contentDescription = strings.addGroup, tint = tokens.textPrimary)
                        }
                        IconButton(onClick = { showInviteDialog = true }, modifier = Modifier.testTag("invite_device_button")) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = if (isFa) "دعوت دستگاه" else "Invite", tint = tokens.primary)
                        }
                    }
                }
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(
                horizontal = FocusSpacing.screenHorizontal,
                vertical = FocusSpacing.screenVertical
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Household summary & real pairing actions
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = household?.name?.ifBlank { null }
                                    ?: if (isFa) "فضای دستگاه‌های من" else "My Device Group",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val activeCount = devices.count { !it.revoked && it.status != "REVOKED" }
                            val onlineCount = devices.count { CrossDeviceEngine.computePresence(it, nowMs) == PresenceState.ONLINE }
                            Text(
                                text = if (isFa) "$activeCount دستگاه متصل • $onlineCount آنلاین زنده"
                                else "$activeCount linked • $onlineCount online now",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        FocusStatusBadge(
                            text = if (isManager) (if (isFa) "مدیر" else "Manager") else (if (isFa) "عضو" else "Member"),
                            color = if (isManager) tokens.primary else tokens.accent
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isManager) {
                            Button(
                                onClick = { showInviteDialog = true },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                                modifier = Modifier.weight(1f).testTag("invite_qr_cta")
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isFa) "دعوت با QR" else "Invite QR", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        OutlinedButton(
                            onClick = { showJoinDialog = true },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier.weight(1f).testTag("join_group_cta")
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isFa) "پیوستن با کد" else "Join Code", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Pinned This Device & Live Sync Diagnostics card
            item {
                val thisDev = devices.firstOrNull { it.id == currentDeviceId }
                val activeRoleEnum = DeviceRole.fromRaw(currentDeviceRole)
                val roleTitle = when (activeRoleEnum) {
                    DeviceRole.PRIMARY -> if (isFa) "هم‌تراز (کنترل دوطرفه)" else "Equal Peer"
                    DeviceRole.MANAGER -> if (isFa) "مدیر (والد / اصلی)" else "Manager"
                    DeviceRole.MEMBER -> if (isFa) "تحت کنترل (عضو)" else "Managed"
                }
                val lastSyncLabel = if (lastSyncEpochMs > 0L) {
                    CrossDeviceEngine.formatRelativeLastSeen(lastSyncEpochMs, nowMs, isFa)
                } else {
                    if (isFa) "آماده" else "Ready"
                }
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.xl
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .livePulse(enabled = isOnline)
                                    .clip(CircleShape)
                                    .background(if (isOnline) tokens.online else tokens.warning)
                            )
                            Column {
                                Text(
                                    text = thisDev?.deviceName ?: (if (isFa) "همین گوشی" else "This Phone"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "$roleTitle • $lastSyncLabel" +
                                        if (pendingQueueCount > 0) {
                                            if (isFa) " • $pendingQueueCount در صف آفلاین" else " • $pendingQueueCount queued"
                                        } else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (onSyncNow != null) {
                                TextButton(
                                    onClick = onSyncNow,
                                    modifier = Modifier.testTag("sync_now_diagnostics_btn")
                                ) {
                                    Text(
                                        text = if (isFa) "همگام‌سازی" else "Sync",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.primary
                                    )
                                }
                            }
                            if (onConfigureThisDevice != null) {
                                OutlinedButton(
                                    onClick = { showThisDeviceConfig = true },
                                    shape = RoundedCornerShape(FocusRadius.pill),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(36.dp).testTag("configure_this_device_btn")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (isFa) "تنظیم" else "Setup",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Group filter pill row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedGroupId.isBlank(),
                        onClick = { selectedGroupId = "" },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            selectedContainerColor = tokens.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        label = { Text(strings.allGroups) }
                    )
                    groups.forEach { group ->
                        FilterChip(
                            selected = selectedGroupId == group.id,
                            onClick = { selectedGroupId = group.id },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            border = null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                selectedContainerColor = tokens.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            label = { Text(group.name) }
                        )
                    }
                }
            }

            // Real devices list with live Heartbeat presence & battery telemetry
            if (filteredDevices.isEmpty()) {
                item {
                    FocusEmptyState(
                        icon = Icons.Rounded.Devices,
                        title = if (isFa) "هنوز دستگاهی متصل نشده" else "No linked devices yet",
                        actionLabel = if (isFa) "دعوت دستگاه با QR" else "Invite via QR",
                        onAction = { showInviteDialog = true }
                    )
                }
            } else {
                items(
                    items = filteredDevices,
                    key = { it.id },
                    contentType = { "device_card" }
                ) { dev ->
                    val presence = CrossDeviceEngine.computePresence(dev, nowMs)
                    val lastSeenMs = dev.lastSeenAt?.toDate()?.time ?: dev.lastSyncEpochMs
                    val lastSeenText = CrossDeviceEngine.formatRelativeLastSeen(lastSeenMs, nowMs, isFa)
                    val presenceColor = when (presence) {
                        PresenceState.ONLINE -> tokens.online
                        PresenceState.RECENT -> tokens.warning
                        PresenceState.REVOKED -> tokens.danger
                        PresenceState.OFFLINE -> tokens.textSecondary
                    }
                    val presenceLabel = when {
                        dev.locked -> strings.locked
                        presence == PresenceState.ONLINE -> if (isFa) "آنلاین زنده" else "Live"
                        presence == PresenceState.RECENT -> if (isFa) "اخیراً فعال" else "Recent"
                        presence == PresenceState.REVOKED -> if (isFa) "لغوشده" else "Revoked"
                        else -> strings.offline
                    }
                    val canControl = CrossDeviceEngine.canControlTarget(currentDeviceRole, currentDeviceId, dev)
                    val isThisDevice = dev.id == currentDeviceId
                    val isDevManager = CrossDeviceEngine.isManagerRole(dev.role)
                    val groupName = groups.firstOrNull { it.id == dev.groupId }?.name

                    FocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = FocusRadius.xl,
                        accentBorderColor = if (dev.locked) tokens.danger.copy(alpha = 0.45f) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                FocusIconBadge(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    tint = if (dev.locked) tokens.danger else if (presence == PresenceState.ONLINE) tokens.primary else tokens.textSecondary,
                                    size = 44.dp,
                                    iconSize = 22.dp,
                                    cornerRadius = 14.dp
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = dev.deviceName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        if (isThisDevice) {
                                            FocusStatusBadge(
                                                text = if (isFa) "این گوشی" else "This",
                                                color = tokens.accent
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${dev.model} • $lastSeenText" +
                                            (if (!groupName.isNullOrBlank()) " • $groupName" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                            FocusStatusBadge(
                                text = presenceLabel,
                                color = if (dev.locked) tokens.danger else presenceColor,
                                dotColor = if (dev.locked) tokens.danger else presenceColor
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Telemetry row: today usage + battery + role + policy version
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatDuration(dev.todayUsageMinutes, strings),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary
                                )
                                if (dev.batteryPct in 0..100) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (dev.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                            contentDescription = "Battery",
                                            tint = if (dev.batteryPct <= 20 && !dev.isCharging) tokens.danger else tokens.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "${dev.batteryPct}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.textSecondary
                                        )
                                    }
                                }
                            }
                            FocusStatusBadge(
                                text = "${if (isDevManager) (if (isFa) "مدیر" else "Mgr") else (if (isFa) "عضو" else "Mem")} • v${dev.policyVersion}",
                                color = if (isDevManager) tokens.primary else tokens.textSecondary
                            )
                        }

                        if (canControl && !dev.revoked) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val canToggleUnlock = !dev.locked ||
                                    CrossDeviceEngine.canOverrideManagerLock(currentDeviceRole, dev.lockSourceRole)
                                if (canToggleUnlock) {
                                    FocusStatusBadge(
                                        text = if (dev.locked) strings.unlockDevice else strings.lockDevice,
                                        color = if (dev.locked) tokens.online else tokens.danger,
                                        icon = if (dev.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                        onClick = {
                                            dispatchHaptic(com.example.ui.haptics.HapticEvent.MEDIUM_IMPACT, null)
                                            onSendCommand(
                                                dev.id,
                                                if (dev.locked) CommandType.UNLOCK_DEVICE else CommandType.LOCK_DEVICE,
                                                dev.deviceName
                                            )
                                        }
                                    )
                                }
                                FocusStatusBadge(
                                    text = if (isFa) "بلاک برنامه" else "Block App",
                                    color = tokens.warning,
                                    icon = Icons.Rounded.Block,
                                    onClick = {
                                        dispatchHaptic(com.example.ui.haptics.HapticEvent.SELECTION, null)
                                        onInspectDeviceApps(dev.id)
                                        appPickerTarget = dev
                                    }
                                )
                                FocusStatusBadge(
                                    text = if (isFa) "تمرکز ۲۵د" else "Focus 25m",
                                    color = tokens.primary,
                                    icon = Icons.Rounded.CenterFocusStrong,
                                    onClick = {
                                        dispatchHaptic(com.example.ui.haptics.HapticEvent.START, null)
                                        onSendCommand(dev.id, CommandType.START_FOCUS, "25")
                                    }
                                )
                                IconButton(onClick = {
                                    dispatchHaptic(com.example.ui.haptics.HapticEvent.LIGHT_TAP, null)
                                    renameTarget = dev
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = strings.renameDevice, tint = tokens.textSecondary)
                                }
                                if (isManager && !isThisDevice) {
                                    IconButton(onClick = {
                                        dispatchHaptic(com.example.ui.haptics.HapticEvent.WARNING, null)
                                        removeTarget = dev
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = strings.removeDevice, tint = tokens.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Shared quota cross-device breakdown
            if (multiDeviceQuotas.isNotEmpty()) {
                item {
                    FocusSectionHeader(
                        title = if (isFa) "سهمیه مصرف مشترک امروز" else "Shared Quota Breakdown",
                        icon = Icons.Rounded.DataUsage
                    )
                }
                item {
                    FocusGroupCard {
                        multiDeviceQuotas.forEachIndexed { idx, q ->
                            val breakdown = q.deviceUsageMap.entries
                                .filter { it.value > 0L }
                                .joinToString(" • ") { (dId, mins) ->
                                    val label = deviceNameById[dId] ?: dId.take(6)
                                    "$label: ${formatDuration(mins, strings)}"
                                }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = q.packageId.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    if (breakdown.isNotBlank()) {
                                        Text(
                                            text = breakdown,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                }
                                FocusStatusBadge(
                                    text = formatDuration(q.consumedMinutes, strings),
                                    color = tokens.primary
                                )
                            }
                            if (idx < multiDeviceQuotas.lastIndex) FocusRowDivider()
                        }
                    }
                }
            }

            // Real command log — ZERO fake manual tap-to-complete!
            item {
                FocusSectionHeader(title = strings.commandLogTitle, icon = Icons.Rounded.History)
            }
            if (commands.isEmpty()) {
                item {
                    FocusCard(modifier = Modifier.fillMaxWidth()) {
                        Text(strings.noCommandsYet, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                    }
                }
            } else {
                item {
                    val recent = commands.take(8)
                    FocusGroupCard {
                        recent.forEachIndexed { idx, cmd ->
                            val statusColor = when (cmd.status) {
                                CommandStatus.EXECUTED.name -> tokens.online
                                CommandStatus.FAILED.name, CommandStatus.EXPIRED.name -> tokens.danger
                                CommandStatus.DELIVERED.name -> tokens.accent
                                else -> tokens.warning
                            }
                            val statusText = when (cmd.status) {
                                CommandStatus.PENDING.name -> if (isFa) "در انتظار" else "Pending"
                                CommandStatus.DELIVERED.name -> if (isFa) "تحویل شد" else "Delivered"
                                CommandStatus.EXECUTED.name -> if (isFa) "اجرا شد" else "Executed"
                                CommandStatus.FAILED.name -> if (isFa) "ناموفق" else "Failed"
                                CommandStatus.EXPIRED.name -> if (isFa) "منقضی" else "Expired"
                                else -> cmd.status
                            }
                            val targetName = deviceNameById[cmd.targetDeviceId] ?: cmd.targetDeviceId.take(8)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${cmd.commandType} → $targetName",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.textPrimary
                                    )
                                    val sub = buildString {
                                        if (cmd.payload.isNotBlank()) append(cmd.payload)
                                        if (cmd.failureReason.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(cmd.failureReason)
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (cmd.status == CommandStatus.FAILED.name) tokens.danger else tokens.textSecondary
                                        )
                                    }
                                }
                                FocusStatusBadge(text = statusText, color = statusColor)
                            }
                            if (idx < recent.lastIndex) FocusRowDivider()
                        }
                    }
                }
            }

            // Tamper audit log
            item {
                FocusSectionHeader(title = strings.tamperLogTitle, icon = Icons.Rounded.Security)
            }
            if (tamperEvents.isEmpty()) {
                item {
                    FocusCard(modifier = Modifier.fillMaxWidth()) {
                        Text(strings.noTamperEvents, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                    }
                }
            } else {
                item {
                    val recentEvents = tamperEvents.take(5)
                    FocusGroupCard {
                        recentEvents.forEachIndexed { idx, ev ->
                            val devLabel = deviceNameById[ev.deviceId] ?: ev.deviceId.take(8)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (ev.severity) {
                                                "CRITICAL" -> tokens.danger
                                                "WARNING" -> tokens.warning
                                                else -> tokens.accent
                                            }
                                        )
                                )
                                Column {
                                    Text(
                                        text = "${ev.eventType} • $devLabel",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = ev.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                            if (idx < recentEvents.lastIndex) FocusRowDivider()
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (showInviteDialog) {
        InviteDeviceDialog(
            token = activePairingToken,
            isBusy = isPairingBusy,
            errorText = pairingError,
            isFa = isFa,
            onGenerateInvite = onGenerateInvite,
            onDismiss = {
                onClearInvite()
                showInviteDialog = false
            }
        )
    }

    if (showJoinDialog) {
        JoinHouseholdDialog(
            isBusy = isPairingBusy,
            errorText = pairingError,
            isFa = isFa,
            onClearError = onClearPairingError,
            onJoin = { raw, name ->
                onJoinHousehold(raw, name) {
                    showJoinDialog = false
                }
            },
            onDismiss = {
                onClearPairingError()
                showJoinDialog = false
            }
        )
    }

    if (showGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.addGroup) },
            text = {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text(strings.addGroup) },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.pill),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (groupName.isNotBlank()) onCreateGroup(groupName)
                        showGroupDialog = false
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.deviceName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.renameDevice) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.pill),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            dispatchHaptic(com.example.ui.haptics.HapticEvent.SUCCESS, null)
                            onRenameDevice(target.id, newName)
                            renameTarget = null
                        } else {
                            dispatchHaptic(com.example.ui.haptics.HapticEvent.ERROR, null)
                        }
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (isFa) "لغو دسترسی دستگاه" else "Remove & Revoke Device") },
            text = {
                Text(
                    if (isFa) "آیا مطمئن هستید که می‌خواهید دسترسی «${target.deviceName}» را لغو و آن را از حساب جدا کنید؟"
                    else "Are you sure you want to revoke \"${target.deviceName}\" and remove it from this household?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dispatchHaptic(com.example.ui.haptics.HapticEvent.HEAVY_IMPACT, null)
                        onRemoveDevice(target.id)
                        removeTarget = null
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(if (isFa) "تأیید و لغو" else "Revoke") }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    appPickerTarget?.let { target ->
        RemoteAppPickerSheet(
            targetDevice = target,
            apps = selectedDeviceApps,
            isFa = isFa,
            onToggleBlock = { app, block ->
                onSendCommand(
                    target.id,
                    if (block) CommandType.BLOCK_APP else CommandType.UNBLOCK_APP,
                    app.packageId
                )
            },
            onDismiss = { appPickerTarget = null }
        )
    }

    if (showThisDeviceConfig && onConfigureThisDevice != null) {
        val thisDev = devices.firstOrNull { it.id == currentDeviceId }
        var nameInput by remember { mutableStateOf(thisDev?.deviceName ?: android.os.Build.MODEL.orEmpty()) }
        var selectedRole by remember { mutableStateOf(DeviceRole.fromRaw(currentDeviceRole)) }
        AlertDialog(
            onDismissRequest = { showThisDeviceConfig = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (isFa) "تنظیم نام و نقش این گوشی" else "Configure This Phone",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(if (isFa) "نام این گوشی (مثلاً گوشی دوم)" else "Phone Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(FocusRadius.pill),
                        modifier = Modifier.fillMaxWidth().testTag("this_device_name_input")
                    )
                    Text(
                        text = if (isFa) "نقش این گوشی در حساب جیمیل:" else "Role under this Google account:",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                    listOf(
                        DeviceRole.PRIMARY to (if (isFa) "هم‌تراز (دسترسی دوطرفه)" else "Equal Peer (Two-way)"),
                        DeviceRole.MANAGER to (if (isFa) "مدیر (کنترل سایر گوشی‌ها)" else "Manager (Controls others)"),
                        DeviceRole.MEMBER to (if (isFa) "تحت کنترل (اجرای قوانین)" else "Managed (Follows rules)")
                    ).forEach { (role, label) ->
                        val active = selectedRole == role
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.md),
                            color = if (active) tokens.primarySoft else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FocusRadius.md))
                                .testTag("device_role_${role.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = { selectedRole = role },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) tokens.primary else tokens.textPrimary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfigureThisDevice(nameInput.trim().ifBlank { android.os.Build.MODEL.orEmpty() }, selectedRole)
                        showThisDeviceConfig = false
                    },
                    shape = RoundedCornerShape(FocusRadius.pill),
                    modifier = Modifier.testTag("save_this_device_config_btn")
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showThisDeviceConfig = false }) { Text(strings.cancel) }
            }
        )
    }
}
