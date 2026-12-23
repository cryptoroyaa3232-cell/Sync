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
import com.example.data.model.AppLanguage
import com.example.data.model.FocusProfile
import com.example.data.model.OfflinePolicy
import com.example.data.model.ThemeMode
import com.example.domain.PerformanceAutomationSettings
import com.example.domain.PerformanceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Context.focusSyncDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focussync_prefs"
)

enum class BatteryProfile(val labelFa: String, val labelEn: String, val minRefreshIntervalMs: Long) {
    ECO("اقتصادی هوشمند", "Smart Eco", 60_000L),
    BALANCED("متعادل", "Balanced", 30_000L),
    ULTRA("فوق‌اقتصادی", "Ultra Saver", 120_000L);

    fun toPerformanceMode(): PerformanceMode = when (this) {
        ECO -> PerformanceMode.OPTIMIZED
        BALANCED -> PerformanceMode.BALANCED
        ULTRA -> PerformanceMode.ULTRA_BATTERY_SAVER
    }

    companion object {
        fun fromRaw(raw: String?): BatteryProfile =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED

        fun fromPerformanceMode(mode: PerformanceMode): BatteryProfile = when (mode) {
            PerformanceMode.MAXIMUM_ENFORCEMENT -> BALANCED
            PerformanceMode.BALANCED -> BALANCED
            PerformanceMode.OPTIMIZED -> ECO
            PerformanceMode.ULTRA_BATTERY_SAVER -> ULTRA
        }
    }
}

data class AppPreferences(
    val language: AppLanguage = AppLanguage.FA,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val offlinePolicy: OfflinePolicy = OfflinePolicy.STRICT,
    val batteryProfile: BatteryProfile = BatteryProfile.BALANCED,
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val perfManualOverride: Boolean = false,
    val perfAutoConsent: Boolean = false,
    val perfBatteryRulesEnabled: Boolean = false,
    val perfOptimizedThresholdPct: Int = PerformanceAutomationSettings.DEFAULT_OPTIMIZED_THRESHOLD_PCT,
    val perfUltraThresholdPct: Int = PerformanceAutomationSettings.DEFAULT_ULTRA_THRESHOLD_PCT,
    val perfChargingModeEnabled: Boolean = false,
    val perfChargingMode: PerformanceMode = PerformanceMode.BALANCED,
    val perfScheduleEnabled: Boolean = false,
    val perfDayStartMin: Int = PerformanceAutomationSettings.DEFAULT_DAY_START_MIN,
    val perfNightStartMin: Int = PerformanceAutomationSettings.DEFAULT_NIGHT_START_MIN,
    val perfDayMode: PerformanceMode = PerformanceMode.BALANCED,
    val perfNightMode: PerformanceMode = PerformanceMode.OPTIMIZED,
    val reduceMotion: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hapticIntensity: com.example.ui.haptics.HapticIntensity = com.example.ui.haptics.HapticIntensity.BALANCED,
    val hapticsInteractive: Boolean = true,
    val hapticsOutcome: Boolean = true,
    val hapticsSharedTime: Boolean = true,
    val hapticsSync: Boolean = true,
    val motionTierPreference: com.example.ui.theme.MotionTierPreference = com.example.ui.theme.MotionTierPreference.LITE,
    val blurEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val breakRemindersEnabled: Boolean = true,
    val mindfulPauseEnabled: Boolean = true,
    val bedtimeEnabled: Boolean = false,
    val bedtimeStartMin: Int = 23 * 60, // 23:00
    val bedtimeEndMin: Int = 7 * 60,    // 07:00
    val bedtimeDndEnabled: Boolean = false,
    val dailyFocusGoalMinutes: Long = 90L,
    val dailyScreenTimeGoalMinutes: Long = 180L,
    val activeProfile: FocusProfile = FocusProfile.NONE,
    val focusCompletedMinutesToday: Long = 0L,
    val focusCompletedDateKey: String = "",
    val focusStreakDays: Long = 0L,
    val deviceId: String = "",
    val lastKnownWallMs: Long = 0L,
    val lastKnownElapsedMs: Long = 0L,
    val onboardingDismissed: Boolean = false,
    val remoteDeviceLocked: Boolean = false,
    val bedtimeDndApplied: Boolean = false,
    val previousDndFilter: Int = -1,
    val tamperGuardEnabled: Boolean = true,
    val activeHouseholdId: String = "",
    val activeHouseholdName: String = "",
    val deviceRole: String = "PRIMARY",
    val remoteLockSourceRole: String = "",
    val migratedToHousehold: Boolean = false,
    val lastSyncedAppsHash: String = "",
    val lastUploadedPerAppDateKey: String = "",
    val lastUploadedPerAppJson: String = "",
    val dismissedPermBannerSignature: String = "",
    val externalTimeEnabled: Boolean = false,
    val externalApplyOnSourceDevice: Boolean = false
) {
    fun toPerformanceAutomationSettings(): PerformanceAutomationSettings =
        PerformanceAutomationSettings(
            selectedMode = performanceMode,
            manualOverrideActive = perfManualOverride,
            autoRulesConsentGranted = perfAutoConsent,
            batteryRulesEnabled = perfBatteryRulesEnabled,
            optimizedThresholdPct = perfOptimizedThresholdPct,
            ultraThresholdPct = perfUltraThresholdPct,
            chargingModeEnabled = perfChargingModeEnabled,
            chargingMode = perfChargingMode,
            scheduleEnabled = perfScheduleEnabled,
            dayStartMin = perfDayStartMin,
            nightStartMin = perfNightStartMin,
            dayMode = perfDayMode,
            nightMode = perfNightMode,
        ).normalized()
}

