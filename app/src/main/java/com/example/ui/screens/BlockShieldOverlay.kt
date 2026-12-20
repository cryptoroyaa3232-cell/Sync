package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.model.AppPolicy
import com.example.ui.components.GlassCardSurface
import com.example.ui.theme.FocusBlur
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import com.example.data.model.AppLanguage
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.ui.theme.LocalAppLanguage

/**
 * In-app Block Shield preview / request dialog using the same capsule pills,
 * 28dp card radius, and 5-tier weekly extension quota controls as BlockShieldActivity.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockShieldDialog(
    policy: AppPolicy,
    quotaState: ExtensionQuotaState = ExtensionQuotaState(),
    onDismiss: () -> Unit,
    onRequestOverride: (packageId: String, minutes: Long, reason: String) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val nowMs = System.currentTimeMillis()
    val weekKey = ExtensionQuotaManager.currentWeekKey(nowMs)
    val dateKey = ExtensionQuotaManager.currentDateKey(nowMs)
    val alreadyExtendedToday = quotaState.hasUsedToday(policy.packageId, dateKey)

    var showReason by remember { mutableStateOf(false) }
    var selectedTier by remember { mutableStateOf(ExtensionTier.MIN_5) }
    var reason by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (tokens.isDark) 0.56f else 0.34f))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCardSurface(
                tier = GlassTier.STRONG,
                cornerRadius = FocusRadius.hero,
                contentPadding = 24.dp,
                accentBorderColor = tokens.danger.copy(alpha = 0.45f),
                enableBackdropBlur = false,
                blurRadius = FocusBlur.strong,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(tokens.danger.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = tokens.danger,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Text(
                        text = "${strings.shieldTitle} — ${policy.appLabel}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = strings.shieldBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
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
                                        selected && enabled -> tokens.primary
                                        enabled -> MaterialTheme.colorScheme.surfaceContainerLow
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                                    },
                                    border = if (selected && enabled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(enabled = enabled) { selectedTier = tier }
                                ) {
                                    Text(
                                        text = "${tier.label(isFa)} ($remaining/$limit)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            selected && enabled -> MaterialTheme.colorScheme.onPrimary
                                            enabled -> tokens.textPrimary
                                            else -> tokens.textMuted
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text(strings.overrideReasonLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!showReason && !policy.strictLocked) {
                            OutlinedButton(
                                onClick = { showReason = true },
                                enabled = !alreadyExtendedToday,
                                shape = RoundedCornerShape(FocusRadius.pill),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    if (alreadyExtendedToday) Icons.Rounded.Warning else Icons.Rounded.MoreTime,
                                    contentDescription = null,
                                    tint = tokens.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (alreadyExtendedToday) {
                                        if (isFa) "استفاده شده" else "Used today"
                                    } else {
                                        if (isFa) "تمدید یک‌باره" else "Extend"
                                    },
                                    color = tokens.warning,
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
                            colors = if (showReason) ButtonDefaults.buttonColors(containerColor = tokens.warning) else ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (!showReason) {
                                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(if (showReason) strings.confirm else strings.backToSafety, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
