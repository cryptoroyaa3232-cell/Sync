package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalLanStore
import com.example.data.model.BackupEnvelope
import com.example.data.model.BackupSection
import com.example.network.AppHttpClient
import com.example.network.LanCrypto
import com.example.network.LanSyncEngine
import com.example.security.CryptoBackupEngine
import com.example.externaltime.ExternalTokenCipher
import com.example.security.ParentPinManager
import okhttp3.ConnectionSpec
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityHardeningUnitTest {

    @Test
    fun parentPin_usesPbkdf2VersionedHash_andRejectsWrongPin() {
        val salt = ParentPinManager.generateSaltHex()
        val hash = ParentPinManager.hashPin("4829", salt)
        assertTrue(hash.startsWith("pbkdf2\$${ParentPinManager.PBKDF2_ITERATIONS}\$"))
        assertFalse(ParentPinManager.needsRehash(hash))
        assertTrue(ParentPinManager.verifyPin("4829", salt, hash))
        assertFalse(ParentPinManager.verifyPin("4828", salt, hash))
        assertFalse(ParentPinManager.verifyPin("4829", "wrong-salt", hash))
    }

    @Test
    fun parentPin_verifiesLegacySha256_andFlagsForMigration() {
        val salt = ParentPinManager.generateSaltHex()
        val legacyHash = MessageDigest.getInstance("SHA-256")
            .digest("$salt:1357".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(ParentPinManager.needsRehash(legacyHash))
        assertTrue(ParentPinManager.verifyPin("1357", salt, legacyHash))
        assertFalse(ParentPinManager.verifyPin("9999", salt, legacyHash))
    }

    @Test
    fun cryptoBackup_v2BindsEnvelopeMetadataWithAad() {
        val payload = JSONObject().put("rules", JSONArray())
        val password = "StrongPassword!123".toCharArray()
        val enc = CryptoBackupEngine.encryptPortable(
            rawPayload = payload,
            password = password,
            includedSections = listOf(BackupSection.RULES),
            appVersion = "2.0.0",
            iterations = 20_000
        ).getOrThrow()

        val envJson = JSONObject(enc)
        assertEquals(BackupEnvelope.CURRENT_SCHEMA_VERSION, envJson.getInt("schemaVersion"))
        assertTrue(CryptoBackupEngine.decrypt(enc, password).isSuccess)

        // Tampering with includedSections metadata must fail GCM AAD verification
        val tamperedSections = JSONObject(enc).apply {
            put("includedSections", JSONArray().put(BackupSection.RULES.name).put(BackupSection.GOALS.name))
        }.toString()
        assertTrue(CryptoBackupEngine.decrypt(tamperedSections, password).isFailure)

        // Tampering with iterations metadata must also fail
        val tamperedIter = JSONObject(enc).apply {
            put("iterations", 20_001)
        }.toString()
        assertTrue(CryptoBackupEngine.decrypt(tamperedIter, password).isFailure)
    }

    @Test
    fun cryptoBackup_rejectsOutOfBoundsIterations() {
        val payload = JSONObject().put("rules", JSONArray())
        val password = "StrongPassword!123".toCharArray()
        val enc = CryptoBackupEngine.encryptPortable(
            rawPayload = payload,
            password = password,
            includedSections = listOf(BackupSection.RULES),
            appVersion = "2.0.0",
            iterations = 20_000
        ).getOrThrow()

        val tooLow = JSONObject(enc).put("iterations", 100).toString()
        val tooHigh = JSONObject(enc).put("iterations", 999_999).toString()
        assertTrue(CryptoBackupEngine.decrypt(tooLow, password).isFailure)
        assertTrue(CryptoBackupEngine.decrypt(tooHigh, password).isFailure)
    }

    @Test
    fun lanSync_isPrivateLanHost_allowsOnlyRfc1918AndLoopback() {
        assertTrue(LanSyncEngine.isPrivateLanHost("192.168.1.42"))
        assertTrue(LanSyncEngine.isPrivateLanHost("10.0.0.5"))
        assertTrue(LanSyncEngine.isPrivateLanHost("172.16.0.1"))
        assertTrue(LanSyncEngine.isPrivateLanHost("172.31.255.254"))
        assertTrue(LanSyncEngine.isPrivateLanHost("127.0.0.1"))
        assertTrue(LanSyncEngine.isPrivateLanHost("localhost"))

        assertFalse(LanSyncEngine.isPrivateLanHost("172.15.255.254"))
        assertFalse(LanSyncEngine.isPrivateLanHost("172.32.0.1"))
        assertFalse(LanSyncEngine.isPrivateLanHost("8.8.8.8"))
        assertFalse(LanSyncEngine.isPrivateLanHost("example.com"))
        assertFalse(LanSyncEngine.isPrivateLanHost("169.254.169.254"))
        assertFalse(LanSyncEngine.isPrivateLanHost("192.168.1.999"))
    }

    @Test
    fun nonceCache_evictsOldestWithoutWipingRecentNonces() {
        val cache = LanCrypto.NonceCache(maxEntries = 10, ttlMs = 60_000L)
        val base = 1_000_000L
        for (i in 0..9) {
            assertTrue(cache.accept("n$i", base + i))
        }
        // Trigger overflow prune with newer entries
        assertTrue(cache.accept("n10", base + 10))
        assertTrue(cache.accept("n11", base + 11))

        // Most recent nonces must still be rejected as replays (no full cache clear)
        assertFalse(cache.accept("n10", base + 12))
        assertFalse(cache.accept("n11", base + 12))
        assertFalse(cache.accept("n9", base + 12))
    }

    @Test
    fun lanSync_isPrivateLanHost_handlesBidiAndLinkLocalSafely() {
        assertTrue(LanSyncEngine.isPrivateLanHost("\u200F192.168.1.42 "))
        assertTrue(LanSyncEngine.isPrivateLanHost("\u202A10.0.0.5\u202C"))
        assertTrue(LanSyncEngine.isPrivateLanHost("169.254.12.34"))

        // Cloud metadata endpoint must stay blocked
        assertFalse(LanSyncEngine.isPrivateLanHost("169.254.169.254"))
        assertFalse(LanSyncEngine.isPrivateLanHost("\u200F169.254.169.254"))
        assertFalse(LanSyncEngine.isPrivateLanHost("8.8.8.8"))
        assertFalse(LanSyncEngine.isPrivateLanHost("example.com"))
    }

    @Test
    fun lanSync_parseHostPort_parsesCustomPortAndStripsBidi() {
        val (host1, port1) = LanSyncEngine.parseHostPort("\u200F192.168.43.1:51234 ", LanSyncEngine.DEFAULT_PORT)
        assertEquals("192.168.43.1", host1)
        assertEquals(51234, port1)

        val (host2, port2) = LanSyncEngine.parseHostPort("\u200E192.168.1.10\u200F", LanSyncEngine.DEFAULT_PORT)
        assertEquals("192.168.1.10", host2)
        assertEquals(LanSyncEngine.DEFAULT_PORT, port2)

        val (host3, port3) = LanSyncEngine.parseHostPort("192.168.1.10:99999", LanSyncEngine.DEFAULT_PORT)
        assertEquals("192.168.1.10", host3)
        assertEquals(LanSyncEngine.DEFAULT_PORT, port3)
    }

    @Test
    fun localSecretStore_failsClosedWhenKeystoreEncryptionFails(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val failingProvider = object : CryptoBackupEngine.KeystoreCipherProvider {
            override fun wrapOrEncrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
                throw IllegalStateException("keystore_unavailable")
            }

            override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
                throw IllegalStateException("keystore_unavailable")
            }
        }
        val store = LocalLanStore(context, ExternalTokenCipher(failingProvider))
        val failure = runCatching {
            store.setGeminiConfig("AIzaSyExampleSecretKeyForTestOnly1234567890")
        }.exceptionOrNull()

        assertNotNull("Secret persistence must fail when Keystore encryption fails.", failure)
        val snapshot = store.getSnapshot()
        assertTrue(snapshot.geminiApiKey.isBlank())
        assertTrue(snapshot.geminiApiKeys.isEmpty())
    }

    @Test
    fun appHttpClient_allowsTlsOnlyWithoutCleartext() {
        val specs = AppHttpClient.base.connectionSpecs
        assertTrue(specs.isNotEmpty())
        assertTrue(specs.any { it.isTls })
        assertFalse(specs.contains(ConnectionSpec.CLEARTEXT))
    }
}
