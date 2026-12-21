package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ai.AiChatMessage
import com.example.ai.AiChatSession
import com.example.ai.GeminiAgentController
import com.example.ai.GeminiModelInfo
import com.example.ai.PendingAiAction
import com.example.data.model.AppLanguage
import com.example.ui.components.AiUiBlockRenderer
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.components.GeminiChatHistorySheet
import com.example.ui.components.GeminiModelPickerSheet
import com.example.ui.components.livePulse
import com.example.ui.components.staggeredEntrance
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalMotionTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Ultra-advanced Gemini Generative UI Studio inside Focus:
 * - Native interactive UI widgets (stat rows, animated bar charts, live sliders, rule previews, choice chips, banners)
 * - Quick model switcher pill with live Google API catalog + online Google Search recommendations
 * - Persistent multi-chat history sheet, New Chat, Copy & Regenerate actions
 * - Collapsible Thinking trace accordion & smooth typewriter response reveal
 * - Zero-permission Photo Picker image attach + on-device Voice dictation composer
 */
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
    activeModel: String = GeminiAgentController.DEFAULT_MODEL,
    availableModels: List<GeminiModelInfo> = GeminiAgentController.FALLBACK_MODELS,
    isLoadingModels: Boolean = false,
    modelsError: String? = null,
    isSearchingOnline: Boolean = false,
    chatSessions: List<AiChatSession> = emptyList(),
    activeSessionId: String = "",
    onSelectModel: (String) -> Unit = {},
    onRefreshModels: () -> Unit = {},
    onSearchOnlineModels: () -> Unit = {},
    onSendMultimodal: ((text: String, uri: String?, base64: String?) -> Unit)? = null,
    onConfirmActionsWithOverrides: ((messageId: String, selectedIds: Set<String>, overrides: Map<Int, Map<String, String>>) -> Unit)? = null,
    onRegenerateMessage: ((messageId: String) -> Unit)? = null,
    onNewChat: () -> Unit = {},
    onSelectSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var showModelSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImageBase64 by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingImageUri = uri
            scope.launch {
                pendingImageBase64 = encodeImageUriToBase64(context, uri)
            }
        }
    }

    // On-device speech-to-text dictation (graceful fallback if unavailable)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                input = if (input.isBlank()) spoken else "$input $spoken"
            }
        }
    }

    LaunchedEffect(messages.size, isBusy) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    val quickPrompts = remember(isFa) {
        if (isFa) listOf(
            "گزارش امروز را با نمودار و کارت آمار بساز",
            "اینستاگرام و یوتیوب را با اسلایدر محدودیت تنظیم کن",
            "حالت خواب ۲۳ تا ۰۷ با مزاحم نشوید روشن کن",
            "یک جلسه تمرکز ۴۵ دقیقه‌ای سخت‌گیرانه بساز",
            "دستگاه‌های متصل را بررسی و پیشنهاد بده"
        ) else listOf(
            "Show today's usage with a chart and stat cards",
            "Limit Instagram & YouTube with interactive sliders",
            "Enable bedtime 23:00 to 07:00 with DND",
            "Start a 45-min strict focus session",
            "Review linked devices and suggest rules"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .imePadding()
    ) {
        FocusSecondaryTopBar(
            title = if (isFa) "استودیو جمینای" else "Gemini Studio",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.testTag("ai_history_button")
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = if (isFa) "تاریخچه چت" else "Chat history",
                        tint = tokens.textPrimary
                    )
                }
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

        // Active Model Quick Switcher Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.tileSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { showModelSheet = true }
                    .testTag("ai_quick_model_switcher")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .livePulse(enabled = hasApiKey)
                            .clip(CircleShape)
                            .background(if (hasApiKey) tokens.online else tokens.warning)
                    )
                    Text(
                        text = activeModel.ifBlank { GeminiAgentController.DEFAULT_MODEL },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = tokens.primarySoft,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        showModelSheet = true
                        onSearchOnlineModels()
                    }
                    .testTag("ai_online_recommended_chip")
            ) {
                Text(
                    text = if (isFa) "پیشنهادی آنلاین" else "Online Picks",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        if (!hasApiKey) {
            Surface(
                shape = RoundedCornerShape(FocusRadius.lg),
                color = tokens.warning.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onOpenApiKeySettings)
                    .testTag("ai_missing_key_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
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
                            text = if (isFa) "برای ساخت ویجت‌های تعاملی و مدیریت کامل برنامه، کلید خود را ثبت کنید."
                            else "Tap to add your key and unlock interactive UI & control.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredEntrance(0)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(tokens.primarySoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = if (isFa) "چت هوشمند با ساخت رابط کاربری زنده" else "Generative UI Chat Studio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (isFa) "جمینای پاسخ‌ها را با نمودار، کارت آمار، اسلایدر تعاملی و پیش‌نمایش دقیق قانون می‌سازد. می‌توانید تصویر بفرستید، با ویس فرمان دهید و همه‌چیز را قبل از اجرا ویرایش کنید."
                                else "Gemini builds interactive charts, stat cards, live sliders & rule previews right in chat. Attach images, dictate by voice, and tweak every action before applying.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }

            itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                val isNewestAi = !msg.isUser && idx == messages.lastIndex
                AiStudioMessageBubble(
                    message = msg,
                    isFa = isFa,
                    animateTypewriter = isNewestAi && !msg.isError,
                    onChipPrompt = { prompt ->
                        if (onSendMultimodal != null) onSendMultimodal(prompt, null, null)
                        else onSendMessage(prompt)
                    },
                    onRegenerate = onRegenerateMessage?.let { cb -> { cb(msg.id) } },
                    onConfirmActions = { ids, overrides ->
                        if (onConfirmActionsWithOverrides != null) {
                            onConfirmActionsWithOverrides(msg.id, ids, overrides)
                        } else {
                            onConfirmActions(msg.id, ids)
                        }
                    }
                )
            }

            if (isBusy) {
                item {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.lg),
                        color = tokens.tileSurface,
                        border = BorderStroke(1.dp, tokens.glassBorder)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.primary
                            )
                            Text(
                                text = if (isFa) "در حال تفکر و ساخت ویجت‌های تعاملی..." else "Thinking & building interactive UI...",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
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
                        .clickable(enabled = !isBusy) {
                            if (onSendMultimodal != null) onSendMultimodal(prompt, null, null)
                            else onSendMessage(prompt)
                        }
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

        // Attached image preview strip
        AnimatedVisibility(visible = pendingImageUri != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.glassSurface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AsyncImage(
                    model = pendingImageUri,
                    contentDescription = if (isFa) "تصویر پیوست" else "Attached image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(FocusRadius.sm))
                )
                Text(
                    text = if (isFa) "تصویر آماده ارسال به جمینای" else "Image ready for Gemini analysis",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    pendingImageUri = null
                    pendingImageBase64 = null
                }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = if (isFa) "حذف تصویر" else "Remove image",
                        tint = tokens.textSecondary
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
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("ai_attach_image_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = if (isFa) "پیوست تصویر" else "Attach photo",
                    tint = if (pendingImageUri != null) tokens.primary else tokens.textSecondary
                )
            }
            IconButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (isFa) "fa-IR" else "en-US")
                        putExtra(
                            RecognizerIntent.EXTRA_PROMPT,
                            if (isFa) "دستور خود را بگویید..." else "Speak your prompt..."
                        )
                    }
                    runCatching { voiceLauncher.launch(intent) }.onFailure {
                        Toast.makeText(
                            context,
                            if (isFa) "تشخیص صدا در این دستگاه در دسترس نیست" else "Voice input unavailable",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("ai_voice_input_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = if (isFa) "ورودی صوتی" else "Voice input",
                    tint = tokens.textSecondary
                )
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = {
                    Text(
                        text = if (isFa) "دستور یا درخواست UI..." else "Ask Gemini or build widgets...",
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
            val canSend = (input.isNotBlank() || pendingImageBase64 != null) && !isBusy
            Surface(
                shape = CircleShape,
                color = if (canSend) tokens.primary else tokens.tileSurface,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canSend) {
                        val text = input.trim()
                        val uriStr = pendingImageUri?.toString()
                        val b64 = pendingImageBase64
                        input = ""
                        pendingImageUri = null
                        pendingImageBase64 = null
                        if (onSendMultimodal != null) onSendMultimodal(text, uriStr, b64)
                        else onSendMessage(text)
                    }
                    .testTag("ai_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = if (isFa) "ارسال" else "Send",
                        tint = if (canSend) MaterialTheme.colorScheme.onPrimary else tokens.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showModelSheet) {
        GeminiModelPickerSheet(
            models = availableModels,
            selectedModelId = activeModel,
            isLoading = isLoadingModels,
            errorMessage = modelsError,
            hasApiKey = hasApiKey,
            isFa = isFa,
            onRefresh = onRefreshModels,
            onSelectModel = { picked ->
                onSelectModel(picked)
                showModelSheet = false
            },
            onDismiss = { showModelSheet = false },
            isSearchingOnline = isSearchingOnline,
            onSearchOnlineRecommended = onSearchOnlineModels
        )
    }

    if (showHistorySheet) {
        GeminiChatHistorySheet(
            sessions = chatSessions,
            activeSessionId = activeSessionId,
            isFa = isFa,
            onNewChat = onNewChat,
            onSelectSession = onSelectSession,
            onDeleteSession = onDeleteSession,
            onDismiss = { showHistorySheet = false }
        )
    }
}

@Composable
private fun AiStudioMessageBubble(
    message: AiChatMessage,
    isFa: Boolean,
    animateTypewriter: Boolean,
    onChipPrompt: (String) -> Unit,
    onRegenerate: (() -> Unit)?,
    onConfirmActions: (Set<String>, Map<Int, Map<String, String>>) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val tier = LocalMotionTier.current

    var checkedIds by remember(message.id, message.actions) {
        mutableStateOf(message.actions.filter { it.selected }.map { it.id }.toSet())
    }
    var sliderOverrides by remember(message.id) { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var actionOverrides by remember(message.id) { mutableStateOf<Map<Int, Map<String, String>>>(emptyMap()) }
    var thinkingExpanded by remember(message.id) { mutableStateOf(false) }

    // Smooth GPU-light typewriter reveal for the newest AI answer
    var displayedText by remember(message.id, message.text, animateTypewriter) {
        mutableStateOf(if (animateTypewriter && tier.allowsCounters && message.text.length > 4) "" else message.text)
    }
    LaunchedEffect(message.id, message.text, animateTypewriter, tier) {
        if (!animateTypewriter || !tier.allowsCounters || message.text.length <= 4) {
            displayedText = message.text
            return@LaunchedEffect
        }
        val step = if (message.text.length > 140) 5 else 2
        var pos = 0
        while (pos < message.text.length) {
            pos = (pos + step).coerceAtMost(message.text.length)
            displayedText = message.text.substring(0, pos)
            delay(14L)
        }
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
                if (!message.attachmentUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(message.attachmentUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(FocusRadius.md))
                    )
                }

                // Collapsible Thinking Trace accordion
                if (!message.isUser && message.thinkingText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.md),
                        color = tokens.tileSurface,
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FocusRadius.md))
                            .clickable { thinkingExpanded = !thinkingExpanded }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Psychology,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isFa) "روند تفکر جمینای" else "Gemini Thinking",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accent
                                    )
                                }
                                Icon(
                                    imageVector = if (thinkingExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = thinkingExpanded) {
                                Text(
                                    text = message.thinkingText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = displayedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isUser) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary
                )

                // Render native interactive Generative UI blocks
                if (!message.isUser && message.uiBlocks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        message.uiBlocks.forEach { block ->
                            AiUiBlockRenderer(
                                block = block,
                                sliderOverrides = sliderOverrides,
                                isApplied = message.applied,
                                onSliderChange = { blockId, actionIndex, paramKey, newVal ->
                                    sliderOverrides = sliderOverrides + (blockId to newVal)
                                    val prev = actionOverrides[actionIndex].orEmpty()
                                    actionOverrides = actionOverrides + (
                                        actionIndex to (prev + (paramKey to newVal.roundToInt().toString()))
                                        )
                                },
                                onChipClick = onChipPrompt
                            )
                        }
                    }
                }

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

                    message.actions.forEachIndexed { idx, action: PendingAiAction ->
                        val isChecked = action.id in checkedIds
                        val overridden = actionOverrides[idx]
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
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
                                    if (!overridden.isNullOrEmpty() && !message.applied) {
                                        val summary = overridden.entries.joinToString(" • ") { "${it.key}=${it.value}" }
                                        Text(
                                            text = if (isFa) "ویرایش‌شده: $summary" else "Tweaked: $summary",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!message.applied) {
                        Button(
                            onClick = { onConfirmActions(checkedIds, actionOverrides) },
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

                // Message utility row (Model badge + Copy + Regenerate)
                if (!message.isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = message.modelUsed.ifBlank { "" },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.text))
                                    Toast.makeText(
                                        context,
                                        if (isFa) "متن کپی شد" else "Copied",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = if (isFa) "کپی پیام" else "Copy message",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (onRegenerate != null) {
                                IconButton(onClick = onRegenerate) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = if (isFa) "تولید مجدد" else "Regenerate",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun encodeImageUriToBase64(context: android.content.Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return@use null
                val maxDim = 960
                val scale = if (raw.width > maxDim || raw.height > maxDim) {
                    maxDim.toFloat() / maxOf(raw.width, raw.height).toFloat()
                } else 1f
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        raw,
                        (raw.width * scale).roundToInt().coerceAtLeast(1),
                        (raw.height * scale).roundToInt().coerceAtLeast(1),
                        true
                    )
                } else raw
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
        }.getOrNull()
    }
