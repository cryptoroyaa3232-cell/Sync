package com.example.ui.haptics

/**
 * Pure Kotlin haptic configuration, event taxonomy, waveform/effect mapping,
 * priority rules, deduplication, and throttling engine.
 * Zero Android framework imports so every rule is 100% JVM-unit-testable.
 */
enum class HapticIntensity(
    val labelFa: String,
    val labelEn: String,
    val amplitudeScale: Float
) {
    SUBTLE("ملایم", "Subtle", 0.50f),
    BALANCED("متعادل", "Balanced", 0.78f),
    STRONG("قوی", "Strong", 1.0f);

    companion object {
        fun fromRaw(raw: String?): HapticIntensity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

enum class HapticCategory {
    INTERACTIVE,
    OUTCOME,
    SHARED_TIME,
    SYNC
}

enum class HapticEvent(
    val category: HapticCategory,
    val priority: Int, // higher can preempt lower within burst gap
    val minCooldownMs: Long
) {
    // Interactive UI
    LIGHT_TAP(HapticCategory.INTERACTIVE, priority = 1, minCooldownMs = 45L),
    SELECTION(HapticCategory.INTERACTIVE, priority = 1, minCooldownMs = 55L),
    MEDIUM_IMPACT(HapticCategory.INTERACTIVE, priority = 2, minCooldownMs = 90L),

    // Outcome / Alerts
    HEAVY_IMPACT(HapticCategory.OUTCOME, priority = 3, minCooldownMs = 180L),
    SUCCESS(HapticCategory.OUTCOME, priority = 3, minCooldownMs = 220L),
    WARNING(HapticCategory.OUTCOME, priority = 3, minCooldownMs = 700L),
    ERROR(HapticCategory.OUTCOME, priority = 4, minCooldownMs = 260L),

    // Shared Time lifecycle (NEVER fired on 1s countdown ticks!)
    START(HapticCategory.SHARED_TIME, priority = 3, minCooldownMs = 300L),
    PAUSE(HapticCategory.SHARED_TIME, priority = 3, minCooldownMs = 300L),
    RESUME(HapticCategory.SHARED_TIME, priority = 3, minCooldownMs = 300L),
    COMPLETE(HapticCategory.SHARED_TIME, priority = 4, minCooldownMs = 500L),
    THRESHOLD_WARNING(HapticCategory.SHARED_TIME, priority = 3, minCooldownMs = 15_000L),
    TIME_EXHAUSTED(HapticCategory.SHARED_TIME, priority = 4, minCooldownMs = 5_000L),
    TIME_GRANTED(HapticCategory.SHARED_TIME, priority = 4, minCooldownMs = 400L),

    // Meaningful Sync transitions (NEVER fired on every Firebase snapshot!)
    SYNC_EVENT(HapticCategory.SYNC, priority = 2, minCooldownMs = 1_500L),
    SYNC_CONNECTED(HapticCategory.SYNC, priority = 3, minCooldownMs = 1_500L),
    SYNC_DISCONNECTED(HapticCategory.SYNC, priority = 3, minCooldownMs = 3_000L),
    SYNC_ERROR(HapticCategory.SYNC, priority = 4, minCooldownMs = 2_000L)
}

data class HapticSettings(
    val enabled: Boolean = true,
    val intensity: HapticIntensity = HapticIntensity.BALANCED,
    val interactiveEnabled: Boolean = true,
    val outcomeEnabled: Boolean = true,
    val sharedTimeEnabled: Boolean = true,
    val syncEnabled: Boolean = true
) {
    fun isCategoryEnabled(category: HapticCategory): Boolean {
        if (!enabled) return false
        return when (category) {
            HapticCategory.INTERACTIVE -> interactiveEnabled
            HapticCategory.OUTCOME -> outcomeEnabled
            HapticCategory.SHARED_TIME -> sharedTimeEnabled
            HapticCategory.SYNC -> syncEnabled
        }
    }
}

enum class PredefinedSystemEffect {
    TICK,
    CLICK,
    DOUBLE_CLICK,
    HEAVY_CLICK
}

data class HapticWaveformSpec(
    val predefined: PredefinedSystemEffect?,
    val timingsMs: LongArray,
    val amplitudes: IntArray,
    val fallbackDurationMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HapticWaveformSpec) return false
        return predefined == other.predefined &&
            timingsMs.contentEquals(other.timingsMs) &&
            amplitudes.contentEquals(other.amplitudes) &&
            fallbackDurationMs == other.fallbackDurationMs
    }

    override fun hashCode(): Int {
        var result = predefined?.hashCode() ?: 0
        result = 31 * result + timingsMs.contentHashCode()
        result = 31 * result + amplitudes.contentHashCode()
        result = 31 * result + fallbackDurationMs.hashCode()
        return result
    }
}

