package com.example.domain

import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceHealthSnapshot
import com.example.data.model.DeviceRecord
import com.example.data.model.HealthActionType
import com.example.data.model.HealthIssue
import com.example.data.model.HealthSeverity
import com.example.data.model.PermissionStatuses
import com.example.data.model.PresenceState
import com.example.data.model.SyncFreshnessState

/**
 * Evaluates real device telemetry, permission flags, sync freshness, and queue backlog into
 * actionable health diagnostics with deduplicated alert keys.
 */
object HealthMonitorEngine {

    const val FRESH_THRESHOLD_MS: Long = 5L * 60_000L
    const val AGING_THRESHOLD_MS: Long = 20L * 60_000L
    const val ALERT_DEDUPE_COOLDOWN_MS: Long = 6L * 60L * 60_000L // 6h

    data class EvaluatedDeviceHealth(
        val deviceId: String,
        val deviceName: String,
        val severity: HealthSeverity,
        val freshness: SyncFreshnessState,
        val issues: List<HealthIssue>,
        val scorePct: Int
    ) {
        val alertKey: String
            get() = "$deviceId:${severity.name}:${issues.sortedBy { it.code }.joinToString(",") { it.code }}"
    }

    fun evaluateFreshness(lastSyncEpochMs: Long, nowEpochMs: Long): SyncFreshnessState {
        if (lastSyncEpochMs <= 0L) return SyncFreshnessState.NEVER
        val age = (nowEpochMs - lastSyncEpochMs).coerceAtLeast(0L)
        return when {
            age <= FRESH_THRESHOLD_MS -> SyncFreshnessState.FRESH
            age <= AGING_THRESHOLD_MS -> SyncFreshnessState.AGING
            else -> SyncFreshnessState.STALE
        }
    }

