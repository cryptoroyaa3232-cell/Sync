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

    private fun encodeState(state: ExtensionQuotaState): String {
        val obj = JSONObject()
        val limitsObj = JSONObject()
        ExtensionTier.entries.forEach { tier ->
            limitsObj.put(tier.name, state.config.limitFor(tier))
        }
        obj.put("weeklyLimits", limitsObj)
        obj.put("lastEditedEpochMs", state.config.lastEditedEpochMs)
        obj.put("lastEditedElapsedMs", state.config.lastEditedElapsedMs)
        obj.put("weekKey", state.weekKey)

        val usedObj = JSONObject()
        state.usedThisWeek.forEach { (tier, count) ->
            usedObj.put(tier.name, count)
        }
        obj.put("usedThisWeek", usedObj)

        val activeArr = JSONArray()
        state.activeExtensions.values.forEach { ext ->
            activeArr.put(
                JSONObject().apply {
                    put("packageId", ext.packageId)
                    put("tier", ext.tier.name)
                    put("grantedAtEpochMs", ext.grantedAtEpochMs)
                    put("expiresAtEpochMs", ext.expiresAtEpochMs)
                    put("dateKey", ext.dateKey)
                    put("reason", ext.reason)
                }
            )
        }
        obj.put("activeExtensions", activeArr)

        val usedTodayObj = JSONObject()
        state.oneTimeUsedDateByPackage.forEach { (pkg, dKey) ->
            usedTodayObj.put(pkg, dKey)
        }
        obj.put("oneTimeUsedDateByPackage", usedTodayObj)
        return obj.toString()
    }

    private fun decodeState(raw: String): ExtensionQuotaState {
        if (raw.isBlank()) return ExtensionQuotaState()
        return runCatching {
            val obj = JSONObject(raw)
            val limitsObj = obj.optJSONObject("weeklyLimits")
            val limits = ExtensionTier.entries.associateWith { tier ->
                limitsObj?.optInt(tier.name, tier.defaultWeeklyQuota)?.coerceIn(0, 50)
                    ?: tier.defaultWeeklyQuota
            }
            val config = ExtensionQuotaConfig(
                weeklyLimits = limits,
                lastEditedEpochMs = obj.optLong("lastEditedEpochMs", 0L),
                lastEditedElapsedMs = obj.optLong("lastEditedElapsedMs", 0L)
            )
            val usedObj = obj.optJSONObject("usedThisWeek")
            val used = mutableMapOf<ExtensionTier, Int>()
            if (usedObj != null) {
                ExtensionTier.entries.forEach { tier ->
                    val c = usedObj.optInt(tier.name, 0)
                    if (c > 0) used[tier] = c
                }
            }
            val activeArr = obj.optJSONArray("activeExtensions") ?: JSONArray()
            val activeMap = mutableMapOf<String, ActiveAppExtension>()
            for (i in 0 until activeArr.length()) {
                val e = activeArr.optJSONObject(i) ?: continue
                val pkg = e.optString("packageId")
                val tier = ExtensionTier.fromRaw(e.optString("tier")) ?: continue
                if (pkg.isBlank()) continue
                activeMap[pkg] = ActiveAppExtension(
                    packageId = pkg,
                    tier = tier,
                    grantedAtEpochMs = e.optLong("grantedAtEpochMs", 0L),
                    expiresAtEpochMs = e.optLong("expiresAtEpochMs", 0L),
                    dateKey = e.optString("dateKey"),
                    reason = e.optString("reason")
                )
            }
            val usedTodayObj = obj.optJSONObject("oneTimeUsedDateByPackage")
            val usedToday = mutableMapOf<String, String>()
            if (usedTodayObj != null) {
                val keys = usedTodayObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val dateKey = usedTodayObj.optString(pkg)
                    if (pkg.isNotBlank() && dateKey.isNotBlank()) usedToday[pkg] = dateKey
                }
            }
            ExtensionQuotaState(
                config = config,
                weekKey = obj.optString("weekKey"),
                usedThisWeek = used,
                activeExtensions = activeMap,
                oneTimeUsedDateByPackage = usedToday
            )
        }.getOrDefault(ExtensionQuotaState())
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
