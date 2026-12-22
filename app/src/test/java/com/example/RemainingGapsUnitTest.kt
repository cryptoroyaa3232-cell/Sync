package com.example

import com.example.data.model.DeviceHealthSnapshot
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.HealthSeverity
import com.example.data.model.LedgerEventType
import com.example.data.model.SharedTimeLedgerEvent
import com.example.domain.HealthMonitorEngine
import com.example.domain.TimeGovernanceEngine
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.HapticEventGate
import com.example.ui.haptics.HapticSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemainingGapsUnitTest {

    @Test
    fun resolveCrossedThreshold_triggersOnlyOnDownwardCrossing() {
        assertNull(TimeGovernanceEngine.resolveCrossedThreshold(null, 8L))
        assertNull(TimeGovernanceEngine.resolveCrossedThreshold(5L, 12L))
        assertNull(TimeGovernanceEngine.resolveCrossedThreshold(8L, 7L))
        assertNull(TimeGovernanceEngine.resolveCrossedThreshold(3L, 0L)) // handled by TIME_EXHAUSTED
        assertEquals(10L, TimeGovernanceEngine.resolveCrossedThreshold(11L, 10L))
        assertEquals(5L, TimeGovernanceEngine.resolveCrossedThreshold(6L, 5L))
        assertEquals(5L, TimeGovernanceEngine.resolveCrossedThreshold(20L, 4L))
    }

    @Test
    fun alertKeys_areDeterministicAndFallbackSafely() {
        assertEquals("threshold_10m_2026-12-22", TimeGovernanceEngine.buildThresholdAlertKey(10L, "2026-12-22"))
        assertEquals("threshold_5m_today", TimeGovernanceEngine.buildThresholdAlertKey(5L, ""))
        assertEquals("exhausted_com.google.android.youtube_2026-12-22", TimeGovernanceEngine.buildExhaustedAlertKey("com.google.android.youtube", "2026-12-22"))
        assertEquals("exhausted_shared_today", TimeGovernanceEngine.buildExhaustedAlertKey("", ""))
    }

    @Test
    fun buildCorrectionEvent_appendsLinkedCorrection_andEnforcesGuards() {
        val original = SharedTimeLedgerEvent(
            id = "led_orig_1",
            householdId = "hh_1",
            eventType = LedgerEventType.REQUEST_APPROVED.name,
            previousBalanceMinutes = 30L,
            deltaMinutes = 15L,
            newBalanceMinutes = 45L,
            reason = "Homework",
            targetDeviceId = "dev_kid",
            transactionId = "tx_1",
            eventEpochMs = 1_000L
        )

        val managerRes = TimeGovernanceEngine.buildCorrectionEvent(
            originalEvent = original,
            actorUid = "uid_mgr",
            actorRole = DeviceRole.MANAGER.name,
            actorDeviceId = "dev_parent",
            actorDeviceName = "Parent Phone",
            currentBalanceMinutes = 45L,
            deltaMinutes = -10L,
            reason = "Over-granted earlier",
            nowEpochMs = 2_000L,
            transactionId = "tx_corr_1"
        )
        assertTrue(managerRes.isSuccess)
        val corr = managerRes.getOrThrow()
        assertEquals(LedgerEventType.TIME_CORRECTION.name, corr.eventType)
        assertEquals("led_orig_1", corr.correctionOfEventId)
        assertEquals(45L, corr.previousBalanceMinutes)
        assertEquals(-10L, corr.deltaMinutes)
        assertEquals(35L, corr.newBalanceMinutes)
        // Original record remains completely untouched
        assertEquals(15L, original.deltaMinutes)

        // Negative delta clamping to 0 balance
        val clamped = TimeGovernanceEngine.buildCorrectionEvent(
            originalEvent = original,
            actorUid = "uid_mgr",
            actorRole = DeviceRole.MANAGER.name,
            actorDeviceId = "dev_parent",
            actorDeviceName = "Parent Phone",
            currentBalanceMinutes = 5L,
            deltaMinutes = -20L,
            reason = "Reset correction",
            nowEpochMs = 3_000L,
            transactionId = "tx_corr_2"
        ).getOrThrow()
        assertEquals(0L, clamped.newBalanceMinutes)
        assertEquals(-5L, clamped.deltaMinutes)

        // Non-manager rejected
        val unauth = TimeGovernanceEngine.buildCorrectionEvent(
            originalEvent = original,
            actorUid = "uid_kid",
            actorRole = DeviceRole.MEMBER.name,
            actorDeviceId = "dev_kid",
            actorDeviceName = "Kid Phone",
            currentBalanceMinutes = 45L,
            deltaMinutes = 10L,
            reason = "Self grant",
            nowEpochMs = 4_000L,
            transactionId = "tx_corr_3"
        )
        assertTrue(unauth.isFailure)
        assertTrue(unauth.exceptionOrNull() is SecurityException)

        // Zero delta or blank reason rejected
        assertTrue(
            TimeGovernanceEngine.buildCorrectionEvent(
                original, "uid_mgr", DeviceRole.MANAGER.name, "d", "n", 45L, 0L, "Valid", 5_000L, "tx_4"
            ).isFailure
        )
        assertTrue(
            TimeGovernanceEngine.buildCorrectionEvent(
                original, "uid_mgr", DeviceRole.MANAGER.name, "d", "n", 45L, 5L, "   ", 5_000L, "tx_5"
            ).isFailure
        )
    }

    @Test
    fun evaluateRemoteDevice_coversHealthyOfflineLowBatteryCriticalAndRevoked() {
        val now = 1_000_000_000L

        val healthy = DeviceRecord(
            id = "d1",
            deviceName = "Pixel",
            batteryPct = 80,
            isCharging = false,
            lastSyncEpochMs = now - 60_000L,
            revoked = false
        )
        val healthyEval = HealthMonitorEngine.evaluateRemoteDevice(healthy, null, now)
        assertEquals(HealthSeverity.HEALTHY, healthyEval.severity)
        assertEquals(100, healthyEval.scorePct)

        val offline = healthy.copy(id = "d2", lastSyncEpochMs = now - 40L * 60_000L)
        val offlineEval = HealthMonitorEngine.evaluateRemoteDevice(offline, null, now)
        assertEquals(HealthSeverity.OFFLINE, offlineEval.severity)
        assertTrue(offlineEval.issues.any { it.code == "DEV_OFFLINE" })

        val lowBat = healthy.copy(id = "d3", batteryPct = 9, isCharging = false)
        val lowBatEval = HealthMonitorEngine.evaluateRemoteDevice(lowBat, null, now)
        assertEquals(HealthSeverity.WARNING, lowBatEval.severity)
        assertTrue(lowBatEval.issues.any { it.code == "LOW_BATTERY" })

        val revoked = healthy.copy(id = "d4", revoked = true)
        val revokedEval = HealthMonitorEngine.evaluateRemoteDevice(revoked, null, now)
        assertEquals(HealthSeverity.REVOKED, revokedEval.severity)
        assertEquals(0, revokedEval.scorePct)

        val criticalSnap = DeviceHealthSnapshot(
            deviceId = "d5",
            usageAccess = false,
            accessibility = false,
            batteryPct = 50,
            isCharging = true,
            lastSyncEpochMs = now - 30_000L
        )
        val critEval = HealthMonitorEngine.evaluateRemoteDevice(healthy.copy(id = "d5"), criticalSnap, now)
        assertEquals(HealthSeverity.CRITICAL, critEval.severity)
        assertTrue(critEval.issues.any { it.code == "PERM_USAGE" })
        assertTrue(critEval.issues.any { it.code == "PERM_A11Y" })
    }

    @Test
    fun hapticGate_dedupesNewLifecycleEvents() {
        val gate = HapticEventGate(dedupeRetentionMs = 60_000L)
        val settings = HapticSettings()
        val thresholdKey = TimeGovernanceEngine.buildThresholdAlertKey(10L, "2026-12-22")
        val exhaustedKey = TimeGovernanceEngine.buildExhaustedAlertKey("com.pkg", "2026-12-22")

        assertTrue(gate.shouldFire(HapticEvent.THRESHOLD_WARNING, settings, true, true, true, 1_000L, thresholdKey))
        assertFalse(gate.shouldFire(HapticEvent.THRESHOLD_WARNING, settings, true, true, true, 20_000L, thresholdKey))

        assertTrue(gate.shouldFire(HapticEvent.TIME_EXHAUSTED, settings, true, true, true, 25_000L, exhaustedKey))
        assertFalse(gate.shouldFire(HapticEvent.TIME_EXHAUSTED, settings, true, true, true, 35_000L, exhaustedKey))

        assertTrue(gate.shouldFire(HapticEvent.COMPLETE, settings, true, true, true, 40_000L, "focus_complete_s1"))
        assertFalse(gate.shouldFire(HapticEvent.COMPLETE, settings, true, true, true, 45_000L, "focus_complete_s1"))

        assertTrue(gate.shouldFire(HapticEvent.SYNC_EVENT, settings, true, true, true, 50_000L, "linked_devices_2"))
        assertFalse(gate.shouldFire(HapticEvent.SYNC_EVENT, settings, true, true, true, 55_000L, "linked_devices_2"))
    }
}
