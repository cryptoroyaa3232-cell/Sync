package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.HapticIntensity
import com.example.ui.haptics.HapticSettings
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens

/**
 * Dedicated Haptic Feedback Settings section inside Settings → Appearance.
 * Includes master switch, intensity selector (Subtle / Balanced / Strong),
 * per-category toggles, OS status notice, and a Test Haptic button.
 */
@Composable
fun HapticSettingsCard(
    settings: HapticSettings,
    isFa: Boolean,
    onSetEnabled: (Boolean) -> Unit,
    onSetIntensity: (HapticIntensity) -> Unit,
    onSetInteractive: (Boolean) -> Unit,
    onSetOutcome: (Boolean) -> Unit,
    onSetSharedTime: (Boolean) -> Unit,
    onSetSync: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val manager = LocalHapticFeedbackManager.current
    val dispatch = rememberHapticDispatcher()
    val hasHardware = manager?.hasVibrator ?: true
    val osEnabled = manager?.isSystemHapticsEnabled() ?: true

    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("haptic_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Vibration, contentDescription = null, tint = tokens.primary)
                Text(
                    text = if (isFa) "بازخورد لمسی (Haptic Feedback)" else "Haptic Feedback",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }

            if (!hasHardware) {
                Text(
                    text = if (isFa) "این دستگاه فاقد موتور لرزشی است؛ برنامه بدون اختلال ادامه می‌دهد."
                    else "This device has no vibrator hardware; haptics are disabled safely.",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.warning
                )
            } else if (!osEnabled) {
                Text(
                    text = if (isFa) "بازخورد لمسی در تنظیمات سیستم اندروید غیرفعال است."
                    else "System touch feedback is turned off in Android Settings.",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.warning
                )
            }

            FocusToggleRow(
                title = if (isFa) "فعال‌سازی بازخورد لمسی" else "Enable Haptic Feedback",
                subtitle = if (isFa) "بازخورد هدفمند و کم‌مصرف برای رویدادهای مهم" else "Purposeful, low-power tactile feedback",
                checked = settings.enabled,
                onCheckedChange = { enabled ->
                    onSetEnabled(enabled)
                    if (enabled) manager?.preview(settings.intensity)
                }
            )

            if (settings.enabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = if (isFa) "شدت بازخورد" else "Intensity",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HapticIntensity.entries.forEach { level ->
                        FilterChip(
                            selected = settings.intensity == level,
                            onClick = {
                                onSetIntensity(level)
                                manager?.preview(level)
                            },
                            label = { Text(if (isFa) level.labelFa else level.labelEn) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("haptic_intensity_${level.name.lowercase()}")
                        )
                    }
                }

                FocusToggleRow(
                    title = if (isFa) "تعاملات رابط کاربری" else "Interactive controls",
                    subtitle = if (isFa) "تب‌ها، سوئیچ‌ها، انتخاب‌ها و اسلایدرها" else "Tabs, switches, selections, and sliders",
                    checked = settings.interactiveEnabled,
                    onCheckedChange = {
                        onSetInteractive(it)
                        if (it) dispatch(HapticEvent.SELECTION, null)
                    }
                )
                FocusToggleRow(
                    title = if (isFa) "موفقیت، هشدار و خطا" else "Success & error feedback",
                    subtitle = if (isFa) "تأیید عملیات، خطاها، بکاپ و پروفایل‌ها" else "Confirmations, errors, backup, and profiles",
                    checked = settings.outcomeEnabled,
                    onCheckedChange = {
                        onSetOutcome(it)
                        if (it) dispatch(HapticEvent.SUCCESS, null)
                    }
                )
                FocusToggleRow(
                    title = if (isFa) "رویدادهای زمان مشترک" else "Shared time events",
                    subtitle = if (isFa) "شروع، توقف، پایان و افزایش اعتبار (بدون لرزش ثانیه‌ای)" else "Start, pause, end, and grants (no 1s ticks)",
                    checked = settings.sharedTimeEnabled,
                    onCheckedChange = {
                        onSetSharedTime(it)
                        if (it) dispatch(HapticEvent.START, null)
                    }
                )
                FocusToggleRow(
                    title = if (isFa) "همگام‌سازی دستگاه‌ها" else "Device sync events",
                    subtitle = if (isFa) "اتصال، قطع مهم و خطای همگام‌سازی (ضد تکرار)" else "Connect, disconnect, and sync errors (throttled)",
                    checked = settings.syncEnabled,
                    onCheckedChange = {
                        onSetSync(it)
                        if (it) dispatch(HapticEvent.SYNC_EVENT, null)
                    }
                )

                OutlinedButton(
                    onClick = { manager?.preview(settings.intensity) },
                    enabled = hasHardware && osEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("haptic_test_button")
                ) {
                    Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isFa) "آزمایش بازخورد لمسی" else "Test Haptic Feedback")
                }
            }
        }
    }
}
