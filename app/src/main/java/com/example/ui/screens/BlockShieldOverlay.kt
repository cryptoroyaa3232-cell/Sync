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

/**
 * Glassmorphic Block Shield overlay styled with Tier 3 strong frosted glass,
 * specular highlight rim, and clear danger accent semantics.
 */
@Composable
fun BlockShieldDialog(
    policy: AppPolicy,
    onDismiss: () -> Unit,
    onRequestOverride: (packageId: String, minutes: Long, reason: String) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    var showReason by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (tokens.isDark) 0.56f else 0.34f))
                .padding(24.dp),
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text(strings.overrideReasonLabel) },
                            shape = RoundedCornerShape(FocusRadius.md),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!showReason) {
                            OutlinedButton(
                                onClick = { showReason = true },
                                shape = RoundedCornerShape(FocusRadius.pill)
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = tokens.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.emergencyOverride, color = tokens.warning)
                            }
                        }
                        Button(
                            onClick = {
                                if (!showReason) onDismiss()
                                else onRequestOverride(policy.packageId, 5L, reason.ifBlank { "Emergency need" })
                            },
                            shape = RoundedCornerShape(FocusRadius.pill)
                        ) {
                            Text(if (showReason) strings.confirm else strings.backToSafety)
                        }
                    }
                }
            }
        }
    }
}
