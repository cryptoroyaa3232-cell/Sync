package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts local credentials before they are written to Preferences DataStore.
 *
 * The AES key never leaves Android Keystore. Each value receives a fresh GCM IV,
 * and the preference key name is authenticated as additional data to prevent
 * ciphertext from being swapped between preference fields.
 */
internal object LocalSecretCipher {
    private const val KEY_ALIAS = "sync_local_secrets_aes_gcm_v1"
    private const val PREFIX = "enc:v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun encrypt(value: String, purpose: String): String {
        if (value.isEmpty()) return value
        require(purpose.isNotBlank()) { "Encryption purpose must not be blank" }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))

        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected AES-GCM IV size" }

        return PREFIX + Base64.encodeToString(iv + ciphertext, Base64.NO_WRAP)
    }

    fun encryptIfNeeded(value: String, purpose: String): String =
        if (value.isEmpty() || isEncrypted(value)) value else encrypt(value, purpose)

    fun decryptIfEncrypted(value: String, purpose: String): String {
        if (!isEncrypted(value)) return value
        require(purpose.isNotBlank()) { "Decryption purpose must not be blank" }

        val packed = Base64.decode(value.removePrefix(PREFIX), Base64.NO_WRAP)
        require(packed.size >= IV_BYTES + 16) { "Encrypted local value is truncated" }

        val iv = packed.copyOfRange(0, IV_BYTES)
        val ciphertext = packed.copyOfRange(IV_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(TAG_BITS, iv)
        )
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))

        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
