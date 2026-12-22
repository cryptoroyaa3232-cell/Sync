package com.example.domain

import java.util.Calendar
import java.util.Locale

/**
 * Pure aggregator for the Visual Usage Calendar Heatmap inside AnalyticsScreen.
 * Computes 5-tier intensity levels (0..4), explicit comparison deltas, and strictly separates
 * shared account balance minutes from total raw device screen time.
 */
object CalendarAggregator {

    data class DayUsageInput(
        val dateKey: String, // YYYY-MM-DD
        val totalDeviceMinutes: Long,
        val sharedAccountMinutes: Long = 0L,
        val perAppMinutes: Map<String, Long> = emptyMap(),
        val perDeviceMinutes: Map<String, Long> = emptyMap(),
        val launches: Long = 0L,
        val focusMinutes: Long = 0L,
        val overrideCount: Int = 0
    )

    data class CalendarDayCell(
        val dateKey: String,
        val dayOfMonth: Int,
        val totalDeviceMinutes: Long,
        val sharedAccountMinutes: Long,
        val intensityLevel: Int, // 0 = none/empty, 1..4 = low..very high
        val hasRecordedData: Boolean,
        val perAppMinutes: Map<String, Long>,
        val perDeviceMinutes: Map<String, Long>,
        val launches: Long,
        val focusMinutes: Long,
        val overrideCount: Int,
        val deltaVsPreviousDayMinutes: Long?,
        val deltaVsPeriodAverageMinutes: Long
    )

    data class HeatmapSummary(
        val cells: List<CalendarDayCell>,
        val periodAverageMinutes: Long,
        val maxDayMinutes: Long,
        val totalRecordedDays: Int,
        val totalDeviceMinutesSum: Long,
        val totalSharedMinutesSum: Long
    )

    fun computeIntensityLevel(minutes: Long, maxMinutes: Long): Int {
        if (minutes <= 0L) return 0
        val ref = maxMinutes.coerceAtLeast(60L)
        val ratio = minutes.toFloat() / ref.toFloat()
        return when {
            ratio <= 0.25f -> 1
            ratio <= 0.50f -> 2
            ratio <= 0.75f -> 3
            else -> 4
        }
    }

    fun formatDateKey(epochMs: Long): String {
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
     * Generates a contiguous ordered heatmap grid for the past [days] ending at [endEpochMs].
     */
    fun buildTrailingHeatmap(
        inputs: List<DayUsageInput>,
        days: Int,
        endEpochMs: Long
    ): HeatmapSummary {
        val safeDays = days.coerceIn(7, 90)
        val byDate = inputs.associateBy { it.dateKey }
        val cal = Calendar.getInstance().apply {
            timeInMillis = endEpochMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dateKeys = mutableListOf<Pair<String, Int>>()
        for (offset in (safeDays - 1) downTo 0) {
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = String.format(
                Locale.US,
                "%04d-%02d-%02d",
                c.get(Calendar.YEAR),
                c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH)
            )
            dateKeys += key to c.get(Calendar.DAY_OF_MONTH)
        }

        val recorded = dateKeys.mapNotNull { (k, _) -> byDate[k] }
        val totalDeviceSum = recorded.sumOf { it.totalDeviceMinutes.coerceAtLeast(0L) }
        val totalSharedSum = recorded.sumOf { it.sharedAccountMinutes.coerceAtLeast(0L) }
        val avg = if (recorded.isNotEmpty()) totalDeviceSum / recorded.size else 0L
        val maxDay = recorded.maxOfOrNull { it.totalDeviceMinutes } ?: 0L

        var prevMinutes: Long? = null
        val cells = dateKeys.map { (key, dayOfMonth) ->
            val input = byDate[key]
            val total = input?.totalDeviceMinutes?.coerceAtLeast(0L) ?: 0L
            val shared = input?.sharedAccountMinutes?.coerceAtLeast(0L) ?: 0L
            val deltaPrev = if (input != null && prevMinutes != null) total - prevMinutes!! else null
            if (input != null) prevMinutes = total
            CalendarDayCell(
                dateKey = key,
                dayOfMonth = dayOfMonth,
                totalDeviceMinutes = total,
                sharedAccountMinutes = shared,
                intensityLevel = computeIntensityLevel(total, maxDay),
                hasRecordedData = input != null,
                perAppMinutes = input?.perAppMinutes.orEmpty(),
                perDeviceMinutes = input?.perDeviceMinutes.orEmpty(),
                launches = input?.launches ?: 0L,
                focusMinutes = input?.focusMinutes ?: 0L,
                overrideCount = input?.overrideCount ?: 0,
                deltaVsPreviousDayMinutes = deltaPrev,
                deltaVsPeriodAverageMinutes = if (input != null) total - avg else 0L
            )
        }

        return HeatmapSummary(
            cells = cells,
            periodAverageMinutes = avg,
            maxDayMinutes = maxDay,
            totalRecordedDays = recorded.size,
            totalDeviceMinutesSum = totalDeviceSum,
            totalSharedMinutesSum = totalSharedSum
        )
    }

    fun intensityLabel(level: Int, isFa: Boolean): String = when (level) {
        0 -> if (isFa) "بدون مصرف" else "None"
        1 -> if (isFa) "کم" else "Low"
        2 -> if (isFa) "متوسط" else "Moderate"
        3 -> if (isFa) "زیاد" else "High"
        else -> if (isFa) "بسیار زیاد" else "Peak"
    }
}
