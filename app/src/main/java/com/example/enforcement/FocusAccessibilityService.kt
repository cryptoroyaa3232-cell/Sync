package com.example.enforcement

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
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

    @Volatile private var cachedPrefs: AppPreferences = AppPreferences()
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
    @Volatile private var lastBlockedPkg: String = ""
    @Volatile private var lastBlockedMs: Long = 0L
    @Volatile private var lastTamperAlertMs: Long = 0L
    @Volatile private var activeForegroundPkg: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
        usageMonitor = UsageMonitor(applicationContext)
        db = FocusSyncDatabase.getInstance(applicationContext)
        prefsStore = LocalPreferencesStore(applicationContext)
        quotaStore = ExtensionQuotaStore(applicationContext)
        networkMonitor = NetworkMonitor(applicationContext)
        homeLaunchers = usageMonitor.getHomeLauncherPackages()

        startObservers()
        refreshUsageCachesAsync()
        AppBlockingService.startIfPermitted(applicationContext)
    }

    private fun startObservers() {
        scope.launch {
            prefsStore.preferencesFlow.collectLatest { cachedPrefs = it }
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
            while (true) {
                runCatching {
                    val dateKey = ExtensionQuotaManager.currentDateKey()
                    val map = mutableMapOf<String, CachedQuotaEntity>()
                    cachedPolicies.keys.forEach { pkg ->
                        db.quotaDao().getByKey("${dateKey}_$pkg")?.let { map[pkg] = it }
                    }
                    cachedQuotas = map
                    cachedLastClosed = quotaStore.getLastAppClosedMap()
                    if (System.currentTimeMillis() - lastUsageRefreshMs >= 15_000L) {
                        refreshUsageCachesAsync()
                    }
                }
                kotlinx.coroutines.delay(5_000L)
            }
        }
    }

    private fun refreshUsageCachesAsync() {
        val now = System.currentTimeMillis()
        lastUsageRefreshMs = now
        scope.launch {
            runCatching {
                val summary = usageMonitor.queryTodayUsageSummary(includePreviousWeek = false)
                cachedTodayMinutes = summary.perAppMinutes
                cachedTodayLaunches = summary.perAppLaunches
                cachedWeeklyMinutes = usageMonitor.getLast7DaysPerAppMinutes(summary.perAppMinutes)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank() || pkg == packageName) {
            if (pkg == packageName) OverlayShieldController.dismiss()
            return
        }
        if (pkg in homeLaunchers) {
            recordPreviousCloseIfNeeded(pkg)
            return
        }
        if (pkg == "com.android.systemui" || pkg == "android") return

        val now = System.currentTimeMillis()
        val prefs = cachedPrefs
        val isFa = prefs.language == AppLanguage.FA

        // 1. Anti-tamper guard when strict protection is active and enabled by user
        val hasStrictProtection = prefs.remoteDeviceLocked ||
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
                        customBanner = if (isFa) "دسترسی به تنظیمات در حالت قفل مسدود است" else "Settings blocked during strict lock",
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
                        }
                    }
                }
                return
            }
        }

        recordPreviousCloseIfNeeded(pkg)
        if (pkg in ALWAYS_ALLOWED_SYSTEM_PACKAGES) return

        // 2. Instant sub-100ms policy evaluation from in-memory caches
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dayBitIndex = cal.get(Calendar.DAY_OF_WEEK) - 1
        val dateKey = ExtensionQuotaManager.currentDateKey(now)
        val policy = cachedPolicies[pkg]
        val isBedtimeNow = OfflineEnforcementEngine.isInBedtimeWindow(
            bedtimeEnabled = prefs.bedtimeEnabled,
            startMin = prefs.bedtimeStartMin,
            endMin = prefs.bedtimeEndMin,
            nowMinuteOfDay = minuteOfDay
        )
        val activeFocus = cachedActiveFocus?.takeIf { it.endsAtEpochMs == 0L || it.endsAtEpochMs > now }
        val activeExt = cachedExtensionState.activeExtensionFor(pkg, now, dateKey)
        val todayMin = cachedTodayMinutes[pkg] ?: 0L
        val weeklyMin = maxOf(cachedWeeklyMinutes[pkg] ?: 0L, todayMin)
        val todayLaunches = cachedTodayLaunches[pkg] ?: 0L
        val lastClosedMs = cachedLastClosed[pkg] ?: 0L

        val evaluation = OfflineEnforcementEngine.evaluate(
            packageId = pkg,
            policy = policy,
            cachedQuota = cachedQuotas[pkg],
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
            lastClosedEpochMs = lastClosedMs
        )

        if (!evaluation.isBlocked) return

        val debounced = lastBlockedPkg == pkg && (now - lastBlockedMs) < BLOCK_DEBOUNCE_MS
        if (debounced) return
        lastBlockedPkg = pkg
        lastBlockedMs = now

        val label = resolveLabel(pkg, policy)
        val shownOverlay = OverlayShieldController.show(
            context = applicationContext,
            packageId = pkg,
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

        // Immediately evict the blocked app back to Home so user cannot peek or interact
        performGlobalAction(GLOBAL_ACTION_HOME)

        if (!shownOverlay) {
            val intent = Intent(this, BlockShieldActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(BlockShieldActivity.EXTRA_PACKAGE_ID, pkg)
                putExtra(BlockShieldActivity.EXTRA_APP_LABEL, label)
                putExtra(BlockShieldActivity.EXTRA_BLOCK_REASON, evaluation.reason.name)
                putExtra(BlockShieldActivity.EXTRA_COOLDOWN_SECONDS, evaluation.cooldownRemainingSeconds)
                putExtra(BlockShieldActivity.EXTRA_FOCUS_END_MS, activeFocus?.endsAtEpochMs ?: 0L)
                putExtra(BlockShieldActivity.EXTRA_USED_MINUTES, todayMin)
                putExtra(BlockShieldActivity.EXTRA_LIMIT_MINUTES, policy?.dailyLimitMinutes ?: 0L)
                putExtra(BlockShieldActivity.EXTRA_STRICT_LOCKED, evaluation.isStrictLocked)
            }
            runCatching { startActivity(intent) }
                .onFailure { Log.w(TAG, "Failed launching fallback BlockShieldActivity", it) }
        }
    }

    private fun recordPreviousCloseIfNeeded(nextPkg: String) {
        val prev = activeForegroundPkg
        if (prev != null && prev != nextPkg && prev != packageName && prev !in homeLaunchers) {
            val now = System.currentTimeMillis()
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
        runCatching { networkMonitor.unregister() }
        scope.cancel()
    }

    companion object {
        private const val TAG = "FocusAccessibility"
        private const val BLOCK_DEBOUNCE_MS = 650L
        private const val TAMPER_DEBOUNCE_MS = 1_500L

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
