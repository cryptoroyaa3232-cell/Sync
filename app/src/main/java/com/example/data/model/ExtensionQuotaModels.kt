package com.example.data.model

import java.util.Calendar
import java.util.Locale

/**
 * Available one-time extension durations on the Block Shield screen.
 * Each tier has its own configurable weekly quota whose limits can only be edited once per month.
 */
enum class ExtensionTier(
    val durationMinutes: Long,
    val defaultWeeklyQuota: Int,
    val labelFa: String,
    val labelEn: String,
    val shortFa: String,
    val shortEn: String
) {
    MIN_5(
        durationMinutes = 5L,
        defaultWeeklyQuota = 5,
        labelFa = "۵ دقیقه",
        labelEn = "5 min",
        shortFa = "۵ د",
        shortEn = "5m"
    ),
    MIN_10(
        durationMinutes = 10L,
        defaultWeeklyQuota = 3,
        labelFa = "۱۰ دقیقه",
        labelEn = "10 min",
        shortFa = "۱۰ د",
        shortEn = "10m"
    ),
    MIN_30(
        durationMinutes = 30L,
        defaultWeeklyQuota = 2,
        labelFa = "۳۰ دقیقه",
        labelEn = "30 min",
        shortFa = "۳۰ د",
        shortEn = "30m"
    ),
    HOUR_1(
        durationMinutes = 60L,
        defaultWeeklyQuota = 1,
        labelFa = "۱ ساعت",
        labelEn = "1 hour",
        shortFa = "۱ س",
        shortEn = "1h"
    ),
    UNLIMITED_TODAY(
        durationMinutes = -1L,
        defaultWeeklyQuota = 1,
        labelFa = "نامحدود امروز",
        labelEn = "Unlimited today",
        shortFa = "نامحدود",
        shortEn = "All day"
    );

    val isUnlimitedForDay: Boolean get() = this == UNLIMITED_TODAY

    fun label(isFa: Boolean): String = if (isFa) labelFa else labelEn
    fun shortLabel(isFa: Boolean): String = if (isFa) shortFa else shortEn

    companion object {
        fun fromRaw(raw: String?): ExtensionTier? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }

        fun fromMinutes(minutes: Long): ExtensionTier = when {
            minutes < 0L -> UNLIMITED_TODAY
            minutes <= 5L -> MIN_5
            minutes <= 10L -> MIN_10
            minutes <= 30L -> MIN_30
            else -> HOUR_1
        }
    }
}

data class ActiveAppExtension(
    val packageId: String,
    val tier: ExtensionTier,
    val grantedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val dateKey: String,
    val reason: String = ""
) {
    fun isActive(nowEpochMs: Long, currentDateKey: String): Boolean {
        if (tier.isUnlimitedForDay) {
            return dateKey == currentDateKey && nowEpochMs < expiresAtEpochMs
        }
        return nowEpochMs < expiresAtEpochMs
    }
}

data class ExtensionQuotaConfig(
    val weeklyLimits: Map<ExtensionTier, Int> = ExtensionTier.entries.associateWith { it.defaultWeeklyQuota },
    val lastEditedEpochMs: Long = 0L,
    val lastEditedElapsedMs: Long = 0L
) {
    fun limitFor(tier: ExtensionTier): Int =
        (weeklyLimits[tier] ?: tier.defaultWeeklyQuota).coerceIn(0, 50)

    fun isEditLocked(nowWallMs: Long, nowElapsedMs: Long): Boolean {
        if (lastEditedEpochMs <= 0L) return false
        val wallDelta = nowWallMs - lastEditedEpochMs
        // Anti-tamper: if monotonic clock hasn't rebooted, both monotonic and wall deltas must pass 30 days
        if (lastEditedElapsedMs > 0L && nowElapsedMs >= lastEditedElapsedMs) {
            val elapsedDelta = nowElapsedMs - lastEditedElapsedMs
            return elapsedDelta < MONTHLY_LOCK_MS || wallDelta < MONTHLY_LOCK_MS
        }
        return wallDelta < MONTHLY_LOCK_MS
    }

    fun remainingLockDays(nowWallMs: Long, nowElapsedMs: Long): Int {
        if (!isEditLocked(nowWallMs, nowElapsedMs)) return 0
        val wallRemaining = (MONTHLY_LOCK_MS - (nowWallMs - lastEditedEpochMs)).coerceAtLeast(0L)
        val elapsedRemaining = if (lastEditedElapsedMs > 0L && nowElapsedMs >= lastEditedElapsedMs) {
            (MONTHLY_LOCK_MS - (nowElapsedMs - lastEditedElapsedMs)).coerceAtLeast(0L)
        } else 0L
        val maxRemaining = maxOf(wallRemaining, elapsedRemaining)
        return ((maxRemaining + DAY_MS - 1L) / DAY_MS).toInt().coerceIn(1, 30)
    }

    fun nextEditableEpochMs(): Long =
        if (lastEditedEpochMs <= 0L) 0L else lastEditedEpochMs + MONTHLY_LOCK_MS

    companion object {
        const val DAY_MS: Long = 24L * 60L * 60L * 1000L
        const val MONTHLY_LOCK_MS: Long = 30L * DAY_MS
    }
}

