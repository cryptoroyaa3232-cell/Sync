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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.DeviceGroup
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.RemoteCommand
import com.example.data.model.TamperEvent
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusGroupCard
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusRowDivider
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@Composable
fun DevicesScreen(
    devices: List<DeviceRecord>,
    groups: List<DeviceGroup>,
    commands: List<RemoteCommand>,
    tamperEvents: List<TamperEvent>,
    currentDeviceId: String,
    onPairDevice: (name: String, model: String, groupId: String, role: DeviceRole) -> Unit,
    onRenameDevice: (deviceId: String, newName: String) -> Unit,
    onCreateGroup: (name: String) -> Unit,
    onSendCommand: (deviceId: String, type: CommandType, payload: String) -> Unit,
    onAckCommand: (commandId: String, status: CommandStatus) -> Unit,
    onRemoveDevice: (deviceId: String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current

    var selectedGroupId by remember { mutableStateOf("") }
    var showPairDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DeviceRecord?>(null) }
    var blockTarget by remember { mutableStateOf<DeviceRecord?>(null) }

    val filteredDevices = remember(devices, selectedGroupId) {
        if (selectedGroupId.isBlank()) devices else devices.filter { it.groupId == selectedGroupId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
    ) {
        if (onBack != null) {
            FocusSecondaryTopBar(
                title = strings.devicesTitle,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showGroupDialog = true }, modifier = Modifier.testTag("add_group_button")) {
                        Icon(Icons.Rounded.Groups, contentDescription = strings.addGroup, tint = tokens.textPrimary)
                    }
                    IconButton(onClick = { showPairDialog = true }, modifier = Modifier.testTag("pair_device_button")) {
                        Icon(Icons.Rounded.Add, contentDescription = strings.pairDevice, tint = tokens.primary)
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
            if (onBack == null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.devicesTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showGroupDialog = true },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addGroup, style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = { showPairDialog = true },
                                shape = RoundedCornerShape(FocusRadius.pill),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.pairDevice, style = MaterialTheme.typography.labelLarge)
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

            if (filteredDevices.isEmpty()) {
                item {
                    FocusEmptyState(
                        icon = Icons.Rounded.Devices,
                        title = strings.devicesTitle,
                        actionLabel = strings.pairDevice,
                        onAction = { showPairDialog = true }
                    )
                }
            } else {
                items(filteredDevices, key = { it.id }) { dev ->
                    val isOnline = dev.status == DeviceStatus.ONLINE.name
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
                                    tint = if (dev.locked) tokens.danger else tokens.primary,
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
                                        if (dev.id == currentDeviceId) {
                                            FocusStatusBadge(text = "★", color = tokens.accent)
                                        }
                                    }
                                    Text(
                                        text = "${dev.model} • ${strings.policyVersionLabel}${dev.policyVersion}" +
                                            (if (!groupName.isNullOrBlank()) " • $groupName" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                            FocusStatusBadge(
                                text = if (dev.locked) strings.locked else if (isOnline) strings.online else strings.offline,
                                color = if (dev.locked) tokens.danger else if (isOnline) tokens.online else tokens.textSecondary,
                                dotColor = if (dev.locked) tokens.danger else if (isOnline) tokens.online else tokens.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.usedToday}: ${formatDuration(dev.todayUsageMinutes, strings)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textPrimary
                            )
                            if (dev.pairingCode.isNotBlank()) {
                                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                                val ctx = androidx.compose.ui.platform.LocalContext.current
                                val isFaCode = com.example.ui.theme.LocalAppLanguage.current == com.example.data.model.AppLanguage.FA
                                FocusStatusBadge(
                                    text = "${strings.pairingCodeLabel}: ${dev.pairingCode}",
                                    color = tokens.accent,
                                    onClick = {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(dev.pairingCode))
                                        android.widget.Toast.makeText(
                                            ctx,
                                            if (isFaCode) "کد کپی شد" else "Code copied",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FocusStatusBadge(
                                text = if (dev.locked) strings.unlockDevice else strings.lockDevice,
                                color = if (dev.locked) tokens.online else tokens.danger,
                                icon = if (dev.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                onClick = {
                                    onSendCommand(
                                        dev.id,
                                        if (dev.locked) CommandType.UNLOCK_DEVICE else CommandType.LOCK_DEVICE,
                                        dev.deviceName
                                    )
                                }
                            )
                            FocusStatusBadge(
                                text = strings.blockAppRemotely,
                                color = tokens.warning,
                                icon = Icons.Rounded.Block,
                                onClick = { blockTarget = dev }
                            )
                            IconButton(onClick = { renameTarget = dev }) {
                                Icon(Icons.Rounded.Edit, contentDescription = strings.renameDevice, tint = tokens.textSecondary)
                            }
                            if (dev.id != currentDeviceId) {
                                IconButton(onClick = { onRemoveDevice(dev.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = strings.removeDevice, tint = tokens.danger)
                                }
                            }
                        }
                    }
                }
            }

            // Command log grouped card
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
                    val recent = commands.take(6)
                    FocusGroupCard {
                        recent.forEachIndexed { idx, cmd ->
                            val statusColor = when (cmd.status) {
                                CommandStatus.EXECUTED.name -> tokens.online
                                CommandStatus.FAILED.name, CommandStatus.EXPIRED.name -> tokens.danger
                                CommandStatus.DELIVERED.name -> tokens.accent
                                else -> tokens.warning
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
                                        text = "${cmd.commandType} • ${cmd.payload}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "sig: ${cmd.signatureHash.take(12)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary
                                    )
                                }
                                FocusStatusBadge(
                                    text = cmd.status,
                                    color = statusColor,
                                    onClick = {
                                        if (cmd.status == CommandStatus.PENDING.name) {
                                            onAckCommand(cmd.id, CommandStatus.EXECUTED)
                                        }
                                    }
                                )
                            }
                            if (idx < recent.lastIndex) FocusRowDivider()
                        }
                    }
                }
            }

            // Tamper audit log grouped card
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
                                    Text(ev.eventType, style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                                    Text(ev.detail, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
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

    if (showPairDialog) {
        var name by remember { mutableStateOf("") }
        var model by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(DeviceRole.MEMBER) }
        AlertDialog(
            onDismissRequest = { showPairDialog = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.pairDevice) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.deviceNameLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(FocusRadius.md),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text(strings.deviceModelLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(FocusRadius.md),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DeviceRole.entries.forEach { r ->
                            FocusStatusBadge(
                                text = r.name,
                                color = if (role == r) tokens.primary else tokens.textSecondary,
                                onClick = { role = r }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPairDevice(name.ifBlank { "My Phone" }, model, selectedGroupId, role)
                        showPairDialog = false
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showPairDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.addGroup) },
            text = {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text(strings.addGroup) },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.md),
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
            containerColor = tokens.glassSurface,
            title = { Text(strings.renameDevice) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) onRenameDevice(target.id, newName)
                        renameTarget = null
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    blockTarget?.let { target ->
        var pkg by remember { mutableStateOf("com.google.android.youtube") }
        AlertDialog(
            onDismissRequest = { blockTarget = null },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(strings.blockAppRemotely) },
            text = {
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { Text("Package ID") },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendCommand(target.id, CommandType.BLOCK_APP, pkg)
                        blockTarget = null
                    },
                    shape = RoundedCornerShape(FocusRadius.pill)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { blockTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}
