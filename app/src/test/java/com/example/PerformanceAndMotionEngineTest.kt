package com.example

import com.example.data.model.CrossDeviceEngine
import com.example.data.model.CrossDeviceEngine.UsageIntervalMs
import com.example.ui.theme.DeviceHardwareSpecs
import com.example.ui.theme.GlassRenderingMode
import com.example.ui.theme.MotionTier
import com.example.ui.theme.MotionTierPreference
import com.example.ui.theme.resolveGlassRenderingMode
import com.example.ui.theme.resolveMotionTier
import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceAndMotionEngineTest {

    // --- Shared-Time Overlap Deduplication ---

    @Test
    fun deduplicatedSharedMinutes_twoSimultaneousDevices_countsOnce() {
        val t0 = 1_700_000_000_000L
        val tenMin = 10 * 60_000L
        val intervals = listOf(
            UsageIntervalMs(startMs = t0, endMs = t0 + tenMin), // Phone A: 10:00-10:10
            UsageIntervalMs(startMs = t0, endMs = t0 + tenMin)  // Phone B: 10:00-10:10
        )
        assertEquals(10L, CrossDeviceEngine.deduplicatedSharedMinutes(intervals))
    }

    @Test
    fun deduplicatedSharedMinutes_partialOverlap_mergesToUnion() {
        val t0 = 1_700_000_000_000L
        val min = 60_000L
        val intervals = listOf(
            UsageIntervalMs(t0, t0 + 10 * min),           // Phone A: 10:00-10:10
            UsageIntervalMs(t0 + 5 * min, t0 + 15 * min), // Phone B: 10:05-10:15
            UsageIntervalMs(t0 + 20 * min, t0 + 25 * min) // Phone C: 10:20-10:25
        )
        val merged = CrossDeviceEngine.mergeActiveIntervalsMs(intervals)
        assertEquals(2, merged.size)
        assertEquals(20L, CrossDeviceEngine.deduplicatedSharedMinutes(intervals))
    }

    @Test
    fun deduplicatedSharedMinutes_disjointIntervals_sumsExactly() {
        val t0 = 1_700_000_000_000L
        val min = 60_000L
        val intervals = listOf(
            UsageIntervalMs(t0, t0 + 7 * min),
            UsageIntervalMs(t0 + 12 * min, t0 + 20 * min)
        )
        assertEquals(15L, CrossDeviceEngine.deduplicatedSharedMinutes(intervals))
    }

    @Test
    fun deduplicatedSharedMinutes_ignoresInvalidAndEmptyIntervals() {
        val t0 = 1_700_000_000_000L
        val intervals = listOf(
            UsageIntervalMs(t0 + 5_000L, t0),
            UsageIntervalMs(t0, t0)
        )
        assertEquals(emptyList<UsageIntervalMs>(), CrossDeviceEngine.mergeActiveIntervalsMs(intervals))
        assertEquals(0L, CrossDeviceEngine.deduplicatedSharedMinutes(intervals))
    }

    // --- Hardware-Adaptive Motion Engine ---

    @Test
    fun resolveMotionTier_highEndDevice_returnsFull() {
        val specs = DeviceHardwareSpecs(
            ramGb = 8f,
            isLowRamDevice = false,
            isLowMemory = false,
            cpuCores = 8,
            refreshRateHz = 120,
            isPowerSaveMode = false,
            thermalStatus = 0
        )
        assertEquals(MotionTier.FULL, resolveMotionTier(specs, MotionTierPreference.AUTO, reduceMotion = false))
    }

    @Test
    fun resolveMotionTier_moderateThermal_stepsFullDownToBalanced() {
        val specs = DeviceHardwareSpecs(
            ramGb = 8f,
            cpuCores = 8,
            refreshRateHz = 120,
            thermalStatus = 2 // THERMAL_STATUS_MODERATE
        )
        assertEquals(MotionTier.BALANCED, resolveMotionTier(specs, MotionTierPreference.AUTO, reduceMotion = false))
    }

    @Test
    fun resolveMotionTier_severeThermalOrPowerSaveOrLowMemory_returnsLite() {
        val base = DeviceHardwareSpecs(ramGb = 8f, cpuCores = 8, refreshRateHz = 120)
        assertEquals(MotionTier.LITE, resolveMotionTier(base.copy(thermalStatus = 3), MotionTierPreference.AUTO, false))
        assertEquals(MotionTier.LITE, resolveMotionTier(base.copy(isPowerSaveMode = true), MotionTierPreference.AUTO, false))
        assertEquals(MotionTier.LITE, resolveMotionTier(base.copy(isLowMemory = true), MotionTierPreference.AUTO, false))
        assertEquals(MotionTier.LITE, resolveMotionTier(base, MotionTierPreference.FULL, reduceMotion = true))
    }

    @Test
    fun resolveMotionTier_explicitUserOverride_respectedOutsideReduceMotion() {
        val low = DeviceHardwareSpecs(ramGb = 2f, isLowRamDevice = true, cpuCores = 2)
        assertEquals(MotionTier.FULL, resolveMotionTier(low, MotionTierPreference.FULL, reduceMotion = false))
        assertEquals(MotionTier.BALANCED, resolveMotionTier(low, MotionTierPreference.BALANCED, reduceMotion = false))
        assertEquals(MotionTier.LITE, resolveMotionTier(low, MotionTierPreference.LITE, reduceMotion = false))
    }

    // --- Adaptive Glass Rendering ---

    @Test
    fun resolveGlassRenderingMode_adaptiveTintOnMidHigh_flatOnLiteOrDisabled() {
        assertEquals(GlassRenderingMode.ADAPTIVE_TINT, resolveGlassRenderingMode(MotionTier.FULL, true, false))
        assertEquals(GlassRenderingMode.ADAPTIVE_TINT, resolveGlassRenderingMode(MotionTier.BALANCED, true, false))
        assertEquals(GlassRenderingMode.FLAT_SOLID, resolveGlassRenderingMode(MotionTier.LITE, true, false))
        assertEquals(GlassRenderingMode.FLAT_SOLID, resolveGlassRenderingMode(MotionTier.FULL, false, false))
        assertEquals(GlassRenderingMode.FLAT_SOLID, resolveGlassRenderingMode(MotionTier.FULL, true, true))
    }
}
