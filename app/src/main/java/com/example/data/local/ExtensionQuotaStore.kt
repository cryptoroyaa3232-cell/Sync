package com.example.data.local

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ActiveAppExtension
import com.example.data.model.ExtensionQuotaConfig
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.GrantExtensionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.extensionQuotasDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focussync_extension_quotas"
)

/**
 * Persistent local DataStore for:
 * - Configurable weekly quotas for each extension tier (5m, 10m, 30m, 1h, Unlimited today)
 * - Monthly (30-day) edit lock timestamps with monotonic anti-tamper anchor
 * - Current week usage counters
 * - Active temporary app unlock extensions
 * - Once-per-day extension enforcement per app
 */
class ExtensionQuotaStore(private val context: Context) {

    private object Keys {
        val STATE_JSON = stringPreferencesKey("extension_quota_state_json")
        val LAST_APP_CLOSED_JSON = stringPreferencesKey("last_app_closed_json")
        val SENT_ALERT_KEYS_JSON = stringPreferencesKey("sent_alert_keys_json")
    }

    val stateFlow: Flow<ExtensionQuotaState> = context.extensionQuotasDataStore.data.map { prefs ->
        val raw = prefs[Keys.STATE_JSON].orEmpty()
        val decoded = decodeState(raw)
        ExtensionQuotaManager.normalizeForWeek(decoded, ExtensionQuotaManager.currentWeekKey())
    }

    suspend fun getState(): ExtensionQuotaState = stateFlow.first()

    /**
     * Computes a local preview without persisting it. Household-connected devices use this
     * only to preserve their local offline quota guard before requesting server approval.
     */
    suspend fun previewGrantExtension(
        packageId: String,
        tier: ExtensionTier,
        reason: String,
        nowWallMs: Long = System.currentTimeMillis(),
        baseOffsetMinutes: Long = 0L
    ): GrantExtensionResult {
        val current = getState()
        return ExtensionQuotaManager.tryGrantExtension(
            current,
            packageId,
            tier,
            reason,
            nowWallMs,
            baseOffsetMinutes = baseOffsetMinutes
        )
    }

    suspend fun tryGrantExtension(
        packageId: String,
        tier: ExtensionTier,
        reason: String,
        nowWallMs: Long = System.currentTimeMillis(),
        baseOffsetMinutes: Long = 0L
    ): GrantExtensionResult {
        var result: GrantExtensionResult = GrantExtensionResult.WeeklyQuotaExhausted
        context.extensionQuotasDataStore.edit { prefs ->
            val current = decodeState(prefs[Keys.STATE_JSON].orEmpty())
            val attempt = ExtensionQuotaManager.tryGrantExtension(
                current,
                packageId,
                tier,
                reason,
                nowWallMs,
                baseOffsetMinutes = baseOffsetMinutes
            )
            result = attempt
            if (attempt is GrantExtensionResult.Success) {
                prefs[Keys.STATE_JSON] = encodeState(attempt.updatedState)
            }
        }
        return result
    }

