package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens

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
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    var keyDraft by remember(savedApiKey) { mutableStateOf(savedApiKey) }
    var modelDraft by remember(savedModel) { mutableStateOf(savedModel.ifBlank { "gemini-2.5-flash" }) }
    var showKey by remember { mutableStateOf(false) }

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
                        if (isFa) "کلید روی همین دستگاه ذخیره شده (دسترسی کامل با تایید شما)" else "Key saved locally (full control with confirmation)"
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
            onValueChange = { keyDraft = com.example.ai.GeminiAgentController.sanitizeApiKey(it) },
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
            modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_input")
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "gemini-2.5-flash" to if (isFa) "2.5 سریع" else "2.5 Flash",
                "gemini-2.0-flash" to if (isFa) "2.0 پایدار" else "2.0 Flash",
                "gemini-2.5-pro" to if (isFa) "2.5 دقیق" else "2.5 Pro"
            ).forEach { (modelId, label) ->
                val selected = modelDraft == modelId
                Surface(
                    shape = CircleShape,
                    color = if (selected) tokens.primary else tokens.tileSurface,
                    border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.glassBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable { modelDraft = modelId }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }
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
                modifier = Modifier.weight(1f).testTag("gemini_save_key_button")
            ) {
                Text(if (isFa) "ذخیره کلید" else "Save Key", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onTestKey(keyDraft, modelDraft) },
                enabled = keyDraft.isNotBlank() && !isTesting,
                shape = CircleShape,
                modifier = Modifier.weight(1f).testTag("gemini_test_key_button")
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

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = onOpenAssistant,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().testTag("gemini_open_assistant_from_settings")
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
}
