package com.example.externaltime

import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.PolicyListType
import java.security.MessageDigest
import java.util.UUID

/**
 * Supported and disclosed external time management source types.
 * Note: ANDROID_DIGITAL_WELLBEING is explicitly disclosed as UNSUPPORTED because Android
 * provides no public, documented API for reading App Timer configurations.
 */
enum class ExternalSourceType(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val isManualImport: Boolean,
    val supportsAutoSync: Boolean
) {
    SAF_FILE(
        id = "saf_file",
        titleFa = "فایل ساختاریافته (JSON / CSV)",
        titleEn = "Structured File (JSON / CSV)",
        isManualImport = true,
        supportsAutoSync = false
    ),
    SHARE_INTENT(
        id = "share_intent",
        titleFa = "اشتراک‌گذاری / باز کردن فایل (Intent)",
        titleEn = "Android Share / View Intent",
        isManualImport = true,
        supportsAutoSync = false
    ),
    HTTPS_API(
        id = "https_api",
        titleFa = "فید / API رسمی HTTPS",
        titleEn = "HTTPS Feed / API",
        isManualImport = false,
        supportsAutoSync = true
    ),
    ANDROID_DIGITAL_WELLBEING(
        id = "android_digital_wellbeing",
        titleFa = "Digital Wellbeing اندروید",
        titleEn = "Android Digital Wellbeing",
        isManualImport = false,
        supportsAutoSync = false
    );

    companion object {
        fun fromRaw(raw: String?): ExternalSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.id.equals(raw, ignoreCase = true) }
                ?: SAF_FILE
    }
}

/**
 * Exact, honest connection status values exposed to the user.
 */
enum class ExternalConnectionStatus(
    val labelFa: String,
    val labelEn: String
) {
    SUPPORTED_CONNECTED("اتصال پشتیبانی‌شده", "Connected (Supported)"),
    NOT_CONNECTED("اتصال برقرار نشده", "Not connected"),
    PERMISSION_REQUIRED("دسترسی موردنیاز اعطا نشده", "Permission required"),
    UNSUPPORTED("منبع پشتیبانی نمی‌شود", "Source unsupported"),
    FETCH_ERROR("خطای دریافت اطلاعات", "Fetch error"),
    LAST_SYNC_FAILED("آخرین همگام‌سازی ناموفق", "Last sync failed");

    companion object {
        fun fromRaw(raw: String?): ExternalConnectionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOT_CONNECTED
    }
}