    fun evaluateLocalDevice(
        deviceId: String,
        deviceName: String,
        permissions: PermissionStatuses,
        batteryPct: Int,
        isCharging: Boolean,
        pendingQueueCount: Int,
        lastSyncEpochMs: Long,
        lastSyncError: String?,
        accessibilityRunning: Boolean,
        nowEpochMs: Long
    ): EvaluatedDeviceHealth {
        val issues = mutableListOf<HealthIssue>()
        if (!permissions.usageAccess) {
            issues += HealthIssue(
                code = "PERM_USAGE",
                titleFa = "دسترسی آمار مصرف غیرفعال است",
                titleEn = "Usage Access disabled",
                detailFa = "بدون این دسترسی، محاسبه دقیق زمان مصرف و اعمال سهمیه ممکن نیست.",
                detailEn = "Accurate screen-time tracking and shared quotas require Usage Access.",
                severity = HealthSeverity.CRITICAL,
                action = HealthActionType.OPEN_USAGE_ACCESS
            )
        }
        if (!permissions.accessibilityService || !accessibilityRunning) {
            issues += HealthIssue(
                code = "PERM_A11Y",
                titleFa = "سرویس دسترسی‌پذیری متوقف است",
                titleEn = "Accessibility service inactive",
                detailFa = "برای قفل آنی برنامه‌ها در زمان رسیدن به سقف مصرف، سرویس را فعال کنید.",
                detailEn = "Enable the Accessibility service for instant app enforcement.",
                severity = HealthSeverity.CRITICAL,
                action = HealthActionType.OPEN_ACCESSIBILITY
            )
        }
        if (!permissions.overlay) {
            issues += HealthIssue(
                code = "PERM_OVERLAY",
                titleFa = "مجوز نمایش روی سایر برنامه‌ها",
                titleEn = "Display over other apps off",
                detailFa = "برای نمایش صفحه قفل روی برنامه‌های محدودشده توصیه می‌شود.",
                detailEn = "Recommended to show the block shield reliably over restricted apps.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.OPEN_OVERLAY
            )
        }
        if (!permissions.batteryUnrestricted) {
            issues += HealthIssue(
                code = "PERM_BATTERY",
                titleFa = "محدودیت باتری فعال است",
                titleEn = "Battery optimization active",
                detailFa = "ممکن است سیستم سرویس محافظت را در پس‌زمینه متوقف کند.",
                detailEn = "OS battery optimization may stop background enforcement services.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.OPEN_BATTERY_OPTIMIZATION
            )
        }
        if (!permissions.notifications) {
            issues += HealthIssue(
                code = "PERM_NOTIF",
                titleFa = "اعلان‌ها غیرفعال هستند",
                titleEn = "Notifications disabled",
                detailFa = "هشدار استراحت و وضعیت همگام‌سازی نمایش داده نمی‌شود.",
                detailEn = "Break reminders and sync alerts will not be shown.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.OPEN_NOTIFICATIONS
            )
        }
        if (!permissions.exactAlarms) {
            issues += HealthIssue(
                code = "PERM_ALARM",
                titleFa = "مجوز زنگ دقیق غیرفعال است",
                titleEn = "Exact alarms restricted",
                detailFa = "شروع و پایان دقیق زمان‌بندی خواب ممکن است با تأخیر انجام شود.",
                detailEn = "Scheduled lock windows may trigger slightly late.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.OPEN_EXACT_ALARM
            )
        }
        if (batteryPct in 1..15 && !isCharging) {
            issues += HealthIssue(
                code = "LOW_BATTERY",
                titleFa = "شارژ باتری کم است ($batteryPct%)",
                titleEn = "Low battery ($batteryPct%)",
                detailFa = "در شارژ پایین، همگام‌سازی با حالت کم‌مصرف انجام می‌شود.",
                detailEn = "Sync operates conservatively while battery is critically low.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.NONE
            )
        }
        if (!lastSyncError.isNullOrBlank()) {
            issues += HealthIssue(
                code = "SYNC_ERROR",
                titleFa = "خطای همگام‌سازی",
                titleEn = "Sync error detected",
                detailFa = lastSyncError.take(160),
                detailEn = lastSyncError.take(160),
                severity = HealthSeverity.WARNING,
                action = HealthActionType.RETRY_SYNC
            )
        }
        if (pendingQueueCount > 20) {
            issues += HealthIssue(
                code = "QUEUE_BACKLOG",
                titleFa = "صف آفلاین شلوغ ($pendingQueueCount مورد)",
                titleEn = "Offline queue backlog ($pendingQueueCount items)",
                detailFa = "با اتصال پایدار اینترنت، صف به‌صورت خودکار ارسال می‌شود.",
                detailEn = "Pending records will flush automatically once online.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.RETRY_SYNC
            )
        }

        val freshness = evaluateFreshness(lastSyncEpochMs, nowEpochMs)
        if (freshness == SyncFreshnessState.STALE) {
            issues += HealthIssue(
                code = "SYNC_STALE",
                titleFa = "داده‌ها قدیمی هستند",
                titleEn = "Sync data is stale",
                detailFa = "بیش از ۲۰ دقیقه از آخرین همگام‌سازی موفق گذشته است.",
                detailEn = "More than 20 minutes since the last successful sync.",
                severity = HealthSeverity.WARNING,
                action = HealthActionType.RETRY_SYNC
            )
        }

        val overall = when {
            issues.any { it.severity == HealthSeverity.CRITICAL } -> HealthSeverity.CRITICAL
            issues.isNotEmpty() -> HealthSeverity.WARNING
            else -> HealthSeverity.HEALTHY
        }

        val penalty = issues.sumOf { if (it.severity == HealthSeverity.CRITICAL) 25 else 8 }
        val score = (100 - penalty).coerceIn(0, 100)

        return EvaluatedDeviceHealth(
            deviceId = deviceId,
            deviceName = deviceName,
            severity = overall,
            freshness = freshness,
            issues = issues,
            scorePct = score
        )
    }

