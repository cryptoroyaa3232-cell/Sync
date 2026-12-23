package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AppLanguage(val code: String) {
    FA("fa"),
    EN("en");

    companion object {
        fun fromRaw(raw: String?): AppLanguage =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FA
    }
}

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class OfflinePolicy {
    STRICT, FLEXIBLE;

    companion object {
        fun fromRaw(raw: String?): OfflinePolicy =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STRICT
    }
}

enum class SyncState {
    ONLINE, OFFLINE, SYNCING, SYNC_PENDING, SYNC_FAILED
}

enum class BlockReason {
    ALLOWED,
    FOCUS_MODE,
    BLACKLIST,
    SCHEDULE,
    DAILY_LIMIT,
    WEEKLY_LIMIT,
    LAUNCH_LIMIT,
    COOLDOWN,
    OFFLINE_QUOTA_EXHAUSTED,
    BEDTIME,
    DEVICE_LOCKED
}

data class PolicyEvaluationResult(
    val packageId: String,
    val isBlocked: Boolean,
    val reason: BlockReason,
    val remainingMinutes: Long,
    val reservedMinutes: Long = 0L,
    val shouldRemindBreak: Boolean = false,
    val cooldownRemainingSeconds: Long = 0L,
    val activeExtensionExpiresAtMs: Long = 0L,
    val isStrictLocked: Boolean = false
)

data class SyncFlushResult(
    val uploadedEvents: Int = 0,
    val syncedPolicies: Int = 0,
    val syncedFocusSessions: Int = 0,
    val syncedOverrides: Int = 0,
    val syncedTampers: Int = 0,
    val remainingPending: Int = 0,
    val errorMessage: String? = null
)

enum class DevicePlatform {
    ANDROID, IOS, WINDOWS, WEB;

    companion object {
        fun fromRaw(raw: String?): DevicePlatform =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANDROID
    }
}

enum class DeviceRole {
    PRIMARY, MANAGER, MEMBER;

    companion object {
        fun fromRaw(raw: String?): DeviceRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEMBER
    }
}

enum class DeviceStatus {
    ONLINE, OFFLINE, REVOKED;

    companion object {
        fun fromRaw(raw: String?): DeviceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ONLINE
    }
}

enum class AppCategory(val labelFa: String, val labelEn: String) {
    SOCIAL("شبکه‌های اجتماعی", "Social"),
    MESSAGING("پیام‌رسان‌ها", "Messaging"),
    GAMES("بازی‌ها", "Games"),
    ENTERTAINMENT("سرگرمی", "Entertainment"),
    VIDEO("ویدئو", "Video"),
    BROWSERS("مرورگرها", "Browsers"),
    EDUCATION("آموزش", "Education"),
    WORK("ابزارهای کاری", "Work Tools"),
    FINANCE("مالی", "Finance"),
    HEALTH("سلامت", "Health"),
    OTHER("سایر", "Other");

    companion object {
        fun fromRaw(raw: String?): AppCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER

        fun guessFromPackage(packageId: String, label: String): AppCategory {
            val s = "$packageId $label".lowercase()
            return when {
                listOf("instagram", "facebook", "tiktok", "twitter", "x.com", "reddit", "snapchat", "threads", "linkedin", "pinterest").any { it in s } -> SOCIAL
                listOf("telegram", "whatsapp", "signal", "messenger", "viber", "bale", "eitaa", "rubika", "discord", "slack", "sms", "messages").any { it in s } -> MESSAGING
                listOf("game", "roblox", "clash", "pubg", "cod", "minecraft", "supercell", "chess", "puzzle").any { it in s } -> GAMES
                listOf("youtube", "netflix", "twitch", "aparat", "filimo", "vimeo", "video", "mxtech", "vlc").any { it in s } -> VIDEO
                listOf("spotify", "music", "sound", "castbox", "podcast", "entertainment").any { it in s } -> ENTERTAINMENT
                listOf("chrome", "firefox", "opera", "brave", "browser", "edge", "safari", "duckduckgo").any { it in s } -> BROWSERS
                listOf("duolingo", "coursera", "udemy", "khan", "notion", "obsidian", "quizlet", "translate", "book", "kindle", "classroom", "learn").any { it in s } -> EDUCATION
                listOf("docs", "sheets", "drive", "gmail", "outlook", "calendar", "teams", "zoom", "meet", "office", "jira", "github", "notes", "keep").any { it in s } -> WORK
                listOf("bank", "pay", "wallet", "finance", "crypto", "binance", "blu", "snapp", "digipay", "investing").any { it in s } -> FINANCE
                listOf("health", "fit", "strava", "meditat", "calm", "headspace", "sleep", "run", "water").any { it in s } -> HEALTH
                else -> OTHER
            }
        }
    }
}

