package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.LedgerEventType
import com.example.data.model.SharedTimeLedgerEvent
import com.example.data.model.TimeExtensionRequest
import com.example.data.model.TimeRequestStatus
import com.example.domain.TimeGovernanceEngine
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeRequestsAndLedgerSheet(
    requests: List<TimeExtensionRequest>,
    ledgerEvents: List<SharedTimeLedgerEvent>,
    isManager: Boolean,
    currentUserUid: String,
    isFa: Boolean,
    isBusy: Boolean,
    statusMessage: String?,
    onSubmitRequest: (minutes: Long, reason: String) -> Unit,
    onApproveRequest: (TimeExtensionRequest, String) -> Unit,
    onRejectRequest: (TimeExtensionRequest, String) -> Unit,
    onCancelRequest: (TimeExtensionRequest) -> Unit,
    onLoadMoreLedger: () -> Unit,
    onDismiss: () -> Unit,
    onPostCorrection: (SharedTimeLedgerEvent, Long, String) -> Unit = { _, _, _ -> }
) {
    val tokens = LocalGlassTokens.current
    val dispatchHaptic = rememberHapticDispatcher()
    var showLedgerTab by remember { mutableStateOf(false) }
    var selectedMinutes by remember { mutableLongStateOf(15L) }
    var customInput by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var ledgerQuery by remember { mutableStateOf("") }
    var ledgerTypeFilter by remember { mutableStateOf<LedgerEventType?>(null) }
    var expandedEventId by remember { mutableStateOf<String?>(null) }
    var pendingDecision by remember { mutableStateOf<Pair<TimeExtensionRequest, Boolean>?>(null) }
    var correctionTarget by remember { mutableStateOf<SharedTimeLedgerEvent?>(null) }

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
            // Segmented header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showLedgerTab,
                    onClick = {
                        if (showLedgerTab) dispatchHaptic(HapticEvent.SELECTION, null)
                        showLedgerTab = false
                    },
                    label = { Text(if (isFa) "درخواست زمان اضافه" else "Time Requests") },
                    leadingIcon = { Icon(Icons.Rounded.AddAlarm, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f).testTag("gov_tab_requests")
                )
                FilterChip(
                    selected = showLedgerTab,
                    onClick = {
                        if (!showLedgerTab) dispatchHaptic(HapticEvent.SELECTION, null)
                        showLedgerTab = true
                    },
                    label = { Text(if (isFa) "تاریخچه زمان" else "Time Ledger") },
                    leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f).testTag("gov_tab_ledger")
                )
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

            if (!showLedgerTab) {
                // Request composer (presets 10/15/30m + custom up to 120m)
                Surface(
                    shape = RoundedCornerShape(FocusRadius.lg),
                    color = tokens.tileSurface,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isFa) "ثبت درخواست زمان اضافه (حداکثر ۱۲۰ دقیقه)" else "Request Extra Time (max 120 min)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TimeGovernanceEngine.PRESET_MINUTES.forEach { preset ->
                                val selected = customInput.isBlank() && selectedMinutes == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        dispatchHaptic(HapticEvent.SELECTION, null)
                                        selectedMinutes = preset
                                        customInput = ""
                                        validationError = null
                                    },
                                    label = { Text(if (isFa) "$preset دقیقه" else "${preset}m") },
                                    modifier = Modifier.weight(1f).testTag("req_preset_$preset")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customInput,
                            onValueChange = { raw ->
                                customInput = raw.filter { it.isDigit() }.take(3)
                                validationError = null
                            },
                            label = { Text(if (isFa) "مدت دلخواه (۱ تا ۱۲۰ دقیقه)" else "Custom minutes (1–120)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("req_custom_minutes")
                        )
                        OutlinedTextField(
                            value = reason,
                            onValueChange = {
                                reason = it.take(TimeGovernanceEngine.MAX_REASON_LENGTH)
                                validationError = null
                            },
                            label = { Text(if (isFa) "دلیل کوتاه (اختیاری)" else "Short reason (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("req_reason_input")
                        )
                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.danger
                            )
                        }
                        Button(
                            enabled = !isBusy,
                            onClick = {
                                val mins = if (customInput.isNotBlank()) customInput.toLongOrNull() ?: 0L else selectedMinutes
                                when (val v = TimeGovernanceEngine.validateRequestInput(mins, reason)) {
                                    is TimeGovernanceEngine.RequestValidation.Invalid -> {
                                        dispatchHaptic(HapticEvent.ERROR, null)
                                        validationError = if (isFa) v.messageFa else v.messageEn
                                    }
                                    TimeGovernanceEngine.RequestValidation.Valid -> {
                                        dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                                        onSubmitRequest(mins, reason)
                                        reason = ""
                                        customInput = ""
                                    }
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("req_submit_btn")
                        ) {
                            Text(if (isFa) "ارسال درخواست" else "Send Request", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Requests list
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (requests.isEmpty()) {
                        item(contentType = "empty") {
                            Text(
                                text = if (isFa) "هنوز درخواستی ثبت نشده است." else "No time requests yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(items = requests, key = { it.id }, contentType = { "time_request_row" }) { req ->
                            val effectiveStatus = TimeGovernanceEngine.resolveEffectiveStatus(req, System.currentTimeMillis())
                            val badgeColor = when (effectiveStatus) {
                                TimeRequestStatus.APPROVED -> tokens.online
                                TimeRequestStatus.REJECTED, TimeRequestStatus.EXPIRED -> tokens.danger
                                TimeRequestStatus.CANCELLED -> tokens.textSecondary
                                TimeRequestStatus.PENDING -> tokens.warning
                            }
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.md),
                                color = tokens.tileSurface,
                                border = BorderStroke(1.dp, tokens.glassBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isFa) "+${req.requestedMinutes} دقیقه • ${req.requesterDeviceName.ifBlank { "دستگاه" }}"
                                            else "+${req.requestedMinutes}m • ${req.requesterDeviceName.ifBlank { "Device" }}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = effectiveStatus.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (req.reason.isNotBlank()) {
                                        Text(
                                            text = req.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                    Text(
                                        text = CrossDeviceEngine.formatRelativeLastSeen(req.createdAtEpochMs, System.currentTimeMillis(), isFa),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary
                                    )
                                    if (effectiveStatus == TimeRequestStatus.PENDING) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isManager) {
                                                Button(
                                                    onClick = {
                                                        dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                                                        pendingDecision = req to true
                                                    },
                                                    enabled = !isBusy,
                                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.online),
                                                    modifier = Modifier.weight(1f).height(48.dp).testTag("req_approve_${req.id}")
                                                ) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(if (isFa) "تأیید" else "Approve")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        dispatchHaptic(HapticEvent.WARNING, null)
                                                        pendingDecision = req to false
                                                    },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.weight(1f).height(48.dp).testTag("req_reject_${req.id}")
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(if (isFa) "رد" else "Reject")
                                                }
                                            } else if (req.requesterUid == currentUserUid) {
                                                TextButton(
                                                    onClick = {
                                                        dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                                        onCancelRequest(req)
                                                    },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.height(48.dp).testTag("req_cancel_${req.id}")
                                                ) {
                                                    Text(if (isFa) "لغو درخواست" else "Cancel request", color = tokens.danger)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Ledger search + type filter chips
                OutlinedTextField(
                    value = ledgerQuery,
                    onValueChange = { ledgerQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text(if (isFa) "جستجو در تاریخچه زمان" else "Search time ledger") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ledger_search_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = ledgerTypeFilter == null,
                        onClick = {
                            dispatchHaptic(HapticEvent.SELECTION, null)
                            ledgerTypeFilter = null
                        },
                        label = { Text(if (isFa) "همه" else "All") }
                    )
                    listOf(
                        LedgerEventType.REQUEST_APPROVED,
                        LedgerEventType.TIME_GRANTED,
                        LedgerEventType.TIME_CORRECTION,
                        LedgerEventType.PROFILE_APPLIED,
                        LedgerEventType.POLICY_CHANGED,
                        LedgerEventType.BACKUP_RESTORED
                    ).forEach { type ->
                        FilterChip(
                            selected = ledgerTypeFilter == type,
                            onClick = {
                                dispatchHaptic(HapticEvent.SELECTION, null)
                                ledgerTypeFilter = if (ledgerTypeFilter == type) null else type
                            },
                            label = { Text(if (isFa) type.labelFa else type.labelEn) }
                        )
                    }
                }

                val filtered = remember(ledgerEvents, ledgerQuery, ledgerTypeFilter) {
                    TimeGovernanceEngine.filterAndPaginateLedger(
                        events = ledgerEvents,
                        filter = TimeGovernanceEngine.LedgerFilter(
                            eventTypes = if (ledgerTypeFilter != null) setOf(ledgerTypeFilter!!) else emptySet(),
                            searchQuery = ledgerQuery
                        ),
                        pageSize = 60
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filtered.items.isEmpty()) {
                        item(contentType = "empty") {
                            Text(
                                text = if (isFa) "رویدادی با این فیلتر یافت نشد." else "No matching ledger entries.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(items = filtered.items, key = { it.id }, contentType = { "ledger_row" }) { evt ->
                            val type = LedgerEventType.fromRaw(evt.eventType)
                            val expanded = expandedEventId == evt.id
                            val deltaColor = when {
                                evt.deltaMinutes > 0L -> tokens.online
                                evt.deltaMinutes < 0L -> tokens.danger
                                else -> tokens.textSecondary
                            }
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.md),
                                color = tokens.tileSurface,
                                border = BorderStroke(1.dp, tokens.glassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedEventId = if (expanded) null else evt.id }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isFa) type.labelFa else type.labelEn,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (evt.deltaMinutes > 0L) "+${evt.deltaMinutes}m" else "${evt.deltaMinutes}m",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = deltaColor
                                        )
                                    }
                                    Text(
                                        text = "${evt.actorDeviceName.ifBlank { evt.actorRole }} • ${CrossDeviceEngine.formatRelativeLastSeen(evt.eventEpochMs, System.currentTimeMillis(), isFa)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary
                                    )
                                    AnimatedVisibility(visible = expanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
                                            Text(
                                                text = if (isFa) "تراز قبل: ${evt.previousBalanceMinutes}د ← تراز بعد: ${evt.newBalanceMinutes}د"
                                                else "Before: ${evt.previousBalanceMinutes}m → After: ${evt.newBalanceMinutes}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textPrimary
                                            )
                                            if (evt.reason.isNotBlank()) {
                                                Text(
                                                    text = evt.reason,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.textSecondary
                                                )
                                            }
                                            Text(
                                                text = if (isFa) "شناسه تراکنش: ${evt.transactionId.ifBlank { evt.id }}"
                                                else "Tx: ${evt.transactionId.ifBlank { evt.id }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textSecondary
                                            )
                                            if (evt.correctionOfEventId.isNotBlank()) {
                                                Text(
                                                    text = if (isFa) "اصلاحیه رویداد: ${evt.correctionOfEventId}"
                                                    else "Correction of: ${evt.correctionOfEventId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.warning
                                                )
                                            }
                                            if (isManager) {
                                                TextButton(
                                                    onClick = {
                                                        dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                                        correctionTarget = evt
                                                    },
                                                    modifier = Modifier.height(48.dp).testTag("ledger_correct_${evt.id}")
                                                ) {
                                                    Text(
                                                        text = if (isFa) "ثبت اصلاحیه جبرانی" else "Post Compensating Correction",
                                                        color = tokens.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item(contentType = "load_more") {
                            OutlinedButton(
                                onClick = {
                                    dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                    onLoadMoreLedger()
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ledger_load_more_btn")
                            ) {
                                Text(if (isFa) "بارگذاری موارد قدیمی‌تر" else "Load older entries")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    // Manager Approve/Reject decision note dialog
    pendingDecision?.let { (req, approve) ->
        var note by remember(req.id, approve) { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDecision = null },
            containerColor = tokens.glassSurface,
            title = {
                Text(
                    if (approve) {
                        if (isFa) "تأیید +${req.requestedMinutes} دقیقه" else "Approve +${req.requestedMinutes}m"
                    } else {
                        if (isFa) "رد درخواست زمان اضافه" else "Reject Time Request"
                    }
                )
            },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text(if (isFa) "یادداشت مدیر (اختیاری)" else "Manager note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("req_decision_note_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (approve) onApproveRequest(req, note.trim())
                        else onRejectRequest(req, note.trim())
                        pendingDecision = null
                    },
                    modifier = Modifier.testTag("req_decision_confirm_btn")
                ) {
                    Text(if (approve) (if (isFa) "تأیید نهایی" else "Approve") else (if (isFa) "ثبت رد" else "Reject"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDecision = null }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }

    // Immutable Ledger Compensating Correction Dialog (Manager only)
    correctionTarget?.let { target ->
        var deltaText by remember(target.id) { mutableStateOf("") }
        var corrReason by remember(target.id) { mutableStateOf("") }
        var corrError by remember(target.id) { mutableStateOf<String?>(null) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { correctionTarget = null },
            containerColor = tokens.glassSurface,
            title = {
                Text(if (isFa) "ثبت اصلاحیه جبرانی" else "Post Compensating Correction")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isFa) "رکورد اصلی حذف یا تغییر داده نمی‌شود؛ یک رویداد جبرانی جدید ثبت می‌شود."
                        else "Original entry remains immutable; a linked correction entry is appended.",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = deltaText,
                        onValueChange = { raw ->
                            deltaText = raw.filter { it.isDigit() || it == '-' }.take(5)
                            corrError = null
                        },
                        label = { Text(if (isFa) "مقدار تعدیل به دقیقه (مثلاً 15 یا -10)" else "Delta minutes (e.g. 15 or -10)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ledger_corr_delta_input")
                    )
                    OutlinedTextField(
                        value = corrReason,
                        onValueChange = {
                            corrReason = it.take(TimeGovernanceEngine.MAX_REASON_LENGTH)
                            corrError = null
                        },
                        label = { Text(if (isFa) "دلیل اصلاحیه (اجباری)" else "Correction reason (required)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ledger_corr_reason_input")
                    )
                    if (corrError != null) {
                        Text(corrError!!, style = MaterialTheme.typography.labelSmall, color = tokens.danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val delta = deltaText.toLongOrNull() ?: 0L
                        when {
                            delta == 0L -> {
                                dispatchHaptic(HapticEvent.ERROR, null)
                                corrError = if (isFa) "مقدار تعدیل باید غیرصفر باشد." else "Delta must be non-zero."
                            }
                            corrReason.trim().isEmpty() -> {
                                dispatchHaptic(HapticEvent.ERROR, null)
                                corrError = if (isFa) "دلیل اصلاحیه الزامی است." else "Reason is required."
                            }
                            else -> {
                                onPostCorrection(target, delta, corrReason.trim())
                                correctionTarget = null
                            }
                        }
                    },
                    modifier = Modifier.testTag("ledger_corr_confirm_btn")
                ) {
                    Text(if (isFa) "ثبت اصلاحیه" else "Post")
                }
            },
            dismissButton = {
                TextButton(onClick = { correctionTarget = null }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }
}