    suspend fun tryUpdateWeeklyQuotas(
        newLimits: Map<ExtensionTier, Int>,
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Result<ExtensionQuotaState> {
        var outcome: Result<ExtensionQuotaState> = Result.failure(IllegalStateException("Not initialized"))
        context.extensionQuotasDataStore.edit { prefs ->
            val current = decodeState(prefs[Keys.STATE_JSON].orEmpty())
            val res = ExtensionQuotaManager.tryUpdateWeeklyQuotas(current, newLimits, nowWallMs, nowElapsedMs)
            outcome = res
            res.onSuccess { updated ->
                prefs[Keys.STATE_JSON] = encodeState(updated)
            }
        }
        return outcome
    }

    /**
     * Merges a remote extension quota state (from LAN peer or Cloud Firestore) using
     * conflict-free rules. Returns true only when local persisted state actually changed.
     */
    suspend fun mergeRemoteState(
        remote: ExtensionQuotaState,
        nowWallMs: Long = System.currentTimeMillis()
    ): Boolean {
        val currentWeekKey = ExtensionQuotaManager.currentWeekKey(nowWallMs)
        val currentDateKey = ExtensionQuotaManager.currentDateKey(nowWallMs)
        var changed = false
        context.extensionQuotasDataStore.edit { prefs ->
            val rawLocal = decodeState(prefs[Keys.STATE_JSON].orEmpty())
            val normLocal = ExtensionQuotaManager.normalizeForWeek(rawLocal, currentWeekKey)
            val merged = ExtensionQuotaManager.mergeStates(
                local = normLocal,
                remote = remote,
                currentWeekKey = currentWeekKey,
                currentDateKey = currentDateKey
            )
            // Ignore device-local monotonic elapsed clock when comparing synced state equality
            val localComparable = normLocal.copy(config = normLocal.config.copy(lastEditedElapsedMs = 0L))
            val mergedComparable = merged.copy(config = merged.config.copy(lastEditedElapsedMs = 0L))
            if (mergedComparable != localComparable) {
                prefs[Keys.STATE_JSON] = encodeState(merged)
                changed = true
            }
        }
        return changed
    }


    suspend fun getActiveExtension(
        packageId: String,
        nowWallMs: Long = System.currentTimeMillis()
    ): ActiveAppExtension? {
        val state = getState()
        return state.activeExtensionFor(packageId, nowWallMs, ExtensionQuotaManager.currentDateKey(nowWallMs))
    }

    suspend fun recordAppClosed(packageId: String, closedAtEpochMs: Long) {
        if (packageId.isBlank()) return
        context.extensionQuotasDataStore.edit { prefs ->
            val map = decodeLongMap(prefs[Keys.LAST_APP_CLOSED_JSON].orEmpty()).toMutableMap()
            map[packageId] = closedAtEpochMs
            // Trim to keep payload tiny
            if (map.size > 150) {
                val keep = map.entries.sortedByDescending { it.value }.take(120)
                map.clear()
                keep.forEach { map[it.key] = it.value }
            }
            prefs[Keys.LAST_APP_CLOSED_JSON] = encodeLongMap(map)
        }
    }

    suspend fun getLastAppClosedMap(): Map<String, Long> {
        val prefs = context.extensionQuotasDataStore.data.first()
        return decodeLongMap(prefs[Keys.LAST_APP_CLOSED_JSON].orEmpty())
    }

    suspend fun hasSentAlert(alertKey: String): Boolean {
        val prefs = context.extensionQuotasDataStore.data.first()
        return alertKey in decodeStringSet(prefs[Keys.SENT_ALERT_KEYS_JSON].orEmpty())
    }

    suspend fun markAlertSent(alertKey: String, dateKey: String) {
        context.extensionQuotasDataStore.edit { prefs ->
            val existing = decodeStringSet(prefs[Keys.SENT_ALERT_KEYS_JSON].orEmpty())
                .filter { it.startsWith(dateKey) }
                .toMutableSet()
            existing.add(alertKey)
            val trimmed = if (existing.size > 200) existing.take(200).toSet() else existing
            prefs[Keys.SENT_ALERT_KEYS_JSON] = JSONArray(trimmed.toList()).toString()
        }
    }

    private fun encodeState(state: ExtensionQuotaState): String =
        encodeStateJson(state).toString()

    private fun decodeState(raw: String): ExtensionQuotaState {
        if (raw.isBlank()) return ExtensionQuotaState()
        return runCatching { decodeStateJson(JSONObject(raw)) }.getOrNull() ?: ExtensionQuotaState()
    }

    companion object {
        fun encodeStateJson(state: ExtensionQuotaState, includeElapsedClock: Boolean = true): JSONObject {
            val obj = JSONObject()
            val limitsObj = JSONObject()
            ExtensionTier.entries.forEach { tier ->
                limitsObj.put(tier.name, state.config.limitFor(tier))
            }
            obj.put("weeklyLimits", limitsObj)
            obj.put("lastEditedEpochMs", state.config.lastEditedEpochMs.coerceAtLeast(0L))
            if (includeElapsedClock) {
                obj.put("lastEditedElapsedMs", state.config.lastEditedElapsedMs.coerceAtLeast(0L))
            }
            obj.put("weekKey", state.weekKey.take(16))

            val usedObj = JSONObject()
            state.usedThisWeek.forEach { (tier, count) ->
                if (count > 0) usedObj.put(tier.name, count.coerceIn(0, 500))
            }
            obj.put("usedThisWeek", usedObj)

            val activeArr = JSONArray()
            state.activeExtensions.values.take(100).forEach { ext ->
                if (ext.packageId.isBlank()) return@forEach
                activeArr.put(
                    JSONObject().apply {
                        put("packageId", ext.packageId.take(150))
                        put("tier", ext.tier.name)
                        put("grantedAtEpochMs", ext.grantedAtEpochMs.coerceAtLeast(0L))
                        put("expiresAtEpochMs", ext.expiresAtEpochMs.coerceAtLeast(0L))
                        put("dateKey", ext.dateKey.take(16))
                        put("reason", ext.reason.take(200))
                    }
                )
            }
            obj.put("activeExtensions", activeArr)

            val usedTodayObj = JSONObject()
            var usedTodayCount = 0
            state.oneTimeUsedDateByPackage.forEach { (pkg, dKey) ->
                if (pkg.isNotBlank() && dKey.isNotBlank() && usedTodayCount < 200) {
                    usedTodayObj.put(pkg.take(150), dKey.take(16))
                    usedTodayCount++
                }
            }
            obj.put("oneTimeUsedDateByPackage", usedTodayObj)
            return obj
        }

        fun decodeStateJson(obj: JSONObject?): ExtensionQuotaState? {
            if (obj == null) return null
            return runCatching {
                val limitsObj = obj.optJSONObject("weeklyLimits")
                val limits = ExtensionTier.entries.associateWith { tier ->
                    limitsObj?.optInt(tier.name, tier.defaultWeeklyQuota)?.coerceIn(0, 50)
                        ?: tier.defaultWeeklyQuota
                }
                val config = ExtensionQuotaConfig(
                    weeklyLimits = limits,
                    lastEditedEpochMs = obj.optLong("lastEditedEpochMs", 0L).coerceAtLeast(0L),
                    lastEditedElapsedMs = obj.optLong("lastEditedElapsedMs", 0L).coerceAtLeast(0L)
                )
                val usedObj = obj.optJSONObject("usedThisWeek")
                val used = mutableMapOf<ExtensionTier, Int>()
                if (usedObj != null) {
                    ExtensionTier.entries.forEach { tier ->
                        val c = usedObj.optInt(tier.name, 0).coerceIn(0, 500)
                        if (c > 0) used[tier] = c
                    }
                }
                val activeArr = obj.optJSONArray("activeExtensions") ?: JSONArray()
                val activeMap = mutableMapOf<String, ActiveAppExtension>()
                for (i in 0 until activeArr.length().coerceAtMost(100)) {
                    val e = activeArr.optJSONObject(i) ?: continue
                    val pkg = e.optString("packageId").take(150)
                    val tier = ExtensionTier.fromRaw(e.optString("tier")) ?: continue
                    if (pkg.isBlank()) continue
                    activeMap[pkg] = ActiveAppExtension(
                        packageId = pkg,
                        tier = tier,
                        grantedAtEpochMs = e.optLong("grantedAtEpochMs", 0L).coerceAtLeast(0L),
                        expiresAtEpochMs = e.optLong("expiresAtEpochMs", 0L).coerceAtLeast(0L),
                        dateKey = e.optString("dateKey").take(16),
                        reason = e.optString("reason").take(200)
                    )
                }
                val usedTodayObj = obj.optJSONObject("oneTimeUsedDateByPackage")
                val usedToday = mutableMapOf<String, String>()
                if (usedTodayObj != null) {
                    val keys = usedTodayObj.keys()
                    var count = 0
                    while (keys.hasNext() && count < 200) {
                        val pkg = keys.next()
                        val dateKey = usedTodayObj.optString(pkg).take(16)
                        if (pkg.isNotBlank() && dateKey.isNotBlank()) {
                            usedToday[pkg.take(150)] = dateKey
                            count++
                        }
                    }
                }
                ExtensionQuotaState(
                    config = config,
                    weekKey = obj.optString("weekKey").take(16),
                    usedThisWeek = used,
                    activeExtensions = activeMap,
                    oneTimeUsedDateByPackage = usedToday
                )
            }.getOrNull()
        }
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
            val result = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = obj.optLong(k, 0L)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeStringSet(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        }.getOrDefault(emptySet())
    }
}
