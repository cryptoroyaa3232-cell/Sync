package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.DeviceMode
import com.example.security.ParentPinManager
import com.example.ui.components.heroPopEntrance
import com.example.ui.components.staggeredEntrance
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay

/**
 * Clean, minimal single-column entry screen with smooth GPU staggered entrance
 * and animated role-specific form fields.
 */
@Composable
fun FamilyOnboardingScreen(
    onToggleLanguage: (AppLanguage) -> Unit,
    onComplete: (mode: DeviceMode, familyName: String, deviceName: String, pin: String) -> Unit,
    onRequestGoogleSignIn: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA

    var selectedMode by remember { mutableStateOf(DeviceMode.PARENT) }
    var familyName by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.tileSurface,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            onToggleLanguage(if (isFa) AppLanguage.EN else AppLanguage.FA)
                        }
                        .testTag("onboarding_lang_toggle")
                ) {
                    Text(
                        text = if (isFa) "EN" else "فارسی",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .heroPopEntrance(initialScale = 0.82f)
                    .size(64.dp)
                    .clip(RoundedCornerShape(FocusRadius.xl))
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = strings.appName,
                    tint = tokens.primary,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.staggeredEntrance(1)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isFa) "نقش این گوشی را برای شروع انتخاب کنید"
                else "Choose how you want to use this phone",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.staggeredEntrance(2)
            )

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactRoleTile(
                    icon = Icons.Rounded.AdminPanelSettings,
                    label = if (isFa) "والد" else "Parent",
                    accent = tokens.primary,
                    selected = selectedMode == DeviceMode.PARENT,
                    onClick = {
                        selectedMode = DeviceMode.PARENT
                        errorText = null
                    },
                    tag = "role_card_parent",
                    modifier = Modifier.weight(1f)
                )
                CompactRoleTile(
                    icon = Icons.Rounded.ChildCare,
                    label = if (isFa) "کودک" else "Child",
                    accent = tokens.warning,
                    selected = selectedMode == DeviceMode.CHILD,
                    onClick = {
                        selectedMode = DeviceMode.CHILD
                        errorText = null
                    },
                    tag = "role_card_child",
                    modifier = Modifier.weight(1f)
                )
                CompactRoleTile(
                    icon = Icons.Rounded.Person,
                    label = if (isFa) "شخصی" else "Personal",
                    accent = tokens.online,
                    selected = selectedMode == DeviceMode.PERSONAL,
                    onClick = {
                        selectedMode = DeviceMode.PERSONAL
                        errorText = null
                    },
                    tag = "role_card_personal",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            AnimatedContent(
                targetState = selectedMode,
                transitionSpec = {
                    fadeIn(tween(170, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(110))
                },
                label = "onboarding_role_hint"
            ) { mode ->
                val hintText = when (mode) {
                    DeviceMode.PARENT -> if (isFa) "فقط دستگاه کودک مدیریت می‌شود؛ روی گوشی شما محدودیتی اعمال نمی‌شود."
                    else "Manage child devices only; this phone stays unrestricted."
                    DeviceMode.CHILD -> if (isFa) "قوانین و محافظت ضدتقلب با رمز والد قفل می‌شوند."
                    else "Protected by time limits and a PIN-locked anti-cheat guard."
                    DeviceMode.PERSONAL -> if (isFa) "مدیریت زمان و تمرکز روی همین گوشی بدون نیاز به اتصال."
                    else "Track screen time and focus privately on this device."
                }
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                )
            }

            Spacer(Modifier.height(22.dp))

            Surface(
                shape = RoundedCornerShape(FocusRadius.xl),
                color = tokens.glassSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(4)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = {
                            Text(
                                when (selectedMode) {
                                    DeviceMode.PARENT -> if (isFa) "نام گوشی والد" else "Parent phone name"
                                    DeviceMode.CHILD -> if (isFa) "نام گوشی کودک" else "Child phone name"
                                    DeviceMode.PERSONAL -> if (isFa) "نام دستگاه" else "Device name"
                                }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(FocusRadius.md),
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_device_name")
                    )

                    AnimatedVisibility(
                        visible = selectedMode != DeviceMode.PERSONAL,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(110))
                    ) {
                        OutlinedTextField(
                            value = familyName,
                            onValueChange = { familyName = it },
                            label = { Text(if (isFa) "نام خانواده (اختیاری)" else "Family name (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(FocusRadius.md),
                            modifier = Modifier.fillMaxWidth().testTag("onboarding_family_name")
                        )
                    }

                    AnimatedVisibility(
                        visible = selectedMode == DeviceMode.PARENT,
                        enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(110))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (isFa) "رمز والد (۴ تا ۶ رقم)" else "Parent PIN (4–6 digits)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = pin,
                                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                                    label = { Text(if (isFa) "رمز" else "PIN") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    singleLine = true,
                                    shape = RoundedCornerShape(FocusRadius.md),
                                    modifier = Modifier.weight(1f).testTag("onboarding_pin_input")
                                )
                                OutlinedTextField(
                                    value = pinConfirm,
                                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinConfirm = it },
                                    label = { Text(if (isFa) "تکرار" else "Confirm") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    singleLine = true,
                                    shape = RoundedCornerShape(FocusRadius.md),
                                    modifier = Modifier.weight(1f).testTag("onboarding_pin_confirm")
                                )
                            }
                        }
                    }

                    if (!errorText.isNullOrBlank()) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.danger
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = {
                    val safeDevice = deviceName.trim().ifBlank {
                        when (selectedMode) {
                            DeviceMode.PARENT -> if (isFa) "گوشی والد" else "Parent Phone"
                            DeviceMode.CHILD -> if (isFa) "گوشی کودک" else "Child Phone"
                            DeviceMode.PERSONAL -> if (isFa) "گوشی من" else "My Phone"
                        }
                    }
                    val safeFamily = familyName.trim().ifBlank { if (isFa) "خانواده من" else "My Family" }
                    if (selectedMode == DeviceMode.PARENT) {
                        if (!ParentPinManager.isValidPinFormat(pin)) {
                            errorText = if (isFa) "رمز والد باید بین ۴ تا ۶ رقم عددی باشد." else "PIN must be 4 to 6 digits."
                            return@Button
                        }
                        if (pin != pinConfirm) {
                            errorText = if (isFa) "رمز والد و تکرار آن یکسان نیستند." else "PIN entries do not match."
                            return@Button
                        }
                    }
                    errorText = null
                    onComplete(selectedMode, safeFamily, safeDevice, pin)
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .staggeredEntrance(5)
                    .testTag("onboarding_start_button")
            ) {
                Text(
                    text = if (isFa) "شروع" else "Continue",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (onRequestGoogleSignIn != null) {
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = onRequestGoogleSignIn,
                    modifier = Modifier
                        .staggeredEntrance(6)
                        .testTag("onboarding_google_signin_link")
                ) {
                    Text(
                        text = if (isFa) "ورود اختیاری با حساب گوگل" else "Optional: Sign in with Google",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactRoleTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = if (selected) accent.copy(alpha = 0.14f) else tokens.glassSurface,
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accent else tokens.glassBorder),
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(FocusRadius.lg))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else tokens.textSecondary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) tokens.textPrimary else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ParentPinDialog(
    title: String,
    subtitle: String,
    lockoutRemainingSeconds: Long = 0L,
    errorText: String? = null,
    isSetMode: Boolean = false,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    var countdown by remember(lockoutRemainingSeconds) { mutableLongStateOf(lockoutRemainingSeconds) }

    LaunchedEffect(countdown) {
        if (countdown > 0L) {
            delay(1000L)
            countdown = (countdown - 1L).coerceAtLeast(0L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(FocusRadius.hero),
        containerColor = tokens.glassSurface,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = tokens.primary) },
        title = { Text(title, fontWeight = FontWeight.Bold, color = tokens.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                if (countdown > 0L) {
                    Text(
                        text = if (isFa) "به دلیل تلاش‌های ناموفق، ورود به مدت $countdown ثانیه قفل است."
                        else "Locked for $countdown seconds due to failed attempts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    enabled = countdown == 0L,
                    label = { Text(if (isFa) "رمز والد (۴ تا ۶ رقم)" else "Parent PIN (4-6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = RoundedCornerShape(FocusRadius.md),
                    modifier = Modifier.fillMaxWidth().testTag("parent_pin_dialog_input")
                )
                if (isSetMode) {
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text(if (isFa) "تکرار رمز والد" else "Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(FocusRadius.md),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val shownError = localError ?: errorText
                if (!shownError.isNullOrBlank()) {
                    Text(shownError, style = MaterialTheme.typography.bodySmall, color = tokens.danger)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = countdown == 0L && pin.length >= 4,
                onClick = {
                    if (!ParentPinManager.isValidPinFormat(pin)) {
                        localError = if (isFa) "رمز باید ۴ تا ۶ رقم باشد." else "PIN must be 4 to 6 digits."
                        return@Button
                    }
                    if (isSetMode && pin != confirmPin) {
                        localError = if (isFa) "دو رمز وارد شده یکسان نیستند." else "PINs do not match."
                        return@Button
                    }
                    localError = null
                    onSubmit(pin)
                },
                shape = CircleShape
            ) { Text(if (isFa) "تایید" else "Confirm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isFa) "انصراف" else "Cancel") }
        }
    )
}
