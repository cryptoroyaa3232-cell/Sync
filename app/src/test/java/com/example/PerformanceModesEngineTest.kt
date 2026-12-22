package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BatteryProfile
import com.example.data.local.LocalPreferencesStore
import com.example.domain.PerformanceAutomationSettings
import com.example.domain.PerformanceMode
import com.example.domain.PerformanceModeConfig
import com.example.domain.PerformanceModeResolver
import com.example.domain.PerformanceMotionPolicy
import com.example.domain.PerformanceRuleSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class PerformanceModesEngineTest {

    @Test
    fun allModesHaveStrictlyOrderedSafeBoundedIntervals() {
        val max = PerformanceMode.MAXIMUM_ENFORCEMENT.toConfig()
        val bal = PerformanceMode.BALANCED.toConfig()
        val opt = PerformanceMode.OPTIMIZED.toConfig()
        val ultra = PerformanceMode.ULTRA_BATTERY_SAVER.toConfig()

        // Monotonic ordering across all 4 modes
        assertTrue(max.pollNoA11yMs < bal.pollNoA11yMs)
        assertTrue(bal.pollNoA11yMs < opt.pollNoA11yMs)
        assertTrue(opt.pollNoA11yMs < ultra.pollNoA11yMs)

        assertTrue(max.pollWithA11yMs < bal.pollWithA11yMs)
        assertTrue(bal.pollWithA11yMs < opt.pollWithA11yMs)
        assertTrue(opt.pollWithA11yMs < ultra.pollWithA11yMs)

        assertTrue(max.screenOffIdleMs < bal.screenOffIdleMs)
        assertTrue(bal.screenOffIdleMs < opt.screenOffIdleMs)
        assertTrue(opt.screenOffIdleMs < ultra.screenOffIdleMs)

        assertTrue(max.usageScanIntervalMs < bal.usageScanIntervalMs)
        assertTrue(bal.usageScanIntervalMs < opt.usageScanIntervalMs)
        assertTrue(opt.usageScanIntervalMs < ultra.usageScanIntervalMs)

        assertTrue(max.weeklyScanIntervalMs < bal.weeklyScanIntervalMs)
        assertTrue(bal.weeklyScanIntervalMs < opt.weeklyScanIntervalMs)
        assertTrue(opt.weeklyScanIntervalMs < ultra.weeklyScanIntervalMs)

        assertTrue(max.heartbeatIntervalMs < bal.heartbeatIntervalMs)
        assertTrue(bal.heartbeatIntervalMs < opt.heartbeatIntervalMs)
        assertTrue(opt.heartbeatIntervalMs < ultra.heartbeatIntervalMs)

        // Motion policies and history gating
        assertEquals(PerformanceMotionPolicy.FULL, max.motionPolicy)
        assertEquals(PerformanceMotionPolicy.BALANCED, bal.motionPolicy)
        assertEquals(PerformanceMotionPolicy.BALANCED_LITE, opt.motionPolicy)
        assertEquals(PerformanceMotionPolicy.LITE, ultra.motionPolicy)
        assertTrue(max.includePreviousWeek)
        assertTrue(bal.includePreviousWeek)
        assertTrue(opt.includePreviousWeek)
        assertFalse(ultra.includePreviousWeek)
        assertFalse(opt.allowDecorativeAnimations)
        assertFalse(ultra.allowDecorativeAnimations)
    }

    @Test
    fun legacyBatteryProfileMigrationMapsCleanly() {
        assertEquals(PerformanceMode.OPTIMIZED, PerformanceMode.fromRaw("ECO"))
        assertEquals(PerformanceMode.BALANCED, PerformanceMode.fromRaw("BALANCED"))
        assertEquals(PerformanceMode.ULTRA_BATTERY_SAVER, PerformanceMode.fromRaw("ULTRA"))
        assertEquals(PerformanceMode.MAXIMUM_ENFORCEMENT, PerformanceMode.fromRaw("maximum_enforcement"))
        assertEquals(PerformanceMode.BALANCED, PerformanceMode.fromRaw(null))
        assertEquals(PerformanceMode.BALANCED, PerformanceMode.fromRaw("UNKNOWN_MODE"))

        assertEquals(PerformanceMode.OPTIMIZED, BatteryProfile.ECO.toPerformanceMode())
        assertEquals(PerformanceMode.BALANCED, BatteryProfile.BALANCED.toPerformanceMode())
        assertEquals(PerformanceMode.ULTRA_BATTERY_SAVER, BatteryProfile.ULTRA.toPerformanceMode())

        assertEquals(BatteryProfile.ECO, BatteryProfile.fromPerformanceMode(PerformanceMode.OPTIMIZED))
        assertEquals(BatteryProfile.ULTRA, BatteryProfile.fromPerformanceMode(PerformanceMode.ULTRA_BATTERY_SAVER))
        assertEquals(BatteryProfile.BALANCED, BatteryProfile.fromPerformanceMode(PerformanceMode.BALANCED))
        assertEquals(BatteryProfile.BALANCED, BatteryProfile.fromPerformanceMode(PerformanceMode.MAXIMUM_ENFORCEMENT))
    }

    @Test
    fun manualOverrideAlwaysBeatsScheduleBatteryAndCharging() {
        val settings = PerformanceAutomationSettings(
            selectedMode = PerformanceMode.MAXIMUM_ENFORCEMENT,
            manualOverrideActive = true,
            autoRulesConsentGranted = true,
            batteryRulesEnabled = true,
            optimizedThresholdPct = 30,
            ultraThresholdPct = 15,
            chargingModeEnabled = true,
            chargingMode = PerformanceMode.BALANCED,
            scheduleEnabled = true,
            dayStartMin = 7 * 60,
            nightStartMin = 23 * 60,
            dayMode = PerformanceMode.BALANCED,
            nightMode = PerformanceMode.OPTIMIZED,
        )

        val resolved = PerformanceModeResolver.resolve(
            rawSettings = settings,
            batteryPct = 10,
            isCharging = false,
            isSystemPowerSave = true,
            currentMinuteOfDay = 23 * 60 + 30,
        )
        assertEquals(PerformanceMode.MAXIMUM_ENFORCEMENT, resolved.activeMode)
        assertEquals(PerformanceRuleSource.MANUAL, resolved.source)
        assertFalse(resolved.isAutoSwitched)
        assertTrue(resolved.isDelayedByOs)
    }

    @Test
    fun consentGatePreventsSilentAutoSwitchingAndExposesSuggestion() {
        val settings = PerformanceAutomationSettings(
            selectedMode = PerformanceMode.BALANCED,
            manualOverrideActive = false,
            autoRulesConsentGranted = false,
            batteryRulesEnabled = true,
            optimizedThresholdPct = 30,
            ultraThresholdPct = 15,
            scheduleEnabled = true,
            dayStartMin = 7 * 60,
            nightStartMin = 23 * 60,
            dayMode = PerformanceMode.BALANCED,
            nightMode = PerformanceMode.OPTIMIZED,
        )

        val resolved = PerformanceModeResolver.resolve(
            rawSettings = settings,
            batteryPct = 12,
            isCharging = false,
            isSystemPowerSave = false,
            currentMinuteOfDay = 23 * 60 + 10,
        )
        // Must remain on BALANCED until user explicitly consents
        assertEquals(PerformanceMode.BALANCED, resolved.activeMode)
        assertTrue(resolved.awaitingConsentForAutoRules)
        assertEquals(PerformanceMode.OPTIMIZED, resolved.suggestedMode)
        assertFalse(resolved.isAutoSwitched)
    }

    @Test
    fun scheduleBeatsBatteryAndHandlesOvernightWrapAround() {
        val settings = PerformanceAutomationSettings(
            selectedMode = PerformanceMode.BALANCED,
            manualOverrideActive = false,
            autoRulesConsentGranted = true,
            batteryRulesEnabled = true,
            optimizedThresholdPct = 30,
            ultraThresholdPct = 15,
            scheduleEnabled = true,
            dayStartMin = 7 * 60,
            nightStartMin = 23 * 60,
            dayMode = PerformanceMode.BALANCED,
            nightMode = PerformanceMode.OPTIMIZED,
        )

        // 23:30 is inside night window -> schedule wins over battery 10%
        val lateNight = PerformanceModeResolver.resolve(settings, 10, false, false, 23 * 60 + 30)
        assertEquals(PerformanceMode.OPTIMIZED, lateNight.activeMode)
        assertEquals(PerformanceRuleSource.SCHEDULE, lateNight.source)

        // 02:00 is also inside night window (overnight wrap)
        val afterMidnight = PerformanceModeResolver.resolve(settings, 80, false, false, 2 * 60)
        assertEquals(PerformanceMode.OPTIMIZED, afterMidnight.activeMode)
        assertEquals(PerformanceRuleSource.SCHEDULE, afterMidnight.source)

        // 10:00 is daytime window -> dayMode wins
        val morning = PerformanceModeResolver.resolve(settings, 20, false, false, 10 * 60)
        assertEquals(PerformanceMode.BALANCED, morning.activeMode)
        assertEquals(PerformanceRuleSource.SCHEDULE, morning.source)
    }

    @Test
    fun batteryThresholdEdgeCasesAndChargingRevert() {
        val settings = PerformanceAutomationSettings(
            selectedMode = PerformanceMode.MAXIMUM_ENFORCEMENT,
            manualOverrideActive = false,
            autoRulesConsentGranted = true,
            batteryRulesEnabled = true,
            optimizedThresholdPct = 30,
            ultraThresholdPct = 15,
            chargingModeEnabled = true,
            chargingMode = PerformanceMode.BALANCED,
            scheduleEnabled = false,
        )

        // 31% -> stays on baseline
        val above = PerformanceModeResolver.resolve(settings, 31, false, false, 12 * 60)
        assertEquals(PerformanceMode.MAXIMUM_ENFORCEMENT, above.activeMode)
        assertNull(above.revertTargetMode)

        // 30% -> switches to OPTIMIZED
        val atOpt = PerformanceModeResolver.resolve(settings, 30, false, false, 12 * 60)
        assertEquals(PerformanceMode.OPTIMIZED, atOpt.activeMode)
        assertEquals(PerformanceRuleSource.BATTERY, atOpt.source)
        assertEquals(PerformanceMode.MAXIMUM_ENFORCEMENT, atOpt.revertTargetMode)

        // 15% -> switches to ULTRA_BATTERY_SAVER
        val atUltra = PerformanceModeResolver.resolve(settings, 15, false, false, 12 * 60)
        assertEquals(PerformanceMode.ULTRA_BATTERY_SAVER, atUltra.activeMode)
        assertEquals(PerformanceRuleSource.BATTERY, atUltra.source)

        // Charging at 15% -> charging mode applies
        val charging = PerformanceModeResolver.resolve(settings, 15, true, false, 12 * 60)
        assertEquals(PerformanceMode.BALANCED, charging.activeMode)
        assertEquals(PerformanceRuleSource.CHARGING, charging.source)

        // OS Power Saver while not charging -> ULTRA_BATTERY_SAVER
        val powerSave = PerformanceModeResolver.resolve(settings, 60, false, true, 12 * 60)
        assertEquals(PerformanceMode.ULTRA_BATTERY_SAVER, powerSave.activeMode)
        assertEquals(PerformanceRuleSource.SYSTEM_POWER_SAVER, powerSave.source)
    }

    @Test
    fun invertedThresholdsAreNormalizedSafely() {
        val normalized = PerformanceAutomationSettings(
            optimizedThresholdPct = 15,
            ultraThresholdPct = 40,
            dayStartMin = -10,
            nightStartMin = 2000,
        ).normalized()
        assertEquals(15, normalized.optimizedThresholdPct)
        assertEquals(15, normalized.ultraThresholdPct)
        assertEquals(0, normalized.dayStartMin)
        assertEquals(PerformanceAutomationSettings.MINUTES_PER_DAY - 1, normalized.nightStartMin)
    }

    @Test
    fun localPreferencesStoreRoundTripsAndResetsPerformanceModes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalPreferencesStore(context)

        // Default is Balanced and automation off
        store.resetPerformanceSettingsToDefaults()
        val initial = store.preferencesFlow.first()
        assertEquals(PerformanceMode.BALANCED, initial.performanceMode)
        assertFalse(initial.perfAutoConsent)
        assertFalse(initial.perfBatteryRulesEnabled)
        assertFalse(initial.perfScheduleEnabled)
        assertEquals(7 * 60, initial.perfDayStartMin)
        assertEquals(23 * 60, initial.perfNightStartMin)
        assertEquals(PerformanceMode.BALANCED, initial.perfDayMode)
        assertEquals(PerformanceMode.OPTIMIZED, initial.perfNightMode)

        // Set custom mode + automation rules
        store.setPerformanceMode(PerformanceMode.MAXIMUM_ENFORCEMENT, manualOverride = true)
        store.setPerfAutoConsent(true)
        store.setPerfBatteryRules(
            enabled = true,
            optimizedThresholdPct = 35,
            ultraThresholdPct = 20,
            chargingModeEnabled = true,
            chargingMode = PerformanceMode.BALANCED,
        )
        store.setPerfSchedule(
            enabled = true,
            dayStartMin = 8 * 60,
            nightStartMin = 22 * 60,
            dayMode = PerformanceMode.MAXIMUM_ENFORCEMENT,
            nightMode = PerformanceMode.ULTRA_BATTERY_SAVER,
        )

        val saved = store.preferencesFlow.first()
        assertEquals(PerformanceMode.MAXIMUM_ENFORCEMENT, saved.performanceMode)
        assertEquals(BatteryProfile.BALANCED, saved.batteryProfile)
        assertTrue(saved.perfManualOverride)
        assertTrue(saved.perfAutoConsent)
        assertTrue(saved.perfBatteryRulesEnabled)
        assertEquals(35, saved.perfOptimizedThresholdPct)
        assertEquals(20, saved.perfUltraThresholdPct)
        assertTrue(saved.perfChargingModeEnabled)
        assertEquals(PerformanceMode.BALANCED, saved.perfChargingMode)
        assertTrue(saved.perfScheduleEnabled)
        assertEquals(8 * 60, saved.perfDayStartMin)
        assertEquals(22 * 60, saved.perfNightStartMin)
        assertEquals(PerformanceMode.MAXIMUM_ENFORCEMENT, saved.perfDayMode)
        assertEquals(PerformanceMode.ULTRA_BATTERY_SAVER, saved.perfNightMode)

        // Legacy setBatteryProfile keeps compatibility
        store.setBatteryProfile(BatteryProfile.ECO)
        val fromLegacy = store.preferencesFlow.first()
        assertEquals(PerformanceMode.OPTIMIZED, fromLegacy.performanceMode)
        assertEquals(BatteryProfile.ECO, fromLegacy.batteryProfile)

        // Clear manual override
        store.clearPerfManualOverride()
        assertFalse(store.preferencesFlow.first().perfManualOverride)

        // Reset restores clean defaults
        store.resetPerformanceSettingsToDefaults()
        val reset = store.preferencesFlow.first()
        assertEquals(PerformanceMode.BALANCED, reset.performanceMode)
        assertFalse(reset.perfManualOverride)
        assertFalse(reset.perfAutoConsent)
        assertFalse(reset.perfBatteryRulesEnabled)
        assertFalse(reset.perfScheduleEnabled)
    }

    @Test
    fun configConstructorRejectsZeroOrUnboundedIntervals() {
        val invalid = runCatching {
            PerformanceModeConfig(
                mode = PerformanceMode.BALANCED,
                pollNoA11yMs = 0L,
                pollWithA11yMs = 0L,
                screenOffIdleMs = 0L,
                usageScanIntervalMs = 0L,
                weeklyScanIntervalMs = 0L,
                uiRefreshIntervalMs = 0L,
                heartbeatIntervalMs = 0L,
                heartbeatIdleMs = 0L,
                includePreviousWeek = false,
                motionPolicy = PerformanceMotionPolicy.LITE,
                allowDecorativeAnimations = false,
            )
        }
        assertTrue(invalid.isFailure)
    }
}
