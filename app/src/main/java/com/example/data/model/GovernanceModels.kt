package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// ---------------------------------------------------------------------------
// 1. Extra Time Requests (Member → Manager atomic approval, 1..120 min cap)
// ---------------------------------------------------------------------------

enum class TimeRequestStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): TimeRequestStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class TimeExtensionRequest(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val requesterUid: String = "",
    val requesterDeviceId: String = "",
    val requesterDeviceName: String = "",
    val requestedMinutes: Long = 15L,
    val reason: String = "",
    val status: String = TimeRequestStatus.PENDING.name,
    val targetPackageId: String = "", // optional; empty = shared household pool
    val targetAppLabel: String = "",
    val createdAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val decidedAtEpochMs: Long = 0L,
    val decidedByUid: String = "",
    val decidedByDeviceId: String = "",
    val decisionNote: String = "",
    val transactionId: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val decidedAt: Timestamp? = null
) {
    fun isExpiredAt(nowEpochMs: Long): Boolean =
        status == TimeRequestStatus.PENDING.name && expiresAtEpochMs > 0L && nowEpochMs >= expiresAtEpochMs
}

// ---------------------------------------------------------------------------
// 2. Immutable Shared-Time Change Ledger ("تاریخچه زمان")
// ---------------------------------------------------------------------------

enum class LedgerEventType(val labelFa: String, val labelEn: String) {
    TIMER_STARTED("شروع تایمر", "Timer started"),
    TIMER_PAUSED("توقف تایمر", "Timer paused"),
    TIMER_RESUMED("ادامه تایمر", "Timer resumed"),
    TIMER_COMPLETED("پایان تایمر", "Timer completed"),
    TIME_GRANTED("افزایش زمان", "Time granted"),
    TIME_ADJUSTED("تعدیل زمان", "Time adjusted"),
    TIME_CORRECTION("اصلاحیه تراز", "Balance correction"),
    REQUEST_CREATED("ثبت درخواست زمان", "Request created"),
    REQUEST_APPROVED("تأیید درخواست", "Request approved"),
    REQUEST_REJECTED("رد درخواست", "Request rejected"),
    REQUEST_CANCELLED("لغو درخواست", "Request cancelled"),
    DEVICE_JOINED("اتصال دستگاه", "Device joined"),
    DEVICE_REMOVED("حذف دستگاه", "Device removed"),
    DEVICE_REVOKED("لغو دسترسی دستگاه", "Device revoked"),
    POLICY_CHANGED("تغییر قانون", "Rule changed"),
    PROFILE_APPLIED("اعمال پروفایل", "Profile applied"),
    OFFLINE_RECONCILED("همگام‌سازی آفلاین", "Offline reconciled"),
    BACKUP_RESTORED("بازیابی پشتیبان", "Backup restored");

    companion object {
        fun fromRaw(raw: String?): LedgerEventType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TIME_ADJUSTED
    }
}

@Keep
@IgnoreExtraProperties
data class SharedTimeLedgerEvent(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val eventType: String = LedgerEventType.TIME_ADJUSTED.name,
    val actorUid: String = "",
    val actorRole: String = DeviceRole.MEMBER.name,
    val actorDeviceId: String = "",
    val actorDeviceName: String = "",
    val targetDeviceId: String = "",
    val previousBalanceMinutes: Long = 0L,
    val deltaMinutes: Long = 0L,
    val newBalanceMinutes: Long = 0L,
    val reason: String = "",
    val relatedRequestId: String = "",
    val relatedSessionId: String = "",
    val transactionId: String = "",
    val eventEpochMs: Long = 0L,
    val correctionOfEventId: String = "",
    @ServerTimestamp val serverTimestamp: Timestamp? = null
)

// ---------------------------------------------------------------------------
// 3. Reusable Rule Profiles (Presets + Custom CRUD + Merge/Replace Diff)
// ---------------------------------------------------------------------------

