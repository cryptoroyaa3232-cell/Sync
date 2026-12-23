package com.example.externaltime

import com.example.data.model.AppPolicy
import com.example.domain.PerformanceMode
import java.security.MessageDigest
import java.util.TimeZone

/**
 * Pure-JVM validation, hashing, conflict resolution, deletion handling, target scoping,
 * and battery-aware scheduling engine for External Time Management Integration.
 */
object ExternalTimeSyncEngine {

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    private val FORBIDDEN_KEY_TOKENS = listOf(
        "token", "secret", "password", "pinhash", "pin_hash",
        "pairingcode", "pairing_code", "apikey", "api_key",
        "authorization", "credential", "privatekey", "hmac", "cookie"
    )

    const val MAX_RULES_PER_IMPORT = 200
    const val MAX_PAYLOAD_BYTES = 512_000

    data class ReconciliationResult(
        val mergedRules: List<ExternalTimeRule>,
        val addedCount: Int,
        val updatedCount: Int,
        val unchangedCount: Int,
        val conflictCount: Int,
        val removedCount: Int,
        val staleIgnoredCount: Int
    )

    fun isForbiddenSensitiveKey(key: String): Boolean {
        val normalized = key.trim().lowercase()
        return FORBIDDEN_KEY_TOKENS.any { token -> normalized.contains(token) }
    }

    /**
     * Validates a rule strictly without fabricating missing fields.
     * Returns null when valid, or a descriptive error message otherwise.
     */
    fun validateRule(rule: ExternalTimeRule): String? {
        val pkg = rule.packageId.trim()
        if (pkg.isBlank() || pkg.length > 150 || !PACKAGE_NAME_REGEX.matches(pkg)) {
            return "Invalid Android package name: '$pkg'"
        }
        if (rule.sourceId.isBlank()) return "Missing sourceId for $pkg"
        if (rule.externalRuleId.isBlank()) return "Missing externalRuleId for $pkg"
        if (rule.appLabel.length > 120) return "appLabel exceeds 120 characters for $pkg"
        if (rule.sourceVersion < 1L) return "sourceVersion must be >= 1 for $pkg"

        rule.dailyLimitMinutes?.let {
            if (it !in 0L..1440L) return "dailyLimitMinutes out of range (0..1440) for $pkg"
        }
        rule.weeklyLimitMinutes?.let {
            if (it !in 0L..10080L) return "weeklyLimitMinutes out of range (0..10080) for $pkg"
        }
        rule.scheduleStartMinute?.let {
            if (it !in 0..1439) return "scheduleStartMinute out of range (0..1439) for $pkg"
        }
        rule.scheduleEndMinute?.let {
            if (it !in 0..1439) return "scheduleEndMinute out of range (0..1439) for $pkg"
        }
        rule.activeDaysMask?.let {
            if (it !in 0..127) return "activeDaysMask out of range (0..127) for $pkg"
        }
        rule.breakIntervalMinutes?.let {
            if (it !in 0L..240L) return "breakIntervalMinutes out of range (0..240) for $pkg"
        }
        rule.breakDurationMinutes?.let {
            if (it !in 0L..60L) return "breakDurationMinutes out of range (0..60) for $pkg"
        }
        if (rule.customSchedules.size > 14) {
            return "Too many custom schedules for $pkg"
        }
        rule.customSchedules.forEach { win ->
            if (win.startMinuteOfDay !in 0..1439 || win.endMinuteOfDay !in 0..1439 || win.activeDaysMask !in 0..127) {
                return "Invalid custom schedule window for $pkg"
            }
        }
        rule.sourceUpdatedAtEpochMs?.let {
            if (it < 0L) return "Negative sourceUpdatedAtEpochMs for $pkg"
        }
        rule.sourceTimeZoneId?.takeIf { it.isNotBlank() }?.let { tz ->
            val known = TimeZone.getAvailableIDs().contains(tz) || tz.equals("UTC", ignoreCase = true) || tz.equals("GMT", ignoreCase = true)
            if (!known) return "Unknown sourceTimeZoneId '$tz' for $pkg"
        }
        return null
    }

