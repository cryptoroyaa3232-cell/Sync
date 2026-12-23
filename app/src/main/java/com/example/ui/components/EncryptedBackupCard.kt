package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.BackupKdfMode
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupSection
import com.example.security.CryptoBackupEngine
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens

/**
 * Dual-mode AES-256-GCM Encrypted Backup & Restore UI card for Settings → Data Management.
 * Supports Portable password-derived (.syncbak via SAF) and Local Keystore snapshots.
 * Explicitly excludes auth tokens, PINs, pairing secrets, and active running sessions.
 */
@Composable
fun EncryptedBackupCard(
    isFa: Boolean,
    statusMessage: String?,
    onExportBackup: (mode: BackupKdfMode, password: CharArray?, sections: List<BackupSection>) -> Unit,
    onImportBackup: () -> Unit,
    pendingRestoreDiff: CryptoBackupEngine.BackupDiff?,
    onConfirmRestore: (BackupRestoreMode) -> Unit,
    onDismissRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val dispatchHaptic = rememberHapticDispatcher()
    var showExportDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("encrypted_backup_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = tokens.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "پشتیبان‌گیری و بازیابی رمزگذاری‌شده" else "Encrypted Backup & Restore",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (isFa) "AES-256-GCM • فایل قابل انتقال با رمز یا کلید امن دستگاه (بدون ذخیره توکن/پین)"
                        else "AES-256-GCM • Portable password file or local Keystore (excludes tokens & PINs)",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.primarySoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { showExportDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("backup_export_btn")
                ) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFa) "خروجی رمزگذاری‌شده" else "Export")
                }
                OutlinedButton(
                    onClick = onImportBackup,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("backup_import_btn")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFa) "بازیابی فایل" else "Restore")
                }
            }
        }
    }

    if (showExportDialog) {
        SensitiveScreenGuard()
        var mode by remember { mutableStateOf(BackupKdfMode.PBKDF2_HMAC_SHA256) }
        var password by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var selectedSections by remember {
            mutableStateOf(
                setOf(
                    BackupSection.PROFILES,
                    BackupSection.RULES,
                    BackupSection.SCHEDULES,
                    BackupSection.PREFERENCES,
                    BackupSection.GOALS
                )
            )
        }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = tokens.glassSurface,
            title = { Text(if (isFa) "ایجاد نسخه پشتیبان امن" else "Create Encrypted Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = mode == BackupKdfMode.PBKDF2_HMAC_SHA256,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                mode = BackupKdfMode.PBKDF2_HMAC_SHA256
                                error = null
                            },
                            label = { Text(if (isFa) "با رمز (قابل انتقال)" else "Password") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = mode == BackupKdfMode.ANDROID_KEYSTORE,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                mode = BackupKdfMode.ANDROID_KEYSTORE
                                error = null
                            },
                            label = { Text(if (isFa) "محلی (Keystore)" else "Local") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (mode == BackupKdfMode.PBKDF2_HMAC_SHA256) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; error = null },
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text(if (isFa) "رمز عبور (حداقل ۸ کاراکتر)" else "Password (min 8 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("backup_password_input")
                        )
                    }
                    BackupSection.entries.forEach { sec ->
                        val checked = sec in selectedSections
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    dispatchHaptic(HapticEvent.SELECTION, null)
                                    selectedSections = if (it) selectedSections + sec else selectedSections - sec
                                }
                            )
                            Text(
                                text = if (isFa) sec.labelFa else sec.labelEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                    if (error != null) {
                        Text(error!!, style = MaterialTheme.typography.labelSmall, color = tokens.danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedSections.isNotEmpty(),
                    onClick = {
                        if (mode == BackupKdfMode.PBKDF2_HMAC_SHA256 && password.length < CryptoBackupEngine.MIN_PASSWORD_LENGTH) {
                            dispatchHaptic(HapticEvent.ERROR, null)
                            error = if (isFa) "رمز عبور باید حداقل ۸ کاراکتر باشد." else "Password must be at least 8 characters."
                            return@Button
                        }
                        dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                        onExportBackup(
                            mode,
                            if (mode == BackupKdfMode.PBKDF2_HMAC_SHA256) password.toCharArray() else null,
                            selectedSections.toList()
                        )
                        showExportDialog = false
                    },
                    modifier = Modifier.testTag("backup_export_confirm_btn")
                ) {
                    Text(if (isFa) "ذخیره فایل" else "Save File")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }

    pendingRestoreDiff?.let { diff ->
        var restoreMode by remember { mutableStateOf(BackupRestoreMode.MERGE) }
        AlertDialog(
            onDismissRequest = onDismissRestore,
            containerColor = tokens.glassSurface,
            title = { Text(if (isFa) "پیش‌نمایش بازیابی پشتیبان" else "Restore Diff Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = restoreMode == BackupRestoreMode.MERGE,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                restoreMode = BackupRestoreMode.MERGE
                            },
                            label = { Text(if (isFa) "ادغام (Merge)" else "Merge") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = restoreMode == BackupRestoreMode.REPLACE,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                restoreMode = BackupRestoreMode.REPLACE
                            },
                            label = { Text(if (isFa) "جایگزینی (Replace)" else "Replace") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = if (isFa) {
                            "قوانین جدید: ${diff.addedRules} • تغییریافته: ${diff.modifiedRules} • پروفایل جدید: ${diff.addedProfiles}"
                        } else {
                            "New rules: ${diff.addedRules} • Modified: ${diff.modifiedRules} • New profiles: ${diff.addedProfiles}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (isFa) {
                            "جلسات فعال، توکن‌ها و رمزها برای حفظ امنیت بازگردانی نمی‌شوند."
                        } else {
                            "Active running sessions, tokens, and PINs are excluded for safety."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                    onConfirmRestore(restoreMode)
                }) {
                    Text(if (isFa) "تأیید بازیابی" else "Confirm Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRestore) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }
}