/**
 * Resolves concise, battery-safe tactile specs proportional to event significance and user intensity.
 * Total durations stay short (10ms–190ms) to avoid annoying buzzes or battery drain.
 */
object HapticPatternLibrary {
    fun resolve(event: HapticEvent, intensity: HapticIntensity): HapticWaveformSpec {
        val scale = intensity.amplitudeScale
        fun amp(base: Int): Int = (base * scale).toInt().coerceIn(24, 255)

        return when (event) {
            HapticEvent.LIGHT_TAP -> HapticWaveformSpec(
                predefined = if (intensity == HapticIntensity.SUBTLE) PredefinedSystemEffect.TICK else PredefinedSystemEffect.CLICK,
                timingsMs = longArrayOf(0L, 12L),
                amplitudes = intArrayOf(0, amp(70)),
                fallbackDurationMs = 12L
            )
            HapticEvent.SELECTION -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.TICK,
                timingsMs = longArrayOf(0L, 10L),
                amplitudes = intArrayOf(0, amp(85)),
                fallbackDurationMs = 10L
            )
            HapticEvent.MEDIUM_IMPACT -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.CLICK,
                timingsMs = longArrayOf(0L, 20L),
                amplitudes = intArrayOf(0, amp(145)),
                fallbackDurationMs = 20L
            )
            HapticEvent.HEAVY_IMPACT -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.HEAVY_CLICK,
                timingsMs = longArrayOf(0L, 30L),
                amplitudes = intArrayOf(0, amp(220)),
                fallbackDurationMs = 30L
            )
            HapticEvent.SUCCESS, HapticEvent.TIME_GRANTED, HapticEvent.SYNC_CONNECTED -> HapticWaveformSpec(
                predefined = if (intensity == HapticIntensity.SUBTLE) PredefinedSystemEffect.CLICK else PredefinedSystemEffect.DOUBLE_CLICK,
                timingsMs = longArrayOf(0L, 16L, 45L, 26L),
                amplitudes = intArrayOf(0, amp(120), 0, amp(200)),
                fallbackDurationMs = 42L
            )
            HapticEvent.WARNING, HapticEvent.THRESHOLD_WARNING, HapticEvent.SYNC_DISCONNECTED -> HapticWaveformSpec(
                predefined = null,
                timingsMs = longArrayOf(0L, 24L, 55L, 24L),
                amplitudes = intArrayOf(0, amp(160), 0, amp(140)),
                fallbackDurationMs = 48L
            )
            HapticEvent.ERROR, HapticEvent.SYNC_ERROR -> HapticWaveformSpec(
                predefined = null,
                timingsMs = longArrayOf(0L, 28L, 40L, 28L, 40L, 40L),
                amplitudes = intArrayOf(0, amp(200), 0, amp(200), 0, amp(240)),
                fallbackDurationMs = 60L
            )
            HapticEvent.START, HapticEvent.RESUME -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.CLICK,
                timingsMs = longArrayOf(0L, 18L, 40L, 22L),
                amplitudes = intArrayOf(0, amp(110), 0, amp(170)),
                fallbackDurationMs = 35L
            )
            HapticEvent.PAUSE -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.TICK,
                timingsMs = longArrayOf(0L, 20L, 40L, 12L),
                amplitudes = intArrayOf(0, amp(155), 0, amp(85)),
                fallbackDurationMs = 28L
            )
            HapticEvent.COMPLETE -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.DOUBLE_CLICK,
                timingsMs = longArrayOf(0L, 20L, 50L, 20L, 50L, 35L),
                amplitudes = intArrayOf(0, amp(130), 0, amp(180), 0, amp(230)),
                fallbackDurationMs = 55L
            )
            HapticEvent.TIME_EXHAUSTED -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.HEAVY_CLICK,
                timingsMs = longArrayOf(0L, 35L, 60L, 45L),
                amplitudes = intArrayOf(0, amp(210), 0, amp(245)),
                fallbackDurationMs = 65L
            )
            HapticEvent.SYNC_EVENT -> HapticWaveformSpec(
                predefined = PredefinedSystemEffect.TICK,
                timingsMs = longArrayOf(0L, 14L),
                amplitudes = intArrayOf(0, amp(105)),
                fallbackDurationMs = 14L
            )
        }
    }
}