    fun computeContentHash(rule: ExternalTimeRule): String {
        val canonical = buildString {
            append(rule.packageId.trim().lowercase()).append('|')
            append(rule.appLabel.trim()).append('|')
            append(rule.dailyLimitMinutes ?: "").append('|')
            append(rule.weeklyLimitMinutes ?: "").append('|')
            append(rule.scheduleStartMinute ?: "").append('|')
            append(rule.scheduleEndMinute ?: "").append('|')
            append(rule.activeDaysMask ?: "").append('|')
            append(rule.breakIntervalMinutes ?: "").append('|')
            append(rule.breakDurationMinutes ?: "").append('|')
            append(rule.enabledInSource).append('|')
            append(rule.sourceTimeZoneId.orEmpty()).append('|')
            rule.customSchedules.sortedWith(compareBy({ it.activeDaysMask }, { it.startMinuteOfDay }, { it.endMinuteOfDay }))
                .forEach { append(it.startMinuteOfDay).append(':').append(it.endMinuteOfDay).append(':').append(it.activeDaysMask).append(';') }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computePayloadHash(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Reconciles incoming external rules against cached external rules and existing Sync policies.
     * Rules:
     * 1. Manual Sync rules are NEVER overwritten without explicit user consent ([allowManualOverwriteKeys]).
     * 2. Older versions/timestamps never overwrite newer external versions.
     * 3. Removed external rules in a complete snapshot are soft-disabled and flagged for review.
     */
    fun reconcile(
        incomingRules: List<ExternalTimeRule>,
        existingExternalRules: List<ExternalTimeRule>,
        existingSyncPolicies: List<AppPolicy>,
        sourceId: String,
        isCompleteSnapshot: Boolean = true,
        allowManualOverwriteKeys: Set<String> = emptySet(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): ReconciliationResult {
        val existingForSource = existingExternalRules
            .filter { it.sourceId == sourceId }
            .associateBy { it.key }

        val manualPolicyByPackage = existingSyncPolicies
            .filter { !it.isDeleted && !ExternalTimeRuleMapper.isExternalPolicy(it) }
            .associateBy { it.packageId.trim().lowercase() }

        val seenKeys = mutableSetOf<String>()
        val merged = mutableListOf<ExternalTimeRule>()

        var added = 0
        var updated = 0
        var unchanged = 0
        var conflicts = 0
        var removed = 0
        var staleIgnored = 0

        for (raw in incomingRules) {
            val hash = raw.contentHash.ifBlank { computeContentHash(raw) }
            val incoming = raw.copy(sourceId = sourceId, contentHash = hash)
            val key = incoming.key
            seenKeys.add(key)

            val prev = existingForSource[key]
            val manualPolicy = manualPolicyByPackage[incoming.packageId.trim().lowercase()]

            // Stale version protection: older version or older timestamp at same version is ignored.
            if (prev != null) {
                val isOlderVersion = incoming.sourceVersion < prev.sourceVersion
                val sameVersionOlderTime = incoming.sourceVersion == prev.sourceVersion &&
                    incoming.sourceUpdatedAtEpochMs != null &&
                    prev.sourceUpdatedAtEpochMs != null &&
                    incoming.sourceUpdatedAtEpochMs < prev.sourceUpdatedAtEpochMs
                if (isOlderVersion || sameVersionOlderTime) {
                    merged.add(prev)
                    staleIgnored++
                    continue
                }
            }

            // Manual Sync conflict protection (default: preserve manual rule until user approves).
            val hasUnapprovedManualConflict = manualPolicy != null && key !in allowManualOverwriteKeys
            if (hasUnapprovedManualConflict) {
                conflicts++
                merged.add(
                    incoming.copy(
                        syncState = ExternalRuleSyncState.CONFLICT_MANUAL,
                        previousDailyLimitMinutes = prev?.dailyLimitMinutes,
                        conflictingManualPolicyId = manualPolicy!!.id,
                        conflictingManualDailyLimitMinutes = manualPolicy.dailyLimitMinutes,
                        targetDeviceIds = prev?.targetDeviceIds ?: emptyList(),
                        lastSyncedPolicyId = prev?.lastSyncedPolicyId,
                        localUpdatedAtEpochMs = nowEpochMs
                    )
                )
                continue
            }

            when {
                prev == null -> {
                    added++
                    merged.add(
                        incoming.copy(
                            syncState = ExternalRuleSyncState.NEW,
                            conflictingManualPolicyId = manualPolicy?.id,
                            conflictingManualDailyLimitMinutes = manualPolicy?.dailyLimitMinutes,
                            localUpdatedAtEpochMs = nowEpochMs
                        )
                    )
                }

                prev.contentHash == incoming.contentHash && prev.syncState != ExternalRuleSyncState.REMOVED_IN_SOURCE -> {
                    unchanged++
                    merged.add(
                        prev.copy(
                            sourceVersion = maxOf(prev.sourceVersion, incoming.sourceVersion),
                            sourceUpdatedAtEpochMs = incoming.sourceUpdatedAtEpochMs ?: prev.sourceUpdatedAtEpochMs,
                            syncState = if (prev.syncState == ExternalRuleSyncState.APPROVED) {
                                ExternalRuleSyncState.APPROVED
                            } else {
                                ExternalRuleSyncState.UNCHANGED
                            }
                        )
                    )
                }

                else -> {
                    updated++
                    merged.add(
                        incoming.copy(
                            syncState = ExternalRuleSyncState.UPDATED,
                            previousDailyLimitMinutes = prev.dailyLimitMinutes,
                            conflictingManualPolicyId = manualPolicy?.id,
                            conflictingManualDailyLimitMinutes = manualPolicy?.dailyLimitMinutes,
                            targetDeviceIds = prev.targetDeviceIds,
                            lastSyncedPolicyId = prev.lastSyncedPolicyId,
                            softDisabledAtEpochMs = null,
                            localUpdatedAtEpochMs = nowEpochMs
                        )
                    )
                }
            }
        }

        // Handle rules removed in the external source by soft-disabling and flagging for user review.
        for ((key, prev) in existingForSource) {
            if (key in seenKeys) continue
            if (isCompleteSnapshot) {
                if (prev.syncState != ExternalRuleSyncState.REMOVED_IN_SOURCE) {
                    removed++
                }
                merged.add(
                    prev.copy(
                        enabledInSource = false,
                        syncState = ExternalRuleSyncState.REMOVED_IN_SOURCE,
                        softDisabledAtEpochMs = prev.softDisabledAtEpochMs ?: nowEpochMs,
                        localUpdatedAtEpochMs = nowEpochMs
                    )
                )
            } else {
                merged.add(prev)
            }
        }

        return ReconciliationResult(
            mergedRules = merged.sortedBy { it.appLabel.lowercase() },
            addedCount = added,
            updatedCount = updated,
            unchangedCount = unchanged,
            conflictCount = conflicts,
            removedCount = removed,
            staleIgnoredCount = staleIgnored
        )
    }

    /**
     * Source-of-truth scoping: by default, the source device does NOT re-enforce imported
     * external rules (because the external app already enforces them locally).
     */
    fun resolveEffectiveTargetDevices(
        selectedTargetDeviceIds: List<String>,
        currentDeviceId: String,
        applyOnSourceDevice: Boolean
    ): List<String> {
        val cleaned = selectedTargetDeviceIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (currentDeviceId.isBlank()) return cleaned
        return if (applyOnSourceDevice) {
            (cleaned + currentDeviceId).distinct()
        } else {
            cleaned.filterNot { it == currentDeviceId }
        }
    }

    /**
     * Battery-aware auto-sync gate coordinated with Sync's existing PerformanceMode engine.
     */
    fun shouldRunAutoSync(
        moduleEnabled: Boolean,
        autoSyncEnabled: Boolean,
        intervalMinutes: Int,
        lastSyncEpochMs: Long,
        nowEpochMs: Long,
        isScreenOn: Boolean,
        isOnline: Boolean,
        performanceMode: PerformanceMode
    ): Boolean {
        if (!moduleEnabled || !autoSyncEnabled || !isScreenOn || !isOnline) return false
        if (performanceMode == PerformanceMode.ULTRA_BATTERY_SAVER) return false
        val baseIntervalMs = intervalMinutes.coerceIn(15, 720) * 60_000L
        val effectiveIntervalMs = when (performanceMode) {
            PerformanceMode.MAXIMUM_ENFORCEMENT -> baseIntervalMs
            PerformanceMode.BALANCED -> baseIntervalMs
            PerformanceMode.OPTIMIZED -> baseIntervalMs * 2L
            PerformanceMode.ULTRA_BATTERY_SAVER -> Long.MAX_VALUE
        }
        return (nowEpochMs - lastSyncEpochMs) >= effectiveIntervalMs
    }
}
