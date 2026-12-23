package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Shared Hub-and-Spoke workspace model inspired by Freedom, StayFree, and Google Family Link.
 * Supports both same-account multi-device sync and cross-account Manager/Parent ↔ Member/Child.
 */
@Keep
@IgnoreExtraProperties
data class HouseholdRecord(
    @DocumentId val id: String = "",
    val name: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val managerUids: List<String> = emptyList(),
    val lastJoinTokenCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Client-side invitation receipt returned by the trusted callable backend.
 * The raw secret stays in memory for QR/manual transfer and is never persisted by the client.
 */
@Keep
@IgnoreExtraProperties
data class PairingTokenRecord(
    @DocumentId val code: String = "",
    val householdId: String = "",
    val householdName: String = "",
    val createdByUid: String = "",
    val defaultRole: String = DeviceRole.MEMBER.name,
    val tokenSecret: String = "",
    val expiresAtEpochMs: Long = 0L,
    val used: Boolean = false,
    val usedByUid: String = "",
    val usedByDeviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isExpired(nowEpochMs: Long): Boolean = expiresAtEpochMs <= 0L || nowEpochMs >= expiresAtEpochMs
}

/**
 * Compact catalog entry uploaded by each device so Managers can pick apps visually
 * when issuing remote block/unblock commands instead of typing raw package IDs.
 */
@Keep
@IgnoreExtraProperties
data class SyncedDeviceApp(
    @DocumentId val id: String = "",
    val packageId: String = "",
    val appLabel: String = "",
    val category: String = AppCategory.OTHER.name,
    val todayMinutes: Long = 0L,
    val isBlocked: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Parsed QR pairing URI payload: `focussync://pair?code=123456&secret=abcd...`
 */
data class ParsedPairingInput(
    val code: String,
    val secret: String? = null
)

enum class PresenceState {
    ONLINE,
    RECENT,
    OFFLINE,
    REVOKED
}

object CrossDeviceEngine {
    const val PAIRING_TTL_MS: Long = 5L * 60_000L // 5 minutes
    const val ONLINE_THRESHOLD_MS: Long = 150_000L // 2.5 minutes
    const val RECENT_THRESHOLD_MS: Long = 600_000L // 10 minutes
    const val HEARTBEAT_INTERVAL_MS: Long = 90_000L // 1.5 minutes when screen interactive
    const val HEARTBEAT_IDLE_MS: Long = 300_000L // 5 minutes when screen off

    fun defaultHouseholdIdFor(uid: String): String {
        val clean = uid.replace(Regex("[^a-zA-Z0-9_]"), "").take(28).ifBlank { "default" }
        return "hh_$clean"
    }

    fun buildPairingQrUri(code: String, secret: String): String {
        val cleanCode = code.filter { it.isDigit() }.take(6)
        val cleanSecret = secret.filter { it.isLetterOrDigit() }.take(64)
        return "focussync://pair?code=$cleanCode&secret=$cleanSecret"
    }

    fun parsePairingInput(raw: String): ParsedPairingInput? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        // QR URI format
        if (trimmed.startsWith("focussync://pair", ignoreCase = true)) {
            val query = trimmed.substringAfter('?', missingDelimiterValue = "")
            val params = query.split('&')
                .mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx <= 0) null
                    else part.substring(0, idx).lowercase() to part.substring(idx + 1)
                }
                .toMap()
            val code = params["code"]?.filter { it.isDigit() }.orEmpty()
            val secret = params["secret"]?.trim()?.takeIf { it.isNotEmpty() }
            if (code.length == 6) {
                return ParsedPairingInput(code = code, secret = secret)
            }
            return null
        }

        // Manual format: six-digit code + separator + 256-bit hexadecimal secret.
        val manual = Regex("^([0-9]{6})[:.\\-\\s]+([a-fA-F0-9]{64})$").matchEntire(trimmed)
        if (manual != null) {
            return ParsedPairingInput(
                code = manual.groupValues[1],
                secret = manual.groupValues[2].lowercase()
            )
        }

        // Legacy code-only input is parsed but rejected by redemption because it has no proof.
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length == 6) return ParsedPairingInput(code = digits, secret = null)
        return null
    }

    fun computePresence(device: DeviceRecord, nowEpochMs: Long): PresenceState {
        if (device.revoked || device.status == DeviceStatus.REVOKED.name) {
            return PresenceState.REVOKED
        }
        val lastSeenMs = device.lastSeenAt?.toDate()?.time ?: device.lastSyncEpochMs
        if (lastSeenMs <= 0L) return PresenceState.OFFLINE
        val ageMs = (nowEpochMs - lastSeenMs).coerceAtLeast(0L)
        return when {
            ageMs <= ONLINE_THRESHOLD_MS -> PresenceState.ONLINE
            ageMs <= RECENT_THRESHOLD_MS -> PresenceState.RECENT
            else -> PresenceState.OFFLINE
        }
    }

    fun formatRelativeLastSeen(lastSeenMs: Long, nowEpochMs: Long, isFa: Boolean): String {
        if (lastSeenMs <= 0L) return if (isFa) "هرگز" else "Never"
        val diffSec = ((nowEpochMs - lastSeenMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 45L -> if (isFa) "همین الان" else "Just now"
            diffSec < 3600L -> {
                val mins = (diffSec / 60L).coerceAtLeast(1L)
                if (isFa) "$mins دقیقه پیش" else "${mins}m ago"
            }
            diffSec < 86_400L -> {
                val hrs = diffSec / 3600L
                if (isFa) "$hrs ساعت پیش" else "${hrs}h ago"
            }
            else -> {
                val days = diffSec / 86_400L
                if (isFa) "$days روز پیش" else "${days}d ago"
            }
        }
    }

    fun isCommandExpired(cmd: RemoteCommand, nowEpochMs: Long): Boolean {
        return cmd.expiresAtEpochMs in 1L..nowEpochMs
    }

    fun shouldExecuteCommand(
        cmd: RemoteCommand,
        currentDeviceId: String,
        alreadyProcessedIds: Set<String>,
        nowEpochMs: Long
    ): Boolean {
        if (cmd.id.isBlank() || cmd.id in alreadyProcessedIds) return false
        if (cmd.status != CommandStatus.PENDING.name && cmd.status != CommandStatus.DELIVERED.name) return false
        if (cmd.targetDeviceId != currentDeviceId && cmd.targetDeviceId.isNotBlank()) return false
        return !isCommandExpired(cmd, nowEpochMs)
    }

    fun isManagerRole(role: String): Boolean {
        return role == DeviceRole.PRIMARY.name || role == DeviceRole.MANAGER.name
    }

    fun canControlTarget(actorRole: String, actorDeviceId: String, targetDevice: DeviceRecord): Boolean {
        if (targetDevice.revoked || targetDevice.status == DeviceStatus.REVOKED.name) return false
        return isManagerRole(actorRole) || actorDeviceId == targetDevice.id
    }

    fun canOverrideManagerLock(actorRole: String, lockSourceRole: String): Boolean {
        if (!isManagerRole(lockSourceRole)) return true
        return isManagerRole(actorRole)
    }

    fun validateTokenRedemption(
        token: PairingTokenRecord,
        providedSecret: String?,
        nowEpochMs: Long
    ): TokenValidationResult {
        if (token.householdId.isBlank() || !token.code.matches(Regex("^[0-9]{6}$"))) {
            return TokenValidationResult.INVALID_CODE
        }
        if (token.used) return TokenValidationResult.ALREADY_USED
        if (token.isExpired(nowEpochMs)) return TokenValidationResult.EXPIRED
        val expectedSecret = token.tokenSecret
        val suppliedSecret = providedSecret.orEmpty()
        if (
            !expectedSecret.matches(Regex("^[a-fA-F0-9]{64}$")) ||
            !suppliedSecret.matches(Regex("^[a-fA-F0-9]{64}$")) ||
            !java.security.MessageDigest.isEqual(
                expectedSecret.lowercase().toByteArray(Charsets.US_ASCII),
                suppliedSecret.lowercase().toByteArray(Charsets.US_ASCII)
            )
        ) {
            return TokenValidationResult.INVALID_SECRET
        }
        return TokenValidationResult.VALID
    }

    fun aggregateSharedQuota(deviceUsageMap: Map<String, Long>): Long {
        return deviceUsageMap.values.filter { it > 0L }.sum()
    }

    /**
     * Represents a contiguous active usage window `[startMs, endMs)` on a single device.
     */
    data class UsageIntervalMs(
        val startMs: Long,
        val endMs: Long
    )

    /**
     * Computes the exact union of active usage intervals across any number of devices so
     * simultaneous multi-device usage is NEVER double-deducted (1 real elapsed minute = 1 minute).
     */
    fun mergeActiveIntervalsMs(intervals: List<UsageIntervalMs>): List<UsageIntervalMs> {
        val valid = intervals
            .filter { it.endMs > it.startMs }
            .sortedBy { it.startMs }
        if (valid.isEmpty()) return emptyList()
        val merged = ArrayList<UsageIntervalMs>(valid.size)
        var currentStart = valid[0].startMs
        var currentEnd = valid[0].endMs
        for (i in 1 until valid.size) {
            val next = valid[i]
            if (next.startMs <= currentEnd) {
                if (next.endMs > currentEnd) currentEnd = next.endMs
            } else {
                merged.add(UsageIntervalMs(currentStart, currentEnd))
                currentStart = next.startMs
                currentEnd = next.endMs
            }
        }
        merged.add(UsageIntervalMs(currentStart, currentEnd))
        return merged
    }

    /**
     * Total deduplicated shared-quota consumption in whole minutes across all devices.
     */
    fun deduplicatedSharedMinutes(intervals: List<UsageIntervalMs>): Long {
        val merged = mergeActiveIntervalsMs(intervals)
        val totalMs = merged.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
        return totalMs / 60_000L
    }

    /**
     * Deterministic Hybrid-Logical-Clock conflict resolver for bidirectional cross-device sync:
     * 1) Higher logical version wins
     * 2) On equal version, newer client timestamp wins
     * 3) On equal timestamp, tombstone (isDeleted=true) wins to prevent zombie lock resurrection
     * 4) Final tie-breaker: lexicographical updatedByDeviceId
     */
    fun resolvePolicyConflict(local: AppPolicy, incoming: AppPolicy): AppPolicy {
        return when {
            incoming.version > local.version -> incoming
            incoming.version < local.version -> local
            incoming.clientUpdatedAtEpochMs > local.clientUpdatedAtEpochMs -> incoming
            incoming.clientUpdatedAtEpochMs < local.clientUpdatedAtEpochMs -> local
            incoming.isDeleted && !local.isDeleted -> incoming
            local.isDeleted && !incoming.isDeleted -> local
            incoming.updatedByDeviceId > local.updatedByDeviceId -> incoming
            else -> local
        }
    }

    /**
     * Empty targetDeviceIds means apply to ALL paired devices.
     * Non-empty targetDeviceIds restricts enforcement strictly to listed device IDs.
     */
    fun doesPolicyApplyToDevice(policy: AppPolicy, deviceId: String): Boolean {
        if (policy.isDeleted) return false
        val targets = policy.targetDeviceIds.filter { it.isNotBlank() }
        if (targets.isEmpty()) return true
        return deviceId.isNotBlank() && deviceId in targets
    }
}

object PolicyAckState {
    const val PENDING = "PENDING"
    const val SENT = "SENT"
    const val DELIVERED = "DELIVERED"
    const val ENFORCED = "ENFORCED"
    const val SKIPPED_TARGET = "SKIPPED_TARGET"
    const val FAILED = "FAILED"
}

@Keep
@IgnoreExtraProperties
data class PolicyAckRecord(
    @DocumentId val id: String = "",
    val policyId: String = "",
    val packageId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val mutationId: String = "",
    val version: Long = 1L,
    val state: String = PolicyAckState.DELIVERED,
    val reason: String = "",
    val transport: String = "CLOUD", // CLOUD | LAN | BOTH
    val accessibilityEnabled: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class TokenValidationResult {
    VALID,
    INVALID_CODE,
    INVALID_SECRET,
    ALREADY_USED,
    EXPIRED
}