enum class ExternalRuleSyncState(
    val labelFa: String,
    val labelEn: String
) {
    NEW("جدید", "New"),
    UPDATED("تغییریافته", "Updated"),
    UNCHANGED("بدون تغییر", "Unchanged"),
    CONFLICT_MANUAL("تعارض با قانون دستی", "Manual conflict"),
    REMOVED_IN_SOURCE("حذف‌شده در منبع", "Removed in source"),
    APPROVED("تأیید و منتقل‌شده", "Approved & synced"),
    REJECTED("ردشده", "Rejected");

    companion object {
        fun fromRaw(raw: String?): ExternalRuleSyncState =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

/**
 * Optional custom schedule window reported by an external source.
 */
data class ExternalCustomSchedule(
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val activeDaysMask: Int
)

/**
 * Standardized internal representation of an external time-management rule.
 * Every optional constraint is nullable and NEVER guessed when absent from the source.
 */
data class ExternalTimeRule(
    val externalRuleId: String,
    val sourceId: String,
    val sourceType: ExternalSourceType,
    val packageId: String,
    val appLabel: String,
    val dailyLimitMinutes: Long? = null,
    val weeklyLimitMinutes: Long? = null,
    val scheduleStartMinute: Int? = null,
    val scheduleEndMinute: Int? = null,
    val activeDaysMask: Int? = null,
    val customSchedules: List<ExternalCustomSchedule> = emptyList(),
    val breakIntervalMinutes: Long? = null,
    val breakDurationMinutes: Long? = null,
    val sourceUpdatedAtEpochMs: Long? = null,
    val sourceTimeZoneId: String? = null,
    val sourceVersion: Long = 1L,
    val contentHash: String = "",
    val enabledInSource: Boolean = true,
    val syncState: ExternalRuleSyncState = ExternalRuleSyncState.NEW,
    val previousDailyLimitMinutes: Long? = null,
    val conflictingManualPolicyId: String? = null,
    val conflictingManualDailyLimitMinutes: Long? = null,
    val targetDeviceIds: List<String> = emptyList(),
    val lastSyncedPolicyId: String? = null,
    val softDisabledAtEpochMs: Long? = null,
    val localUpdatedAtEpochMs: Long = 0L
) {
    val key: String get() = "${sourceId.trim()}::${externalRuleId.trim().ifBlank { packageId.trim() }}"
}

data class ExternalSourceConfig(
    val sourceId: String,
    val sourceType: ExternalSourceType,
    val displayName: String,
    val connected: Boolean = false,
    val status: ExternalConnectionStatus = ExternalConnectionStatus.NOT_CONNECTED,
    val endpointUrl: String = "",
    val encryptedToken: String = "",
    val tokenIv: String = "",
    val lastFileName: String = "",
    val lastEtag: String = "",
    val lastPayloadHash: String = "",
    val autoSyncEnabled: Boolean = false,
    val autoSyncIntervalMinutes: Int = 60,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncError: String? = null,
    val importedRulesCount: Int = 0
)

data class ExternalSyncLogEntry(
    val id: Long = 0L,
    val sourceId: String,
    val sourceType: ExternalSourceType,
    val status: String,
    val message: String,
    val isError: Boolean = false,
    val rulesCount: Int = 0,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

sealed interface ExternalFetchResult {
    data class Success(
        val rules: List<ExternalTimeRule>,
        val isCompleteSnapshot: Boolean = true,
        val payloadHash: String = "",
        val etag: String? = null,
        val sourceLabel: String = ""
    ) : ExternalFetchResult

    data class NotModified(
        val etag: String? = null,
        val message: String = "No changes since last sync (304)"
    ) : ExternalFetchResult

    data class Failure(
        val status: ExternalConnectionStatus,
        val messageFa: String,
        val messageEn: String,
        val isSecurityError: Boolean = false
    ) : ExternalFetchResult
}

data class ExternalSourceCapability(
    val sourceType: ExternalSourceType,
    val supported: Boolean,
    val status: ExternalConnectionStatus,
    val summaryFa: String,
    val summaryEn: String,
    val permissionGuideFa: String,
    val permissionGuideEn: String
)

/**
 * Maps an approved [ExternalTimeRule] into Sync's existing [AppPolicy] without
 * introducing a parallel enforcement engine. Origin is encoded in [AppPolicy.updatedByDeviceId].
 */
object ExternalTimeRuleMapper {
    const val EXTERNAL_ORIGIN_PREFIX = "EXT:"

    fun isExternalPolicy(policy: AppPolicy): Boolean =
        policy.updatedByDeviceId.startsWith(EXTERNAL_ORIGIN_PREFIX) ||
            policy.id.startsWith("ext_")

    fun buildPolicyId(sourceId: String, packageId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${sourceId.trim().lowercase()}|${packageId.trim().lowercase()}".toByteArray(Charsets.UTF_8))
        val short = digest.take(8).joinToString("") { "%02x".format(it) }
        return "ext_${short}"
    }

    fun buildOriginTag(sourceType: ExternalSourceType, sourceId: String): String =
        "$EXTERNAL_ORIGIN_PREFIX${sourceType.id}:${sourceId.trim().take(48)}"

    fun toAppPolicy(
        rule: ExternalTimeRule,
        targetDeviceIds: List<String>,
        overrideExistingPolicyId: String? = null,
        existingVersion: Long = 0L,
        nowEpochMs: Long = System.currentTimeMillis()
    ): AppPolicy {
        val effectiveId = overrideExistingPolicyId?.takeIf { it.isNotBlank() }
            ?: rule.lastSyncedPolicyId?.takeIf { it.isNotBlank() }
            ?: buildPolicyId(rule.sourceId, rule.packageId)

        val primaryWindow = rule.customSchedules.firstOrNull()
        val startMin = (rule.scheduleStartMinute ?: primaryWindow?.startMinuteOfDay ?: 0).coerceIn(0, 1439).toLong()
        val endMin = (rule.scheduleEndMinute ?: primaryWindow?.endMinuteOfDay ?: 1439).coerceIn(0, 1439).toLong()
        val daysMask = (rule.activeDaysMask ?: primaryWindow?.activeDaysMask ?: 127).coerceIn(0, 127).toLong()

        val daily = rule.dailyLimitMinutes?.coerceIn(0L, 1440L) ?: 0L
        val weekly = rule.weeklyLimitMinutes?.coerceIn(0L, 10080L) ?: 0L
        val breakInterval = rule.breakIntervalMinutes?.coerceIn(0L, 240L) ?: 0L
        val breakDuration = rule.breakDurationMinutes?.coerceIn(0L, 60L) ?: 0L

        val enabled = rule.enabledInSource && rule.syncState != ExternalRuleSyncState.REMOVED_IN_SOURCE
        val nextVersion = maxOf(existingVersion + 1L, rule.sourceVersion.coerceAtLeast(1L))

        return AppPolicy(
            id = effectiveId,
            packageId = rule.packageId.trim(),
            appLabel = rule.appLabel.ifBlank { rule.packageId.trim() },
            category = AppCategory.guessFromPackage(rule.packageId, rule.appLabel).name,
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = daily,
            weeklyLimitMinutes = weekly,
            sharedQuota = true,
            targetDeviceIds = targetDeviceIds.distinct().take(50),
            targetGroupId = "",
            maxLaunchesPerDay = 0L,
            minCooldownMinutes = 0L,
            breakIntervalMinutes = breakInterval,
            breakDurationMinutes = breakDuration,
            scheduleStartMin = startMin,
            scheduleEndMin = endMin,
            scheduleDaysMask = daysMask,
            holidayExempt = false,
            strictLocked = false,
            enabled = enabled,
            version = nextVersion,
            updatedByDeviceId = buildOriginTag(rule.sourceType, rule.sourceId),
            mutationId = "ext_${nowEpochMs}_${UUID.randomUUID().toString().take(8)}",
            isDeleted = false,
            clientUpdatedAtEpochMs = rule.sourceUpdatedAtEpochMs?.takeIf { it > 0L } ?: nowEpochMs
        )
    }

    fun formatActiveDaysMask(mask: Int?, isFa: Boolean): String {
        if (mask == null || mask !in 0..127) return if (isFa) "نامشخص" else "Not provided"
        if (mask == 127) return if (isFa) "همه روزها" else "Every day"
        if (mask == 0) return if (isFa) "هیچ روزی" else "None"
        val labels = if (isFa) {
            listOf("ی", "د", "س", "چ", "پ", "ج", "ش")
        } else {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        }
        return labels.mapIndexedNotNull { idx, label ->
            if ((mask and (1 shl idx)) != 0) label else null
        }.joinToString("، ")
    }
}
