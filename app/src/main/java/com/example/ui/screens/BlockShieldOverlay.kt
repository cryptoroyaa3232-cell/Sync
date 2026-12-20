package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AppPolicy
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens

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

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Filled.Shield,
                contentDescription = null,
                tint = tokens.danger,
                modifier = Modifier.size(40.dp)
            )
        },
        title = {
            Text(
                text = "${strings.shieldTitle} — ${policy.appLabel}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.shieldBody,
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (showReason) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.overrideReasonLabel) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!showReason) onDismiss()
                    else onRequestOverride(policy.packageId, 5L, reason.ifBlank { "Emergency need" })
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (showReason) strings.confirm else strings.backToSafety)
            }
        },
        dismissButton = {
            if (!showReason) {
                OutlinedButton(
                    onClick = { showReason = true },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(strings.emergencyOverride, color = tokens.warning)
                }
            }
        }
    )
}
