package com.example.network

import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM AES-256-GCM authenticated encryption + PBKDF2 pairing key derivation +
 * replay nonce cache + per-IP brute-force rate limiter for local Wi-Fi sync.
 *
 * Compatible with Android minSdk 24+ and local JVM unit tests (no android.util.Base64 dependency).
 */
object LanCrypto {
    const val PROTOCOL_VERSION = 2
    const val MAX_BODY_BYTES = 131_072
    const val GCM_IV_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val PAIR_SALT_BYTES = 16
    private const val PBKDF2_ITERATIONS = 24_000
    private const val KEY_BITS = 256
    private const val NONCE_BYTES = 12
    private const val NONCE_WINDOW_MS = 5 * 60_000L

    private val secureRandom = SecureRandom()

    data class EncryptedEnvelope(
        val json: String,
        val ts: Long,
        val nonce: String,
        val salt: String = ""
    )

    data class DecryptedEnvelope(
        val plaintext: String,
        val ts: Long,
        val nonce: String,
        val salt: String
    )

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also(secureRandom::nextBytes)

    fun deriveSessionKey(sharedSecretHex: String): ByteArray {
        val clean = sharedSecretHex.trim()
        require(clean.isNotEmpty()) { "shared_secret_empty" }
        val md = MessageDigest.getInstance("SHA-256")
        md.update("focus-lan-v2-session:".toByteArray(Charsets.UTF_8))
        md.update(clean.toByteArray(Charsets.UTF_8))
        return md.digest()
    }

    fun derivePairingKey(sixDigitCode: String, salt: ByteArray): ByteArray {
        val digits = sixDigitCode.filter { it.isDigit() }
        require(digits.length == 6) { "invalid_pairing_code" }
        require(salt.size >= 8) { "invalid_salt" }
        val chars = digits.toCharArray()
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    fun encrypt(
        keyBytes: ByteArray,
        aad: String,
        plaintext: String,
        ts: Long = System.currentTimeMillis(),
        saltB64: String = ""
    ): EncryptedEnvelope {
        require(keyBytes.size == 32) { "aes_key_must_be_256_bit" }
        val iv = randomBytes(GCM_IV_BYTES)
        val nonce = base64Encode(randomBytes(NONCE_BYTES))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val boundAad = "$aad|$ts|$nonce"
        cipher.updateAAD(boundAad.toByteArray(Charsets.UTF_8))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val env = JSONObject().apply {
            put("v", PROTOCOL_VERSION)
            put("iv", base64Encode(iv))
            put("ts", ts)
            put("nonce", nonce)
            put("ct", base64Encode(ct))
            if (saltB64.isNotEmpty()) put("salt", saltB64)
        }.toString()
        return EncryptedEnvelope(json = env, ts = ts, nonce = nonce, salt = saltB64)
    }

    fun decrypt(
        keyBytes: ByteArray,
        aad: String,
        envelopeJson: String,
        nowMs: Long = System.currentTimeMillis(),
        enforceFreshWindow: Boolean = true,
        maxSkewMs: Long = NONCE_WINDOW_MS
    ): DecryptedEnvelope? {
        if (keyBytes.size != 32) return null
        val obj = runCatching { JSONObject(envelopeJson) }.getOrNull() ?: return null
        if (obj.optInt("v", 0) != PROTOCOL_VERSION) return null
        val ivB64 = obj.optString("iv")
        val nonce = obj.optString("nonce")
        val ctB64 = obj.optString("ct")
        val ts = obj.optLong("ts", 0L)
        val salt = obj.optString("salt")
        if (ivB64.isEmpty() || nonce.isEmpty() || ctB64.isEmpty() || ts <= 0L) return null
        if (enforceFreshWindow && kotlin.math.abs(nowMs - ts) > maxSkewMs) return null

        return runCatching {
            val iv = base64Decode(ivB64)
            val ct = base64Decode(ctB64)
            if (iv.size != GCM_IV_BYTES || ct.size < GCM_TAG_BITS / 8) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val boundAad = "$aad|$ts|$nonce"
            cipher.updateAAD(boundAad.toByteArray(Charsets.UTF_8))
            val plainBytes = cipher.doFinal(ct)
            DecryptedEnvelope(
                plaintext = String(plainBytes, Charsets.UTF_8),
                ts = ts,
                nonce = nonce,
                salt = salt
            )
        }.getOrNull()
    }

    /**
     * Thread-safe bounded replay nonce cache.
     */
    class NonceCache(private val maxEntries: Int = 1000, private val ttlMs: Long = NONCE_WINDOW_MS) {
        private val seen = ConcurrentHashMap<String, Long>()

        fun accept(nonce: String, nowMs: Long = System.currentTimeMillis()): Boolean {
            if (nonce.isBlank()) return false
            if (seen.size > maxEntries) prune(nowMs)
            val prev = seen.putIfAbsent(nonce, nowMs)
            if (prev != null) {
                if (nowMs - prev > ttlMs) {
                    return seen.replace(nonce, prev, nowMs)
                }
                return false
            }
            return true
        }

        private fun prune(nowMs: Long) {
            val iter = seen.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (nowMs - entry.value > ttlMs) iter.remove()
            }
            if (seen.size > maxEntries) {
                val overflow = seen.size - maxEntries + (maxEntries / 8).coerceAtLeast(1)
                seen.entries
                    .sortedBy { it.value }
                    .take(overflow)
                    .forEach { seen.remove(it.key) }
            }
        }
    }