data class ExtensionQuotaState(
    val config: ExtensionQuotaConfig = ExtensionQuotaConfig(),
    val weekKey: String = "",
    val usedThisWeek: Map<ExtensionTier, Int> = emptyMap(),
    val activeExtensions: Map<String, ActiveAppExtension> = emptyMap(),
    val oneTimeUsedDateByPackage: Map<String, String> = emptyMap()
) {
    fun usedCountFor(tier: ExtensionTier, currentWeekKey: String): Int =
        if (weekKey == currentWeekKey) (usedThisWeek[tier] ?: 0).coerceAtLeast(0) else 0

    fun remainingFor(tier: ExtensionTier, currentWeekKey: String): Int =
        (config.limitFor(tier) - usedCountFor(tier, currentWeekKey)).coerceAtLeast(0)

    fun hasUsedToday(packageId: String, currentDateKey: String): Boolean =
        oneTimeUsedDateByPackage[packageId] == currentDateKey

    fun activeExtensionFor(packageId: String, nowEpochMs: Long, currentDateKey: String): ActiveAppExtension? {
        val ext = activeExtensions[packageId] ?: return null
        return ext.takeIf { it.isActive(nowEpochMs, currentDateKey) }
    }
}

sealed interface GrantExtensionResult {
    data class Success(val extension: ActiveAppExtension, val updatedState: ExtensionQuotaState) : GrantExtensionResult
    data object AlreadyUsedToday : GrantExtensionResult
    data object WeeklyQuotaExhausted : GrantExtensionResult
}

/**
 * Pure, testable rules engine for weekly extension quotas, one-time daily extensions,
 * and monthly edit lock anti-tamper enforcement.
 */
object ExtensionQuotaManager {

    fun currentDateKey(epochMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Week key aligned with Saturday-start Persian/Iranian week if preferred or standard ISO calendar year-week.
     * Uses Monday-start ISO week for deterministic global reset consistency.
     */
    fun currentWeekKey(epochMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.SATURDAY
            minimalDaysInFirstWeek = 1
            timeInMillis = epochMs
        }
        val year = cal.get(Calendar.YEAR)
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        return String.format(Locale.US, "%04d-W%02d", year, week)
    }