class LocalPreferencesStore(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OFFLINE_POLICY = stringPreferencesKey("offline_policy")
        val BATTERY_PROFILE = stringPreferencesKey("battery_profile")
        val PERFORMANCE_MODE = stringPreferencesKey("performance_mode")
        val PERF_MANUAL_OVERRIDE = booleanPreferencesKey("perf_manual_override")
        val PERF_AUTO_CONSENT = booleanPreferencesKey("perf_auto_consent")
        val PERF_BATTERY_RULES_ENABLED = booleanPreferencesKey("perf_battery_rules_enabled")
        val PERF_OPTIMIZED_THRESHOLD_PCT = intPreferencesKey("perf_optimized_threshold_pct")
        val PERF_ULTRA_THRESHOLD_PCT = intPreferencesKey("perf_ultra_threshold_pct")
        val PERF_CHARGING_MODE_ENABLED = booleanPreferencesKey("perf_charging_mode_enabled")
        val PERF_CHARGING_MODE = stringPreferencesKey("perf_charging_mode")
        val PERF_SCHEDULE_ENABLED = booleanPreferencesKey("perf_schedule_enabled")
        val PERF_DAY_START_MIN = intPreferencesKey("perf_day_start_min")
        val PERF_NIGHT_START_MIN = intPreferencesKey("perf_night_start_min")
        val PERF_DAY_MODE = stringPreferencesKey("perf_day_mode")
        val PERF_NIGHT_MODE = stringPreferencesKey("perf_night_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val HAPTIC_INTENSITY = stringPreferencesKey("haptic_intensity")
        val HAPTICS_INTERACTIVE = booleanPreferencesKey("haptics_interactive")
        val HAPTICS_OUTCOME = booleanPreferencesKey("haptics_outcome")
        val HAPTICS_SHARED_TIME = booleanPreferencesKey("haptics_shared_time")
        val HAPTICS_SYNC = booleanPreferencesKey("haptics_sync")
        val MOTION_TIER_PREF = stringPreferencesKey("motion_tier_pref")
        val BLUR_ENABLED = booleanPreferencesKey("blur_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val BREAK_REMINDERS_ENABLED = booleanPreferencesKey("break_reminders_enabled")
        val MINDFUL_PAUSE_ENABLED = booleanPreferencesKey("mindful_pause_enabled")
        val BEDTIME_ENABLED = booleanPreferencesKey("bedtime_enabled")
        val BEDTIME_START_MIN = intPreferencesKey("bedtime_start_min")
        val BEDTIME_END_MIN = intPreferencesKey("bedtime_end_min")
        val BEDTIME_DND_ENABLED = booleanPreferencesKey("bedtime_dnd_enabled")
        val DAILY_FOCUS_GOAL_MIN = longPreferencesKey("daily_focus_goal_min")
        val DAILY_SCREEN_TIME_GOAL_MIN = longPreferencesKey("daily_screen_time_goal_min")
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile")
        val FOCUS_COMPLETED_TODAY_MIN = longPreferencesKey("focus_completed_today_min")
        val FOCUS_COMPLETED_DATE_KEY = stringPreferencesKey("focus_completed_date_key")
        val FOCUS_STREAK_DAYS = longPreferencesKey("focus_streak_days")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val LAST_WALL_MS = longPreferencesKey("last_wall_ms")
        val LAST_ELAPSED_MS = longPreferencesKey("last_elapsed_ms")
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val REMOTE_DEVICE_LOCKED = booleanPreferencesKey("remote_device_locked")
        val BEDTIME_DND_APPLIED = booleanPreferencesKey("bedtime_dnd_applied")
        val PREVIOUS_DND_FILTER = intPreferencesKey("previous_dnd_filter")
        val TAMPER_GUARD_ENABLED = booleanPreferencesKey("tamper_guard_enabled")
        val ACTIVE_HOUSEHOLD_ID = stringPreferencesKey("active_household_id")
        val ACTIVE_HOUSEHOLD_NAME = stringPreferencesKey("active_household_name")
        val DEVICE_ROLE = stringPreferencesKey("device_role")
        val REMOTE_LOCK_SOURCE_ROLE = stringPreferencesKey("remote_lock_source_role")
        val MIGRATED_TO_HOUSEHOLD = booleanPreferencesKey("migrated_to_household")
        val LAST_SYNCED_APPS_HASH = stringPreferencesKey("last_synced_apps_hash")
        val LAST_UPLOADED_PER_APP_DATE = stringPreferencesKey("last_uploaded_per_app_date")
        val LAST_UPLOADED_PER_APP_JSON = stringPreferencesKey("last_uploaded_per_app_json")
        val DISMISSED_PERM_BANNER_SIG = stringPreferencesKey("dismissed_perm_banner_sig")
        val EXTERNAL_TIME_ENABLED = booleanPreferencesKey("external_time_enabled")
        val EXTERNAL_APPLY_ON_SOURCE = booleanPreferencesKey("external_apply_on_source")
    }

    val preferencesFlow: Flow<AppPreferences> = context.focusSyncDataStore.data.map { prefs ->
        val todayKey = currentDateKey()
        val storedDate = prefs[Keys.FOCUS_COMPLETED_DATE_KEY] ?: ""
        val focusToday = if (storedDate == todayKey) prefs[Keys.FOCUS_COMPLETED_TODAY_MIN] ?: 0L else 0L
        val legacyBatteryRaw = prefs[Keys.BATTERY_PROFILE]
        val resolvedPerfMode = if (prefs[Keys.PERFORMANCE_MODE] != null) {
            PerformanceMode.fromRaw(prefs[Keys.PERFORMANCE_MODE])
        } else if (legacyBatteryRaw != null) {
            PerformanceMode.fromRaw(legacyBatteryRaw)
        } else {
            PerformanceMode.BALANCED
        }
        AppPreferences(
            language = AppLanguage.fromRaw(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
            offlinePolicy = OfflinePolicy.fromRaw(prefs[Keys.OFFLINE_POLICY]),
            batteryProfile = BatteryProfile.fromPerformanceMode(resolvedPerfMode),
            performanceMode = resolvedPerfMode,
            perfManualOverride = prefs[Keys.PERF_MANUAL_OVERRIDE] ?: false,
            perfAutoConsent = prefs[Keys.PERF_AUTO_CONSENT] ?: false,
            perfBatteryRulesEnabled = prefs[Keys.PERF_BATTERY_RULES_ENABLED] ?: false,
            perfOptimizedThresholdPct = prefs[Keys.PERF_OPTIMIZED_THRESHOLD_PCT]
                ?: PerformanceAutomationSettings.DEFAULT_OPTIMIZED_THRESHOLD_PCT,
            perfUltraThresholdPct = prefs[Keys.PERF_ULTRA_THRESHOLD_PCT]
                ?: PerformanceAutomationSettings.DEFAULT_ULTRA_THRESHOLD_PCT,
            perfChargingModeEnabled = prefs[Keys.PERF_CHARGING_MODE_ENABLED] ?: false,
            perfChargingMode = PerformanceMode.fromRaw(prefs[Keys.PERF_CHARGING_MODE]),
            perfScheduleEnabled = prefs[Keys.PERF_SCHEDULE_ENABLED] ?: false,
            perfDayStartMin = prefs[Keys.PERF_DAY_START_MIN]
                ?: PerformanceAutomationSettings.DEFAULT_DAY_START_MIN,
            perfNightStartMin = prefs[Keys.PERF_NIGHT_START_MIN]
                ?: PerformanceAutomationSettings.DEFAULT_NIGHT_START_MIN,
            perfDayMode = prefs[Keys.PERF_DAY_MODE]?.let { PerformanceMode.fromRaw(it) }
                ?: PerformanceMode.BALANCED,
            perfNightMode = prefs[Keys.PERF_NIGHT_MODE]?.let { PerformanceMode.fromRaw(it) }
                ?: PerformanceMode.OPTIMIZED,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            hapticIntensity = com.example.ui.haptics.HapticIntensity.fromRaw(prefs[Keys.HAPTIC_INTENSITY]),
            hapticsInteractive = prefs[Keys.HAPTICS_INTERACTIVE] ?: true,
            hapticsOutcome = prefs[Keys.HAPTICS_OUTCOME] ?: true,
            hapticsSharedTime = prefs[Keys.HAPTICS_SHARED_TIME] ?: true,
            hapticsSync = prefs[Keys.HAPTICS_SYNC] ?: true,
            motionTierPreference = prefs[Keys.MOTION_TIER_PREF]?.let {
                com.example.ui.theme.MotionTierPreference.fromRaw(it)
            } ?: com.example.ui.theme.MotionTierPreference.LITE,
            blurEnabled = prefs[Keys.BLUR_ENABLED] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            breakRemindersEnabled = prefs[Keys.BREAK_REMINDERS_ENABLED] ?: true,
            mindfulPauseEnabled = prefs[Keys.MINDFUL_PAUSE_ENABLED] ?: true,
            bedtimeEnabled = prefs[Keys.BEDTIME_ENABLED] ?: false,
            bedtimeStartMin = prefs[Keys.BEDTIME_START_MIN] ?: (23 * 60),
            bedtimeEndMin = prefs[Keys.BEDTIME_END_MIN] ?: (7 * 60),
            bedtimeDndEnabled = prefs[Keys.BEDTIME_DND_ENABLED] ?: false,
            dailyFocusGoalMinutes = prefs[Keys.DAILY_FOCUS_GOAL_MIN] ?: 90L,
            dailyScreenTimeGoalMinutes = prefs[Keys.DAILY_SCREEN_TIME_GOAL_MIN] ?: 180L,
            activeProfile = FocusProfile.fromRaw(prefs[Keys.ACTIVE_PROFILE]),
            focusCompletedMinutesToday = focusToday,
            focusCompletedDateKey = storedDate,
            focusStreakDays = prefs[Keys.FOCUS_STREAK_DAYS] ?: 0L,
            deviceId = prefs[Keys.DEVICE_ID] ?: "",
            lastKnownWallMs = prefs[Keys.LAST_WALL_MS] ?: 0L,
            lastKnownElapsedMs = prefs[Keys.LAST_ELAPSED_MS] ?: 0L,
            onboardingDismissed = prefs[Keys.ONBOARDING_DISMISSED] ?: false,
            remoteDeviceLocked = prefs[Keys.REMOTE_DEVICE_LOCKED] ?: false,
            bedtimeDndApplied = prefs[Keys.BEDTIME_DND_APPLIED] ?: false,
            previousDndFilter = prefs[Keys.PREVIOUS_DND_FILTER] ?: -1,
            tamperGuardEnabled = prefs[Keys.TAMPER_GUARD_ENABLED] ?: true,
            activeHouseholdId = prefs[Keys.ACTIVE_HOUSEHOLD_ID] ?: "",
            activeHouseholdName = prefs[Keys.ACTIVE_HOUSEHOLD_NAME] ?: "",
            deviceRole = prefs[Keys.DEVICE_ROLE] ?: "PRIMARY",
            remoteLockSourceRole = prefs[Keys.REMOTE_LOCK_SOURCE_ROLE] ?: "",
            migratedToHousehold = prefs[Keys.MIGRATED_TO_HOUSEHOLD] ?: false,
            lastSyncedAppsHash = prefs[Keys.LAST_SYNCED_APPS_HASH] ?: "",
            lastUploadedPerAppDateKey = prefs[Keys.LAST_UPLOADED_PER_APP_DATE] ?: "",
            lastUploadedPerAppJson = prefs[Keys.LAST_UPLOADED_PER_APP_JSON] ?: "",
            dismissedPermBannerSignature = prefs[Keys.DISMISSED_PERM_BANNER_SIG] ?: "",
            externalTimeEnabled = prefs[Keys.EXTERNAL_TIME_ENABLED] ?: false,
            externalApplyOnSourceDevice = prefs[Keys.EXTERNAL_APPLY_ON_SOURCE] ?: false
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.focusSyncDataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val newId = "dev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        context.focusSyncDataStore.edit { it[Keys.DEVICE_ID] = newId }
        return newId
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.focusSyncDataStore.edit { it[Keys.LANGUAGE] = language.name }
        runCatching {
            context.applicationContext
                .getSharedPreferences(FAST_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(FAST_KEY_IS_FA, language == AppLanguage.FA)
                .apply()
        }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.focusSyncDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setOfflinePolicy(policy: OfflinePolicy) {
        context.focusSyncDataStore.edit { it[Keys.OFFLINE_POLICY] = policy.name }
    }

    suspend fun setBatteryProfile(profile: BatteryProfile) {
        val mapped = profile.toPerformanceMode()
        context.focusSyncDataStore.edit {
            it[Keys.BATTERY_PROFILE] = profile.name
            it[Keys.PERFORMANCE_MODE] = mapped.name
            it[Keys.PERF_MANUAL_OVERRIDE] = true
        }
    }

    suspend fun setPerformanceMode(mode: PerformanceMode, manualOverride: Boolean = true) {
        context.focusSyncDataStore.edit {
            it[Keys.PERFORMANCE_MODE] = mode.name
            it[Keys.BATTERY_PROFILE] = BatteryProfile.fromPerformanceMode(mode).name
            it[Keys.PERF_MANUAL_OVERRIDE] = manualOverride
        }
    }

    suspend fun clearPerfManualOverride() {
        context.focusSyncDataStore.edit {
            it[Keys.PERF_MANUAL_OVERRIDE] = false
        }
    }

    suspend fun setPerfAutoConsent(granted: Boolean) {
        context.focusSyncDataStore.edit {
            it[Keys.PERF_AUTO_CONSENT] = granted
        }
    }

    suspend fun setPerfBatteryRules(
        enabled: Boolean,
        optimizedThresholdPct: Int,
        ultraThresholdPct: Int,
        chargingModeEnabled: Boolean,
        chargingMode: PerformanceMode,
    ) {
        val safeOpt = optimizedThresholdPct.coerceIn(10, 60)
        val safeUltra = ultraThresholdPct.coerceIn(5, safeOpt)
        context.focusSyncDataStore.edit {
            it[Keys.PERF_BATTERY_RULES_ENABLED] = enabled
            it[Keys.PERF_OPTIMIZED_THRESHOLD_PCT] = safeOpt
            it[Keys.PERF_ULTRA_THRESHOLD_PCT] = safeUltra
            it[Keys.PERF_CHARGING_MODE_ENABLED] = chargingModeEnabled
            it[Keys.PERF_CHARGING_MODE] = chargingMode.name
        }
    }

    suspend fun setPerfSchedule(
        enabled: Boolean,
        dayStartMin: Int,
        nightStartMin: Int,
        dayMode: PerformanceMode,
        nightMode: PerformanceMode,
    ) {
        context.focusSyncDataStore.edit {
            it[Keys.PERF_SCHEDULE_ENABLED] = enabled
            it[Keys.PERF_DAY_START_MIN] = dayStartMin.coerceIn(0, PerformanceAutomationSettings.MINUTES_PER_DAY - 1)
            it[Keys.PERF_NIGHT_START_MIN] = nightStartMin.coerceIn(0, PerformanceAutomationSettings.MINUTES_PER_DAY - 1)
            it[Keys.PERF_DAY_MODE] = dayMode.name
            it[Keys.PERF_NIGHT_MODE] = nightMode.name
        }
    }

    suspend fun resetPerformanceSettingsToDefaults() {
        val defaults = PerformanceAutomationSettings.defaults()
        context.focusSyncDataStore.edit {
            it[Keys.PERFORMANCE_MODE] = defaults.selectedMode.name
            it[Keys.BATTERY_PROFILE] = BatteryProfile.fromPerformanceMode(defaults.selectedMode).name
            it[Keys.PERF_MANUAL_OVERRIDE] = defaults.manualOverrideActive
            it[Keys.PERF_AUTO_CONSENT] = defaults.autoRulesConsentGranted
            it[Keys.PERF_BATTERY_RULES_ENABLED] = defaults.batteryRulesEnabled
            it[Keys.PERF_OPTIMIZED_THRESHOLD_PCT] = defaults.optimizedThresholdPct
            it[Keys.PERF_ULTRA_THRESHOLD_PCT] = defaults.ultraThresholdPct
            it[Keys.PERF_CHARGING_MODE_ENABLED] = defaults.chargingModeEnabled
            it[Keys.PERF_CHARGING_MODE] = defaults.chargingMode.name
            it[Keys.PERF_SCHEDULE_ENABLED] = defaults.scheduleEnabled
            it[Keys.PERF_DAY_START_MIN] = defaults.dayStartMin
            it[Keys.PERF_NIGHT_START_MIN] = defaults.nightStartMin
            it[Keys.PERF_DAY_MODE] = defaults.dayMode.name
            it[Keys.PERF_NIGHT_MODE] = defaults.nightMode.name
        }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setHapticIntensity(intensity: com.example.ui.haptics.HapticIntensity) {
        context.focusSyncDataStore.edit { it[Keys.HAPTIC_INTENSITY] = intensity.name }
    }

    suspend fun setHapticsInteractive(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.HAPTICS_INTERACTIVE] = enabled }
    }

    suspend fun setHapticsOutcome(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.HAPTICS_OUTCOME] = enabled }
    }

    suspend fun setHapticsSharedTime(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.HAPTICS_SHARED_TIME] = enabled }
    }

    suspend fun setHapticsSync(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.HAPTICS_SYNC] = enabled }
    }

    suspend fun setMotionTierPreference(pref: com.example.ui.theme.MotionTierPreference) {
        context.focusSyncDataStore.edit { it[Keys.MOTION_TIER_PREF] = pref.name }
    }

    suspend fun setBlurEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.BLUR_ENABLED] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setBreakRemindersEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.BREAK_REMINDERS_ENABLED] = enabled }
    }

    suspend fun setMindfulPauseEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.MINDFUL_PAUSE_ENABLED] = enabled }
    }

    suspend fun setBedtimeConfig(
        enabled: Boolean,
        startMin: Int,
        endMin: Int,
        dndEnabled: Boolean
    ) {
        context.focusSyncDataStore.edit {
            it[Keys.BEDTIME_ENABLED] = enabled
            it[Keys.BEDTIME_START_MIN] = startMin.coerceIn(0, 1439)
            it[Keys.BEDTIME_END_MIN] = endMin.coerceIn(0, 1439)
            it[Keys.BEDTIME_DND_ENABLED] = dndEnabled
        }
    }

    suspend fun setDailyFocusGoalMinutes(minutes: Long) {
        context.focusSyncDataStore.edit { it[Keys.DAILY_FOCUS_GOAL_MIN] = minutes.coerceIn(15L, 480L) }
    }

    suspend fun setDailyScreenTimeGoalMinutes(minutes: Long) {
        context.focusSyncDataStore.edit { it[Keys.DAILY_SCREEN_TIME_GOAL_MIN] = minutes.coerceIn(30L, 720L) }
    }

    suspend fun setActiveProfile(profile: FocusProfile) {
        context.focusSyncDataStore.edit { it[Keys.ACTIVE_PROFILE] = profile.name }
    }

    suspend fun recordCompletedFocusMinutes(addedMinutes: Long) {
        val safeAdd = addedMinutes.coerceAtLeast(0L)
        if (safeAdd == 0L) return
        val todayKey = currentDateKey()
        val yesterdayKey = yesterdayDateKey()
        context.focusSyncDataStore.edit { prefs ->
            val prevDate = prefs[Keys.FOCUS_COMPLETED_DATE_KEY] ?: ""
            val prevToday = if (prevDate == todayKey) prefs[Keys.FOCUS_COMPLETED_TODAY_MIN] ?: 0L else 0L
            val newToday = prevToday + safeAdd
            prefs[Keys.FOCUS_COMPLETED_DATE_KEY] = todayKey
            prefs[Keys.FOCUS_COMPLETED_TODAY_MIN] = newToday
            when (prevDate) {
                todayKey -> Unit
                yesterdayKey -> prefs[Keys.FOCUS_STREAK_DAYS] = (prefs[Keys.FOCUS_STREAK_DAYS] ?: 0L) + 1L
                else -> prefs[Keys.FOCUS_STREAK_DAYS] = 1L
            }
        }
    }

    suspend fun setOnboardingDismissed(dismissed: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.ONBOARDING_DISMISSED] = dismissed }
    }

    suspend fun setDismissedPermBannerSignature(signature: String) {
        context.focusSyncDataStore.edit { it[Keys.DISMISSED_PERM_BANNER_SIG] = signature }
    }

    suspend fun setExternalTimeEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.EXTERNAL_TIME_ENABLED] = enabled }
    }

    suspend fun setExternalApplyOnSourceDevice(enabled: Boolean) {
        context.focusSyncDataStore.edit { it[Keys.EXTERNAL_APPLY_ON_SOURCE] = enabled }
    }

    suspend fun recordClockAnchor(wallMs: Long, elapsedMs: Long) {
        context.focusSyncDataStore.edit {
            it[Keys.LAST_WALL_MS] = wallMs
            it[Keys.LAST_ELAPSED_MS] = elapsedMs
        }
    }

    suspend fun setRemoteDeviceLocked(locked: Boolean) {
        context.focusSyncDataStore.edit {
            it[Keys.REMOTE_DEVICE_LOCKED] = locked
        }
    }

    suspend fun setBedtimeDndState(applied: Boolean, previousFilter: Int) {
        context.focusSyncDataStore.edit {
            it[Keys.BEDTIME_DND_APPLIED] = applied
            it[Keys.PREVIOUS_DND_FILTER] = previousFilter
        }
    }

    suspend fun setTamperGuardEnabled(enabled: Boolean) {
        context.focusSyncDataStore.edit {
            it[Keys.TAMPER_GUARD_ENABLED] = enabled
        }
    }

    suspend fun setHouseholdState(
        householdId: String,
        householdName: String,
        deviceRole: String
    ) {
        context.focusSyncDataStore.edit {
            it[Keys.ACTIVE_HOUSEHOLD_ID] = householdId
            it[Keys.ACTIVE_HOUSEHOLD_NAME] = householdName
            it[Keys.DEVICE_ROLE] = deviceRole
        }
    }

    suspend fun setRemoteLockState(locked: Boolean, sourceRole: String = "") {
        context.focusSyncDataStore.edit {
            it[Keys.REMOTE_DEVICE_LOCKED] = locked
            it[Keys.REMOTE_LOCK_SOURCE_ROLE] = if (locked) sourceRole else ""
        }
    }

    suspend fun setMigratedToHousehold(migrated: Boolean) {
        context.focusSyncDataStore.edit {
            it[Keys.MIGRATED_TO_HOUSEHOLD] = migrated
        }
    }

    suspend fun setLastSyncedAppsHash(hash: String) {
        context.focusSyncDataStore.edit {
            it[Keys.LAST_SYNCED_APPS_HASH] = hash
        }
    }

    suspend fun setLastUploadedPerAppUsage(dateKey: String, json: String) {
        context.focusSyncDataStore.edit {
            it[Keys.LAST_UPLOADED_PER_APP_DATE] = dateKey
            it[Keys.LAST_UPLOADED_PER_APP_JSON] = json
        }
    }

    private fun currentDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun yesterdayDateKey(): String {
        val cal = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    companion object {
        private const val FAST_CACHE_PREFS = "focus_fast_cache"
        private const val FAST_KEY_IS_FA = "is_fa"

        fun readCachedIsFa(context: Context): Boolean {
            return runCatching {
                context.applicationContext
                    .getSharedPreferences(FAST_CACHE_PREFS, Context.MODE_PRIVATE)
                    .getBoolean(FAST_KEY_IS_FA, true)
            }.getOrDefault(true)
        }
    }
}
