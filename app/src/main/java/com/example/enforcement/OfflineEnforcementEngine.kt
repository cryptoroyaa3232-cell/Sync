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
        continuousUseMinutes: Long = 0L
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

        // 1. Active Deep Focus session check
        if (activeFocus != null && activeFocus.status == FocusSessionStatus.ACTIVE.name) {
            val isEssential = activeFocus.allowedEssentials.contains(packageId) ||
                listType == PolicyListType.FOCUS_ALLOWED
            val isExplicitlyBlocked = activeFocus.blockedPackages.contains(packageId)

            if (isExplicitlyBlocked) {
                return PolicyEvaluationResult(
                    packageId = packageId,
                    isBlocked = true,
                    reason = BlockReason.FOCUS_MODE,
                    remainingMinutes = 0L,
                    shouldRemindBreak = false
                )
            }
            if (!isEssential && activeFocus.strictMode && activeFocus.blockedPackages.isEmpty()) {
                return PolicyEvaluationResult(
                    packageId = packageId,
                    isBlocked = true,
                    reason = BlockReason.FOCUS_MODE,
                    remainingMinutes = 0L,
                    shouldRemindBreak = false
                )
            }
        }

        // No active policy -> allowed
        if (policy == null || !policy.enabled) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = false,
                reason = BlockReason.ALLOWED,
                remainingMinutes = Long.MAX_VALUE,
                shouldRemindBreak = false
            )
        }

        // 2. Always Allowed (Whitelist)
        if (listType == PolicyListType.ALWAYS_ALLOWED) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = false,
                reason = BlockReason.ALLOWED,
                remainingMinutes = Long.MAX_VALUE,
                shouldRemindBreak = shouldBreak
            )
        }

        // 3. Always Blocked (Blacklist)
        if (listType == PolicyListType.ALWAYS_BLOCKED) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.BLACKLIST,
                remainingMinutes = 0L,
                shouldRemindBreak = false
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
                shouldRemindBreak = false
            )
        }

        // 6. Launch limit check
        if (policy.maxLaunchesPerDay > 0L && safeLaunches >= policy.maxLaunchesPerDay) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.LAUNCH_LIMIT,
                remainingMinutes = 0L,
                shouldRemindBreak = false
            )
        }

        // 7. Cooldown check between launches
        if (policy.minCooldownMinutes > 0L &&
            minutesSinceLastLaunch >= 0L &&
            minutesSinceLastLaunch < policy.minCooldownMinutes
        ) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.COOLDOWN,
                remainingMinutes = 0L,
                shouldRemindBreak = false
            )
        }

        // 8. Weekly limit check
        if (policy.weeklyLimitMinutes > 0L && weeklyConsumedMinutes >= policy.weeklyLimitMinutes) {
            return PolicyEvaluationResult(
                packageId = packageId,
                isBlocked = true,
                reason = BlockReason.WEEKLY_LIMIT,
                remainingMinutes = 0L,
                shouldRemindBreak = false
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
                shouldRemindBreak = false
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
                        shouldRemindBreak = false
                    )
                } else {
                    // Flexible offline policy falls back strictly to remaining daily cap (never resets to 0!)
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
                shouldRemindBreak = shouldBreak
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
                shouldRemindBreak = false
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
