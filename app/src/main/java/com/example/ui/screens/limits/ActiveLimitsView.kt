package com.example.ui.screens.limits

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.PolicyListType
import com.example.data.model.SharedQuota
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings

/**
 * Organized list of all active and paused LimitTimerRules with toggle switch,
 * progress bar, edit action, and overflow menu (Edit, Duplicate, Delete).
 */
@Composable
fun ActiveLimitsView(
    installedApps: List<InstalledAppInfo>,
    limitRules: List<LimitTimerRule>,
    quotas: List<SharedQuota>,
    usageSummary: LocalAppUsageSummary,
    onBack: () -> Unit,
    onCreateTimer: () -> Unit,
    onEditTimer: (LimitTimerRule) -> Unit,
    onToggleRule: (LimitTimerRule, Boolean) -> Unit,
    onDuplicateRule: (LimitTimerRule) -> Unit,
    onDeleteRule: (LimitTimerRule) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val isFa = lang == AppLanguage.FA

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
    ) {
        // Clean secondary top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("active_limits_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = if (isFa) "بازگشت" else "Back",
                    tint = WellbeingPalette.primaryText()
                )
            }
            Text(
                text = if (isFa) "محدودیت‌های فعال" else "App timers",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = WellbeingPalette.primaryText(),
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
            )
            IconButton(
                onClick = onCreateTimer,
                modifier = Modifier.testTag("active_limits_add_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = if (isFa) "محدودیت جدید" else "Add timer",
                    tint = WellbeingPalette.primaryText()
                )
            }
        }

        if (limitRules.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = WellbeingPalette.secondaryText(),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (isFa) "هیچ محدودیتی ثبت نشده است" else "No app timers created yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = WellbeingPalette.primaryText()
                    )
                    Button(
                        onClick = onCreateTimer,
                        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WellbeingPalette.accent(),
                            contentColor = WellbeingPalette.onAccent()
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFa) "ایجاد اولین محدودیت" else "Create first timer")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(limitRules, key = { it.id }) { rule ->
                    ActiveLimitRuleCard(
                        rule = rule,
                        apps = installedApps,
                        quotas = quotas,
                        usageSummary = usageSummary,
                        onEdit = { onEditTimer(rule) },
                        onToggle = { onToggleRule(rule, it) },
                        onDuplicate = { onDuplicateRule(rule) },
                        onDelete = { onDeleteRule(rule) }
                    )
                }
                item { Spacer(modifier = Modifier.height(28.dp)) }
            }
        }
    }
}

