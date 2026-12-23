package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.GeminiAgentController
import com.example.ai.GeminiModelInfo
import com.example.data.local.GeminiKeyEntry
import com.example.data.model.AppLanguage
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiApiKeyCard(
    savedApiKey: String,
    savedModel: String,
    isTesting: Boolean,
    testResultOk: Boolean?,
    testResultMessage: String?,
    onSaveKey: (key: String, model: String) -> Unit,
    onTestKey: (key: String, model: String) -> Unit,
    onClearKey: () -> Unit,
    onOpenAssistant: () -> Unit,
    availableModels: List<GeminiModelInfo> = GeminiAgentController.FALLBACK_MODELS,
    isLoadingModels: Boolean = false,
    modelsError: String? = null,
    onFetchModels: (apiKey: String) -> Unit = {},
    isSearchingOnline: Boolean = false,
    onSearchOnlineRecommended: (apiKey: String) -> Unit = {},
    apiKeys: List<GeminiKeyEntry> = emptyList(),
    activeKeyIndex: Int = 0,
    onAddKey: (key: String, label: String) -> Unit = { _, _ -> },
    onRemoveKey: (keyId: String) -> Unit = {},
    onActivateKey: (keyId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    SensitiveScreenGuard()
    var keyDraft by remember(savedApiKey) { mutableStateOf(savedApiKey) }
    var modelDraft by remember(savedModel) { mutableStateOf(savedModel.ifBlank { GeminiAgentController.DEFAULT_MODEL }) }
    var showKey by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showAddKeyForm by remember { mutableStateOf(false) }
    var newKeyLabel by remember { mutableStateOf("") }
    var newKeyDraft by remember { mutableStateOf("") }
    var showNewKey by remember { mutableStateOf(false) }

    val selectedModelInfo = remember(availableModels, modelDraft) {
        availableModels.firstOrNull { it.id == modelDraft }
    }
    val nowMs = remember(apiKeys, isTesting) { System.currentTimeMillis() }

    FocusCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = FocusRadius.xl,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(FocusRadius.md))
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "کلید API دستیار جمینای" else "Gemini API Key",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = if (savedApiKey.isNotBlank()) {
                        if (isFa) "کلید ذخیره شده (دسترسی کامل با تایید شما)" else "Key saved locally (full control with confirmation)"
                    } else {
                        if (isFa) "برای مدیریت کامل برنامه با هوش مصنوعی کلید را وارد کنید" else "Add your key to enable full-app AI control"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = GeminiAgentController.sanitizeApiKey(it) },
            label = { Text(if (isFa) "کلید جمینای" else "Gemini API key") },
            placeholder = { Text("AIza...") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(
                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (isFa) "نمایش یا مخفی کردن کلید" else "Toggle key visibility"
                    )
                }
            },
            supportingText = {
                Text(
                    text = if (isFa) "دریافت کلید از aistudio.google.com/apikey" else "Get a key at aistudio.google.com/apikey",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            },
            shape = RoundedCornerShape(FocusRadius.md),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gemini_api_key_input")
        )

        Spacer(Modifier.height(10.dp))

        // Full searchable model selector row
        Surface(
            shape = RoundedCornerShape(FocusRadius.md),
            color = tokens.tileSurface,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(FocusRadius.md))
                .clickable {
                    showModelPicker = true
                    if (keyDraft.length >= 16) onFetchModels(keyDraft)
                }
                .testTag("gemini_model_picker_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "مدل فعال جمینای (${availableModels.size} مدل)" else "Active Gemini model (${availableModels.size} models)",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = selectedModelInfo?.displayName ?: modelDraft,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = modelDraft,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onFetchModels(keyDraft) },
                    enabled = !isLoadingModels && keyDraft.isNotBlank(),
                    modifier = Modifier.testTag("gemini_refresh_models_button")
                ) {
                    if (isLoadingModels) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primary)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (isFa) "دریافت لیست زنده مدل‌ها" else "Refresh live models",
                            tint = if (keyDraft.isNotBlank()) tokens.primary else tokens.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = tokens.textSecondary,
                    modifier = Modifier.padding(end = 6.dp).size(20.dp)
                )
            }
        }

        if (testResultOk != null && !testResultMessage.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (testResultOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (testResultOk) tokens.online else tokens.danger,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = testResultMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (testResultOk) tokens.online else tokens.danger
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onSaveKey(keyDraft, modelDraft) },
                enabled = keyDraft.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gemini_save_key_button")
            ) {
                Text(if (isFa) "ذخیره کلید" else "Save Key", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onTestKey(keyDraft, modelDraft) },
                enabled = keyDraft.isNotBlank() && !isTesting,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gemini_test_key_button")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isFa) "تست اتصال" else "Test Key", fontWeight = FontWeight.SemiBold)
                }
            }
            if (savedApiKey.isNotBlank()) {
                IconButton(
                    onClick = onClearKey,
                    modifier = Modifier.testTag("gemini_clear_key_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = if (isFa) "حذف کلید" else "Remove key", tint = tokens.danger)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = tokens.divider)
        Spacer(Modifier.height(12.dp))

        // Multi-key auto-failover pool section
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "استخر کلیدها (جابه‌جایی خودکار)" else "Key Rotation Pool (Auto-Failover)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = if (isFa) {
                        "وقتی سهمیه کلید فعال تمام شود، خودکار به کلید بعدی می‌رود."
                    } else {
                        "Automatically switches to the next healthy key when quota runs out."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            if (apiKeys.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = tokens.primarySoft
                ) {
                    Text(
                        text = if (isFa) "${apiKeys.size} کلید" else "${apiKeys.size} keys",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (apiKeys.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val safeActiveIndex = activeKeyIndex.coerceIn(0, apiKeys.lastIndex)
                apiKeys.forEachIndexed { idx, entry ->
                    val isActive = idx == safeActiveIndex
                    val coolingDown = entry.isCoolingDown(nowMs)
                    val isInvalid = entry.status == "INVALID"
                    val dotColor = when {
                        isInvalid -> tokens.danger
                        coolingDown -> tokens.warning
                        isActive -> tokens.online
                        else -> tokens.primary.copy(alpha = 0.7f)
                    }
                    val statusLabel = when {
                        isInvalid -> if (isFa) "نامعتبر" else "Invalid"
                        coolingDown -> {
                            val minsLeft = ((entry.cooldownUntilMs - nowMs) / 60_000L).coerceAtLeast(1L)
                            if (isFa) "در حال استراحت ($minsLeft دقیقه)" else "Cooling down (${minsLeft}m)"
                        }
                        isActive -> if (isFa) "فعال • آماده" else "Active • Ready"
                        else -> if (isFa) "آماده (پشتیبان)" else "Ready (Standby)"
                    }
                    val labelText = entry.label.ifBlank { if (isFa) "کلید ${idx + 1}" else "Key ${idx + 1}" }

                    Surface(
                        shape = RoundedCornerShape(FocusRadius.md),
                        color = if (isActive) tokens.primarySoft else tokens.tileSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isActive) tokens.primary.copy(alpha = 0.6f) else tokens.glassBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_key_pool_item_${entry.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .then(
                                        if (isActive && !isInvalid && !coolingDown) Modifier.livePulse(enabled = true)
                                        else Modifier
                                    )
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isActive) tokens.primary else tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.maskedKey}  •  $statusLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isInvalid -> tokens.danger
                                        coolingDown -> tokens.warning
                                        isActive -> tokens.online
                                        else -> tokens.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onActivateKey(entry.id) },
                                modifier = Modifier.testTag("gemini_activate_key_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (isFa) "فعال‌سازی این کلید" else "Set active key",
                                    tint = if (isActive) tokens.primary else tokens.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onTestKey(entry.apiKey, modelDraft) },
                                enabled = !isTesting,
                                modifier = Modifier.testTag("gemini_test_pool_key_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = if (isFa) "تست این کلید" else "Test this key",
                                    tint = tokens.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onRemoveKey(entry.id) },
                                modifier = Modifier.testTag("gemini_remove_pool_key_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = if (isFa) "حذف این کلید" else "Delete this key",
                                    tint = tokens.danger,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (showAddKeyForm) {
            Surface(
                shape = RoundedCornerShape(FocusRadius.md),
                color = tokens.tileSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newKeyLabel,
                        onValueChange = { newKeyLabel = it.take(28) },
                        label = { Text(if (isFa) "نام کلید (اختیاری)" else "Key label (optional)") },
                        placeholder = { Text(if (isFa) "مثلاً اکانت دوم یا پشتیبان" else "e.g. Backup Account") },
                        singleLine = true,
                        shape = RoundedCornerShape(FocusRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_new_key_label_input")
                    )
                    OutlinedTextField(
                        value = newKeyDraft,
                        onValueChange = { newKeyDraft = GeminiAgentController.sanitizeApiKey(it) },
                        label = { Text(if (isFa) "کلید API جدید" else "New API key") },
                        placeholder = { Text("AIza...") },
                        singleLine = true,
                        visualTransformation = if (showNewKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showNewKey = !showNewKey }) {
                                Icon(
                                    imageVector = if (showNewKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (isFa) "نمایش یا مخفی کردن کلید" else "Toggle key visibility"
                                )
                            }
                        },
                        shape = RoundedCornerShape(FocusRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_new_key_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showAddKeyForm = false
                                newKeyLabel = ""
                                newKeyDraft = ""
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(if (isFa) "انصراف" else "Cancel")
                        }
                        Button(
                            onClick = {
                                val cleaned = GeminiAgentController.sanitizeApiKey(newKeyDraft)
                                if (cleaned.isNotBlank()) {
                                    onAddKey(cleaned, newKeyLabel.trim())
                                    newKeyLabel = ""
                                    newKeyDraft = ""
                                    showAddKeyForm = false
                                }
                            },
                            enabled = newKeyDraft.trim().length >= 16,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gemini_confirm_add_key_button")
                        ) {
                            Text(if (isFa) "افزودن به لیست" else "Add Key", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            OutlinedButton(
                onClick = { showAddKeyForm = true },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("gemini_add_backup_key_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = tokens.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isFa) "افزودن کلید پشتیبان جدید" else "Add Backup API Key",
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primary
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onOpenAssistant,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("gemini_open_assistant_from_settings")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp), tint = tokens.primary)
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isFa) "باز کردن دستیار هوشمند جمینای" else "Open Gemini Assistant",
                fontWeight = FontWeight.Bold,
                color = tokens.primary
            )
        }
    }

    if (showModelPicker) {
        GeminiModelPickerSheet(
            models = availableModels,
            selectedModelId = modelDraft,
            isLoading = isLoadingModels,
            errorMessage = modelsError,
            hasApiKey = keyDraft.length >= 16,
            isFa = isFa,
            onRefresh = { onFetchModels(keyDraft) },
            onSelectModel = { picked ->
                modelDraft = picked
                showModelPicker = false
            },
            onDismiss = { showModelPicker = false },
            isSearchingOnline = isSearchingOnline,
            onSearchOnlineRecommended = { onSearchOnlineRecommended(keyDraft) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiModelPickerSheet(
    models: List<GeminiModelInfo>,
    selectedModelId: String,
    isLoading: Boolean,
    errorMessage: String?,
    hasApiKey: Boolean,
    isFa: Boolean,
    onRefresh: () -> Unit,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit,
    isSearchingOnline: Boolean = false,
    onSearchOnlineRecommended: (() -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(models, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) models
        else models.filter {
            it.id.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
    }
    val canApplyCustom = searchQuery.trim().length >= 5 &&
        models.none { it.id.equals(searchQuery.trim(), ignoreCase = true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.glassSurface,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "انتخاب مدل جمینای" else "Choose Gemini model",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (hasApiKey) {
                            if (isFa) "لیست زنده از API گوگل (${models.size} مدل)" else "Live catalog from Google API (${models.size} models)"
                        } else {
                            if (isFa) "لیست پیش‌فرض آفلاین (برای دریافت زنده کلید را وارد کنید)" else "Offline catalog (add API key for live list)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading && hasApiKey
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primary)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (isFa) "به‌روزرسانی لیست" else "Refresh list",
                            tint = if (hasApiKey) tokens.primary else tokens.textMuted
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(if (isFa) "جستجو بین مدل‌ها (مثلاً flash، pro، 2.5)..." else "Search models (e.g. flash, pro, 2.5)...")
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = if (isFa) "پاک کردن" else "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_model_search_input")
            )

            if (onSearchOnlineRecommended != null) {
                Surface(
                    shape = CircleShape,
                    color = tokens.primarySoft,
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable(enabled = !isSearchingOnline) { onSearchOnlineRecommended() }
                        .testTag("gemini_search_online_models_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isSearchingOnline) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = tokens.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "در حال جستجوی آنلاین جدیدترین مدل‌ها..." else "Searching online for recommended models...",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFa) "جستجوی آنلاین مدل‌های پیشنهادی" else "Search recommended models online",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primary
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.danger.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, tokens.danger.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = tokens.danger, modifier = Modifier.size(18.dp))
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.danger,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (canApplyCustom) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.primarySoft,
                    border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(FocusRadius.md))
                        .clickable { onSelectModel(GeminiAgentController.normalizeModel(searchQuery)) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (isFa) "استفاده از شناسه دلخواه: ${searchQuery.trim()}" else "Use custom model ID: ${searchQuery.trim()}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primary
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (filtered.isEmpty() && !isLoading) {
                    item {
                        Text(
                            text = if (isFa) "مدلی با این عبارت پیدا نشد." else "No matching models found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textMuted,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { info ->
                        val selected = info.id == selectedModelId
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.md),
                            color = if (selected) tokens.primarySoft else tokens.tileSurface,
                            border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FocusRadius.md))
                                .clickable { onSelectModel(info.id) }
                                .testTag("gemini_model_option_${info.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = info.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) tokens.primary else tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (info.badge.isNotBlank()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = tokens.primarySoft
                                            ) {
                                                Text(
                                                    text = info.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.primary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        } else if (info.isRecommended) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = if (isFa) "پیشنهادی" else "Recommended",
                                                tint = tokens.warning,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = info.id,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (info.onlineReason.isNotBlank()) {
                                        Text(
                                            text = info.onlineReason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.online,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (info.inputTokenLimit > 0 || info.outputTokenLimit > 0) {
                                        val inK = info.inputTokenLimit / 1000
                                        val outK = info.outputTokenLimit / 1000
                                        Text(
                                            text = if (isFa) "ورودی ${inK}K • خروجی ${outK}K توکن" else "In ${inK}K • Out ${outK}K tokens",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted
                                        )
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = tokens.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = tokens.divider)
        }
    }
}
