package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.model.AppLanguage
import com.example.domain.PerformanceAutomationSettings
import com.example.domain.PerformanceMode
import com.example.domain.PerformanceModeResolver
import com.example.domain.PerformanceRuleSource
import com.example.domain.ResolvedPerformanceState
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens
import kotlin.math.roundToInt

/**
 * Full 4-mode Performance & Battery Modes management UI for Settings.
 * Keeps every automation rule strictly consent-gated and device-local.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerformanceModesSection(
    prefs: AppPreferences,
    resolvedState: ResolvedPerformanceState,
    onSelectMode: (PerformanceMode) -> Unit,
    onClearManualOverride: () -> Unit,
    onSetAutoConsent: (Boolean) -> Unit,
    onSetBatteryRules: (
        enabled: Boolean,
        optimizedThresholdPct: Int,
        ultraThresholdPct: Int,
        chargingModeEnabled: Boolean,
        chargingMode: PerformanceMode,
    ) -> Unit,
    onSetSchedule: (
        enabled: Boolean,
        dayStartMin: Int,
        nightStartMin: Int,
        dayMode: PerformanceMode,
        nightMode: PerformanceMode,
    ) -> Unit,
    onResetToDefaults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val dispatchHaptic = rememberHapticDispatcher()

    var showConsentDialog by remember { mutableStateOf(false) }
    var pendingConsentAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var editingTimeTarget by remember { mutableStateOf<TimeTarget?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Live active status summary card
        Surface(
            shape = RoundedCornerShape(FocusRadius.xl),
            color = tokens.glassSurface,
            border = BorderStroke(1.dp, modeAccentColor(resolvedState.activeMode, tokens.primary, tokens.accent, tokens.online).copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("perf_active_summary_card"),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val accent = modeAccentColor(resolvedState.activeMode, tokens.primary, tokens.accent, tokens.online)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = modeIcon(resolvedState.activeMode),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFa) "حالت فعال: ${resolvedState.activeMode.titleFa}" else "Active: ${resolvedState.activeMode.titleEn}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                        )
                        Text(
                            text = resolvedState.statusReason(isFa),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.pill),
                        color = accent.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = resolvedState.source.label(isFa),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                // Device-local invariant badge
                Surface(
                    shape = RoundedCornerShape(FocusRadius.md),
                    color = tokens.tileSurface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isFa) {
                                "این تنظیم فقط برای همین گوشی است و روی سایر دستگاه‌ها یا موجودی مشترک زمان اثری ندارد."
                            } else {
                                "Applies only to this phone. It never overrides linked devices or splits your shared time balance."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                        )
                    }
                }

                // Manual override clear chip when automation rules are enabled
                if (prefs.perfManualOverride && (prefs.perfBatteryRulesEnabled || prefs.perfScheduleEnabled)) {
                    OutlinedButton(
                        onClick = {
                            dispatchHaptic(HapticEvent.SELECTION, null)
                            onClearManualOverride()
                        },
                        shape = RoundedCornerShape(FocusRadius.pill),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("perf_clear_manual_override_button"),
                    ) {
                        Icon(Icons.Rounded.AutoMode, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isFa) "بازگشت به قوانین خودکار" else "Resume automatic rules",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                // Consent-gated transparent suggestion banner
                if (resolvedState.awaitingConsentForAutoRules && resolvedState.suggestedMode != null) {
                    val suggested = resolvedState.suggestedMode
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.md),
                        color = tokens.accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("perf_consent_banner"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isFa) {
                                        "پیشنهاد قانون خودکار: تغییر به «${suggested.titleFa}». تا زمانی که اجازه ندهید تغییری انجام نمی‌شود."
                                    } else {
                                        "Rule suggests switching to ${suggested.titleEn}. Nothing switches until you allow auto-rules."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        dispatchHaptic(HapticEvent.SUCCESS, null)
                                        onSetAutoConsent(true)
                                    },
                                    shape = RoundedCornerShape(FocusRadius.pill),
                                    modifier = Modifier.testTag("perf_grant_consent_button"),
                                ) {
                                    Text(if (isFa) "اجازه تغییر خودکار" else "Allow auto-switch")
                                }
                                TextButton(
                                    onClick = {
                                        dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                        onSelectMode(suggested)
                                    },
                                    modifier = Modifier.testTag("perf_apply_suggested_once_button"),
                                ) {
                                    Text(if (isFa) "فقط همین بار" else "Apply once")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Four unified Performance Mode cards
        Text(
            text = if (isFa) "انتخاب حالت عملکرد این دستگاه" else "Choose mode for this device",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        PerformanceMode.entries.forEach { mode ->
            val isActive = resolvedState.activeMode == mode
            val isManualSelected = prefs.perfManualOverride && prefs.performanceMode == mode
            PerformanceModeCard(
                mode = mode,
                isActive = isActive,
                isManualOverride = isManualSelected,
                isFa = isFa,
                onSelect = {
                    dispatchHaptic(HapticEvent.SELECTION, null)
                    onSelectMode(mode)
                },
            )
        }

        // 3. Automation Rules (Consent-gated)
        Surface(
            shape = RoundedCornerShape(FocusRadius.xl),
            color = tokens.glassSurface,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = if (isFa) "تغییر خودکار هوشمند (اختیاری)" else "Smart automatic switching",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                }

                // Consent toggle row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (isFa) "مجوز تغییر خودکار با نمایش وضعیت" else "Allow auto-switch with status banner",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                        )
                        Text(
                            text = if (isFa) {
                                "در صورت فعال‌سازی، برنامه فقط طبق قوانین زیر و با نمایش نوار وضعیت شفاف جابه‌جا می‌شود."
                            } else {
                                "When enabled, mode switches only by your rules below with a transparent status banner."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                        )
                    }
                    Switch(
                        checked = prefs.perfAutoConsent,
                        onCheckedChange = { checked ->
                            dispatchHaptic(HapticEvent.SELECTION, null)
                            if (checked) {
                                pendingConsentAction = { onSetAutoConsent(true) }
                                showConsentDialog = true
                            } else {
                                onSetAutoConsent(false)
                            }
                        },
                        modifier = Modifier.testTag("perf_auto_consent_switch"),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Battery threshold rules toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (isFa) "قوانین سطح باتری" else "Battery threshold rules",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                        )
                        Text(
                            text = if (isFa) {
                                "≤ ${prefs.perfOptimizedThresholdPct}٪ بهینه · ≤ ${prefs.perfUltraThresholdPct}٪ صرفه‌جویی شدید"
                            } else {
                                "≤ ${prefs.perfOptimizedThresholdPct}% Optimized · ≤ ${prefs.perfUltraThresholdPct}% Ultra Saver"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                        )
                    }
                    Switch(
                        checked = prefs.perfBatteryRulesEnabled,
                        onCheckedChange = { enabled ->
                            dispatchHaptic(HapticEvent.SELECTION, null)
                            if (enabled && !prefs.perfAutoConsent) {
                                pendingConsentAction = {
                                    onSetAutoConsent(true)
                                    onSetBatteryRules(
                                        true,
                                        prefs.perfOptimizedThresholdPct,
                                        prefs.perfUltraThresholdPct,
                                        prefs.perfChargingModeEnabled,
                                        prefs.perfChargingMode,
                                    )
                                }
                                showConsentDialog = true
                            } else {
                                onSetBatteryRules(
                                    enabled,
                                    prefs.perfOptimizedThresholdPct,
                                    prefs.perfUltraThresholdPct,
                                    prefs.perfChargingModeEnabled,
                                    prefs.perfChargingMode,
                                )
                            }
                        },
                        modifier = Modifier.testTag("perf_battery_rules_switch"),
                    )
                }

                AnimatedVisibility(visible = prefs.perfBatteryRulesEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column {
                            Text(
                                text = if (isFa) "آستانه حالت بهینه: ${prefs.perfOptimizedThresholdPct}٪"
                                else "Optimized threshold: ${prefs.perfOptimizedThresholdPct}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textPrimary,
                            )
                            Slider(
                                value = prefs.perfOptimizedThresholdPct.toFloat().coerceIn(10f, 60f),
                                onValueChange = { raw ->
                                    val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(10, 60)
                                    val safeUltra = prefs.perfUltraThresholdPct.coerceAtMost(snapped)
                                    onSetBatteryRules(
                                        true,
                                        snapped,
                                        safeUltra,
                                        prefs.perfChargingModeEnabled,
                                        prefs.perfChargingMode,
                                    )
                                },
                                valueRange = 10f..60f,
                                steps = 9,
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.primary,
                                    activeTrackColor = tokens.primary,
                                ),
                                modifier = Modifier.testTag("perf_opt_threshold_slider"),
                            )
                        }

                        Column {
                            Text(
                                text = if (isFa) "آستانه صرفه‌جویی شدید: ${prefs.perfUltraThresholdPct}٪"
                                else "Ultra Saver threshold: ${prefs.perfUltraThresholdPct}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textPrimary,
                            )
                            Slider(
                                value = prefs.perfUltraThresholdPct.toFloat().coerceIn(5f, prefs.perfOptimizedThresholdPct.toFloat()),
                                onValueChange = { raw ->
                                    val maxAllowed = prefs.perfOptimizedThresholdPct
                                    val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(5, maxAllowed)
                                    onSetBatteryRules(
                                        true,
                                        prefs.perfOptimizedThresholdPct,
                                        snapped,
                                        prefs.perfChargingModeEnabled,
                                        prefs.perfChargingMode,
                                    )
                                },
                                valueRange = 5f..60f,
                                steps = 10,
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.accent,
                                    activeTrackColor = tokens.accent,
                                ),
                                modifier = Modifier.testTag("perf_ultra_threshold_slider"),
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Charging mode toggle + selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = tokens.online, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = if (isFa) "حالت ویژه هنگام شارژ" else "Mode while charging",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                            )
                            Text(
                                text = if (isFa) "وقتی گوشی به شارژر وصل است اعمال می‌شود" else "Applies while plugged in; reverts on unplug",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                            )
                        }
                    }
                    Switch(
                        checked = prefs.perfChargingModeEnabled,
                        onCheckedChange = { enabled ->
                            dispatchHaptic(HapticEvent.SELECTION, null)
                            if (enabled && !prefs.perfAutoConsent) {
                                pendingConsentAction = {
                                    onSetAutoConsent(true)
                                    onSetBatteryRules(
                                        prefs.perfBatteryRulesEnabled,
                                        prefs.perfOptimizedThresholdPct,
                                        prefs.perfUltraThresholdPct,
                                        true,
                                        prefs.perfChargingMode,
                                    )
                                }
                                showConsentDialog = true
                            } else {
                                onSetBatteryRules(
                                    prefs.perfBatteryRulesEnabled,
                                    prefs.perfOptimizedThresholdPct,
                                    prefs.perfUltraThresholdPct,
                                    enabled,
                                    prefs.perfChargingMode,
                                )
                            }
                        },
                        modifier = Modifier.testTag("perf_charging_rule_switch"),
                    )
                }

                AnimatedVisibility(visible = prefs.perfChargingModeEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            PerformanceMode.MAXIMUM_ENFORCEMENT,
                            PerformanceMode.BALANCED,
                            PerformanceMode.OPTIMIZED,
                        ).forEach { mode ->
                            ModeMiniChip(
                                label = mode.shortTitle(isFa),
                                selected = prefs.perfChargingMode == mode,
                                tag = "perf_charging_mode_${mode.id}",
                                onClick = {
                                    dispatchHaptic(HapticEvent.SELECTION, null)
                                    onSetBatteryRules(
                                        prefs.perfBatteryRulesEnabled,
                                        prefs.perfOptimizedThresholdPct,
                                        prefs.perfUltraThresholdPct,
                                        true,
                                        mode,
                                    )
                                },
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Day / Night Schedule toggle + controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = if (isFa) "زمان‌بندی روز و شب" else "Day / night schedule",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                            )
                            Text(
                                text = if (isFa) {
                                    "روز ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfDayStartMin)} (${prefs.perfDayMode.shortTitle(true)}) · شب ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfNightStartMin)} (${prefs.perfNightMode.shortTitle(true)})"
                                } else {
                                    "Day ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfDayStartMin)} (${prefs.perfDayMode.shortTitle(false)}) · Night ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfNightStartMin)} (${prefs.perfNightMode.shortTitle(false)})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                            )
                        }
                    }
                    Switch(
                        checked = prefs.perfScheduleEnabled,
                        onCheckedChange = { enabled ->
                            dispatchHaptic(HapticEvent.SELECTION, null)
                            if (enabled && !prefs.perfAutoConsent) {
                                pendingConsentAction = {
                                    onSetAutoConsent(true)
                                    onSetSchedule(
                                        true,
                                        prefs.perfDayStartMin,
                                        prefs.perfNightStartMin,
                                        prefs.perfDayMode,
                                        prefs.perfNightMode,
                                    )
                                }
                                showConsentDialog = true
                            } else {
                                onSetSchedule(
                                    enabled,
                                    prefs.perfDayStartMin,
                                    prefs.perfNightStartMin,
                                    prefs.perfDayMode,
                                    prefs.perfNightMode,
                                )
                            }
                        },
                        modifier = Modifier.testTag("perf_schedule_switch"),
                    )
                }

                AnimatedVisibility(visible = prefs.perfScheduleEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                    editingTimeTarget = TimeTarget.DAY_START
                                },
                                shape = RoundedCornerShape(FocusRadius.md),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("perf_day_start_button"),
                            ) {
                                Text(
                                    text = if (isFa) "شروع روز: ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfDayStartMin)}"
                                    else "Day: ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfDayStartMin)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                                    editingTimeTarget = TimeTarget.NIGHT_START
                                },
                                shape = RoundedCornerShape(FocusRadius.md),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("perf_night_start_button"),
                            ) {
                                Text(
                                    text = if (isFa) "شروع شب: ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfNightStartMin)}"
                                    else "Night: ${PerformanceModeResolver.formatMinuteOfDay(prefs.perfNightStartMin)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Text(
                            text = if (isFa) "حالت روز:" else "Day mode:",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PerformanceMode.entries.forEach { mode ->
                                ModeMiniChip(
                                    label = mode.shortTitle(isFa),
                                    selected = prefs.perfDayMode == mode,
                                    tag = "perf_day_mode_${mode.id}",
                                    onClick = {
                                        dispatchHaptic(HapticEvent.SELECTION, null)
                                        onSetSchedule(true, prefs.perfDayStartMin, prefs.perfNightStartMin, mode, prefs.perfNightMode)
                                    },
                                )
                            }
                        }

                        Text(
                            text = if (isFa) "حالت شب:" else "Night mode:",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PerformanceMode.entries.forEach { mode ->
                                ModeMiniChip(
                                    label = mode.shortTitle(isFa),
                                    selected = prefs.perfNightMode == mode,
                                    tag = "perf_night_mode_${mode.id}",
                                    onClick = {
                                        dispatchHaptic(HapticEvent.SELECTION, null)
                                        onSetSchedule(true, prefs.perfDayStartMin, prefs.perfNightStartMin, prefs.perfDayMode, mode)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Priority order + OS limitations + Reset
        Surface(
            shape = RoundedCornerShape(FocusRadius.xl),
            color = tokens.glassSurface,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (isFa) "اولویت اعمال و محدودیت‌های اندروید" else "Priority & Android OS limits",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                }
                Text(
                    text = if (isFa) {
                        "ترتیب اولویت: ۱) انتخاب دستی شما، ۲) زمان‌بندی فعال، ۳) قانون سطح باتری/شارژ، ۴) حالت پیش‌فرض متعادل."
                    } else {
                        "Priority order: 1) Manual override, 2) Active time schedule, 3) Battery / charging rule, 4) Default Balanced."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                )
                Text(
                    text = if (isFa) {
                        "توجه: Doze، ذخیره انرژی اندروید و محدودیت‌های پس‌زمینه سازنده گوشی ممکن است حتی در حالت حداکثر نظارت باعث تأخیر شوند. هیچ حالتی نرخ نوسازی نمایشگر را اجباری تغییر نمی‌دهد."
                    } else {
                        "Note: Android Doze, system Power Saver, and OEM background limits may delay checks even in Maximum Enforcement. No mode forces display refresh rate."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                )
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = {
                        dispatchHaptic(HapticEvent.WARNING, null)
                        showResetConfirm = true
                    },
                    shape = RoundedCornerShape(FocusRadius.pill),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("perf_reset_defaults_button"),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isFa) "بازنشانی به حالت پیش‌فرض (متعادل)" else "Reset performance modes to default")
                }
            }
        }
    }

    // Consent confirmation dialog
    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = {
                showConsentDialog = false
                pendingConsentAction = null
            },
            title = {
                Text(if (isFa) "تأیید تغییر خودکار حالت‌ها" else "Allow automatic mode switching?")
            },
            text = {
                Text(
                    if (isFa) {
                        "با تأیید شما، برنامه فقط بر اساس زمان‌بندی یا سطح باتری که خودتان تنظیم کرده‌اید بین حالت‌ها جابه‌جا می‌شود و همیشه نوار وضعیت شفاف نمایش می‌دهد. هر زمان می‌توانید با انتخاب دستی آن را لغو کنید."
                    } else {
                        "Sync will only switch modes based on the schedule or battery thresholds you enable, and will always show a status banner. Selecting a mode manually always takes priority."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dispatchHaptic(HapticEvent.SUCCESS, null)
                        showConsentDialog = false
                        val act = pendingConsentAction
                        pendingConsentAction = null
                        act?.invoke()
                    },
                    modifier = Modifier.testTag("perf_consent_dialog_confirm"),
                ) {
                    Text(if (isFa) "تأیید و فعال‌سازی" else "Allow")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        dispatchHaptic(HapticEvent.LIGHT_TAP, null)
                        showConsentDialog = false
                        pendingConsentAction = null
                    },
                    modifier = Modifier.testTag("perf_consent_dialog_cancel"),
                ) {
                    Text(if (isFa) "فعلاً نه" else "Not now")
                }
            },
        )
    }

    // Reset confirmation dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(if (isFa) "بازنشانی تنظیمات عملکرد؟" else "Reset performance settings?") },
            text = {
                Text(
                    if (isFa) {
                        "حالت فعال به «متعادل» بازمی‌گردد و قوانین خودکار و زمان‌بندی غیرفعال می‌شوند. قوانین محدودیت برنامه‌ها دست‌نخورده باقی می‌مانند."
                    } else {
                        "Mode resets to Balanced and auto-rules/schedule are turned off. Your app limits and shared time balance are untouched."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                        showResetConfirm = false
                        onResetToDefaults()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("perf_reset_dialog_confirm"),
                ) {
                    Text(if (isFa) "بازنشانی" else "Reset")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirm = false },
                    modifier = Modifier.testTag("perf_reset_dialog_cancel"),
                ) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            },
        )
    }

    // Simple accessible hour selector dialog for day/night schedule
    editingTimeTarget?.let { target ->
        val initialHour = (if (target == TimeTarget.DAY_START) prefs.perfDayStartMin else prefs.perfNightStartMin) / 60
        var selectedHour by remember(target, initialHour) { mutableIntStateOf(initialHour) }
        AlertDialog(
            onDismissRequest = { editingTimeTarget = null },
            title = {
                Text(
                    when (target) {
                        TimeTarget.DAY_START -> if (isFa) "ساعت شروع روز" else "Day start hour"
                        TimeTarget.NIGHT_START -> if (isFa) "ساعت شروع شب" else "Night start hour"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "%02d:00".format(selectedHour),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary,
                    )
                    Slider(
                        value = selectedHour.toFloat(),
                        onValueChange = { selectedHour = it.roundToInt().coerceIn(0, 23) },
                        valueRange = 0f..23f,
                        steps = 22,
                        modifier = Modifier.testTag("perf_schedule_hour_slider"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        dispatchHaptic(HapticEvent.SELECTION, null)
                        val newMin = selectedHour * 60
                        if (target == TimeTarget.DAY_START) {
                            onSetSchedule(prefs.perfScheduleEnabled, newMin, prefs.perfNightStartMin, prefs.perfDayMode, prefs.perfNightMode)
                        } else {
                            onSetSchedule(prefs.perfScheduleEnabled, prefs.perfDayStartMin, newMin, prefs.perfDayMode, prefs.perfNightMode)
                        }
                        editingTimeTarget = null
                    },
                    modifier = Modifier.testTag("perf_schedule_hour_confirm"),
                ) {
                    Text(if (isFa) "ذخیره" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTimeTarget = null }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            },
        )
    }
}

private enum class TimeTarget { DAY_START, NIGHT_START }

@Composable
private fun PerformanceModeCard(
    mode: PerformanceMode,
    isActive: Boolean,
    isManualOverride: Boolean,
    isFa: Boolean,
    onSelect: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    val accent = modeAccentColor(mode, tokens.primary, tokens.accent, tokens.online)
    val borderColor = if (isActive) accent else tokens.glassBorder
    val containerColor = if (isActive) accent.copy(alpha = 0.08f) else tokens.glassSurface

    Surface(
        shape = RoundedCornerShape(FocusRadius.xl),
        color = containerColor,
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FocusRadius.xl))
            .clickable(onClick = onSelect)
            .testTag("perf_mode_card_${mode.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(modeIcon(mode), contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.title(isFa),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                    Text(
                        text = if (isFa) "مصرف باتری: ${mode.batteryCostFa} · واکنش: ${mode.responseSpeedFa}"
                        else "Battery: ${mode.batteryCostEn} · Response: ${mode.responseSpeedEn}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (isActive) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isFa) "حالت فعال" else "Active mode",
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Text(
                text = mode.description(isFa),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
            )

            mode.impactBullets(isFa).forEach { bullet ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("•", style = MaterialTheme.typography.bodySmall, color = accent, fontWeight = FontWeight.Bold)
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textPrimary.copy(alpha = 0.88f),
                    )
                }
            }

            if (isManualOverride) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.pill),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = if (isFa) "انتخاب دستی فعال است" else "Manual override active",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeMiniChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(FocusRadius.pill),
        color = if (selected) tokens.primarySoft else tokens.tileSurface,
        border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.glassBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(FocusRadius.pill))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) tokens.primary else tokens.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/**
 * Compact clickable pill shown on the Dashboard status row so users always see
 * which device-local mode is active (and any auto-rule / OS Power Saver notice).
 */
