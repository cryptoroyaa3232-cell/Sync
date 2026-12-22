package com.example.ui.haptics

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Central Android Haptic Feedback Manager for Sync.
 * - Uses VibratorManager (API 31+) / Vibrator (API 24–30) with VibrationEffect predefined/waveforms.
 * - Gracefully handles devices lacking a vibrator without crashing.
 * - Respects OS Settings.System.HAPTIC_FEEDBACK_ENABLED and app-level HapticSettings.
 * - Applies priority, throttling, and deduplication via HapticEventGate.
 * - Never allocates coroutines or blocks the main thread.
 */
class HapticFeedbackManager(
    context: Context,
    private val gate: HapticEventGate = HapticEventGate()
) {
    private val appContext: Context = context.applicationContext

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    val hasVibrator: Boolean
        get() = runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)

    @Volatile
    var settings: HapticSettings = HapticSettings()

    @Volatile
    var isAppForeground: Boolean = true

    fun isSystemHapticsEnabled(): Boolean = runCatching {
        Settings.System.getInt(appContext.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
    }.getOrDefault(true)

    /**
     * Triggers a context-aware haptic event if permitted by user preferences, OS settings,
     * foreground lifecycle, hardware availability, cooldowns, and deduplication key.
     *
     * @return true if dispatched to hardware or Compose fallback, false if suppressed.
     */
    fun trigger(
        event: HapticEvent,
        deduplicationKey: String? = null,
        composeFallback: HapticFeedback? = null
    ): Boolean {
        val nowMs = SystemClock.elapsedRealtime()
        val allowed = gate.shouldFire(
            event = event,
            settings = settings,
            hasVibrator = hasVibrator || composeFallback != null,
            systemHapticsEnabled = isSystemHapticsEnabled(),
            isAppForeground = isAppForeground,
            nowMs = nowMs,
            deduplicationKey = deduplicationKey
        )
        if (!allowed) return false

        val spec = HapticPatternLibrary.resolve(event, settings.intensity)
        val dispatched = dispatchToVibrator(spec)
        if (!dispatched && composeFallback != null) {
            runCatching {
                val type = when (event.priority) {
                    1 -> HapticFeedbackType.TextHandleMove
                    else -> HapticFeedbackType.LongPress
                }
                composeFallback.performHapticFeedback(type)
            }
            return true
        }
        return dispatched
    }

    /**
     * Preview haptic feedback explicitly from the Settings test button (bypasses category toggles
     * when master switch is ON, still respects OS settings and hardware check).
     */
    fun preview(intensity: HapticIntensity = settings.intensity): Boolean {
        if (!hasVibrator || !isSystemHapticsEnabled()) return false
        val spec = HapticPatternLibrary.resolve(HapticEvent.SUCCESS, intensity)
        return dispatchToVibrator(spec)
    }

    private fun dispatchToVibrator(spec: HapticWaveformSpec): Boolean {
        val vib = vibrator ?: return false
        if (!hasVibrator) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && spec.predefined != null) {
                val effectId = when (spec.predefined) {
                    PredefinedSystemEffect.TICK -> VibrationEffect.EFFECT_TICK
                    PredefinedSystemEffect.CLICK -> VibrationEffect.EFFECT_CLICK
                    PredefinedSystemEffect.DOUBLE_CLICK -> VibrationEffect.EFFECT_DOUBLE_CLICK
                    PredefinedSystemEffect.HEAVY_CLICK -> VibrationEffect.EFFECT_HEAVY_CLICK
                }
                // For STRONG/SUBTLE non-balanced waveform sensitivity on devices with amplitude control,
                // prefer scaled waveform for expressive outcomes when amplitude control is supported.
                if (vib.hasAmplitudeControl() && settings.intensity != HapticIntensity.BALANCED) {
                    vib.vibrate(VibrationEffect.createWaveform(spec.timingsMs, spec.amplitudes, -1))
                } else {
                    vib.vibrate(VibrationEffect.createPredefined(effectId))
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vib.hasAmplitudeControl()) {
                    vib.vibrate(VibrationEffect.createWaveform(spec.timingsMs, spec.amplitudes, -1))
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(spec.fallbackDurationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(spec.fallbackDurationMs)
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        @Volatile
        private var INSTANCE: HapticFeedbackManager? = null

        fun getInstance(context: Context): HapticFeedbackManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: HapticFeedbackManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

val LocalHapticSettings = staticCompositionLocalOf { HapticSettings() }

val LocalHapticFeedbackManager = staticCompositionLocalOf<HapticFeedbackManager?> { null }

@Composable
fun ProvideHapticManager(
    settings: HapticSettings,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val manager = remember(context) { HapticFeedbackManager.getInstance(context) }
    manager.settings = settings
    CompositionLocalProvider(
        LocalHapticSettings provides settings,
        LocalHapticFeedbackManager provides manager,
        content = content
    )
}

@Composable
fun rememberHapticDispatcher(): (HapticEvent, String?) -> Unit {
    val manager = LocalHapticFeedbackManager.current
    val fallback = LocalHapticFeedback.current
    return remember(manager, fallback) {
        { event, dedupeKey ->
            manager?.trigger(event, deduplicationKey = dedupeKey, composeFallback = fallback)
        }
    }
}
