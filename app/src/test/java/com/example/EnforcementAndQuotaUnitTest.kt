package com.example

import com.example.data.model.AppPolicy
import com.example.data.model.BlockReason
import com.example.data.model.ExtensionQuotaConfig
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.GrantExtensionResult
import com.example.data.model.OfflinePolicy
import com.example.data.model.PolicyListType
import com.example.enforcement.OfflineEnforcementEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnforcementAndQuotaUnitTest {

    @Test
    fun weeklyQuota_grantsOncePerDayAndConsumesWeeklyCredit() {
        val now = 1_766_000_000_000L
        val initial = ExtensionQuotaState()

        val first = ExtensionQuotaManager.tryGrantExtension(
            state = initial,
            packageId = "com.instagram.android",
            tier = ExtensionTier.MIN_10,
            reason = "Reply to message",
            nowWallMs = now
        )
        assertTrue(first is GrantExtensionResult.Success)
        val afterFirst = (first as GrantExtensionResult.Success).updatedState
        val weekKey = ExtensionQuotaManager.currentWeekKey(now)
        assertEquals(ExtensionTier.MIN_10.defaultWeeklyQuota - 1, afterFirst.remainingFor(ExtensionTier.MIN_10, weekKey))

        // Second attempt on the same day for the same app is blocked by one-time rule
        val secondSameDay = ExtensionQuotaManager.tryGrantExtension(
            state = afterFirst,
            packageId = "com.instagram.android",
            tier = ExtensionTier.MIN_5,
            reason = "Scroll",
            nowWallMs = now + 60_000L
        )
        assertTrue(secondSameDay is GrantExtensionResult.AlreadyUsedToday)
    }

    @Test
    fun monthlyEditLock_blocksEditsUntil30DaysAndResistsClockTamper() {
        val t0 = 1_766_000_000_000L
        val e0 = 100_000L
        val firstEdit = ExtensionQuotaManager.tryUpdateWeeklyQuotas(
            state = ExtensionQuotaState(),
            newLimits = mapOf(ExtensionTier.MIN_5 to 3, ExtensionTier.UNLIMITED_TODAY to 0),
            nowWallMs = t0,
            nowElapsedMs = e0
        )
        assertTrue(firstEdit.isSuccess)
        val lockedState = firstEdit.getOrThrow()

        // 10 days later -> still locked
        val tenDaysLater = ExtensionQuotaManager.tryUpdateWeeklyQuotas(
            state = lockedState,
            newLimits = mapOf(ExtensionTier.MIN_5 to 10),
            nowWallMs = t0 + 10L * ExtensionQuotaConfig.DAY_MS,
            nowElapsedMs = e0 + 10L * ExtensionQuotaConfig.DAY_MS
        )
        assertTrue(tenDaysLater.isFailure)

        // Wall clock jumped forward 40 days, monotonic only moved 2 hours -> still locked!
        val spoofedClock = ExtensionQuotaManager.tryUpdateWeeklyQuotas(
            state = lockedState,
            newLimits = mapOf(ExtensionTier.MIN_5 to 10),
            nowWallMs = t0 + 40L * ExtensionQuotaConfig.DAY_MS,
            nowElapsedMs = e0 + 2L * 3_600_000L
        )
        assertTrue(spoofedClock.isFailure)

        // 31 days passed on both clocks -> unlocked!
        val unlocked = ExtensionQuotaManager.tryUpdateWeeklyQuotas(
            state = lockedState,
            newLimits = mapOf(ExtensionTier.MIN_5 to 4),
            nowWallMs = t0 + 31L * ExtensionQuotaConfig.DAY_MS,
            nowElapsedMs = e0 + 31L * ExtensionQuotaConfig.DAY_MS
        )
        assertTrue(unlocked.isSuccess)
        assertEquals(4, unlocked.getOrThrow().config.limitFor(ExtensionTier.MIN_5))
    }

    @Test
    fun weeklyReset_onlyAdvancesForward() {
        val initial = ExtensionQuotaState(
            weekKey = "2026-W50",
            usedThisWeek = mapOf(ExtensionTier.MIN_5 to 4)
        )
        // Backward week key does not reset used counts
        val backward = ExtensionQuotaManager.normalizeForWeek(initial, "2026-W49")
        assertEquals(4, backward.usedThisWeek[ExtensionTier.MIN_5])

        // Forward week key resets counts cleanly
        val forward = ExtensionQuotaManager.normalizeForWeek(initial, "2026-W51")
        assertTrue(forward.usedThisWeek.isEmpty())
        assertEquals("2026-W51", forward.weekKey)
    }

    @Test
    fun enforcement_enforcesCooldownLaunchLimitBedtimeAndDeviceLock() {
        val now = 1_766_000_000_000L
        val policy = AppPolicy(
            id = "p1",
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 60L,
            weeklyLimitMinutes = 420L,
            maxLaunchesPerDay = 5L,
            minCooldownMinutes = 10L,
            enabled = true
        )

        // Remote device lock overrides everything
        val locked = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 1,
            isDeviceLocked = true,
            activeExtensionExpiresAtMs = now + 600_000L
        )
        assertTrue(locked.isBlocked)
        assertEquals(BlockReason.DEVICE_LOCKED, locked.reason)

        // Active extension bypasses daily/launch/cooldown/bedtime limits
        val extended = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 1,
            todayConsumedMinutes = 120L,
            todayLaunches = 10L,
            isBedtimeActive = true,
            activeExtensionExpiresAtMs = now + 300_000L
        )
        assertFalse(extended.isBlocked)
        assertEquals(BlockReason.ALLOWED, extended.reason)

        // Cooldown blocks when closed 3 minutes ago
        val cooldown = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 1,
            lastClosedEpochMs = now - 3L * 60_000L
        )
        assertTrue(cooldown.isBlocked)
        assertEquals(BlockReason.COOLDOWN, cooldown.reason)
        assertTrue(cooldown.cooldownRemainingSeconds in 419L..421L)

        // Launch limit blocks when launches >= maxLaunchesPerDay
        val launchBlocked = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 1,
            todayLaunches = 5L
        )
        assertTrue(launchBlocked.isBlocked)
        assertEquals(BlockReason.LAUNCH_LIMIT, launchBlocked.reason)

        // Overnight bedtime wrap (23:00 -> 07:00)
        assertTrue(OfflineEnforcementEngine.isInBedtimeWindow(true, 23 * 60, 7 * 60, 23 * 60 + 30))
        assertTrue(OfflineEnforcementEngine.isInBedtimeWindow(true, 23 * 60, 7 * 60, 2 * 60))
        assertFalse(OfflineEnforcementEngine.isInBedtimeWindow(true, 23 * 60, 7 * 60, 12 * 60))
    }

    @Test
    fun strictLocked_propagatesForStrictPolicyStrictFocusAndDeviceLock() {
        val now = 1_766_000_000_000L
        val strictPolicy = AppPolicy(
            id = "p_strict",
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 30L,
            strictLocked = true,
            enabled = true
        )
        val nonStrictPolicy = strictPolicy.copy(id = "p_normal", strictLocked = false)

        val strictBlocked = OfflineEnforcementEngine.evaluate(
            packageId = strictPolicy.packageId,
            policy = strictPolicy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2,
            todayConsumedMinutes = 45L
        )
        assertTrue(strictBlocked.isBlocked)
        assertTrue(strictBlocked.isStrictLocked)

        val normalBlocked = OfflineEnforcementEngine.evaluate(
            packageId = nonStrictPolicy.packageId,
            policy = nonStrictPolicy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2,
            todayConsumedMinutes = 45L
        )
        assertTrue(normalBlocked.isBlocked)
        assertFalse(normalBlocked.isStrictLocked)

        val strictFocus = com.example.data.model.FocusSession(
            id = "f1",
            title = "Deep Work",
            status = com.example.data.model.FocusSessionStatus.ACTIVE.name,
            blockedPackages = listOf(nonStrictPolicy.packageId),
            strictMode = true,
            endsAtEpochMs = now + 900_000L
        )
        val focusBlocked = OfflineEnforcementEngine.evaluate(
            packageId = nonStrictPolicy.packageId,
            policy = nonStrictPolicy,
            cachedQuota = null,
            activeFocus = strictFocus,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2
        )
        assertTrue(focusBlocked.isBlocked)
        assertTrue(focusBlocked.isStrictLocked)
    }

    @Test
    fun tamperGuardMatcher_detectsSensitiveScreensAndIgnoresNormalSettings() {
        val forceStop = com.example.enforcement.TamperGuardMatcher.detectTamperReason(
            packageName = "com.android.settings",
            className = "com.android.settings.applications.InstalledAppDetails",
            visibleTexts = listOf("Focus", "Force stop", "Uninstall"),
            appLabel = "Focus",
            appPackageName = "com.aistudio.focussync.kqxmpv"
        )
        assertEquals("uninstall_attempt", forceStop)

        val faAccessibility = com.example.enforcement.TamperGuardMatcher.detectTamperReason(
            packageName = "com.samsung.android.settings",
            className = "ToggleAccessibilityService",
            visibleTexts = listOf("Focus", "دسترسی‌پذیری"),
            appLabel = "Focus",
            appPackageName = "com.aistudio.focussync.kqxmpv"
        )
        assertEquals("accessibility_disable_attempt", faAccessibility)

        val clockTamper = com.example.enforcement.TamperGuardMatcher.detectTamperReason(
            packageName = "com.android.settings",
            className = "com.android.settings.DateTimeSettings",
            visibleTexts = listOf("تاریخ و زمان"),
            appLabel = "Focus",
            appPackageName = "com.aistudio.focussync.kqxmpv"
        )
        assertEquals("clock_tamper_attempt", clockTamper)

        val normalWifi = com.example.enforcement.TamperGuardMatcher.detectTamperReason(
            packageName = "com.android.settings",
            className = "com.android.settings.wifi.WifiSettings",
            visibleTexts = listOf("Wi-Fi", "Connected"),
            appLabel = "Focus",
            appPackageName = "com.aistudio.focussync.kqxmpv"
        )
        assertEquals(null, normalWifi)
    }

    @Test
    fun rangeDuration_handlesOvernightAndSameDay() {
        assertEquals(480, com.example.ui.components.calculateRangeDurationMinutes(23 * 60, 7 * 60))
        assertEquals(480, com.example.ui.components.calculateRangeDurationMinutes(9 * 60, 17 * 60))
        assertEquals(1440, com.example.ui.components.calculateRangeDurationMinutes(0, 1439))
    }
}
