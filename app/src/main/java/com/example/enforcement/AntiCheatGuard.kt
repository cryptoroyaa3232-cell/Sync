package com.example.enforcement

import com.example.data.model.DeviceMode
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity

data class AntiCheatFinding(
    val type: TamperEventType,
    val severity: TamperSeverity,
    val reasonKey: String,
    val detailFa: String,
    val detailEn: String
)

/**
 * Zero-loophole anti-cheat engine anticipating real bypass scenarios across devices:
 * 1. Wall-clock rollback / timezone manipulation (checked against monotonic elapsedRealtime)
 * 2. Replay attacks on remote commands (strictly increasing sequence number + TTL window)
 * 3. Offline evasion (excessive gap without heartbeat from managed child device)
 * 4. Dual-app / app-cloner / browser bypass awareness
 * 5. Child attempting to change mode, disable tamper guard, edit limits, or unpair without Parent PIN
 */
object AntiCheatGuard {
    const val CLOCK_DRIFT_TOLERANCE_MS = 120_000L // 2 minutes tolerance for NTP adjustments
    const val OFFLINE_EVASION_THRESHOLD_MS = 20L * 60_000L // 20 minutes without heartbeat
    const val MAX_COMMAND_AGE_MS = 10L * 60_000L // 10 minutes max skew on signed commands

    private val CLONER_PACKAGES = setOf(
        "com.lbe.parallel.intl",
        "com.parallel.space.lite",
        "com.excelliance.dualaid",
        "com.ludashi.dualspace",
        "com.oasisfeng.island",
        "com.samsung.android.da.daagent",
        "com.dualapp.cloner"
    )

    private val BROWSER_KEYWORDS = listOf(
        "chrome", "firefox", "opera", "brave", "edge", "ucbrowser", "duckduckgo", "sbrowser", "browser"
    )

    /**
     * Detects backward OR suspicious forward wall-clock jumps relative to monotonic elapsedRealtime.
     * Note: after a reboot elapsedRealtime drops below lastElapsedMs, so reboot is ignored cleanly.
     */
    fun detectClockManipulation(
        lastWallMs: Long,
        lastElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): AntiCheatFinding? {
        if (lastWallMs <= 0L || lastElapsedMs <= 0L) return null
        if (nowElapsedMs < lastElapsedMs) return null // Device rebooted; handled by BootRecoveryReceiver
        val elapsedDelta = nowElapsedMs - lastElapsedMs
        val expectedWallMs = lastWallMs + elapsedDelta
        val driftMs = nowWallMs - expectedWallMs
        return when {
            driftMs < -CLOCK_DRIFT_TOLERANCE_MS -> AntiCheatFinding(
                type = TamperEventType.CLOCK_DRIFT,
                severity = TamperSeverity.CRITICAL,
                reasonKey = "clock_rollback",
                detailFa = "ساعت دستگاه به عقب برگردانده شد (${(-driftMs / 60_000L).coerceAtLeast(1L)} دقیقه اختلاف)",
                detailEn = "Device clock rolled back (${(-driftMs / 60_000L).coerceAtLeast(1L)} min drift)"
            )
            driftMs > 10L * 60_000L -> AntiCheatFinding(
                type = TamperEventType.CLOCK_DRIFT,
                severity = TamperSeverity.WARNING,
                reasonKey = "clock_jump_forward",
                detailFa = "پرش غیرعادی ساعت دستگاه به جلو (${(driftMs / 60_000L).coerceAtLeast(1L)} دقیقه)",
                detailEn = "Suspicious forward clock jump (${(driftMs / 60_000L).coerceAtLeast(1L)} min)"
            )
            else -> null
        }
    }

    /**
     * Verifies strict monotonic sequence number to block replay attacks from captured LAN packets.
     */
    fun isReplayOrExpiredCommand(
        commandSeq: Long,
        lastExecutedSeq: Long,
        issuedAtEpochMs: Long,
        expiresAtEpochMs: Long,
        nowEpochMs: Long
    ): Boolean {
        if (commandSeq <= lastExecutedSeq) return true
        if (expiresAtEpochMs in 1L..nowEpochMs) return true
        if (issuedAtEpochMs > 0L && kotlin.math.abs(nowEpochMs - issuedAtEpochMs) > MAX_COMMAND_AGE_MS && expiresAtEpochMs <= 0L) {
            return true
        }
        return false
    }

    /**
     * Flags child devices that stay offline abnormally long while rules are active.
     */
    fun detectOfflineGap(lastSyncEpochMs: Long, nowEpochMs: Long): AntiCheatFinding? {
        if (lastSyncEpochMs <= 0L) return null
        val gapMs = nowEpochMs - lastSyncEpochMs
        if (gapMs < OFFLINE_EVASION_THRESHOLD_MS) return null
        val mins = gapMs / 60_000L
        return AntiCheatFinding(
            type = TamperEventType.OFFLINE_GAP,
            severity = TamperSeverity.WARNING,
            reasonKey = "offline_gap_${mins}m",
            detailFa = "دستگاه کودک به مدت $mins دقیقه از شبکه خارج بوده است",
            detailEn = "Child device stayed offline for $mins minutes"
        )
    }

    /**
     * Child devices can never bypass limits, disable protection, change roles, or unpair
     * without entering the Parent PIN or receiving a signed parent command.
     */
    fun requiresParentPin(deviceMode: DeviceMode, hasPinConfigured: Boolean): Boolean =
        deviceMode == DeviceMode.CHILD && hasPinConfigured

    fun isClonerApp(packageId: String): Boolean =
        packageId.lowercase() in CLONER_PACKAGES || "dual" in packageId.lowercase() && "space" in packageId.lowercase()

    fun isBrowserApp(packageId: String, label: String = ""): Boolean {
        val hay = "$packageId $label".lowercase()
        return BROWSER_KEYWORDS.any { it in hay }
    }

    /**
     * CHILD and PERSONAL devices always enforce local restrictions.
     * In bidirectional smart-sync mode, PARENT devices also enforce shared policies targeting them
     * when [allowSelfEnforce] is enabled.
     */
    fun shouldEnforceOnThisDevice(
        deviceMode: DeviceMode,
        allowSelfEnforce: Boolean = true
    ): Boolean = when (deviceMode) {
        DeviceMode.CHILD, DeviceMode.PERSONAL -> true
        DeviceMode.PARENT -> allowSelfEnforce
    }
}