    fun endOfDayEpochMs(nowEpochMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun normalizeForWeek(state: ExtensionQuotaState, currentWeekKey: String): ExtensionQuotaState {
        if (state.weekKey.isBlank()) {
            return state.copy(weekKey = currentWeekKey)
        }
        // Only reset when weekKey advances strictly forward to prevent backward-clock quota resets
        return if (currentWeekKey > state.weekKey) {
            state.copy(weekKey = currentWeekKey, usedThisWeek = emptyMap())
        } else {
            state
        }
    }

    fun tryGrantExtension(
        state: ExtensionQuotaState,
        packageId: String,
        tier: ExtensionTier,
        reason: String,
        nowWallMs: Long,
        baseOffsetMinutes: Long = 0L
    ): GrantExtensionResult {
        val weekKey = currentWeekKey(nowWallMs)
        val dateKey = currentDateKey(nowWallMs)
        val normalized = normalizeForWeek(state, weekKey)

        if (normalized.hasUsedToday(packageId, dateKey)) {
            return GrantExtensionResult.AlreadyUsedToday
        }

        val usedForTier = normalized.usedThisWeek[tier] ?: 0
        val limitForTier = normalized.config.limitFor(tier)
        if (usedForTier >= limitForTier) {
            return GrantExtensionResult.WeeklyQuotaExhausted
        }

        val safeOffset = baseOffsetMinutes.coerceIn(0L, 1440L)
        val expiresAt = if (tier.isUnlimitedForDay) {
            endOfDayEpochMs(nowWallMs)
        } else {
            nowWallMs + (safeOffset + tier.durationMinutes) * 60_000L
        }

        val extension = ActiveAppExtension(
            packageId = packageId,
            tier = tier,
            grantedAtEpochMs = nowWallMs,
            expiresAtEpochMs = expiresAt,
            dateKey = dateKey,
            reason = reason.trim().take(200)
        )

        val prunedActive = normalized.activeExtensions
            .filterValues { it.isActive(nowWallMs, dateKey) }
            .toMutableMap()
        prunedActive[packageId] = extension

        val prunedUsedToday = normalized.oneTimeUsedDateByPackage
            .filterValues { it == dateKey }
            .toMutableMap()
        prunedUsedToday[packageId] = dateKey

        val updatedUsed = normalized.usedThisWeek.toMutableMap()
        updatedUsed[tier] = usedForTier + 1

        val updatedState = normalized.copy(
            weekKey = weekKey,
            usedThisWeek = updatedUsed,
            activeExtensions = prunedActive,
            oneTimeUsedDateByPackage = prunedUsedToday
        )
        return GrantExtensionResult.Success(extension, updatedState)
    }

    fun tryUpdateWeeklyQuotas(
        state: ExtensionQuotaState,
        newLimits: Map<ExtensionTier, Int>,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Result<ExtensionQuotaState> {
        if (state.config.isEditLocked(nowWallMs, nowElapsedMs)) {
            val days = state.config.remainingLockDays(nowWallMs, nowElapsedMs)
            return Result.failure(IllegalStateException("Monthly edit lock active ($days days remaining)"))
        }
        val sanitized = ExtensionTier.entries.associateWith { tier ->
            (newLimits[tier] ?: state.config.limitFor(tier)).coerceIn(0, 50)
        }
        return Result.success(
            state.copy(
                config = state.config.copy(
                    weeklyLimits = sanitized,
                    lastEditedEpochMs = nowWallMs,
                    lastEditedElapsedMs = nowElapsedMs
                )
            )
        )
    }

    /**
     * Conflict-free merge between local and remote ExtensionQuotaState:
     * - Week key advances strictly forward; older week's usedThisWeek resets cleanly.
     * - usedThisWeek merges by max() per tier so offline grants on two phones never double-spend quota.
     * - activeExtensions keeps the entry with the latest expiresAtEpochMs per package (pruning past days).
     * - oneTimeUsedDateByPackage keeps the latest dateKey per package (pruning past days).
     * - config (weeklyLimits + lastEditedEpochMs) uses last-write-wins by wall-clock lastEditedEpochMs.
     */
    fun mergeStates(
        local: ExtensionQuotaState,
        remote: ExtensionQuotaState,
        currentWeekKey: String,
        currentDateKey: String
    ): ExtensionQuotaState {
        val effectiveWeekKey = listOf(local.weekKey, remote.weekKey, currentWeekKey)
            .filter { it.isNotBlank() }
            .maxOrNull()
            .orEmpty()

        val localUsed = if (local.weekKey == effectiveWeekKey) local.usedThisWeek else emptyMap()
        val remoteUsed = if (remote.weekKey == effectiveWeekKey) remote.usedThisWeek else emptyMap()
        val mergedUsed = mutableMapOf<ExtensionTier, Int>()
        ExtensionTier.entries.forEach { tier ->
            val maxCount = maxOf(
                (localUsed[tier] ?: 0).coerceAtLeast(0),
                (remoteUsed[tier] ?: 0).coerceAtLeast(0)
            )
            if (maxCount > 0) mergedUsed[tier] = maxCount
        }

        val mergedConfig = if (remote.config.lastEditedEpochMs > local.config.lastEditedEpochMs) {
            ExtensionQuotaConfig(
                weeklyLimits = ExtensionTier.entries.associateWith { tier ->
                    remote.config.limitFor(tier)
                },
                lastEditedEpochMs = remote.config.lastEditedEpochMs,
                lastEditedElapsedMs = 0L // Never compare monotonic boot clocks across devices
            )
        } else {
            ExtensionQuotaConfig(
                weeklyLimits = ExtensionTier.entries.associateWith { tier ->
                    local.config.limitFor(tier)
                },
                lastEditedEpochMs = local.config.lastEditedEpochMs,
                lastEditedElapsedMs = local.config.lastEditedElapsedMs
            )
        }

        val mergedActive = mutableMapOf<String, ActiveAppExtension>()
        (local.activeExtensions.values + remote.activeExtensions.values).forEach { ext ->
            if (ext.packageId.isBlank()) return@forEach
            if (currentDateKey.isNotBlank() && ext.dateKey.isNotBlank() && ext.dateKey < currentDateKey) {
                return@forEach
            }
            val existing = mergedActive[ext.packageId]
            val shouldReplace = when {
                existing == null -> true
                ext.expiresAtEpochMs > existing.expiresAtEpochMs -> true
                ext.expiresAtEpochMs == existing.expiresAtEpochMs && ext.grantedAtEpochMs > existing.grantedAtEpochMs -> true
                else -> false
            }
            if (shouldReplace) {
                mergedActive[ext.packageId] = ext
            }
        }

        val mergedOneTime = mutableMapOf<String, String>()
        (local.oneTimeUsedDateByPackage.entries + remote.oneTimeUsedDateByPackage.entries).forEach { (pkg, dKey) ->
            if (pkg.isBlank() || dKey.isBlank()) return@forEach
            if (currentDateKey.isNotBlank() && dKey < currentDateKey) return@forEach
            val prev = mergedOneTime[pkg]
            if (prev == null || dKey > prev) {
                mergedOneTime[pkg] = dKey
            }
        }

        return ExtensionQuotaState(
            config = mergedConfig,
            weekKey = effectiveWeekKey,
            usedThisWeek = mergedUsed,
            activeExtensions = mergedActive,
            oneTimeUsedDateByPackage = mergedOneTime
        )
    }
}

