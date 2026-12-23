package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.data.model.AppPolicy
import com.example.data.model.BackupEnvelope
import com.example.data.model.BackupKdfMode
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupSection
import com.example.data.model.RuleProfile
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Dual-mode AES-256-GCM encrypted backup engine (.syncbak):
 * 1) Portable password mode: PBKDF2WithHmacSHA256 + random salt + random 12-byte IV (cross-device safe).
 * 2) Local Keystore mode: hardware-backed AES-256-GCM wrapper key (device-local safe snapshot).
 * Strictly redacts auth tokens, PINs, pairing secrets, passwords, and active running sessions.
 */
object CryptoBackupEngine {

    private const val AES_GCM = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val KEYSTORE_ALIAS = "sync_backup_local_key_v1"
    const val MIN_PASSWORD_LENGTH = 8
    const val MIN_PBKDF2_ITERATIONS = 10_000
    const val MAX_PBKDF2_ITERATIONS = 600_000
    const val MAX_BACKUP_BYTES = 10 * 1024 * 1024 // 10 MB

    private fun buildEnvelopeAad(
        schemaVersion: Int,
        kdf: String,
        iterations: Int,
        includedSections: List<String>
    ): ByteArray {
        val meta = "$schemaVersion|$kdf|$iterations|${includedSections.sorted().joinToString(",")}"
        return meta.toByteArray(Charsets.UTF_8)
    }

    private val FORBIDDEN_SENSITIVE_KEY_TOKENS = listOf(
        "token", "secret", "password", "pinhash", "pin_hash", "pairingcode",
        "pairing_code", "apikey", "api_key", "auth", "credential", "activesession",
        "active_session", "running_session", "privatekey", "hmac"
    )

    data class BackupDiff(
        val addedRules: Int,
        val modifiedRules: Int,
        val disabledRules: Int,
        val addedProfiles: Int,
        val modifiedProfiles: Int,
        val restoredPreferencesCount: Int,
        val restoredGoalsCount: Int,
        val schemaVersion: Int,
        val exportedAtEpochMs: Long,
        val sections: List<BackupSection>,
        val mode: BackupRestoreMode
    )

    data class DecryptedBackup(
        val envelope: BackupEnvelope,
        val payload: JSONObject
    )

    interface KeystoreCipherProvider {
        fun wrapOrEncrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> // (iv, ciphertext)
        fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray
    }

    object AndroidKeystoreCipherProvider : KeystoreCipherProvider {
        private fun getOrCreateKey(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            return gen.generateKey()
        }

        override fun wrapOrEncrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            return cipher.iv to cipher.doFinal(plaintext)
        }