    /**
     * Per-IP brute-force rate limiter for 6-digit pairing attempts (bounded memory).
     */
    class PairRateLimiter(
        private val maxAttempts: Int = 5,
        private val windowMs: Long = 2 * 60_000L,
        private val maxTrackedIps: Int = 256
    ) {
        private data class Bucket(var failures: Int, var windowStartMs: Long)

        private val buckets = ConcurrentHashMap<String, Bucket>()

        @Synchronized
        fun isBlocked(remoteIp: String, nowMs: Long = System.currentTimeMillis()): Boolean {
            val key = remoteIp.ifBlank { "unknown" }
            val b = buckets[key] ?: return false
            if (nowMs - b.windowStartMs > windowMs) {
                buckets.remove(key)
                return false
            }
            return b.failures >= maxAttempts
        }

        @Synchronized
        fun recordFailure(remoteIp: String, nowMs: Long = System.currentTimeMillis()) {
            val key = remoteIp.ifBlank { "unknown" }
            if (buckets.size >= maxTrackedIps && !buckets.containsKey(key)) {
                val expired = buckets.entries.filter { nowMs - it.value.windowStartMs > windowMs }.map { it.key }
                expired.forEach { buckets.remove(it) }
                if (buckets.size >= maxTrackedIps) {
                    val oldestKey = buckets.entries.minByOrNull { it.value.windowStartMs }?.key
                    if (oldestKey != null) buckets.remove(oldestKey)
                }
            }
            val b = buckets[key]
            if (b == null || nowMs - b.windowStartMs > windowMs) {
                buckets[key] = Bucket(failures = 1, windowStartMs = nowMs)
            } else {
                b.failures += 1
            }
        }

        @Synchronized
        fun recordSuccess(remoteIp: String) {
            buckets.remove(remoteIp.ifBlank { "unknown" })
        }
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val B64_DECODE = IntArray(128) { -1 }.apply {
        for (i in B64_ALPHABET.indices) this[B64_ALPHABET[i].code] = i
    }

    fun base64Encode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            sb.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) B64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) B64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    fun base64Decode(input: String): ByteArray {
        val clean = input.trim()
        if (clean.isEmpty()) return ByteArray(0)
        require(clean.length % 4 == 0) { "invalid_base64_length" }
        var pad = 0
        if (clean.endsWith("==")) pad = 2 else if (clean.endsWith("=")) pad = 1
        val out = ByteArray((clean.length / 4) * 3 - pad)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            if (outIdx < out.size) out[outIdx++] = (triple ushr 16).toByte()
            if (outIdx < out.size) out[outIdx++] = (triple ushr 8).toByte()
            if (outIdx < out.size) out[outIdx++] = triple.toByte()
            i += 4
        }
        return out
    }

    private fun decodeChar(ch: Char): Int {
        val code = ch.code
        if (code !in 0..127) throw IllegalArgumentException("invalid_base64_char")
        val v = B64_DECODE[code]
        if (v < 0) throw IllegalArgumentException("invalid_base64_char")
        return v
    }
}
