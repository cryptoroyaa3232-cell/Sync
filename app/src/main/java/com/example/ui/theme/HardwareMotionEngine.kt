package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.roundToInt

enum class MotionTier(val labelFa: String, val labelEn: String) {
    FULL("کامل (نرم و زنده)", "Full (Rich 120Hz)"),
    BALANCED("متعادل (۶۰ هرتز)", "Balanced (Smooth 60Hz)"),
    LITE("سبک (مصرف بهینه)", "Lite (Battery Safe)");

    val allowsContinuousPulse: Boolean get() = this == FULL
    val allowsSpringBounce: Boolean get() = this == FULL
    val allowsCounters: Boolean get() = this != LITE
    val allowsEntrances: Boolean get() = this != LITE
}

enum class MotionTierPreference(val labelFa: String, val labelEn: String) {
    AUTO("خودکار (سخت‌افزار)", "Auto (Hardware)"),
    FULL("کامل", "Full"),
    BALANCED("متعادل", "Balanced"),
    LITE("سبک", "Lite");

    companion object {
        fun fromRaw(raw: String?): MotionTierPreference =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

data class DeviceHardwareSpecs(
    val ramGb: Float = 4f,
    val isLowRamDevice: Boolean = false,
    val cpuCores: Int = 4,
    val refreshRateHz: Int = 60,
    val isPowerSaveMode: Boolean = false
)

val LocalMotionTier = staticCompositionLocalOf { MotionTier.BALANCED }

/**
 * Inspects real device hardware specs once at startup (plus live power-saver flag)
 * to tune GPU-only animations without heavy benchmarking.
 */
fun detectDeviceHardwareSpecs(context: Context): DeviceHardwareSpecs {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val totalRamGb = if (memInfo.totalMem > 0L) {
        (memInfo.totalMem / (1024f * 1024f * 1024f)).let { (it * 10f).roundToInt() / 10f }
    } else {
        4f
    }
    val isLowRam = am?.isLowRamDevice == true
    val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    val refreshRate = runCatching {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display ?: (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
        }
        display?.refreshRate?.roundToInt()?.coerceIn(30, 240) ?: 60
    }.getOrDefault(60)

    val powerSave = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    }.getOrDefault(false)

    return DeviceHardwareSpecs(
        ramGb = totalRamGb,
        isLowRamDevice = isLowRam,
        cpuCores = cpuCores,
        refreshRateHz = refreshRate,
        isPowerSaveMode = powerSave
    )
}

fun resolveMotionTier(
    specs: DeviceHardwareSpecs,
    preference: MotionTierPreference,
    reduceMotion: Boolean
): MotionTier {
    if (reduceMotion) return MotionTier.LITE
    return when (preference) {
        MotionTierPreference.FULL -> MotionTier.FULL
        MotionTierPreference.BALANCED -> MotionTier.BALANCED
        MotionTierPreference.LITE -> MotionTier.LITE
        MotionTierPreference.AUTO -> when {
            specs.isLowRamDevice || specs.isPowerSaveMode || specs.ramGb < 3.5f || specs.cpuCores < 4 ->
                MotionTier.LITE
            specs.ramGb >= 5.5f && specs.cpuCores >= 6 && (specs.refreshRateHz >= 85 || specs.ramGb >= 7.5f) ->
                MotionTier.FULL
            else -> MotionTier.BALANCED
        }
    }
}
