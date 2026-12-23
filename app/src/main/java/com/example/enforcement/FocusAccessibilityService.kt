package com.example.enforcement

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import com.example.data.local.AppPreferences
import com.example.data.local.CachedQuotaEntity
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalTamperEntity
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.BlockReason
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Event-driven AccessibilityService providing sub-100ms instant app blocking,
 * immediate `GLOBAL_ACTION_HOME` eviction, and optional anti-tamper Settings protection
 * while a strict lock, strict Focus session, or remote device lock is active.
 *
 * Uses strictly in-memory cached policies and quotas so [onAccessibilityEvent] performs
 * zero disk I/O on the main thread. Never collects or stores typed text or personal messages.
 */
class FocusAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var usageMonitor: UsageMonitor
    private lateinit var db: FocusSyncDatabase
    private lateinit var prefsStore: LocalPreferencesStore
    private lateinit var quotaStore: ExtensionQuotaStore
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var lanStore: com.example.data.local.LocalLanStore

    @Volatile private var cachedPrefs: AppPreferences = AppPreferences()
    @Volatile private var cachedFamilyConfig: com.example.data.local.LocalFamilyConfig = com.example.data.local.LocalFamilyConfig()
    @Volatile private var cachedPolicies: Map<String, AppPolicy> = emptyMap()
    @Volatile private var cachedActiveFocus: FocusSession? = null
    @Volatile private var cachedQuotas: Map<String, CachedQuotaEntity> = emptyMap()
    @Volatile private var cachedExtensionState: ExtensionQuotaState = ExtensionQuotaState()
    @Volatile private var cachedTodayMinutes: Map<String, Long> = emptyMap()
    @Volatile private var cachedTodayLaunches: Map<String, Long> = emptyMap()
    @Volatile private var cachedWeeklyMinutes: Map<String, Long> = emptyMap()
    @Volatile private var cachedLastClosed: Map<String, Long> = emptyMap()
    @Volatile private var homeLaunchers: Set<String> = emptySet()

    @Volatile private var lastUsageRefreshMs: Long = 0L
    @Volatile private var lastWeeklyRefreshMs: Long = 0L
    @Volatile private var lastBlockedPkg: String = ""
    @Volatile private var lastBlockedMs: Long = 0L
    @Volatile private var lastTamperAlertMs: Long = 0L
    @Volatile private var activeForegroundPkg: String? = null
    @Volatile private var lastCheckedPkg: String = ""
    @Volatile private var lastCheckedMs: Long = 0L
    @Volatile private var isScreenInteractive: Boolean = true
    private var receiverRegistered: Boolean = false
    private val currentDateKeyFlow = MutableStateFlow(ExtensionQuotaManager.currentDateKey())

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenInteractive = false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    currentDateKeyFlow.value = ExtensionQuotaManager.currentDateKey()
                    if (System.currentTimeMillis() - lastUsageRefreshMs >= 10_000L) {
                        refreshUsageCachesAsync()
                    }
                }
                Intent.ACTION_DATE_CHANGED -> {
                    currentDateKeyFlow.value = ExtensionQuotaManager.currentDateKey()
                    refreshUsageCachesAsync()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
        usageMonitor = UsageMonitor(applicationContext)
        db = FocusSyncDatabase.getInstance(applicationContext)
        prefsStore = LocalPreferencesStore(applicationContext)
        quotaStore = ExtensionQuotaStore(applicationContext)
        networkMonitor = NetworkMonitor(applicationContext)
        lanStore = com.example.data.local.LocalLanStore(applicationContext)
        homeLaunchers = usageMonitor.getHomeLauncherPackages()
        isScreenInteractive = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }

        startObservers()
        refreshUsageCachesAsync()
        AppBlockingService.startIfPermitted(applicationContext)
    }

    private fun startObservers() {
        scope.launch {
            prefsStore.preferencesFlow.collectLatest { cachedPrefs = it }
        }
        scope.launch {
            lanStore.configFlow.collectLatest { cachedFamilyConfig = it }
        }
        scope.launch {
            db.policyDao().observeAll().collectLatest { entities ->
                cachedPolicies = entities.associate { it.packageId to it.toAppPolicy() }
            }
        }
        scope.launch {
            db.focusSessionDao().observeAll().collectLatest { sessions ->
                val now = System.currentTimeMillis()
                cachedActiveFocus = sessions
                    .firstOrNull { it.status == FocusSessionStatus.ACTIVE.name && (it.endsAtEpochMs == 0L || it.endsAtEpochMs > now) }
                    ?.toFocusSession()
            }
        }
        scope.launch {
            quotaStore.stateFlow.collectLatest { cachedExtensionState = it }
        }
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            currentDateKeyFlow
                .flatMapLatest { dateKey -> db.quotaDao().observeForDate(dateKey) }
                .collectLatest { entities ->
                    cachedQuotas = entities.associateBy { it.packageId }
                }
        }
        scope.launch {
            runCatching { cachedLastClosed = quotaStore.getLastAppClosedMap() }
            while (true) {
                if (isScreenInteractive) {
                    val todayKey = ExtensionQuotaManager.currentDateKey()
                    if (currentDateKeyFlow.value != todayKey) {
                        currentDateKeyFlow.value = todayKey
                    }
                    if (System.currentTimeMillis() - lastUsageRefreshMs >= USAGE_REFRESH_INTERACTIVE_MS) {
                        refreshUsageCachesAsync()
                    }
                }
                delay(USAGE_CHECK_TICK_MS)
            }
        }
    }

    private fun refreshUsageCachesAsync() {
        val now = System.currentTimeMillis()
        lastUsageRefreshMs = now
        val shouldRefreshWeekly = lastWeeklyRefreshMs == 0L || (now - lastWeeklyRefreshMs) >= WEEKLY_REFRESH_INTERVAL_MS
        scope.launch {
            runCatching {
                val summary = usageMonitor.queryTodayUsageSummary(includePreviousWeek = false)
                cachedTodayMinutes = summary.perAppMinutes
                cachedTodayLaunches = summary.perAppLaunches
                if (shouldRefreshWeekly) {
                    cachedWeeklyMinutes = usageMonitor.getLast7DaysPerAppMinutes(summary.perAppMinutes)
                    lastWeeklyRefreshMs = now
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // In bidirectional smart-sync mode, PARENT devices also enforce shared policies targeting them
        // unless enforceSharedLocksOnSelf is explicitly turned off.
        val famCfg = cachedFamilyConfig
        if (!AntiCheatGuard.shouldEnforceOnThisDevice(famCfg.deviceMode, allowSelfEnforce = famCfg.enforceSharedLocksOnSelf)) return

        val eventPkg = event.packageName?.toString().orEmpty()
        val quickNow = System.currentTimeMillis()
        if (eventPkg.isNotBlank() &&
            eventPkg == lastCheckedPkg &&
            (quickNow - lastCheckedMs) < SAME_PKG_RECHECK_DEBOUNCE_MS
        ) {
            return
        }
        lastCheckedPkg = eventPkg
        lastCheckedMs = quickNow

        // Inspect multi-window / split-screen / floating PiP packages as well as active event window
        val visiblePkgs = linkedSetOf<String>()
        if (eventPkg.isNotBlank()) visiblePkgs.add(eventPkg)
        runCatching {
            val activeWindows = windows
            if (activeWindows != null && activeWindows.size > 1) {
                activeWindows.forEach { win ->
                    win.root?.packageName?.toString()?.takeIf { it.isNotBlank() }?.let { visiblePkgs.add(it) }
                }
            }
        }
        if (visiblePkgs.isEmpty()) return
        if (eventPkg == packageName) {
            val cls = event.className?.toString().orEmpty()
            // Never dismiss the lock shield when BlockShieldActivity itself opens
            if (cls.contains("MainActivity")) {
                OverlayShieldController.dismiss()
            }
            return
        }

        val now = System.currentTimeMillis()
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val prefs = cachedPrefs
        val isFa = prefs.language == AppLanguage.FA

        // 0. Monotonic clock manipulation guard
        val clockFinding = AntiCheatGuard.detectClockManipulation(
            lastWallMs = prefs.lastKnownWallMs,
            lastElapsedMs = prefs.lastKnownElapsedMs,
            nowWallMs = now,
            nowElapsedMs = nowElapsed
        )
        if (clockFinding != null && (now - lastTamperAlertMs >= TAMPER_DEBOUNCE_MS)) {
            lastTamperAlertMs = now
            scope.launch {
                runCatching {
                    db.tamperDao().insert(
                        LocalTamperEntity(
                            eventType = clockFinding.type.name,
                            deviceId = prefs.deviceId.ifBlank { "local" },
                            detail = if (isFa) clockFinding.detailFa else clockFinding.detailEn,
                            severity = clockFinding.severity.name,
                            createdAtEpochMs = now
                        )
                    )
                    lanStore.appendTamperEvent(
                        com.example.data.model.TamperEvent(
                            id = "clk_$now",
                            eventType = clockFinding.type.name,
                            deviceId = prefs.deviceId.ifBlank { "local" },
                            detail = if (isFa) clockFinding.detailFa else clockFinding.detailEn,
                            severity = clockFinding.severity.name
                        )
                    )
                }
            }
        }

        val pkg = eventPkg
        if (pkg in homeLaunchers) {
            recordPreviousCloseIfNeeded(pkg)
            return
        }
        if (pkg == "com.android.systemui" || pkg == "android") return

        // 1. Anti-tamper guard when strict protection, app-wide PIN lock, OR Child mode is active
        val hasStrictProtection = famCfg.deviceMode == com.example.data.model.DeviceMode.CHILD ||
            famCfg.isAppLockEffective ||
            prefs.remoteDeviceLocked ||
            cachedActiveFocus?.strictMode == true ||
            cachedPolicies.values.any { it.enabled && it.strictLocked }

        if (prefs.tamperGuardEnabled && hasStrictProtection && TamperGuardMatcher.isSettingsOrInstallerPackage(pkg)) {
            val visibleTexts = collectVisibleLabels(rootInActiveWindow)
            val appLabel = runCatching {
                packageManager.getApplicationLabel(applicationInfo).toString()
            }.getOrDefault("Focus")
            val tamperReason = TamperGuardMatcher.detectTamperReason(
                packageName = pkg,
                className = event.className?.toString(),
                visibleTexts = visibleTexts,
                appLabel = appLabel,
                appPackageName = packageName
            )
            if (tamperReason != null) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                if (now - lastTamperAlertMs >= TAMPER_DEBOUNCE_MS) {
                    lastTamperAlertMs = now
                    OverlayShieldController.show(
                        context = applicationContext,
                        packageId = pkg,
                        appLabel = appLabel,
                        reason = BlockReason.DEVICE_LOCKED,
                        isStrictLocked = true,
                        isFa = isFa,
                        cooldownRemainingSeconds = 0L,
                        focusEndEpochMs = cachedActiveFocus?.endsAtEpochMs ?: 0L,
                        usedMinutesToday = 0L,
                        limitMinutesToday = 0L,
                        customBanner = if (isFa) "دسترسی به تنظیمات در حالت محافظت والد قفل است" else "Settings blocked during protected lock",
                        onGoHome = { performGlobalAction(GLOBAL_ACTION_HOME) }
                    )
                    scope.launch {
                        runCatching {
                            db.tamperDao().insert(
                                LocalTamperEntity(
                                    eventType = if ("uninstall" in tamperReason) TamperEventType.FORCE_STOP.name else TamperEventType.PERMISSION_REVOKED.name,
                                    deviceId = prefs.deviceId.ifBlank { "local" },
                                    detail = tamperReason,
                                    severity = TamperSeverity.CRITICAL.name,
                                    createdAtEpochMs = now
                                )
                            )
                            lanStore.appendTamperEvent(
                                com.example.data.model.TamperEvent(
                                    id = "tmp_$now",
                                    eventType = if ("uninstall" in tamperReason) TamperEventType.FORCE_STOP.name else TamperEventType.PERMISSION_REVOKED.name,
                                    deviceId = prefs.deviceId.ifBlank { "local" },
                                    detail = tamperReason,
                                    severity = TamperSeverity.CRITICAL.name
                                )
                            )
                        }
                    }
                }
                return
            }
        }

        recordPreviousCloseIfNeeded(pkg)

        // 2. Evaluate ALL visible windows (blocks split-screen & floating PiP bypasses!)
        val candidatePackages = visiblePkgs.filter {
            it != packageName && it !in homeLaunchers && it != "com.android.systemui" && it != "android" && it !in ALWAYS_ALLOWED_SYSTEM_PACKAGES
        }
        if (candidatePackages.isEmpty()) return

        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dayBitIndex = cal.get(Calendar.DAY_OF_WEEK) - 1
        val dateKey = ExtensionQuotaManager.currentDateKey(now)
        val isBedtimeNow = OfflineEnforcementEngine.isInBedtimeWindow(
            bedtimeEnabled = prefs.bedtimeEnabled,
            startMin = prefs.bedtimeStartMin,
            endMin = prefs.bedtimeEndMin,
            nowMinuteOfDay = minuteOfDay
        )
        val activeFocus = cachedActiveFocus?.takeIf { it.endsAtEpochMs == 0L || it.endsAtEpochMs > now }

        var blockedPkg: String? = null
        var blockedEval: com.example.data.model.PolicyEvaluationResult? = null
        for (candidate in candidatePackages) {
            val policy = cachedPolicies[candidate]
            val activeExt = cachedExtensionState.activeExtensionFor(candidate, now, dateKey)
            val todayMin = cachedTodayMinutes[candidate] ?: 0L
            val weeklyMin = maxOf(cachedWeeklyMinutes[candidate] ?: 0L, todayMin)
            val todayLaunches = cachedTodayLaunches[candidate] ?: 0L
            val lastClosedMs = cachedLastClosed[candidate] ?: 0L

            val eval = OfflineEnforcementEngine.evaluate(
                packageId = candidate,
                policy = policy,
                cachedQuota = cachedQuotas[candidate],
                activeFocus = activeFocus,
                isOnline = networkMonitor.isCurrentlyOnline(),
                offlinePolicy = prefs.offlinePolicy,
                nowEpochMs = now,
                nowMinuteOfDay = minuteOfDay,
                dayBitIndex = dayBitIndex,
                todayConsumedMinutes = todayMin,
                weeklyConsumedMinutes = weeklyMin,
                todayLaunches = todayLaunches,
                isDeviceLocked = prefs.remoteDeviceLocked,
                isBedtimeActive = isBedtimeNow,
                activeExtensionExpiresAtMs = activeExt?.expiresAtEpochMs ?: 0L,
                lastClosedEpochMs = lastClosedMs,
                currentDeviceId = prefs.deviceId
            )
            if (eval.isBlocked) {
                blockedPkg = candidate
                blockedEval = eval
                break
            }
        }
        val targetPkg = blockedPkg ?: return
        val evaluation = blockedEval ?: return
        val policy = cachedPolicies[targetPkg]
        val todayMin = cachedTodayMinutes[targetPkg] ?: 0L

        if (OverlayShieldController.isShowingFor(targetPkg)) return
        val debounced = lastBlockedPkg == targetPkg && (now - lastBlockedMs) < BLOCK_DEBOUNCE_MS
        if (debounced) return
        lastBlockedPkg = targetPkg
        lastBlockedMs = now

        val label = resolveLabel(targetPkg, policy)
        val shownOverlay = OverlayShieldController.show(
            context = applicationContext,
            packageId = targetPkg,
            appLabel = label,
            reason = evaluation.reason,
            isStrictLocked = evaluation.isStrictLocked,
            isFa = isFa,
            cooldownRemainingSeconds = evaluation.cooldownRemainingSeconds,
            focusEndEpochMs = activeFocus?.endsAtEpochMs ?: 0L,
            usedMinutesToday = todayMin,
            limitMinutesToday = policy?.dailyLimitMinutes ?: 0L,
            onGoHome = { performGlobalAction(GLOBAL_ACTION_HOME) }
        )

        // Keep the lock shield pinned steadily on screen! Do NOT call GLOBAL_ACTION_HOME here,
        // otherwise Android immediately pushes the shield away and kicks the user to Home.
        if (!shownOverlay) {
            val intent = Intent(this, BlockShieldActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(BlockShieldActivity.EXTRA_PACKAGE_ID, targetPkg)
                putExtra(BlockShieldActivity.EXTRA_APP_LABEL, label)
                putExtra(BlockShieldActivity.EXTRA_BLOCK_REASON, evaluation.reason.name)
                putExtra(BlockShieldActivity.EXTRA_COOLDOWN_SECONDS, evaluation.cooldownRemainingSeconds)
                putExtra(BlockShieldActivity.EXTRA_FOCUS_END_MS, activeFocus?.endsAtEpochMs ?: 0L)
                putExtra(BlockShieldActivity.EXTRA_USED_MINUTES, todayMin)
                putExtra(BlockShieldActivity.EXTRA_LIMIT_MINUTES, policy?.dailyLimitMinutes ?: 0L)
                putExtra(BlockShieldActivity.EXTRA_STRICT_LOCKED, evaluation.isStrictLocked)
            }
            val started = runCatching { startActivity(intent) }.isSuccess
            if (!started) {
                Log.w(TAG, "Failed launching fallback BlockShieldActivity; posting alert")
                NotificationHelper.showShieldFallbackNotification(
                    context = applicationContext,
                    packageId = targetPkg,
                    appLabel = label,
                    reason = evaluation.reason,
                    isStrictLocked = evaluation.isStrictLocked,
                    isFa = isFa,
                    usedMinutesToday = todayMin,
                    limitMinutesToday = policy?.dailyLimitMinutes ?: 0L
                )
            }
        }
    }

    private fun recordPreviousCloseIfNeeded(nextPkg: String) {
        val prev = activeForegroundPkg
        if (prev != null && prev != nextPkg && prev != packageName && prev !in homeLaunchers) {
            val now = System.currentTimeMillis()
            cachedLastClosed = cachedLastClosed + (prev to now)
            scope.launch {
                runCatching { quotaStore.recordAppClosed(prev, now) }
            }
        }
        activeForegroundPkg = nextPkg
    }

    private fun collectVisibleLabels(root: AccessibilityNodeInfo?, maxNodes: Int = 40): List<String> {
        if (root == null) return emptyList()
        val result = mutableListOf<String>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < maxNodes) {
            val node = stack.removeFirst()
            visited++
            val t = node.text?.toString()?.trim()
            if (!t.isNullOrBlank()) result.add(t)
            val d = node.contentDescription?.toString()?.trim()
            if (!d.isNullOrBlank()) result.add(d)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.addLast(it) }
            }
        }
        return result
    }

    private fun resolveLabel(pkg: String, policy: AppPolicy?): String {
        if (policy != null && policy.appLabel.isNotBlank()) return policy.appLabel
        return runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        _isConnected.value = false
        OverlayShieldController.dismiss()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        runCatching { networkMonitor.unregister() }
        scope.cancel()
    }

    companion object {
        private const val TAG = "FocusAccessibility"
        private const val BLOCK_DEBOUNCE_MS = 650L
        private const val TAMPER_DEBOUNCE_MS = 1_500L
        private const val SAME_PKG_RECHECK_DEBOUNCE_MS = 400L
        private const val USAGE_CHECK_TICK_MS = 45_000L
        private const val USAGE_REFRESH_INTERACTIVE_MS = 90_000L
        private const val WEEKLY_REFRESH_INTERVAL_MS = 20 * 60_000L

        private val ALWAYS_ALLOWED_SYSTEM_PACKAGES = setOf(
            "com.android.incallui",
            "com.google.android.dialer",
            "com.samsung.android.incallui",
            "com.android.settings",
            "com.samsung.android.settings"
        )

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