enum class PolicyListType(val labelFa: String, val labelEn: String) {
    LIMITED("محدودشده", "Limited"),
    ALWAYS_ALLOWED("همیشه مجاز", "Always Allowed"),
    ALWAYS_BLOCKED("همیشه مسدود", "Always Blocked"),
    FOCUS_ALLOWED("مجاز در تمرکز", "Focus Allowed");

    companion object {
        fun fromRaw(raw: String?): PolicyListType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LIMITED
    }
}

enum class CommandType {
    BLOCK_APP, UNBLOCK_APP, BLOCK_GROUP, START_FOCUS, END_FOCUS, LOCK_DEVICE, UNLOCK_DEVICE, REVOKE_DEVICE, SYNC_NOW, PING;

    companion object {
        fun fromRaw(raw: String?): CommandType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BLOCK_APP
    }
}

enum class CommandStatus {
    PENDING, DELIVERED, EXECUTED, FAILED, EXPIRED;

    companion object {
        fun fromRaw(raw: String?): CommandStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class FocusSessionStatus {
    ACTIVE, PAUSED, COMPLETED, CANCELLED;

    companion object {
        fun fromRaw(raw: String?): FocusSessionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class GoalType {
    MAX_DAILY_MINUTES, SOCIAL_UNDER_MINUTES, LIMIT_STREAK_DAYS, DAILY_FOCUS_SESSIONS;

    companion object {
        fun fromRaw(raw: String?): GoalType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MAX_DAILY_MINUTES
    }
}

enum class TamperEventType {
    PERMISSION_REVOKED, CLOCK_DRIFT, SERVICE_STOPPED, FORCE_STOP, REBOOT_RECOVERY, OFFLINE_GAP, DEVICE_REVOKED;

    companion object {
        fun fromRaw(raw: String?): TamperEventType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SERVICE_STOPPED
    }
}

enum class TamperSeverity {
    INFO, WARNING, CRITICAL;

    companion object {
        fun fromRaw(raw: String?): TamperSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
}

enum class RecommendationSource {
    GEMINI, LOCAL;

    companion object {
        fun fromRaw(raw: String?): RecommendationSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LOCAL
    }
}

enum class RecommendationStatus {
    NEW, APPLIED, DISMISSED;

    companion object {
        fun fromRaw(raw: String?): RecommendationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val offlinePolicy: String = OfflinePolicy.STRICT.name,
    val language: String = AppLanguage.FA.name,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val reduceMotion: Boolean = false,
    val blurEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class DeviceMode(val labelFa: String, val labelEn: String, val descFa: String, val descEn: String) {
    PARENT(
        "گوشی والد (مدیریت)",
        "Parent (Controller)",
        "بدون محدودیت روی این گوشی؛ فقط دستگاه‌های کودک را مدیریت و پایش می‌کند.",
        "No self-limits on this phone; monitors and controls child devices only."
    ),
    CHILD(
        "گوشی کودک (تحت کنترل)",
        "Child (Managed)",
        "قوانین والد با قفل امن و محافظت ضدتقلب روی این دستگاه اجرا می‌شوند.",
        "Parent rules and anti-tamper protection are enforced on this device."
    ),
    PERSONAL(
        "استفاده شخصی",
        "Personal Mode",
        "مدیریت زمان و جلسات تمرکز مستقل روی همین دستگاه.",
        "Manage your own screen time and focus sessions independently."
    );

    companion object {
        fun fromRaw(raw: String?): DeviceMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PERSONAL
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceRecord(
    @DocumentId val id: String = "",
    val deviceName: String = "",
    val model: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val appVersion: String = "2.0.0",
    val groupId: String = "",
    val role: String = DeviceRole.PRIMARY.name,
    val status: String = DeviceStatus.ONLINE.name,
    val todayUsageMinutes: Long = 0L,
    val policyVersion: Long = 1L,
    val pairingCode: String = "",
    val locked: Boolean = false,
    val revoked: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val batteryPct: Int = -1,
    val isCharging: Boolean = false,
    val lockSourceRole: String = "",
    val lanAddress: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val iconKey: String = "devices",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppPolicy(
    @DocumentId val id: String = "",
    val packageId: String = "",
    val appLabel: String = "",
    val category: String = AppCategory.OTHER.name,
    val listType: String = PolicyListType.LIMITED.name,
    val dailyLimitMinutes: Long = 60L,
    val weeklyLimitMinutes: Long = 420L,
    val sharedQuota: Boolean = true,
    val targetDeviceIds: List<String> = emptyList(),
    val targetGroupId: String = "",
    val maxLaunchesPerDay: Long = 0L,
    val minCooldownMinutes: Long = 0L,
    val breakIntervalMinutes: Long = 30L,
    val breakDurationMinutes: Long = 5L,
    val scheduleStartMin: Long = 0L,
    val scheduleEndMin: Long = 1439L,
    val scheduleDaysMask: Long = 127L,
    val holidayExempt: Boolean = false,
    val strictLocked: Boolean = false,
    val enabled: Boolean = true,
    val version: Long = 1L,
    val updatedByDeviceId: String = "",
    val mutationId: String = "",
    val isDeleted: Boolean = false,
    val clientUpdatedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedQuota(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val packageId: String = "",
    val consumedMinutes: Long = 0L,
    val consumedLaunches: Long = 0L,
    val deviceUsageMap: Map<String, Long> = emptyMap(),
    val writerDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsageEvent(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val idempotencyKey: String = "",
    val deviceId: String = "",
    val packageId: String = "",
    val dateKey: String = "",
    val durationSeconds: Long = 0L,
    val monotonicElapsedMs: Long = 0L,
    val launchCount: Long = 0L,
    val hourOfDay: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteCommand(
    @DocumentId val id: String = "",
    val issuerUid: String = "",
    val issuerRole: String = DeviceRole.MANAGER.name,
    val targetDeviceId: String = "",
    val targetGroupId: String = "",
    val commandType: String = CommandType.BLOCK_APP.name,
    val payload: String = "",
    val policyVersion: Long = 1L,
    val status: String = CommandStatus.PENDING.name,
    val failureReason: String = "",
    val executedAtEpochMs: Long = 0L,
    val signatureHash: String = "",
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FocusSession(
    @DocumentId val id: String = "",
    val title: String = "",
    val durationMinutes: Long = 25L,
    val remainingSeconds: Long = 1500L,
    val status: String = FocusSessionStatus.ACTIVE.name,
    val blockedPackages: List<String> = emptyList(),
    val allowedEssentials: List<String> = emptyList(),
    val strictMode: Boolean = false,
    val crossDevice: Boolean = true,
    val participatingDeviceIds: List<String> = emptyList(),
    val startedAtEpochMs: Long = 0L,
    val endsAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GoalRecord(
    @DocumentId val id: String = "",
    val titleKey: String = "",
    val goalType: String = GoalType.MAX_DAILY_MINUTES.name,
    val targetValue: Long = 300L,
    val currentValue: Long = 0L,
    val streakDays: Long = 0L,
    val unlocked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TamperEvent(
    @DocumentId val id: String = "",
    val eventType: String = TamperEventType.SERVICE_STOPPED.name,
    val deviceId: String = "",
    val detail: String = "",
    val severity: String = TamperSeverity.INFO.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OverrideLog(
    @DocumentId val id: String = "",
    val packageId: String = "",
    val durationMinutes: Long = 5L,
    val reason: String = "",
    val deviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SmartRecommendation(
    @DocumentId val id: String = "",
    val title: String = "",
    val rationale: String = "",
    val suggestedPackageId: String = "",
    val suggestedAppLabel: String = "",
    val suggestedLimitMinutes: Long = 30L,
    val source: String = RecommendationSource.LOCAL.name,
    val status: String = RecommendationStatus.NEW.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class InstalledAppInfo(
    val packageId: String,
    val label: String,
    val category: AppCategory,
    val todayMinutes: Long = 0L,
    val todayLaunches: Long = 0L,
    val displayCategory: WellbeingAppCategory = WellbeingAppCategory.fromAppCategory(category)
)

data class LocalAppUsageSummary(
    val totalMinutesToday: Long,
    val perAppMinutes: Map<String, Long>,
    val perAppLaunches: Map<String, Long>,
    val hourlyMinutes: List<Long>,
    val weeklyDailyMinutes: List<Long>,
    val hasUsagePermission: Boolean,
    val unlockCountToday: Long = 0L,
    val totalLaunchesToday: Long = 0L,
    val yesterdayTotalMinutes: Long = 0L,
    val lastWeekTotalMinutes: Long = 0L,
    val nightUsageMinutes: Long = 0L
)

enum class FocusProfile(val labelFa: String, val labelEn: String) {
    NONE("عادی", "Standard"),
    STUDY("مطالعه", "Study"),
    WORK("کار", "Work"),
    SLEEP("خواب", "Sleep"),
    PERSONAL("زمان شخصی", "Personal");

    companion object {
        fun fromRaw(raw: String?): FocusProfile =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class FocusModeType(val labelFa: String, val labelEn: String, val defaultMinutes: Long) {
    DEEP_FOCUS("تمرکز عمیق", "Deep Focus", 45L),
    POMODORO("پومودورو", "Pomodoro", 25L),
    CUSTOM("سفارشی", "Custom", 30L)
}

data class PermissionStatuses(
    val usageAccess: Boolean = false,
    val notifications: Boolean = false,
    val overlay: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val exactAlarms: Boolean = false,
    val dndAccess: Boolean = false,
    val accessibilityService: Boolean = false
) {
    val grantedCount: Int
        get() = listOf(usageAccess, notifications, overlay, batteryUnrestricted, exactAlarms, dndAccess, accessibilityService).count { it }
    val totalCount: Int = 7
}
