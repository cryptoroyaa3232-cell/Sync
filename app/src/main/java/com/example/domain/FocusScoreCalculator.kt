package com.example.domain

import com.example.data.model.LocalAppUsageSummary

data class FocusScoreBreakdown(
    val score: Int,
    val screenTimeFactor: Float,
    val focusGoalFactor: Float,
    val consistencyFactor: Float,
    val tier: FocusScoreTier
)

enum class FocusScoreTier {
    THRIVING, STEADY, BUILDING, RESET
}

/**
 * Pure, transparent calculator for the daily Focus Score (0..100).
 * Always encouraging — never shames the user.
 */
object FocusScoreCalculator {
    fun calculate(
        usageSummary: LocalAppUsageSummary,
        dailyQuotaBudgetMinutes: Long,
        completedFocusMinutesToday: Long,
        dailyFocusGoalMinutes: Long,
        overrideCountToday: Int,
        bedtimeEnabled: Boolean
    ): FocusScoreBreakdown {
        val budget = dailyQuotaBudgetMinutes.coerceAtLeast(30L).toFloat()
        val used = usageSummary.totalMinutesToday.coerceAtLeast(0L).toFloat()
        val screenTimeFactor = when {
            used <= 0f -> 0.85f
            used <= budget -> (1f - (used / budget) * 0.25f).coerceIn(0.75f, 1f)
            else -> (0.75f - ((used - budget) / budget) * 0.55f).coerceIn(0.15f, 0.75f)
        }

        val goal = dailyFocusGoalMinutes.coerceAtLeast(15L).toFloat()
        val focusGoalFactor = (completedFocusMinutesToday.toFloat() / goal).coerceIn(0f, 1f)

        val nightPenalty = if (bedtimeEnabled && usageSummary.nightUsageMinutes > 20L) 0.12f else 0f
        val overridePenalty = (overrideCountToday.coerceAtMost(5) * 0.06f)
        val consistencyFactor = (1f - nightPenalty - overridePenalty).coerceIn(0.25f, 1f)

        val weighted = (screenTimeFactor * 45f) + (focusGoalFactor * 35f) + (consistencyFactor * 20f)
        val score = weighted.toInt().coerceIn(0, 100)
        val tier = when {
            score >= 82 -> FocusScoreTier.THRIVING
            score >= 62 -> FocusScoreTier.STEADY
            score >= 40 -> FocusScoreTier.BUILDING
            else -> FocusScoreTier.RESET
        }
        return FocusScoreBreakdown(
            score = score,
            screenTimeFactor = screenTimeFactor,
            focusGoalFactor = focusGoalFactor,
            consistencyFactor = consistencyFactor,
            tier = tier
        )
    }
}
