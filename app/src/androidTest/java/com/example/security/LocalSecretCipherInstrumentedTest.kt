package com.example.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalSecretCipherInstrumentedTest {

    @Test
    fun encryptsWithFreshIvAndDecryptsOnlyForTheOriginalPreference() {
        val secret = "local-secret-test-value"
        val first = LocalSecretCipher.encryptIfNeeded(secret, "test_secret")
        val second = LocalSecretCipher.encryptIfNeeded(secret, "test_secret")

        assertTrue(LocalSecretCipher.isEncrypted(first))
        assertTrue(LocalSecretCipher.isEncrypted(second))
        assertNotEquals("AES-GCM must use a fresh IV for each write", first, second)
        assertEquals(secret, LocalSecretCipher.decryptIfEncrypted(first, "test_secret"))

        try {
            LocalSecretCipher.decryptIfEncrypted(first, "different_preference")
            fail("Ciphertext must not authenticate for a different preference name")
        } catch (_: Exception) {
            // Expected: GCM authentication fails when the additional data changes.
        }
    }

    @Test
    fun preservesEmptyAndLegacyValuesDuringMigration() {
        assertEquals("", LocalSecretCipher.encryptIfNeeded("", "test_secret"))
        assertEquals("legacy-value", LocalSecretCipher.decryptIfEncrypted("legacy-value", "test_secret"))
    }
}
