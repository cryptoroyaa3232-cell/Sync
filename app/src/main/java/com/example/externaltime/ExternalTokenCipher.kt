package com.example.externaltime

import com.example.network.LanCrypto
import com.example.security.CryptoBackupEngine

/**
 * Encrypts optional external HTTPS API Bearer tokens using Sync's existing hardware-backed
 * Android Keystore AES-256-GCM provider (API 24+ safe RFC 4648 Base64 encoding).
 */
class ExternalTokenCipher(
    private val provider: CryptoBackupEngine.KeystoreCipherProvider = CryptoBackupEngine.AndroidKeystoreCipherProvider
) {
    data class EncryptedToken(
        val ciphertextB64: String,
        val ivB64: String
    )

    fun encrypt(plainToken: String): Result<EncryptedToken> = runCatching {
        val cleaned = plainToken.trim()
        if (cleaned.isEmpty()) return Result.success(EncryptedToken("", ""))
        val (iv, cipher) = provider.wrapOrEncrypt(cleaned.toByteArray(Charsets.UTF_8))
        EncryptedToken(
            ciphertextB64 = LanCrypto.base64Encode(cipher),
            ivB64 = LanCrypto.base64Encode(iv)
        )
    }

    fun decrypt(ciphertextB64: String, ivB64: String): String? {
        if (ciphertextB64.isBlank() || ivB64.isBlank()) return null
        return runCatching {
            val cipher = LanCrypto.base64Decode(ciphertextB64)
            val iv = LanCrypto.base64Decode(ivB64)
            provider.decrypt(iv, cipher).toString(Charsets.UTF_8)
        }.getOrNull()
    }
}
