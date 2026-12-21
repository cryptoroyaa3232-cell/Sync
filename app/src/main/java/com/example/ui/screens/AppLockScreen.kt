package com.example.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.BiometricLockHelper
import com.example.security.ParentPinManager
import com.example.ui.components.ambientBreathingGlow
import com.example.ui.components.pressScaleFeedback
import com.example.ui.components.rememberFocusHaptics
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen app-wide PIN & Biometric Lock screen.
 * Designed for pure-AMOLED / glass clarity with bold Vazirmatn typography,
 * 48.dp+ touch targets, GPU-only shake animation on wrong entry,
 * and monotonic lockout countdown protection.
 */
@Composable
fun AppLockScreen(
    isFa: Boolean,
    title: String,
    subtitle: String,
    lockoutUntilElapsedMs: Long,
    biometricEnabled: Boolean,
    autoPromptBiometric: Boolean = true,
    allowCancel: Boolean = false,
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    onCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val haptics = rememberFocusHaptics()
    val scope = rememberCoroutineScope()

    var enteredPin by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var isUnlockSuccess by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var didAutoPromptBio by remember { mutableStateOf(false) }

    val biometricAvailable = remember(context, biometricEnabled) {
        biometricEnabled && BiometricLockHelper.canAuthenticate(context)
    }

    val shakeOffset = remember { Animatable(0f) }

    val lockoutSeconds = ParentPinManager.remainingLockoutSeconds(lockoutUntilElapsedMs, nowElapsed)
    val isLockedOut = lockoutSeconds > 0L

    LaunchedEffect(lockoutUntilElapsedMs) {
        while (ParentPinManager.remainingLockoutSeconds(lockoutUntilElapsedMs, SystemClock.elapsedRealtime()) > 0L) {
            nowElapsed = SystemClock.elapsedRealtime()
            delay(500L)
        }
        nowElapsed = SystemClock.elapsedRealtime()
    }

    val triggerBiometric: () -> Unit = {
        if (biometricAvailable && !isLockedOut) {
            BiometricLockHelper.authenticate(
                context = context,
                title = if (isFa) "باز کردن قفل Focus" else "Unlock Focus",
                subtitle = if (isFa) "برای ادامه از اثر انگشت یا چهره استفاده کنید" else "Use biometrics to continue",
                negativeButtonText = if (isFa) "استفاده از پین" else "Use PIN",
                onSuccess = {
                    errorText = null
                    onUnlocked()
                },
                onError = { msg ->
                    if (!msg.isNullOrBlank()) {
                        errorText = msg
                    }
                }
            )
        }
    }

    LaunchedEffect(biometricAvailable, autoPromptBiometric, isLockedOut) {
        if (autoPromptBiometric && biometricAvailable && !isLockedOut && !didAutoPromptBio) {
            didAutoPromptBio = true
            delay(250L)
            triggerBiometric()
        }
    }

    // Swallow back press when locking the whole app; allow dismiss only in sensitive-action mode
    BackHandler(enabled = true) {
        if (allowCancel) onCancel()
    }

    val triggerShake: () -> Unit = {
        scope.launch {
            if (!reduceMotion) {
                shakeOffset.snapTo(0f)
                shakeOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 360
                        -18f at 60
                        18f at 120
                        -14f at 180
                        14f at 240
                        -6f at 300
                        0f at 360
                    }
                )
            }
        }
    }

    val submitPin: () -> Unit = {
        if (enteredPin.length in 4..6 && !isVerifying && !isLockedOut) {
            val attempt = enteredPin
            isVerifying = true
            scope.launch {
                val ok = onVerifyPin(attempt)
                isVerifying = false
                if (ok) {
                    haptics.success()
                    errorText = null
                    isUnlockSuccess = true
                    if (!reduceMotion) delay(190L)
                    enteredPin = ""
                    onUnlocked()
                } else {
                    haptics.error()
                    enteredPin = ""
                    nowElapsed = SystemClock.elapsedRealtime()
                    errorText = if (isFa) "رمز پین اشتباه است." else "Incorrect PIN."
                    triggerShake()
                }
            }
        }
    }

    val bgColor = if (tokens.isDark) Color(0xFF000000) else tokens.glassSurface

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(modifier = Modifier.weight(0.6f))

            // Security Crest Badge with soft ambient breathing glow
            val crestAccent by animateColorAsState(
                targetValue = when {
                    isUnlockSuccess -> tokens.online
                    isLockedOut -> tokens.danger
                    else -> tokens.primary
                },
                animationSpec = tween(260),
                label = "crest_accent"
            )
            val crestScale by animateFloatAsState(
                targetValue = if (isUnlockSuccess) 1.12f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "crest_scale"
            )
            Box(
                modifier = Modifier.ambientBreathingGlow(
                    color = crestAccent,
                    enabled = true,
                    radiusFactor = 0.88f,
                    minAlpha = 0.08f,
                    maxAlpha = 0.24f,
                    durationMs = 2600
                ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = crestAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, crestAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            scaleX = crestScale
                            scaleY = crestScale
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isLockedOut) Icons.Rounded.Lock else Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = crestAccent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // PIN Dots (supports 4 to 6 digits)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .graphicsLayer { translationX = shakeOffset.value },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (idx in 0 until 6) {
                        val filled = idx < enteredPin.length
                        val isOptionalSlot = idx >= 4
                        val targetDotColor = when {
                            isUnlockSuccess && filled -> tokens.online
                            isLockedOut -> tokens.danger.copy(alpha = 0.35f)
                            filled -> tokens.primary
                            isOptionalSlot -> tokens.glassBorder.copy(alpha = 0.45f)
                            else -> tokens.glassBorder
                        }
                        val animatedDotColor by animateColorAsState(
                            targetValue = if (filled) targetDotColor else targetDotColor.copy(alpha = 0.25f),
                            animationSpec = tween(if (reduceMotion) 0 else 160),
                            label = "pin_dot_color_$idx"
                        )
                        val animatedDotSize by animateDpAsState(
                            targetValue = if (filled) 17.dp else 13.dp,
                            animationSpec = if (reduceMotion) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "pin_dot_size_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .size(animatedDotSize)
                                .clip(CircleShape)
                                .background(animatedDotColor)
                        )
                    }
                }
            }

            // Lockout or Error Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLockedOut) {
                    Text(
                        text = if (isFa) {
                            "قفل موقت به دلیل تلاش ناموفق — $lockoutSeconds ثانیه صبر کنید"
                        } else {
                            "Too many attempts — wait ${lockoutSeconds}s"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = tokens.danger,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("app_lock_lockout_text")
                    )
                } else {
                    androidx.compose.animation.AnimatedVisibility(visible = !errorText.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.danger,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("app_lock_error_text")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.3f))

            // Numeric Keypad (always LTR for consistent phone dial layout)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    rows.forEach { digits ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            digits.forEach { d ->
                                PinDigitKey(
                                    label = d,
                                    enabled = !isLockedOut && !isVerifying && enteredPin.length < 6,
                                    onClick = {
                                        haptics.tap()
                                        errorText = null
                                        enteredPin += d
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (biometricAvailable) {
                            Surface(
                                onClick = triggerBiometric,
                                enabled = !isLockedOut && !isVerifying,
                                shape = CircleShape,
                                color = tokens.primary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("app_lock_biometric_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = if (isFa) "اثر انگشت" else "Fingerprint",
                                        tint = tokens.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.size(72.dp))
                        }

                        PinDigitKey(
                            label = "0",
                            enabled = !isLockedOut && !isVerifying && enteredPin.length < 6,
                            onClick = {
                                haptics.tap()
                                errorText = null
                                enteredPin += "0"
                            }
                        )

                        Surface(
                            onClick = {
                                if (enteredPin.isNotEmpty()) {
                                    haptics.tap()
                                    enteredPin = enteredPin.dropLast(1)
                                    errorText = null
                                }
                            },
                            enabled = !isVerifying && enteredPin.isNotEmpty(),
                            shape = CircleShape,
                            color = tokens.tileSurface,
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("app_lock_backspace_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = if (isFa) "پاک کردن" else "Backspace",
                                    tint = if (enteredPin.isNotEmpty()) tokens.textPrimary else tokens.textMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary Confirm / Unlock button
            Button(
                onClick = submitPin,
                enabled = enteredPin.length >= 4 && !isVerifying && !isLockedOut,
                shape = RoundedCornerShape(FocusRadius.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("app_lock_submit_button")
            ) {
                if (isVerifying) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isFa) "تأیید و ورود" else "Unlock",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (allowCancel) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("app_lock_cancel_button")
                ) {
                    Text(
                        text = if (isFa) "انصراف" else "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.5f))
        }
    }
}

@Composable
private fun PinDigitKey(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val interactionSource = remember(label) { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = if (tokens.isDark) Color(0xFF141821) else tokens.tileSurface,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier
            .size(72.dp)
            .pressScaleFeedback(interactionSource, pressedScale = 0.91f)
            .testTag("app_lock_key_$label")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 26.sp,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = if (enabled) tokens.textPrimary else tokens.textMuted
            )
        }
    }
}
