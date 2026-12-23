package com.example.security

import android.os.SystemClock
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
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
    private val secureRandom = SecureRandom()

    fun generateSaltHex(bytes: Int = 16): String {
        val buf = ByteArray(bytes)
        secureRandom.nextBytes(buf)
        return buf.toHex()
    }

    fun generateSharedSecretHex(bytes: Int = 32): String = generateSaltHex(bytes)

    fun generatePairingCode(): String =
        (100_000 + secureRandom.nextInt(900_000)).toString()

    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_PREFIX = "pbkdf2$"
    const val PBKDF2_ITERATIONS = 210_000
    private const val MIN_PBKDF2_ITERATIONS = 10_000
    private const val MAX_PBKDF2_ITERATIONS = 600_000
    private const val PBKDF2_KEY_BITS = 256

    fun hashPin(pin: String, saltHex: String, iterations: Int = PBKDF2_ITERATIONS): String {
        val safeIterations = iterations.coerceIn(MIN_PBKDF2_ITERATIONS, MAX_PBKDF2_ITERATIONS)
        val saltBytes = saltHex.trim().toByteArray(Charsets.UTF_8)
        val pinChars = pin.trim().toCharArray()
        val spec = javax.crypto.spec.PBEKeySpec(pinChars, saltBytes, safeIterations, PBKDF2_KEY_BITS)
        val derived = try {
            javax.crypto.SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            pinChars.fill('\u0000')
        }
        return try {
            "$PBKDF2_PREFIX$safeIterations\$${derived.toHex()}"
        } finally {
            derived.fill(0)
        }
    }

    private fun hashPinLegacySha256(pin: String, saltHex: String): String {
        val input = "$saltHex:${pin.trim()}".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(input)
        return digest.toHex()
    }

    fun needsRehash(storedHash: String): Boolean =
        storedHash.isNotBlank() && !storedHash.startsWith(PBKDF2_PREFIX)

    fun verifyPin(pin: String, saltHex: String, expectedHash: String): Boolean {
        if (pin.isBlank() || saltHex.isBlank() || expectedHash.isBlank()) return false
        return if (expectedHash.startsWith(PBKDF2_PREFIX)) {
            val parts = expectedHash.split('$')
            if (parts.size != 3) return false
            val iterations = parts[1].toIntOrNull() ?: return false
            if (iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) return false
            val actual = hashPin(pin, saltHex, iterations)
            constantTimeEquals(actual, expectedHash)
        } else {
            // Backward compatibility for legacy SHA-256 hashes (migrated on successful unlock)
            val actual = hashPinLegacySha256(pin, saltHex)
            constantTimeEquals(actual, expectedHash)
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
