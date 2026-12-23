package com.example.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.PairingTokenRecord
import com.example.data.model.SyncedDeviceApp
import com.example.ui.components.FocusIconBadge
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.QrCameraScanner
import com.example.ui.components.QrCodeCard
import com.example.ui.components.SensitiveScreenGuard
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay

/**
 * Generates & displays a live 5-minute single-use QR code + 6-digit invite token.
 */
@Composable
fun InviteDeviceDialog(
    token: PairingTokenRecord?,
    isBusy: Boolean,
    errorText: String?,
    isFa: Boolean,
    onGenerateInvite: (DeviceRole) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    SensitiveScreenGuard()
    var selectedRole by remember { mutableStateOf(DeviceRole.MEMBER) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(selectedRole) {
        onGenerateInvite(selectedRole)
    }
    LaunchedEffect(token?.code) {
        while (token != null) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val remainingMs = remember(token, nowMs) {
        if (token == null) 0L else (token.expiresAtEpochMs - nowMs).coerceAtLeast(0L)
    }
    val remainingSec = remainingMs / 1000L
    val progress = (remainingMs.toFloat() / CrossDeviceEngine.PAIRING_TTL_MS.toFloat()).coerceIn(0f, 1f)
    val expired = token != null && remainingMs == 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(FocusRadius.hero),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "دعوت دستگاه جدید" else "Invite New Device",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = if (isFa) "بستن" else "Close")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Role selector pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedRole == DeviceRole.MEMBER,
                        onClick = { selectedRole = DeviceRole.MEMBER },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            selectedContainerColor = tokens.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("invite_role_member"),
                        label = {
                            Text(
                                text = if (isFa) "عضو / فرزند" else "Member",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    )
                    FilterChip(
                        selected = selectedRole == DeviceRole.MANAGER,
                        onClick = { selectedRole = DeviceRole.MANAGER },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            selectedContainerColor = tokens.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("invite_role_manager"),
                        label = {
                            Text(
                                text = if (isFa) "مدیر / والد" else "Manager",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    )
                }

                when {
                    isBusy -> {
                        Box(modifier = Modifier.height(210.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = tokens.primary)
                        }
                    }
                    errorText != null -> {
                        Text(
                            text = errorText,
                            color = tokens.danger,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { onGenerateInvite(selectedRole) },
                            shape = RoundedCornerShape(FocusRadius.pill)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isFa) "تلاش مجدد" else "Retry")
                        }
                    }
                    token != null -> {
                        val qrUri = remember(token.code, token.tokenSecret) {
                            CrossDeviceEngine.buildPairingQrUri(token.code, token.tokenSecret)
                        }
                        QrCodeCard(
                            payload = qrUri,
                            size = 192.dp,
                            errorMessage = if (isFa) "ساخت تصویر QR ناموفق بود" else "QR render failed",
                            onRetry = { onGenerateInvite(selectedRole) }
                        )

                        val formattedCode = token.code.chunked(3).joinToString(" ")
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.pill),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .clip(RoundedCornerShape(FocusRadius.pill))
                                .clickable {
                                    clipboard.setText(AnnotatedString(token.code))
                                    Toast.makeText(
                                        context,
                                        if (isFa) "کد کپی شد" else "Code copied",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .testTag("invite_code_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = formattedCode,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 3.sp,
                                    color = if (expired) tokens.danger else tokens.textPrimary
                                )
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = if (isFa) "کپی کد" else "Copy code",
                                    tint = tokens.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(FocusRadius.md),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FocusRadius.md))
                                .clickable {
                                    clipboard.setText(AnnotatedString(token.tokenSecret))
                                    Toast.makeText(
                                        context,
                                        if (isFa) "رمز امنیتی کپی شد" else "Security secret copied",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .testTag("invite_secret_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isFa) "رمز امنیتی اتصال دستی (۲۵۶ بیت)" else "Manual pairing security secret (256-bit)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                                Text(
                                    text = token.tokenSecret.chunked(32).joinToString("\n"),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                    color = tokens.textPrimary,
                                    maxLines = 2
                                )
                                Text(
                                    text = if (isFa) "برای اتصال دستی، این رمز را همراه کد ۶ رقمی وارد کنید. برای کپی ضربه بزنید." else "Enter this secret with the six-digit code for manual pairing. Tap to copy.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = if (remainingSec < 60) tokens.warning else tokens.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        Text(
                            text = if (expired) {
                                if (isFa) "کد منقضی شد. کد جدید بسازید." else "Code expired. Generate a new one."
                            } else {
                                val mm = remainingSec / 60L
                                val ss = remainingSec % 60L
                                if (isFa) "اعتبار باقی‌مانده: %02d:%02d • یک‌بارمصرف".format(mm, ss)
                                else "Expires in %02d:%02d • Single-use".format(mm, ss)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (expired) tokens.danger else tokens.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = { onGenerateInvite(selectedRole) },
                enabled = !isBusy,
                shape = RoundedCornerShape(FocusRadius.pill),
                modifier = Modifier.testTag("regenerate_invite_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isFa) "کد جدید" else "New Code")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isFa) "بستن" else "Close")
            }
        }
    )
}

/**
 * Joins an existing household using live QR CameraX scan OR manual 6-digit code.
 */
@Composable
fun JoinHouseholdDialog(
    isBusy: Boolean,
    errorText: String?,
    isFa: Boolean,
    onClearError: () -> Unit,
    onJoin: (rawInput: String, deviceName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = QR, 1 = 6-digit code
    var codeInput by remember { mutableStateOf("") }
    var secretInput by remember { mutableStateOf("") }
    var deviceName by remember {
        mutableStateOf("${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "My Phone" })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(FocusRadius.hero),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (isFa) "اتصال به گروه / مدیر" else "Join Group / Manager",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = modeTab == 0,
                        onClick = {
                            modeTab = 0
                            onClearError()
                        },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            selectedContainerColor = tokens.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        leadingIcon = { Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (isFa) "اسکن QR" else "Scan QR") },
                        modifier = Modifier.weight(1f).testTag("join_tab_qr")
                    )
                    FilterChip(
                        selected = modeTab == 1,
                        onClick = {
                            modeTab = 1
                            onClearError()
                        },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            selectedContainerColor = tokens.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        leadingIcon = { Icon(Icons.Rounded.Dialpad, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (isFa) "کد ۶ رقمی" else "6-Digit Code") },
                        modifier = Modifier.weight(1f).testTag("join_tab_code")
                    )
                }

                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it.take(40) },
                    label = { Text(if (isFa) "نام این گوشی" else "This device name") },
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.pill),
                    modifier = Modifier.fillMaxWidth()
                )

                if (modeTab == 0) {
                    QrCameraScanner(
                        isFa = isFa,
                        onQrScanned = { raw ->
                            if (!isBusy) onJoin(raw, deviceName)
                        }
                    )
                } else {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it.filter { ch -> ch.isDigit() }.take(6)
                            onClearError()
                        },
                        label = { Text(if (isFa) "کد ۶ رقمی دعوت" else "6-digit invite code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(FocusRadius.pill),
                        modifier = Modifier.fillMaxWidth().testTag("join_code_input")
                    )
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = {
                            secretInput = it.filter { ch -> ch.isDigit() || ch.lowercaseChar() in 'a'..'f' }
                                .take(64)
                            onClearError()
                        },
                        label = { Text(if (isFa) "رمز امنیتی ۶۴ کاراکتری" else "64-character security secret") },
                        supportingText = {
                            Text(if (isFa) "این رمز را از سازنده دعوت دریافت کنید." else "Get this secret from the person who created the invite.")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        shape = RoundedCornerShape(FocusRadius.pill),
                        modifier = Modifier.fillMaxWidth().testTag("join_secret_input")
                    )
                }

                if (isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isFa) "در حال اتصال امن..." else "Pairing securely...")
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        color = tokens.danger,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (modeTab == 1) {
                Button(
                    onClick = { onJoin("$codeInput:$secretInput", deviceName) },
                    enabled = !isBusy && codeInput.length == 6 && secretInput.length == 64,
                    shape = RoundedCornerShape(FocusRadius.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                    modifier = Modifier.testTag("join_confirm_button")
                ) {
                    Text(if (isFa) "اتصال" else "Join")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isFa) "انصراف" else "Cancel")
            }
        }
    )
}

