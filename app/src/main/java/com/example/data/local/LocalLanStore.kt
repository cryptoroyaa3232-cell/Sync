package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DeviceMode
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.TamperEvent
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.example.externaltime.ExternalTokenCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private val Context.lanAndAiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focus_lan_ai_prefs"
)

data class GeminiKeyEntry(
    val id: String = java.util.UUID.randomUUID().toString().take(8),
    val label: String = "",
    val apiKey: String = "",
    val status: String = "READY", // READY | EXHAUSTED | INVALID
    val cooldownUntilMs: Long = 0L,
    val lastError: String = ""
) {
    val maskedKey: String
        get() = when {
            apiKey.length <= 10 -> "••••"
            else -> "${apiKey.take(6)}••••${apiKey.takeLast(4)}"
        }

    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == "EXHAUSTED" && cooldownUntilMs > nowMs
}

data class LocalFamilyConfig(
    val deviceMode: DeviceMode = DeviceMode.PERSONAL,
    val setupCompleted: Boolean = false,
    val familyName: String = "",
    val thisDeviceName: String = "",
    val parentPinHash: String = "",
    val parentPinSalt: String = "",
    val pinFailedAttempts: Int = 0,
    val pinLockoutUntilElapsedMs: Long = 0L,
    val lanSharedSecret: String = "",
    val lanParentHost: String = "",
    val lanParentPort: Int = 47831,
    val activePairCode: String = "",
    val activePairCodeExpiresMs: Long = 0L,
    val commandSeqCounter: Long = 0L,
    val lastExecutedSeq: Long = 0L,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val geminiApiKeys: List<GeminiKeyEntry> = emptyList(),
    val activeGeminiKeyIndex: Int = 0,
    val managedDevices: List<DeviceRecord> = emptyList(),
    val localTamperEvents: List<TamperEvent> = emptyList(),
    val childPendingRemoteLock: Boolean = false,
    val lastLanSyncEpochMs: Long = 0L,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = true,
    val strictDelayEnabled: Boolean = true,
    val pendingStrictUnlocks: Map<String, Long> = emptyMap(),
    val enforceSharedLocksOnSelf: Boolean = true
) {
    val hasParentPin: Boolean
        get() = parentPinHash.isNotBlank() && parentPinSalt.isNotBlank()

    /**
     * Effective app-wide PIN gate:
     * - Mandatory in CHILD mode once a PIN is set (cannot be turned off locally).
     * - Optional toggle in PERSONAL and PARENT modes.
     */
    val isAppLockEffective: Boolean
        get() = hasParentPin && (deviceMode == DeviceMode.CHILD || appLockEnabled)

    val hasGeminiKey: Boolean
        get() = allGeminiKeys().isNotEmpty()

    fun allGeminiKeys(): List<String> {
        val fromPool = geminiApiKeys
            .map { it.apiKey.trim() }
            .filter { it.isNotBlank() && !it.startsWith("MY_GEMINI_API_KEY") }
            .distinct()
        if (fromPool.isNotEmpty()) return fromPool
        val single = geminiApiKey.trim()
        return if (single.isNotBlank() && !single.startsWith("MY_GEMINI_API_KEY")) listOf(single) else emptyList()
    }

    /**
     * Returns keys ordered for seamless automatic failover:
     * active healthy key first, then remaining healthy keys in round-robin order,
     * and finally cooling-down keys as a last resort.
     */
    fun orderedFailoverEntries(nowMs: Long = System.currentTimeMillis()): List<GeminiKeyEntry> {
        val entries = geminiApiKeys.filter { it.apiKey.isNotBlank() && !it.apiKey.startsWith("MY_GEMINI_API_KEY") }
        if (entries.isEmpty()) {
            val single = geminiApiKey.trim()
            return if (single.isNotBlank() && !single.startsWith("MY_GEMINI_API_KEY")) {
                listOf(GeminiKeyEntry(id = "primary", label = "Key 1", apiKey = single))
            } else emptyList()
        }
        val start = activeGeminiKeyIndex.coerceIn(0, entries.lastIndex)
        val rotated = entries.drop(start) + entries.take(start)
        val healthy = rotated.filter { !it.isCoolingDown(nowMs) && it.status != "INVALID" }
        val cooling = rotated.filter { it.isCoolingDown(nowMs) }
        return (healthy + cooling).ifEmpty { rotated }
    }

    val isPairedChild: Boolean
        get() = deviceMode == DeviceMode.CHILD && lanSharedSecret.isNotBlank() && lanParentHost.isNotBlank()

    val isPairedLanPeer: Boolean
        get() = (deviceMode == DeviceMode.CHILD || deviceMode == DeviceMode.PERSONAL) &&
            lanSharedSecret.isNotBlank() && lanParentHost.isNotBlank()
}

