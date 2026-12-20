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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import com.example.ai.AiChatMessage
import com.example.ai.PendingAiAction
import com.example.data.model.AppLanguage
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens

@Composable
fun GeminiAssistantScreen(
    messages: List<AiChatMessage>,
    isBusy: Boolean,
    hasApiKey: Boolean,
    canUndoLastBatch: Boolean,
    onSendMessage: (String) -> Unit,
    onConfirmActions: (messageId: String, selectedIds: Set<String>) -> Unit,
    onUndoLastBatch: () -> Unit,
    onOpenApiKeySettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    var input by remember { mutableStateOf("") }

    val quickPrompts = remember(isFa) {
        if (isFa) listOf(
            "اینستاگرام و یوتیوب رو روزی ۳۰ دقیقه کن",
            "حالت خواب از ۲۳ تا ۰۷ با مزاحم نشوید روشن کن",
            "یک جلسه تمرکز ۴۵ دقیقه‌ای سخت‌گیرانه شروع کن",
            "دستگاه کودک را قفل کن",
            "حالت شب را فعال کن"
        ) else listOf(
            "Limit Instagram and YouTube to 30 min/day",
            "Enable bedtime 23:00 to 07:00 with DND",
            "Start a 45-min strict focus session",
            "Lock the child device now",
            "Switch to dark theme"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .imePadding()
    ) {
        FocusSecondaryTopBar(
            title = if (isFa) "دستیار هوشمند جمینای" else "Gemini Control",
            onBack = onBack,
            actions = {
                if (canUndoLastBatch) {
                    IconButton(
                        onClick = onUndoLastBatch,
                        modifier = Modifier.testTag("ai_undo_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = if (isFa) "بازگردانی آخرین تغییر" else "Undo last change",
                            tint = tokens.warning
                        )
                    }
                }
                IconButton(
                    onClick = onOpenApiKeySettings,
                    modifier = Modifier.testTag("ai_open_key_settings")
                ) {
                    Icon(
                        Icons.Rounded.Key,
                        contentDescription = if (isFa) "کلید API جمینای" else "Gemini API key",
                        tint = if (hasApiKey) tokens.online else tokens.danger
                    )
                }
            }
        )

        if (!hasApiKey) {
            Surface(
                shape = RoundedCornerShape(FocusRadius.lg),
                color = tokens.warning.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clickable(onClick = onOpenApiKeySettings)
                    .testTag("ai_missing_key_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = tokens.warning)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFa) "کلید API جمینای تنظیم نشده است" else "Gemini API key required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (isFa) "برای مدیریت کامل برنامه با تایید شما، اینجا بزنید و کلید را وارد کنید."
                            else "Tap here to add your key and enable confirmed full-app control.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.xl),
                        color = tokens.glassSurface,
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(tokens.primarySoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(26.dp))
                            }
                            Text(
                                text = if (isFa) "مدیریت کامل برنامه با دستور فارسی" else "Full App Control via AI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (isFa) "هر تغییری که جمینای پیشنهاد دهد ابتدا به شکل لیست دقیق نمایش داده می‌شود و فقط پس از تایید شما اجرا خواهد شد."
                                else "Every change Gemini proposes is previewed first and runs only after your confirmation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                AiMessageBubble(
                    message = msg,
                    isFa = isFa,
                    onConfirmActions = { ids -> onConfirmActions(msg.id, ids) }
                )
            }

            if (isBusy) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primary)
                        Text(
                            text = if (isFa) "جمینای در حال آماده‌سازی پیش‌نمایش تغییرات..." else "Gemini is preparing action preview...",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }

        // Quick prompt chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEach { prompt ->
                Surface(
                    shape = CircleShape,
                    color = tokens.tileSurface,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !isBusy) { onSendMessage(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = tokens.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.glassSurface)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = {
                    Text(
                        text = if (isFa) "مثلاً: یوتیوب رو روزی ۳۰ دقیقه کن..." else "Ask Gemini to manage rules, focus, devices...",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(FocusRadius.lg),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input")
            )
            Surface(
                shape = CircleShape,
                color = if (input.isNotBlank() && !isBusy) tokens.primary else tokens.tileSurface,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = input.isNotBlank() && !isBusy) {
                        val text = input.trim()
                        input = ""
                        onSendMessage(text)
                    }
                    .testTag("ai_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = if (isFa) "ارسال" else "Send",
                        tint = if (input.isNotBlank() && !isBusy) MaterialTheme.colorScheme.onPrimary else tokens.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AiMessageBubble(
    message: AiChatMessage,
    isFa: Boolean,
    onConfirmActions: (Set<String>) -> Unit
) {
    val tokens = LocalGlassTokens.current
    var checkedIds by remember(message.id, message.actions) {
        mutableStateOf(message.actions.filter { it.selected }.map { it.id }.toSet())
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(FocusRadius.lg),
            color = when {
                message.isUser -> tokens.primary
                message.isError -> tokens.danger.copy(alpha = 0.14f)
                else -> tokens.glassSurface
            },
            border = if (message.isUser) null else BorderStroke(
                1.dp,
                if (message.isError) tokens.danger.copy(alpha = 0.4f) else tokens.glassBorder
            ),
            modifier = Modifier.fillMaxWidth(if (message.isUser) 0.84f else 1f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isUser) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary
                )

                if (message.actions.isNotEmpty()) {
                    HorizontalDivider(color = tokens.divider)
                    Text(
                        text = if (message.applied) {
                            if (isFa) "تغییرات تایید و اجرا شدند" else "Changes confirmed & applied"
                        } else {
                            if (isFa) "پیش‌نمایش تغییرات پیشنهادی (انتخاب کنید و تایید بزنید):" else "Preview proposed actions (select & confirm):"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (message.applied) tokens.online else tokens.primary
                    )

                    message.actions.forEach { action: PendingAiAction ->
                        val isChecked = action.id in checkedIds
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.sm),
                            color = tokens.tileSurface,
                            border = BorderStroke(
                                1.dp,
                                if (action.isSensitive) tokens.warning.copy(alpha = 0.45f) else tokens.divider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FocusRadius.sm))
                                .clickable(enabled = !message.applied) {
                                    checkedIds = if (isChecked) checkedIds - action.id else checkedIds + action.id
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (message.applied) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = tokens.online,
                                        modifier = Modifier.padding(horizontal = 10.dp).size(20.dp)
                                    )
                                } else {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { c ->
                                            checkedIds = if (c) checkedIds + action.id else checkedIds - action.id
                                        }
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = action.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        if (action.isSensitive) {
                                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    if (action.description.isNotBlank()) {
                                        Text(
                                            text = action.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!message.applied) {
                        Button(
                            onClick = { onConfirmActions(checkedIds) },
                            enabled = checkedIds.isNotEmpty(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_confirm_apply_button")
                        ) {
                            Text(
                                text = if (isFa) "تایید و اعمال ${checkedIds.size} تغییر" else "Confirm & apply ${checkedIds.size} action(s)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
