package com.example.security

import android.os.SystemClock
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic helper for Parent PIN verification, brute-force lockout protection
 * anchored to monotonic elapsedRealtime (immune to wall-clock rollback),
 * and HMAC-SHA256 signing for replay-proof LAN Parent-Child sync.
 */
object ParentPinManager {
    private const val MAX_FREE_ATTEMPTS = 5
    private const val BASE_LOCKOUT_MS = 60_000L // 1 minute
    private const val MAX_LOCKOUT_MS = 15L * 60_000L // 15 minutes
    private const val PIN_HASH_SCHEME = "pbkdf2-sha256"
    private const val PIN_PBKDF2_ITERATIONS = 600_000
    private const val MIN_ACCEPTED_PBKDF2_ITERATIONS = 100_000
    private const val MAX_ACCEPTED_PBKDF2_ITERATIONS = 1_000_000
    private const val PIN_HASH_BITS = 256
    private val secureRandom = SecureRandom()

    fun generateSaltHex(bytes: Int = 16): String {
        val buf = ByteArray(bytes)
        secureRandom.nextBytes(buf)
        return buf.toHex()
    }

    fun generateSharedSecretHex(bytes: Int = 32): String = generateSaltHex(bytes)

    fun generatePairingCode(): String =
        (100_000 + secureRandom.nextInt(900_000)).toString()

    /**
     * New PIN hashes use PBKDF2-HMAC-SHA256 with a per-PIN random salt.
     * The iteration count is encoded into the hash so future upgrades are possible.
     */
    fun hashPin(pin: String, saltHex: String): String {
        require(pin.isNotBlank()) { "PIN must not be blank" }
        val salt = saltHex.hexToBytes()
        require(salt.size >= 16) { "PIN salt must contain at least 128 bits" }
        val derived = derivePinHash(pin, salt, PIN_PBKDF2_ITERATIONS)
        return "\${PIN_HASH_SCHEME}\$\${PIN_PBKDF2_ITERATIONS}\$\${derived}"
    }

    /**
     * Supports legacy single-round SHA-256 hashes for migration. On a successful
     * legacy verification the caller should replace the hash with hashPin() output.
     */
    fun verifyPin(pin: String, saltHex: String, expectedHash: String): Boolean {
        if (pin.isBlank() || saltHex.isBlank() || expectedHash.isBlank()) return false

        return runCatching {
            if (expectedHash.startsWith("\${PIN_HASH_SCHEME}\$")) {
                val parts = expectedHash.split('$')
                if (parts.size != 3 || parts[0] != PIN_HASH_SCHEME) return false
                val iterations = parts[1].toIntOrNull() ?: return false
                if (iterations !in MIN_ACCEPTED_PBKDF2_ITERATIONS..MAX_ACCEPTED_PBKDF2_ITERATIONS) {
                    return false
                }
                val salt = saltHex.hexToBytes()
                if (salt.size < 16) return false
                val actual = derivePinHash(pin, salt, iterations)
                constantTimeEquals(actual, parts[2])
            } else {
                // Legacy format used SHA-256(saltHex + ":" + PIN). Keep it only
                // for verifying already-configured PINs; new hashes never use it.
                val input = "$saltHex:\${pin.trim()}".toByteArray(Charsets.UTF_8)
                val digest = MessageDigest.getInstance("SHA-256").digest(input).toHex()
                constantTimeEquals(digest, expectedHash)
            }
        }.getOrDefault(false)
    }

    fun needsHashUpgrade(encodedHash: String): Boolean {
        val parts = encodedHash.split('$')
        if (parts.size != 3 || parts[0] != PIN_HASH_SCHEME) return true
        val iterations = parts[1].toIntOrNull() ?: return true
        return iterations < PIN_PBKDF2_ITERATIONS ||
            iterations !in MIN_ACCEPTED_PBKDF2_ITERATIONS..MAX_ACCEPTED_PBKDF2_ITERATIONS
    }

    private fun derivePinHash(pin: String, salt: ByteArray, iterations: Int): String {
        val spec = PBEKeySpec(pin.trim().toCharArray(), salt, iterations, PIN_HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
                .toHex()
        } finally {
            spec.clearPassword()
        }
    }

    private fun String.hexToBytes(): ByteArray {
        require(length >= 32 && length % 2 == 0) { "Invalid hex salt" }
        return ByteArray(length / 2) { index ->
            val start = index * 2
            substring(start, start + 2).toInt(16).toByte()
        }
    }

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it.isDigit() }

    /**
     * Returns remaining lockout seconds using monotonic uptime so changing the system clock
     * cannot bypass PIN brute-force protection.
     */
    fun remainingLockoutSeconds(
        lockoutUntilElapsedMs: Long,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        if (lockoutUntilElapsedMs <= 0L) return 0L
        // If device rebooted, elapsedRealtime resets below lockoutUntilElapsedMs; enforce safe cap
        val remainingMs = lockoutUntilElapsedMs - nowElapsedMs
        if (remainingMs <= 0L) return 0L
        return (remainingMs.coerceAtMost(MAX_LOCKOUT_MS) + 999L) / 1000L
    }

    fun computeLockoutUntilElapsed(
        failedAttempts: Int,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        if (failedAttempts < MAX_FREE_ATTEMPTS) return 0L
        val exponent = (failedAttempts - MAX_FREE_ATTEMPTS).coerceIn(0, 4)
        val duration = (BASE_LOCKOUT_MS * (1L shl exponent)).coerceAtMost(MAX_LOCKOUT_MS)
        return nowElapsedMs + duration
    }

    fun hmacSha256Hex(secretHex: String, message: String): String {
        val keySpec = SecretKeySpec(secretHex.toByteArray(Charsets.UTF_8), "HmacSHA256")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(keySpec)
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun verifyHmac(secretHex: String, message: String, signatureHex: String): Boolean {
        if (secretHex.isBlank() || signatureHex.isBlank()) return false
        val expected = hmacSha256Hex(secretHex, message)
        return constantTimeEquals(expected, signatureHex)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        val ab = a.toByteArray(Charsets.UTF_8)
        val bb = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(ab, bb)
    }

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (byte in this@toHex) {
            val v = byte.toInt() and 0xFF
            append(HEX_CHARS[v ushr 4])
            append(HEX_CHARS[v and 0x0F])
        }
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
