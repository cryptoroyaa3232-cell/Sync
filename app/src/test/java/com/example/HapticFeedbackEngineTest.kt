package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalPreferencesStore
import com.example.ui.haptics.HapticCategory
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.HapticEventGate
import com.example.ui.haptics.HapticFeedbackManager
import com.example.ui.haptics.HapticIntensity
import com.example.ui.haptics.HapticPatternLibrary
import com.example.ui.haptics.HapticSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HapticFeedbackEngineTest {

    @Test
    fun allEvents_haveBoundedBatterySafeDurations_andValidWaveforms() {
        HapticEvent.entries.forEach { event ->
            HapticIntensity.entries.forEach { intensity ->
                val spec = HapticPatternLibrary.resolve(event, intensity)
                assertTrue(
                    "Fallback duration out of safe bounds for $event: ${spec.fallbackDurationMs}",
                    spec.fallbackDurationMs in 10L..65L
                )
                assertEquals(
                    "Timings and amplitudes length mismatch for $event",
                    spec.timingsMs.size,
                    spec.amplitudes.size
                )
                val totalMs = spec.timingsMs.sum()
                assertTrue(
                    "Total waveform duration too long for $event: ${totalMs}ms",
                    totalMs <= 220L
                )
                spec.amplitudes.forEachIndexed { idx, amp ->
                    if (idx % 2 == 1) {
                        assertTrue("Active amplitude out of [24..255] for $event/$intensity: $amp", amp in 24..255)
                    } else {
                        assertEquals("Pause amplitude must be 0 for $event", 0, amp)
                    }
                }
            }
        }
    }

    @Test
    fun intensityScaling_strictlyIncreasesPeakAmplitude() {
        assertEquals(HapticIntensity.BALANCED, HapticIntensity.fromRaw(null))
        assertEquals(HapticIntensity.BALANCED, HapticIntensity.fromRaw("UNKNOWN"))
        assertEquals(HapticIntensity.STRONG, HapticIntensity.fromRaw("strong"))

        val subtle = HapticPatternLibrary.resolve(HapticEvent.SUCCESS, HapticIntensity.SUBTLE)
        val balanced = HapticPatternLibrary.resolve(HapticEvent.SUCCESS, HapticIntensity.BALANCED)
        val strong = HapticPatternLibrary.resolve(HapticEvent.SUCCESS, HapticIntensity.STRONG)

        assertTrue(subtle.amplitudes.max() < balanced.amplitudes.max())
        assertTrue(balanced.amplitudes.max() < strong.amplitudes.max())
    }

    @Test
    fun masterSwitchOff_suppressesAllCategories() {
        val gate = HapticEventGate()
        val settings = HapticSettings(enabled = false)
        HapticEvent.entries.forEachIndexed { i, event ->
            assertFalse(
                "Event $event should be suppressed when master switch is off",
                gate.shouldFire(
                    event = event,
                    settings = settings,
                    hasVibrator = true,
                    systemHapticsEnabled = true,
                    isAppForeground = true,
                    nowMs = 10_000L + i * 20_000L
                )
            )
        }
    }

    @Test
    fun categoryToggles_suppressOnlyTheirOwnCategory() {
        val gate = HapticEventGate()

        val noInteractive = HapticSettings(interactiveEnabled = false)
        assertFalse(gate.shouldFire(HapticEvent.LIGHT_TAP, noInteractive, true, true, true, 1_000L))
        assertFalse(gate.shouldFire(HapticEvent.SELECTION, noInteractive, true, true, true, 2_000L))
        assertTrue(gate.shouldFire(HapticEvent.SUCCESS, noInteractive, true, true, true, 3_000L))

        val noOutcome = HapticSettings(outcomeEnabled = false)
        assertFalse(gate.shouldFire(HapticEvent.ERROR, noOutcome, true, true, true, 4_000L))
        assertFalse(gate.shouldFire(HapticEvent.WARNING, noOutcome, true, true, true, 5_000L))
        assertTrue(gate.shouldFire(HapticEvent.START, noOutcome, true, true, true, 6_000L))

        val noSharedTime = HapticSettings(sharedTimeEnabled = false)
        assertFalse(gate.shouldFire(HapticEvent.START, noSharedTime, true, true, true, 7_000L))
        assertFalse(gate.shouldFire(HapticEvent.PAUSE, noSharedTime, true, true, true, 8_000L))
        assertFalse(gate.shouldFire(HapticEvent.TIME_GRANTED, noSharedTime, true, true, true, 9_000L))
        assertTrue(gate.shouldFire(HapticEvent.SYNC_CONNECTED, noSharedTime, true, true, true, 10_000L))

        val noSync = HapticSettings(syncEnabled = false)
        assertFalse(gate.shouldFire(HapticEvent.SYNC_ERROR, noSync, true, true, true, 11_000L))
        assertFalse(gate.shouldFire(HapticEvent.SYNC_DISCONNECTED, noSync, true, true, true, 12_000L))
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, noSync, true, true, true, 13_000L))

        // Verify taxonomy completeness
        assertEquals(HapticCategory.INTERACTIVE, HapticEvent.LIGHT_TAP.category)
        assertEquals(HapticCategory.OUTCOME, HapticEvent.ERROR.category)
        assertEquals(HapticCategory.SHARED_TIME, HapticEvent.TIME_EXHAUSTED.category)
        assertEquals(HapticCategory.SYNC, HapticEvent.SYNC_EVENT.category)
    }

    @Test
    fun hardwareOsAndForegroundGates_suppressSafely() {
        val gate = HapticEventGate()
        val settings = HapticSettings()

        assertFalse(gate.shouldFire(HapticEvent.SUCCESS, settings, hasVibrator = false, systemHapticsEnabled = true, isAppForeground = true, nowMs = 1_000L))
        assertFalse(gate.shouldFire(HapticEvent.SUCCESS, settings, hasVibrator = true, systemHapticsEnabled = false, isAppForeground = true, nowMs = 2_000L))
        assertFalse(gate.shouldFire(HapticEvent.SUCCESS, settings, hasVibrator = true, systemHapticsEnabled = true, isAppForeground = false, nowMs = 3_000L))
        assertTrue(gate.shouldFire(HapticEvent.SUCCESS, settings, hasVibrator = true, systemHapticsEnabled = true, isAppForeground = true, nowMs = 4_000L))
    }

    @Test
    fun deduplicationKey_suppressesReplayWithinWindow_andAllowsAfterExpiry() {
        val gate = HapticEventGate(dedupeRetentionMs = 60_000L)
        val settings = HapticSettings()

        assertTrue(gate.shouldFire(HapticEvent.TIME_GRANTED, settings, true, true, true, 1_000L, deduplicationKey = "req_42"))
        // Replay after cooldown passes must still be deduped within retention window
        assertFalse(gate.shouldFire(HapticEvent.TIME_GRANTED, settings, true, true, true, 5_000L, deduplicationKey = "req_42"))
        // Different key passes after cooldown
        assertTrue(gate.shouldFire(HapticEvent.TIME_GRANTED, settings, true, true, true, 6_000L, deduplicationKey = "req_43"))
        // Same key allowed again after retention window expires
        assertTrue(gate.shouldFire(HapticEvent.TIME_GRANTED, settings, true, true, true, 62_000L, deduplicationKey = "req_42"))
    }

    @Test
    fun cooldownAndBurstGap_throttleSpam_butAllowHigherPriorityPreemption() {
        val gate = HapticEventGate(globalBurstGapMs = 35L)
        val settings = HapticSettings()

        // Fire low-priority tap at t = 1000
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 1_000L))
        // Immediate repeat tap blocked by cooldown & burst gap
        assertFalse(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 1_010L))
        // Same-priority SELECTION blocked within 35ms burst gap
        assertFalse(gate.shouldFire(HapticEvent.SELECTION, settings, true, true, true, 1_020L))
        // Higher-priority ERROR preempts inside burst gap
        assertTrue(gate.shouldFire(HapticEvent.ERROR, settings, true, true, true, 1_025L))
        // Lower-priority tap right after ERROR is suppressed
        assertFalse(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 1_050L))
        // Tap succeeds once cooldown and burst gap expire
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 1_100L))
    }

    @Test
    fun dedupeRetention_capsMemoryAtMaxEntries() {
        val gate = HapticEventGate(globalBurstGapMs = 0L, dedupeRetentionMs = 100_000L, maxDedupeEntries = 4)
        val settings = HapticSettings()

        // Insert 5 distinct keys with sufficient cooldown spacing
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 100L, "k1"))
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 200L, "k2"))
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 300L, "k3"))
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 400L, "k4"))
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 500L, "k5"))
        // k1 was evicted as eldest, so it can fire again
        assertTrue(gate.shouldFire(HapticEvent.LIGHT_TAP, settings, true, true, true, 600L, "k1"))
    }

    @Test
    fun manager_withoutHardwareVibrator_neverCrashesAndReturnsFalse() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = HapticFeedbackManager(context)
        manager.settings = HapticSettings(enabled = true, intensity = HapticIntensity.STRONG)
        manager.isAppForeground = true

        // Robolectric default vibrator hasVibrator() is false unless shadowed
        val triggered = manager.trigger(HapticEvent.SUCCESS)
        val previewed = manager.preview(HapticIntensity.SUBTLE)
        if (!manager.hasVibrator) {
            assertFalse(triggered)
            assertFalse(previewed)
        }
    }

    @Test
    fun localPreferencesStore_persistsAllSixHapticSettings() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalPreferencesStore(context)

        store.setHapticsEnabled(false)
        store.setHapticIntensity(HapticIntensity.STRONG)
        store.setHapticsInteractive(false)
        store.setHapticsOutcome(true)
        store.setHapticsSharedTime(false)
        store.setHapticsSync(false)

        val saved = store.preferencesFlow.first()
        assertFalse(saved.hapticsEnabled)
        assertEquals(HapticIntensity.STRONG, saved.hapticIntensity)
        assertFalse(saved.hapticsInteractive)
        assertTrue(saved.hapticsOutcome)
        assertFalse(saved.hapticsSharedTime)
        assertFalse(saved.hapticsSync)

        // Restore defaults cleanly for isolation
        store.setHapticsEnabled(true)
        store.setHapticIntensity(HapticIntensity.BALANCED)
        store.setHapticsInteractive(true)
        store.setHapticsSharedTime(true)
        store.setHapticsSync(true)
    }
}