data class RuleProfilePolicySnapshot(
    val packageId: String = "",
    val appLabel: String = "",
    val category: String = AppCategory.OTHER.name,
    val listType: String = PolicyListType.LIMITED.name,
    val dailyLimitMinutes: Long = 60L,
    val weeklyLimitMinutes: Long = 420L,
    val sharedQuota: Boolean = true,
    val maxLaunchesPerDay: Long = 0L,
    val minCooldownMinutes: Long = 0L,
    val breakIntervalMinutes: Long = 30L,
    val breakDurationMinutes: Long = 5L,
    val scheduleStartMin: Long = 0L,
    val scheduleEndMin: Long = 1439L,
    val scheduleDaysMask: Long = 127L,
    val holidayExempt: Boolean = false,
    val strictLocked: Boolean = false,
    val enabled: Boolean = true
) {
    fun toAppPolicy(
        policyId: String,
        targetDeviceIds: List<String>,
        targetGroupId: String,
        version: Long,
        actorDeviceId: String,
        nowMs: Long
    ): AppPolicy = AppPolicy(
        id = policyId,
        packageId = packageId,
        appLabel = appLabel,
        category = category,
        listType = listType,
        dailyLimitMinutes = dailyLimitMinutes,
        weeklyLimitMinutes = weeklyLimitMinutes,
        sharedQuota = sharedQuota,
        targetDeviceIds = targetDeviceIds,
        targetGroupId = targetGroupId,
        maxLaunchesPerDay = maxLaunchesPerDay,
        minCooldownMinutes = minCooldownMinutes,
        breakIntervalMinutes = breakIntervalMinutes,
        breakDurationMinutes = breakDurationMinutes,
        scheduleStartMin = scheduleStartMin,
        scheduleEndMin = scheduleEndMin,
        scheduleDaysMask = scheduleDaysMask,
        holidayExempt = holidayExempt,
        strictLocked = strictLocked,
        enabled = enabled,
        version = version,
        updatedByDeviceId = actorDeviceId,
        mutationId = "prof_${nowMs}_${packageId.hashCode()}",
        isDeleted = false,
        clientUpdatedAtEpochMs = nowMs
    )

    companion object {
        fun fromAppPolicy(policy: AppPolicy): RuleProfilePolicySnapshot = RuleProfilePolicySnapshot(
            packageId = policy.packageId,
            appLabel = policy.appLabel,
            category = policy.category,
            listType = policy.listType,
            dailyLimitMinutes = policy.dailyLimitMinutes,
            weeklyLimitMinutes = policy.weeklyLimitMinutes,
            sharedQuota = policy.sharedQuota,
            maxLaunchesPerDay = policy.maxLaunchesPerDay,
            minCooldownMinutes = policy.minCooldownMinutes,
            breakIntervalMinutes = policy.breakIntervalMinutes,
            breakDurationMinutes = policy.breakDurationMinutes,
            scheduleStartMin = policy.scheduleStartMin,
            scheduleEndMin = policy.scheduleEndMin,
            scheduleDaysMask = policy.scheduleDaysMask,
            holidayExempt = policy.holidayExempt,
            strictLocked = policy.strictLocked,
            enabled = policy.enabled
        )
    }
}

enum class ProfileApplyMode {
    MERGE,
    REPLACE
}