/**
 * Searchable real app picker synced from the target device (no raw package ID typing!).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteAppPickerSheet(
    targetDevice: DeviceRecord,
    apps: List<SyncedDeviceApp>,
    isFa: Boolean,
    onToggleBlock: (app: SyncedDeviceApp, block: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AppCategory?>(null) }

    val categories = remember(apps) {
        apps.map { AppCategory.fromRaw(it.category) }.distinct()
    }
    val filtered = remember(apps, searchQuery, selectedCategory) {
        apps.filter { app ->
            val matchCat = selectedCategory == null || app.category == selectedCategory?.name
            val q = searchQuery.trim().lowercase()
            val matchQ = q.isEmpty() ||
                app.appLabel.lowercase().contains(q) ||
                app.packageId.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isFa) "برنامه‌های ${targetDevice.deviceName}" else "Apps on ${targetDevice.deviceName}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text(if (isFa) "جستجوی برنامه..." else "Search app...") },
                singleLine = true,
                shape = RoundedCornerShape(FocusRadius.pill),
                modifier = Modifier.fillMaxWidth().testTag("remote_app_search_input")
            )

            if (categories.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        border = null,
                        label = { Text(if (isFa) "همه" else "All") }
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            shape = RoundedCornerShape(FocusRadius.pill),
                            border = null,
                            label = { Text(if (isFa) cat.labelFa else cat.labelEn) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (apps.isEmpty()) {
                            if (isFa) "هنوز لیست برنامه‌ها از این گوشی دریافت نشده است. یک‌بار برنامه را روی آن گوشی باز کنید."
                            else "App list hasn't synced from this device yet. Open the app on that device once."
                        } else {
                            if (isFa) "برنامه‌ای با این جستجو پیدا نشد." else "No matching apps found."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.packageId }) { app ->
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.lg),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    FocusIconBadge(
                                        icon = if (app.isBlocked) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                                        tint = if (app.isBlocked) tokens.danger else tokens.primary,
                                        size = 40.dp,
                                        iconSize = 20.dp,
                                        cornerRadius = 12.dp
                                    )
                                    Column {
                                        Text(
                                            text = app.appLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = if (app.todayMinutes > 0L) formatDuration(app.todayMinutes, strings)
                                            else (if (isFa) AppCategory.fromRaw(app.category).labelFa else AppCategory.fromRaw(app.category).labelEn),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textSecondary
                                        )
                                    }
                                }
                                FocusStatusBadge(
                                    text = if (app.isBlocked) {
                                        if (isFa) "رفع مسدودی" else "Unblock"
                                    } else {
                                        if (isFa) "مسدود" else "Block"
                                    },
                                    color = if (app.isBlocked) tokens.online else tokens.danger,
                                    onClick = { onToggleBlock(app, !app.isBlocked) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
