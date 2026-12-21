package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay

/**
 * 5-minute monotonic cooldown guard before removing or weakening strict rules/policies.
 * Uses SystemClock.elapsedRealtime() so changing the device clock cannot bypass the wait.
 */
@Composable
fun StrictDelayGuardDialog(
    isFa: Boolean,
    actionLabel: String,
    unlockAtElapsedMs: Long,
    totalDurationMs: Long = 5L * 60L * 1000L,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(unlockAtElapsedMs) {
        while (SystemClock.elapsedRealtime() < unlockAtElapsedMs) {
            nowElapsed = SystemClock.elapsedRealtime()
            delay(500L)
        }
        nowElapsed = SystemClock.elapsedRealtime()
    }

    val remainingMs = (unlockAtElapsedMs - nowElapsed).coerceAtLeast(0L)
    val remainingSec = (remainingMs + 999L) / 1000L
    val mins = remainingSec / 60L
    val secs = remainingSec % 60L
    val isReady = remainingMs == 0L
    val progress = (1f - (remainingMs.toFloat() / totalDurationMs.coerceAtLeast(1L).toFloat())).coerceIn(0f, 1f)

    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(FocusRadius.hero),
        containerColor = if (tokens.isDark) Color(0xFF0E1218) else tokens.glassSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HourglassTop,
                    contentDescription = null,
                    tint = if (isReady) tokens.online else tokens.warning,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = if (isFa) "تأخیر امنیتی قانون سخت‌گیرانه" else "Strict Rule Cooldown",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.textPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isFa) {
                        "برای «$actionLabel» باید دوره انتظار امنیتی تمام شود. تغییر ساعت گوشی روی این تایمر تاثیری ندارد."
                    } else {
                        "Wait for the security cooldown to complete before \"$actionLabel\". Changing the phone clock does not bypass this timer."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(126.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        strokeWidth = 8.dp,
                        color = tokens.glassBorder.copy(alpha = 0.35f),
                        modifier = Modifier.size(126.dp)
                    )
                    CircularProgressIndicator(
                        progress = { progress },
                        strokeWidth = 8.dp,
                        color = if (isReady) tokens.online else tokens.warning,
                        modifier = Modifier.size(126.dp)
                    )
                    Text(
                        text = "%02d:%02d".format(mins, secs),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 24.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isReady) tokens.online else tokens.textPrimary,
                        modifier = Modifier.testTag("strict_delay_countdown_text")
                    )
                }

                if (isReady) {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.lg),
                        color = tokens.online.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, tokens.online.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (isFa) "دوره انتظار تمام شد — اکنون می‌توانید تایید کنید." else "Cooldown finished — you may confirm now.",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.online,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = isReady,
                shape = RoundedCornerShape(FocusRadius.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.danger,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("strict_delay_confirm_button")
            ) {
                Text(
                    text = if (isFa) "تایید و انجام" else "Confirm",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(FocusRadius.pill),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("strict_delay_cancel_button")
            ) {
                Text(
                    text = if (isFa) "انصراف" else "Cancel",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}