@Composable
fun ActivePerformanceModePill(
    resolvedState: ResolvedPerformanceState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val accent = modeAccentColor(resolvedState.activeMode, tokens.primary, tokens.accent, tokens.online)
    val badgeSuffix = when {
        resolvedState.awaitingConsentForAutoRules -> if (isFa) " · پیشنهاد" else " · Suggested"
        resolvedState.isAutoSwitched -> if (isFa) " · خودکار" else " · Auto"
        resolvedState.isDelayedByOs -> if (isFa) " · تأخیر سیستم" else " · OS limit"
        else -> ""
    }

    Surface(
        shape = RoundedCornerShape(FocusRadius.pill),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = modifier
            .clip(RoundedCornerShape(FocusRadius.pill))
            .clickable(onClick = onClick)
            .testTag("dashboard_perf_mode_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = modeIcon(resolvedState.activeMode),
                contentDescription = if (isFa) "حالت عملکرد" else "Performance mode",
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "${resolvedState.activeMode.shortTitle(isFa)}$badgeSuffix",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Compact read-only banner shown in DevicesHubScreen clarifying that this device's
 * Performance Mode is strictly local and does not alter other devices or split
 * the shared time balance.
 */
@Composable
fun DeviceLocalPerformanceBanner(
    resolvedState: ResolvedPerformanceState,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val accent = modeAccentColor(resolvedState.activeMode, tokens.primary, tokens.accent, tokens.online)
    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(FocusRadius.lg))
            .clickable(onClick = onOpenSettings)
            .testTag("devices_perf_mode_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(modeIcon(resolvedState.activeMode), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "این گوشی: ${resolvedState.activeMode.titleFa}" else "This phone: ${resolvedState.activeMode.titleEn}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                )
                Text(
                    text = if (isFa) "حالت محلی است؛ سایر گوشی‌ها و موجودی مشترک تغییر نمی‌کنند."
                    else "Device-local only; linked phones & shared balance stay unaffected.",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                )
            }
            Text(
                text = if (isFa) "تنظیم" else "Edit",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primary,
            )
        }
    }
}

private fun modeIcon(mode: PerformanceMode): ImageVector = when (mode) {
    PerformanceMode.MAXIMUM_ENFORCEMENT -> Icons.Rounded.Bolt
    PerformanceMode.BALANCED -> Icons.Rounded.Speed
    PerformanceMode.OPTIMIZED -> Icons.Rounded.EnergySavingsLeaf
    PerformanceMode.ULTRA_BATTERY_SAVER -> Icons.Rounded.BatterySaver
}

private fun modeAccentColor(
    mode: PerformanceMode,
    primary: Color,
    accent: Color,
    online: Color,
): Color = when (mode) {
    PerformanceMode.MAXIMUM_ENFORCEMENT -> Color(0xFFE11D48)
    PerformanceMode.BALANCED -> primary
    PerformanceMode.OPTIMIZED -> online
    PerformanceMode.ULTRA_BATTERY_SAVER -> accent
}
