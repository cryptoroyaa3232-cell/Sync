package com.example.enforcement

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LimitTimersStore
import com.example.data.local.LocalLanStore
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalUsageSnapshotEntity
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.BlockReason
import com.example.data.model.DeviceMode
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.FocusSessionStatus
import com.example.data.model.LocalAppUsageSummary
import com.example.data.remote.FocusSyncRepository
import com.example.domain.PerformanceMode
import com.example.domain.PerformanceModeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Calendar

/**
 * Battery-conscious Foreground Service that enforces app limits, launch limits, cooldowns,
 * schedules, focus sessions, bedtime mode (with DND), remote device locks, break reminders,
 * and pre-limit notifications in real time while the screen is interactive.
 */
class AppBlockingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var usageMonitor: UsageMonitor
    private lateinit var db: FocusSyncDatabase
    private lateinit var prefsStore: LocalPreferencesStore
    private lateinit var lanStore: LocalLanStore
    private lateinit var quotaStore: ExtensionQuotaStore
    private lateinit var limitTimersStore: LimitTimersStore
    private lateinit var networkMonitor: NetworkMonitor

    private var monitorJob: Job? = null
    private lateinit var crossDeviceAgent: BackgroundCrossDeviceAgent
    private var homeLaunchers: Set<String> = emptySet()

    private var activeTrackedPackage: String? = null
    private var activeSessionStartMs: Long = 0L
    private var lastLaunchedShieldPkg: String? = null
    private var lastLaunchedShieldMs: Long = 0L

    private var cachedTodaySummary: LocalAppUsageSummary? = null
    private var cachedWeeklyPerApp: Map<String, Long> = emptyMap()
    private var cachedExits: Map<String, Long> = emptyMap()
    private var lastUsageScanMs: Long = 0L
    private var lastWeeklyScanMs: Long = 0L
    private var lastNotificationUpdateMs: Long = 0L
    private var lastNotifText: String = ""
    private var lastPerfResolveMs: Long = 0L

    @Volatile
    private var isScreenOn: Boolean = true

    @Volatile
    private var activePerfConfig: PerformanceModeConfig = PerformanceMode.DEFAULT.toConfig()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    val closingPkg = activeTrackedPackage
                    if (!closingPkg.isNullOrBlank()) {
                        val now = System.currentTimeMillis()
                        serviceScope.launch { quotaStore.recordAppClosed(closingPkg, now) }
                    }
                    activeTrackedPackage = null
                    activeSessionStartMs = 0L
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenOn = true
                    serviceScope.launch { runEnforcementTick(forceUsageRefresh = true) }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        usageMonitor = UsageMonitor(applicationContext)
        db = FocusSyncDatabase.getInstance(applicationContext)
        prefsStore = LocalPreferencesStore(applicationContext)
        lanStore = LocalLanStore(applicationContext)
        quotaStore = ExtensionQuotaStore(applicationContext)
        limitTimersStore = LimitTimersStore(applicationContext)
        networkMonitor = NetworkMonitor(applicationContext)
        homeLaunchers = usageMonitor.getHomeLauncherPackages()
        isScreenOn = usageMonitor.isScreenInteractive()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        crossDeviceAgent = BackgroundCrossDeviceAgent(
            context = applicationContext,
            scope = serviceScope,
            db = db,
            prefsStore = prefsStore,
            isScreenOnProvider = { isScreenOn },
            todayUsageMinutesProvider = { cachedTodaySummary?.totalMinutesToday ?: 0L },
            onRefreshEnforcement = {
                serviceScope.launch { runCatching { runEnforcementTick(forceUsageRefresh = false) } }
            }
        )
        crossDeviceAgent.start()

        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!usageMonitor.hasUsageStatsPermission()) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForegroundSafe("Focus", "محافظت فعال است")

        if (intent?.action == ACTION_REFRESH_NOW) {
            serviceScope.launch { runEnforcementTick(forceUsageRefresh = true) }
        }

        if (monitorJob?.isActive != true) {
            monitorJob = serviceScope.launch {
                runEnforcementTick(forceUsageRefresh = true)
                while (isActive) {
                    if (isScreenOn) {
                        runCatching { runEnforcementTick(forceUsageRefresh = false) }
                            .onFailure { Log.w(TAG, "Enforcement tick failed", it) }
                        val cfg = activePerfConfig
                        val interval = if (FocusAccessibilityService.isConnected.value) {
                            cfg.pollWithA11yMs
                        } else {
                            cfg.pollNoA11yMs
                        }
                        delay(interval)
                    } else {
                        delay(activePerfConfig.screenOffIdleMs)
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        monitorJob?.cancel()
        if (::crossDeviceAgent.isInitialized) crossDeviceAgent.stop()
        runCatching { unregisterReceiver(screenReceiver) }
        networkMonitor.unregister()
        serviceScope.cancel()
    }

    private fun startAsForegroundSafe(title: String, body: String) {
        val notification = NotificationHelper.buildProtectionNotification(this, title, body)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.ID_PROTECTION_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NotificationHelper.ID_PROTECTION_SERVICE, notification)
            }
        }.onFailure {
            Log.w(TAG, "Could not elevate to foreground service", it)
            stopSelf()
        }
    }

    private suspend fun runEnforcementTick(forceUsageRefresh: Boolean) {
        if (!usageMonitor.hasUsageStatsPermission()) {
            stopSelf()
            return
        }

        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dayBitIndex = cal.get(Calendar.DAY_OF_WEEK) - 1
        val dateKey = ExtensionQuotaManager.currentDateKey(now)
        val prefs = prefsStore.preferencesFlow.first()
        val isFa = prefs.language == AppLanguage.FA
        val perfConfig = if (forceUsageRefresh || lastPerfResolveMs == 0L || (now - lastPerfResolveMs) >= 60_000L) {
            DeviceTelemetryHelper.resolvePerformanceState(
                context = applicationContext,
                prefs = prefs,
                isSystemPowerSave = usageMonitor.isSystemPowerSaveMode(),
                minuteOfDay = minuteOfDay,
            ).config.also {
                activePerfConfig = it
                lastPerfResolveMs = now
            }
        } else {
            activePerfConfig
        }
        val familyCfg = lanStore.getSnapshot()
        if (!AntiCheatGuard.shouldEnforceOnThisDevice(familyCfg.deviceMode, allowSelfEnforce = familyCfg.enforceSharedLocksOnSelf)) {
            updateProtectionNotification(
                isFa = isFa,
                isDeviceLocked = false,
                isBedtimeNow = false,
                activeFocusTitle = null,
                focusRemainingSec = 0L,
                now = now
            )
            return
        }

        // 1. Check Bedtime window & sync real Android DND state
        val isBedtimeNow = OfflineEnforcementEngine.isInBedtimeWindow(
            bedtimeEnabled = prefs.bedtimeEnabled,
            startMin = prefs.bedtimeStartMin,
            endMin = prefs.bedtimeEndMin,
            nowMinuteOfDay = minuteOfDay
        )
        DndController.syncBedtimeDnd(applicationContext, isBedtimeNow)

        // 2. Load active focus session & auto-complete if expired
        val allFocusSessions = db.focusSessionDao().observeAll().first()
        val activeFocusEntity = allFocusSessions.firstOrNull {
            it.status == FocusSessionStatus.ACTIVE.name
        }
        val activeFocus = if (activeFocusEntity != null) {
            if (activeFocusEntity.endsAtEpochMs in 1L..now) {
                db.focusSessionDao().upsert(
                    activeFocusEntity.copy(
                        status = FocusSessionStatus.COMPLETED.name,
                        remainingSeconds = 0L,
                        pendingSync = true,
                        updatedAtEpochMs = now
                    )
                )
                prefsStore.recordCompletedFocusMinutes(activeFocusEntity.durationMinutes)
                if (prefs.notificationsEnabled) {
                    NotificationHelper.showAlert(
                        context = applicationContext,
                        channelId = NotificationHelper.CHANNEL_FOCUS,
                        notificationId = NotificationHelper.ID_FOCUS_DONE,
                        title = if (isFa) "جلسه تمرکز به پایان رسید" else "Focus session complete",
                        body = if (isFa) "محدودیت‌های تمرکز برداشته شدند." else "Focus blocks have been lifted."
                    )
                }
                null
            } else {
                activeFocusEntity.toFocusSession()
            }
        } else null

        // 3. Update ongoing protection notification text (throttled to avoid churn)
        updateProtectionNotification(
            isFa = isFa,
            isDeviceLocked = prefs.remoteDeviceLocked,
            isBedtimeNow = isBedtimeNow,
            activeFocusTitle = activeFocus?.title,
            focusRemainingSec = activeFocus?.let { ((it.endsAtEpochMs - now) / 1000L).coerceAtLeast(0L) } ?: 0L,
            now = now
        )

        // 4. Detect current foreground package using a short lookback in the hot loop
        val recentFg = usageMonitor.getCurrentForegroundPackage(
            lookbackMs = if (activeTrackedPackage == null) 10 * 60_000L else 90_000L
        )
        val foregroundPkg = recentFg ?: activeTrackedPackage ?: usageMonitor.getCurrentForegroundPackage() ?: return
        if (foregroundPkg != activeTrackedPackage) {
            val prevPkg = activeTrackedPackage
            if (!prevPkg.isNullOrBlank() && prevPkg != packageName && !isSystemSafePackage(prevPkg)) {
                quotaStore.recordAppClosed(prevPkg, now)
            }
            activeTrackedPackage = foregroundPkg
            activeSessionStartMs = now
            if (foregroundPkg != lastLaunchedShieldPkg) {
                lastLaunchedShieldMs = 0L
            }
        }

        val isSafeFg = isSystemSafePackage(foregroundPkg)

        // 5. Refresh heavy UsageStats/UsageEvents summaries only when needed (skip while actively using Focus itself)
        val shouldScanUsage = forceUsageRefresh ||
            cachedTodaySummary == null ||
            (!isSafeFg && (now - lastUsageScanMs) >= perfConfig.usageScanIntervalMs)
        if (shouldScanUsage) {
            val summary = usageMonitor.queryTodayUsageSummary(includePreviousWeek = false)
            cachedTodaySummary = summary
            cachedExits = usageMonitor.getRecentAppExitTimestamps()
            lastUsageScanMs = now
            saveUsageSnapshot(dateKey, summary, now)
        }
        if (forceUsageRefresh || cachedWeeklyPerApp.isEmpty() || (!isSafeFg && (now - lastWeeklyScanMs) >= perfConfig.weeklyScanIntervalMs)) {
            cachedWeeklyPerApp = usageMonitor.getLast7DaysPerAppMinutes(cachedTodaySummary?.perAppMinutes.orEmpty())
            lastWeeklyScanMs = now
        }

        if (isSafeFg) return

        // 6. Load policy, rule alerts, cached quota, last-closed timestamp, and active extension
        val policies = db.policyDao().observeAll().first().map { it.toAppPolicy() }
        val policy = policies.firstOrNull { it.packageId == foregroundPkg }
        val storedClosedMap = quotaStore.getLastAppClosedMap()
        val lastClosedMs = maxOf(storedClosedMap[foregroundPkg] ?: 0L, cachedExits[foregroundPkg] ?: 0L)
        val extensionState = quotaStore.getState()
        val activeExt = extensionState.activeExtensionFor(foregroundPkg, now, dateKey)
        val cachedQuota = db.quotaDao().getByKey("${dateKey}_$foregroundPkg")
        val todayMinutes = cachedTodaySummary?.perAppMinutes?.get(foregroundPkg) ?: 0L
        val sessionMinutes = if (activeSessionStartMs > 0L) ((now - activeSessionStartMs) / 60_000L).coerceAtLeast(0L) else 0L
        val unscannedStart = maxOf(activeSessionStartMs, lastUsageScanMs)
        val unscannedSessionMinutes = if (activeSessionStartMs > 0L && now > unscannedStart) {
            ((now - unscannedStart) / 60_000L).coerceAtLeast(0L)
        } else 0L
        val liveTodayMinutes = todayMinutes + unscannedSessionMinutes
        val todayLaunches = cachedTodaySummary?.perAppLaunches?.get(foregroundPkg) ?: 0L
        val weeklyMinutes = maxOf(cachedWeeklyPerApp[foregroundPkg] ?: 0L, liveTodayMinutes)

        val evaluation = OfflineEnforcementEngine.evaluate(
            packageId = foregroundPkg,
            policy = policy,
            cachedQuota = cachedQuota,
            activeFocus = activeFocus,
            isOnline = networkMonitor.isCurrentlyOnline(),
            offlinePolicy = prefs.offlinePolicy,
            nowEpochMs = now,
            nowMinuteOfDay = minuteOfDay,
            dayBitIndex = dayBitIndex,
            isHoliday = false,
            todayConsumedMinutes = liveTodayMinutes,
            weeklyConsumedMinutes = weeklyMinutes,
            todayLaunches = todayLaunches,
            continuousUseMinutes = sessionMinutes,
            isDeviceLocked = prefs.remoteDeviceLocked,
            isBedtimeActive = isBedtimeNow,
            activeExtensionExpiresAtMs = activeExt?.expiresAtEpochMs ?: 0L,
            lastClosedEpochMs = lastClosedMs,
            currentDeviceId = prefs.deviceId
        )

        // 7. Send approaching-limit (interactive early-extension) & break notifications
        if (!evaluation.isBlocked && policy != null && prefs.notificationsEnabled) {
            maybeSendLimitAlerts(
                policy = policy,
                usedMinutesToday = liveTodayMinutes,
                remainingMinutes = evaluation.remainingMinutes,
                shouldRemindBreak = evaluation.shouldRemindBreak,
                prefsBreakEnabled = prefs.breakRemindersEnabled,
                dateKey = dateKey,
                isFa = isFa
            )
        }

        // 8. If blocked -> show persistent AMOLED lock shield over the blocked app!
        if (evaluation.isBlocked) {
            if (OverlayShieldController.isShowingFor(foregroundPkg)) return
            val debounced = lastLaunchedShieldPkg == foregroundPkg &&
                (now - lastLaunchedShieldMs) < SHIELD_DEBOUNCE_MS
            if (!debounced) {
                lastLaunchedShieldPkg = foregroundPkg
                lastLaunchedShieldMs = now
                val appLabel = resolveAppLabel(foregroundPkg, policy)
                launchBlockShield(
                    packageId = foregroundPkg,
                    appLabel = appLabel,
                    reason = evaluation.reason,
                    cooldownRemainingSeconds = evaluation.cooldownRemainingSeconds,
                    focusEndEpochMs = activeFocus?.endsAtEpochMs ?: 0L,
                    usedMinutesToday = liveTodayMinutes,
                    limitMinutesToday = policy?.dailyLimitMinutes ?: 0L,
                    isStrictLocked = evaluation.isStrictLocked,
                    isFa = isFa
                )
            }
        }
    }

    private suspend fun maybeSendLimitAlerts(
        policy: AppPolicy,
        usedMinutesToday: Long,
        remainingMinutes: Long,
        shouldRemindBreak: Boolean,
        prefsBreakEnabled: Boolean,
        dateKey: String,
        isFa: Boolean
    ) {
        if (remainingMinutes in 1L..15L) {
            val rules = limitTimersStore.rulesFlow.first()
            val thresholds = rules
                .firstOrNull { policy.packageId in it.packageIds }
                ?.alertMinutesBefore
                ?.ifEmpty { listOf(1, 5, 10) }
                ?: listOf(1, 5, 10)
            val matched = thresholds.sorted().firstOrNull { remainingMinutes <= it }
            if (matched != null) {
                val alertKey = "${dateKey}_limit_${policy.packageId}_$matched"
                if (!quotaStore.hasSentAlert(alertKey)) {
                    quotaStore.markAlertSent(alertKey, dateKey)
                    val appLabel = resolveAppLabel(policy.packageId, policy)
                    NotificationHelper.showPreLimitNotification(
                        context = applicationContext,
                        notificationId = 5000 + (policy.packageId.hashCode() and 0x3FF),
                        packageId = policy.packageId,
                        appLabel = appLabel,
                        remainingMinutes = remainingMinutes,
                        usedMinutesToday = usedMinutesToday,
                        limitMinutesToday = policy.dailyLimitMinutes,
                        isStrictLocked = policy.strictLocked,
                        isFa = isFa
                    )
                }
            }
        }
        if (shouldRemindBreak && prefsBreakEnabled) {
            val breakBucket = (System.currentTimeMillis() / (20 * 60_000L))
            val alertKey = "${dateKey}_break_${policy.packageId}_$breakBucket"
            if (!quotaStore.hasSentAlert(alertKey)) {
                quotaStore.markAlertSent(alertKey, dateKey)
                NotificationHelper.showAlert(
                    context = applicationContext,
                    channelId = NotificationHelper.CHANNEL_QUOTA,
                    notificationId = 6000 + (policy.packageId.hashCode() and 0x3FF),
                    title = if (isFa) "زمان یک استراحت کوتاه" else "Time for a quick break",
                    body = if (isFa) "مدتی است از ${policy.appLabel} استفاده می‌کنید. کمی استراحت کنید." else "You have been using ${policy.appLabel} continuously. Rest your eyes for a few minutes."
                )
            }
        }
    }

    private fun launchBlockShield(
        packageId: String,
        appLabel: String,
        reason: BlockReason,
        cooldownRemainingSeconds: Long,
        focusEndEpochMs: Long,
        usedMinutesToday: Long,
        limitMinutesToday: Long,
        isStrictLocked: Boolean,
        isFa: Boolean
    ) {
        val shownOverlay = OverlayShieldController.show(
            context = applicationContext,
            packageId = packageId,
            appLabel = appLabel,
            reason = reason,
            isStrictLocked = isStrictLocked,
            isFa = isFa,
            cooldownRemainingSeconds = cooldownRemainingSeconds,
            focusEndEpochMs = focusEndEpochMs,
            usedMinutesToday = usedMinutesToday,
            limitMinutesToday = limitMinutesToday,
            onGoHome = {
                val home = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { startActivity(home) }
            }
        )
        if (shownOverlay) return

        val intent = Intent(this, BlockShieldActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(BlockShieldActivity.EXTRA_PACKAGE_ID, packageId)
            putExtra(BlockShieldActivity.EXTRA_APP_LABEL, appLabel)
            putExtra(BlockShieldActivity.EXTRA_BLOCK_REASON, reason.name)
            putExtra(BlockShieldActivity.EXTRA_COOLDOWN_SECONDS, cooldownRemainingSeconds)
            putExtra(BlockShieldActivity.EXTRA_FOCUS_END_MS, focusEndEpochMs)
            putExtra(BlockShieldActivity.EXTRA_USED_MINUTES, usedMinutesToday)
            putExtra(BlockShieldActivity.EXTRA_LIMIT_MINUTES, limitMinutesToday)
            putExtra(BlockShieldActivity.EXTRA_STRICT_LOCKED, isStrictLocked)
        }
        val started = runCatching { startActivity(intent) }.isSuccess
        if (!started) {
            Log.w(TAG, "Unable to launch BlockShieldActivity from background; showing high-priority shield alert")
            NotificationHelper.showShieldFallbackNotification(
                context = applicationContext,
                packageId = packageId,
                appLabel = appLabel,
                reason = reason,
                isStrictLocked = isStrictLocked,
                isFa = isFa,
                usedMinutesToday = usedMinutesToday,
                limitMinutesToday = limitMinutesToday
            )
        }
    }

    private fun resolveAppLabel(packageId: String, policy: AppPolicy?): String {
        if (policy != null && policy.appLabel.isNotBlank()) return policy.appLabel
        return runCatching {
            val ai = packageManager.getApplicationInfo(packageId, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(packageId.substringAfterLast('.'))
    }

    private fun isSystemSafePackage(pkg: String): Boolean {
        if (pkg.isBlank() || pkg == packageName) return true
        if (pkg in homeLaunchers) return true
        return pkg in SYSTEM_SAFE_PACKAGES
    }

    private suspend fun saveUsageSnapshot(dateKey: String, summary: LocalAppUsageSummary, now: Long) {
        runCatching {
            val perAppJson = JSONObject().apply {
                summary.perAppMinutes.forEach { (k, v) -> put(k, v) }
            }.toString()
            db.usageSnapshotDao().upsert(
                LocalUsageSnapshotEntity(
                    dateKey = dateKey,
                    totalMinutes = summary.totalMinutesToday,
                    perAppMinutesJson = perAppJson,
                    hourlyMinutesCsv = summary.hourlyMinutes.joinToString(","),
                    breakAdherencePct = 100,
                    updatedAtEpochMs = now
                )
            )
        }
    }

    private fun updateProtectionNotification(
        isFa: Boolean,
        isDeviceLocked: Boolean,
        isBedtimeNow: Boolean,
        activeFocusTitle: String?,
        focusRemainingSec: Long,
        now: Long
    ) {
        val text = when {
            isDeviceLocked -> if (isFa) "دستگاه از راه دور قفل شده است" else "Device remotely locked"
            activeFocusTitle != null -> {
                val mins = (focusRemainingSec / 60L).coerceAtLeast(0L)
                val secs = (focusRemainingSec % 60L).coerceAtLeast(0L)
                if (isFa) "تمرکز فعال: $activeFocusTitle (%02d:%02d)".format(mins, secs)
                else "Focus active: $activeFocusTitle (%02d:%02d)".format(mins, secs)
            }
            isBedtimeNow -> if (isFa) "حالت خواب فعال است" else "Bedtime mode active"
            else -> if (isFa) "محدودیت‌ها در پس‌زمینه فعال هستند" else "App limits active in background"
        }
        val title = if (isFa) "محافظت فعال Focus" else "Focus protection active"
        if (text != lastNotifText && (now - lastNotificationUpdateMs) >= 10_000L) {
            lastNotifText = text
            lastNotificationUpdateMs = now
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching {
                nm.notify(
                    NotificationHelper.ID_PROTECTION_SERVICE,
                    NotificationHelper.buildProtectionNotification(this, title, text)
                )
            }
        }
    }

    companion object {
        private const val TAG = "AppBlockingService"
        private const val ACTION_STOP = "com.example.focussync.STOP_MONITOR"
        private const val ACTION_REFRESH_NOW = "com.example.focussync.REFRESH_MONITOR"
        private const val SHIELD_DEBOUNCE_MS = 1_400L

        private val SYSTEM_SAFE_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "android",
            "com.android.incallui",
            "com.google.android.dialer",
            "com.samsung.android.incallui"
        )

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun startIfPermitted(context: Context): Boolean {
            val appContext = context.applicationContext
            if (!UsageMonitor(appContext).hasUsageStatsPermission()) return false
            val intent = Intent(appContext, AppBlockingService::class.java)
            return runCatching {
                ContextCompat.startForegroundService(appContext, intent)
                true
            }.getOrDefault(false)
        }

        fun refreshIfRunning(context: Context) {
            if (!_isRunning.value) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, AppBlockingService::class.java).apply {
                action = ACTION_REFRESH_NOW
            }
            runCatching { appContext.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, AppBlockingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.applicationContext.stopService(intent) }
        }
    }
}
