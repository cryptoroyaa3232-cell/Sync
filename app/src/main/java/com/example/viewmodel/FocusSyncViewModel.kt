package com.example.viewmodel

import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryProfile
import com.example.data.local.CachedQuotaEntity
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LimitTimersStore
import com.example.data.model.AppCategory
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.DeviceGroup
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.FocusProfile
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.GoalRecord
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.OfflinePolicy
import com.example.data.model.TimerSchedule
import com.example.data.model.WellbeingAppCategory
import com.example.data.model.OverrideLog
import com.example.data.model.PermissionStatuses
import com.example.data.model.PolicyListType
import com.example.data.model.RecommendationStatus
import com.example.data.model.RemoteCommand
import com.example.data.model.SharedQuota
import com.example.data.model.SmartRecommendation
import com.example.data.model.SyncState
import com.example.data.model.TamperEvent
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.UsageEvent
import com.example.data.remote.FocusSyncRepository
import com.example.data.remote.GeminiRecommenderService
import com.example.enforcement.NetworkMonitor
import com.example.enforcement.OfflineEnforcementEngine
import com.example.enforcement.UsageMonitor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class FocusSyncTab {
    DASHBOARD, DEVICES, LIMITS, FOCUS, ANALYTICS, SETTINGS
}

class FocusSyncViewModel(
    private val repository: FocusSyncRepository,
    private val prefsStore: LocalPreferencesStore,
    private val usageMonitor: UsageMonitor,
    private val recommender: GeminiRecommenderService,
    private val networkMonitor: NetworkMonitor,
    val currentUserId: String,
    private val displayName: String,
    private val email: String?,
    private val limitTimersStore: LimitTimersStore? = null
) : ViewModel() {

    private companion object {
        const val TAG = "FocusSyncVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val isCloudAuthenticated: Boolean = currentUserId.isNotBlank()

    private fun canSyncCloud(): Boolean = isCloudAuthenticated && networkMonitor.isCurrentlyOnline()

    val preferences: StateFlow<AppPreferences> = prefsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppPreferences())

    private val storedLimitRules: StateFlow<List<LimitTimerRule>> =
        (limitTimersStore?.rulesFlow ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val pendingQueueCount: StateFlow<Int> = repository.observePendingQueueCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    private val syncMetadata = repository.observeSyncMetadata()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val lastSyncEpochMs: StateFlow<Long> = syncMetadata
        .map { it?.lastSuccessfulSyncEpochMs ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0L)

    val lastSyncError: StateFlow<String?> = syncMetadata
        .map { it?.lastSyncError }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val syncState: StateFlow<SyncState> = combine(
        isOnline,
        isSyncing,
        pendingQueueCount,
        lastSyncError
    ) { online, syncing, pending, error ->
        when {
            !isCloudAuthenticated -> if (pending > 0) SyncState.SYNC_PENDING else SyncState.OFFLINE
            syncing -> SyncState.SYNCING
            !online -> SyncState.OFFLINE
            !error.isNullOrBlank() && pending > 0 -> SyncState.SYNC_FAILED
            pending > 0 -> SyncState.SYNC_PENDING
            else -> SyncState.ONLINE
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        if (isCloudAuthenticated) SyncState.ONLINE else SyncState.OFFLINE
    )

    private fun <T> kotlinx.coroutines.flow.Flow<T>.asUiState(): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Stream error", root)
                emit(UiState.Error(root.message ?: "Sync error"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val devicesState: StateFlow<UiState<List<DeviceRecord>>> =
        if (isCloudAuthenticated) repository.observeDevices(currentUserId).asUiState()
        else flowOf(UiState.Success(emptyList<DeviceRecord>()) as UiState<List<DeviceRecord>>)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val groupsState: StateFlow<UiState<List<DeviceGroup>>> =
        if (isCloudAuthenticated) repository.observeDeviceGroups(currentUserId).asUiState()
        else flowOf(UiState.Success(emptyList<DeviceGroup>()) as UiState<List<DeviceGroup>>)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val remotePoliciesFlow =
        if (isCloudAuthenticated) {
            repository.observePolicies(currentUserId)
                .map<List<AppPolicy>, List<AppPolicy>?> { it }
                .catch { emit(null) }
        } else flowOf(null)

    private val cachedPoliciesFlow = repository.observeCachedPolicies()
        .map { entities -> entities.map { it.toAppPolicy() } }

    // Offline-first policies: Room cache guarantees instant display & local edits offline
    val policiesState: StateFlow<UiState<List<AppPolicy>>> = combine(
        remotePoliciesFlow,
        cachedPoliciesFlow
    ) { remote, cached ->
        val cachedById = cached.associateBy { it.id.ifBlank { it.packageId } }
        val merged = mutableMapOf<String, AppPolicy>()
        remote.orEmpty().forEach { p ->
            val key = p.id.ifBlank { p.packageId }
            merged[key] = p
        }
        // Local cached rules (including pending edits) take precedence until reconciled
        cachedById.forEach { (key, local) ->
            val rem = merged[key]
            if (rem == null || local.version >= rem.version) {
                merged[key] = local
            }
        }
        UiState.Success(merged.values.sortedBy { it.appLabel.lowercase() }) as UiState<List<AppPolicy>>
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val remoteQuotasFlow =
        if (isCloudAuthenticated) {
            repository.observeSharedQuotas(currentUserId)
                .map<List<SharedQuota>, List<SharedQuota>?> { it }
                .catch { emit(null) }
        } else flowOf(null)

    private val cachedQuotasFlow = repository.observeCachedQuotas()

    private val leaseClockFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    val reservedQuotas: StateFlow<Map<String, Long>> = combine(
        cachedQuotasFlow,
        leaseClockFlow
    ) { list, now ->
        list.associate { q ->
            val leaseValid = q.reservedMinutes > 0L && now < q.reservedExpiryEpochMs
            val left = if (leaseValid) (q.reservedMinutes - q.localConsumedMinutes).coerceAtLeast(0L) else 0L
            q.packageId to left
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    // Offline-first quotas: merge remote shared quotas with local cached/consumed quotas
    val quotasState: StateFlow<UiState<List<SharedQuota>>> = combine(
        remoteQuotasFlow,
        cachedQuotasFlow
    ) { remote, cached ->
        val today = FocusSyncRepository.todayDateKey()
        val merged = mutableMapOf<String, SharedQuota>()
        remote.orEmpty().forEach { q ->
            merged["${q.dateKey}_${q.packageId}"] = q
        }
        cached.forEach { c ->
            val key = "${c.dateKey}_${c.packageId}"
            val rem = merged[key]
            val combinedMin = maxOf(rem?.consumedMinutes ?: 0L, c.consumedMinutes, c.localConsumedMinutes)
            val combinedLaunches = maxOf(rem?.consumedLaunches ?: 0L, c.consumedLaunches)
            if (rem == null) {
                merged[key] = SharedQuota(
                    id = key,
                    dateKey = c.dateKey.ifBlank { today },
                    packageId = c.packageId,
                    consumedMinutes = combinedMin,
                    consumedLaunches = combinedLaunches
                )
            } else if (combinedMin != rem.consumedMinutes || combinedLaunches != rem.consumedLaunches) {
                merged[key] = rem.copy(
                    consumedMinutes = combinedMin,
                    consumedLaunches = combinedLaunches
                )
            }
        }
        UiState.Success(merged.values.toList()) as UiState<List<SharedQuota>>
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val usageEventsState: StateFlow<UiState<List<UsageEvent>>> =
        if (isCloudAuthenticated) repository.observeUsageEvents(currentUserId).asUiState()
        else flowOf(UiState.Success(emptyList<UsageEvent>()) as UiState<List<UsageEvent>>)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val commandsState: StateFlow<UiState<List<RemoteCommand>>> =
        if (isCloudAuthenticated) repository.observeCommands(currentUserId).asUiState()
        else flowOf(UiState.Success(emptyList<RemoteCommand>()) as UiState<List<RemoteCommand>>)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val remoteFocusFlow =
        if (isCloudAuthenticated) {
            repository.observeFocusSessions(currentUserId)
                .map<List<FocusSession>, List<FocusSession>?> { it }
                .catch { emit(null) }
        } else flowOf(null)

    private val cachedFocusFlow = repository.observeCachedFocusSessions()

    val focusSessionsState: StateFlow<UiState<List<FocusSession>>> = combine(
        remoteFocusFlow,
        cachedFocusFlow
    ) { remote, cached ->
        val merged = mutableMapOf<String, FocusSession>()
        remote.orEmpty().forEach { merged[it.id] = it }
        cached.forEach { local ->
            val rem = merged[local.id]
            val localTerminal = local.status == FocusSessionStatus.COMPLETED.name ||
                local.status == FocusSessionStatus.CANCELLED.name
            if (rem == null || localTerminal) {
                merged[local.id] = local
            }
        }
        UiState.Success(merged.values.sortedByDescending { it.startedAtEpochMs }) as UiState<List<FocusSession>>
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val goalsState: StateFlow<UiState<List<GoalRecord>>> =
        if (isCloudAuthenticated) repository.observeGoals(currentUserId).asUiState()
        else flowOf(UiState.Success(emptyList<GoalRecord>()) as UiState<List<GoalRecord>>)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val tamperEventsState: StateFlow<UiState<List<TamperEvent>>> =
        if (isCloudAuthenticated) repository.observeTamperEvents(currentUserId).asUiState()
        else flowOf(UiState.Success(emptyList<TamperEvent>()) as UiState<List<TamperEvent>>)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val remoteOverridesFlow =
        if (isCloudAuthenticated) repository.observeOverrideLogs(currentUserId).catch { emit(emptyList()) }
        else flowOf(emptyList())

    private val localOverridesFlow = repository.observePendingOverrides()

    val overrideLogsState: StateFlow<UiState<List<OverrideLog>>> = combine(
        remoteOverridesFlow,
        localOverridesFlow
    ) { remote, local ->
        val remoteFingerprints = remote.map {
            "${it.packageId}_${it.reason}_${it.durationMinutes}_${it.deviceId}"
        }.toSet()
        val uniqueLocal = local.filterNot {
            "${it.packageId}_${it.reason}_${it.durationMinutes}_${it.deviceId}" in remoteFingerprints
        }
        val combined = uniqueLocal + remote
        UiState.Success(combined) as UiState<List<OverrideLog>>
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _localRecommendations = MutableStateFlow<List<SmartRecommendation>>(emptyList())

    val recommendationsState: StateFlow<UiState<List<SmartRecommendation>>> =
        if (isCloudAuthenticated) repository.observeRecommendations(currentUserId).asUiState()
        else _localRecommendations
            .map { UiState.Success(it) as UiState<List<SmartRecommendation>> }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val _currentDeviceId = MutableStateFlow("")
    val currentDeviceId: StateFlow<String> = _currentDeviceId.asStateFlow()

    private val _usageSummary = MutableStateFlow(
        LocalAppUsageSummary(0L, emptyMap(), emptyMap(), List(24) { 0L }, List(7) { 0L }, false)
    )
    val usageSummary: StateFlow<LocalAppUsageSummary> = _usageSummary.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isAnalyzingRecs = MutableStateFlow(false)
    val isAnalyzingRecs: StateFlow<Boolean> = _isAnalyzingRecs.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _focusSecondsLeft = MutableStateFlow(0L)
    val focusSecondsLeft: StateFlow<Long> = _focusSecondsLeft.asStateFlow()

    private val _shieldApp = MutableStateFlow<AppPolicy?>(null)
    val shieldApp: StateFlow<AppPolicy?> = _shieldApp.asStateFlow()

    private val _breakAlertPolicy = MutableStateFlow<AppPolicy?>(null)
    val breakAlertPolicy: StateFlow<AppPolicy?> = _breakAlertPolicy.asStateFlow()

    private val _hasUsagePermission = MutableStateFlow(false)
    val hasUsagePermission: StateFlow<Boolean> = _hasUsagePermission.asStateFlow()

    private val _hasNotifPermission = MutableStateFlow(false)
    val hasNotifPermission: StateFlow<Boolean> = _hasNotifPermission.asStateFlow()

    private val _permissionStatuses = MutableStateFlow(PermissionStatuses())
    val permissionStatuses: StateFlow<PermissionStatuses> = _permissionStatuses.asStateFlow()

    private val _isSystemPowerSaveMode = MutableStateFlow(usageMonitor.isSystemPowerSaveMode())
    val isSystemPowerSaveMode: StateFlow<Boolean> = _isSystemPowerSaveMode.asStateFlow()

    private var focusTickerJob: Job? = null
    private var previousOnlineState: Boolean = networkMonitor.isCurrentlyOnline()
    private var isAppInForeground: Boolean = true
    private var lastUsageRefreshElapsedMs: Long = 0L
    private var lastUploadedUsageMinutes: Long = -1L
    private var lastUploadedDateKey: String = ""
    private var lastKnownUsagePermission: Boolean = false
    private var lastActiveFocus: FocusSession? = null

    init {
        viewModelScope.launch {
            val deviceId = prefsStore.getOrCreateDeviceId()
            _currentDeviceId.value = deviceId
            val pref = prefsStore.preferencesFlow.first()
            if (canSyncCloud()) {
                repository.ensureUserAndDeviceRegistered(
                    deviceId = deviceId,
                    displayName = displayName,
                    email = email,
                    language = pref.language,
                    themeMode = pref.themeMode,
                    offlinePolicy = pref.offlinePolicy
                )
            }
            refreshLocalUsageAndPermissions()
            checkClockTamper(deviceId, pref.lastKnownWallMs, pref.lastKnownElapsedMs)
            prefsStore.recordClockAnchor(System.currentTimeMillis(), usageMonitor.monotonicNowMs())
        }

        // Auto-reconcile when transitioning Offline -> Online (only when signed in)
        viewModelScope.launch {
            isOnline.collect { nowOnline ->
                val cameBackOnline = !previousOnlineState && nowOnline
                previousOnlineState = nowOnline
                if (cameBackOnline && isCloudAuthenticated) {
                    forceSyncNow(silent = true)
                }
            }
        }

        // Mirror remote cloud policies, quotas, and focus sessions into Room safely (null = stream error, empty = real delete-all)
        viewModelScope.launch {
            remotePoliciesFlow.collect { list ->
                if (list != null) {
                    repository.cachePoliciesLocally(list)
                    refreshOfflineReservations()
                }
            }
        }
        viewModelScope.launch {
            remoteQuotasFlow.collect { list ->
                if (list != null) {
                    repository.cacheQuotasLocally(list)
                    refreshOfflineReservations()
                }
            }
        }
        viewModelScope.launch {
            remoteFocusFlow.collect { list ->
                if (list != null) {
                    repository.cacheFocusSessionsLocally(list)
                }
            }
        }

        // Keep focus countdown ticking cleanly via monotonic elapsed tracking (works offline!)
        viewModelScope.launch {
            focusSessionsState.collect { state ->
                if (state is UiState.Success) {
                    val active = state.data.firstOrNull {
                        it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name
                    }
                    syncFocusTicker(active)
                }
            }
        }

        // Evaluate break reminders offline & online whenever usage, policies, or settings change
        viewModelScope.launch {
            combine(
                policiesState,
                _usageSummary,
                cachedQuotasFlow,
                focusSessionsState,
                preferences
            ) { pState, summary, cachedQuotas, fState, pref ->
                val policies = (pState as? UiState.Success)?.data.orEmpty()
                val activeFocus = (fState as? UiState.Success)?.data?.firstOrNull {
                    it.status == FocusSessionStatus.ACTIVE.name
                }
                val quotaByPkg = cachedQuotas.associateBy { it.packageId }
                BreakEvalInput(policies, summary, quotaByPkg, activeFocus, pref)
            }.collect { input ->
                if (input.pref.breakRemindersEnabled) {
                    val cal = Calendar.getInstance()
                    val minOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                    val dayBit = cal.get(Calendar.DAY_OF_WEEK) - 1
                    val now = System.currentTimeMillis()
                    val reminded = input.policies.firstOrNull { policy ->
                        val minsToday = input.summary.perAppMinutes[policy.packageId] ?: 0L
                        val res = OfflineEnforcementEngine.evaluate(
                            packageId = policy.packageId,
                            policy = policy,
                            cachedQuota = input.quotaByPkg[policy.packageId],
                            activeFocus = input.activeFocus,
                            isOnline = isOnline.value,
                            offlinePolicy = input.pref.offlinePolicy,
                            nowEpochMs = now,
                            nowMinuteOfDay = minOfDay,
                            dayBitIndex = dayBit,
                            todayConsumedMinutes = minsToday,
                            continuousUseMinutes = minsToday
                        )
                        res.shouldRemindBreak
                    }
                    _breakAlertPolicy.value = reminded
                } else {
                    _breakAlertPolicy.value = null
                }
            }
        }
    }

    private data class BreakEvalInput(
        val policies: List<AppPolicy>,
        val summary: LocalAppUsageSummary,
        val quotaByPkg: Map<String, CachedQuotaEntity>,
        val activeFocus: FocusSession?,
        val pref: AppPreferences
    )

    fun refreshOfflineReservations() {
        viewModelScope.launch {
            val devId = _currentDeviceId.value.ifBlank { return@launch }
            val policies = (policiesState.value as? UiState.Success)?.data.orEmpty()
            val quotas = (quotasState.value as? UiState.Success)?.data.orEmpty()
            val dState = devicesState.value
            if (isCloudAuthenticated && dState is UiState.Loading) return@launch
            val devices = (dState as? UiState.Success)?.data.orEmpty()
            val deviceCount = devices.size.coerceAtLeast(1)
            val today = FocusSyncRepository.todayDateKey()

            policies.filter { it.enabled && it.sharedQuota && it.dailyLimitMinutes > 0L }.forEach { policy ->
                val sharedConsumed = quotas
                    .firstOrNull { it.packageId == policy.packageId && (it.dateKey == today || it.dateKey.isBlank()) }
                    ?.consumedMinutes ?: 0L
                val leaseMin = OfflineEnforcementEngine.computeReservationMinutes(
                    dailyLimitMinutes = policy.dailyLimitMinutes,
                    sharedConsumedMinutes = sharedConsumed,
                    activeDeviceCount = deviceCount
                )
                repository.reserveQuotaForOffline(
                    deviceId = devId,
                    packageId = policy.packageId,
                    requestedMinutes = leaseMin,
                    dateKey = today
                )
            }
        }
    }

    private fun checkClockTamper(deviceId: String, lastWallMs: Long, lastElapsedMs: Long) {
        val drift = usageMonitor.detectClockDriftMinutes(lastWallMs, lastElapsedMs)
        if (drift > 0L) {
            viewModelScope.launch {
                repository.logTamperEvent(
                    TamperEventType.CLOCK_DRIFT,
                    deviceId,
                    "Detected ~$drift min wall-clock shift vs monotonic clock.",
                    TamperSeverity.WARNING
                )
            }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            syncFocusTicker(lastActiveFocus)
        } else {
            // Stop 1-second UI countdown wakeups immediately when app leaves foreground
            focusTickerJob?.cancel()
            focusTickerJob = null
        }
    }

    fun refreshLocalUsageAndPermissions(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            val statuses = usageMonitor.queryPermissionStatuses()
            val powerSaveNow = usageMonitor.isSystemPowerSaveMode()
            _isSystemPowerSaveMode.value = powerSaveNow
            _permissionStatuses.value = statuses
            _hasUsagePermission.value = statuses.usageAccess
            _hasNotifPermission.value = statuses.notifications

            val permChanged = statuses.usageAccess != lastKnownUsagePermission
            lastKnownUsagePermission = statuses.usageAccess

            val profile = preferences.value.batteryProfile
            val minIntervalMs = if (powerSaveNow) maxOf(profile.minRefreshIntervalMs, 120_000L) else profile.minRefreshIntervalMs
            val elapsedNow = SystemClock.elapsedRealtime()
            val shouldQueryHeavyStats = forceRefresh ||
                permChanged ||
                lastUsageRefreshElapsedMs == 0L ||
                (elapsedNow - lastUsageRefreshElapsedMs) >= minIntervalMs

            if (!shouldQueryHeavyStats) return@launch
            lastUsageRefreshElapsedMs = elapsedNow

            val includePrevWeek = profile != BatteryProfile.ULTRA && !powerSaveNow
            val (summary, apps) = withContext(Dispatchers.IO) {
                val s = usageMonitor.queryTodayUsageSummary(includePreviousWeek = includePrevWeek)
                val a = usageMonitor.getLaunchableApps(s, forceRescan = forceRefresh)
                s to a
            }
            _usageSummary.value = summary
            _installedApps.value = apps

            // Persist local daily snapshot only when data is valid
            withContext(Dispatchers.IO) {
                repository.saveLocalUsageSnapshot(summary)
            }

            // Battery-smart cloud write: reset tracking on day rollover and sync whenever today's total changes
            val devId = _currentDeviceId.value
            val todayKey = FocusSyncRepository.todayDateKey()
            if (todayKey != lastUploadedDateKey) {
                lastUploadedUsageMinutes = -1L
                lastUploadedDateKey = todayKey
            }
            if (devId.isNotBlank() &&
                statuses.usageAccess &&
                summary.totalMinutesToday != lastUploadedUsageMinutes &&
                canSyncCloud()
            ) {
                lastUploadedUsageMinutes = summary.totalMinutesToday
                repository.updateDevice(devId, todayUsageMinutes = summary.totalMinutesToday)
            }
        }
    }

    fun openUsageAccessSettings() {
        usageMonitor.openUsageAccessSettings()
    }

    fun openOverlayPermissionSettings() {
        usageMonitor.openOverlayPermissionSettings()
    }

    fun openBatteryOptimizationSettings() {
        usageMonitor.openBatteryOptimizationSettings()
    }

    fun openExactAlarmSettings() {
        usageMonitor.openExactAlarmSettings()
    }

    fun openDndAccessSettings() {
        usageMonitor.openDndAccessSettings()
    }

    fun openAppDetailsSettings() {
        usageMonitor.openAppDetailsSettings()
    }

    fun clearBannerMessage() {
        _bannerMessage.value = null
    }

    fun dismissBreakAlert() {
        _breakAlertPolicy.value = null
    }

    fun openShieldPreview(policy: AppPolicy) {
        _shieldApp.value = policy
    }

    fun dismissShieldPreview() {
        _shieldApp.value = null
    }

    fun forceSyncNow(silent: Boolean = false) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            if (!isCloudAuthenticated) {
                if (!silent) {
                    _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                        "در حالت آفلاین محلی هستید. برای همگام‌سازی ابری از تنظیمات وارد حساب Google شوید."
                    } else {
                        "Local Offline Mode active. Sign in with Google in Settings to sync."
                    }
                }
                return@launch
            }
            val online = networkMonitor.isCurrentlyOnline()
            if (!online) {
                if (!silent) {
                    _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                        "اتصال برقرار نیست؛ قوانین محلی و سهمیه رزروشده فعال هستند."
                    } else {
                        "Offline: local policies & reserved quotas remain active."
                    }
                }
                return@launch
            }
            _isSyncing.value = true
            val res = repository.flushOfflineQueueDetailed()
            refreshLocalUsageAndPermissions()
            refreshOfflineReservations()
            _isSyncing.value = false
            if (!silent || res.isFailure) {
                _bannerMessage.value = if (res.isSuccess) {
                    if (preferences.value.language == AppLanguage.FA) "همگام‌سازی کامل شد." else "Sync complete."
                } else {
                    if (preferences.value.language == AppLanguage.FA) {
                        "همگام‌سازی ناموفق بود؛ داده‌های محلی حفظ شدند."
                    } else {
                        "Sync failed; local data preserved safely."
                    }
                }
            }
        }
    }

    fun savePolicy(policy: AppPolicy) {
        viewModelScope.launch {
            val online = canSyncCloud()
            val res = repository.upsertPolicy(policy, isOnline = online)
            if (online) refreshOfflineReservations()
            _bannerMessage.value = when {
                !online && res.isSuccess -> {
                    if (preferences.value.language == AppLanguage.FA) "محدودیت به‌صورت محلی ذخیره شد و پس از اتصال همگام می‌شود."
                    else "Limit saved locally. Will sync when online."
                }
                res.isSuccess -> {
                    if (preferences.value.language == AppLanguage.FA) "محدودیت ذخیره و همگام شد."
                    else "Limit saved and synced."
                }
                else -> {
                    if (preferences.value.language == AppLanguage.FA) "محدودیت محلی ذخیره شد؛ در صف همگام‌سازی قرار گرفت."
                    else "Saved locally and queued for sync."
                }
            }
        }
    }

    fun deletePolicy(policyId: String) {
        viewModelScope.launch {
            repository.deletePolicy(policyId, isOnline = canSyncCloud())
        }
    }

    fun pairNewDevice(name: String, model: String, groupId: String, role: DeviceRole) {
        viewModelScope.launch {
            val res = repository.addPairedDevice(name, model.ifBlank { "${Build.MANUFACTURER} Phone" }, groupId, role)
            _bannerMessage.value = res.fold(
                onSuccess = { code ->
                    if (preferences.value.language == AppLanguage.FA) "دستگاه افزوده شد. کد اتصال: $code"
                    else "Device added. Pairing code: $code"
                },
                onFailure = { it.localizedMessage ?: "Failed to add device" }
            )
        }
    }

    fun renameDevice(deviceId: String, newName: String) {
        viewModelScope.launch {
            repository.updateDevice(deviceId, deviceName = newName)
        }
    }

    fun assignDeviceGroup(deviceId: String, groupId: String) {
        viewModelScope.launch {
            repository.updateDevice(deviceId, groupId = groupId)
        }
    }

    fun createGroup(name: String) {
        viewModelScope.launch {
            repository.createDeviceGroup(name)
        }
    }

    fun sendRemoteCommand(targetDeviceId: String, type: CommandType, payload: String) {
        viewModelScope.launch {
            val res = repository.sendRemoteCommand(targetDeviceId, type, payload)
            _bannerMessage.value = if (res.isSuccess) {
                if (preferences.value.language == AppLanguage.FA) "فرمان امضاشده ارسال شد." else "Signed remote command queued."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Command failed"
            }
        }
    }

    fun acknowledgeCommand(commandId: String, status: CommandStatus) {
        viewModelScope.launch {
            repository.acknowledgeCommand(commandId, status)
        }
    }

    fun removeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.revokeOrRemoveDevice(deviceId)
        }
    }

    fun startFocusSession(
        title: String,
        durationMinutes: Long,
        blockedPackages: List<String>,
        allowedEssentials: List<String>,
        strictMode: Boolean,
        crossDevice: Boolean,
        participatingIds: List<String>
    ) {
        viewModelScope.launch {
            if (durationMinutes <= 0L) {
                _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                    "مدت زمان تمرکز باید بیشتر از صفر دقیقه باشد."
                } else {
                    "Focus duration must be greater than zero."
                }
                return@launch
            }
            val existingActive = (focusSessionsState.value as? UiState.Success)?.data?.firstOrNull {
                it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name
            }
            if (existingActive != null) {
                _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                    "یک جلسه تمرکز فعال وجود دارد؛ ابتدا آن را متوقف یا تکمیل کنید."
                } else {
                    "A focus session is already active. Complete or cancel it first."
                }
                return@launch
            }
            val ids = participatingIds.ifEmpty { listOfNotNull(_currentDeviceId.value.takeIf { it.isNotBlank() }) }
            val online = canSyncCloud()
            val safeDuration = durationMinutes.coerceIn(1L, 480L)
            val res = repository.startFocusSession(
                title = title,
                durationMinutes = safeDuration,
                blockedPackages = blockedPackages,
                allowedEssentials = allowedEssentials,
                strictMode = strictMode,
                crossDevice = crossDevice,
                deviceIds = ids,
                isOnline = online
            )
            if (res.isSuccess) {
                _focusSecondsLeft.value = safeDuration * 60L
                if (!online) {
                    _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                        "جلسه تمرکز در حالت آفلاین شروع شد و پس از اتصال همگام می‌شود."
                    } else {
                        "Focus started offline. Will sync on reconnect."
                    }
                }
            } else {
                _bannerMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to start focus"
            }
        }
    }

    fun updateFocusStatus(session: FocusSession, newStatus: FocusSessionStatus) {
        viewModelScope.launch {
            val left = if (session.status == FocusSessionStatus.ACTIVE.name && session.endsAtEpochMs > 0L) {
                ((session.endsAtEpochMs - System.currentTimeMillis()) / 1000L)
                    .coerceIn(0L, session.durationMinutes * 60L)
            } else {
                _focusSecondsLeft.value.coerceAtLeast(0L)
            }
            repository.updateFocusSessionStatus(
                sessionId = session.id,
                status = newStatus,
                remainingSeconds = if (newStatus == FocusSessionStatus.COMPLETED) 0L else left,
                isOnline = canSyncCloud()
            )
            if (newStatus == FocusSessionStatus.COMPLETED) {
                prefsStore.recordCompletedFocusMinutes(session.durationMinutes)
            }
        }
    }

    private fun syncFocusTicker(active: FocusSession?) {
        lastActiveFocus = active
        focusTickerJob?.cancel()
        if (active == null) {
            _focusSecondsLeft.value = 0L
            return
        }
        if (active.status == FocusSessionStatus.PAUSED.name) {
            _focusSecondsLeft.value = active.remainingSeconds.coerceAtLeast(0L)
            return
        }
        val initialRemaining = ((active.endsAtEpochMs - System.currentTimeMillis()) / 1000L)
            .coerceIn(0L, active.durationMinutes * 60L)
        _focusSecondsLeft.value = initialRemaining
        if (initialRemaining == 0L) {
            viewModelScope.launch {
                repository.updateFocusSessionStatus(
                    sessionId = active.id,
                    status = FocusSessionStatus.COMPLETED,
                    remainingSeconds = 0L,
                    isOnline = canSyncCloud()
                )
                prefsStore.recordCompletedFocusMinutes(active.durationMinutes)
            }
            return
        }
        // Only tick every second while the UI is actually visible in foreground
        if (!isAppInForeground) return
        val startElapsed = SystemClock.elapsedRealtime()
        focusTickerJob = viewModelScope.launch {
            while (isAppInForeground) {
                val elapsedSec = (SystemClock.elapsedRealtime() - startElapsed) / 1000L
                val remaining = (initialRemaining - elapsedSec).coerceAtLeast(0L)
                _focusSecondsLeft.value = remaining
                if (remaining == 0L) {
                    repository.updateFocusSessionStatus(
                        sessionId = active.id,
                        status = FocusSessionStatus.COMPLETED,
                        remainingSeconds = 0L,
                        isOnline = canSyncCloud()
                    )
                    prefsStore.recordCompletedFocusMinutes(active.durationMinutes)
                    break
                }
                delay(1000L)
            }
        }
    }

    fun logEmergencyOverride(packageId: String, durationMinutes: Long, reason: String) {
        viewModelScope.launch {
            val devId = _currentDeviceId.value.ifBlank { "local" }
            val online = canSyncCloud()
            val res = repository.logEmergencyOverride(packageId, durationMinutes, reason, devId, isOnline = online)
            if (res.isSuccess) {
                _shieldApp.value = null
                _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                    if (online) "دسترسی اضطراری برای $durationMinutes دقیقه ثبت شد."
                    else "دسترسی اضطراری به‌صورت محلی ثبت شد و پس از اتصال ارسال می‌شود."
                } else {
                    if (online) "Emergency override logged for $durationMinutes min."
                    else "Override logged locally. Will sync on reconnect."
                }
            }
        }
    }

    fun generateSmartRecommendations() {
        if (_isAnalyzingRecs.value) return
        viewModelScope.launch {
            _isAnalyzingRecs.value = true
            val lang = preferences.value.language
            val policies = (policiesState.value as? UiState.Success)?.data.orEmpty()
            val quotas = (quotasState.value as? UiState.Success)?.data.orEmpty()
            val devices = (devicesState.value as? UiState.Success)?.data.orEmpty()
            val today = FocusSyncRepository.todayDateKey()
            val todayQuotas = quotas.filter { it.dateKey == today || it.dateKey.isBlank() }
            val totalMin = todayQuotas.sumOf { it.consumedMinutes }
                .takeIf { it > 0L } ?: _usageSummary.value.totalMinutesToday

            val result = recommender.generateRecommendations(
                language = lang,
                totalDailyMinutes = totalMin,
                deviceCount = devices.size.coerceAtLeast(1),
                policies = policies,
                quotas = todayQuotas
            )
            if (isCloudAuthenticated) {
                repository.saveRecommendations(result.recommendations)
            } else {
                val baseTs = System.currentTimeMillis()
                _localRecommendations.value = result.recommendations.mapIndexed { idx, rec ->
                    rec.copy(
                        id = rec.id.ifBlank { "local_rec_${baseTs}_$idx" },
                        status = RecommendationStatus.NEW.name
                    )
                }
            }
            _isAnalyzingRecs.value = false
            if (result.notice != null) {
                _bannerMessage.value = result.notice
            }
        }
    }

    fun applyRecommendation(rec: SmartRecommendation) {
        viewModelScope.launch {
            if (rec.suggestedPackageId.isNotBlank()) {
                val label = rec.suggestedAppLabel.ifBlank { rec.suggestedPackageId.substringAfterLast('.') }
                repository.upsertPolicy(
                    AppPolicy(
                        packageId = rec.suggestedPackageId,
                        appLabel = label,
                        category = AppCategory.guessFromPackage(rec.suggestedPackageId, label).name,
                        listType = PolicyListType.LIMITED.name,
                        dailyLimitMinutes = rec.suggestedLimitMinutes.coerceIn(10L, 480L),
                        weeklyLimitMinutes = (rec.suggestedLimitMinutes * 7L).coerceIn(70L, 3360L),
                        sharedQuota = true,
                        enabled = true
                    ),
                    isOnline = canSyncCloud()
                )
            }
            if (isCloudAuthenticated) {
                repository.updateRecommendationStatus(rec.id, RecommendationStatus.APPLIED)
            } else {
                _localRecommendations.value = _localRecommendations.value.map {
                    if (it.id == rec.id) it.copy(status = RecommendationStatus.APPLIED.name) else it
                }
            }
            _bannerMessage.value = if (preferences.value.language == AppLanguage.FA)
                "پیشنهاد با تأیید شما اعمال شد." else "Recommendation applied."
        }
    }

    fun dismissRecommendation(recId: String) {
        if (!isCloudAuthenticated) {
            _localRecommendations.value = _localRecommendations.value.map {
                if (it.id == recId) it.copy(status = RecommendationStatus.DISMISSED.name) else it
            }
            return
        }
        viewModelScope.launch {
            repository.updateRecommendationStatus(recId, RecommendationStatus.DISMISSED)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsStore.setLanguage(language)
            if (canSyncCloud()) repository.updateUserPreferencesRemote(language = language)
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            prefsStore.setThemeMode(themeMode)
            if (canSyncCloud()) repository.updateUserPreferencesRemote(themeMode = themeMode)
        }
    }

    fun setOfflinePolicy(policy: OfflinePolicy) {
        viewModelScope.launch {
            prefsStore.setOfflinePolicy(policy)
            if (canSyncCloud()) repository.updateUserPreferencesRemote(offlinePolicy = policy)
        }
    }

    fun setBatteryProfile(profile: BatteryProfile) {
        viewModelScope.launch {
            prefsStore.setBatteryProfile(profile)
        }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setReduceMotion(enabled)
            if (canSyncCloud()) repository.updateUserPreferencesRemote(reduceMotion = enabled)
        }
    }

    fun setBlurEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setBlurEnabled(enabled)
            if (canSyncCloud()) repository.updateUserPreferencesRemote(blurEnabled = enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setNotificationsEnabled(enabled) }
    }

    fun setBreakRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setBreakRemindersEnabled(enabled) }
    }

    fun setMindfulPauseEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setMindfulPauseEnabled(enabled) }
    }

    fun setBedtimeConfig(enabled: Boolean, startMin: Int, endMin: Int, dndEnabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setBedtimeConfig(enabled, startMin, endMin, dndEnabled)
        }
    }

    fun setDailyFocusGoalMinutes(minutes: Long) {
        viewModelScope.launch { prefsStore.setDailyFocusGoalMinutes(minutes) }
    }

    fun setDailyScreenTimeGoalMinutes(minutes: Long) {
        viewModelScope.launch { prefsStore.setDailyScreenTimeGoalMinutes(minutes) }
    }

    fun setActiveProfile(profile: FocusProfile) {
        viewModelScope.launch { prefsStore.setActiveProfile(profile) }
    }

    /**
     * Unified list of active & saved timer rules, seamlessly combining locally stored
     * multi-app/category rules with any existing cloud-synced [AppPolicy] records.
     */
    val limitTimers: StateFlow<List<LimitTimerRule>> = combine(
        storedLimitRules,
        policiesState,
        installedApps
    ) { localRules, polState, apps ->
        val policies = (polState as? UiState.Success)?.data.orEmpty()
        val coveredPackages = localRules.flatMap { it.effectivePackages(apps) }.toSet()
        val fallbackRules = policies
            .filter { it.packageId !in coveredPackages }
            .map { p ->
                val hasCustomSchedule = p.scheduleStartMin > 0L || p.scheduleEndMin < 1439L || p.scheduleDaysMask in 1L..126L
                val schedules = if (hasCustomSchedule) {
                    listOf(
                        TimerSchedule(
                            id = "pol_sch_${p.packageId}",
                            startMin = p.scheduleStartMin.toInt().coerceIn(0, 1439),
                            endMin = p.scheduleEndMin.toInt().coerceIn(0, 1439),
                            daysMask = p.scheduleDaysMask.toInt().coerceIn(0, 127),
                            enabled = true
                        )
                    )
                } else emptyList()
                LimitTimerRule(
                    id = "pol_${p.id.ifBlank { p.packageId }}",
                    name = p.appLabel,
                    packageIds = listOf(p.packageId),
                    categories = emptyList(),
                    listType = PolicyListType.fromRaw(p.listType),
                    dailyLimitMinutes = p.dailyLimitMinutes,
                    weeklyLimitMinutes = p.weeklyLimitMinutes,
                    maxLaunchesPerDay = p.maxLaunchesPerDay,
                    minCooldownMinutes = p.minCooldownMinutes,
                    alertMinutesBefore = listOf(1, 5, 10),
                    schedules = schedules,
                    sharedQuota = p.sharedQuota,
                    strictLocked = p.strictLocked,
                    holidayExempt = p.holidayExempt,
                    enabled = p.enabled,
                    updatedAtEpochMs = 0L
                )
            }
        localRules + fallbackRules
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun saveLimitTimerRule(rule: LimitTimerRule, previousRule: LimitTimerRule? = null) {
        viewModelScope.launch {
            val apps = _installedApps.value
            val normalizedRule = rule.copy(
                id = rule.id.ifBlank { "rule_${System.currentTimeMillis()}" },
                updatedAtEpochMs = System.currentTimeMillis()
            )
            limitTimersStore?.upsertRule(normalizedRule)

            val online = canSyncCloud()
            val existingPolicies = (policiesState.value as? UiState.Success)?.data.orEmpty()
            val targetPackages = normalizedRule.effectivePackages(apps)
            val prevPackages = previousRule?.effectivePackages(apps).orEmpty()

            // Remove policies for packages dropped during edit (only if no other rule keeps them)
            val otherCovered = storedLimitRules.value
                .filter { it.id != normalizedRule.id }
                .flatMap { it.effectivePackages(apps) }
                .toSet()
            prevPackages.filter { it !in targetPackages && it !in otherCovered }.forEach { droppedPkg ->
                val dropPolicy = existingPolicies.firstOrNull { it.packageId == droppedPkg }
                if (dropPolicy != null) {
                    repository.deletePolicy(dropPolicy.id.ifBlank { droppedPkg }, isOnline = online)
                }
            }

            val schedule = normalizedRule.primarySchedule()
            val startMin = (schedule?.startMin ?: 0).toLong().coerceIn(0L, 1439L)
            val endMin = (schedule?.endMin ?: 1439).toLong().coerceIn(0L, 1439L)
            val daysMask = (schedule?.daysMask ?: 127).toLong().coerceIn(0L, 127L)

            targetPackages.forEach { pkg ->
                val app = apps.firstOrNull { it.packageId == pkg }
                val current = existingPolicies.firstOrNull { it.packageId == pkg }
                val cat = app?.category ?: current?.let { AppCategory.fromRaw(it.category) } ?: AppCategory.OTHER
                val label = app?.label ?: current?.appLabel ?: pkg.substringAfterLast('.')
                val updatedPolicy = (current ?: AppPolicy(
                    packageId = pkg,
                    appLabel = label,
                    category = cat.name
                )).copy(
                    appLabel = label,
                    category = cat.name,
                    listType = normalizedRule.listType.name,
                    dailyLimitMinutes = normalizedRule.dailyLimitMinutes.coerceIn(0L, 1440L),
                    weeklyLimitMinutes = normalizedRule.weeklyLimitMinutes.coerceIn(0L, 10080L),
                    sharedQuota = normalizedRule.sharedQuota,
                    maxLaunchesPerDay = normalizedRule.maxLaunchesPerDay.coerceIn(0L, 500L),
                    minCooldownMinutes = normalizedRule.minCooldownMinutes.coerceIn(0L, 180L),
                    scheduleStartMin = startMin,
                    scheduleEndMin = endMin,
                    scheduleDaysMask = daysMask,
                    holidayExempt = normalizedRule.holidayExempt,
                    strictLocked = normalizedRule.strictLocked,
                    enabled = normalizedRule.enabled
                )
                repository.upsertPolicy(updatedPolicy, isOnline = online)
            }
            if (online) refreshOfflineReservations()
            _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                if (online) "محدودیت ذخیره و همگام شد." else "محدودیت به‌صورت محلی ذخیره شد."
            } else {
                if (online) "Timer saved and synced." else "Timer saved locally."
            }
        }
    }

    fun toggleLimitTimerRule(rule: LimitTimerRule, enabled: Boolean) {
        saveLimitTimerRule(rule.copy(enabled = enabled), previousRule = rule)
    }

    fun duplicateLimitTimerRule(rule: LimitTimerRule) {
        viewModelScope.launch {
            val isFa = preferences.value.language == AppLanguage.FA
            val suffix = if (isFa) " (کپی)" else " (Copy)"
            val baseTitle = rule.displayTitle(_installedApps.value, isFa)
            val copy = rule.copy(
                id = "rule_${System.currentTimeMillis()}",
                name = (baseTitle + suffix).take(60),
                enabled = false,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            // Keep duplicate disabled in local store so it does not silently overwrite the active rule's AppPolicy
            limitTimersStore?.upsertRule(copy)
            _bannerMessage.value = if (isFa) {
                "کپی قانون به‌صورت غیرفعال ساخته شد تا با قانون اصلی تداخل نداشته باشد."
            } else {
                "Duplicate saved as disabled to avoid conflicting with the active rule."
            }
        }
    }

    fun deleteLimitTimerRule(rule: LimitTimerRule) {
        viewModelScope.launch {
            val apps = _installedApps.value
            val online = canSyncCloud()
            limitTimersStore?.deleteRule(rule.id)
            val otherCovered = storedLimitRules.value
                .filter { it.id != rule.id }
                .flatMap { it.effectivePackages(apps) }
                .toSet()
            val existingPolicies = (policiesState.value as? UiState.Success)?.data.orEmpty()
            val categoryMatchPackages = if (rule.categories.isNotEmpty() && apps.isEmpty()) {
                existingPolicies
                    .filter { WellbeingAppCategory.fromAppCategory(AppCategory.fromRaw(it.category)) in rule.categories }
                    .map { it.packageId }
            } else emptyList()
            (rule.effectivePackages(apps) + categoryMatchPackages)
                .distinct()
                .filter { it !in otherCovered }
                .forEach { pkg ->
                    val pol = existingPolicies.firstOrNull { it.packageId == pkg }
                    if (pol != null) {
                        repository.deletePolicy(pol.id.ifBlank { pkg }, isOnline = online)
                    }
                }
            _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                "محدودیت حذف شد."
            } else {
                "Timer deleted."
            }
        }
    }

    fun applyGroupLimit(category: AppCategory, dailyLimitMinutes: Long) {
        viewModelScope.launch {
            val existingPolicies = (policiesState.value as? UiState.Success)?.data.orEmpty()
            val appsInCat = _installedApps.value.filter { it.category == category }
            val online = canSyncCloud()
            appsInCat.forEach { app ->
                val current = existingPolicies.firstOrNull { it.packageId == app.packageId }
                val updated = (current ?: AppPolicy(
                    packageId = app.packageId,
                    appLabel = app.label,
                    category = category.name,
                    sharedQuota = true,
                    enabled = true
                )).copy(
                    listType = PolicyListType.LIMITED.name,
                    dailyLimitMinutes = dailyLimitMinutes.coerceIn(0L, 480L),
                    weeklyLimitMinutes = (dailyLimitMinutes * 7L).coerceAtMost(10080L),
                    enabled = true
                )
                repository.upsertPolicy(updated, isOnline = online)
            }
            if (online) refreshOfflineReservations()
            _bannerMessage.value = if (preferences.value.language == AppLanguage.FA) {
                "محدودیت گروهی برای ${category.labelFa} اعمال شد."
            } else {
                "Group limit applied to ${category.labelEn}."
            }
        }
    }

    fun deleteReports() {
        viewModelScope.launch {
            val res = repository.deleteUsageReports()
            _bannerMessage.value = if (res.isSuccess) {
                if (preferences.value.language == AppLanguage.FA) "گزارش‌های مصرف حذف شدند." else "Usage reports deleted."
            } else res.exceptionOrNull()?.localizedMessage ?: "Delete failed"
        }
    }

    fun deleteAllAccountData(onDone: () -> Unit) {
        viewModelScope.launch {
            val res = repository.deleteAccountData()
            if (res.isSuccess) onDone()
        }
    }

    override fun onCleared() {
        super.onCleared()
        focusTickerJob?.cancel()
        networkMonitor.unregister()
    }
}