/**
 * Stateful deduplication, priority, and throttling gate preventing duplicate or noisy haptics.
 */
class HapticEventGate(
    private val globalBurstGapMs: Long = 35L,
    private val dedupeRetentionMs: Long = 60_000L,
    private val maxDedupeEntries: Int = 128
) {
    private val lastFiredByEvent = mutableMapOf<HapticEvent, Long>()
    private val seenDedupeKeys = LinkedHashMap<String, Long>()
    private var lastGlobalFireMs: Long = -1L
    private var lastGlobalPriority: Int = 0

    @Synchronized
    fun shouldFire(
        event: HapticEvent,
        settings: HapticSettings,
        hasVibrator: Boolean,
        systemHapticsEnabled: Boolean,
        isAppForeground: Boolean,
        nowMs: Long,
        deduplicationKey: String? = null
    ): Boolean {
        if (!hasVibrator || !systemHapticsEnabled || !isAppForeground) return false
        if (!settings.isCategoryEnabled(event.category)) return false

        // Deduplicate explicit event keys (e.g. transactionId, snapshot revision, alertKey)
        if (!deduplicationKey.isNullOrBlank()) {
            pruneDedupe(nowMs)
            val prevSeen = seenDedupeKeys[deduplicationKey]
            if (prevSeen != null && (nowMs - prevSeen) < dedupeRetentionMs) {
                return false
            }
        }

        // Per-event cooldown
        val prevEventMs = lastFiredByEvent[event]
        if (prevEventMs != null && (nowMs - prevEventMs) < event.minCooldownMs) {
            return false
        }

        // Global burst protection (higher priority outcome/error can preempt low-priority taps)
        if (lastGlobalFireMs >= 0L && (nowMs - lastGlobalFireMs) < globalBurstGapMs) {
            if (event.priority <= lastGlobalPriority) {
                return false
            }
        }

        lastFiredByEvent[event] = nowMs
        lastGlobalFireMs = nowMs
        lastGlobalPriority = event.priority
        if (!deduplicationKey.isNullOrBlank()) {
            seenDedupeKeys[deduplicationKey] = nowMs
            while (seenDedupeKeys.size > maxDedupeEntries) {
                val eldest = seenDedupeKeys.entries.iterator().next().key
                seenDedupeKeys.remove(eldest)
            }
        }
        return true
    }

    @Synchronized
    fun reset() {
        lastFiredByEvent.clear()
        seenDedupeKeys.clear()
        lastGlobalFireMs = -1L
        lastGlobalPriority = 0
    }

    private fun pruneDedupe(nowMs: Long) {
        val it = seenDedupeKeys.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if ((nowMs - entry.value) >= dedupeRetentionMs) {
                it.remove()
            }
        }
    }
}
