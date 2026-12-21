package com.example.enforcement

import com.example.data.local.CachedQuotaEntity
import com.example.data.model.AppPolicy
import com.example.data.model.BlockReason
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.OfflinePolicy
import com.example.data.model.PolicyEvaluationResult
import com.example.data.model.PolicyListType

/**
 * Pure, deterministic enforcement engine used identically in Online and Offline modes.
 * Supports Whitelist/Blacklist, Smart Schedules, Daily/Weekly limits, Launch & Cooldown limits,
 * Break Reminders, Deep Focus sessions, and offline Quota Reservations without ever resetting
 * exhausted quotas to zero.
 */
object OfflineEnforcementEngine {

    /**
     * Evaluates whether [packageId] is currently allowed or blocked.
     *
     * @param dayBitIndex 0 = Sunday, 1 = Monday, ..., 6 = Saturday
     * @param nowMinuteOfDay 0..1439
     * @param minutesSinceLastLaunch pass -1 if never launched today
     */
    fun evaluate(
        packageId: String,
        policy: AppPolicy?,
        cachedQuota: CachedQuotaEntity?,
        activeFocus: FocusSession?,
        isOnline: Boolean,
        offlinePolicy: OfflinePolicy,
        nowEpochMs: Long,
        nowMinuteOfDay: Int,
        dayBitIndex: Int,
        isHoliday: Boolean = false,
        todayConsumedMinutes: Long = 0L,
        weeklyConsumedMinutes: Long = 0L,
        todayLaunches: Long = 0L,
        minutesSinceLastLaunch: Long = -1L,
        continuousUseMinutes: Long = 0L,
        isDeviceLocked: Boolean = false,
        isBedtimeActive: Boolean = false,
        activeExtensionExpiresAtMs: Long = 0L,
        lastClosedEpochMs: Long = 0L,
        currentDeviceId: String = ""
    ): PolicyEvaluationResult {
        val safeConsumedToday = maxOf(
            todayConsumedMinutes.coerceAtLeast(0L),
            cachedQuota?.consumedMinutes?.coerceAtLeast(0L) ?: 0L,
            cachedQuota?.localConsumedMinutes?.coerceAtLeast(0L) ?: 0L
        )
        val safeLaunches = maxOf(
            todayLaunches.coerceAtLeast(0L),
            cachedQuota?.consumedLaunches?.coerceAtLeast(0L) ?: 0L
        )

        val shouldBreak = policy != null &&
            policy.enabled &&
            policy.breakIntervalMinutes > 0L &&
            continuousUseMinutes >= policy.breakIntervalMinutes

        val listType = policy?.let { PolicyListType.fromRaw(it.listType) }
        val isAlwaysAllowed = policy != null && policy.enabled && listType == PolicyListType.ALWAYS_ALLOWED

        // 0. Remote Device Lock (highest priority; cannot be bypassed by user extensions)
        if (isDeviceLocked && !isAlwaysAllowed) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.DEVICE_LOCKED,
                remainingMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = true
            )
        }

        // 0.5. Active one-time extension / emergency override granted by weekly quota
        if (activeExtensionExpiresAtMs > nowEpochMs) {
            val extRemainingMin = ((activeExtensionExpiresAtMs - nowEpochMs) / 60_000L).coerceAtLeast(1L)
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = false,
                reason = BlockReason.ALLOWED,
                remainingMinutes = extRemainingMin,
                shouldRemindBreak = false,
                activeExtensionExpiresAtMs = activeExtensionExpiresAtMs
            )
        }

        // 1. Active Deep Focus session check
        if (activeFocus != null && activeFocus.status == FocusSessionStatus.ACTIVE.name) {
            val isEssential = activeFocus.allowedEssentials.contains(packageId) ||
                listType == PolicyListType.FOCUS_ALLOWED ||
                isAlwaysAllowed
            val isExplicitlyBlocked = activeFocus.blockedPackages.contains(packageId)

            if (isExplicitlyBlocked) {
                return PolicyEvaluationResult(
                    packageId = packageId,
                    isBlocked = true,
                    reason = BlockReason.FOCUS_MODE,
                    remainingMinutes = 0L,
                    shouldRemindBreak = false,
                    isStrictLocked = activeFocus.strictMode || (policy?.strictLocked == true)
                )
            }
            if (!isEssential && activeFocus.strictMode && activeFocus.blockedPackages.isEmpty()) {
                return PolicyEvaluationResult(
                    packageId = packageId,
                    isBlocked = true,
                    reason = BlockReason.FOCUS_MODE,
                    remainingMinutes = 0L,
                    shouldRemindBreak = false,
                    isStrictLocked = true
                )
            }
        }

        // 1.5. Bedtime wind-down blocks non-whitelisted apps during overnight sleep window
        if (isBedtimeActive && !isAlwaysAllowed && listType != PolicyListType.FOCUS_ALLOWED) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.BEDTIME,
                remainingMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = policy?.strictLocked == true
            )
        }

        // No active policy or policy does not target this device -> allowed
        val targetsThisDevice = policy != null && (
            currentDeviceId.isBlank() ||
                policy.targetDeviceIds.isEmpty() ||
                currentDeviceId in policy.targetDeviceIds
            )
        if (policy == null || !policy.enabled || policy.isDeleted || !targetsThisDevice) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = false,
                reason = BlockReason.ALLOWED,
                remainingMinutes = Long.MAX_VALUE,
                shouldRemindBreak = false
            )
        }

        // 2. Always Allowed (Whitelist)
        if (isAlwaysAllowed) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = false,
                reason = BlockReason.ALLOWED,
                remainingMinutes = Long.MAX_VALUE,
                shouldRemindBreak = shouldBreak
            )
        }

        val policyStrict = policy.strictLocked

        // 3. Always Blocked (Blacklist)
        if (listType == PolicyListType.ALWAYS_BLOCKED) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.BLACKLIST,
                remainingMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = policyStrict
            )
        }

        // 4. Holiday exemption
        if (isHoliday && policy.holidayExempt) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = false,
                reason = BlockReason.ALLOWED,
                remainingMinutes = Long.MAX_VALUE,
                shouldRemindBreak = shouldBreak
            )
        }

        // 5. Smart Schedule window check
        if (!isWithinAllowedWindow(policy, nowMinuteOfDay, dayBitIndex)) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.SCHEDULE,
                remainingMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = policyStrict
            )
        }

        // 6. Launch limit check
        if (policy.maxLaunchesPerDay > 0L && safeLaunches >= policy.maxLaunchesPerDay) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.LAUNCH_LIMIT,
                remainingMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = policyStrict
            )
        }

        // 7. Cooldown check between sessions (uses exact lastClosedEpochMs when available, else minutesSinceLastLaunch)
        if (policy.minCooldownMinutes > 0L) {
            val cooldownMs = policy.minCooldownMinutes * 60_000L
            if (lastClosedEpochMs > 0L && nowEpochMs >= lastClosedEpochMs) {
                val elapsedMs = nowEpochMs - lastClosedEpochMs
                if (elapsedMs < cooldownMs) {
                    val remainingSec = ((cooldownMs - elapsedMs) + 999L) / 1000L
                    return PolicyEvaluationResult(
                        packageId = packageId,
                        isBlocked = true,
                        reason = BlockReason.COOLDOWN,
                        remainingMinutes = (remainingSec + 59L) / 60L,
                        shouldRemindBreak = false,
                        cooldownRemainingSeconds = remainingSec,
                        isStrictLocked = policyStrict
                    )
                }
            } else if (minutesSinceLastLaunch >= 0L && minutesSinceLastLaunch < policy.minCooldownMinutes) {
                val remainingMin = (policy.minCooldownMinutes - minutesSinceLastLaunch).coerceAtLeast(1L)
                return PolicyEvaluationResult(
                    packageId = packageId,
                    isBlocked = true,
                    reason = BlockReason.COOLDOWN,
                    remainingMinutes = remainingMin,
                    shouldRemindBreak = false,
                    cooldownRemainingSeconds = remainingMin * 60L,
                    isStrictLocked = policyStrict
                )
            }
        }

        // 8. Weekly limit check
        if (policy.weeklyLimitMinutes > 0L && weeklyConsumedMinutes >= policy.weeklyLimitMinutes) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.WEEKLY_LIMIT,
                remainingMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = policyStrict
            )
        }

        // 9. Offline Quota Reservation vs Online Shared Quota (0 min = immediate block for LIMITED rules)
        val isZeroMinuteLimit = listType == PolicyListType.LIMITED && policy.dailyLimitMinutes == 0L
        val dailyRemaining = when {
            isZeroMinuteLimit -> 0L
            policy.dailyLimitMinutes > 0L -> (policy.dailyLimitMinutes - safeConsumedToday).coerceAtLeast(0L)
            else -> Long.MAX_VALUE
        }

        if (isZeroMinuteLimit) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.DAILY_LIMIT,
                remainingMinutes = 0L,
                reservedMinutes = 0L,
                shouldRemindBreak = false,
                isStrictLocked = policyStrict
            )
        }

        if (!isOnline && policy.sharedQuota && policy.dailyLimitMinutes > 0L) {
            val reserved = cachedQuota?.reservedMinutes ?: 0L
            val expiry = cachedQuota?.reservedExpiryEpochMs ?: 0L
            val localConsumed = cachedQuota?.localConsumedMinutes ?: 0L
            val leaseValid = reserved > 0L && nowEpochMs < expiry
            val reservedLeft = if (leaseValid) (reserved - localConsumed).coerceAtLeast(0L) else 0L

            if (reservedLeft <= 0L) {
                return if (offlinePolicy == OfflinePolicy.STRICT || dailyRemaining == 0L) {
                    PolicyEvaluationResult(
                        packageId = packageId,
                        isBlocked = true,
                        reason = if (dailyRemaining == 0L) BlockReason.DAILY_LIMIT else BlockReason.OFFLINE_QUOTA_EXHAUSTED,
                        remainingMinutes = 0L,
                        reservedMinutes = 0L,
                        shouldRemindBreak = false,
                        isStrictLocked = policyStrict
                    )
                } else {
                    PolicyEvaluationResult(
                        packageId = packageId,
                        isBlocked = false,
                        reason = BlockReason.ALLOWED,
                        remainingMinutes = dailyRemaining,
                        reservedMinutes = 0L,
                        shouldRemindBreak = shouldBreak
                    )
                }
            }

            val effectiveLeft = minOf(reservedLeft, dailyRemaining)
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = effectiveLeft <= 0L,
                reason = if (effectiveLeft <= 0L) BlockReason.OFFLINE_QUOTA_EXHAUSTED else BlockReason.ALLOWED,
                remainingMinutes = effectiveLeft,
                reservedMinutes = reservedLeft,
                shouldRemindBreak = shouldBreak,
                isStrictLocked = effectiveLeft <= 0L && policyStrict
            )
        }

        // Online shared quota or device-specific daily quota
        if (policy.dailyLimitMinutes > 0L && safeConsumedToday >= policy.dailyLimitMinutes) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.DAILY_LIMIT,
                remainingMinutes = 0L,
                reservedMinutes = cachedQuota?.reservedMinutes ?: 0L,
                shouldRemindBreak = false,
                isStrictLocked = policyStrict
            )
        }

        return PolicyEvaluationResult(
            packageId = packageId,
            isBlocked = false,
            reason = BlockReason.ALLOWED,
            remainingMinutes = dailyRemaining,
            reservedMinutes = cachedQuota?.reservedMinutes ?: 0L,
            shouldRemindBreak = shouldBreak
        )
    }

    fun isInBedtimeWindow(
        bedtimeEnabled: Boolean,
        startMin: Int,
        endMin: Int,
        nowMinuteOfDay: Int
    ): Boolean {
        if (!bedtimeEnabled) return false
        val start = startMin.coerceIn(0, 1439)
        val end = endMin.coerceIn(0, 1439)
        val now = nowMinuteOfDay.coerceIn(0, 1439)
        if (start == end) return false
        return if (start < end) {
            now in start until end
        } else {
            // Overnight bedtime window (e.g., 23:00 to 07:00)
            now >= start || now < end
        }
    }

    fun isWithinAllowedWindow(policy: AppPolicy, nowMinuteOfDay: Int, dayBitIndex: Int): Boolean {
        val safeDayBit = 1L shl dayBitIndex.coerceIn(0, 6)
        if (policy.scheduleDaysMask in 1L..126L && (policy.scheduleDaysMask and safeDayBit) == 0L) {
            return false
        }
        if (policy.scheduleDaysMask == 0L) return false

        val start = policy.scheduleStartMin.coerceIn(0L, 1439L)
        val end = policy.scheduleEndMin.coerceIn(0L, 1439L)
        val now = nowMinuteOfDay.toLong().coerceIn(0L, 1439L)

        // Full day window
        if (start == 0L && end >= 1439L) return true
        return if (start <= end) {
            now in start..end
        } else {
            // Overnight window (e.g., 22:00 to 06:00)
            now >= start || now <= end
        }
    }

    /**
     * Computes a fair offline quota reservation for a device without exceeding the remaining shared pool.
     */
    fun computeReservationMinutes(
        dailyLimitMinutes: Long,
        sharedConsumedMinutes: Long,
        activeDeviceCount: Int,
        maxLeaseMinutes: Long = 30L
    ): Long {
        if (dailyLimitMinutes <= 0L) return 0L
        val poolRemaining = (dailyLimitMinutes - sharedConsumedMinutes.coerceAtLeast(0L)).coerceAtLeast(0L)
        if (poolRemaining == 0L) return 0L
        val devices = activeDeviceCount.coerceAtLeast(1)
        val fairShare = poolRemaining / devices
        if (fairShare <= 0L) return 0L
        return fairShare.coerceAtMost(minOf(poolRemaining, maxLeaseMinutes.coerceAtLeast(1L)))
    }
}
