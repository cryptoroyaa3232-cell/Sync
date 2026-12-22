package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.ui.components.ambientBreathingGlow
import com.example.ui.components.heroPopEntrance
import com.example.ui.components.rememberFocusHaptics
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings

/**
 * In-app Block Shield preview / request dialog rendered in pure AMOLED #000000 black
 * with crisp white text and restrained minimal actions matching BlockShieldActivity.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockShieldDialog(
    policy: AppPolicy,
    quotaState: ExtensionQuotaState = ExtensionQuotaState(),
    onDismiss: () -> Unit,
    onRequestOverride: (packageId: String, minutes: Long, reason: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val haptics = rememberFocusHaptics()
    val nowMs = System.currentTimeMillis()
    val weekKey = ExtensionQuotaManager.currentWeekKey(nowMs)
    val dateKey = ExtensionQuotaManager.currentDateKey(nowMs)
    val alreadyExtendedToday = quotaState.hasUsedToday(policy.packageId, dateKey)

    androidx.compose.runtime.LaunchedEffect(policy.packageId, dateKey) {
        haptics.timeExhausted(
            dedupeKey = com.example.domain.TimeGovernanceEngine.buildExhaustedAlertKey(policy.packageId, dateKey)
        )
    }

    var showReason by remember { mutableStateOf(false) }
    var selectedTier by remember { mutableStateOf(ExtensionTier.MIN_5) }
    var reason by remember { mutableStateOf("") }

    val amoledCard = Color(0xFF0A0A0C)
    val amoledSubtle = Color(0xFF141418)
    val amoledHairline = Color.White.copy(alpha = 0.14f)
    val amoledTextPrimary = Color.White
    val amoledTextSecondary = Color(0xFFA1A1AA)
    val amoledTextMuted = Color(0xFF71717A)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(FocusRadius.hero),
                color = amoledCard,
                border = BorderStroke(1.dp, amoledHairline),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heroPopEntrance(key = policy.packageId, initialScale = 0.93f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f))
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.ambientBreathingGlow(
                            color = Color.White,
                            enabled = true,
                            radiusFactor = 0.92f,
                            minAlpha = 0.04f,
                            maxAlpha = 0.14f,
                            durationMs = 3200
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = amoledSubtle,
                            border = BorderStroke(1.dp, amoledHairline),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = amoledTextPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${strings.shieldTitle} — ${policy.appLabel}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = amoledTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = strings.shieldBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = amoledTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    if (showReason) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExtensionTier.entries.forEach { tier ->
                                val remaining = quotaState.remainingFor(tier, weekKey)
                                val limit = quotaState.config.limitFor(tier)
                                val enabled = remaining > 0
                                val selected = selectedTier == tier
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        selected && enabled -> Color.White
                                        enabled -> amoledSubtle
                                        else -> amoledCard
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected && enabled) Color.White else amoledHairline
                                    ),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(enabled = enabled) {
                                            haptics.tick()
                                            selectedTier = tier
                                        }
                                ) {
                                    Text(
                                        text = "${tier.label(isFa)} ($remaining/$limit)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            selected && enabled -> Color.Black
                                            enabled -> amoledTextPrimary
                                            else -> amoledTextMuted
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text(strings.overrideReasonLabel, color = amoledTextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = amoledTextPrimary,
                                unfocusedTextColor = amoledTextPrimary,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = amoledHairline,
                                cursorColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!showReason && !policy.strictLocked) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    showReason = true
                                },
                                enabled = !alreadyExtendedToday,
                                shape = RoundedCornerShape(FocusRadius.pill),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = amoledTextPrimary,
                                    disabledContentColor = amoledTextMuted
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    if (alreadyExtendedToday) Icons.Rounded.Warning else Icons.Rounded.MoreTime,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (alreadyExtendedToday) {
                                        if (isFa) "استفاده شده" else "Used today"
                                    } else {
                                        if (isFa) "تمدید یک‌باره" else "Extend"
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (!showReason) onDismiss()
                                else onRequestOverride(
                                    policy.packageId,
                                    selectedTier.durationMinutes,
                                    reason.ifBlank { selectedTier.labelEn }
                                )
                            },
                            enabled = !showReason || quotaState.remainingFor(selectedTier, weekKey) > 0,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                                disabledContainerColor = Color(0xFF27272A),
                                disabledContentColor = amoledTextMuted
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            if (!showReason) {
                                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(if (showReason) strings.confirm else strings.backToSafety, maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
