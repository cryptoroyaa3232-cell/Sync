package com.example.enforcement

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import com.example.data.local.AppPreferences
import com.example.domain.PerformanceModeResolver
import com.example.domain.ResolvedPerformanceState
import java.util.Calendar

data class BatteryTelemetry(
    val percentage: Int,
    val isCharging: Boolean
)

object DeviceTelemetryHelper {
    fun readBattery(context: Context): BatteryTelemetry {
        val intent = runCatching {
            context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return BatteryTelemetry(percentage = -1, isCharging = false)

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryTelemetry(percentage = pct, isCharging = charging)
    }

    fun isSystemPowerSaveMode(context: Context): Boolean = runCatching {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    }.getOrDefault(false)

    fun resolvePerformanceState(
        context: Context,
        prefs: AppPreferences,
        battery: BatteryTelemetry = readBattery(context),
        isSystemPowerSave: Boolean = isSystemPowerSaveMode(context),
        minuteOfDay: Int = currentMinuteOfDay(),
    ): ResolvedPerformanceState = PerformanceModeResolver.resolve(
        rawSettings = prefs.toPerformanceAutomationSettings(),
        batteryPct = battery.percentage.takeIf { it in 0..100 },
        isCharging = battery.isCharging,
        isSystemPowerSave = isSystemPowerSave,
        currentMinuteOfDay = minuteOfDay,
    )

    private fun currentMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }
}
