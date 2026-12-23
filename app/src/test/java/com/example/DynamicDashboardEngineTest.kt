package com.example

import com.example.domain.DashboardScenarioId
import com.example.domain.DashboardSignals
import com.example.domain.DashboardStateCategory
import com.example.domain.DynamicDashboardEngine
import com.example.domain.PerformanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicDashboardEngineTest {

    @Test
    fun allSpecs_containsExactly40UniqueStates_fivePerCategory() {
        val specs = DynamicDashboardEngine.allSpecs
        assertEquals(40, specs.size)
        assertEquals(40, specs.map { it.id }.toSet().size)
        assertEquals((1..40).toList(), specs.map { it.index })
        DashboardStateCategory.entries.forEach { category ->
            val count = specs.count { it.category == category }
            assertEquals("Expected 5 states in $category", 5, count)
        }
        specs.forEach { spec ->
            assertTrue(spec.titleFa.isNotBlank())
            assertTrue(spec.titleEn.isNotBlank())
            assertTrue(spec.insightFa.isNotBlank())
            assertTrue(spec.insightEn.isNotBlank())
            assertTrue(spec.actionLabelFa.isNotBlank())
            assertTrue(spec.actionLabelEn.isNotBlank())
        }
    }

    @Test
    fun resolve_picksExpectedHighPriorityScenarios() {
        assertEquals(
            DashboardScenarioId.S08_FOCUS_PAUSED,
            DynamicDashboardEngine.resolve(DashboardSignals(activeFocusPaused = true, activeFocusStrict = true)).id
        )
        assertEquals(
            DashboardScenarioId.S06_FOCUS_STRICT_ACTIVE,
            DynamicDashboardEngine.resolve(DashboardSignals(activeFocusStrict = true, usedRatio = 0.9f)).id
        )
        assertEquals(
            DashboardScenarioId.S07_FOCUS_FLEXIBLE_ACTIVE,
            DynamicDashboardEngine.resolve(DashboardSignals(activeFocusFlexible = true)).id
        )
        assertEquals(
            DashboardScenarioId.S05_LIMIT_REACHED,
            DynamicDashboardEngine.resolve(DashboardSignals(totalConsumedMin = 180L, totalDailyQuotaMin = 180L, usedRatio = 1f)).id
        )
        assertEquals(
            DashboardScenarioId.S15_BEDTIME_GUARD_ACTIVE,
            DynamicDashboardEngine.resolve(DashboardSignals(bedtimeEnabled = true, isBedtimeWindow = true)).id
        )
        assertEquals(
            DashboardScenarioId.S37_PENDING_TIME_REQUEST,
            DynamicDashboardEngine.resolve(DashboardSignals(pendingTimeRequestsCount = 2)).id
        )
        assertEquals(
            DashboardScenarioId.S35_BATTERY_AUTO_SUGGESTION,
            DynamicDashboardEngine.resolve(DashboardSignals(perfSuggestionActive = true)).id
        )
        assertEquals(
            DashboardScenarioId.S28_SYNC_QUEUE_PENDING,
            DynamicDashboardEngine.resolve(DashboardSignals(pendingQueueCount = 3)).id
        )
        assertEquals(
            DashboardScenarioId.S30_DEVICE_DISCONNECTED,
            DynamicDashboardEngine.resolve(DashboardSignals(devicesCount = 2, onlineCount = 1)).id
        )
        assertEquals(
            DashboardScenarioId.S27_OFFLINE_PROTECTED,
            DynamicDashboardEngine.resolve(DashboardSignals(isOffline = true)).id
        )
    }

    @Test
    fun resolve_picksPatternsTrendsModesAndWelcomeStates() {
        assertEquals(
            DashboardScenarioId.S25_HEAVY_SURGE_WARNING,
            DynamicDashboardEngine.resolve(DashboardSignals(totalConsumedMin = 140L, yesterdayTotalMin = 100L)).id
        )
        assertEquals(
            DashboardScenarioId.S04_NEAR_LIMIT,
            DynamicDashboardEngine.resolve(DashboardSignals(totalConsumedMin = 140L, totalDailyQuotaMin = 180L, usedRatio = 0.78f)).id
        )
        assertEquals(
            DashboardScenarioId.S18_SINGLE_APP_DOMINANCE,
            DynamicDashboardEngine.resolve(DashboardSignals(totalConsumedMin = 60L, topAppShareRatio = 0.65f, usedRatio = 0.35f)).id
        )
        assertEquals(
            DashboardScenarioId.S17_FRAGMENTED_CHECKING,
            DynamicDashboardEngine.resolve(DashboardSignals(totalConsumedMin = 40L, unlockCountToday = 52L, usedRatio = 0.25f)).id
        )
        assertEquals(
            DashboardScenarioId.S10_STREAK_SURGE,
            DynamicDashboardEngine.resolve(DashboardSignals(focusStreakDays = 5L, totalConsumedMin = 20L, usedRatio = 0.1f)).id
        )
        assertEquals(
            DashboardScenarioId.S21_WEEKLY_WIN_DOWN,
            DynamicDashboardEngine.resolve(
                DashboardSignals(
                    weeklyMinutes = listOf(40, 45, 50, 42, 38, 40, 35),
                    lastWeekTotalMin = 450L,
                    totalConsumedMin = 35L,
                    usedRatio = 0.2f
                )
            ).id
        )
        assertEquals(
            DashboardScenarioId.S34_ULTRA_SAVER_STATIC,
            DynamicDashboardEngine.resolve(
                DashboardSignals(performanceMode = PerformanceMode.ULTRA_BATTERY_SAVER, totalConsumedMin = 20L, usedRatio = 0.12f)
            ).id
        )
        assertEquals(
            DashboardScenarioId.S31_MAX_ENFORCEMENT_ACTIVE,
            DynamicDashboardEngine.resolve(
                DashboardSignals(performanceMode = PerformanceMode.MAXIMUM_ENFORCEMENT, totalConsumedMin = 20L, usedRatio = 0.12f)
            ).id
        )
        assertEquals(
            DashboardScenarioId.S40_FIRST_DAY_WELCOME,
            DynamicDashboardEngine.resolve(
                DashboardSignals(totalConsumedMin = 0L, enabledPolicyCount = 0, focusStreakDays = 0L, permissionsGranted = 7)
            ).id
        )
    }

    @Test
    fun buildChartModel_handlesEmptyInputsSafely_andFlagsPreviewSamplesHonestly() {
        val emptySignals = DashboardSignals(totalDailyQuotaMin = 0L, hourlyMinutes = emptyList(), weeklyMinutes = emptyList())
        DynamicDashboardEngine.allSpecs.forEach { spec ->
            val live = DynamicDashboardEngine.buildChartModel(spec, emptySignals, isPreview = false)
            assertFalse(live.isSampleData)
            assertTrue(live.primaryRatio in 0f..1f)
            assertEquals(24, live.hourlyBars.size)
            assertEquals(7, live.weeklyBars.size)
            assertEquals(24, live.cumulativeActual.size)
            assertEquals(24, live.cumulativeBudget.size)
            assertEquals(12, live.unlockBins.size)
            assertEquals(14, live.streakDots.size)
            assertEquals(3, live.stats.size)
            assertFalse(live.deltaLeftValue.isNaN())
            assertFalse(live.deltaRightValue.isNaN())

            val preview = DynamicDashboardEngine.buildChartModel(spec, emptySignals, isPreview = true)
            assertTrue(preview.isSampleData)
            assertTrue(preview.primaryRatio in 0f..1f)
            assertEquals(24, preview.hourlyBars.size)
            assertEquals(7, preview.weeklyBars.size)
        }
    }
}
