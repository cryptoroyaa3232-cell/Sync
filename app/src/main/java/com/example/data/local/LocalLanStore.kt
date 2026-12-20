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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.lanAndAiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focus_lan_ai_prefs"
)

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
    val managedDevices: List<DeviceRecord> = emptyList(),
    val localTamperEvents: List<TamperEvent> = emptyList(),
    val childPendingRemoteLock: Boolean = false,
    val lastLanSyncEpochMs: Long = 0L
) {
    val hasParentPin: Boolean
        get() = parentPinHash.isNotBlank() && parentPinSalt.isNotBlank()

    val hasGeminiKey: Boolean
        get() = geminiApiKey.isNotBlank() && !geminiApiKey.startsWith("MY_GEMINI_API_KEY")

    val isPairedChild: Boolean
        get() = deviceMode == DeviceMode.CHILD && lanSharedSecret.isNotBlank() && lanParentHost.isNotBlank()
}

/**
 * Local-only DataStore persisting Parent/Child mode, salted Parent PIN hash,
 * LAN pairing secrets, replay-proof command sequence counters, paired child devices,
 * anti-tamper logs, and user-provided Gemini API key — ZERO Firebase dependency.
 */
class LocalLanStore(private val context: Context) {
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
        val MANAGED_DEVICES_JSON = stringPreferencesKey("managed_devices_json")
        val TAMPER_EVENTS_JSON = stringPreferencesKey("tamper_events_json")
        val CHILD_PENDING_LOCK = booleanPreferencesKey("child_pending_lock")
        val LAST_LAN_SYNC_MS = longPreferencesKey("last_lan_sync_ms")
    }

    val configFlow: Flow<LocalFamilyConfig> = context.lanAndAiDataStore.data.map { p ->
        LocalFamilyConfig(
            deviceMode = DeviceMode.fromRaw(p[Keys.DEVICE_MODE]),
            setupCompleted = p[Keys.SETUP_COMPLETED] ?: false,
            familyName = p[Keys.FAMILY_NAME].orEmpty(),
            thisDeviceName = p[Keys.THIS_DEVICE_NAME].orEmpty(),
            parentPinHash = p[Keys.PARENT_PIN_HASH].orEmpty(),
            parentPinSalt = p[Keys.PARENT_PIN_SALT].orEmpty(),
            pinFailedAttempts = p[Keys.PIN_FAILED_ATTEMPTS] ?: 0,
            pinLockoutUntilElapsedMs = p[Keys.PIN_LOCKOUT_UNTIL] ?: 0L,
            lanSharedSecret = p[Keys.LAN_SHARED_SECRET].orEmpty(),
            lanParentHost = p[Keys.LAN_PARENT_HOST].orEmpty(),
            lanParentPort = p[Keys.LAN_PARENT_PORT] ?: 47831,
            activePairCode = p[Keys.ACTIVE_PAIR_CODE].orEmpty(),
            activePairCodeExpiresMs = p[Keys.ACTIVE_PAIR_EXPIRES] ?: 0L,
            commandSeqCounter = p[Keys.COMMAND_SEQ_COUNTER] ?: 0L,
            lastExecutedSeq = p[Keys.LAST_EXECUTED_SEQ] ?: 0L,
            geminiApiKey = p[Keys.GEMINI_API_KEY].orEmpty(),
            geminiModel = p[Keys.GEMINI_MODEL]?.ifBlank { "gemini-2.5-flash" } ?: "gemini-2.5-flash",
            managedDevices = decodeDevices(p[Keys.MANAGED_DEVICES_JSON].orEmpty()),
            localTamperEvents = decodeTamperEvents(p[Keys.TAMPER_EVENTS_JSON].orEmpty()),
            childPendingRemoteLock = p[Keys.CHILD_PENDING_LOCK] ?: false,
            lastLanSyncEpochMs = p[Keys.LAST_LAN_SYNC_MS] ?: 0L
        )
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

    suspend fun savePairingOffer(code: String, secretHex: String, expiresAtMs: Long) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.ACTIVE_PAIR_CODE] = code
            p[Keys.LAN_SHARED_SECRET] = secretHex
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
        deviceName: String
    ) {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.DEVICE_MODE] = DeviceMode.CHILD.name
            p[Keys.SETUP_COMPLETED] = true
            p[Keys.LAN_PARENT_HOST] = parentHost.trim()
            p[Keys.LAN_PARENT_PORT] = parentPort.coerceIn(1024, 65535)
            p[Keys.LAN_SHARED_SECRET] = sharedSecret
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
        context.lanAndAiDataStore.edit { p ->
            p[Keys.GEMINI_API_KEY] = com.example.ai.GeminiAgentController.sanitizeApiKey(apiKey)
            p[Keys.GEMINI_MODEL] = com.example.ai.GeminiAgentController.normalizeModel(model)
        }
    }

    suspend fun clearGeminiKey() {
        context.lanAndAiDataStore.edit { p ->
            p[Keys.GEMINI_API_KEY] = ""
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
}