@Composable
private fun ActiveLimitRuleCard(
    rule: LimitTimerRule,
    apps: List<InstalledAppInfo>,
    quotas: List<SharedQuota>,
    usageSummary: LocalAppUsageSummary,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val isFa = lang == AppLanguage.FA
    var menuExpanded by remember { mutableStateOf(false) }

    val consumed = remember(rule, apps, quotas, usageSummary) {
        computeRuleConsumedMinutes(rule, apps, quotas, usageSummary)
    }
    val remaining = if (rule.dailyLimitMinutes > 0L) (rule.dailyLimitMinutes - consumed).coerceAtLeast(0L) else 0L
    val progress = when {
        rule.listType == PolicyListType.ALWAYS_BLOCKED -> 1f
        rule.listType == PolicyListType.ALWAYS_ALLOWED -> 0f
        rule.dailyLimitMinutes > 0L -> (consumed.toFloat() / rule.dailyLimitMinutes.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(420),
        label = "active_limit_progress"
    )

    val appSummary = remember(rule, apps, isFa) {
        val parts = (rule.categories.map { if (isFa) it.labelFa else it.labelEn } +
            rule.packageIds.map { p -> apps.firstOrNull { it.packageId == p }?.label ?: p.substringAfterLast('.') }).distinct()
        if (parts.isEmpty()) if (isFa) "بدون برنامه" else "No apps"
        else if (parts.size <= 3) parts.joinToString(if (isFa) "، " else ", ")
        else parts.take(2).joinToString(if (isFa) "، " else ", ") + " +${parts.size - 2}"
    }

    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.xl),
        color = WellbeingPalette.cardSurface(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_limit_card_${rule.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WellbeingRuleIconBadge(rule = rule, apps = apps, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.displayTitle(apps, isFa),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (rule.enabled) WellbeingPalette.primaryText() else WellbeingPalette.secondaryText(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = appSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = WellbeingPalette.secondaryText(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                com.example.ui.components.FocusToggleSwitch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    contentDescriptionLabel = rule.name,
                    modifier = Modifier.testTag("active_limit_toggle_${rule.id}")
                )
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("active_limit_menu_${rule.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = if (isFa) "گزینه‌های بیشتر" else "More options",
                            tint = WellbeingPalette.secondaryText()
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isFa) "ویرایش" else "Edit") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFa) "کپی محدودیت" else "Duplicate") },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFa) "حذف" else "Delete", color = com.example.ui.theme.LocalGlassTokens.current.danger) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = com.example.ui.theme.LocalGlassTokens.current.danger) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.sm)),
                color = when {
                    !rule.enabled -> WellbeingPalette.secondaryText().copy(alpha = 0.4f)
                    rule.listType == PolicyListType.ALWAYS_BLOCKED -> com.example.ui.theme.LocalGlassTokens.current.danger
                    progress >= 0.9f -> com.example.ui.theme.LocalGlassTokens.current.warning
                    else -> WellbeingPalette.accent()
                },
                trackColor = WellbeingPalette.progressTrack(),
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (rule.listType) {
                        PolicyListType.ALWAYS_BLOCKED -> if (isFa) "همیشه مسدود" else "Always blocked"
                        PolicyListType.ALWAYS_ALLOWED -> if (isFa) "همیشه مجاز" else "Always allowed"
                        else -> if (isFa) {
                            "${formatDuration(consumed, strings)} از ${formatDuration(rule.dailyLimitMinutes, strings)}"
                        } else {
                            "${formatDuration(consumed, strings)} / ${formatDuration(rule.dailyLimitMinutes, strings)}"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WellbeingPalette.secondaryText()
                )
                Text(
                    text = when (rule.listType) {
                        PolicyListType.ALWAYS_BLOCKED -> if (isFa) "مسدود" else "Blocked"
                        PolicyListType.ALWAYS_ALLOWED -> if (isFa) "مجاز" else "Allowed"
                        else -> if (isFa) "${formatDuration(remaining, strings)} باقی" else "${formatDuration(remaining, strings)} left"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (rule.enabled && remaining == 0L && rule.listType != PolicyListType.ALWAYS_ALLOWED) {
                        com.example.ui.theme.LocalGlassTokens.current.danger
                    } else WellbeingPalette.primaryText()
                )
            }

            if (rule.schedules.isNotEmpty() || rule.strictLocked || rule.sharedQuota) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rule.primarySchedule()?.let { sch ->
                        Surface(
                            shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.sm),
                            color = WellbeingPalette.subtleSurface()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = WellbeingPalette.accent(),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = sch.formattedRange(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WellbeingPalette.secondaryText()
                                )
                            }
                        }
                    }
                    if (rule.strictLocked) {
                        Surface(
                            shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.sm),
                            color = com.example.ui.theme.LocalGlassTokens.current.danger.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = if (isFa) "سخت‌گیرانه" else "Strict",
                                style = MaterialTheme.typography.labelSmall,
                                color = com.example.ui.theme.LocalGlassTokens.current.danger,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (rule.sharedQuota) {
                        Surface(
                            shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.sm),
                            color = WellbeingPalette.subtleSurface()
                        ) {
                            Text(
                                text = if (isFa) "مشترک" else "Shared",
                                style = MaterialTheme.typography.labelSmall,
                                color = WellbeingPalette.accent(),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