    fun evaluateRemoteDevice(
        device: DeviceRecord,
        snapshot: DeviceHealthSnapshot?,
        nowEpochMs: Long
    ): EvaluatedDeviceHealth {
        val presence = CrossDeviceEngine.computePresence(device, nowEpochMs)
        val lastSyncMs = snapshot?.lastSyncEpochMs?.takeIf { it > 0L } ?: device.lastSyncEpochMs
        val freshness = evaluateFreshness(lastSyncMs, nowEpochMs)
        if (presence == PresenceState.REVOKED) {
            return EvaluatedDeviceHealth(
                deviceId = device.id,
                deviceName = device.deviceName.ifBlank { device.model },
                severity = HealthSeverity.REVOKED,
                freshness = freshness,
                issues = emptyList(),
                scorePct = 0
            )
        }

        val issues = mutableListOf<HealthIssue>()
        if (presence == PresenceState.OFFLINE) {
            issues += HealthIssue(
                code = "DEV_OFFLINE",
                titleFa = "دستگاه آفلاین است",
                titleEn = "Device offline",
                detailFa = "آخرین ارتباط: ${CrossDeviceEngine.formatRelativeLastSeen(lastSyncMs, nowEpochMs, true)}",
                detailEn = "Last seen: ${CrossDeviceEngine.formatRelativeLastSeen(lastSyncMs, nowEpochMs, false)}",
                severity = HealthSeverity.OFFLINE,
                action = HealthActionType.RETRY_SYNC
            )
        }
        if (snapshot != null) {
            if (!snapshot.usageAccess) {
                issues += HealthIssue("PERM_USAGE", "عدم دسترسی آمار مصرف", "Usage Access missing", "گزارش مصرف ممکن است ناقص باشد.", "Usage reporting may be incomplete.", HealthSeverity.CRITICAL, HealthActionType.NONE)
            }
            if (!snapshot.accessibility) {
                issues += HealthIssue("PERM_A11Y", "سرویس دسترسی‌پذیری خاموش", "Accessibility off", "اجرای قفل لحظه‌ای روی این دستگاه متوقف است.", "Instant enforcement is paused on this device.", HealthSeverity.CRITICAL, HealthActionType.NONE)
            }
            if (snapshot.lastSyncError.isNotBlank()) {
                issues += HealthIssue("SYNC_ERROR", "خطای همگام‌سازی", "Sync error", snapshot.lastSyncError.take(140), snapshot.lastSyncError.take(140), HealthSeverity.WARNING, HealthActionType.RETRY_SYNC)
            }
            if (snapshot.pendingQueueCount > 15) {
                issues += HealthIssue("QUEUE_BACKLOG", "صف ارسال معوق (${snapshot.pendingQueueCount})", "Pending sync queue (${snapshot.pendingQueueCount})", "منتظر اتصال پایدار اینترنت", "Waiting for stable connection", HealthSeverity.WARNING, HealthActionType.NONE)
            }
        }
        val bat = snapshot?.batteryPct ?: device.batteryPct
        val charging = snapshot?.isCharging ?: device.isCharging
        if (bat in 1..15 && !charging) {
            issues += HealthIssue("LOW_BATTERY", "باتری ضعیف ($bat%)", "Low battery ($bat%)", "به شارژر متصل نیست.", "Not charging.", HealthSeverity.WARNING, HealthActionType.NONE)
        }

        val overall = when {
            issues.any { it.severity == HealthSeverity.CRITICAL } -> HealthSeverity.CRITICAL
            presence == PresenceState.OFFLINE -> HealthSeverity.OFFLINE
            issues.isNotEmpty() -> HealthSeverity.WARNING
            else -> HealthSeverity.HEALTHY
        }
        val penalty = issues.sumOf {
            when (it.severity) {
                HealthSeverity.CRITICAL -> 25
                HealthSeverity.OFFLINE -> 15
                else -> 8
            }
        }
        return EvaluatedDeviceHealth(
            deviceId = device.id,
            deviceName = device.deviceName.ifBlank { device.model },
            severity = overall,
            freshness = freshness,
            issues = issues,
            scorePct = (100 - penalty).coerceIn(0, 100)
        )
    }

    /**
     * Suppresses duplicate health alerts until the issue key changes or cooldown elapses.
     */
    fun shouldEmitAlert(
        newAlertKey: String,
        lastAlertKey: String?,
        lastAlertEpochMs: Long,
        nowEpochMs: Long,
        cooldownMs: Long = ALERT_DEDUPE_COOLDOWN_MS
    ): Boolean {
        if (newAlertKey.isBlank()) return false
        if (newAlertKey != lastAlertKey) return true
        return (nowEpochMs - lastAlertEpochMs) >= cooldownMs
    }
}