@Keep
@IgnoreExtraProperties
data class RuleProfile(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val name: String = "",
    val description: String = "",
    val iconKey: String = "tune",
    val accentHex: String = "#4F6EF7",
    val isSystemPreset: Boolean = false,
    val ownerUid: String = "",
    val version: Long = 1L,
    val enabled: Boolean = true,
    val policiesJson: String = "[]",
    val targetDeviceIds: List<String> = emptyList(),
    val targetGroupId: String = "",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ---------------------------------------------------------------------------
// 4. Device Health Center
// ---------------------------------------------------------------------------

enum class HealthSeverity(val labelFa: String, val labelEn: String) {
    HEALTHY("سالم", "Healthy"),
    WARNING("نیاز به بررسی", "Needs attention"),
    CRITICAL("بحرانی", "Critical"),
    OFFLINE("آفلاین", "Offline"),
    REVOKED("لغو شده", "Revoked");

    companion object {
        fun fromRaw(raw: String?): HealthSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HEALTHY
    }
}

enum class SyncFreshnessState(val labelFa: String, val labelEn: String) {
    FRESH("به‌روز", "Fresh"),
    AGING("کمی قدیمی", "Aging"),
    STALE("قدیمی (نیاز به همگام‌سازی)", "Stale"),
    NEVER("همگام نشده", "Never synced");

    companion object {
        fun fromRaw(raw: String?): SyncFreshnessState =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEVER
    }
}

enum class HealthActionType {
    OPEN_USAGE_ACCESS,
    OPEN_ACCESSIBILITY,
    OPEN_NOTIFICATIONS,
    OPEN_OVERLAY,
    OPEN_BATTERY_OPTIMIZATION,
    OPEN_EXACT_ALARM,
    OPEN_DND_ACCESS,
    RETRY_SYNC,
    NONE
}

data class HealthIssue(
    val code: String,
    val titleFa: String,
    val titleEn: String,
    val detailFa: String,
    val detailEn: String,
    val severity: HealthSeverity,
    val action: HealthActionType
)

@Keep
@IgnoreExtraProperties
data class DeviceHealthSnapshot(
    @DocumentId val deviceId: String = "",
    val householdId: String = "",
    val appVersion: String = "",
    val batteryPct: Int = -1,
    val isCharging: Boolean = false,
    val pendingQueueCount: Int = 0,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncError: String = "",
    val usageAccess: Boolean = false,
    val accessibility: Boolean = false,
    val notifications: Boolean = false,
    val overlay: Boolean = false,
    val exactAlarms: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val dndAccess: Boolean = false,
    val servicesRunning: Boolean = false,
    val freshnessState: String = SyncFreshnessState.NEVER.name,
    val severity: String = HealthSeverity.HEALTHY.name,
    val errorCode: String = "",
    val recommendedAction: String = HealthActionType.NONE.name,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ---------------------------------------------------------------------------
// 5. Encrypted Backup Envelope (.syncbak)
// ---------------------------------------------------------------------------

enum class BackupSection(val labelFa: String, val labelEn: String) {
    PROFILES("پروفایل‌های قوانین", "Rule profiles"),
    RULES("قوانین و محدودیت‌ها", "App rules & limits"),
    SCHEDULES("زمان‌بندی‌ها", "Schedules"),
    PREFERENCES("تنظیمات برنامه", "App preferences"),
    GOALS("اهداف و استریک", "Goals & streaks"),
    ARCHIVED_HISTORY("تاریخچه آرشیوشده", "Archived history")
}

enum class BackupKdfMode(val labelFa: String, val labelEn: String) {
    PBKDF2_HMAC_SHA256("رمز عبور قابل انتقال (AES-256-GCM)", "Portable password (AES-256-GCM)"),
    ANDROID_KEYSTORE("کلید امن این گوشی (Keystore)", "Local Keystore snapshot")
}

enum class BackupRestoreMode {
    MERGE,
    REPLACE
}

data class BackupEnvelope(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val cryptoAlgorithm: String = "AES-256-GCM",
    val kdf: String = BackupKdfMode.PBKDF2_HMAC_SHA256.name,
    val iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    val saltB64: String = "",
    val ivB64: String = "",
    val ciphertextB64: String = "",
    val wrappedKeyB64: String = "",
    val exportedAtEpochMs: Long = 0L,
    val appVersion: String = "2.0.0",
    val includedSections: List<String> = emptyList(),
    val sourceHouseholdHint: String = ""
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val DEFAULT_PBKDF2_ITERATIONS = 600_000
    }
}
