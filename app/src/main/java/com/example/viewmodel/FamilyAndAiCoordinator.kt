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

    private val _lanServerRunning = MutableStateFlow(false)
    val lanServerRunning: StateFlow<Boolean> = _lanServerRunning.asStateFlow()

    private val _lanServerAddress = MutableStateFlow<String?>(null)
    val lanServerAddress: StateFlow<String?> = _lanServerAddress.asStateFlow()

    private val _isLanBusy = MutableStateFlow(false)
    val isLanBusy: StateFlow<Boolean> = _isLanBusy.asStateFlow()

    private val _lanError = MutableStateFlow<String?>(null)
    val lanError: StateFlow<String?> = _lanError.asStateFlow()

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

    private val _canUndoAi = MutableStateFlow(false)
    val canUndoAi: StateFlow<Boolean> = _canUndoAi.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var lastUndoSnapshot: AiUndoSnapshot? = null
    private var childSyncJob: Job? = null
    private var lastReportedTamperCount = 0

    init {
        scope.launch {
            familyConfig.collect { cfg ->
                if (!cfg.setupCompleted) return@collect
                when (cfg.deviceMode) {
                    DeviceMode.PARENT -> {
                        stopChildSyncLoop()
                        if (!_lanServerRunning.value) {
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
                        lanSyncEngine.stopParentServer()
                        _lanServerRunning.value = false
                        stopChildSyncLoop()
                    }
                }
            }
        }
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
            lanStore.recordPinAttemptResult(0, 0L)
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

    fun switchDeviceMode(newMode: DeviceMode) {
        scope.launch {
            lanStore.setDeviceMode(newMode)
            if (newMode == DeviceMode.PARENT) {
                prefsStore.setRemoteDeviceLocked(false)
                startParentLanServer()
            } else {
                lanSyncEngine.stopParentServer()
                _lanServerRunning.value = false
                if (newMode == DeviceMode.CHILD) AppBlockingService.startIfPermitted(context)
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
                    val updated = (existing ?: DeviceRecord(id = devId, deviceName = name)).copy(
                        deviceName = name.ifBlank { existing?.deviceName ?: "Child" },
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
            }
        )
    }

    fun generateLanPairingOffer() {
        scope.launch {
            val code = ParentPinManager.generatePairingCode()
            val secret = familyConfig.value.lanSharedSecret.ifBlank { ParentPinManager.generateSharedSecretHex() }
            val expires = System.currentTimeMillis() + 10L * 60_000L
            lanStore.savePairingOffer(code, secret, expires)
            if (!_lanServerRunning.value) {
                startParentLanServer()
            }
        }
    }

    fun buildCurrentLanQrPayload(): String? {
        val cfg = familyConfig.value
        if (cfg.activePairCode.isBlank() || cfg.activePairCodeExpiresMs <= System.currentTimeMillis()) return null
        val ip = _lanServerAddress.value?.substringBefore(":") ?: LanSyncEngine.getLocalIpv4Address()
        return LanSyncEngine.buildLanQrUri(
            host = ip,
            port = lanSyncEngine.activePort,
            code = cfg.activePairCode,
            secretHex = cfg.lanSharedSecret,
            familyName = cfg.familyName
        )
    }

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
                    val parts = rawQrOrHost.trim().split(":")
                    host = parts.firstOrNull()?.trim().orEmpty()
                    port = parts.getOrNull(1)?.toIntOrNull() ?: LanSyncEngine.DEFAULT_PORT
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
                    lanStore.saveChildPairing(
                        parentHost = host,
                        parentPort = port,
                        sharedSecret = secret,
                        familyName = serverFamily.ifBlank { familyHint },
                        deviceName = safeName
                    )
                    AppBlockingService.startIfPermitted(context)
                    startChildSyncLoop()
                    _statusBanner.value = if (isFa) {
                        "اتصال به گوشی والد با موفقیت انجام شد."
                    } else {
                        "Paired with Parent phone over Wi-Fi."
                    }
                    onSuccess()
                } else {
                    _lanError.value = if (isFa) {
                        "اتصال برقرار نشد. مطمئن شوید دو گوشی روی یک وای‌فای هستند."
                    } else {
                        "Could not connect. Verify both phones share the same Wi-Fi/Hotspot."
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
            lanSyncEngine.enqueueCommand(
                LanCommandPacket(
                    seq = seq,
                    targetDeviceId = if (deviceId == "ALL") "" else deviceId,
                    type = type,
                    payload = payload,
                    issuedAtMs = now,
                    expiresAtMs = expires
                )
            )
            // Optimistically update local lock badge on parent UI
            if (type == CommandType.LOCK_DEVICE || type == CommandType.UNLOCK_DEVICE) {
                val targetList = familyConfig.value.managedDevices
                targetList.filter { deviceId == "ALL" || it.id == deviceId }.forEach { dev ->
                    lanStore.upsertManagedDevice(dev.copy(locked = (type == CommandType.LOCK_DEVICE)))
                }
            }
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            _statusBanner.value = if (isFa) {
                "فرمان در شبکه محلی ثبت شد و در اولین همگام‌سازی روی گوشی کودک اعمال می‌شود."
            } else {
                "Command queued for child device over local Wi-Fi."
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
            while (isActive) {
                runSingleChildSync()
                delay(15_000L)
            }
        }
    }

    private fun stopChildSyncLoop() {
        childSyncJob?.cancel()
        childSyncJob = null
    }

    private suspend fun runSingleChildSync() {
        val cfg = familyConfig.value
        if (!cfg.isPairedChild) return
        val battery = DeviceTelemetryHelper.readBattery(context)
        val devId = viewModel.currentDeviceId.value.ifBlank { prefsStore.getOrCreateDeviceId() }
        val newTampers = if (cfg.localTamperEvents.size > lastReportedTamperCount) {
            cfg.localTamperEvents.take(5).map { it.detail }
        } else emptyList()
        val resp = lanSyncEngine.syncChildWithParent(
            host = cfg.lanParentHost,
            port = cfg.lanParentPort,
            sharedSecret = cfg.lanSharedSecret,
            deviceId = devId,
            deviceName = cfg.thisDeviceName.ifBlank { Build.MODEL ?: "Child" },
            todayUsageMinutes = viewModel.usageSummary.value.totalMinutesToday,
            batteryPct = battery.percentage,
            isCharging = battery.isCharging,
            lastSeq = cfg.lastExecutedSeq,
            tampers = newTampers
        )
        if (!resp.ok) return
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
                        detail = "Device clock differs from parent by ${deltaMs / 60_000L} min",
                        severity = TamperSeverity.CRITICAL.name
                    )
                )
            }
        }

        // Sync parent-configured policies to child device
        resp.policies.forEach { policy ->
            viewModel.savePolicy(policy)
        }

        // Execute replay-protected commands
        val now = System.currentTimeMillis()
        resp.commands.sortedBy { it.seq }.forEach { cmd ->
            if (AntiCheatGuard.isReplayOrExpiredCommand(cmd.seq, cfg.lastExecutedSeq, cmd.issuedAtMs, cmd.expiresAtMs, now)) {
                return@forEach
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

    fun testGeminiApiKey(apiKey: String, model: String) {
        scope.launch {
            _isTestingGeminiKey.value = true
            _geminiKeyTestOk.value = null
            val isFa = viewModel.preferences.value.language == AppLanguage.FA
            val res = geminiAgent.testApiKey(apiKey, model)
            _isTestingGeminiKey.value = false
            if (res.isSuccess) {
                val activeModel = res.getOrNull().orEmpty().ifBlank { model }
                _geminiKeyTestOk.value = true
                _geminiKeyTestMsg.value = if (isFa) {
                    "اتصال به جمینای برقرار شد (مدل: $activeModel)."
                } else {
                    "Connected — model $activeModel is ready."
                }
            } else {
                _geminiKeyTestOk.value = false
                val err = res.exceptionOrNull()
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
            val res = geminiAgent.fetchAvailableModels(apiKey)
            _isLoadingGeminiModels.value = false
            res.onSuccess { list ->
                _availableGeminiModels.value = list
                _geminiModelsError.value = null
            }.onFailure { err ->
                _geminiModelsError.value = when (err) {
                    is com.example.ai.GeminiApiException -> if (isFa) err.friendlyFa else err.friendlyEn
                    else -> if (isFa) "خطا در دریافت لیست مدل‌ها." else (err.message ?: "Failed to load models.")
                }
            }
        }
    }

    fun sendAiPrompt(userText: String) {
        val clean = userText.trim()
        if (clean.isBlank() || _aiBusy.value) return
        _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = true, text = clean)
        _aiBusy.value = true

        scope.launch {
            val cfg = familyConfig.value
            val prefs = viewModel.preferences.value
            val result = geminiAgent.planUserRequest(
                apiKey = cfg.geminiApiKey,
                model = cfg.geminiModel,
                userMessage = clean,
                language = prefs.language,
                deviceMode = cfg.deviceMode,
                prefs = prefs,
                policies = currentPolicies(),
                installedApps = viewModel.installedApps.value,
                childDevices = cfg.managedDevices,
                totalUsageMinutes = viewModel.usageSummary.value.totalMinutesToday,
                tamperCount = cfg.localTamperEvents.size
            )
            _aiBusy.value = false
            _aiMessages.value = _aiMessages.value + AiChatMessage(
                isUser = false,
                text = result.replyText,
                actions = result.actions,
                isError = result.isError
            )
        }
    }

    fun confirmAndExecuteAiActions(messageId: String, selectedActionIds: Set<String>) {
        val msg = _aiMessages.value.firstOrNull { it.id == messageId } ?: return
        if (msg.applied) return
        val chosen = msg.actions.filter { it.id in selectedActionIds }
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