/**
 * Local-only DataStore persisting Parent/Child mode, salted Parent PIN hash,
 * LAN pairing secrets, replay-proof command sequence counters, paired child devices,
 * anti-tamper logs, and user-provided Gemini API key — ZERO Firebase dependency.
 */
class LocalLanStore(
    private val context: Context,
    private val secretCipher: ExternalTokenCipher = ExternalTokenCipher()
) {
    private val secretMigrationMutex = Mutex()
    private var secretMigrationCompleted = false
    private object Keys {
        val DEVICE_MODE = stringPreferencesKey("device_mode")
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val FAMILY_NAME = stringPreferencesKey("family_name")
        val THIS_DEVICE_NAME = stringPreferencesKey("this_device_name")
        val PARENT_PIN_HASH = stringPreferencesKey("parent_pin_hash")
        val PARENT_PIN_SALT = stringPreferencesKey("parent_pin_salt")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until_elapsed")
        val LAN_SHARED_SECRET = stringPreferencesKey("lan_shared_secret")
        val LAN_PARENT_HOST = stringPreferencesKey("lan_parent_host")
        val LAN_PARENT_PORT = intPreferencesKey("lan_parent_port")
        val ACTIVE_PAIR_CODE = stringPreferencesKey("active_pair_code")
        val ACTIVE_PAIR_EXPIRES = longPreferencesKey("active_pair_expires")
        val COMMAND_SEQ_COUNTER = longPreferencesKey("command_seq_counter")
        val LAST_EXECUTED_SEQ = longPreferencesKey("last_executed_seq")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GEMINI_KEYS_JSON = stringPreferencesKey("gemini_keys_json")
        val GEMINI_ACTIVE_KEY_INDEX = intPreferencesKey("gemini_active_key_index")
        val MANAGED_DEVICES_JSON = stringPreferencesKey("managed_devices_json")
        val TAMPER_EVENTS_JSON = stringPreferencesKey("tamper_events_json")
        val CHILD_PENDING_LOCK = booleanPreferencesKey("child_pending_lock")
        val LAST_LAN_SYNC_MS = longPreferencesKey("last_lan_sync_ms")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val STRICT_DELAY_ENABLED = booleanPreferencesKey("strict_delay_enabled")
        val PENDING_STRICT_UNLOCKS_JSON = stringPreferencesKey("pending_strict_unlocks_json")
        val ENFORCE_SHARED_LOCKS_ON_SELF = booleanPreferencesKey("enforce_shared_locks_on_self")
    }


    @Volatile
    var hasSecretDecryptFailure: Boolean = false
        private set

    private fun encryptSecret(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith(ENC_PREFIX)) return clean
        val encrypted = secretCipher.encrypt(clean).getOrElse { error ->
            throw IllegalStateException("Local Keystore encryption failed; secret was not persisted.", error)
        }
        check(encrypted.ciphertextB64.isNotBlank() && encrypted.ivB64.isNotBlank()) {
            "Local Keystore returned an empty encrypted secret."
        }
        return "$ENC_PREFIX${encrypted.ivB64}:${encrypted.ciphertextB64}"
    }

    private fun decryptSecret(stored: String?): String {
        if (stored.isNullOrBlank()) return ""
        if (!stored.startsWith(ENC_PREFIX)) {
            // Never consume a legacy plaintext secret. Migration encrypts it first.
            hasSecretDecryptFailure = true
            return ""
        }
        val body = stored.removePrefix(ENC_PREFIX)
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) return ""
        val iv = body.substring(0, sep)
        val ct = body.substring(sep + 1)
        val decoded = secretCipher.decrypt(ct, iv)
        if (decoded == null) {
            hasSecretDecryptFailure = true
            android.util.Log.w("LocalLanStore", "Stored secret could not be decrypted by Keystore; re-entry may be required.")
            return ""
        }
        return decoded
    }

    /**
     * Migrates previously stored plaintext secrets before exposing configuration.
     * DataStore edits are atomic, and failed Keystore operations never fall back to plaintext.
     */
    private suspend fun migrateLegacySecrets() {
        secretMigrationMutex.withLock {
            if (secretMigrationCompleted) return@withLock
            context.lanAndAiDataStore.edit { prefs ->
                listOf(Keys.GEMINI_API_KEY, Keys.LAN_SHARED_SECRET, Keys.ACTIVE_PAIR_CODE).forEach { key ->
                    val stored = prefs[key].orEmpty()
                    if (stored.isNotBlank() && !stored.startsWith(ENC_PREFIX)) {
                        prefs[key] = encryptSecret(stored)
                    }
                }

                val rawPool = prefs[Keys.GEMINI_KEYS_JSON].orEmpty()
                if (rawPool.isNotBlank()) {
                    val source = JSONArray(rawPool)
                    val migrated = JSONArray()
                    for (index in 0 until source.length()) {
                        val entry = source.optJSONObject(index) ?: continue
                        val storedKey = entry.optString("apiKey")
                        if (storedKey.isNotBlank() && !storedKey.startsWith(ENC_PREFIX)) {
                            entry.put("apiKey", encryptSecret(storedKey))
                        }
                        migrated.put(entry)
                    }
                    prefs[Keys.GEMINI_KEYS_JSON] = migrated.toString()
                }
            }
            secretMigrationCompleted = true
        }
    }

    val configFlow: Flow<LocalFamilyConfig> = flow {
        runCatching { migrateLegacySecrets() }
            .onFailure { error ->
                hasSecretDecryptFailure = true
                android.util.Log.e(
                    "LocalLanStore",
                    "Local secrets could not be migrated to Keystore encryption; plaintext values will not be used.",
                    error
                )
            }
        emitAll(context.lanAndAiDataStore.data.map { p ->
        val legacySingleKey = decryptSecret(p[Keys.GEMINI_API_KEY])
        val decodedPool = decodeGeminiKeys(p[Keys.GEMINI_KEYS_JSON].orEmpty())
        val effectivePool = when {
            decodedPool.isNotEmpty() -> decodedPool
            legacySingleKey.isNotBlank() -> listOf(
                GeminiKeyEntry(id = "k_primary", label = "Key 1", apiKey = legacySingleKey)
            )
            else -> emptyList()
        }
        val activeIdx = (p[Keys.GEMINI_ACTIVE_KEY_INDEX] ?: 0)
            .coerceIn(0, (effectivePool.size - 1).coerceAtLeast(0))
        val activeKeyStr = effectivePool.getOrNull(activeIdx)?.apiKey ?: legacySingleKey
        LocalFamilyConfig(
            deviceMode = DeviceMode.fromRaw(p[Keys.DEVICE_MODE]),
            setupCompleted = p[Keys.SETUP_COMPLETED] ?: false,
            familyName = p[Keys.FAMILY_NAME].orEmpty(),
            thisDeviceName = p[Keys.THIS_DEVICE_NAME].orEmpty(),
            parentPinHash = p[Keys.PARENT_PIN_HASH].orEmpty(),
            parentPinSalt = p[Keys.PARENT_PIN_SALT].orEmpty(),
            pinFailedAttempts = p[Keys.PIN_FAILED_ATTEMPTS] ?: 0,
            pinLockoutUntilElapsedMs = p[Keys.PIN_LOCKOUT_UNTIL] ?: 0L,
            lanSharedSecret = decryptSecret(p[Keys.LAN_SHARED_SECRET]),
            lanParentHost = p[Keys.LAN_PARENT_HOST].orEmpty(),
            lanParentPort = p[Keys.LAN_PARENT_PORT] ?: 47831,
            activePairCode = decryptSecret(p[Keys.ACTIVE_PAIR_CODE]),
            activePairCodeExpiresMs = p[Keys.ACTIVE_PAIR_EXPIRES] ?: 0L,
            commandSeqCounter = p[Keys.COMMAND_SEQ_COUNTER] ?: 0L,
            lastExecutedSeq = p[Keys.LAST_EXECUTED_SEQ] ?: 0L,
            geminiApiKey = activeKeyStr,
            geminiModel = p[Keys.GEMINI_MODEL]?.ifBlank { "gemini-2.5-flash" } ?: "gemini-2.5-flash",
            geminiApiKeys = effectivePool,
            activeGeminiKeyIndex = activeIdx,
            managedDevices = decodeDevices(p[Keys.MANAGED_DEVICES_JSON].orEmpty()),
            localTamperEvents = decodeTamperEvents(p[Keys.TAMPER_EVENTS_JSON].orEmpty()),
            childPendingRemoteLock = p[Keys.CHILD_PENDING_LOCK] ?: false,
            lastLanSyncEpochMs = p[Keys.LAST_LAN_SYNC_MS] ?: 0L,
            appLockEnabled = p[Keys.APP_LOCK_ENABLED] ?: false,
            biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: true,
            strictDelayEnabled = p[Keys.STRICT_DELAY_ENABLED] ?: true,
            pendingStrictUnlocks = decodeLongMap(p[Keys.PENDING_STRICT_UNLOCKS_JSON].orEmpty()),
            enforceSharedLocksOnSelf = p[Keys.ENFORCE_SHARED_LOCKS_ON_SELF] ?: true
        )
    })
    }

    suspend fun getSnapshot(): LocalFamilyConfig = configFlow.first()

    suspend fun completeOnboarding(
        mode: DeviceMode,
        familyName: String,
        deviceName: String,
        pinHash: String = "",
        pinSalt: String = ""
    ) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.DEVICE_MODE] = mode.name
            p[Keys.SETUP_COMPLETED] = true
            p[Keys.FAMILY_NAME] = familyName.trim().take(60)
            p[Keys.THIS_DEVICE_NAME] = deviceName.trim().take(60)
            if (pinHash.isNotBlank() && pinSalt.isNotBlank()) {
                p[Keys.PARENT_PIN_HASH] = pinHash
                p[Keys.PARENT_PIN_SALT] = pinSalt
                p[Keys.PIN_FAILED_ATTEMPTS] = 0
                p[Keys.PIN_LOCKOUT_UNTIL] = 0L
            }
        }
    }

    suspend fun setDeviceMode(mode: DeviceMode) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.DEVICE_MODE] = mode.name
            p[Keys.SETUP_COMPLETED] = true
        }
    }

    suspend fun setParentPin(pinHash: String, pinSalt: String) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.PARENT_PIN_HASH] = pinHash
            p[Keys.PARENT_PIN_SALT] = pinSalt
            p[Keys.PIN_FAILED_ATTEMPTS] = 0
            p[Keys.PIN_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun recordPinAttemptResult(failedAttempts: Int, lockoutUntilElapsedMs: Long) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.PIN_FAILED_ATTEMPTS] = failedAttempts
            p[Keys.PIN_LOCKOUT_UNTIL] = lockoutUntilElapsedMs
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.APP_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setStrictDelayEnabled(enabled: Boolean) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.STRICT_DELAY_ENABLED] = enabled
        }
    }

    suspend fun setEnforceSharedLocksOnSelf(enabled: Boolean) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.ENFORCE_SHARED_LOCKS_ON_SELF] = enabled
        }
    }

    suspend fun setPendingStrictUnlock(key: String, unlockAtElapsedMs: Long) {
        context.lanAndAiDataStore.edit { p ->
            val map = decodeLongMap(p[Keys.PENDING_STRICT_UNLOCKS_JSON].orEmpty()).toMutableMap()
            map[key] = unlockAtElapsedMs
            p[Keys.PENDING_STRICT_UNLOCKS_JSON] = encodeLongMap(map)
        }
    }

    suspend fun clearPendingStrictUnlock(key: String) {
        context.lanAndAiDataStore.edit { p ->
            val map = decodeLongMap(p[Keys.PENDING_STRICT_UNLOCKS_JSON].orEmpty()).toMutableMap()
            map.remove(key)
            p[Keys.PENDING_STRICT_UNLOCKS_JSON] = encodeLongMap(map)
        }
    }

    suspend fun savePairingOffer(code: String, secretHex: String, expiresAtMs: Long) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.ACTIVE_PAIR_CODE] = encryptSecret(code)
            p[Keys.LAN_SHARED_SECRET] = encryptSecret(secretHex)
            p[Keys.ACTIVE_PAIR_EXPIRES] = expiresAtMs
        }
    }

    suspend fun clearPairingOffer() {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.ACTIVE_PAIR_CODE] = ""
            p[Keys.ACTIVE_PAIR_EXPIRES] = 0L
        }
    }

    suspend fun saveChildPairing(
        parentHost: String,
        parentPort: Int,
        sharedSecret: String,
        familyName: String,
        deviceName: String,
        targetMode: DeviceMode = DeviceMode.CHILD
    ) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.DEVICE_MODE] = targetMode.name
            p[Keys.SETUP_COMPLETED] = true
            p[Keys.LAN_PARENT_HOST] = parentHost.trim()
            p[Keys.LAN_PARENT_PORT] = parentPort.coerceIn(1024, 65535)
            p[Keys.LAN_SHARED_SECRET] = encryptSecret(sharedSecret)
            p[Keys.FAMILY_NAME] = familyName.trim().take(60)
            p[Keys.THIS_DEVICE_NAME] = deviceName.trim().take(60)
            p[Keys.LAST_EXECUTED_SEQ] = 0L
        }
    }

    suspend fun unpairChild() {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.LAN_PARENT_HOST] = ""
            p[Keys.LAN_SHARED_SECRET] = ""
            p[Keys.LAST_EXECUTED_SEQ] = 0L
        }
    }

    suspend fun nextCommandSeq(): Long {
        var next = 1L
        context.lanAndAiDataStore.edit { p ->
            next = (p[Keys.COMMAND_SEQ_COUNTER] ?: 0L) + 1L
            p[Keys.COMMAND_SEQ_COUNTER] = next
        }
        return next
    }

    suspend fun updateLastExecutedSeq(seq: Long) {
        context.lanAndAiDataStore.edit { p ->
            if (seq > (p[Keys.LAST_EXECUTED_SEQ] ?: 0L)) {
                p[Keys.LAST_EXECUTED_SEQ] = seq
            }
        }
    }

    suspend fun setGeminiConfig(apiKey: String, model: String = "gemini-2.5-flash") {
        val cleanKey = com.example.ai.GeminiAgentController.sanitizeApiKey(apiKey)
        val cleanModel = com.example.ai.GeminiAgentController.normalizeModel(model)
        context.lanAndAiDataStore.edit { p ->
            p[Keys.GEMINI_MODEL] = cleanModel
            if (cleanKey.isNotBlank()) {
                val pool = decodeGeminiKeys(p[Keys.GEMINI_KEYS_JSON].orEmpty()).toMutableList()
                val existingIdx = pool.indexOfFirst { it.apiKey == cleanKey }
                if (existingIdx >= 0) {
                    pool[existingIdx] = pool[existingIdx].copy(status = "READY", cooldownUntilMs = 0L, lastError = "")
                    p[Keys.GEMINI_ACTIVE_KEY_INDEX] = existingIdx
                } else {
                    pool.add(GeminiKeyEntry(label = "Key ${pool.size + 1}", apiKey = cleanKey))
                    p[Keys.GEMINI_ACTIVE_KEY_INDEX] = pool.lastIndex
                }
                p[Keys.GEMINI_KEYS_JSON] = encodeGeminiKeys(pool)
                p[Keys.GEMINI_API_KEY] = encryptSecret(cleanKey)
            }
        }
    }

    suspend fun addGeminiKey(apiKey: String, label: String = "") {
        val cleanKey = com.example.ai.GeminiAgentController.sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) return
        context.lanAndAiDataStore.edit { p ->
            val legacy = decryptSecret(p[Keys.GEMINI_API_KEY])
            val pool = decodeGeminiKeys(p[Keys.GEMINI_KEYS_JSON].orEmpty()).toMutableList()
            if (pool.isEmpty() && legacy.isNotBlank()) {
                pool.add(GeminiKeyEntry(id = "k_primary", label = "Key 1", apiKey = legacy))
            }
            val existingIdx = pool.indexOfFirst { it.apiKey == cleanKey }
            if (existingIdx >= 0) {
                pool[existingIdx] = pool[existingIdx].copy(
                    label = label.trim().ifBlank { pool[existingIdx].label },
                    status = "READY",
                    cooldownUntilMs = 0L,
                    lastError = ""
                )
            } else {
                pool.add(
                    GeminiKeyEntry(
                        label = label.trim().ifBlank { "Key ${pool.size + 1}" },
                        apiKey = cleanKey
                    )
                )
            }
            p[Keys.GEMINI_KEYS_JSON] = encodeGeminiKeys(pool)
            val activeIdx = (p[Keys.GEMINI_ACTIVE_KEY_INDEX] ?: 0).coerceIn(0, pool.lastIndex)
            p[Keys.GEMINI_ACTIVE_KEY_INDEX] = activeIdx
            p[Keys.GEMINI_API_KEY] = encryptSecret(pool[activeIdx].apiKey)
        }
    }

    suspend fun removeGeminiKey(keyId: String) {
        context.lanAndAiDataStore.edit { p ->
            val legacy = decryptSecret(p[Keys.GEMINI_API_KEY])
            val currentPool = decodeGeminiKeys(p[Keys.GEMINI_KEYS_JSON].orEmpty()).ifEmpty {
                if (legacy.isNotBlank()) listOf(GeminiKeyEntry(id = "k_primary", label = "Key 1", apiKey = legacy)) else emptyList()
            }
            val next = currentPool.filterNot { it.id == keyId }
            p[Keys.GEMINI_KEYS_JSON] = encodeGeminiKeys(next)
            val nextIdx = (p[Keys.GEMINI_ACTIVE_KEY_INDEX] ?: 0).coerceIn(0, (next.size - 1).coerceAtLeast(0))
            p[Keys.GEMINI_ACTIVE_KEY_INDEX] = nextIdx
            p[Keys.GEMINI_API_KEY] = next.getOrNull(nextIdx)?.apiKey?.let(::encryptSecret).orEmpty()
        }
    }

    suspend fun setActiveGeminiKey(keyIdOrApiKey: String) {
        context.lanAndAiDataStore.edit { p ->
            val pool = decodeGeminiKeys(p[Keys.GEMINI_KEYS_JSON].orEmpty())
            val idx = pool.indexOfFirst { it.id == keyIdOrApiKey || it.apiKey == keyIdOrApiKey }
            if (idx >= 0) {
                val updated = pool.toMutableList()
                updated[idx] = updated[idx].copy(status = "READY", cooldownUntilMs = 0L, lastError = "")
                p[Keys.GEMINI_KEYS_JSON] = encodeGeminiKeys(updated)
                p[Keys.GEMINI_ACTIVE_KEY_INDEX] = idx
                p[Keys.GEMINI_API_KEY] = encryptSecret(updated[idx].apiKey)
            }
        }
    }

    suspend fun markGeminiKeyStatus(apiKey: String, status: String, cooldownUntilMs: Long = 0L, lastError: String = "") {
        val clean = com.example.ai.GeminiAgentController.sanitizeApiKey(apiKey)
        context.lanAndAiDataStore.edit { p ->
            val pool = decodeGeminiKeys(p[Keys.GEMINI_KEYS_JSON].orEmpty()).toMutableList()
            val idx = pool.indexOfFirst { it.apiKey == clean }
            if (idx >= 0) {
                pool[idx] = pool[idx].copy(
                    status = status,
                    cooldownUntilMs = cooldownUntilMs,
                    lastError = lastError.take(120)
                )
                p[Keys.GEMINI_KEYS_JSON] = encodeGeminiKeys(pool)
            }
        }
    }

    suspend fun clearGeminiKey() {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.GEMINI_API_KEY] = ""
            p[Keys.GEMINI_KEYS_JSON] = "[]"
            p[Keys.GEMINI_ACTIVE_KEY_INDEX] = 0
        }
    }

    suspend fun upsertManagedDevice(device: DeviceRecord) {
        context.lanAndAiDataStore.edit { p ->
            val current = decodeDevices(p[Keys.MANAGED_DEVICES_JSON].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.id == device.id }
            if (idx >= 0) current[idx] = device else current.add(0, device)
            p[Keys.MANAGED_DEVICES_JSON] = encodeDevices(current.take(24))
        }
    }

    suspend fun removeManagedDevice(deviceId: String) {
        context.lanAndAiDataStore.edit { p ->
            val current = decodeDevices(p[Keys.MANAGED_DEVICES_JSON].orEmpty()).filterNot { it.id == deviceId }
            p[Keys.MANAGED_DEVICES_JSON] = encodeDevices(current)
        }
    }

    suspend fun appendTamperEvent(event: TamperEvent) {
        context.lanAndAiDataStore.edit { p ->
            val current = decodeTamperEvents(p[Keys.TAMPER_EVENTS_JSON].orEmpty()).toMutableList()
            current.add(0, event)
            p[Keys.TAMPER_EVENTS_JSON] = encodeTamperEvents(current.take(50))
        }
    }

    suspend fun clearTamperEvents() {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.TAMPER_EVENTS_JSON] = "[]"
        }
    }

    suspend fun setLastLanSyncEpochMs(epochMs: Long) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.LAST_LAN_SYNC_MS] = epochMs
        }
    }

    private fun encodeDevices(list: List<DeviceRecord>): String {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("deviceName", d.deviceName)
                put("model", d.model)
                put("role", d.role)
                put("status", d.status)
                put("todayUsageMinutes", d.todayUsageMinutes)
                put("policyVersion", d.policyVersion)
                put("locked", d.locked)
                put("revoked", d.revoked)
                put("lastSyncEpochMs", d.lastSyncEpochMs)
                put("batteryPct", d.batteryPct)
                put("isCharging", d.isCharging)
                put("lockSourceRole", d.lockSourceRole)
                put("lanAddress", d.lanAddress)
            })
        }
        return arr.toString()
    }

    private fun decodeDevices(raw: String): List<DeviceRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        DeviceRecord(
                            id = o.optString("id"),
                            deviceName = o.optString("deviceName"),
                            model = o.optString("model"),
                            role = o.optString("role", DeviceRole.MEMBER.name),
                            status = o.optString("status", DeviceStatus.ONLINE.name),
                            todayUsageMinutes = o.optLong("todayUsageMinutes", 0L),
                            policyVersion = o.optLong("policyVersion", 1L),
                            locked = o.optBoolean("locked", false),
                            revoked = o.optBoolean("revoked", false),
                            lastSyncEpochMs = o.optLong("lastSyncEpochMs", 0L),
                            batteryPct = o.optInt("batteryPct", -1),
                            isCharging = o.optBoolean("isCharging", false),
                            lockSourceRole = o.optString("lockSourceRole"),
                            lanAddress = o.optString("lanAddress")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeTamperEvents(list: List<TamperEvent>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("eventType", e.eventType)
                put("deviceId", e.deviceId)
                put("detail", e.detail)
                put("severity", e.severity)
            })
        }
        return arr.toString()
    }

    private fun decodeTamperEvents(raw: String): List<TamperEvent> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TamperEvent(
                            id = o.optString("id"),
                            eventType = o.optString("eventType", TamperEventType.SERVICE_STOPPED.name),
                            deviceId = o.optString("deviceId"),
                            detail = o.optString("detail"),
                            severity = o.optString("severity", TamperSeverity.WARNING.name)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeGeminiKeys(list: List<GeminiKeyEntry>): String {
        val arr = JSONArray()
        list.forEach { k ->
            arr.put(JSONObject().apply {
                put("id", k.id)
                put("label", k.label)
                put("apiKey", encryptSecret(k.apiKey))
                put("status", k.status)
                put("cooldownUntilMs", k.cooldownUntilMs)
                put("lastError", k.lastError)
            })
        }
        return arr.toString()
    }

    private fun decodeGeminiKeys(raw: String): List<GeminiKeyEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val rawKey = decryptSecret(o.optString("apiKey"))
                    val key = com.example.ai.GeminiAgentController.sanitizeApiKey(rawKey)
                    if (key.isBlank()) continue
                    add(
                        GeminiKeyEntry(
                            id = o.optString("id").ifBlank { "k_$i" },
                            label = o.optString("label").ifBlank { "Key ${i + 1}" },
                            apiKey = key,
                            status = o.optString("status", "READY"),
                            cooldownUntilMs = o.optLong("cooldownUntilMs", 0L),
                            lastError = o.optString("lastError")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeLongMap(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeLongMap(raw: String): Map<String, Long> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optLong(k, 0L))
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val ENC_PREFIX = "enc:v1:"
    }
}
