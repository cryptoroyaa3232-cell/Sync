package com.example.enforcement

import android.content.Context
import android.util.Log
import com.example.data.local.CachedFocusSessionEntity
import com.example.data.local.CachedPolicyEntity
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.PolicySyncStatus
import com.example.data.model.AppCategory
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceRole
import com.example.data.model.FocusSessionStatus
import com.example.data.model.PolicyAckRecord
import com.example.data.model.PolicyAckState
import com.example.data.model.PolicyListType
import com.example.data.model.RemoteCommand
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.example.data.remote.FocusSyncRepository
import com.example.data.remote.HouseholdSyncService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Runs inside AppBlockingService so cross-device commands, policy updates, shared quotas,
 * focus locks, and real online/offline heartbeats stay live even when the UI is closed.
 */
class BackgroundCrossDeviceAgent(
    private val context: Context,
    private val scope: CoroutineScope,
    private val db: FocusSyncDatabase,
    private val prefsStore: LocalPreferencesStore,
    private val isScreenOnProvider: () -> Boolean,
    private val todayUsageMinutesProvider: () -> Long,
    private val onRefreshEnforcement: () -> Unit
) {
    private val householdService = HouseholdSyncService(context)
    private val repository = FocusSyncRepository(context)
    private val extensionQuotaStore = ExtensionQuotaStore(context)
    private val processedCommandIds = mutableSetOf<String>()
    private val lastAckedMutationByPolicy = mutableMapOf<String, String>()

    private var watchJob: Job? = null
    private var listenersJob: Job? = null
    private var heartbeatJob: Job? = null

    fun start() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            prefsStore.preferencesFlow
                .map { it.activeHouseholdId to it.deviceId }
                .distinctUntilChanged()
                .collect { (householdId, deviceId) ->
                    stopSessionJobs()
                    val signedIn = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
                    if (signedIn && householdId.isNotBlank() && deviceId.isNotBlank()) {
                        startHouseholdLoops(householdId, deviceId)
                    }
                }
        }
    }

    fun stop() {
        watchJob?.cancel()
        watchJob = null
        stopSessionJobs()
    }

    private fun stopSessionJobs() {
        listenersJob?.cancel()
        listenersJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun startHouseholdLoops(householdId: String, deviceId: String) {
        listenersJob = scope.launch {
            // 1. Live remote commands for THIS device
            launch {
                householdService.observeCommandsForDevice(householdId, deviceId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Command listener error", err)
                    }
                    .collect { commands ->
                        val now = System.currentTimeMillis()
                        for (cmd in commands) {
                            if (cmd.id.isBlank() || cmd.id in processedCommandIds) continue
                            if (cmd.status != CommandStatus.PENDING.name && cmd.status != CommandStatus.DELIVERED.name) {
                                continue
                            }
                            if (CrossDeviceEngine.isCommandExpired(cmd, now)) {
                                processedCommandIds.add(cmd.id)
                                householdService.updateCommandStatus(
                                    householdId,
                                    cmd.id,
                                    CommandStatus.EXPIRED,
                                    "Command TTL expired before delivery"
                                )
                                continue
                            }
                            processedCommandIds.add(cmd.id)
                            executeIncomingCommand(householdId, deviceId, cmd)
                        }
                    }
            }

            // 2. Live remote policies → mirror into Room with HLC merge & report real ACK status
            launch {
                householdService.observePolicies(householdId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Policy mirror error", err)
                    }
                    .collect { policies ->
                        repository.cachePoliciesLocally(policies)
                        onRefreshEnforcement()
                        reportPolicyAcksForDevice(householdId, deviceId, policies)
                    }
            }

            // 3. Live shared quotas → mirror into Room
            launch {
                householdService.observeSharedQuotas(householdId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Quota mirror error", err)
                    }
                    .collect { quotas ->
                        repository.cacheQuotasLocally(quotas)
                        onRefreshEnforcement()
                    }
            }

            // 4. Live focus sessions → mirror into Room
            launch {
                householdService.observeFocusSessions(householdId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Focus mirror error", err)
                    }
                    .collect { sessions ->
                        repository.cacheFocusSessionsLocally(sessions)
                        onRefreshEnforcement()
                    }
            }

            // 5. Live extension quotas & active extensions → merge conflict-free into local DataStore
            launch {
                householdService.observeExtensionState(householdId)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Extension state mirror error", err)
                    }
                    .collect { remoteExt ->
                        if (remoteExt != null && extensionQuotaStore.mergeRemoteState(remoteExt)) {
                            val latest = extensionQuotaStore.getState()
                            val now = System.currentTimeMillis()
                            val dateKey = com.example.data.model.ExtensionQuotaManager.currentDateKey(now)
                            latest.activeExtensions.values.forEach { ext ->
                                if (ext.isActive(now, dateKey)) {
                                    EnforcementScheduler.scheduleExtensionExpiry(context, ext.packageId, ext.expiresAtEpochMs)
                                }
                            }
                            onRefreshEnforcement()
                        }
                    }
            }
        }

        heartbeatJob = scope.launch {
            while (isActive) {
                runCatching {
                    val battery = DeviceTelemetryHelper.readBattery(context)
                    val maxPolicyVer = db.policyDao().observeAll().first().maxOfOrNull { it.version } ?: 1L
                    householdService.sendHeartbeat(
                        householdId = householdId,
                        deviceId = deviceId,
                        batteryPct = battery.percentage,
                        isCharging = battery.isCharging,
                        todayUsageMinutes = todayUsageMinutesProvider(),
                        policyVersion = maxPolicyVer
                    )
                }.onFailure { Log.w(TAG, "Heartbeat skipped", it) }

                val prefsNow = runCatching { prefsStore.preferencesFlow.first() }.getOrNull()
                val perfConfig = prefsNow?.let {
                    DeviceTelemetryHelper.resolvePerformanceState(context, it).config
                }
                val interval = if (isScreenOnProvider()) {
                    perfConfig?.heartbeatIntervalMs ?: CrossDeviceEngine.HEARTBEAT_INTERVAL_MS
                } else {
                    perfConfig?.heartbeatIdleMs ?: CrossDeviceEngine.HEARTBEAT_IDLE_MS
                }
                delay(interval)
            }
        }
    }

    private suspend fun executeIncomingCommand(
        householdId: String,
        deviceId: String,
        cmd: RemoteCommand
    ) {
        val prefs = prefsStore.preferencesFlow.first()
        val isFa = prefs.language == AppLanguage.FA
        val issuerRole = cmd.issuerRole.ifBlank { DeviceRole.MANAGER.name }

        // Transition PENDING → DELIVERED before execution
        householdService.updateCommandStatus(householdId, cmd.id, CommandStatus.DELIVERED)

        val execResult = runCatching {
            when (CommandType.fromRaw(cmd.commandType)) {
                CommandType.LOCK_DEVICE -> {
                    prefsStore.setRemoteLockState(true, issuerRole)
                    householdService.applyDeviceLockStateFromCommand(
                        householdId = householdId,
                        deviceId = deviceId,
                        commandId = cmd.id,
                        locked = true,
                        lockSourceRole = issuerRole
                    ).getOrThrow()
                    NotificationHelper.showAlert(
                        context = context,
                        channelId = NotificationHelper.CHANNEL_CRITICAL,
                        notificationId = NotificationHelper.ID_REMOTE_COMMAND,
                        title = if (isFa) "دستگاه قفل شد" else "Device locked",
                        body = if (isFa) "قفل از راه دور توسط مدیر اجرا شد." else "Remote lock applied by manager."
                    )
                    onRefreshEnforcement()
                }

                CommandType.UNLOCK_DEVICE -> {
                    if (!CrossDeviceEngine.canOverrideManagerLock(issuerRole, prefs.remoteLockSourceRole)) {
                        throw IllegalStateException("Manager lock cannot be cleared by member command")
                    }
                    prefsStore.setRemoteLockState(false, "")
                    householdService.applyDeviceLockStateFromCommand(
                        householdId = householdId,
                        deviceId = deviceId,
                        commandId = cmd.id,
                        locked = false,
                        lockSourceRole = ""
                    ).getOrThrow()
                    onRefreshEnforcement()
                }

                CommandType.BLOCK_APP -> {
                    val pkg = cmd.payload.trim()
                    require(pkg.isNotBlank()) { "Missing package ID" }
                    val existing = db.policyDao().getById(FocusSyncRepository.sanitizeDocId(pkg))
                    val label = existing?.appLabel ?: runCatching {
                        val ai = context.packageManager.getApplicationInfo(pkg, 0)
                        context.packageManager.getApplicationLabel(ai).toString()
                    }.getOrDefault(pkg.substringAfterLast('.'))
                    val now = System.currentTimeMillis()
                    val docId = FocusSyncRepository.sanitizeDocId(pkg)
                    db.policyDao().upsert(
                        CachedPolicyEntity(
                            policyId = docId,
                            packageId = pkg,
                            appLabel = label,
                            category = existing?.category ?: AppCategory.guessFromPackage(pkg, label).name,
                            listType = PolicyListType.ALWAYS_BLOCKED.name,
                            dailyLimitMinutes = 0L,
                            weeklyLimitMinutes = existing?.weeklyLimitMinutes ?: 0L,
                            sharedQuota = existing?.sharedQuota ?: true,
                            maxLaunchesPerDay = existing?.maxLaunchesPerDay ?: 0L,
                            minCooldownMinutes = existing?.minCooldownMinutes ?: 0L,
                            breakIntervalMinutes = existing?.breakIntervalMinutes ?: 0L,
                            breakDurationMinutes = existing?.breakDurationMinutes ?: 0L,
                            scheduleStartMin = existing?.scheduleStartMin ?: 0L,
                            scheduleEndMin = existing?.scheduleEndMin ?: 1439L,
                            scheduleDaysMask = existing?.scheduleDaysMask ?: 127L,
                            holidayExempt = existing?.holidayExempt ?: false,
                            strictLocked = CrossDeviceEngine.isManagerRole(issuerRole),
                            enabled = true,
                            version = (existing?.version ?: 0L) + 1L,
                            updatedAtEpochMs = now,
                            syncStatus = PolicySyncStatus.SYNCED,
                            localModifiedAtMs = now,
                            targetDeviceIdsCsv = deviceId,
                            targetGroupId = ""
                        )
                    )
                    onRefreshEnforcement()
                }

                CommandType.UNBLOCK_APP -> {
                    val pkg = cmd.payload.trim()
                    val docId = FocusSyncRepository.sanitizeDocId(pkg)
                    val existing = db.policyDao().getById(docId)
                    if (existing != null) {
                        db.policyDao().upsert(
                            existing.copy(
                                enabled = false,
                                syncStatus = PolicySyncStatus.SYNCED,
                                updatedAtEpochMs = System.currentTimeMillis()
                            )
                        )
                        onRefreshEnforcement()
                    }
                }

                CommandType.BLOCK_GROUP -> {
                    val cat = AppCategory.fromRaw(cmd.payload.trim())
                    val now = System.currentTimeMillis()
                    db.policyDao().observeAll().first()
                        .filter { it.category == cat.name }
                        .forEach { entity ->
                            db.policyDao().upsert(
                                entity.copy(
                                    listType = PolicyListType.ALWAYS_BLOCKED.name,
                                    dailyLimitMinutes = 0L,
                                    strictLocked = CrossDeviceEngine.isManagerRole(issuerRole),
                                    enabled = true,
                                    updatedAtEpochMs = now,
                                    syncStatus = PolicySyncStatus.SYNCED
                                )
                            )
                        }
                    onRefreshEnforcement()
                }

                CommandType.START_FOCUS -> {
                    val minutes = cmd.payload.trim().toLongOrNull()?.coerceIn(5L, 240L) ?: 25L
                    val now = System.currentTimeMillis()
                    val blocked = db.policyDao().observeAll().first()
                        .filter { it.enabled }
                        .map { it.packageId }
                    val sid = "focus_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    db.focusSessionDao().upsert(
                        CachedFocusSessionEntity(
                            sessionId = sid,
                            title = if (isFa) "تمرکز از راه دور" else "Remote Focus",
                            durationMinutes = minutes,
                            remainingSeconds = minutes * 60L,
                            status = FocusSessionStatus.ACTIVE.name,
                            blockedPackagesCsv = blocked.joinToString(","),
                            allowedEssentialsCsv = "",
                            strictMode = true,
                            crossDevice = true,
                            participatingDeviceIdsCsv = deviceId,
                            startedAtEpochMs = now,
                            endsAtEpochMs = now + minutes * 60_000L,
                            pendingSync = false,
                            updatedAtEpochMs = now
                        )
                    )
                    EnforcementScheduler.scheduleFocusEnd(context, sid, now + minutes * 60_000L)
                    onRefreshEnforcement()
                }

                CommandType.END_FOCUS -> {
                    val now = System.currentTimeMillis()
                    db.focusSessionDao().observeAll().first()
                        .filter { it.status == FocusSessionStatus.ACTIVE.name || it.status == FocusSessionStatus.PAUSED.name }
                        .forEach { session ->
                            db.focusSessionDao().upsert(
                                session.copy(
                                    status = FocusSessionStatus.COMPLETED.name,
                                    remainingSeconds = 0L,
                                    pendingSync = false,
                                    updatedAtEpochMs = now
                                )
                            )
                        }
                    EnforcementScheduler.cancelFocusEnd(context)
                    onRefreshEnforcement()
                }

                CommandType.REVOKE_DEVICE -> {
                    householdService.logTamperEvent(
                        householdId,
                        TamperEventType.DEVICE_REVOKED,
                        deviceId,
                        "Device revoked from household",
                        TamperSeverity.CRITICAL
                    )
                    prefsStore.setHouseholdState("", "", DeviceRole.MANAGER.name)
                }

                CommandType.SYNC_NOW -> {
                    onRefreshEnforcement()
                    val current = db.policyDao().getAllIncludingDeleted().map { it.toAppPolicy() }
                    reportPolicyAcksForDevice(householdId, deviceId, current)
                }

                CommandType.PING -> {
                    val battery = DeviceTelemetryHelper.readBattery(context)
                    val maxPolicyVer = db.policyDao().observeAll().first().maxOfOrNull { it.version } ?: 1L
                    householdService.sendHeartbeat(
                        householdId = householdId,
                        deviceId = deviceId,
                        batteryPct = battery.percentage,
                        isCharging = battery.isCharging,
                        todayUsageMinutes = todayUsageMinutesProvider(),
                        policyVersion = maxPolicyVer
                    )
                }
            }
        }

        if (execResult.isSuccess) {
            householdService.updateCommandStatus(householdId, cmd.id, CommandStatus.EXECUTED)
        } else {
            val reason = execResult.exceptionOrNull()?.localizedMessage ?: "Execution error"
            householdService.updateCommandStatus(householdId, cmd.id, CommandStatus.FAILED, reason)
        }
    }

    private suspend fun reportPolicyAcksForDevice(
        householdId: String,
        deviceId: String,
        policies: List<AppPolicy>
    ) {
        val a11yOk = FocusAccessibilityService.isConnected.value
        val usageOk = UsageMonitor(context).hasUsageStatsPermission()
        val overlayOk = android.provider.Settings.canDrawOverlays(context)
        val deviceName = android.os.Build.MODEL.orEmpty().ifBlank { "Android" }.take(60)
        val now = System.currentTimeMillis()
        for (p in policies.take(20)) {
            val pid = p.id.ifBlank { FocusSyncRepository.sanitizeDocId(p.packageId) }
            val sig = "${p.version}:${p.mutationId}:${p.enabled}:${p.isDeleted}:$a11yOk:$usageOk"
            if (lastAckedMutationByPolicy[pid] == sig) continue
            lastAckedMutationByPolicy[pid] = sig

            val applies = CrossDeviceEngine.doesPolicyApplyToDevice(p, deviceId)
            val state: String
            val reason: String
            when {
                !applies -> {
                    state = PolicyAckState.SKIPPED_TARGET
                    reason = "Targeted to another device"
                }
                p.isDeleted || !p.enabled -> {
                    state = PolicyAckState.ENFORCED
                    reason = "Policy disabled/removed"
                }
                !a11yOk && !usageOk -> {
                    state = PolicyAckState.FAILED
                    reason = "Accessibility & Usage Access disabled"
                }
                !a11yOk -> {
                    state = PolicyAckState.DELIVERED
                    reason = if (overlayOk) "Waiting for Accessibility Service" else "Accessibility & Overlay disabled"
                }
                else -> {
                    state = PolicyAckState.ENFORCED
                    reason = ""
                }
            }
            runCatching {
                householdService.reportPolicyAck(
                    householdId = householdId,
                    ack = PolicyAckRecord(
                        policyId = pid,
                        packageId = p.packageId,
                        deviceId = deviceId,
                        deviceName = deviceName,
                        version = p.version,
                        state = state,
                        transport = "CLOUD",
                        reason = reason,
                        accessibilityEnabled = a11yOk,
                        updatedAtEpochMs = now
                    )
                )
            }
        }
    }

    private companion object {
        const val TAG = "BgCrossDeviceAgent"
    }
}
