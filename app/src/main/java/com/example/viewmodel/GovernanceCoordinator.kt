package com.example.viewmodel

import android.content.Context
import android.net.Uri
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.WidgetCachedSnapshot
import com.example.data.local.WidgetSnapshotStore
import com.example.data.model.AppPolicy
import com.example.data.model.BackupKdfMode
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupSection
import com.example.data.model.DeviceRole
import com.example.data.model.LedgerEventType
import com.example.data.model.ProfileApplyMode
import com.example.data.model.RuleProfile
import com.example.data.model.SharedTimeLedgerEvent
import com.example.data.model.TimeExtensionRequest
import com.example.data.remote.GovernanceSyncRepository
import com.example.domain.ProfileDiffEngine
import com.example.security.CryptoBackupEngine
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.HapticFeedbackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight coordinator isolating state and actions for all 7 new Sync capabilities
 * so FocusSyncViewModel and MainActivity remain clean and modular.
 */
class GovernanceCoordinator(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val repo: GovernanceSyncRepository = GovernanceSyncRepository(context.applicationContext),
    private val localDb: FocusSyncDatabase = FocusSyncDatabase.getInstance(context.applicationContext),
    private val haptics: HapticFeedbackManager = HapticFeedbackManager.getInstance(context.applicationContext)
) {
    private val _requests = MutableStateFlow<List<TimeExtensionRequest>>(emptyList())
    val requests: StateFlow<List<TimeExtensionRequest>> = _requests.asStateFlow()

    private val _ledgerEvents = MutableStateFlow<List<SharedTimeLedgerEvent>>(emptyList())
    val ledgerEvents: StateFlow<List<SharedTimeLedgerEvent>> = _ledgerEvents.asStateFlow()

    private val _customProfiles = MutableStateFlow<List<RuleProfile>>(emptyList())
    val customProfiles: StateFlow<List<RuleProfile>> = _customProfiles.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _backupStatus = MutableStateFlow<String?>(null)
    val backupStatus: StateFlow<String?> = _backupStatus.asStateFlow()

    private val _pendingRestore = MutableStateFlow<CryptoBackupEngine.DecryptedBackup?>(null)
    private val _pendingRestoreDiff = MutableStateFlow<CryptoBackupEngine.BackupDiff?>(null)
    val pendingRestoreDiff: StateFlow<CryptoBackupEngine.BackupDiff?> = _pendingRestoreDiff.asStateFlow()

    private var activeHouseholdId: String = ""
    private var oldestLedgerCursor: Long? = null

    init {
        scope.launch {
            repo.observeCachedRequests().collectLatest { _requests.value = it }
        }
        scope.launch {
            repo.observeCachedLedger().collectLatest { list ->
                _ledgerEvents.value = list
                oldestLedgerCursor = list.minOfOrNull { it.eventEpochMs }
            }
        }
        scope.launch {
            repo.observeCachedProfiles().collectLatest { _customProfiles.value = it }
        }
    }

    fun bindHousehold(householdId: String) {
        if (householdId.isBlank() || householdId == activeHouseholdId) return
        activeHouseholdId = householdId
        scope.launch {
            repo.observeRemoteRequests(householdId).collectLatest { _requests.value = it }
        }
        scope.launch {
            repo.fetchLedgerPage(householdId, cursorEpochMs = null, pageSize = 30L)
        }
    }

    fun updateWidgetSnapshot(
        remainingSharedMinutes: Long,
        dailyGoalMinutes: Long,
        isFocusActive: Boolean,
        isPaused: Boolean,
        activeDeviceCount: Int,
        lastSyncEpochMs: Long,
        isFa: Boolean
    ) {
        WidgetSnapshotStore.writeAndRefresh(
            context,
            WidgetCachedSnapshot(
                remainingSharedMinutes = remainingSharedMinutes,
                dailyGoalMinutes = dailyGoalMinutes,
                isFocusActive = isFocusActive,
                isPaused = isPaused,
                activeDeviceCount = activeDeviceCount,
                lastSyncEpochMs = lastSyncEpochMs,
                isFa = isFa
            )
        )
    }

    fun submitTimeRequest(
        householdId: String,
        deviceId: String,
        deviceName: String,
        minutes: Long,
        reason: String,
        isFa: Boolean
    ) {
        val hh = householdId.ifBlank { activeHouseholdId }
        if (hh.isBlank()) {
            _statusMessage.value = if (isFa) "برای ثبت درخواست ابتدا حساب یا خانواده را متصل کنید." else "Connect a household first."
            return
        }
        scope.launch {
            _isBusy.value = true
            val res = repo.createTimeRequest(hh, deviceId, deviceName, minutes, reason)
            _isBusy.value = false
            _statusMessage.value = res.fold(
                onSuccess = {
                    haptics.trigger(HapticEvent.SUCCESS, deduplicationKey = "req_create_${it.id}")
                    if (isFa) "درخواست ${it.requestedMinutes} دقیقه ثبت شد." else "Request for ${it.requestedMinutes}m sent."
                },
                onFailure = {
                    haptics.trigger(HapticEvent.ERROR)
                    if (isFa) "خطا در ثبت درخواست: ${it.message}" else "Request failed: ${it.message}"
                }
            )
        }
    }

    fun decideTimeRequest(
        householdId: String,
        request: TimeExtensionRequest,
        approve: Boolean,
        actorRole: String,
        actorDeviceId: String,
        actorDeviceName: String,
        currentBalanceMinutes: Long,
        note: String,
        isFa: Boolean,
        onBalanceGranted: (Long) -> Unit = {}
    ) {
        val hh = householdId.ifBlank { request.householdId }.ifBlank { activeHouseholdId }
        scope.launch {
            _isBusy.value = true
            val res = repo.decideTimeRequestAtomic(
                householdId = hh,
                requestId = request.id,
                approve = approve,
                actorRole = actorRole,
                actorDeviceId = actorDeviceId,
                actorDeviceName = actorDeviceName,
                currentSharedBalanceMinutes = currentBalanceMinutes,
                decisionNote = note
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { applied ->
                    if (approve) {
                        haptics.trigger(HapticEvent.TIME_GRANTED, deduplicationKey = "req_approve_${request.id}")
                        onBalanceGranted(applied.updatedRequest.requestedMinutes)
                    } else {
                        haptics.trigger(HapticEvent.WARNING, deduplicationKey = "req_reject_${request.id}")
                    }
                    _statusMessage.value = if (approve) {
                        if (isFa) "درخواست با موفقیت تأیید و در تاریخچه ثبت شد." else "Request approved and logged."
                    } else {
                        if (isFa) "درخواست رد و در تاریخچه ثبت شد." else "Request rejected and logged."
                    }
                },
                onFailure = { err ->
                    haptics.trigger(HapticEvent.ERROR)
                    _statusMessage.value = if (isFa) "خطا: ${err.message}" else "Error: ${err.message}"
                }
            )
        }
    }

    fun cancelTimeRequest(
        householdId: String,
        request: TimeExtensionRequest,
        actorRole: String,
        isFa: Boolean
    ) {
        val hh = householdId.ifBlank { request.householdId }.ifBlank { activeHouseholdId }
        scope.launch {
            _isBusy.value = true
            val res = repo.cancelTimeRequest(hh, request, actorRole)
            _isBusy.value = false
            _statusMessage.value = res.fold(
                onSuccess = {
                    haptics.trigger(HapticEvent.LIGHT_TAP, deduplicationKey = "req_cancel_${request.id}")
                    if (isFa) "درخواست لغو شد." else "Request cancelled."
                },
                onFailure = {
                    haptics.trigger(HapticEvent.ERROR)
                    if (isFa) "لغو انجام نشد: ${it.message}" else "Cancel failed: ${it.message}"
                }
            )
        }
    }

    fun loadMoreLedger() {
        val hh = activeHouseholdId.ifBlank { return }
        scope.launch {
            repo.fetchLedgerPage(hh, cursorEpochMs = oldestLedgerCursor, pageSize = 30L)
        }
    }

    fun saveCustomProfile(profile: RuleProfile, isFa: Boolean) {
        val cleanName = profile.name.trim().take(60)
        if (cleanName.isEmpty()) {
            haptics.trigger(HapticEvent.ERROR)
            _statusMessage.value = if (isFa) "نام پروفایل نمی‌تواند خالی باشد." else "Profile name cannot be empty."
            return
        }
        scope.launch {
            val res = repo.saveRuleProfile(
                profile.copy(
                    householdId = profile.householdId.ifBlank { activeHouseholdId },
                    name = cleanName,
                    description = profile.description.trim().take(160)
                )
            )
            _statusMessage.value = res.fold(
                onSuccess = {
                    haptics.trigger(HapticEvent.SUCCESS, deduplicationKey = "profile_save_${it.id}_v${it.version}")
                    if (isFa) "پروفایل «${it.name}» ذخیره شد." else "Profile \"${it.name}\" saved."
                },
                onFailure = {
                    haptics.trigger(HapticEvent.ERROR)
                    if (isFa) "خطا در ذخیره پروفایل" else "Failed to save profile"
                }
            )
        }
    }

    fun renameCustomProfile(profile: RuleProfile, newName: String, newDescription: String, isFa: Boolean) {
        val cleanName = newName.trim().take(60)
        if (cleanName.isEmpty()) {
            haptics.trigger(HapticEvent.ERROR)
            _statusMessage.value = if (isFa) "نام پروفایل نمی‌تواند خالی باشد." else "Profile name cannot be empty."
            return
        }
        saveCustomProfile(
            profile.copy(
                name = cleanName,
                description = newDescription.trim().take(160),
                version = profile.version + 1L
            ),
            isFa = isFa
        )
    }

    fun deleteCustomProfile(profile: RuleProfile, isFa: Boolean = true) {
        scope.launch {
            val res = runCatching { repo.deleteRuleProfile(profile) }
            res.fold(
                onSuccess = {
                    haptics.trigger(HapticEvent.SUCCESS, deduplicationKey = "profile_del_${profile.id}")
                    _statusMessage.value = if (isFa) "پروفایل «${profile.name}» حذف شد." else "Profile \"${profile.name}\" deleted."
                },
                onFailure = { err ->
                    haptics.trigger(HapticEvent.ERROR)
                    _statusMessage.value = if (isFa) "خطا در حذف پروفایل: ${err.message}" else "Delete failed: ${err.message}"
                }
            )
        }
    }

    fun postLedgerCorrection(
        originalEvent: SharedTimeLedgerEvent,
        actorUid: String,
        actorRole: String,
        actorDeviceId: String,
        actorDeviceName: String,
        currentBalanceMinutes: Long,
        deltaMinutes: Long,
        reason: String,
        isFa: Boolean,
        onBalanceAdjusted: (Long) -> Unit = {}
    ) {
        scope.launch {
            _isBusy.value = true
            val now = System.currentTimeMillis()
            val txId = "corr_${java.util.UUID.randomUUID().toString().replace("-", "").take(14)}"
            val built = com.example.domain.TimeGovernanceEngine.buildCorrectionEvent(
                originalEvent = originalEvent,
                actorUid = actorUid.ifBlank { "local" },
                actorRole = actorRole,
                actorDeviceId = actorDeviceId,
                actorDeviceName = actorDeviceName,
                currentBalanceMinutes = currentBalanceMinutes,
                deltaMinutes = deltaMinutes,
                reason = reason,
                nowEpochMs = now,
                transactionId = txId
            )
            val correction = built.getOrElse { err ->
                _isBusy.value = false
                haptics.trigger(HapticEvent.ERROR)
                _statusMessage.value = if (isFa) "اصلاحیه مجاز نیست: ${err.message}" else "Correction rejected: ${err.message}"
                return@launch
            }
            val res = repo.appendLedgerEvent(
                householdId = correction.householdId.ifBlank { activeHouseholdId.ifBlank { "local" } },
                eventType = LedgerEventType.TIME_CORRECTION,
                actorRole = correction.actorRole,
                actorDeviceId = correction.actorDeviceId,
                actorDeviceName = correction.actorDeviceName,
                previousBalanceMinutes = correction.previousBalanceMinutes,
                deltaMinutes = correction.deltaMinutes,
                reason = correction.reason,
                targetDeviceId = correction.targetDeviceId,
                relatedRequestId = correction.relatedRequestId,
                correctionOfEventId = correction.correctionOfEventId
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    haptics.trigger(HapticEvent.SUCCESS, deduplicationKey = "ledger_corr_$txId")
                    onBalanceAdjusted(correction.newBalanceMinutes)
                    _statusMessage.value = if (isFa) {
                        "اصلاحیه (${if (correction.deltaMinutes > 0) "+" else ""}${correction.deltaMinutes}د) در تاریخچه زمان ثبت شد."
                    } else {
                        "Correction (${if (correction.deltaMinutes > 0) "+" else ""}${correction.deltaMinutes}m) appended to ledger."
                    }
                },
                onFailure = { err ->
                    haptics.trigger(HapticEvent.ERROR)
                    _statusMessage.value = if (isFa) "خطا در ثبت اصلاحیه: ${err.message}" else "Correction failed: ${err.message}"
                }
            )
        }
    }

    fun applyProfile(
        currentPolicies: List<AppPolicy>,
        profile: RuleProfile,
        mode: ProfileApplyMode,
        actorDeviceId: String,
        actorDeviceName: String,
        actorRole: String,
        currentBalanceMinutes: Long,
        isFa: Boolean,
        onApplied: (List<AppPolicy>) -> Unit
    ) {
        scope.launch {
            val now = System.currentTimeMillis()
            val updated = withContext(Dispatchers.Default) {
                ProfileDiffEngine.applyProfile(currentPolicies, profile, mode, actorDeviceId, now)
            }
            repo.persistPoliciesLocally(updated, now)
            repo.appendLedgerEvent(
                householdId = activeHouseholdId.ifBlank { "local" },
                eventType = LedgerEventType.PROFILE_APPLIED,
                actorRole = actorRole.ifBlank { DeviceRole.PRIMARY.name },
                actorDeviceId = actorDeviceId,
                actorDeviceName = actorDeviceName,
                previousBalanceMinutes = currentBalanceMinutes,
                deltaMinutes = 0L,
                reason = "${profile.name} (${mode.name}, ${updated.size} rules)"
            )
            haptics.trigger(HapticEvent.SUCCESS, deduplicationKey = "profile_apply_${profile.id}_$now")
            onApplied(updated)
            _statusMessage.value = if (isFa) {
                "پروفایل «${profile.name}» (${mode.name}) اعمال شد."
            } else {
                "Profile \"${profile.name}\" (${mode.name}) applied."
            }
        }
    }

    fun exportEncryptedBackupToUri(
        uri: Uri,
        mode: BackupKdfMode,
        password: CharArray?,
        sections: List<BackupSection>,
        policies: List<AppPolicy>,
        appVersion: String,
        isFa: Boolean
    ) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val payload = JSONObject()
                if (BackupSection.RULES in sections || BackupSection.SCHEDULES in sections) {
                    val arr = JSONArray()
                    policies.filter { !it.isDeleted }.forEach { p ->
                        arr.put(
                            JSONObject()
                                .put("packageId", p.packageId)
                                .put("appLabel", p.appLabel)
                                .put("category", p.category)
                                .put("listType", p.listType)
                                .put("dailyLimitMinutes", p.dailyLimitMinutes)
                                .put("weeklyLimitMinutes", p.weeklyLimitMinutes)
                                .put("scheduleStartMin", p.scheduleStartMin)
                                .put("scheduleEndMin", p.scheduleEndMin)
                                .put("scheduleDaysMask", p.scheduleDaysMask)
                                .put("enabled", p.enabled)
                        )
                    }
                    payload.put("rules", arr)
                }
                if (BackupSection.PROFILES in sections) {
                    val profArr = JSONArray()
                    _customProfiles.value.forEach { prof ->
                        profArr.put(
                            JSONObject()
                                .put("id", prof.id)
                                .put("name", prof.name)
                                .put("description", prof.description)
                                .put("policiesJson", prof.policiesJson)
                                .put("version", prof.version)
                        )
                    }
                    payload.put("profiles", profArr)
                }
                val encoded = when (mode) {
                    BackupKdfMode.PBKDF2_HMAC_SHA256 -> CryptoBackupEngine.encryptPortable(
                        rawPayload = payload,
                        password = password ?: CharArray(0),
                        includedSections = sections,
                        appVersion = appVersion,
                        sourceHouseholdHint = activeHouseholdId.take(12)
                    )
                    BackupKdfMode.ANDROID_KEYSTORE -> CryptoBackupEngine.encryptLocalKeystore(
                        rawPayload = payload,
                        includedSections = sections,
                        appVersion = appVersion,
                        sourceHouseholdHint = activeHouseholdId.take(12)
                    )
                }.getOrThrow()

                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(encoded.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Cannot open backup destination")
                encoded.length
            }
            password?.fill('\u0000')
            haptics.trigger(HapticEvent.SUCCESS, deduplicationKey = "backup_export_$res")
            _backupStatus.value = if (isFa) "پشتیبان رمزگذاری‌شده ذخیره شد ($res بایت)." else "Encrypted backup saved ($res bytes)."
        }
    }

    fun previewEncryptedBackupFromUri(
        uri: Uri,
        password: CharArray?,
        currentPolicies: List<AppPolicy>,
        isFa: Boolean
    ) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read selected file")
                    val decrypted = CryptoBackupEngine.decrypt(raw, password).getOrThrow()
                    val diff = CryptoBackupEngine.computeDiff(
                        decrypted = decrypted,
                        currentPolicies = currentPolicies,
                        currentProfiles = _customProfiles.value,
                        mode = BackupRestoreMode.MERGE
                    )
                    decrypted to diff
                }
            }
            password?.fill('\u0000')
            res.fold(
                onSuccess = { (dec, diff) ->
                    haptics.trigger(HapticEvent.MEDIUM_IMPACT)
                    _pendingRestore.value = dec
                    _pendingRestoreDiff.value = diff
                    _backupStatus.value = null
                },
                onFailure = { err ->
                    haptics.trigger(HapticEvent.ERROR)
                    _backupStatus.value = if (isFa) "رمزگشایی یا اعتبارسنجی فایل ناموفق بود: ${err.message}" else "Restore validation failed: ${err.message}"
                }
            )
        }
    }

    fun confirmRestore(
        mode: BackupRestoreMode,
        actorDeviceId: String,
        actorDeviceName: String,
        actorRole: String,
        isFa: Boolean,
        onRestored: () -> Unit
    ) {
        val dec = _pendingRestore.value ?: return
        scope.launch {
            runCatching {
                val rulesArr = dec.payload.optJSONArray("rules") ?: JSONArray()
                val now = System.currentTimeMillis()
                val toUpsert = buildList {
                    for (i in 0 until rulesArr.length()) {
                        val r = rulesArr.optJSONObject(i) ?: continue
                        val pkg = r.optString("packageId", "").takeIf { it.isNotBlank() } ?: continue
                        add(
                            AppPolicy(
                                id = "pol_${pkg.replace('.', '_')}",
                                packageId = pkg,
                                appLabel = r.optString("appLabel", pkg),
                                category = r.optString("category", "OTHER"),
                                listType = r.optString("listType", "LIMITED"),
                                dailyLimitMinutes = r.optLong("dailyLimitMinutes", 60L),
                                weeklyLimitMinutes = r.optLong("weeklyLimitMinutes", 420L),
                                scheduleStartMin = r.optLong("scheduleStartMin", 0L),
                                scheduleEndMin = r.optLong("scheduleEndMin", 1439L),
                                scheduleDaysMask = r.optLong("scheduleDaysMask", 127L),
                                enabled = r.optBoolean("enabled", true),
                                version = 1L,
                                updatedByDeviceId = actorDeviceId,
                                clientUpdatedAtEpochMs = now
                            )
                        )
                    }
                }
                if (mode == BackupRestoreMode.REPLACE) {
                    localDb.policyDao().clearAll()
                }
                if (toUpsert.isNotEmpty()) {
                    repo.persistPoliciesLocally(toUpsert, now)
                }
                repo.appendLedgerEvent(
                    householdId = activeHouseholdId.ifBlank { "local" },
                    eventType = LedgerEventType.BACKUP_RESTORED,
                    actorRole = actorRole,
                    actorDeviceId = actorDeviceId,
                    actorDeviceName = actorDeviceName,
                    previousBalanceMinutes = 0L,
                    deltaMinutes = 0L,
                    reason = "Backup restored (${mode.name}, ${toUpsert.size} rules)"
                )
            }.fold(
                onSuccess = {
                    haptics.trigger(HapticEvent.SUCCESS)
                    _backupStatus.value = if (isFa) "بازیابی نسخه پشتیبان با موفقیت انجام شد." else "Backup restored successfully."
                    _pendingRestore.value = null
                    _pendingRestoreDiff.value = null
                    onRestored()
                },
                onFailure = { err ->
                    haptics.trigger(HapticEvent.ERROR)
                    _backupStatus.value = if (isFa) "خطا در بازیابی: ${err.message}" else "Restore failed: ${err.message}"
                }
            )
        }
    }

    fun dismissRestorePreview() {
        _pendingRestore.value = null
        _pendingRestoreDiff.value = null
    }
}
