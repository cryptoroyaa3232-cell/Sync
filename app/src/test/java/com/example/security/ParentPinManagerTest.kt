package com.example.security

import com.example.security.ParentPinManager
import java.security.MessageDigest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ParentPinManagerTest {

    @Test
    fun newPinHashesUsePbkdf2HmacSha256AndVerifyCorrectly() {
        val salt = ParentPinManager.generateSaltHex()
        val hash = ParentPinManager.hashPin("4826", salt)

        assertTrue(hash.startsWith("pbkdf2-sha256$600000$"))
        assertFalse(ParentPinManager.needsHashUpgrade(hash))
        assertTrue(ParentPinManager.verifyPin("4826", salt, hash))
        assertFalse(ParentPinManager.verifyPin("4827", salt, hash))
    }

    @Test
    fun legacySha256PinHashesRemainVerifiableAndAreMarkedForUpgrade() {
        val salt = ParentPinManager.generateSaltHex()
        val legacyHash = MessageDigest.getInstance("SHA-256")
            .digest("$salt:4826".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertTrue(ParentPinManager.verifyPin("4826", salt, legacyHash))
        assertFalse(ParentPinManager.verifyPin("4827", salt, legacyHash))
        assertTrue(ParentPinManager.needsHashUpgrade(legacyHash))
    }
}
