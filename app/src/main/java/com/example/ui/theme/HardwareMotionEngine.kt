package com.example.ui.theme

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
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

enum class GlassRenderingMode {
    ADAPTIVE_TINT,
    FLAT_SOLID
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
    val isLowMemory: Boolean = false,
    val cpuCores: Int = 4,
    val refreshRateHz: Int = 60,
    val isPowerSaveMode: Boolean = false,
    val thermalStatus: Int = 0
)

val LocalMotionTier = staticCompositionLocalOf { MotionTier.BALANCED }
val LocalGlassRenderingMode = staticCompositionLocalOf { GlassRenderingMode.ADAPTIVE_TINT }

private fun readDisplayRefreshRateHz(context: Context): Int {
    return runCatching {
        val dm = context.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        display?.refreshRate?.roundToInt()?.coerceIn(30, 240) ?: 60
    }.getOrDefault(60)
}

private fun readThermalStatus(pm: PowerManager?): Int {
    if (pm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
    return runCatching { pm.currentThermalStatus }.getOrDefault(0)
}

/**
 * Inspects real device hardware specs (RAM, low-memory, CPU cores, display refresh rate,
 * power-save mode, and API 29+ thermal headroom) to tune GPU-only animations safely.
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
    val isLowMem = memInfo.lowMemory
    val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    val refreshRate = readDisplayRefreshRateHz(context)
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val powerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
    val thermal = readThermalStatus(pm)

    return DeviceHardwareSpecs(
        ramGb = totalRamGb,
        isLowRamDevice = isLowRam,
        isLowMemory = isLowMem,
        cpuCores = cpuCores,
        refreshRateHz = refreshRate,
        isPowerSaveMode = powerSave,
        thermalStatus = thermal
    )
}

/**
 * Observes live display refresh-rate changes, power-save mode toggles, and API 29+ thermal
 * status changes while the composition is active, cleaning up all listeners on dispose.
 */
@Composable
fun rememberLiveHardwareSpecs(context: Context): DeviceHardwareSpecs {
    val appContext = remember(context) { context.applicationContext }
    var specs by remember(appContext) { mutableStateOf(detectDeviceHardwareSpecs(appContext)) }

    DisposableEffect(appContext) {
        val mainHandler = Handler(Looper.getMainLooper())
        val dm = appContext.getSystemService(DisplayManager::class.java)
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    val hz = readDisplayRefreshRateHz(appContext)
                    if (hz != specs.refreshRateHz) specs = specs.copy(refreshRateHz = hz)
                }
            }
        }
        runCatching { dm?.registerDisplayListener(displayListener, mainHandler) }

        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val save = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
                if (save != specs.isPowerSaveMode) specs = specs.copy(isPowerSaveMode = save)
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        val receiverRegistered = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                powerSaveReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            true
        }.getOrDefault(false)

        var thermalListener: Any? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                if (status != specs.thermalStatus) specs = specs.copy(thermalStatus = status)
            }
            val added = runCatching {
                pm.addThermalStatusListener(listener)
                true
            }.getOrDefault(false)
            if (added) thermalListener = listener
        }

        onDispose {
            runCatching { dm?.unregisterDisplayListener(displayListener) }
            if (receiverRegistered) runCatching { appContext.unregisterReceiver(powerSaveReceiver) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null && thermalListener != null) {
                runCatching {
                    pm.removeThermalStatusListener(thermalListener as PowerManager.OnThermalStatusChangedListener)
                }
            }
        }
    }

    return specs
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
            specs.isLowRamDevice ||
                specs.isLowMemory ||
                specs.isPowerSaveMode ||
                specs.thermalStatus >= 3 || // THERMAL_STATUS_SEVERE
                specs.ramGb < 5.5f ||
                specs.cpuCores < 4 ->
                MotionTier.LITE
            specs.thermalStatus >= 2 -> // THERMAL_STATUS_MODERATE steps FULL down to BALANCED
                MotionTier.BALANCED
            specs.ramGb >= 5.5f && specs.cpuCores >= 6 && (specs.refreshRateHz >= 85 || specs.ramGb >= 7.5f) ->
                MotionTier.FULL
            specs.refreshRateHz <= 65 && specs.ramGb < 6.5f ->
                MotionTier.LITE
            else -> MotionTier.BALANCED
        }
    }
}

fun resolveGlassRenderingMode(
    tier: MotionTier,
    surfaceEffectsEnabled: Boolean,
    reduceMotion: Boolean
): GlassRenderingMode {
    if (!surfaceEffectsEnabled || reduceMotion || tier == MotionTier.LITE) {
        return GlassRenderingMode.FLAT_SOLID
    }
    return GlassRenderingMode.ADAPTIVE_TINT
}