        override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            return cipher.doFinal(ciphertext)
        }
    }

    fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase()
        return FORBIDDEN_SENSITIVE_KEY_TOKENS.any { lower.contains(it) }
    }

    /**
     * Recursively removes any sensitive or active-session keys so backups can never leak
     * secrets or rewind active live sessions.
     */
    fun redactSensitiveFields(json: JSONObject): JSONObject {
        val clean = JSONObject()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (isSensitiveKey(k)) continue
            val value = json.opt(k)
            when (value) {
                is JSONObject -> clean.put(k, redactSensitiveFields(value))
                is JSONArray -> clean.put(k, redactArray(value))
                else -> clean.put(k, value)
            }
        }
        return clean
    }

    private fun redactArray(arr: JSONArray): JSONArray {
        val clean = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is JSONObject -> clean.put(redactSensitiveFields(item))
                is JSONArray -> clean.put(redactArray(item))
                else -> clean.put(item)
            }
        }
        return clean
    }

    fun validatePasswordStrength(password: CharArray): Result<Unit> {
        return if (password.size < MIN_PASSWORD_LENGTH) {
            Result.failure(IllegalArgumentException("Password must be at least $MIN_PASSWORD_LENGTH characters"))
        } else {
            Result.success(Unit)
        }
    }

    fun deriveAesKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        require(iterations in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) { "Unsupported KDF iteration count" }
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val keyBytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            SecretKeySpec(keyBytes, "AES")
        } finally {
            keyBytes.fill(0)
        }
    }

    fun encryptPortable(
        rawPayload: JSONObject,
        password: CharArray,
        includedSections: List<BackupSection>,
        appVersion: String,
        sourceHouseholdHint: String = "",
        nowEpochMs: Long = System.currentTimeMillis(),
        iterations: Int = BackupEnvelope.DEFAULT_PBKDF2_ITERATIONS
    ): Result<String> {
        validatePasswordStrength(password).getOrElse { return Result.failure(it) }
        return runCatching {
            val safeIterations = iterations.coerceIn(MIN_PBKDF2_ITERATIONS, MAX_PBKDF2_ITERATIONS)
            val sanitized = redactSensitiveFields(rawPayload)
            val plaintext = sanitized.toString().toByteArray(Charsets.UTF_8)
            require(plaintext.size <= MAX_BACKUP_BYTES) { "Backup payload exceeds maximum allowed size" }

            val rng = SecureRandom()
            val salt = ByteArray(SALT_BYTES).also(rng::nextBytes)
            val iv = ByteArray(GCM_IV_BYTES).also(rng::nextBytes)
            val pwCopy = password.copyOf()
            val key = try {
                deriveAesKey(pwCopy, salt, safeIterations)
            } finally {
                pwCopy.fill('\u0000')
            }

            val sectionNames = includedSections.map { it.name }
            val schema = BackupEnvelope.CURRENT_SCHEMA_VERSION
            val kdfName = BackupKdfMode.PBKDF2_HMAC_SHA256.name

            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildEnvelopeAad(schema, kdfName, safeIterations, sectionNames))
            val ciphertext = cipher.doFinal(plaintext)

            val enc = Base64.getEncoder()
            val envelope = BackupEnvelope(
                schemaVersion = schema,
                cryptoAlgorithm = "AES-256-GCM",
                kdf = kdfName,
                iterations = safeIterations,
                saltB64 = enc.encodeToString(salt),
                ivB64 = enc.encodeToString(iv),
                ciphertextB64 = enc.encodeToString(ciphertext),
                exportedAtEpochMs = nowEpochMs,
                appVersion = appVersion,
                includedSections = sectionNames,
                sourceHouseholdHint = sourceHouseholdHint.take(40)
            )
            serializeEnvelope(envelope)
        }
    }

    fun encryptLocalKeystore(
        rawPayload: JSONObject,
        includedSections: List<BackupSection>,
        appVersion: String,
        sourceHouseholdHint: String = "",
        nowEpochMs: Long = System.currentTimeMillis(),
        provider: KeystoreCipherProvider = AndroidKeystoreCipherProvider
    ): Result<String> = runCatching {
        val sanitized = redactSensitiveFields(rawPayload)
        val plaintext = sanitized.toString().toByteArray(Charsets.UTF_8)
        val (iv, ciphertext) = provider.wrapOrEncrypt(plaintext)
        val enc = Base64.getEncoder()
        val envelope = BackupEnvelope(
            schemaVersion = BackupEnvelope.CURRENT_SCHEMA_VERSION,
            cryptoAlgorithm = "AES-256-GCM",
            kdf = BackupKdfMode.ANDROID_KEYSTORE.name,
            iterations = 0,
            saltB64 = "",
            ivB64 = enc.encodeToString(iv),
            ciphertextB64 = enc.encodeToString(ciphertext),
            exportedAtEpochMs = nowEpochMs,
            appVersion = appVersion,
            includedSections = includedSections.map { it.name },
            sourceHouseholdHint = sourceHouseholdHint.take(40)
        )
        serializeEnvelope(envelope)
    }

    fun parseEnvelope(rawText: String): Result<BackupEnvelope> = runCatching {
        require(rawText.isNotBlank()) { "Backup file is empty" }
        val o = JSONObject(rawText)
        val schema = o.optInt("schemaVersion", -1)
        require(schema in 1..BackupEnvelope.CURRENT_SCHEMA_VERSION) {
            "Unsupported backup schema version: $schema"
        }
        val sectionsArr = o.optJSONArray("includedSections") ?: JSONArray()
        val sections = buildList(sectionsArr.length()) {
            for (i in 0 until sectionsArr.length()) {
                val s = sectionsArr.optString(i, "")
                if (s.isNotBlank()) add(s)
            }
        }
        val env = BackupEnvelope(
            schemaVersion = schema,
            cryptoAlgorithm = o.optString("cryptoAlgorithm", ""),
            kdf = o.optString("kdf", ""),
            iterations = o.optInt("iterations", 0),
            saltB64 = o.optString("saltB64", ""),
            ivB64 = o.optString("ivB64", ""),
            ciphertextB64 = o.optString("ciphertextB64", ""),
            wrappedKeyB64 = o.optString("wrappedKeyB64", ""),
            exportedAtEpochMs = o.optLong("exportedAtEpochMs", 0L),
            appVersion = o.optString("appVersion", ""),
            includedSections = sections,
            sourceHouseholdHint = o.optString("sourceHouseholdHint", "")
        )
        require(env.cryptoAlgorithm == "AES-256-GCM") { "Unsupported encryption algorithm" }
        require(env.ivB64.isNotBlank() && env.ciphertextB64.isNotBlank()) { "Missing encrypted payload" }
        env
    }

    fun decrypt(
        rawText: String,
        password: CharArray? = null,
        provider: KeystoreCipherProvider = AndroidKeystoreCipherProvider
    ): Result<DecryptedBackup> = runCatching {
        require(rawText.length <= (MAX_BACKUP_BYTES * 4L) / 3L + 8192L) { "Backup file too large" }
        val env = parseEnvelope(rawText).getOrThrow()
        val dec = Base64.getDecoder()
        val iv = dec.decode(env.ivB64)
        require(iv.size == GCM_IV_BYTES) { "Invalid IV length" }
        val ciphertext = dec.decode(env.ciphertextB64)
        require(ciphertext.size >= GCM_TAG_BITS / 8 && ciphertext.size <= MAX_BACKUP_BYTES) { "Invalid ciphertext size" }
        val plaintextBytes = when (env.kdf) {
            BackupKdfMode.PBKDF2_HMAC_SHA256.name -> {
                require(password != null && password.isNotEmpty()) { "Password required to decrypt portable backup" }
                require(env.saltB64.isNotBlank() && env.iterations in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
                    "Invalid KDF parameters"
                }
                val salt = dec.decode(env.saltB64)
                require(salt.size >= SALT_BYTES) { "Invalid salt length" }
                val pwCopy = password.copyOf()
                val key = try {
                    deriveAesKey(pwCopy, salt, env.iterations)
                } finally {
                    pwCopy.fill('\u0000')
                }
                val cipher = Cipher.getInstance(AES_GCM)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                if (env.schemaVersion >= 2) {
                    cipher.updateAAD(buildEnvelopeAad(env.schemaVersion, env.kdf, env.iterations, env.includedSections))
                }
                cipher.doFinal(ciphertext)
            }
            BackupKdfMode.ANDROID_KEYSTORE.name -> {
                provider.decrypt(iv, ciphertext)
            }
            else -> throw IllegalArgumentException("Unsupported KDF mode: ${env.kdf}")
        }
        val payload = JSONObject(String(plaintextBytes, Charsets.UTF_8))
        DecryptedBackup(envelope = env, payload = redactSensitiveFields(payload))
    }

    fun serializeEnvelope(env: BackupEnvelope): String {
        val sections = JSONArray()
        env.includedSections.forEach { sections.put(it) }
        return JSONObject()
            .put("schemaVersion", env.schemaVersion)
            .put("cryptoAlgorithm", env.cryptoAlgorithm)
            .put("kdf", env.kdf)
            .put("iterations", env.iterations)
            .put("saltB64", env.saltB64)
            .put("ivB64", env.ivB64)
            .put("ciphertextB64", env.ciphertextB64)
            .put("wrappedKeyB64", env.wrappedKeyB64)
            .put("exportedAtEpochMs", env.exportedAtEpochMs)
            .put("appVersion", env.appVersion)
            .put("includedSections", sections)
            .put("sourceHouseholdHint", env.sourceHouseholdHint)
            .toString()
    }

    fun computeDiff(
        decrypted: DecryptedBackup,
        currentPolicies: List<AppPolicy>,
        currentProfiles: List<RuleProfile>,
        mode: BackupRestoreMode
    ): BackupDiff {
        val activeRules = currentPolicies.filter { !it.isDeleted }.associateBy { it.packageId }
        val rulesArr = decrypted.payload.optJSONArray("rules") ?: JSONArray()
        val incomingPkgs = mutableSetOf<String>()
        var addedRules = 0
        var modRules = 0
        for (i in 0 until rulesArr.length()) {
            val r = rulesArr.optJSONObject(i) ?: continue
            val pkg = r.optString("packageId", "")
            if (pkg.isBlank()) continue
            incomingPkgs += pkg
            val existing = activeRules[pkg]
            if (existing == null) {
                addedRules++
            } else if (
                existing.dailyLimitMinutes != r.optLong("dailyLimitMinutes", existing.dailyLimitMinutes) ||
                existing.listType != r.optString("listType", existing.listType) ||
                existing.enabled != r.optBoolean("enabled", existing.enabled)
            ) {
                modRules++
            }
        }
        val disabledRules = if (mode == BackupRestoreMode.REPLACE) {
            activeRules.values.count { it.packageId !in incomingPkgs && it.enabled }
        } else 0

        val curProfById = currentProfiles.associateBy { it.id }
        val profArr = decrypted.payload.optJSONArray("profiles") ?: JSONArray()
        var addedProf = 0
        var modProf = 0
        for (i in 0 until profArr.length()) {
            val p = profArr.optJSONObject(i) ?: continue
            val id = p.optString("id", "")
            if (id.isBlank()) continue
            val existing = curProfById[id]
            if (existing == null) addedProf++
            else if (existing.name != p.optString("name", existing.name) || existing.policiesJson != p.optString("policiesJson", existing.policiesJson)) modProf++
        }

        val prefsObj = decrypted.payload.optJSONObject("preferences")
        val goalsArr = decrypted.payload.optJSONArray("goals") ?: JSONArray()
        val sections = decrypted.envelope.includedSections.mapNotNull { name ->
            runCatching { BackupSection.valueOf(name) }.getOrNull()
        }

        return BackupDiff(
            addedRules = addedRules,
            modifiedRules = modRules,
            disabledRules = disabledRules,
            addedProfiles = addedProf,
            modifiedProfiles = modProf,
            restoredPreferencesCount = prefsObj?.length() ?: 0,
            restoredGoalsCount = goalsArr.length(),
            schemaVersion = decrypted.envelope.schemaVersion,
            exportedAtEpochMs = decrypted.envelope.exportedAtEpochMs,
            sections = sections,
            mode = mode
        )
    }

    fun estimateSizeBytes(payload: JSONObject): Long {
        val raw = redactSensitiveFields(payload).toString().toByteArray(Charsets.UTF_8).size.toLong()
        // Base64 overhead (~33%) + envelope JSON header (~400B)
        return ((raw * 4L) / 3L) + 450L
    }
}
