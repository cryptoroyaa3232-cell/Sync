package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalFamilyConfig
import com.example.data.model.AppLanguage
import com.example.data.model.CommandType
import com.example.data.model.DeviceMode
import com.example.data.model.DeviceRecord
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusEmptyState
import com.example.ui.components.FocusGroupCard
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusRowDivider
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.components.FocusSectionHeader
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.QrCameraScanner
import com.example.ui.components.QrCodeCard
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

@Composable
fun FamilySpaceScreen(
    config: LocalFamilyConfig,
    lanServerRunning: Boolean,
    lanServerAddress: String?,
    lanQrPayload: String?,
    isLanBusy: Boolean,
    lanError: String?,
    onGenerateInvite: () -> Unit,
    onPairChild: (rawQrOrHost: String, code: String, deviceName: String, onSuccess: () -> Unit) -> Unit,
    onClearError: () -> Unit,
    onSendCommand: (deviceId: String, type: CommandType, payload: String) -> Unit,
    onRemoveChild: (deviceId: String) -> Unit,
    onSyncChildNow: () -> Unit,
    onRequestRoleSwitch: () -> Unit,
    onClearTamperLog: () -> Unit,
    discoveredPeers: List<com.example.network.LanDiscoveredPeer> = emptyList(),
    lanRttMs: Long? = null,
    sharedLanUsageCount: Int = 0,
    onToggleServer: (Boolean) -> Unit = {},
    onScanPeers: () -> Unit = {},
    onPingNow: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val isParent = config.deviceMode == DeviceMode.PARENT
    val isChild = config.deviceMode == DeviceMode.CHILD
    val isPersonal = config.deviceMode == DeviceMode.PERSONAL
    val canHostLan = isParent || isPersonal
    val canJoinLan = isChild || isPersonal

    var showQrInvite by remember { mutableStateOf(false) }
    var showChildJoin by remember { mutableStateOf(false) }
    var preselectedPeerHost by remember { mutableStateOf("") }
    var inspectedChild by remember { mutableStateOf<DeviceRecord?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        if (onBack != null) {
            FocusSecondaryTopBar(
                title = if (isPersonal) {
                    if (isFa) "اتصال مستقیم دو گوشی (وای‌فای)" else "Direct Wi-Fi Sync"
                } else {
                    if (isFa) "فضای خانواده (وای‌فای محلی)" else "Family Space (Local Wi-Fi)"
                },
                onBack = onBack,
                actions = {
                    if (config.isPairedLanPeer) {
                        IconButton(onClick = onSyncChildNow, modifier = Modifier.testTag("child_sync_now_btn")) {
                            Icon(Icons.Rounded.Refresh, contentDescription = strings.syncNow, tint = tokens.primary)
                        }
                    }
                    if (canHostLan) {
                        IconButton(
                            onClick = {
                                onGenerateInvite()
                                showQrInvite = true
                            },
                            modifier = Modifier.testTag("family_invite_qr_btn")
                        ) {
                            Icon(
                                Icons.Rounded.QrCode2,
                                contentDescription = if (isPersonal) {
                                    if (isFa) "دعوت گوشی دوم" else "Invite peer phone"
                                } else {
                                    if (isFa) "دعوت کودک" else "Invite Child"
                                },
                                tint = tokens.primary
                            )
                        }
                    }
                }
            )
        } else if (canHostLan || config.isPairedLanPeer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.isPairedLanPeer) {
                    IconButton(onClick = onSyncChildNow, modifier = Modifier.testTag("child_sync_now_btn")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = strings.syncNow, tint = tokens.primary)
                    }
                }
                if (canHostLan) {
                    IconButton(
                        onClick = {
                            onGenerateInvite()
                            showQrInvite = true
                        },
                        modifier = Modifier.testTag("family_invite_qr_btn")
                    ) {
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = if (isPersonal) {
                                if (isFa) "دعوت گوشی دوم" else "Invite peer phone"
                            } else {
                                if (isFa) "دعوت کودک" else "Invite Child"
                            },
                            tint = tokens.primary
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top family status card (always clickable to switch role / open pairing)
            item {
                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero,
                    accentBorderColor = if (isParent) tokens.primary.copy(alpha = 0.35f) else tokens.glassBorder,
                    onClick = onRequestRoleSwitch
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FocusIconBadge(
                            icon = when {
                                isParent -> Icons.Rounded.AdminPanelSettings
                                isPersonal -> Icons.Rounded.Devices
                                else -> Icons.Rounded.ChildCare
                            },
                            tint = if (isParent || isPersonal) tokens.primary else tokens.warning,
                            size = 48.dp,
                            iconSize = 24.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = config.familyName.ifBlank {
                                    if (isPersonal) {
                                        if (isFa) "گوشی‌های شخصی من" else "My Personal Phones"
                                    } else {
                                        if (isFa) "خانواده من" else "My Family"
                                    }
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = when (config.deviceMode) {
                                    DeviceMode.PARENT -> if (isFa) "نقش: گوشی والد (خودش محدود نمی‌شود)" else "Role: Parent (never self-blocks)"
                                    DeviceMode.CHILD -> if (isFa) "نقش: گوشی کودک (تحت محافظت رمز والد)" else "Role: Child (PIN protected)"
                                    DeviceMode.PERSONAL -> if (isFa) "نقش: شخصی (اتصال مستقیم همتا‌به‌همتا)" else "Role: Personal (direct peer sync)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        FocusStatusBadge(
                            text = if (isFa) "تغییر نقش" else "Role",
                            color = tokens.primary
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = tokens.divider)
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (lanServerRunning || config.isPairedLanPeer) tokens.online else tokens.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                isPersonal && lanServerRunning && config.isPairedLanPeer -> if (isFa) {
                                    "دو‌طرفه فعال • متصل به ${config.lanParentHost}:${config.lanParentPort}"
                                } else {
                                    "Direct sync active • ${config.lanParentHost}:${config.lanParentPort}"
                                }
                                canHostLan && lanServerRunning -> if (isFa) {
                                    "سرور امن فعال: ${lanServerAddress.orEmpty()}"
                                } else {
                                    "Encrypted LAN Hub: ${lanServerAddress.orEmpty()}"
                                }
                                config.isPairedLanPeer -> if (isFa) {
                                    if (isPersonal) "متصل به گوشی دوم: ${config.lanParentHost}:${config.lanParentPort}"
                                    else "متصل به والد: ${config.lanParentHost}:${config.lanParentPort}"
                                } else {
                                    if (isPersonal) "Paired with peer: ${config.lanParentHost}:${config.lanParentPort}"
                                    else "Paired to parent: ${config.lanParentHost}:${config.lanParentPort}"
                                }
                                else -> if (isFa) "بدون حساب کاربری — اتصال مستقیم از طریق وای‌فای/هات‌اسپات"
                                else "Account-free local Wi-Fi / hotspot sync"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (lanServerRunning || config.isPairedLanPeer) tokens.online else tokens.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        FocusStatusBadge(
                            text = "AES-256",
                            color = tokens.primary
                        )
                    }

                    if (lanRttMs != null || config.lastLanSyncEpochMs > 0L || sharedLanUsageCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (lanRttMs != null) {
                                Text(
                                    text = if (isFa) "پینگ: ${lanRttMs}ms" else "RTT: ${lanRttMs}ms",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = tokens.textSecondary
                                )
                            }
                            if (sharedLanUsageCount > 0) {
                                Text(
                                    text = if (isFa) "سهمیه مشترک: $sharedLanUsageCount اپ" else "Shared quotas: $sharedLanUsageCount apps",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = tokens.textSecondary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Lightweight local Wi-Fi controls (server toggle / peer scan / ping)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canHostLan) {
                            OutlinedButton(
                                onClick = { onToggleServer(!lanServerRunning) },
                                shape = CircleShape,
                                modifier = Modifier.testTag("lan_toggle_server_btn")
                            ) {
                                Icon(
                                    if (lanServerRunning) Icons.Rounded.Wifi else Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (lanServerRunning) {
                                        if (isFa) "توقف سرور" else "Stop Hub"
                                    } else {
                                        if (isFa) "روشن کردن سرور" else "Start Hub"
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onScanPeers,
                            shape = CircleShape,
                            modifier = Modifier.testTag("lan_scan_peers_btn")
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isFa) "جستجوی وای‌فای (${discoveredPeers.size})"
                                else "Scan Wi-Fi (${discoveredPeers.size})",
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onPingNow,
                            shape = CircleShape,
                            modifier = Modifier.testTag("lan_ping_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFa) "تست پینگ" else "Ping", maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (canHostLan) {
                            Button(
                                onClick = {
                                    onGenerateInvite()
                                    showQrInvite = true
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                                modifier = Modifier.weight(1f).testTag("family_add_child_btn")
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isPersonal) {
                                        if (isFa) "کد / QR دعوت" else "Invite Peer"
                                    } else {
                                        if (isFa) "افزودن گوشی کودک" else "Add Child"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        if (canJoinLan) {
                            if (isPersonal) {
                                OutlinedButton(
                                    onClick = {
                                        onClearError()
                                        preselectedPeerHost = ""
                                        showChildJoin = true
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f).testTag("family_join_parent_btn")
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isFa) "اتصال به گوشی دوم" else "Join Peer", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        onClearError()
                                        preselectedPeerHost = ""
                                        showChildJoin = true
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                                    modifier = Modifier.weight(1f).testTag("family_join_parent_btn")
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isFa) "اتصال به گوشی والد" else "Connect to Parent", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (discoveredPeers.isNotEmpty() && canJoinLan) {
                item {
                    FocusSectionHeader(
                        title = if (isFa) "دستگاه‌های کشف‌شده روی وای‌فای (${discoveredPeers.size})" else "Nearby Wi-Fi Devices (${discoveredPeers.size})",
                        icon = Icons.Rounded.Wifi
                    )
                }
                items(discoveredPeers, key = { "${it.host}:${it.port}" }) { peer ->
                    FocusCard(
                        onClick = {
                            onClearError()
                            preselectedPeerHost = "${peer.host}:${peer.port}"
                            showChildJoin = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("lan_discovered_peer_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FocusIconBadge(icon = Icons.Rounded.PhoneAndroid, tint = tokens.primary, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.serviceName.ifBlank { "Focus Node" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "${peer.host}:${peer.port}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = tokens.textSecondary
                                )
                            }
                            FocusStatusBadge(
                                text = if (isFa) "اتصال" else "Pair",
                                color = tokens.primary
                            )
                        }
                    }
                }
            }

            // Paired devices section (Parent hub or Personal peer hub)
            if (canHostLan) {
                item {
                    FocusSectionHeader(
                        title = if (isPersonal) {
                            if (isFa) "گوشی‌های متصل (${config.managedDevices.size})" else "Connected Peer Phones (${config.managedDevices.size})"
                        } else {
                            if (isFa) "گوشی‌های کودک (${config.managedDevices.size})" else "Child Devices (${config.managedDevices.size})"
                        },
                        icon = Icons.Rounded.Devices
                    )
                }

                if (config.managedDevices.isEmpty() && !config.isPairedLanPeer) {
                    item {
                        FocusEmptyState(
                            icon = Icons.Rounded.AddCircleOutline,
                            title = if (isPersonal) {
                                if (isFa) "هنوز گوشی دومی متصل نشده است" else "No peer phone connected yet"
                            } else {
                                if (isFa) "هنوز گوشی کودکی متصل نشده است" else "No child phones paired yet"
                            },
                            subtitle = if (isPersonal) {
                                if (isFa) "روی یکی از دو گوشی «کد / QR دعوت» بزنید و روی گوشی دیگر «اتصال به گوشی دوم» را انتخاب کنید."
                                else "Tap Invite Peer on one phone and Join Peer on the other while on the same Wi-Fi or hotspot."
                            } else {
                                if (isFa) "روی دکمه افزودن بزنید و کد تصویری را با گوشی کودک اسکن کنید."
                                else "Tap Add Child and scan the QR code from the child's phone."
                            },
                            actionLabel = if (isFa) "نمایش کد تصویری اتصال" else "Show Pairing QR",
                            onAction = {
                                onGenerateInvite()
                                showQrInvite = true
                            }
                        )
                    }
                } else {
                    items(config.managedDevices, key = { it.id }) { child ->
                        ChildControlCard(
                            child = child,
                            isFa = isFa,
                            onInspect = { inspectedChild = child },
                            onLockToggle = {
                                onSendCommand(
                                    child.id,
                                    if (child.locked) CommandType.UNLOCK_DEVICE else CommandType.LOCK_DEVICE,
                                    ""
                                )
                            },
                            onGrantExtraTime = {
                                onSendCommand(child.id, CommandType.UNBLOCK_APP, "EXTRA_TIME:15")
                            },
                            onStartFocus = {
                                onSendCommand(child.id, CommandType.START_FOCUS, "25")
                            },
                            onRemove = { onRemoveChild(child.id) }
                        )
                    }
                }
            }

            // Anti-cheat & tamper log
            item {
                FocusSectionHeader(
                    title = if (isFa) "هشدارهای ضدتقلب و امنیت (${config.localTamperEvents.size})" else "Anti-Cheat Log (${config.localTamperEvents.size})",
                    icon = Icons.Rounded.Security,
                    trailing = if (config.localTamperEvents.isNotEmpty() && isParent) {
                        {
                            TextButton(onClick = onClearTamperLog) {
                                Text(if (isFa) "پاک کردن" else "Clear", color = tokens.danger)
                            }
                        }
                    } else null
                )
            }

            if (config.localTamperEvents.isEmpty()) {
                item {
                    FocusCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (isFa) "هیچ تلاش مشکوک برای دور زدن قوانین یا تغییر ساعت ثبت نشده است."
                            else "No tampering, clock rollback, or bypass attempts detected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            } else {
                item {
                    FocusGroupCard {
                        config.localTamperEvents.take(10).forEachIndexed { idx, ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (ev.severity == "CRITICAL") tokens.danger else tokens.warning)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ev.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                }
                            }
                            if (idx < config.localTamperEvents.take(10).lastIndex) FocusRowDivider()
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (showQrInvite) {
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        val context = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { showQrInvite = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = {
                Text(
                    if (isPersonal) {
                        if (isFa) "دعوت گوشی شخصی دوم روی وای‌فای" else "Pair Second Phone over Wi-Fi"
                    } else {
                        if (isFa) "دعوت گوشی کودک روی وای‌فای" else "Pair Child over Wi-Fi"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QrCodeCard(
                        payload = lanQrPayload.orEmpty(),
                        size = 200.dp,
                        isLoadingExternal = isLanBusy && lanQrPayload.isNullOrBlank(),
                        errorMessage = if (!isLanBusy && lanQrPayload.isNullOrBlank()) {
                            if (isFa) "وای‌فای یا هات‌اسپات متصل نیست" else "No Wi-Fi / hotspot IP"
                        } else null,
                        onRetry = onGenerateInvite
                    )
                    if (!lanError.isNullOrBlank()) {
                        Text(
                            text = lanError,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.danger,
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = if (isFa) {
                            if (isPersonal) {
                                "آدرس این گوشی: ${lanServerAddress?.takeIf { it.isNotBlank() } ?: "در انتظار وای‌فای"}\nکد ۶ رقمی: ${config.activePairCode.ifBlank { "—" }}"
                            } else {
                                "آدرس والد: ${lanServerAddress?.takeIf { it.isNotBlank() } ?: "در انتظار وای‌فای"}\nکد ۶ رقمی: ${config.activePairCode.ifBlank { "—" }}"
                            }
                        } else {
                            if (isPersonal) {
                                "This phone IP: ${lanServerAddress?.takeIf { it.isNotBlank() } ?: "Waiting for Wi-Fi"}\n6-digit code: ${config.activePairCode.ifBlank { "—" }}"
                            } else {
                                "Parent IP: ${lanServerAddress?.takeIf { it.isNotBlank() } ?: "Waiting for Wi-Fi"}\n6-digit code: ${config.activePairCode.ifBlank { "—" }}"
                            }
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = tokens.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val toCopy = lanQrPayload?.takeIf { it.isNotBlank() } ?: config.activePairCode
                                if (toCopy.isNotBlank()) {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(toCopy))
                                    android.widget.Toast.makeText(
                                        context,
                                        if (isFa) "کد/لینک اتصال کپی شد" else "Pairing code/link copied",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = config.activePairCode.isNotBlank() || !lanQrPayload.isNullOrBlank(),
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("lan_copy_qr_btn")
                        ) {
                            Text(if (isFa) "کپی لینک/کد" else "Copy", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onGenerateInvite,
                            enabled = !isLanBusy,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("lan_regenerate_qr_btn")
                        ) {
                            Text(if (isFa) "ساخت مجدد" else "Regenerate", maxLines = 1)
                        }
                    }
                    Text(
                        text = if (isFa) "هر دو گوشی باید به یک وای‌فای یا هات‌اسپات متصل باشند. این کد تا ۱۰ دقیقه معتبر است."
                        else "Keep both phones on the same Wi-Fi or Hotspot. Code expires in 10 minutes.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = tokens.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showQrInvite = false }, shape = CircleShape) {
                    Text(if (isFa) "بستن" else "Done")
                }
            }
        )
    }

    if (showChildJoin) {
        var useCamera by remember(preselectedPeerHost) { mutableStateOf(preselectedPeerHost.isBlank()) }
        var hostInput by remember(preselectedPeerHost) { mutableStateOf(preselectedPeerHost) }
        var codeInput by remember { mutableStateOf("") }
        var childName by remember { mutableStateOf(config.thisDeviceName) }

        AlertDialog(
            onDismissRequest = { showChildJoin = false },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = {
                Text(
                    if (isPersonal) {
                        if (isFa) "اتصال به گوشی شخصی دوم" else "Connect to Peer Phone"
                    } else {
                        if (isFa) "اتصال به گوشی والد" else "Connect to Parent"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { useCamera = true },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isFa) "اسکن تصویری" else "Scan QR") }
                        OutlinedButton(
                            onClick = { useCamera = false },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isFa) "ورود دستی" else "Manual") }
                    }
                    OutlinedTextField(
                        value = childName,
                        onValueChange = { childName = it },
                        label = {
                            Text(
                                if (isPersonal) {
                                    if (isFa) "نام این گوشی" else "This phone name"
                                } else {
                                    if (isFa) "نام گوشی کودک" else "Child phone name"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (useCamera) {
                        QrCameraScanner(
                            isFa = isFa,
                            onQrScanned = { raw ->
                                onPairChild(raw, "", childName) { showChildJoin = false }
                            }
                        )
                    } else {
                        if (discoveredPeers.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (isFa) "انتخاب سریع از دستگاه‌های کشف‌شده:" else "Quick pick nearby device:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    discoveredPeers.forEach { peer ->
                                        OutlinedButton(
                                            onClick = { hostInput = "${peer.host}:${peer.port}" },
                                            shape = CircleShape,
                                            modifier = Modifier.testTag("lan_quick_pick_peer_btn")
                                        ) {
                                            Text(
                                                text = "${peer.host}:${peer.port}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text(if (isFa) "آدرس IP و پورت (مثلاً 192.168.1.5:47831)" else "Parent IP:Port") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("lan_manual_host_input")
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) codeInput = it },
                            label = { Text(if (isFa) "کد ۶ رقمی" else "6-digit code") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("lan_manual_code_input")
                        )
                    }
                    if (!lanError.isNullOrBlank()) {
                        Text(lanError, style = MaterialTheme.typography.bodySmall, color = tokens.danger)
                    }
                    if (isLanBusy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(if (isFa) "در حال اتصال..." else "Connecting...")
                        }
                    }
                }
            },
            confirmButton = {
                if (!useCamera) {
                    Button(
                        enabled = !isLanBusy && hostInput.isNotBlank() && codeInput.length == 6,
                        onClick = {
                            onPairChild(hostInput, codeInput, childName) { showChildJoin = false }
                        },
                        shape = CircleShape
                    ) { Text(if (isFa) "اتصال" else "Pair") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showChildJoin = false }) { Text(if (isFa) "انصراف" else "Cancel") }
            }
        )
    }

    inspectedChild?.let { c ->
        AlertDialog(
            onDismissRequest = { inspectedChild = null },
            shape = RoundedCornerShape(FocusRadius.hero),
            containerColor = tokens.glassSurface,
            title = { Text(c.deviceName, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isFa) "مدل: ${c.model}" else "Model: ${c.model}", color = tokens.textSecondary)
                    Text(
                        if (isFa) "مصرف امروز: ${formatDuration(c.todayUsageMinutes, strings)}"
                        else "Usage today: ${formatDuration(c.todayUsageMinutes, strings)}",
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (c.batteryPct in 0..100) {
                        Text(if (isFa) "باتری: ${c.batteryPct}%" else "Battery: ${c.batteryPct}%", color = tokens.textSecondary)
                    }
                    if (c.lanAddress.isNotBlank()) {
                        Text(if (isFa) "نشانی شبکه: ${c.lanAddress}" else "LAN IP: ${c.lanAddress}", color = tokens.textSecondary)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { inspectedChild = null }, shape = CircleShape) {
                    Text(if (isFa) "بستن" else "Close")
                }
            }
        )
    }
}

@Composable
private fun ChildControlCard(
    child: DeviceRecord,
    isFa: Boolean,
    onInspect: () -> Unit,
    onLockToggle: () -> Unit,
    onGrantExtraTime: () -> Unit,
    onStartFocus: () -> Unit,
    onRemove: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isRecent = (System.currentTimeMillis() - child.lastSyncEpochMs) < 90_000L

    FocusCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = FocusRadius.xl,
        accentBorderColor = if (child.locked) tokens.danger.copy(alpha = 0.45f) else null,
        onClick = onInspect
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
                    tint = if (child.locked) tokens.danger else if (isRecent) tokens.online else tokens.textSecondary,
                    size = 44.dp
                )
                Column {
                    Text(child.deviceName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        text = "${formatDuration(child.todayUsageMinutes, strings)}" +
                            if (child.batteryPct in 0..100) " • ${child.batteryPct}%" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
            FocusStatusBadge(
                text = when {
                    child.locked -> if (isFa) "قفل‌شده" else "Locked"
                    isRecent -> if (isFa) "متصل" else "Online"
                    else -> if (isFa) "آفلاین" else "Offline"
                },
                color = if (child.locked) tokens.danger else if (isRecent) tokens.online else tokens.textMuted,
                dotColor = if (child.locked) tokens.danger else if (isRecent) tokens.online else tokens.textMuted
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusStatusBadge(
                text = if (child.locked) (if (isFa) "باز کردن قفل" else "Unlock") else (if (isFa) "قفل فوری" else "Lock Now"),
                color = if (child.locked) tokens.online else tokens.danger,
                icon = if (child.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                onClick = onLockToggle
            )
            FocusStatusBadge(
                text = if (isFa) "+۱۵ دقیقه هدیه" else "+15 min",
                color = tokens.accent,
                icon = Icons.Rounded.MoreTime,
                onClick = onGrantExtraTime
            )
            FocusStatusBadge(
                text = if (isFa) "تمرکز ۲۵د" else "Focus 25m",
                color = tokens.primary,
                icon = Icons.Rounded.CenterFocusStrong,
                onClick = onStartFocus
            )
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Delete, contentDescription = if (isFa) "حذف دستگاه" else "Remove", tint = tokens.danger)
            }
        }
    }
}
