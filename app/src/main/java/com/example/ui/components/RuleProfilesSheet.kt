package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppPolicy
import com.example.data.model.ProfileApplyMode
import com.example.data.model.RuleProfile
import com.example.data.model.RuleProfilePolicySnapshot
import com.example.domain.ProfileDiffEngine
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleProfilesSheet(
    currentPolicies: List<AppPolicy>,
    customProfiles: List<RuleProfile>,
    householdId: String,
    isFa: Boolean,
    onSaveCustomProfile: (RuleProfile) -> Unit,
    onDeleteCustomProfile: (RuleProfile) -> Unit,
    onApplyProfile: (RuleProfile, ProfileApplyMode) -> Unit,
    onDismiss: () -> Unit,
    onRenameCustomProfile: (RuleProfile, String, String) -> Unit = { _, _, _ -> }
) {
    val tokens = LocalGlassTokens.current
    val dispatchHaptic = rememberHapticDispatcher()
    val presets = remember(isFa, householdId) { ProfileDiffEngine.systemPresets(isFa, householdId) }
    var selectedForPreview by remember { mutableStateOf<RuleProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<RuleProfile?>(null) }
    var renameTarget by remember { mutableStateOf<RuleProfile?>(null) }
    var applyMode by remember { mutableStateOf(ProfileApplyMode.MERGE) }
    var showCreateDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.glassSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = tokens.primary)
                    Text(
                        text = if (isFa) "پروفایل‌های آماده قوانین" else "Rule Profiles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                    modifier = Modifier.height(48.dp).testTag("profile_create_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "ذخیره فعلی" else "Save current")
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(contentType = "section") {
                    Text(
                        text = if (isFa) "الگوهای سیستم" else "System Presets",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textSecondary
                    )
                }
                items(items = presets, key = { it.id }, contentType = { "preset_profile_row" }) { profile ->
                    ProfileCardRow(
                        profile = profile,
                        isFa = isFa,
                        onPreview = {
                            applyMode = ProfileApplyMode.MERGE
                            selectedForPreview = profile
                        },
                        onClone = {
                            val clone = profile.copy(
                                id = "",
                                householdId = householdId,
                                name = if (isFa) "${profile.name} (کپی)" else "${profile.name} (Copy)",
                                isSystemPreset = false
                            )
                            onSaveCustomProfile(clone)
                        },
                        onDelete = null
                    )
                }

                if (customProfiles.isNotEmpty()) {
                    item(contentType = "section") {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isFa) "پروفایل‌های سفارشی من" else "Custom Profiles",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textSecondary
                        )
                    }
                    items(items = customProfiles, key = { it.id }, contentType = { "custom_profile_row" }) { profile ->
                        ProfileCardRow(
                            profile = profile,
                            isFa = isFa,
                            onPreview = {
                                applyMode = ProfileApplyMode.MERGE
                                selectedForPreview = profile
                            },
                            onClone = {
                                dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                onSaveCustomProfile(
                                    profile.copy(
                                        id = "",
                                        name = if (isFa) "${profile.name} (کپی)" else "${profile.name} (Copy)",
                                        isSystemPreset = false
                                    )
                                )
                            },
                            onRename = {
                                dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                renameTarget = profile
                            },
                            onDelete = {
                                dispatchHaptic(HapticEvent.WARNING, null)
                                deleteTarget = profile
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    // Real Merge / Replace Diff Preview Dialog
    selectedForPreview?.let { profile ->
        val diff = remember(currentPolicies, profile, applyMode) {
            ProfileDiffEngine.computeDiff(currentPolicies, profile, applyMode)
        }
        AlertDialog(
            onDismissRequest = { selectedForPreview = null },
            containerColor = tokens.glassSurface,
            title = {
                Text(
                    text = if (isFa) "پیش‌نمایش اعمال «${profile.name}»" else "Preview \"${profile.name}\"",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = applyMode == ProfileApplyMode.MERGE,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                applyMode = ProfileApplyMode.MERGE
                            },
                            label = { Text(if (isFa) "ادغام (Merge)" else "Merge") },
                            modifier = Modifier.weight(1f).testTag("profile_mode_merge")
                        )
                        FilterChip(
                            selected = applyMode == ProfileApplyMode.REPLACE,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                applyMode = ProfileApplyMode.REPLACE
                            },
                            label = { Text(if (isFa) "جایگزینی (Replace)" else "Replace") },
                            modifier = Modifier.weight(1f).testTag("profile_mode_replace")
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.md),
                        color = tokens.tileSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isFa) "افزوده می‌شود: ${diff.addedCount} برنامه" else "Added: ${diff.addedCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.online
                            )
                            Text(
                                text = if (isFa) "ویرایش می‌شود: ${diff.modifiedCount} برنامه" else "Modified: ${diff.modifiedCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.warning
                            )
                            Text(
                                text = if (isFa) "غیرفعال می‌شود: ${diff.disabledCount} برنامه" else "Disabled: ${diff.disabledCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.danger
                            )
                        }
                    }
                    if (applyMode == ProfileApplyMode.REPLACE && diff.disabledCount > 0) {
                        Text(
                            text = if (isFa) "در حالت جایگزینی، قوانین فعال فعلی که در این پروفایل نیستند غیرفعال می‌شوند."
                            else "Replace mode disables existing active rules not present in this profile.",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.danger
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                        onApplyProfile(profile, applyMode)
                        selectedForPreview = null
                        onDismiss()
                    },
                    modifier = Modifier.testTag("profile_confirm_apply_btn")
                ) {
                    Text(if (isFa) "تأیید و اعمال" else "Apply Profile")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedForPreview = null }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = tokens.glassSurface,
            title = { Text(if (isFa) "ذخیره قوانین فعلی به عنوان پروفایل" else "Save Current Rules as Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        label = { Text(if (isFa) "نام پروفایل" else "Profile name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it.take(160) },
                        label = { Text(if (isFa) "توضیح کوتاه" else "Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        val snapshots = currentPolicies
                            .filter { !it.isDeleted }
                            .map { RuleProfilePolicySnapshot.fromAppPolicy(it) }
                        onSaveCustomProfile(
                            RuleProfile(
                                householdId = householdId,
                                name = name.trim(),
                                description = desc.trim(),
                                isSystemPreset = false,
                                policiesJson = ProfileDiffEngine.serializeSnapshots(snapshots),
                                version = 1L
                            )
                        )
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("profile_save_confirm_btn")
                ) {
                    Text(if (isFa) "ذخیره" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = tokens.glassSurface,
            title = { Text(if (isFa) "حذف پروفایل سفارشی" else "Delete Custom Profile") },
            text = {
                Text(
                    if (isFa) "آیا مطمئن هستید که می‌خواهید پروفایل «${target.name}» را حذف کنید؟ قوانین فعال فعلی تغییر نمی‌کنند."
                    else "Are you sure you want to delete \"${target.name}\"? Currently active rules will not be changed."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dispatchHaptic(HapticEvent.HEAVY_IMPACT, null)
                        onDeleteCustomProfile(target)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("profile_confirm_delete_btn")
                ) { Text(if (isFa) "تأیید و حذف" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        var newDesc by remember(target.id) { mutableStateOf(target.description) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = tokens.glassSurface,
            title = { Text(if (isFa) "ویرایش پروفایل" else "Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(60) },
                        label = { Text(if (isFa) "نام پروفایل" else "Profile name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_rename_input")
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it.take(160) },
                        label = { Text(if (isFa) "توضیح کوتاه" else "Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        onRenameCustomProfile(target, newName.trim(), newDesc.trim())
                        renameTarget = null
                    },
                    modifier = Modifier.testTag("profile_rename_confirm_btn")
                ) { Text(if (isFa) "ذخیره" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProfileCardRow(
    profile: RuleProfile,
    isFa: Boolean,
    onPreview: () -> Unit,
    onClone: () -> Unit,
    onDelete: (() -> Unit)?,
    onRename: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val ruleCount = remember(profile.policiesJson) { ProfileDiffEngine.parseSnapshots(profile.policiesJson).size }
    Surface(
        shape = RoundedCornerShape(FocusRadius.md),
        color = tokens.tileSurface,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = profile.description.ifBlank { if (isFa) "$ruleCount قانون" else "$ruleCount rules" },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (isFa) "$ruleCount قانون" else "$ruleCount rules",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onPreview,
                    modifier = Modifier.height(48.dp).weight(1f).testTag("profile_preview_${profile.id}")
                ) {
                    Text(if (isFa) "پیش‌نمایش و اعمال" else "Preview & Apply")
                }
                IconButton(
                    onClick = onClone,
                    modifier = Modifier.testTag("profile_clone_${profile.id}")
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = if (isFa) "کپی پروفایل" else "Duplicate profile",
                        tint = tokens.textSecondary
                    )
                }
                if (onRename != null) {
                    IconButton(
                        onClick = onRename,
                        modifier = Modifier.testTag("profile_rename_${profile.id}")
                    ) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = if (isFa) "ویرایش پروفایل" else "Edit profile",
                            tint = tokens.textSecondary
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("profile_delete_${profile.id}")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = if (isFa) "حذف پروفایل" else "Delete profile",
                            tint = tokens.danger
                        )
                    }
                }
            }
        }
    }
}
