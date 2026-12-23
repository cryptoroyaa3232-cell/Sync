package com.example.viewmodel

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.example.ai.AiActionType
import com.example.ai.AiChatMessage
import com.example.ai.GeminiAgentController
import com.example.ai.PendingAiAction
import com.example.data.local.AppPreferences
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.LocalFamilyConfig
import com.example.data.local.LocalLanStore
import com.example.data.local.LocalPreferencesStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.CommandType
import com.example.data.model.DeviceMode
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.FocusProfile
import com.example.data.model.FocusSessionStatus
import com.example.data.model.OfflinePolicy
import com.example.data.model.PolicyListType
import com.example.data.model.TamperEvent
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.example.data.model.ThemeMode
import com.example.enforcement.AntiCheatGuard
import com.example.enforcement.AppBlockingService
import com.example.enforcement.DeviceTelemetryHelper
import com.example.enforcement.EnforcementScheduler
import com.example.network.LanCommandPacket
import com.example.network.LanSyncEngine
import com.example.security.ParentPinManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class AiUndoSnapshot(
    val previousPrefs: AppPreferences,
    val previousPolicies: List<AppPolicy>
)

/**
 * Modular coordinator handling:
 *  - Zero-Firebase Parent/Child local onboarding & salted PIN lockout
 *  - Local Wi-Fi / Hotspot LAN HTTP sync engine (HMAC-signed + replay-proof)
 *  - Full-access Gemini AI Agent with mandatory user confirmation & undo snapshot
 */
class FamilyAndAiCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val viewModel: FocusSyncViewModel,
    private val prefsStore: LocalPreferencesStore,
    private val extensionQuotaStore: ExtensionQuotaStore
) {
    val lanStore = LocalLanStore(context.applicationContext)
    val lanSyncEngine = LanSyncEngine(context.applicationContext)
    private val geminiAgent = GeminiAgentController()

    val familyConfig: StateFlow<LocalFamilyConfig> = lanStore.configFlow
        .stateIn(scope, SharingStarted.Eagerly, LocalFamilyConfig())

    private val cachedExtensionState: StateFlow<ExtensionQuotaState> = extensionQuotaStore.stateFlow
        .stateIn(scope, SharingStarted.Eagerly, ExtensionQuotaState())

    private val _lanServerRunning = MutableStateFlow(false)
    val lanServerRunning: StateFlow<Boolean> = _lanServerRunning.asStateFlow()

    private val _lanServerAddress = MutableStateFlow<String?>(null)
    val lanServerAddress: StateFlow<String?> = _lanServerAddress.asStateFlow()

    val lanQrPayload: StateFlow<String?> = kotlinx.coroutines.flow.combine(
        familyConfig,
        _lanServerAddress,
        _lanServerRunning
    ) { cfg, serverAddr, _ ->
        if (cfg.activePairCode.isBlank() || cfg.activePairCodeExpiresMs <= System.currentTimeMillis()) {
            null
        } else {
            val ip = serverAddr?.substringBefore(":")?.takeIf { it.isNotBlank() }
                ?: LanSyncEngine.getLocalIpv4Address()
            if (ip.isBlank()) null
            else LanSyncEngine.buildLanQrUri(
                host = ip,
                port = lanSyncEngine.activePort,
                code = cfg.activePairCode,
                secretHex = cfg.lanSharedSecret,
                familyName = cfg.familyName
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val _isLanBusy = MutableStateFlow(false)
    val isLanBusy: StateFlow<Boolean> = _isLanBusy.asStateFlow()

    private val _lanError = MutableStateFlow<String?>(null)
    val lanError: StateFlow<String?> = _lanError.asStateFlow()

    private val _lastLanRttMs = MutableStateFlow<Long?>(null)
    val lastLanRttMs: StateFlow<Long?> = _lastLanRttMs.asStateFlow()

    private val _sharedLanUsage = MutableStateFlow<Map<String, Long>>(emptyMap())
    val sharedLanUsage: StateFlow<Map<String, Long>> = _sharedLanUsage.asStateFlow()

    private val _isLanServerManuallyPaused = MutableStateFlow(false)

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    private val _isTestingGeminiKey = MutableStateFlow(false)
    val isTestingGeminiKey: StateFlow<Boolean> = _isTestingGeminiKey.asStateFlow()

    private val _geminiKeyTestOk = MutableStateFlow<Boolean?>(null)
    val geminiKeyTestOk: StateFlow<Boolean?> = _geminiKeyTestOk.asStateFlow()

    private val _geminiKeyTestMsg = MutableStateFlow<String?>(null)
    val geminiKeyTestMsg: StateFlow<String?> = _geminiKeyTestMsg.asStateFlow()

    private val _availableGeminiModels = MutableStateFlow(GeminiAgentController.FALLBACK_MODELS)
    val availableGeminiModels: StateFlow<List<com.example.ai.GeminiModelInfo>> = _availableGeminiModels.asStateFlow()

    private val _isLoadingGeminiModels = MutableStateFlow(false)
    val isLoadingGeminiModels: StateFlow<Boolean> = _isLoadingGeminiModels.asStateFlow()

    private val _geminiModelsError = MutableStateFlow<String?>(null)
    val geminiModelsError: StateFlow<String?> = _geminiModelsError.asStateFlow()

    private val _onlineRecommendations = MutableStateFlow<List<com.example.ai.GeminiModelRecommendation>>(emptyList())
    val onlineRecommendations: StateFlow<List<com.example.ai.GeminiModelRecommendation>> = _onlineRecommendations.asStateFlow()

    private val _isSearchingOnlineModels = MutableStateFlow(false)
    val isSearchingOnlineModels: StateFlow<Boolean> = _isSearchingOnlineModels.asStateFlow()

    private val _chatSessions = MutableStateFlow<List<com.example.ai.AiChatSession>>(emptyList())
    val chatSessions: StateFlow<List<com.example.ai.AiChatSession>> = _chatSessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _canUndoAi = MutableStateFlow(false)
    val canUndoAi: StateFlow<Boolean> = _canUndoAi.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var lastUndoSnapshot: AiUndoSnapshot? = null
    private var childSyncJob: Job? = null
    private var lastReportedTamperCount = 0

    val discoveredLanPeers = lanSyncEngine.discoveredPeers

    init {
        viewModel.onLocalPoliciesChangedForLanPush = { updated ->
            pushPoliciesToLanPeers(updated)
        }
        viewModel.onLocalExtensionsChangedForLanPush = { updated ->
            pushExtensionsToLanPeers(updated)
        }
        viewModel.onLanPingRequest = {
            pingFirstReachableLanPeer()
        }
        scope.launch {
            familyConfig.collect { cfg ->
                if (!cfg.setupCompleted) return@collect
                when (cfg.deviceMode) {
                    DeviceMode.PARENT -> {
                        stopChildSyncLoop()
                        if (!_lanServerRunning.value && !_isLanServerManuallyPaused.value) {
                            startParentLanServer()
                        }
                    }
                    DeviceMode.CHILD -> {
                        lanSyncEngine.stopParentServer()
                        _lanServerRunning.value = false
                        if (cfg.isPairedChild && childSyncJob?.isActive != true) {
                            startChildSyncLoop()
                        }
                    }
                    DeviceMode.PERSONAL -> {
                        val hasActiveLanLink = cfg.isPairedLanPeer ||
                            cfg.managedDevices.isNotEmpty() ||
                            cfg.activePairCodeExpiresMs > System.currentTimeMillis()
                        if (hasActiveLanLink && !_lanServerRunning.value && !_isLanServerManuallyPaused.value) {
                            startParentLanServer()
                        }
                        if (cfg.isPairedLanPeer) {
                            if (childSyncJob?.isActive != true) startChildSyncLoop()
                        } else {
                            stopChildSyncLoop()
                        }
                    }
                }
            }
        }
    }

    fun toggleLanServer(enable: Boolean) {
        _isLanServerManuallyPaused.value = !enable
        val isFa = viewModel.preferences.value.language == AppLanguage.FA
        if (enable) {
            startParentLanServer()
            _statusBanner.value = if (isFa) {
                "سرور امن وای‌فای محلی (AES-256-GCM) روشن شد."
            } else {
                "Encrypted local Wi-Fi server started."
            }
        } else {
            lanSyncEngine.stopParentServer()
            _lanServerRunning.value = false
            _lanServerAddress.value = null
            _statusBanner.value = if (isFa) {
                "سرور وای‌فای محلی برای ذخیره باتری متوقف شد."
            } else {
                "Local Wi-Fi server paused to save battery."
            }
        }
    }

    fun scanLanPeers() {
        val isFa = viewModel.preferences.value.language == AppLanguage.FA
        if (!LanSyncEngine.isWifiOrHotspotConnected(context)) {
            _lanError.value = if (isFa) {
                "ابتدا به یک شبکه وای‌فای یا هات‌اسپات متصل شوید."
            } else {
                "Connect to Wi-Fi or turn on hotspot first."
            }
            return
        }
        _lanError.value = null
        lanSyncEngine.startDiscovery(scope, viewModel.currentDeviceId.value)
        _statusBanner.value = if (isFa) {
            "در حال جستجوی دستگاه‌ها روی وای‌فای محلی..."
        } else {
            "Scanning local Wi-Fi for Focus devices..."
        }
    }

    fun pingLanNow() {
        scope.launch {
            val rtt = pingFirstReachableLanPeer()
            _lastLanRttMs.value = rtt
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            if (rtt != null) {
                _lanError.value = null
                _statusBanner.value = if (isFa) "پاسخ شبکه محلی: $rtt میلی‌ثانیه" else "LAN reply: ${rtt}ms"
            } else {
                val msg = if (isFa) {
                    "همتایی در شبکه محلی پاسخ نداد. بررسی کنید هر دو گوشی روی یک وای‌فای یا هات‌اسپات باشند."
                } else {
                    "No LAN peer responded. Make sure both phones share the same Wi-Fi or hotspot."
                }
                _lanError.value = msg
                _statusBanner.value = msg
            }
        }
    }

    fun setEnforceSharedLocksOnSelf(enabled: Boolean) {
        scope.launch {
            lanStore.setEnforceSharedLocksOnSelf(enabled)
            AppBlockingService.refreshIfRunning(context)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (enabled) {
                if (isFa) "اعمال قفل‌های مشترک روی این گوشی فعال شد." else "Shared locks will also enforce on this phone."
            } else {
                if (isFa) "این گوشی فقط نقش کنترل‌کننده دارد (خودش قفل نمی‌شود)." else "This phone is now controller-only."
            }
        }
    }

    private fun resolvePeerPort(host: String, fallbackPort: Int = LanSyncEngine.DEFAULT_PORT): Int {
        val clean = LanSyncEngine.sanitizeHost(host)
        return lanSyncEngine.discoveredPeers.value
            .firstOrNull { LanSyncEngine.sanitizeHost(it.host) == clean }
            ?.port ?: fallbackPort
    }

    private fun collectLanTargets(cfg: LocalFamilyConfig): Set<Pair<String, Int>> {
        return buildSet {
            if (cfg.lanParentHost.isNotBlank()) {
                add(LanSyncEngine.sanitizeHost(cfg.lanParentHost) to cfg.lanParentPort)
            }
            cfg.managedDevices.forEach { d ->
                if (d.lanAddress.isNotBlank()) {
                    val (h, p) = LanSyncEngine.parseHostPort(d.lanAddress, resolvePeerPort(d.lanAddress))
                    add(h to p)
                }
            }
            lanSyncEngine.discoveredPeers.value.forEach { peer ->
                add(LanSyncEngine.sanitizeHost(peer.host) to peer.port)
            }
        }
    }

    private fun pushPoliciesToLanPeers(policies: List<AppPolicy>) {
        if (policies.isEmpty()) return
        scope.launch {
            val cfg = familyConfig.value
            if (cfg.lanSharedSecret.isBlank()) return@launch
            val extSnapshot = cachedExtensionState.value
            collectLanTargets(cfg).forEach { (host, port) ->
                val res = lanSyncEngine.sendInstantPush(
                    host = host,
                    port = port,
                    sharedSecret = cfg.lanSharedSecret,
                    policies = policies,
                    extensionState = extSnapshot
                )
                res.onSuccess { acks -> viewModel.recordLanAcks(acks) }
            }
        }
    }

    private fun pushExtensionsToLanPeers(state: ExtensionQuotaState) {
        scope.launch {
            val cfg = familyConfig.value
            if (cfg.lanSharedSecret.isBlank()) return@launch
            collectLanTargets(cfg).forEach { (host, port) ->
                lanSyncEngine.sendInstantPush(
                    host = host,
                    port = port,
                    sharedSecret = cfg.lanSharedSecret,
                    policies = emptyList(),
                    extensionState = state
                )
            }
        }
    }

    private suspend fun applyIncomingExtensionState(remote: ExtensionQuotaState) {
        val changed = extensionQuotaStore.mergeRemoteState(remote)
        if (changed) {
            val latest = extensionQuotaStore.getState()
            val now = System.currentTimeMillis()
            val dateKey = com.example.data.model.ExtensionQuotaManager.currentDateKey(now)
            latest.activeExtensions.values.forEach { ext ->
                if (ext.isActive(now, dateKey)) {
                    EnforcementScheduler.scheduleExtensionExpiry(context, ext.packageId, ext.expiresAtEpochMs)
                }
            }
            AppBlockingService.startIfPermitted(context)
            AppBlockingService.refreshIfRunning(context)
        }
    }

    private suspend fun pingFirstReachableLanPeer(): Long? {
        val cfg = familyConfig.value
        val targets = buildList {
            if (cfg.lanParentHost.isNotBlank()) {
                add(LanSyncEngine.sanitizeHost(cfg.lanParentHost) to cfg.lanParentPort)
            }
            cfg.managedDevices.forEach { d ->
                if (d.lanAddress.isNotBlank()) {
                    val (h, p) = LanSyncEngine.parseHostPort(d.lanAddress, resolvePeerPort(d.lanAddress))
                    add(h to p)
                }
            }
            lanSyncEngine.discoveredPeers.value.forEach { peer ->
                add(LanSyncEngine.sanitizeHost(peer.host) to peer.port)
            }
        }.distinct()
        for ((host, port) in targets) {
            val res = lanSyncEngine.sendPing(host, port)
            if (res.isSuccess) return res.getOrNull()
        }
        return null
    }

    fun consumeStatusBanner() {
        _statusBanner.value = null
    }

    fun clearLanError() {
        _lanError.value = null
    }

    fun completeOnboarding(mode: DeviceMode, familyName: String, deviceName: String, rawPin: String) {
        scope.launch {
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            var salt = ""
            var hash = ""
            if (rawPin.isNotBlank() && ParentPinManager.isValidPinFormat(rawPin)) {
                salt = ParentPinManager.generateSaltHex()
                hash = ParentPinManager.hashPin(rawPin, salt)
            }
            lanStore.completeOnboarding(
                mode = mode,
                familyName = familyName,
                deviceName = deviceName,
                pinHash = hash,
                pinSalt = salt
            )
            prefsStore.setOnboardingDismissed(true)
            if (mode == DeviceMode.PARENT) {
                prefsStore.setRemoteDeviceLocked(false)
                startParentLanServer()
                _statusBanner.value = if (isFa) {
                    "حالت والد فعال شد؛ هیچ محدودیتی روی این گوشی اعمال نمی‌شود."
                } else {
                    "Parent mode active — this phone will never restrict itself."
                }
            } else if (mode == DeviceMode.CHILD) {
                AppBlockingService.startIfPermitted(context)
                _statusBanner.value = if (isFa) {
                    "گوشی کودک آماده اتصال به گوشی والد از طریق وای‌فای محلی است."
                } else {
                    "Child mode ready — pair with the Parent phone over Wi-Fi."
                }
            } else {
                _statusBanner.value = if (isFa) "حالت شخصی فعال شد." else "Personal mode active."
            }
        }
    }

    suspend fun verifyParentPinAndTrackAttempt(enteredPin: String): Boolean {
        val cfg = lanStore.getSnapshot()
        if (!cfg.hasParentPin) return true
        val nowElapsed = SystemClock.elapsedRealtime()
        if (ParentPinManager.remainingLockoutSeconds(cfg.pinLockoutUntilElapsedMs, nowElapsed) > 0L) {
            return false
        }
        val ok = ParentPinManager.verifyPin(enteredPin, cfg.parentPinSalt, cfg.parentPinHash)
        if (ok) {
            if (ParentPinManager.needsRehash(cfg.parentPinHash)) {
                val newSalt = ParentPinManager.generateSaltHex()
                val newHash = ParentPinManager.hashPin(enteredPin, newSalt)
                lanStore.setParentPin(newHash, newSalt)
            } else {
                lanStore.recordPinAttemptResult(0, 0L)
            }
        } else {
            val fails = cfg.pinFailedAttempts + 1
            val lockUntil = ParentPinManager.computeLockoutUntilElapsed(fails, nowElapsed)
            lanStore.recordPinAttemptResult(fails, lockUntil)
            if (fails >= 3) {
                lanStore.appendTamperEvent(
                    TamperEvent(
                        id = "pin_${System.currentTimeMillis()}",
                        eventType = TamperEventType.FORCE_STOP.name,
                        deviceId = viewModel.currentDeviceId.value.ifBlank { "local" },
                        detail = "Repeated wrong Parent PIN attempts ($fails)",
                        severity = TamperSeverity.CRITICAL.name
                    )
                )
            }
        }
        return ok
    }

    fun setParentPin(newPin: String) {
        scope.launch {
            if (!ParentPinManager.isValidPinFormat(newPin)) return@launch
            val salt = ParentPinManager.generateSaltHex()
            val hash = ParentPinManager.hashPin(newPin, salt)
            lanStore.setParentPin(hash, salt)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) "رمز والد با موفقیت ذخیره شد." else "Parent PIN updated."
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        scope.launch {
            val cfg = familyConfig.value
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            if (!enabled && cfg.deviceMode == DeviceMode.CHILD) {
                _statusBanner.value = if (isFa) {
                    "در حالت کودک، قفل پین اجباری است و قابل غیرفعال‌سازی نیست."
                } else {
                    "App-wide PIN lock is mandatory in Child mode."
                }
                return@launch
            }
            lanStore.setAppLockEnabled(enabled)
            _statusBanner.value = if (enabled) {
                if (isFa) "قفل پین روی تمام بخش‌های برنامه فعال شد." else "App-wide PIN lock enabled."
            } else {
                if (isFa) "قفل پین هنگام ورود غیرفعال شد." else "App-wide PIN lock disabled."
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        scope.launch {
            lanStore.setBiometricEnabled(enabled)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (enabled) {
                if (isFa) "ورود با اثر انگشت / بیومتریک فعال شد." else "Biometric unlock enabled."
            } else {
                if (isFa) "ورود با اثر انگشت غیرفعال شد." else "Biometric unlock disabled."
            }
        }
    }

    fun setStrictDelayEnabled(enabled: Boolean) {
        scope.launch {
            lanStore.setStrictDelayEnabled(enabled)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (enabled) {
                if (isFa) "تأخیر امنیتی ۵ دقیقه‌ای برای قوانین سخت‌گیرانه فعال شد." else "5-minute strict rule cooldown enabled."
            } else {
                if (isFa) "تأخیر امنیتی ۵ دقیقه‌ای غیرفعال شد." else "5-minute strict rule cooldown disabled."
            }
        }
    }

    fun startStrictUnlockCooldown(key: String, durationMs: Long = STRICT_UNLOCK_DELAY_MS) {
        scope.launch {
            val unlockAt = SystemClock.elapsedRealtime() + durationMs.coerceAtLeast(1_000L)
            lanStore.setPendingStrictUnlock(key, unlockAt)
        }
    }

    fun cancelStrictUnlock(key: String) {
        scope.launch {
            lanStore.clearPendingStrictUnlock(key)
        }
    }

    fun remainingStrictUnlockSeconds(key: String, nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        val target = familyConfig.value.pendingStrictUnlocks[key] ?: return -1L
        val diff = target - nowElapsedMs
        return if (diff <= 0L) 0L else (diff + 999L) / 1000L
    }

    companion object {
        const val STRICT_UNLOCK_DELAY_MS = 5L * 60L * 1000L
    }

    fun switchDeviceMode(newMode: DeviceMode) {
        scope.launch {
            lanStore.setDeviceMode(newMode)
            val cfg = familyConfig.value
            when (newMode) {
                DeviceMode.PARENT -> {
                    prefsStore.setRemoteDeviceLocked(false)
                    startParentLanServer()
                }
                DeviceMode.CHILD -> {
                    lanSyncEngine.stopParentServer()
                    _lanServerRunning.value = false
                    AppBlockingService.startIfPermitted(context)
                }
                DeviceMode.PERSONAL -> {
                    if (cfg.isPairedLanPeer || cfg.managedDevices.isNotEmpty()) {
                        if (!_lanServerRunning.value && !_isLanServerManuallyPaused.value) {
                            startParentLanServer()
                        }
                        if (cfg.isPairedLanPeer && childSyncJob?.isActive != true) {
                            startChildSyncLoop()
                        }
                    }
                }
            }
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = when (newMode) {
                DeviceMode.PARENT -> if (isFa) "نقش دستگاه به والد تغییر کرد." else "Switched to Parent mode."
                DeviceMode.CHILD -> if (isFa) "نقش دستگاه به کودک تغییر کرد." else "Switched to Child mode."
                DeviceMode.PERSONAL -> if (isFa) "نقش دستگاه به شخصی تغییر کرد." else "Switched to Personal mode."
            }
        }
    }

    fun startParentLanServer() {
        lanSyncEngine.startParentServer(
            scope = scope,
            port = familyConfig.value.lanParentPort.coerceIn(1024, 65535),
            familyNameProvider = { familyConfig.value.familyName.ifBlank { "Family" } },
            activeCodeProvider = {
                val cfg = familyConfig.value
                cfg.activePairCode to cfg.activePairCodeExpiresMs
            },
            sharedSecretProvider = { familyConfig.value.lanSharedSecret },
            policiesProvider = { currentPolicies() },
            onChildPaired = { dev ->
                scope.launch {
                    lanStore.upsertManagedDevice(dev)
                    val isFa = viewModel.preferences.value.language == AppLanguage.FA
                    _statusBanner.value = if (isFa) {
                        "گوشی ${dev.deviceName} با موفقیت متصل شد."
                    } else {
                        "${dev.deviceName} paired over Wi-Fi."
                    }
                }
            },
            onChildHeartbeat = { devId, name, usageMin, battery, charging, address, tampers ->
                scope.launch {
                    val existing = familyConfig.value.managedDevices.firstOrNull { it.id == devId }
                    val fallbackPeerName = if (familyConfig.value.deviceMode == DeviceMode.PERSONAL) "Peer Phone" else "Child"
                    val updated = (existing ?: DeviceRecord(id = devId, deviceName = name)).copy(
                        deviceName = name.ifBlank { existing?.deviceName ?: fallbackPeerName },
                        role = DeviceRole.MEMBER.name,
                        status = DeviceStatus.ONLINE.name,
                        todayUsageMinutes = usageMin,
                        batteryPct = battery,
                        isCharging = charging,
                        lanAddress = address,
                        lastSyncEpochMs = System.currentTimeMillis()
                    )
                    lanStore.upsertManagedDevice(updated)
                    tampers.forEach { detail ->
                        if (detail.isNotBlank()) {
                            lanStore.appendTamperEvent(
                                TamperEvent(
                                    id = "ct_${System.currentTimeMillis()}_${detail.hashCode()}",
                                    eventType = TamperEventType.PERMISSION_REVOKED.name,
                                    deviceId = devId,
                                    detail = detail,
                                    severity = TamperSeverity.CRITICAL.name
                                )
                            )
                        }
                    }
                }
            },
            onServerState = { running, address ->
                _lanServerRunning.value = running
                _lanServerAddress.value = address
            },
            onIncomingPolicies = { incoming, remoteIp ->
                scope.launch {
                    viewModel.ingestSyncedPolicies(incoming, "LAN:$remoteIp")
                }
            },
            onIncomingAck = { ack ->
                viewModel.recordLanAcks(listOf(ack))
            },
            onIncomingCommand = { cmd ->
                scope.launch {
                    executeLanCommand(cmd, viewModel.currentDeviceId.value, familyConfig.value)
                }
            },
            onSharedUsageUpdated = { merged ->
                _sharedLanUsage.value = merged
            },
            extensionStateProvider = { cachedExtensionState.value },
            onIncomingExtensionState = { incomingExt ->
                scope.launch {
                    applyIncomingExtensionState(incomingExt)
                }
            }
        )
    }

    fun generateLanPairingOffer() {
        scope.launch {
            _isLanBusy.value = true
            _lanError.value = null
            try {
                val code = ParentPinManager.generatePairingCode()
                val secret = familyConfig.value.lanSharedSecret.ifBlank { ParentPinManager.generateSharedSecretHex() }
                val expires = System.currentTimeMillis() + 10L * 60_000L
                lanStore.savePairingOffer(code, secret, expires)
                if (!_lanServerRunning.value) {
                    startParentLanServer()
                }
                val ip = _lanServerAddress.value?.substringBefore(":")?.takeIf { it.isNotBlank() }
                    ?: LanSyncEngine.getLocalIpv4Address()
                if (ip.isBlank()) {
                    val isFa = viewModel.preferences.value.language == AppLanguage.FA
                    _lanError.value = if (isFa) {
                        "اتصال وای‌فای یا هات‌اسپات یافت نشد. گوشی را به وای‌فای یا هات‌اسپات متصل کرده و دوباره تلاش کنید."
                    } else {
                        "No Wi-Fi or hotspot IP detected. Connect to Wi-Fi or turn on hotspot, then retry."
                    }
                }
            } finally {
                _isLanBusy.value = false
            }
        }
    }

    fun buildCurrentLanQrPayload(): String? = lanQrPayload.value

    fun pairChildViaLan(rawQrOrHost: String, manualCode: String, deviceName: String, onSuccess: () -> Unit) {
        scope.launch {
            _isLanBusy.value = true
            _lanError.value = null
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            try {
                val parsed = LanSyncEngine.parseLanPairingInput(rawQrOrHost)
                val host: String
                val port: Int
                val code: String
                val familyHint: String
                if (parsed != null) {
                    host = parsed.host
                    port = parsed.port
                    code = parsed.code
                    familyHint = parsed.familyName
                } else {
                    val (parsedHost, parsedPort) = LanSyncEngine.parseHostPort(rawQrOrHost, LanSyncEngine.DEFAULT_PORT)
                    host = parsedHost
                    port = parsedPort
                    code = manualCode.filter(Char::isDigit)
                    familyHint = "Family"
                }
                if (host.isBlank() || code.length != 6) {
                    _lanError.value = if (isFa) {
                        "آدرس IP والد یا کد ۶ رقمی نامعتبر است."
                    } else {
                        "Enter a valid parent IP address and 6-digit code."
                    }
                    return@launch
                }
                val battery = DeviceTelemetryHelper.readBattery(context)
                val devId = viewModel.currentDeviceId.value.ifBlank { prefsStore.getOrCreateDeviceId() }
                val safeName = deviceName.trim().ifBlank { "${Build.MANUFACTURER} ${Build.MODEL}".take(32) }
                val res = lanSyncEngine.pairChildToParent(
                    host = host,
                    port = port,
                    code = code,
                    deviceId = devId,
                    deviceName = safeName,
                    model = Build.MODEL ?: "Android",
                    batteryPct = battery.percentage,
                    isCharging = battery.isCharging
                )
                if (res.isSuccess) {
                    val (secret, serverFamily) = res.getOrThrow()
                    val isPersonal = familyConfig.value.deviceMode == DeviceMode.PERSONAL
                    lanStore.saveChildPairing(
                        parentHost = host,
                        parentPort = port,
                        sharedSecret = secret,
                        familyName = serverFamily.ifBlank { familyHint },
                        deviceName = safeName,
                        targetMode = if (isPersonal) DeviceMode.PERSONAL else DeviceMode.CHILD
                    )
                    if (isPersonal && !_lanServerRunning.value && !_isLanServerManuallyPaused.value) {
                        startParentLanServer()
                    }
                    AppBlockingService.startIfPermitted(context)
                    startChildSyncLoop()
                    scope.launch { runSingleChildSync() }
                    _statusBanner.value = if (isPersonal) {
                        if (isFa) "اتصال مستقیم به گوشی شخصی دوم برقرار شد." else "Connected directly to peer phone over Wi-Fi."
                    } else {
                        if (isFa) "اتصال به گوشی والد با موفقیت انجام شد." else "Paired with Parent phone over Wi-Fi."
                    }
                    onSuccess()
                } else {
                    val err = res.exceptionOrNull()
                    val codeErr = err?.message.orEmpty()
                    _lanError.value = when {
                        codeErr.contains("lan_non_private_host_blocked") -> if (isFa) {
                            "آدرس واردشده متعلق به شبکه محلی نیست. از IP محلی (مثل 192.168.x.x) استفاده کنید."
                        } else {
                            "Address is not a private LAN IP. Use a local address like 192.168.x.x."
                        }
                        codeErr.contains("invalid_or_expired_code") || codeErr.contains("invalid_code") || codeErr.contains("pair_decrypt_failed") -> if (isFa) {
                            "کد ۶ رقمی اشتباه یا منقضی شده است. روی گوشی والد کد جدید بسازید."
                        } else {
                            "Invalid or expired 6-digit code. Generate a new code on the Parent phone."
                        }
                        codeErr.contains("pairing_unavailable") -> if (isFa) {
                            "حالت جفت‌سازی روی گوشی والد فعال نیست یا منقضی شده است."
                        } else {
                            "Pairing offer is inactive or expired on the Parent phone."
                        }
                        codeErr.contains("rate_limited") -> if (isFa) {
                            "تلاش‌های ناموفق زیاد بود. ۲ دقیقه صبر کرده و دوباره امتحان کنید."
                        } else {
                            "Too many failed attempts. Wait 2 minutes and retry."
                        }
                        err is java.net.SocketTimeoutException -> if (isFa) {
                            "زمان اتصال به پایان رسید. مطمئن شوید هر دو گوشی به یک وای‌فای/هات‌اسپات وصل هستند."
                        } else {
                            "Connection timed out. Verify both phones share the same Wi-Fi/Hotspot."
                        }
                        err is java.net.ConnectException -> if (isFa) {
                            "سرور روی گوشی والد در دسترس نیست. صفحه خانواده را روی گوشی والد باز و سرور را فعال کنید."
                        } else {
                            "Parent server refused connection. Keep the Parent server running on the same network."
                        }
                        else -> if (isFa) {
                            "اتصال برقرار نشد. مطمئن شوید دو گوشی روی یک وای‌فای یا هات‌اسپات هستند."
                        } else {
                            "Could not connect. Verify both phones share the same Wi-Fi/Hotspot."
                        }
                    }
                }
            } finally {
                _isLanBusy.value = false
            }
        }
    }

    fun sendParentLanCommand(deviceId: String, type: CommandType, payload: String) {
        scope.launch {
            val seq = lanStore.nextCommandSeq()
            val now = System.currentTimeMillis()
            val expires = now + 24L * 60L * 60_000L
            val cmd = LanCommandPacket(
                seq = seq,
                targetDeviceId = if (deviceId == "ALL") "" else deviceId,
                type = type,
                payload = payload,
                issuedAtMs = now,
                expiresAtMs = expires
            )
            lanSyncEngine.enqueueCommand(cmd)
            val cfg = familyConfig.value
            var deliveredInstantly = 0
            // Optimistically update local lock badge & push instantly via encrypted POST /api/command
            val targets = cfg.managedDevices.filter { deviceId == "ALL" || it.id == deviceId }
            targets.forEach { dev ->
                if (type == CommandType.LOCK_DEVICE || type == CommandType.UNLOCK_DEVICE) {
                    lanStore.upsertManagedDevice(dev.copy(locked = (type == CommandType.LOCK_DEVICE)))
                }
                if (dev.lanAddress.isNotBlank() && cfg.lanSharedSecret.isNotBlank()) {
                    val (targetHost, targetPort) = LanSyncEngine.parseHostPort(
                        dev.lanAddress,
                        resolvePeerPort(dev.lanAddress)
                    )
                    val push = lanSyncEngine.sendInstantCommand(
                        host = targetHost,
                        port = targetPort,
                        sharedSecret = cfg.lanSharedSecret,
                        cmd = cmd
                    )
                    if (push.getOrDefault(false)) deliveredInstantly += 1
                }
            }
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (deliveredInstantly > 0) {
                if (isFa) "فرمان رمزنگاری‌شده فوراً روی $deliveredInstantly دستگاه ارسال شد."
                else "Encrypted command delivered instantly to $deliveredInstantly device(s)."
            } else {
                if (isFa) "فرمان در صف امن وای‌فای ثبت شد و در اولین اتصال اعمال می‌شود."
                else "Encrypted command queued for next local Wi-Fi sync."
            }
        }
    }

    fun removeManagedChild(deviceId: String) {
        scope.launch {
            sendParentLanCommand(deviceId, CommandType.REVOKE_DEVICE, "")
            lanStore.removeManagedDevice(deviceId)
        }
    }

    fun syncChildNow() {
        scope.launch { runSingleChildSync() }
    }

    private fun startChildSyncLoop() {
        childSyncJob?.cancel()
        childSyncJob = scope.launch {
            var consecutiveFailures = 0
            while (isActive) {
                if (!LanSyncEngine.isWifiOrHotspotConnected(context)) {
                    delay(60_000L)
                    continue
                }
                val ok = runSingleChildSync()
                consecutiveFailures = if (ok) 0 else (consecutiveFailures + 1).coerceAtMost(4)
                val waitMs = when {
                    ok -> 45_000L
                    consecutiveFailures == 1 -> 45_000L
                    consecutiveFailures == 2 -> 60_000L
                    consecutiveFailures == 3 -> 120_000L
                    else -> 180_000L
                }
                delay(waitMs)
            }
        }
    }

    private fun stopChildSyncLoop() {
        childSyncJob?.cancel()
        childSyncJob = null
    }

    private suspend fun runSingleChildSync(): Boolean {
        val cfg = familyConfig.value
        if (!cfg.isPairedLanPeer) return false
        val battery = DeviceTelemetryHelper.readBattery(context)
        val devId = viewModel.currentDeviceId.value.ifBlank { prefsStore.getOrCreateDeviceId() }
        val newTampers = if (cfg.localTamperEvents.size > lastReportedTamperCount) {
            cfg.localTamperEvents.take(5).map { it.detail }
        } else emptyList()
        val usage = viewModel.usageSummary.value
        val policyLabels = currentPolicies().associate { it.packageId to it.appLabel }
        val perAppEntries = usage.perAppMinutes.entries
            .filter { it.value > 0L }
            .sortedByDescending { it.value }
            .take(20)
            .map { (pkg, mins) ->
                com.example.network.LanQuotaEntry(
                    packageId = pkg,
                    appLabel = policyLabels[pkg].orEmpty().ifBlank { pkg.substringAfterLast('.') },
                    minutesToday = mins
                )
            }
        val focusActive = (viewModel.focusSessionsState.value as? com.example.data.model.UiState.Success)
            ?.data?.any { it.status == FocusSessionStatus.ACTIVE.name } == true
        lanSyncEngine.updateLocalQuotaReport(devId, usage.perAppMinutes)
        val localExt = extensionQuotaStore.getState()

        val resp = lanSyncEngine.syncChildWithParent(
            host = cfg.lanParentHost,
            port = cfg.lanParentPort,
            sharedSecret = cfg.lanSharedSecret,
            deviceId = devId,
            deviceName = cfg.thisDeviceName.ifBlank { Build.MODEL ?: "Peer Phone" },
            todayUsageMinutes = usage.totalMinutesToday,
            batteryPct = battery.percentage,
            isCharging = battery.isCharging,
            lastSeq = cfg.lastExecutedSeq,
            tampers = newTampers,
            localPolicies = currentPolicies(),
            perAppUsage = perAppEntries,
            focusActive = focusActive,
            localExtensionState = localExt
        )
        if (!resp.ok) return false
        if (resp.rttMs >= 0L) _lastLanRttMs.value = resp.rttMs
        if (resp.sharedUsage.isNotEmpty()) _sharedLanUsage.value = resp.sharedUsage
        lastReportedTamperCount = cfg.localTamperEvents.size
        lanStore.setLastLanSyncEpochMs(System.currentTimeMillis())

        // Anti-cheat clock check against Parent server wall clock
        if (resp.serverTimeMs > 0L) {
            val deltaMs = resp.serverTimeMs - System.currentTimeMillis()
            if (kotlin.math.abs(deltaMs) > AntiCheatGuard.CLOCK_DRIFT_TOLERANCE_MS) {
                lanStore.appendTamperEvent(
                    TamperEvent(
                        id = "clk_${System.currentTimeMillis()}",
                        eventType = TamperEventType.PERMISSION_REVOKED.name,
                        deviceId = devId,
                        detail = "Device clock differs from peer by ${deltaMs / 60_000L} min",
                        severity = TamperSeverity.CRITICAL.name
                    )
                )
            }
        }

        // Conflict-free merge of remote extensions (weekly counts, active grants, and quota caps)
        resp.extensionState?.let { remoteExt ->
            applyIncomingExtensionState(remoteExt)
        }

        // Conflict-free HLC merge of peer/parent policies (never causes ping-pong re-saves!)
        if (resp.policies.isNotEmpty()) {
            viewModel.ingestSyncedPolicies(resp.policies, if (cfg.deviceMode == DeviceMode.PERSONAL) "LAN_PEER" else "LAN_PARENT")
        }

        // Execute replay-protected commands
        resp.commands.sortedBy { it.seq }.forEach { cmd ->
            executeLanCommand(cmd, devId, cfg)
        }
        return true
    }

    private suspend fun executeLanCommand(
        cmd: LanCommandPacket,
        devId: String,
        cfg: LocalFamilyConfig
    ) {
        val now = System.currentTimeMillis()
        if (AntiCheatGuard.isReplayOrExpiredCommand(cmd.seq, cfg.lastExecutedSeq, cmd.issuedAtMs, cmd.expiresAtMs, now)) {
            return
        }
        when (cmd.type) {
            CommandType.LOCK_DEVICE -> {
                prefsStore.setRemoteDeviceLocked(true)
                AppBlockingService.refreshIfRunning(context)
            }
            CommandType.UNLOCK_DEVICE -> {
                prefsStore.setRemoteDeviceLocked(false)
                AppBlockingService.refreshIfRunning(context)
            }
            CommandType.START_FOCUS -> {
                val mins = cmd.payload.toLongOrNull()?.coerceIn(5L, 240L) ?: 25L
                viewModel.startFocusSession(
                    title = "Parent Focus",
                    durationMinutes = mins,
                    blockedPackages = currentPolicies().filter { it.enabled }.map { it.packageId },
                    allowedEssentials = emptyList(),
                    strictMode = true,
                    crossDevice = false,
                    participatingIds = listOf(devId)
                )
            }
            CommandType.END_FOCUS -> {
                val active = (viewModel.focusSessionsState.value as? com.example.data.model.UiState.Success)
                    ?.data?.firstOrNull { it.status == FocusSessionStatus.ACTIVE.name }
                if (active != null) viewModel.updateFocusStatus(active, FocusSessionStatus.COMPLETED)
            }
            CommandType.UNBLOCK_APP -> {
                if (cmd.payload.startsWith("EXTRA_TIME:")) {
                    val extraMins = cmd.payload.substringAfter(":").toLongOrNull()?.coerceIn(5L, 120L) ?: 15L
                    currentPolicies().filter { it.enabled && it.dailyLimitMinutes > 0L }.forEach { p ->
                        viewModel.savePolicy(p.copy(dailyLimitMinutes = p.dailyLimitMinutes + extraMins))
                    }
                }
            }
            CommandType.REVOKE_DEVICE -> {
                lanStore.unpairChild()
                stopChildSyncLoop()
            }
            else -> Unit
        }
        lanStore.updateLastExecutedSeq(cmd.seq)
    }

    // ---------- Gemini API Key & Full-Access AI Assistant ----------

    fun saveGeminiApiKey(apiKey: String, model: String) {
        scope.launch {
            lanStore.setGeminiConfig(apiKey, model)
            _geminiKeyTestOk.value = null
            _geminiKeyTestMsg.value = null
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) "کلید API جمینای با موفقیت ذخیره شد." else "Gemini API key saved."
        }
    }

    fun clearGeminiApiKey() {
        scope.launch {
            lanStore.clearGeminiKey()
            _geminiKeyTestOk.value = null
            _geminiKeyTestMsg.value = null
        }
    }

    fun addGeminiApiKey(apiKey: String, label: String = "") {
        scope.launch {
            lanStore.addGeminiKey(apiKey, label)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) "کلید جدید به لیست کلیدها اضافه شد." else "API key added to rotation pool."
        }
    }

    fun removeGeminiApiKey(keyId: String) {
        scope.launch {
            lanStore.removeGeminiKey(keyId)
        }
    }

    fun activateGeminiKey(keyId: String) {
        scope.launch {
            lanStore.setActiveGeminiKey(keyId)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) "کلید فعال تغییر کرد." else "Active API key switched."
        }
    }

    private suspend fun markKeyFailureAndAdvance(
        failedKey: String,
        httpCode: Int,
        apiReason: String,
        nextKey: com.example.data.local.GeminiKeyEntry?
    ) {
        val isInvalid = httpCode == 401 || apiReason.lowercase().contains("api key not valid") || apiReason.lowercase().contains("invalid api key")
        val cooldownMs = when {
            isInvalid -> 0L
            httpCode == 429 && apiReason.lowercase().contains("day") -> 60 * 60_000L
            httpCode == 429 -> 5 * 60_000L
            else -> 15 * 60_000L
        }
        lanStore.markGeminiKeyStatus(
            apiKey = failedKey,
            status = if (isInvalid) "INVALID" else "EXHAUSTED",
            cooldownUntilMs = if (cooldownMs > 0L) System.currentTimeMillis() + cooldownMs else 0L,
            lastError = apiReason.ifBlank { "HTTP $httpCode" }
        )
        if (nextKey != null) {
            lanStore.setActiveGeminiKey(nextKey.id)
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            val failedLabel = familyConfig.value.geminiApiKeys.firstOrNull { it.apiKey == failedKey }?.label ?: "Key"
            val nextLabel = nextKey.label.ifBlank { "Key" }
            _statusBanner.value = if (isFa) {
                "سهمیه $failedLabel تمام شد — خودکار رفت روی $nextLabel"
            } else {
                "$failedLabel exhausted — auto-switched to $nextLabel"
            }
        }
    }

    fun testGeminiApiKey(apiKey: String, model: String) {
        scope.launch {
            _isTestingGeminiKey.value = true
            _geminiKeyTestOk.value = null
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            val res = geminiAgent.testApiKey(apiKey, model)
            _isTestingGeminiKey.value = false
            if (res.isSuccess) {
                val activeModel = res.getOrNull().orEmpty().ifBlank { model }
                lanStore.markGeminiKeyStatus(apiKey, "READY", 0L, "")
                _geminiKeyTestOk.value = true
                _geminiKeyTestMsg.value = if (isFa) {
                    "اتصال به جمینای برقرار شد (مدل: $activeModel)."
                } else {
                    "Connected — model $activeModel is ready."
                }
            } else {
                _geminiKeyTestOk.value = false
                val err = res.exceptionOrNull()
                if (err is com.example.ai.GeminiApiException && com.example.ai.shouldRotateApiKey(err.httpCode, err.apiReason)) {
                    val isInvalid = err.httpCode == 401 || err.apiReason.lowercase().contains("api key not valid")
                    lanStore.markGeminiKeyStatus(
                        apiKey,
                        if (isInvalid) "INVALID" else "EXHAUSTED",
                        if (isInvalid) 0L else System.currentTimeMillis() + 5 * 60_000L,
                        err.apiReason
                    )
                }
                _geminiKeyTestMsg.value = when (err) {
                    is com.example.ai.GeminiApiException -> if (isFa) err.friendlyFa else err.friendlyEn
                    else -> if (isFa) {
                        "اتصال برقرار نشد: ${err?.message ?: "خطای نامشخص"}"
                    } else {
                        err?.message ?: "Connection failed."
                    }
                }
            }
        }
    }

    fun fetchGeminiModels(apiKey: String) {
        scope.launch {
            _isLoadingGeminiModels.value = true
            _geminiModelsError.value = null
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            val cfg = familyConfig.value
            val keysToTry = buildList {
                val cleanPref = GeminiAgentController.sanitizeApiKey(apiKey)
                if (cleanPref.isNotBlank()) add(cleanPref)
                cfg.orderedFailoverEntries().forEach { entry ->
                    if (entry.apiKey !in this) add(entry.apiKey)
                }
            }
            var lastErr: Throwable? = null
            var loaded: List<com.example.ai.GeminiModelInfo>? = null
            for ((idx, key) in keysToTry.withIndex()) {
                val res = geminiAgent.fetchAvailableModels(key)
                if (res.isSuccess) {
                    loaded = res.getOrNull()
                    break
                }
                val err = res.exceptionOrNull()
                lastErr = err
                if (err is com.example.ai.GeminiApiException && com.example.ai.shouldRotateApiKey(err.httpCode, err.apiReason)) {
                    val nextEntry = cfg.geminiApiKeys.firstOrNull { it.apiKey == keysToTry.getOrNull(idx + 1) }
                    markKeyFailureAndAdvance(key, err.httpCode, err.apiReason, nextEntry)
                } else break
            }
            _isLoadingGeminiModels.value = false
            if (loaded != null) {
                _availableGeminiModels.value = mergeRecommendationsIntoModels(loaded, _onlineRecommendations.value)
                _geminiModelsError.value = null
            } else {
                _geminiModelsError.value = when (lastErr) {
                    is com.example.ai.GeminiApiException -> if (isFa) lastErr.friendlyFa else lastErr.friendlyEn
                    else -> if (isFa) "خطا در دریافت لیست مدل‌ها." else (lastErr?.message ?: "Failed to load models.")
                }
            }
        }
    }

    fun searchRecommendedModelsOnline(apiKey: String = familyConfig.value.geminiApiKey) {
        scope.launch {
            _isSearchingOnlineModels.value = true
            val lang = viewModel.preferences.value.language
            val cfg = familyConfig.value
            val keyQueue = buildList {
                val cleanPref = GeminiAgentController.sanitizeApiKey(apiKey)
                if (cleanPref.isNotBlank()) add(cleanPref)
                cfg.orderedFailoverEntries().forEach { entry ->
                    if (entry.apiKey !in this) add(entry.apiKey)
                }
            }
            val keyToUse = keyQueue.firstOrNull().orEmpty()
            if (keyToUse.isNotBlank() && _availableGeminiModels.value.size <= GeminiAgentController.FALLBACK_MODELS.size) {
                for (candidateKey in keyQueue) {
                    val fetchRes = geminiAgent.fetchAvailableModels(candidateKey)
                    if (fetchRes.isSuccess) {
                        _availableGeminiModels.value = fetchRes.getOrThrow()
                        break
                    }
                    val err = fetchRes.exceptionOrNull()
                    if (err is com.example.ai.GeminiApiException && com.example.ai.shouldRotateApiKey(err.httpCode, err.apiReason)) {
                        continue
                    } else break
                }
            }
            var recRes: Result<List<com.example.ai.GeminiModelRecommendation>> = Result.failure(IllegalStateException("No API key"))
            for ((idx, candidateKey) in keyQueue.withIndex()) {
                recRes = geminiAgent.fetchOnlineRecommendedModels(
                    apiKey = candidateKey,
                    availableModels = _availableGeminiModels.value,
                    language = lang
                )
                if (recRes.isSuccess && recRes.getOrNull().orEmpty().isNotEmpty()) break
                val err = recRes.exceptionOrNull()
                if (err is com.example.ai.GeminiApiException && com.example.ai.shouldRotateApiKey(err.httpCode, err.apiReason)) {
                    val nextEntry = cfg.geminiApiKeys.firstOrNull { it.apiKey == keyQueue.getOrNull(idx + 1) }
                    markKeyFailureAndAdvance(candidateKey, err.httpCode, err.apiReason, nextEntry)
                } else break
            }
            _isSearchingOnlineModels.value = false
            recRes.onSuccess { recs ->
                _onlineRecommendations.value = recs
                _availableGeminiModels.value = mergeRecommendationsIntoModels(_availableGeminiModels.value, recs)
            }
        }
    }

    private fun mergeRecommendationsIntoModels(
        models: List<com.example.ai.GeminiModelInfo>,
        recs: List<com.example.ai.GeminiModelRecommendation>
    ): List<com.example.ai.GeminiModelInfo> {
        if (recs.isEmpty()) return models
        val recMap = recs.associateBy { it.modelId.lowercase() }
        return models.map { m ->
            val r = recMap[m.id.lowercase()]
            if (r != null) {
                m.copy(
                    isRecommended = true,
                    badge = r.badge,
                    onlineReason = r.reason,
                    sourceUrl = r.sourceUrl
                )
            } else m
        }.sortedWith(
            compareBy<com.example.ai.GeminiModelInfo> { recMap[it.id.lowercase()]?.rank ?: 99 }
                .thenByDescending { it.isRecommended }
                .thenBy { it.id }
        )
    }

    private fun syncActiveSessionSnapshot() {
        val currentMsgs = _aiMessages.value
        if (currentMsgs.isEmpty()) return
        val existingId = _activeSessionId.value.ifBlank {
            val newId = java.util.UUID.randomUUID().toString().take(12)
            _activeSessionId.value = newId
            newId
        }
        val title = currentMsgs.firstOrNull { it.isUser }?.text?.take(36)?.ifBlank { "گفتگوی جدید" } ?: "گفتگوی جدید"
        val updated = com.example.ai.AiChatSession(
            id = existingId,
            title = title,
            updatedAtMs = System.currentTimeMillis(),
            messages = currentMsgs.takeLast(40)
        )
        _chatSessions.value = (listOf(updated) + _chatSessions.value.filterNot { it.id == existingId }).take(20)
    }

    fun startNewChat() {
        syncActiveSessionSnapshot()
        _activeSessionId.value = java.util.UUID.randomUUID().toString().take(12)
        _aiMessages.value = emptyList()
    }

    fun selectChatSession(sessionId: String) {
        syncActiveSessionSnapshot()
        val target = _chatSessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeSessionId.value = target.id
        _aiMessages.value = target.messages
    }

    fun deleteChatSession(sessionId: String) {
        _chatSessions.value = _chatSessions.value.filterNot { it.id == sessionId }
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = ""
            _aiMessages.value = emptyList()
        }
    }

    fun sendAiPrompt(
        userText: String,
        attachmentUri: String? = null,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ) {
        val clean = userText.trim().ifBlank {
            if (!imageBase64.isNullOrBlank()) {
                if (viewModel.preferences.value.language == AppLanguage.FA) "این تصویر را تحلیل کن و پیشنهاد کاربردی بساز"
                else "Analyze this image and suggest helpful actions"
            } else ""
        }
        if (clean.isBlank() || _aiBusy.value) return
        _aiMessages.value = _aiMessages.value + AiChatMessage(
            isUser = true,
            text = clean,
            attachmentUri = attachmentUri
        )
        syncActiveSessionSnapshot()
        _aiBusy.value = true

        scope.launch {
            val cfg = familyConfig.value
            val prefs = viewModel.preferences.value
            val keyQueue = cfg.orderedFailoverEntries()
            var finalResult = com.example.ai.AiPlanResult(
                replyText = if (prefs.language == AppLanguage.FA) "کلید API جمینای تنظیم نشده است." else "No Gemini API key configured.",
                actions = emptyList(),
                isError = true
            )
            for ((idx, entry) in keyQueue.withIndex()) {
                val attempt = geminiAgent.planUserRequest(
                    apiKey = entry.apiKey,
                    model = cfg.geminiModel,
                    userMessage = clean,
                    language = prefs.language,
                    deviceMode = cfg.deviceMode,
                    prefs = prefs,
                    policies = currentPolicies(),
                    installedApps = viewModel.installedApps.value,
                    childDevices = cfg.managedDevices,
                    totalUsageMinutes = viewModel.usageSummary.value.totalMinutesToday,
                    tamperCount = cfg.localTamperEvents.size,
                    imageBase64 = imageBase64,
                    imageMimeType = imageMimeType
                )
                finalResult = attempt
                if (!attempt.isError) {
                    lanStore.markGeminiKeyStatus(entry.apiKey, "READY", 0L, "")
                    break
                }
                if (com.example.ai.shouldRotateApiKey(attempt.failedHttpCode, attempt.failedApiReason)) {
                    val nextEntry = keyQueue.getOrNull(idx + 1)
                    markKeyFailureAndAdvance(entry.apiKey, attempt.failedHttpCode, attempt.failedApiReason, nextEntry)
                    if (nextEntry != null) continue
                }
                break
            }
            _aiBusy.value = false
            _aiMessages.value = _aiMessages.value + AiChatMessage(
                isUser = false,
                text = finalResult.replyText,
                thinkingText = finalResult.thinkingText,
                uiBlocks = finalResult.uiBlocks,
                actions = finalResult.actions,
                isError = finalResult.isError,
                sourcePrompt = clean,
                modelUsed = finalResult.modelUsed
            )
            syncActiveSessionSnapshot()
        }
    }

    fun regenerateAiResponse(messageId: String) {
        if (_aiBusy.value) return
        val idx = _aiMessages.value.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val target = _aiMessages.value[idx]
        val prompt = target.sourcePrompt.ifBlank {
            _aiMessages.value.take(idx).lastOrNull { it.isUser }?.text.orEmpty()
        }
        if (prompt.isBlank()) return
        _aiBusy.value = true
        scope.launch {
            val cfg = familyConfig.value
            val prefs = viewModel.preferences.value
            val keyQueue = cfg.orderedFailoverEntries()
            var finalResult = com.example.ai.AiPlanResult(
                replyText = if (prefs.language == AppLanguage.FA) "کلید API جمینای تنظیم نشده است." else "No Gemini API key configured.",
                actions = emptyList(),
                isError = true
            )
            for ((qIdx, entry) in keyQueue.withIndex()) {
                val attempt = geminiAgent.planUserRequest(
                    apiKey = entry.apiKey,
                    model = cfg.geminiModel,
                    userMessage = prompt,
                    language = prefs.language,
                    deviceMode = cfg.deviceMode,
                    prefs = prefs,
                    policies = currentPolicies(),
                    installedApps = viewModel.installedApps.value,
                    childDevices = cfg.managedDevices,
                    totalUsageMinutes = viewModel.usageSummary.value.totalMinutesToday,
                    tamperCount = cfg.localTamperEvents.size
                )
                finalResult = attempt
                if (!attempt.isError) {
                    lanStore.markGeminiKeyStatus(entry.apiKey, "READY", 0L, "")
                    break
                }
                if (com.example.ai.shouldRotateApiKey(attempt.failedHttpCode, attempt.failedApiReason)) {
                    val nextEntry = keyQueue.getOrNull(qIdx + 1)
                    markKeyFailureAndAdvance(entry.apiKey, attempt.failedHttpCode, attempt.failedApiReason, nextEntry)
                    if (nextEntry != null) continue
                }
                break
            }
            _aiBusy.value = false
            _aiMessages.value = _aiMessages.value.map { m ->
                if (m.id == messageId) {
                    m.copy(
                        text = finalResult.replyText,
                        thinkingText = finalResult.thinkingText,
                        uiBlocks = finalResult.uiBlocks,
                        actions = finalResult.actions,
                        applied = false,
                        isError = finalResult.isError,
                        modelUsed = finalResult.modelUsed
                    )
                } else m
            }
            syncActiveSessionSnapshot()
        }
    }

    fun confirmAndExecuteAiActions(
        messageId: String,
        selectedActionIds: Set<String>,
        paramOverrides: Map<Int, Map<String, String>> = emptyMap()
    ) {
        val msg = _aiMessages.value.firstOrNull { it.id == messageId } ?: return
        if (msg.applied) return
        val chosen = msg.actions.mapIndexedNotNull { idx, action ->
            if (action.id !in selectedActionIds) null
            else {
                val overrides = paramOverrides[idx]
                if (overrides.isNullOrEmpty()) action
                else action.copy(params = action.params + overrides)
            }
        }
        if (chosen.isEmpty()) return

        scope.launch {
            // Save Undo snapshot before applying any mutation
            lastUndoSnapshot = AiUndoSnapshot(
                previousPrefs = viewModel.preferences.value,
                previousPolicies = currentPolicies()
            )
            _canUndoAi.value = true

            chosen.forEach { action -> executeSingleAiAction(action) }

            _aiMessages.value = _aiMessages.value.map {
                if (it.id == messageId) it.copy(applied = true) else it
            }
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) {
                "${chosen.size} تغییر پس از تایید شما اعمال شد."
            } else {
                "Applied ${chosen.size} confirmed action(s)."
            }
        }
    }

    fun undoLastAiBatch() {
        val snap = lastUndoSnapshot ?: return
        scope.launch {
            val prev = snap.previousPrefs
            viewModel.setThemeMode(prev.themeMode)
            viewModel.setLanguage(prev.language)
            viewModel.setBedtimeConfig(prev.bedtimeEnabled, prev.bedtimeStartMin, prev.bedtimeEndMin, prev.bedtimeDndEnabled)
            viewModel.setTamperGuardEnabled(prev.tamperGuardEnabled)
            viewModel.setOfflinePolicy(prev.offlinePolicy)
            viewModel.setActiveProfile(prev.activeProfile)
            viewModel.setDailyFocusGoalMinutes(prev.dailyFocusGoalMinutes)
            viewModel.setDailyScreenTimeGoalMinutes(prev.dailyScreenTimeGoalMinutes)
            snap.previousPolicies.forEach { viewModel.savePolicy(it) }
            lastUndoSnapshot = null
            _canUndoAi.value = false
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) "تغییرات قبلی جمینای بازگردانی شد." else "Last AI changes reverted."
        }
    }

    private fun executeSingleAiAction(action: PendingAiAction) {
        val p = action.params
        when (action.type) {
            AiActionType.SET_APP_LIMIT -> {
                val pkg = p["packageId"]?.takeIf { it.isNotBlank() } ?: return
                val label = p["appLabel"]?.ifBlank { pkg.substringAfterLast('.') } ?: pkg.substringAfterLast('.')
                val daily = p["dailyLimitMinutes"]?.toLongOrNull()?.coerceIn(0L, 1440L) ?: 30L
                val weekly = p["weeklyLimitMinutes"]?.toLongOrNull()?.coerceIn(0L, 10080L) ?: (daily * 7L)
                val listType = p["listType"]?.let { PolicyListType.fromRaw(it).name } ?: PolicyListType.LIMITED.name
                val strict = p["strictLocked"].equals("true", ignoreCase = true)
                viewModel.savePolicy(
                    AppPolicy(
                        id = pkg.replace('.', '_'),
                        packageId = pkg,
                        appLabel = label,
                        listType = listType,
                        dailyLimitMinutes = daily,
                        weeklyLimitMinutes = weekly,
                        strictLocked = strict,
                        enabled = true
                    )
                )
            }
            AiActionType.REMOVE_APP_LIMIT -> {
                val pkg = p["packageId"].orEmpty()
                val match = currentPolicies().firstOrNull { it.packageId == pkg || it.id == pkg.replace('.', '_') }
                if (match != null) viewModel.deletePolicy(match.id)
            }
            AiActionType.START_FOCUS_SESSION -> {
                val title = p["title"]?.ifBlank { "AI Focus" } ?: "AI Focus"
                val mins = p["durationMinutes"]?.toLongOrNull()?.coerceIn(5L, 240L) ?: 25L
                val strict = p["strictMode"].equals("true", ignoreCase = true)
                viewModel.startFocusSession(
                    title = title,
                    durationMinutes = mins,
                    blockedPackages = currentPolicies().filter { it.enabled }.map { it.packageId },
                    allowedEssentials = emptyList(),
                    strictMode = strict,
                    crossDevice = false,
                    participatingIds = emptyList()
                )
            }
            AiActionType.END_FOCUS_SESSION -> {
                val active = (viewModel.focusSessionsState.value as? com.example.data.model.UiState.Success)
                    ?.data?.firstOrNull { it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name }
                if (active != null) viewModel.updateFocusStatus(active, FocusSessionStatus.COMPLETED)
            }
            AiActionType.LOCK_CHILD_DEVICE -> {
                val devId = p["deviceId"]?.ifBlank { "ALL" } ?: "ALL"
                val lock = !p["locked"].equals("false", ignoreCase = true)
                sendParentLanCommand(devId, if (lock) CommandType.LOCK_DEVICE else CommandType.UNLOCK_DEVICE, "")
            }
            AiActionType.GRANT_EXTRA_TIME -> {
                val devId = p["deviceId"]?.ifBlank { "ALL" } ?: "ALL"
                val mins = p["minutes"]?.toLongOrNull()?.coerceIn(5L, 120L) ?: 15L
                sendParentLanCommand(devId, CommandType.UNBLOCK_APP, "EXTRA_TIME:$mins")
            }
            AiActionType.SET_BEDTIME -> {
                val cur = viewModel.preferences.value
                val enabled = p["enabled"]?.toBooleanStrictOrNull() ?: true
                val startMin = p["startMin"]?.toIntOrNull()?.coerceIn(0, 1439) ?: cur.bedtimeStartMin
                val endMin = p["endMin"]?.toIntOrNull()?.coerceIn(0, 1439) ?: cur.bedtimeEndMin
                val dnd = p["dndEnabled"]?.toBooleanStrictOrNull() ?: cur.bedtimeDndEnabled
                viewModel.setBedtimeConfig(enabled, startMin, endMin, dnd)
            }
            AiActionType.SET_PROFILE -> {
                val profile = runCatching { FocusProfile.valueOf(p["profile"]?.uppercase().orEmpty()) }.getOrNull() ?: return
                viewModel.setActiveProfile(profile)
            }
            AiActionType.SET_THEME -> {
                val mode = runCatching { ThemeMode.valueOf(p["theme"]?.uppercase().orEmpty()) }.getOrNull() ?: return
                viewModel.setThemeMode(mode)
            }
            AiActionType.SET_LANGUAGE -> {
                val lang = runCatching { AppLanguage.valueOf(p["language"]?.uppercase().orEmpty()) }.getOrNull() ?: return
                viewModel.setLanguage(lang)
            }
            AiActionType.SET_TAMPER_GUARD -> {
                val enabled = p["enabled"]?.toBooleanStrictOrNull() ?: true
                viewModel.setTamperGuardEnabled(enabled)
            }
            AiActionType.SET_OFFLINE_POLICY -> {
                val pol = runCatching { OfflinePolicy.valueOf(p["policy"]?.uppercase().orEmpty()) }.getOrNull() ?: return
                viewModel.setOfflinePolicy(pol)
            }
            AiActionType.SET_DAILY_GOALS -> {
                p["focusGoalMinutes"]?.toLongOrNull()?.let { viewModel.setDailyFocusGoalMinutes(it.coerceIn(15L, 480L)) }
                p["screenTimeGoalMinutes"]?.toLongOrNull()?.let { viewModel.setDailyScreenTimeGoalMinutes(it.coerceIn(30L, 720L)) }
            }
        }
    }

    private fun currentPolicies(): List<AppPolicy> =
        (viewModel.policiesState.value as? com.example.data.model.UiState.Success)?.data.orEmpty()

    fun release() {
        stopChildSyncLoop()
        lanSyncEngine.stopParentServer()
    }
}
