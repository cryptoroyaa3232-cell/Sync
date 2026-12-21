package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.LimitTimerRule
import com.example.data.model.PolicyListType
import com.example.data.model.TimerSchedule
import com.example.data.model.WellbeingAppCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.limitTimersDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focussync_limit_timers"
)

/**
 * Local DataStore JSON persistence for named multi-app / category [LimitTimerRule] definitions
 * (including multiple schedules and pre-expiry alert intervals).
 * Underlying per-app enforcement rules are always synchronized to Room & Firestore via AppPolicy.
 */
class LimitTimersStore(private val context: Context) {

    private object Keys {
        val RULES_JSON = stringPreferencesKey("rules_json")
    }

    val rulesFlow: Flow<List<LimitTimerRule>> = context.limitTimersDataStore.data.map { prefs ->
        decodeRules(prefs[Keys.RULES_JSON].orEmpty())
    }

    suspend fun saveRules(rules: List<LimitTimerRule>) {
        context.limitTimersDataStore.edit { prefs ->
            prefs[Keys.RULES_JSON] = encodeRules(rules)
        }
    }

    suspend fun upsertRule(rule: LimitTimerRule) {
        context.limitTimersDataStore.edit { prefs ->
            val raw = prefs[Keys.RULES_JSON].orEmpty()
            val decoded = decodeRulesSafe(raw)
            if (decoded == null) {
                Log.e(TAG, "Skipping upsertRule because stored JSON is unreadable; preserving raw payload.")
                return@edit
            }
            val current = decoded.toMutableList()
            val idx = current.indexOfFirst { it.id == rule.id }
            if (idx >= 0) current[idx] = rule else current.add(0, rule)
            prefs[Keys.RULES_JSON] = encodeRules(current)
        }
    }

    suspend fun deleteRule(ruleId: String) {
        context.limitTimersDataStore.edit { prefs ->
            val raw = prefs[Keys.RULES_JSON].orEmpty()
            val decoded = decodeRulesSafe(raw)
            if (decoded == null) {
                Log.e(TAG, "Skipping deleteRule because stored JSON is unreadable; preserving raw payload.")
                return@edit
            }
            val current = decoded.filterNot { it.id == ruleId }
            prefs[Keys.RULES_JSON] = encodeRules(current)
        }
    }

    suspend fun clearAll() {
        context.limitTimersDataStore.edit { prefs ->
            prefs.remove(Keys.RULES_JSON)
        }
    }

    companion object {
        private const val TAG = "LimitTimersStore"
    }

    private fun encodeRules(rules: List<LimitTimerRule>): String {
        val arr = JSONArray()
        rules.forEach { rule ->
            val obj = JSONObject().apply {
                put("id", rule.id)
                put("name", rule.name)
                put("packageIds", JSONArray(rule.packageIds))
                put("categories", JSONArray(rule.categories.map { it.name }))
                put("listType", rule.listType.name)
                put("dailyLimitMinutes", rule.dailyLimitMinutes)
                put("weeklyLimitMinutes", rule.weeklyLimitMinutes)
                put("maxLaunchesPerDay", rule.maxLaunchesPerDay)
                put("minCooldownMinutes", rule.minCooldownMinutes)
                put("alertMinutesBefore", JSONArray(rule.alertMinutesBefore))
                put("sharedQuota", rule.sharedQuota)
                put("targetDeviceIds", JSONArray(rule.targetDeviceIds))
                put("syncScope", rule.syncScope.name)
                put("strictLocked", rule.strictLocked)
                put("holidayExempt", rule.holidayExempt)
                put("enabled", rule.enabled)
                put("updatedAtEpochMs", rule.updatedAtEpochMs)
                val schArr = JSONArray()
                rule.schedules.forEach { s ->
                    schArr.put(
                        JSONObject().apply {
                            put("id", s.id)
                            put("startMin", s.startMin)
                            put("endMin", s.endMin)
                            put("daysMask", s.daysMask)
                            put("enabled", s.enabled)
                        }
                    )
                }
                put("schedules", schArr)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeRules(raw: String): List<LimitTimerRule> =
        decodeRulesSafe(raw) ?: emptyList()

    private fun decodeRulesSafe(raw: String): List<LimitTimerRule>? {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pkgArr = o.optJSONArray("packageIds") ?: JSONArray()
                    val pkgs = buildList {
                        for (j in 0 until pkgArr.length()) {
                            val v = pkgArr.optString(j)
                            if (v.isNotBlank()) add(v)
                        }
                    }
                    val catArr = o.optJSONArray("categories") ?: JSONArray()
                    val cats = buildList {
                        for (j in 0 until catArr.length()) {
                            val v = catArr.optString(j)
                            if (v.isNotBlank()) add(WellbeingAppCategory.fromRaw(v))
                        }
                    }
                    val alertArr = o.optJSONArray("alertMinutesBefore")
                    val alerts = if (alertArr == null) listOf(1, 5, 10) else buildList {
                        for (j in 0 until alertArr.length()) add(alertArr.optInt(j))
                    }.filter { it > 0 }.distinct().sorted()
                    val schArr = o.optJSONArray("schedules") ?: JSONArray()
                    val schedules = buildList {
                        for (j in 0 until schArr.length()) {
                            val s = schArr.optJSONObject(j) ?: continue
                            add(
                                TimerSchedule(
                                    id = s.optString("id").ifBlank { "sch_${i}_$j" },
                                    startMin = s.optInt("startMin", 9 * 60).coerceIn(0, 1439),
                                    endMin = s.optInt("endMin", 22 * 60).coerceIn(0, 1439),
                                    daysMask = s.optInt("daysMask", 127).coerceIn(0, 127),
                                    enabled = s.optBoolean("enabled", true)
                                )
                            )
                        }
                    }
                    val targetArr = o.optJSONArray("targetDeviceIds") ?: JSONArray()
                    val targetDeviceIds = buildList {
                        for (j in 0 until targetArr.length()) {
                            val v = targetArr.optString(j)
                            if (v.isNotBlank()) add(v)
                        }
                    }
                    add(
                        LimitTimerRule(
                            id = o.optString("id").ifBlank { "rule_$i" },
                            name = o.optString("name"),
                            packageIds = pkgs,
                            categories = cats,
                            listType = PolicyListType.fromRaw(o.optString("listType")),
                            dailyLimitMinutes = o.optLong("dailyLimitMinutes", 60L).coerceIn(0L, 1440L),
                            weeklyLimitMinutes = o.optLong("weeklyLimitMinutes", 420L).coerceIn(0L, 10080L),
                            maxLaunchesPerDay = o.optLong("maxLaunchesPerDay", 0L).coerceIn(0L, 500L),
                            minCooldownMinutes = o.optLong("minCooldownMinutes", 0L).coerceIn(0L, 180L),
                            alertMinutesBefore = alerts,
                            schedules = schedules,
                            sharedQuota = o.optBoolean("sharedQuota", true),
                            targetDeviceIds = targetDeviceIds,
                            syncScope = com.example.data.model.PolicySyncScope.fromRaw(
                                o.optString("syncScope").takeIf { it.isNotBlank() },
                                fallbackShared = o.optBoolean("sharedQuota", true)
                            ),
                            strictLocked = o.optBoolean("strictLocked", false),
                            holidayExempt = o.optBoolean("holidayExempt", false),
                            enabled = o.optBoolean("enabled", true),
                            updatedAtEpochMs = o.optLong("updatedAtEpochMs", 0L)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode saved limit timer rules JSON", e)
            null
        }
    }
}
