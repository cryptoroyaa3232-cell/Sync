package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.PermissionStatuses
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens

/**
 * Live card showing whether real background app-blocking protection is active
 * and highlighting any missing system permissions (Usage Access, Overlay, Notifications, Battery).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProtectionStatusCard(
    isProtectionActive: Boolean,
    permissionStatuses: PermissionStatuses,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val coreReady = permissionStatuses.usageAccess && permissionStatuses.overlay && permissionStatuses.accessibilityService
    val isHealthy = isProtectionActive && coreReady
    val accent = when {
        isHealthy -> tokens.online
        permissionStatuses.usageAccess || permissionStatuses.accessibilityService -> tokens.warning
        else -> tokens.danger
    }

    Surface(
        shape = RoundedCornerShape(FocusRadius.hero),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Rounded.Shield else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isHealthy -> if (isFa) "محافظت پس‌زمینه فعال است" else "Background protection active"
                            permissionStatuses.usageAccess -> if (isFa) "نیازمند تکمیل مجوزها" else "Finish permission setup"
                            else -> if (isFa) "مسدودسازی واقعی غیرفعال است" else "Real blocking needs setup"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (isFa) {
                            "${permissionStatuses.grantedCount} از ${permissionStatuses.totalCount} مجوز فعال است"
                        } else {
                            "${permissionStatuses.grantedCount} of ${permissionStatuses.totalCount} permissions enabled"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = CircleShape,
                    modifier = Modifier.testTag("protection_setup_button")
                ) {
                    Text(
                        text = if (isHealthy) (if (isFa) "بررسی" else "Check") else (if (isFa) "فعال‌سازی" else "Fix"),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!isHealthy) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPermChip(if (isFa) "دسترسی‌پذیری" else "Instant", permissionStatuses.accessibilityService)
                    MiniPermChip(if (isFa) "آمار مصرف" else "Usage", permissionStatuses.usageAccess)
                    MiniPermChip(if (isFa) "نمایش روی اپ" else "Overlay", permissionStatuses.overlay)
                    MiniPermChip(if (isFa) "اعلان" else "Alerts", permissionStatuses.notifications)
                    MiniPermChip(if (isFa) "باتری آزاد" else "Battery", permissionStatuses.batteryUnrestricted)
                    MiniPermChip(if (isFa) "مزاحم نشوید" else "DND", permissionStatuses.dndAccess)
                }
                Text(
                    text = if (isFa) {
                        "در گوشی‌های شیائومی، سامسونگ و هواوی، گزینه «اجرای خودکار / بدون محدودیت باتری» را روشن کنید تا سرویس متوقف نشود."
                    } else {
                        "On Xiaomi/Samsung/Huawei, allow unrestricted battery/autostart so background blocking stays alive."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        }
    }
}

@Composable
private fun MiniPermChip(label: String, granted: Boolean) {
    val tokens = LocalGlassTokens.current
    val color = if (granted) tokens.online else tokens.textMuted
    Surface(
        shape = CircleShape,
        color = if (granted) tokens.online.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (granted) tokens.online.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = if (granted) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

/**
 * Displays remaining weekly extension quotas for all 5 tiers (5m, 10m, 30m, 1h, Unlimited today)
 * and lets the user edit the weekly counts once per month (30-day anti-tamper lock).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtensionQuotaCard(
    quotaState: ExtensionQuotaState,
    onSaveQuotas: (Map<ExtensionTier, Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val nowWall = System.currentTimeMillis()
    val nowElapsed = SystemClock.elapsedRealtime()
    val weekKey = ExtensionQuotaManager.currentWeekKey(nowWall)
    val isLocked = quotaState.config.isEditLocked(nowWall, nowElapsed)
    val remainingLockDays = quotaState.config.remainingLockDays(nowWall, nowElapsed)

    var isEditing by remember { mutableStateOf(false) }
    var draftLimits by remember(quotaState.config) {
        mutableStateOf(ExtensionTier.entries.associateWith { quotaState.config.limitFor(it) })
    }

    Surface(
        shape = RoundedCornerShape(FocusRadius.hero),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tokens.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreTime,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "سهمیه هفتگی تمدیدها" else "Weekly extension quotas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = if (isLocked) {
                            if (isFa) "ویرایش تا $remainingLockDays روز دیگر قفل است" else "Editing locked for $remainingLockDays days"
                        } else {
                            if (isFa) "قابل تنظیم (پس از ذخیره ۱ ماه قفل می‌شود)" else "Editable once per month"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLocked) tokens.warning else tokens.textSecondary
                    )
                }
                if (isLocked) {
                    Surface(
                        shape = CircleShape,
                        color = tokens.warning.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (isFa) "$remainingLockDays روز" else "${remainingLockDays}d",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.warning
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { isEditing = !isEditing },
                        shape = CircleShape,
                        modifier = Modifier.testTag("toggle_edit_quotas_button")
                    ) {
                        Text(if (isEditing) (if (isFa) "انصراف" else "Cancel") else (if (isFa) "ویرایش" else "Edit"))
                    }
                }
            }

            if (!isEditing) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExtensionTier.entries.forEach { tier ->
                        val left = quotaState.remainingFor(tier, weekKey)
                        val max = quotaState.config.limitFor(tier)
                        val exhausted = left == 0
                        Surface(
                            shape = CircleShape,
                            color = if (exhausted) tokens.danger.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (exhausted) tokens.danger.copy(alpha = 0.28f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = "${tier.label(isFa)}: $left/$max",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (exhausted) tokens.danger else tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExtensionTier.entries.forEachIndexed { idx, tier ->
                        val count = draftLimits[tier] ?: tier.defaultWeeklyQuota
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tier.label(isFa),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        draftLimits = draftLimits.toMutableMap().apply {
                                            put(tier, (count - 1).coerceAtLeast(0))
                                        }
                                    },
                                    modifier = Modifier.testTag("quota_dec_${tier.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    text = "$count / ${if (isFa) "هفته" else "wk"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary
                                )
                                IconButton(
                                    onClick = {
                                        draftLimits = draftLimits.toMutableMap().apply {
                                            put(tier, (count + 1).coerceAtMost(50))
                                        }
                                    },
                                    modifier = Modifier.testTag("quota_inc_${tier.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (idx < ExtensionTier.entries.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = {
                            onSaveQuotas(draftLimits)
                            isEditing = false
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_monthly_quotas_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isFa) "ذخیره و قفل تا یک ماه آینده" else "Save & lock for 30 days",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
