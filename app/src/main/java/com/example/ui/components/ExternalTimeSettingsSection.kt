package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.DeviceRecord
import com.example.externaltime.ExternalConnectionStatus
import com.example.externaltime.ExternalRuleSyncState
import com.example.externaltime.ExternalSourceCapability
import com.example.externaltime.ExternalSourceConfig
import com.example.externaltime.ExternalSourceType
import com.example.externaltime.ExternalSyncLogEntry
import com.example.externaltime.ExternalTimeCoordinator
import com.example.externaltime.ExternalTimeRule
import com.example.externaltime.ExternalTimeRuleMapper
import com.example.externaltime.ExternalTimeSyncEngine
import com.example.ui.i18n.formatTimeOfDay
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExternalTimeSettingsSection(
    coordinator: ExternalTimeCoordinator?,
    prefs: AppPreferences,
    connectedDevices: List<DeviceRecord>,
    currentDeviceId: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = prefs.language == AppLanguage.FA
    val context = LocalContext.current

    if (coordinator == null) {
        Surface(
            shape = RoundedCornerShape(FocusRadius.lg),
            color = tokens.glassSurface,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = modifier.padding(16.dp).fillMaxWidth()
        ) {
            Text(
                text = if (isFa) "ماژول در این حالت در دسترس نیست." else "Module unavailable in this mode.",
                color = tokens.textSecondary,
                modifier = Modifier.padding(18.dp)
            )
        }
        return
    }

    val sources by coordinator.sources.collectAsStateWithLifecycle()
    val rules by coordinator.rules.collectAsStateWithLifecycle()
    val logs by coordinator.logs.collectAsStateWithLifecycle()
    val isBusy by coordinator.isBusy.collectAsStateWithLifecycle()
    val lastNotice by coordinator.lastNotice.collectAsStateWithLifecycle()
    val lastError by coordinator.lastError.collectAsStateWithLifecycle()

    LaunchedEffect(prefs.externalTimeEnabled) {
        if (prefs.externalTimeEnabled) {
            coordinator.ensureDefaultSourceRows()
        }
    }

    var selectedRuleKeys by remember { mutableStateOf(setOf<String>()) }
    var confirmedOverwriteKeys by remember { mutableStateOf(setOf<String>()) }
    var selectedTargetDeviceIds by remember(connectedDevices, currentDeviceId) {
        mutableStateOf(
            connectedDevices
                .map { it.id }
                .filter { it.isNotBlank() && it != currentDeviceId }
                .toSet()
        )
    }
    var showHttpsDialog by remember { mutableStateOf(false) }
    var showLogsExpanded by remember { mutableStateOf(false) }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArray(ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES + 1)
                var total = 0
                while (total < buffer.size) {
                    val read = stream.read(buffer, total, buffer.size - total)
                    if (read <= 0) break
                    total += read
                }
                buffer.copyOf(total)
            } ?: ByteArray(0)
            val content = bytes.toString(Charsets.UTF_8)
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "external_rules.json"
            coordinator.importFromSafFile(name, content)
        }.onFailure { err ->
            coordinator.importFromSafFile("error.json", "")
            android.util.Log.w("ExternalTimeUI", "Failed reading SAF URI: ${err.message}")
        }
    }

    val capByType = remember(coordinator.capabilities) {
        coordinator.capabilities.associateBy { it.sourceType }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .testTag("external_time_settings_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Master opt-in card
        item(key = "ext_master_card") {
            ExternalCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FocusToggleRow(
                        title = if (isFa) "اتصال به مدیریت زمان خارجی" else "External Time Management",
                        subtitle = if (isFa) {
                            "اختیاری و خاموش در نصب اولیه. برنامه خارجی مرجع اصلی باقی می‌ماند و Sync فقط قوانین تأییدشده را همگام می‌کند."
                        } else {
                            "Optional and off by default. The external app stays source of truth; Sync only standardizes and syncs approved rules."
                        },
                        checked = prefs.externalTimeEnabled,
                        onCheckedChange = { coordinator.setModuleEnabled(it) }
                    )
                    if (prefs.externalTimeEnabled) {
                        HorizontalDivider(color = tokens.divider)
                        FocusToggleRow(
                            title = if (isFa) "اعمال قوانین واردشده روی همین دستگاه (مبدأ)" else "Apply imported rules on this source device",
                            subtitle = if (isFa) {
                                "پیش‌فرض خاموش است تا با محدودیت برنامه خارجی روی این گوشی تداخل نکند."
                            } else {
                                "Off by default so this device isn't double-enforced alongside the external app."
                            },
                            checked = prefs.externalApplyOnSourceDevice,
                            onCheckedChange = { coordinator.setApplyOnSourceDevice(it) }
                        )
                    }
                }
            }
        }

        if (!prefs.externalTimeEnabled) {
            item(key = "ext_disabled_hint") {
                ExternalCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = tokens.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isFa) {
                                "در حالت خاموش هیچ پردازش، فایل یا درخواستی انجام نمی‌شود و تمام قابلیت‌های فعلی Sync دقیقاً مثل قبل کار می‌کنند."
                            } else {
                                "While disabled, no external imports or requests run and existing Sync features remain untouched."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
            return@LazyColumn
        }

        // Busy / Notice / Error Feedback
        if (isBusy || !lastError.isNullOrBlank() || !lastNotice.isNullOrBlank()) {
            item(key = "ext_feedback") {
                ExternalCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            isBusy -> CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.primary
                            )
                            !lastError.isNullOrBlank() -> Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = tokens.danger,
                                modifier = Modifier.size(20.dp)
                            )
                            else -> Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = tokens.online,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = when {
                                isBusy -> if (isFa) "در حال پردازش..." else "Processing..."
                                !lastError.isNullOrBlank() -> lastError.orEmpty()
                                else -> lastNotice.orEmpty()
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!lastError.isNullOrBlank()) tokens.danger else tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Sources list
        item(key = "ext_sources_header") {
            Text(
                text = if (isFa) "منابع خارجی مدیریت زمان" else "External time sources",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        val orderedTypes = ExternalSourceType.entries
        items(orderedTypes, key = { it.id }) { sourceType ->
            val cfg = sources.firstOrNull { it.sourceType == sourceType }
                ?: ExternalSourceConfig(
                    sourceId = sourceType.id + "_default",
                    sourceType = sourceType,
                    displayName = if (isFa) sourceType.titleFa else sourceType.titleEn,
                    status = if (sourceType == ExternalSourceType.ANDROID_DIGITAL_WELLBEING) {
                        ExternalConnectionStatus.UNSUPPORTED
                    } else ExternalConnectionStatus.NOT_CONNECTED
                )
            val cap = capByType[sourceType]
            ExternalSourceCard(
                config = cfg,
                capability = cap,
                isFa = isFa,
                onPickSafFile = {
                    safLauncher.launch(arrayOf("application/json", "text/csv", "text/plain", "*/*"))
                },
                onConfigureHttps = { showHttpsDialog = true },
                onSyncNow = { coordinator.syncSourceNow(cfg.sourceId) },
                onDisconnect = { coordinator.disconnectSource(cfg.sourceId) }
            )
        }

        // 3. Target devices selector
        item(key = "ext_targets_card") {
            val candidateDevices = connectedDevices.filter {
                it.id.isNotBlank() && (prefs.externalApplyOnSourceDevice || it.id != currentDeviceId)
            }
            ExternalCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isFa) "دستگاه‌های مقصد همگام‌سازی" else "Target devices for transfer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    if (candidateDevices.isEmpty()) {
                        Text(
                            text = if (isFa) {
                                "دستگاه مقصد متصل‌شده‌ای یافت نشد. برای اعمال روی همین گوشی می‌توانید کلید «اعمال روی دستگاه مبدأ» را فعال کنید."
                            } else {
                                "No peer target devices found. Pair another device or enable 'Apply on source device'."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            candidateDevices.forEach { device ->
                                val selected = device.id in selectedTargetDeviceIds
                                Surface(
                                    onClick = {
                                        selectedTargetDeviceIds = if (selected) {
                                            selectedTargetDeviceIds - device.id
                                        } else {
                                            selectedTargetDeviceIds + device.id
                                        }
                                    },
                                    shape = CircleShape,
                                    color = if (selected) tokens.primarySoft else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.glassBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("ext_target_device_${device.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = device.deviceName.ifBlank { device.model.ifBlank { device.id.take(8) } },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) tokens.primary else tokens.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Standardized rules preview & transfer
        item(key = "ext_rules_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "پیش‌نمایش قوانین دریافت‌شده (${rules.size})" else "Imported rules preview (${rules.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                if (rules.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            selectedRuleKeys = if (selectedRuleKeys.size == rules.size) {
                                emptySet()
                            } else {
                                rules.filter { it.syncState != ExternalRuleSyncState.REMOVED_IN_SOURCE }.map { it.key }.toSet()
                            }
                        }
                    ) {
                        Text(if (selectedRuleKeys.size == rules.size) (if (isFa) "لغو انتخاب" else "Clear") else (if (isFa) "انتخاب همه" else "Select all"))
                    }
                }
            }
        }

        if (rules.isEmpty()) {
            item(key = "ext_rules_empty") {
                ExternalCard {
                    Text(
                        text = if (isFa) {
                            "هنوز قانونی دریافت نشده است. یک فایل JSON/CSV انتخاب کنید، از منوی اشتراک‌گذاری ارسال کنید یا فید HTTPS را متصل کنید."
                        } else {
                            "No external rules imported yet. Pick a JSON/CSV file, share a file to Sync, or connect an HTTPS feed."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(rules, key = { it.key }) { rule ->
                ExternalRulePreviewCard(
                    rule = rule,
                    isFa = isFa,
                    selected = rule.key in selectedRuleKeys,
                    overwriteConfirmed = rule.key in confirmedOverwriteKeys,
                    onToggleSelect = {
                        selectedRuleKeys = if (rule.key in selectedRuleKeys) {
                            selectedRuleKeys - rule.key
                        } else selectedRuleKeys + rule.key
                    },
                    onToggleOverwriteManual = { allow ->
                        confirmedOverwriteKeys = if (allow) {
                            confirmedOverwriteKeys + rule.key
                        } else confirmedOverwriteKeys - rule.key
                    },
                    onResolveRemoved = { removeCompletely ->
                        coordinator.resolveRemovedRule(rule.key, removeCompletely)
                    }
                )
            }

            item(key = "ext_apply_button") {
                Button(
                    onClick = {
                        coordinator.applySelectedRules(
                            ruleKeys = selectedRuleKeys,
                            selectedTargetDeviceIds = selectedTargetDeviceIds.toList(),
                            confirmOverwriteManualKeys = confirmedOverwriteKeys
                        )
                    },
                    enabled = !isBusy && selectedRuleKeys.isNotEmpty(),
                    shape = RoundedCornerShape(FocusRadius.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ext_apply_selected_rules_btn")
                ) {
                    Text(
                        text = if (isFa) {
                            "تأیید و انتقال ${selectedRuleKeys.size} قانون"
                        } else {
                            "Approve & sync ${selectedRuleKeys.size} rules"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 5. Compact logs
        item(key = "ext_logs_card") {
            ExternalCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showLogsExpanded = !showLogsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "گزارش عملیات و خطاها (${logs.size})" else "Sync logs & errors (${logs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (showLogsExpanded) (if (isFa) "بستن" else "Hide") else (if (isFa) "نمایش" else "Show"),
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.primary
                        )
                    }
                    AnimatedVisibility(visible = showLogsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (logs.isEmpty()) {
                                Text(
                                    text = if (isFa) "گزارشی ثبت نشده است." else "No log entries yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary
                                )
                            } else {
                                logs.take(15).forEach { entry ->
                                    ExternalLogRow(entry = entry)
                                }
                                TextButton(onClick = { coordinator.clearLogs() }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isFa) "پاک کردن گزارش" else "Clear logs")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHttpsDialog) {
        val currentHttps = sources.firstOrNull { it.sourceType == ExternalSourceType.HTTPS_API }
        HttpsFeedConfigDialog(
            initialUrl = currentHttps?.endpointUrl.orEmpty(),
            initialAutoSync = currentHttps?.autoSyncEnabled ?: false,
            initialInterval = currentHttps?.autoSyncIntervalMinutes ?: 60,
            isFa = isFa,
            onDismiss = { showHttpsDialog = false },
            onSave = { url, token, autoSync, interval ->
                showHttpsDialog = false
                coordinator.configureHttpsSource(
                    endpointUrl = url,
                    plainBearerToken = token.ifBlank { null },
                    autoSyncEnabled = autoSync,
                    autoSyncIntervalMinutes = interval
                )
            }
        )
    }
}

@Composable
private fun ExternalSourceCard(
    config: ExternalSourceConfig,
    capability: ExternalSourceCapability?,
    isFa: Boolean,
    onPickSafFile: () -> Unit,
    onConfigureHttps: () -> Unit,
    onSyncNow: () -> Unit,
    onDisconnect: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val statusColor = when (config.status) {
        ExternalConnectionStatus.SUPPORTED_CONNECTED -> tokens.online
        ExternalConnectionStatus.NOT_CONNECTED -> tokens.textMuted
        ExternalConnectionStatus.PERMISSION_REQUIRED -> tokens.warning
        ExternalConnectionStatus.UNSUPPORTED -> tokens.warning
        ExternalConnectionStatus.FETCH_ERROR,
        ExternalConnectionStatus.LAST_SYNC_FAILED -> tokens.danger
    }
    val icon = when (config.sourceType) {
        ExternalSourceType.SAF_FILE -> Icons.Rounded.Description
        ExternalSourceType.SHARE_INTENT -> Icons.Rounded.Share
        ExternalSourceType.HTTPS_API -> Icons.Rounded.CloudSync
        ExternalSourceType.ANDROID_DIGITAL_WELLBEING -> Icons.Rounded.WarningAmber
    }

    ExternalCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(22.dp))
                    Text(
                        text = if (isFa) config.sourceType.titleFa else config.sourceType.titleEn,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = CircleShape, color = statusColor.copy(alpha = 0.14f)) {
                    Text(
                        text = if (isFa) config.status.labelFa else config.status.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (capability != null) {
                Text(
                    text = if (isFa) capability.summaryFa else capability.summaryEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            if (config.lastSyncEpochMs > 0L) {
                Text(
                    text = (if (isFa) "آخرین همگام‌سازی: " else "Last sync: ") + formatEpochShort(config.lastSyncEpochMs) +
                        " · ${config.importedRulesCount} " + (if (isFa) "قانون" else "rules"),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
            if (!config.lastSyncError.isNullOrBlank()) {
                Text(
                    text = config.lastSyncError,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.danger
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (config.sourceType) {
                    ExternalSourceType.SAF_FILE -> {
                        OutlinedButton(
                            onClick = onPickSafFile,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ext_pick_saf_file_btn")
                        ) {
                            Text(if (isFa) "انتخاب فایل JSON/CSV" else "Pick JSON/CSV file")
                        }
                    }
                    ExternalSourceType.HTTPS_API -> {
                        OutlinedButton(
                            onClick = onConfigureHttps,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ext_config_https_btn")
                        ) {
                            Text(if (isFa) "اتصال / تنظیم HTTPS" else "Configure HTTPS")
                        }
                        if (config.connected) {
                            OutlinedButton(
                                onClick = onSyncNow,
                                shape = RoundedCornerShape(FocusRadius.pill),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("ext_sync_https_now_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isFa) "همگام‌سازی" else "Sync")
                            }
                        }
                    }
                    ExternalSourceType.ANDROID_DIGITAL_WELLBEING -> {
                        OutlinedButton(
                            onClick = onPickSafFile,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ext_dw_fallback_saf_btn")
                        ) {
                            Text(if (isFa) "واردسازی دستی فایل" else "Import file manually")
                        }
                    }
                    ExternalSourceType.SHARE_INTENT -> {
                        Text(
                            text = if (isFa) capability?.permissionGuideFa.orEmpty() else capability?.permissionGuideEn.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (config.connected && config.sourceType != ExternalSourceType.ANDROID_DIGITAL_WELLBEING) {
                    TextButton(
                        onClick = onDisconnect,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ext_disconnect_${config.sourceType.id}")
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "قطع" else "Disconnect")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExternalRulePreviewCard(
    rule: ExternalTimeRule,
    isFa: Boolean,
    selected: Boolean,
    overwriteConfirmed: Boolean,
    onToggleSelect: () -> Unit,
    onToggleOverwriteManual: (Boolean) -> Unit,
    onResolveRemoved: (Boolean) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val stateColor = when (rule.syncState) {
        ExternalRuleSyncState.NEW -> tokens.primary
        ExternalRuleSyncState.UPDATED -> tokens.warning
        ExternalRuleSyncState.CONFLICT_MANUAL -> tokens.danger
        ExternalRuleSyncState.REMOVED_IN_SOURCE -> tokens.danger
        ExternalRuleSyncState.APPROVED -> tokens.online
        ExternalRuleSyncState.UNCHANGED, ExternalRuleSyncState.REJECTED -> tokens.textMuted
    }
    ExternalCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (rule.syncState != ExternalRuleSyncState.REMOVED_IN_SOURCE) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.testTag("ext_rule_check_${rule.packageId}")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.appLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = rule.packageId,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = CircleShape, color = stateColor.copy(alpha = 0.14f)) {
                    Text(
                        text = if (isFa) rule.syncState.labelFa else rule.syncState.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = stateColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            val details = buildList {
                rule.dailyLimitMinutes?.let {
                    val prev = rule.previousDailyLimitMinutes?.let { p -> " (${if (isFa) "قبلی" else "prev"}: $p)" }.orEmpty()
                    add("${if (isFa) "روزانه" else "Daily"}: $it ${if (isFa) "دقیقه" else "min"}$prev")
                }
                rule.weeklyLimitMinutes?.let { add("${if (isFa) "هفتگی" else "Weekly"}: $it ${if (isFa) "دقیقه" else "min"}") }
                if (rule.scheduleStartMinute != null && rule.scheduleEndMinute != null) {
                    add("${if (isFa) "بازه" else "Window"}: ${formatTimeOfDay(rule.scheduleStartMinute)}–${formatTimeOfDay(rule.scheduleEndMinute)}")
                }
                rule.activeDaysMask?.let { add(ExternalTimeRuleMapper.formatActiveDaysMask(it, isFa)) }
                rule.breakIntervalMinutes?.let { add("${if (isFa) "وقفه" else "Break"}: $it/${rule.breakDurationMinutes ?: 0}") }
                rule.sourceTimeZoneId?.let { add("TZ: $it") }
                add("v${rule.sourceVersion}")
            }
            Text(
                text = details.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )

            if (rule.syncState == ExternalRuleSyncState.CONFLICT_MANUAL) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.danger.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isFa) {
                                "قانون دستی فعلی: ${rule.conflictingManualDailyLimitMinutes ?: 0} دقیقه"
                            } else {
                                "Existing manual limit: ${rule.conflictingManualDailyLimitMinutes ?: 0} min"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.danger,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = overwriteConfirmed,
                                onCheckedChange = onToggleOverwriteManual
                            )
                            Text(
                                text = if (isFa) "تأیید جایگزینی" else "Overwrite",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }
            }

            if (rule.syncState == ExternalRuleSyncState.REMOVED_IN_SOURCE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onResolveRemoved(false) },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isFa) "حفظ قانون" else "Keep")
                    }
                    Button(
                        onClick = { onResolveRemoved(true) },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.danger),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isFa) "تأیید حذف" else "Remove")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExternalLogRow(entry: ExternalSyncLogEntry) {
    val tokens = LocalGlassTokens.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = "${entry.status} • ${formatEpochShort(entry.timestampEpochMs)}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (entry.isError) tokens.danger else tokens.primary
        )
        Text(
            text = entry.message,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary
        )
    }
}

@Composable
private fun HttpsFeedConfigDialog(
    initialUrl: String,
    initialAutoSync: Boolean,
    initialInterval: Int,
    isFa: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean, Int) -> Unit
) {
    val tokens = LocalGlassTokens.current
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf("") }
    var autoSync by remember { mutableStateOf(initialAutoSync) }
    var interval by remember { mutableIntStateOf(initialInterval.coerceIn(15, 720)) }
    val intervalChoices = listOf(30, 60, 180)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(FocusRadius.hero),
        containerColor = tokens.glassSurface,
        title = { Text(if (isFa) "تنظیم فید HTTPS" else "Configure HTTPS Feed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (isFa) "آدرس HTTPS فید JSON" else "HTTPS JSON feed URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ext_https_url_input")
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(if (isFa) "توکن Bearer (اختیاری و رمزنگاری‌شده)" else "Bearer token (optional, encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ext_https_token_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFa) "همگام‌سازی خودکار کم‌مصرف" else "Battery-aware auto sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textPrimary
                    )
                    Switch(checked = autoSync, onCheckedChange = { autoSync = it })
                }
                if (autoSync) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        intervalChoices.forEach { mins ->
                            Surface(
                                onClick = { interval = mins },
                                shape = CircleShape,
                                color = if (interval == mins) tokens.primarySoft else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "$mins ${if (isFa) "دقیقه" else "m"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (interval == mins) tokens.primary else tokens.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(url, token, autoSync, interval) },
                enabled = url.isNotBlank(),
                shape = RoundedCornerShape(FocusRadius.pill)
            ) {
                Text(if (isFa) "ذخیره و همگام‌سازی" else "Save & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isFa) "انصراف" else "Cancel")
            }
        }
    )
}

@Composable
private fun ExternalCard(content: @Composable () -> Unit) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth(),
        content = content
    )
}

private fun formatEpochShort(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(epochMs))
}
