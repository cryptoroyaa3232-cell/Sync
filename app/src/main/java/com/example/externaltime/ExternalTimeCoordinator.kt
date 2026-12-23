package com.example.externaltime

import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.model.AppPolicy
import com.example.domain.PerformanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Independent, optional coordinator for External Time Management Integration.
 * Reuses FocusSyncDatabase, LocalPreferencesStore, and the existing policy sync pipeline
 * without introducing a parallel enforcement engine or foreground service.
 */
class ExternalTimeCoordinator(
    private val db: FocusSyncDatabase,
    private val prefsStore: LocalPreferencesStore,
    private val scope: CoroutineScope,
    private val registry: ExternalAdapterRegistry = ExternalAdapterRegistry(),
    private val tokenCipher: ExternalTokenCipher = ExternalTokenCipher(),
    private val existingPoliciesProvider: () -> List<AppPolicy>,
    private val currentDeviceIdProvider: () -> String,
    private val onPushPolicyToTargets: suspend (AppPolicy) -> Unit,
    private val isScreenOnProvider: () -> Boolean = { true },
    private val isOnlineProvider: () -> Boolean = { true },
    private val performanceModeProvider: () -> PerformanceMode = { PerformanceMode.BALANCED },
    private val onStatusMessage: (String) -> Unit = {}
) {
    private val sourceDao = db.externalSourceDao()
    private val ruleDao = db.externalRuleDao()
    private val logDao = db.externalSyncLogDao()

    val capabilities: List<ExternalSourceCapability> = registry.capabilities()

    val sources: StateFlow<List<ExternalSourceConfig>> = sourceDao.observeAll()
        .map { list -> list.map { it.toConfig() } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val rules: StateFlow<List<ExternalTimeRule>> = ruleDao.observeAll()
        .map { list -> list.map { it.toRule() } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val logs: StateFlow<List<ExternalSyncLogEntry>> = logDao.observeRecent(40)
        .map { list -> list.map { it.toEntry() } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastNotice = MutableStateFlow<String?>(null)
    val lastNotice: StateFlow<String?> = _lastNotice.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearNotices() {
        _lastNotice.value = null
        _lastError.value = null
    }

    fun setModuleEnabled(enabled: Boolean) {
        scope.launch {
            prefsStore.setExternalTimeEnabled(enabled)
            if (enabled) {
                ensureDefaultSourceRows()
                appendLog(
                    sourceId = "system",
                    sourceType = ExternalSourceType.SAF_FILE,
                    status = "MODULE_ENABLED",
                    message = "ماژول اتصال به مدیریت زمان خارجی توسط کاربر فعال شد.",
                    isError = false,
                    rulesCount = 0
                )
            } else {
                appendLog(
                    sourceId = "system",
                    sourceType = ExternalSourceType.SAF_FILE,
                    status = "MODULE_DISABLED",
                    message = "ماژول غیرفعال شد؛ سیستم فعلی Sync بدون تغییر ادامه می‌دهد.",
                    isError = false,
                    rulesCount = 0
                )
            }
        }
    }

    fun setApplyOnSourceDevice(apply: Boolean) {
        scope.launch {
            prefsStore.setExternalApplyOnSourceDevice(apply)
            appendLog(
                sourceId = "system",
                sourceType = ExternalSourceType.SAF_FILE,
                status = "SOURCE_POLICY_CHANGED",
                message = if (apply) {
                    "اعمال قوانین واردشده روی دستگاه مبدأ فعال شد."
                } else {
                    "اعمال قوانین واردشده روی دستگاه مبدأ غیرفعال شد (پیش‌فرض امن)."
                },
                isError = false,
                rulesCount = 0
            )
        }
    }

    suspend fun ensureDefaultSourceRows() = withContext(Dispatchers.IO) {
        val existing = sourceDao.getAll().associateBy { it.sourceId }
        val defaults = listOf(
            ExternalSourceConfig(
                sourceId = "saf_file_default",
                sourceType = ExternalSourceType.SAF_FILE,
                displayName = ExternalSourceType.SAF_FILE.titleFa,
                status = ExternalConnectionStatus.NOT_CONNECTED
            ),
            ExternalSourceConfig(
                sourceId = "share_intent_default",
                sourceType = ExternalSourceType.SHARE_INTENT,
                displayName = ExternalSourceType.SHARE_INTENT.titleFa,
                status = ExternalConnectionStatus.NOT_CONNECTED
            ),
            ExternalSourceConfig(
                sourceId = "https_api_default",
                sourceType = ExternalSourceType.HTTPS_API,
                displayName = ExternalSourceType.HTTPS_API.titleFa,
                status = ExternalConnectionStatus.NOT_CONNECTED
            ),
            ExternalSourceConfig(
                sourceId = "android_digital_wellbeing",
                sourceType = ExternalSourceType.ANDROID_DIGITAL_WELLBEING,
                displayName = ExternalSourceType.ANDROID_DIGITAL_WELLBEING.titleFa,
                status = ExternalConnectionStatus.UNSUPPORTED
            )
        )
        defaults.forEach { cfg ->
            if (cfg.sourceId !in existing) {
                sourceDao.upsert(ExternalSourceEntity.fromConfig(cfg))
            }
        }
    }

    fun importFromSafFile(fileName: String, content: String) {
        scope.launch {
            val prefs = prefsStore.preferencesFlow.first()
            if (!prefs.externalTimeEnabled) {
                _lastError.value = "ابتدا ماژول اتصال به مدیریت زمان خارجی را فعال کنید."
                return@launch
            }
            ensureDefaultSourceRows()
            val current = sourceDao.getById("saf_file_default")?.toConfig()
                ?: ExternalSourceConfig("saf_file_default", ExternalSourceType.SAF_FILE, ExternalSourceType.SAF_FILE.titleFa)
            runAdapterSync(
                config = current.copy(lastFileName = fileName.ifBlank { "imported.json" }),
                rawPayload = content
            )
        }
    }

    fun importFromShareIntent(label: String, content: String) {
        scope.launch {
            val prefs = prefsStore.preferencesFlow.first()
            if (!prefs.externalTimeEnabled) {
                val msg = "برای دریافت تنظیمات اشتراکی، ابتدا در تنظیمات «اتصال به مدیریت زمان خارجی» را فعال کنید."
                _lastError.value = msg
                onStatusMessage(msg)
                return@launch
            }
            ensureDefaultSourceRows()
            val current = sourceDao.getById("share_intent_default")?.toConfig()
                ?: ExternalSourceConfig("share_intent_default", ExternalSourceType.SHARE_INTENT, ExternalSourceType.SHARE_INTENT.titleFa)
            runAdapterSync(
                config = current.copy(lastFileName = label.ifBlank { "shared_rules.json" }),
                rawPayload = content
            )
        }
    }

    fun configureHttpsSource(
        endpointUrl: String,
        plainBearerToken: String?,
        autoSyncEnabled: Boolean,
        autoSyncIntervalMinutes: Int
    ) {
        scope.launch {
            ensureDefaultSourceRows()
            val existing = sourceDao.getById("https_api_default")?.toConfig()
                ?: ExternalSourceConfig("https_api_default", ExternalSourceType.HTTPS_API, ExternalSourceType.HTTPS_API.titleFa)
            val adapter = registry.get(ExternalSourceType.HTTPS_API) as? HttpsFeedAdapter
            val urlError = adapter?.validateEndpointUrl(endpointUrl)
            if (urlError != null) {
                val msg = "آدرس HTTPS معتبر نیست: $urlError"
                _lastError.value = msg
                sourceDao.upsert(
                    ExternalSourceEntity.fromConfig(
                        existing.copy(
                            endpointUrl = endpointUrl.trim(),
                            status = ExternalConnectionStatus.FETCH_ERROR,
                            lastSyncError = msg,
                            connected = false
                        )
                    )
                )
                appendLog(existing.sourceId, existing.sourceType, ExternalConnectionStatus.FETCH_ERROR.name, msg, isError = true, 0)
                return@launch
            }

            var encToken = existing.encryptedToken
            var ivB64 = existing.tokenIv
            if (plainBearerToken != null) {
                if (plainBearerToken.isBlank()) {
                    encToken = ""
                    ivB64 = ""
                } else {
                    val encRes = tokenCipher.encrypt(plainBearerToken)
                    if (encRes.isFailure) {
                        val msg = "خطا در رمزنگاری امن توکن با Android Keystore."
                        _lastError.value = msg
                        appendLog(existing.sourceId, existing.sourceType, "SECURITY_ERROR", msg, isError = true, 0)
                        return@launch
                    }
                    val packed = encRes.getOrThrow()
                    encToken = packed.ciphertextB64
                    ivB64 = packed.ivB64
                }
            }

            val updated = existing.copy(
                endpointUrl = endpointUrl.trim(),
                encryptedToken = encToken,
                tokenIv = ivB64,
                autoSyncEnabled = autoSyncEnabled,
                autoSyncIntervalMinutes = autoSyncIntervalMinutes.coerceIn(15, 720),
                connected = true,
                status = ExternalConnectionStatus.SUPPORTED_CONNECTED,
                lastSyncError = null
            )
            sourceDao.upsert(ExternalSourceEntity.fromConfig(updated))
            _lastNotice.value = "تنظیمات فید HTTPS با موفقیت ذخیره شد."
            runAdapterSync(updated, rawPayload = null)
        }
    }

    fun syncSourceNow(sourceId: String) {
        scope.launch {
            val prefs = prefsStore.preferencesFlow.first()
            if (!prefs.externalTimeEnabled) return@launch
            val cfg = sourceDao.getById(sourceId)?.toConfig() ?: return@launch
            runAdapterSync(cfg, rawPayload = null)
        }
    }

    fun disconnectSource(sourceId: String) {
        scope.launch {
            val cfg = sourceDao.getById(sourceId)?.toConfig() ?: return@launch
            val nextStatus = if (cfg.sourceType == ExternalSourceType.ANDROID_DIGITAL_WELLBEING) {
                ExternalConnectionStatus.UNSUPPORTED
            } else {
                ExternalConnectionStatus.NOT_CONNECTED
            }
            // Disconnecting clears credentials/auto-sync but NEVER deletes local Sync policies.
            sourceDao.upsert(
                ExternalSourceEntity.fromConfig(
                    cfg.copy(
                        connected = false,
                        status = nextStatus,
                        autoSyncEnabled = false,
                        encryptedToken = "",
                        tokenIv = "",
                        lastEtag = "",
                        lastPayloadHash = "",
                        lastSyncError = null
                    )
                )
            )
            val msg = "اتصال «${cfg.displayName}» قطع شد؛ قوانین محلی Sync دست‌نخورده باقی ماندند."
            _lastNotice.value = msg
            appendLog(cfg.sourceId, cfg.sourceType, "DISCONNECTED", msg, isError = false, 0)
        }
    }

    fun maybeRunBatteryAwareAutoSync() {
        scope.launch {
            val prefs = prefsStore.preferencesFlow.first()
            if (!prefs.externalTimeEnabled) return@launch
            val https = sourceDao.getById("https_api_default")?.toConfig() ?: return@launch
            if (!https.connected || https.endpointUrl.isBlank()) return@launch
            val shouldRun = ExternalTimeSyncEngine.shouldRunAutoSync(
                moduleEnabled = prefs.externalTimeEnabled,
                autoSyncEnabled = https.autoSyncEnabled,
                intervalMinutes = https.autoSyncIntervalMinutes,
                lastSyncEpochMs = https.lastSyncEpochMs,
                nowEpochMs = System.currentTimeMillis(),
                isScreenOn = isScreenOnProvider(),
                isOnline = isOnlineProvider(),
                performanceMode = performanceModeProvider()
            )
            if (shouldRun) {
                runAdapterSync(https, rawPayload = null)
            }
        }
    }

    /**
     * Approves user-selected rules, maps them to Sync's standard AppPolicy, respects the
     * source-device exclusion default, and pushes them through Sync's existing transport pipeline.
     */
    fun applySelectedRules(
        ruleKeys: Set<String>,
        selectedTargetDeviceIds: List<String>,
        confirmOverwriteManualKeys: Set<String> = emptySet()
    ) {
        scope.launch {
            if (ruleKeys.isEmpty()) {
                _lastError.value = "هیچ قانونی برای انتقال انتخاب نشده است."
                return@launch
            }
            _isBusy.value = true
            _lastError.value = null
            try {
                val prefs = prefsStore.preferencesFlow.first()
                if (!prefs.externalTimeEnabled) {
                    _lastError.value = "ماژول غیرفعال است."
                    return@launch
                }
                val currentDevId = currentDeviceIdProvider()
                val effectiveTargets = ExternalTimeSyncEngine.resolveEffectiveTargetDevices(
                    selectedTargetDeviceIds = selectedTargetDeviceIds,
                    currentDeviceId = currentDevId,
                    applyOnSourceDevice = prefs.externalApplyOnSourceDevice
                )
                if (effectiveTargets.isEmpty()) {
                    val msg = if (!prefs.externalApplyOnSourceDevice) {
                        "حداقل یک دستگاه مقصد انتخاب کنید یا گزینه «اعمال روی دستگاه مبدأ» را روشن کنید."
                    } else {
                        "هیچ دستگاه معتبری برای انتقال یافت نشد."
                    }
                    _lastError.value = msg
                    onStatusMessage(msg)
                    return@launch
                }
                val allCached = ruleDao.getAll().associateBy { it.ruleKey }
                val existingPolicies = existingPoliciesProvider()
                val now = System.currentTimeMillis()
                var pushedCount = 0
                var skippedConflictCount = 0

                for (key in ruleKeys) {
                    val entity = allCached[key] ?: continue
                    val rule = entity.toRule()
                    if (rule.syncState == ExternalRuleSyncState.CONFLICT_MANUAL && key !in confirmOverwriteManualKeys) {
                        skippedConflictCount++
                        continue
                    }
                    val overrideId = if (key in confirmOverwriteManualKeys) rule.conflictingManualPolicyId else null
                    val existingPolicy = existingPolicies.firstOrNull {
                        it.id == (overrideId ?: rule.lastSyncedPolicyId ?: ExternalTimeRuleMapper.buildPolicyId(rule.sourceId, rule.packageId))
                    }
                    val mappedPolicy = ExternalTimeRuleMapper.toAppPolicy(
                        rule = rule,
                        targetDeviceIds = effectiveTargets,
                        overrideExistingPolicyId = overrideId,
                        existingVersion = existingPolicy?.version ?: 0L,
                        nowEpochMs = now
                    )
                    onPushPolicyToTargets(mappedPolicy)
                    ruleDao.upsert(
                        ExternalRuleEntity.fromRule(
                            rule.copy(
                                syncState = ExternalRuleSyncState.APPROVED,
                                targetDeviceIds = effectiveTargets,
                                lastSyncedPolicyId = mappedPolicy.id,
                                conflictingManualPolicyId = null,
                                conflictingManualDailyLimitMinutes = null,
                                localUpdatedAtEpochMs = now
                            )
                        )
                    )
                    pushedCount++
                }

                val summary = buildString {
                    append("$pushedCount قانون به صف همگام‌سازی Sync اضافه شد.")
                    if (effectiveTargets.isEmpty() && !prefs.externalApplyOnSourceDevice) {
                        append(" (دستگاه مبدأ به‌صورت پیش‌فرض مستثنی است؛ دستگاه مقصد انتخاب کنید.)")
                    }
                    if (skippedConflictCount > 0) {
                        append(" $skippedConflictCount قانون دستی بدون تأیید صریح حفظ شدند.")
                    }
                }
                _lastNotice.value = summary
                onStatusMessage(summary)
                appendLog("sync_push", ExternalSourceType.SAF_FILE, "APPLIED", summary, isError = false, pushedCount)
            } catch (e: Exception) {
                val msg = "خطا در انتقال قوانین: ${e.message ?: "خطای نامشخص"}"
                _lastError.value = msg
                appendLog("sync_push", ExternalSourceType.SAF_FILE, "APPLY_ERROR", msg, isError = true, 0)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun resolveRemovedRule(ruleKey: String, removeCompletely: Boolean) {
        scope.launch {
            val entity = ruleDao.getAll().firstOrNull { it.ruleKey == ruleKey } ?: return@launch
            val rule = entity.toRule()
            if (removeCompletely) {
                rule.lastSyncedPolicyId?.let { policyId ->
                    val existing = existingPoliciesProvider().firstOrNull { it.id == policyId }
                    if (existing != null && ExternalTimeRuleMapper.isExternalPolicy(existing)) {
                        onPushPolicyToTargets(existing.copy(enabled = false, isDeleted = true, version = existing.version + 1L))
                    }
                }
                ruleDao.deleteByKey(ruleKey)
                appendLog(rule.sourceId, rule.sourceType, "REMOVED_CONFIRMED", "حذف قانون ${rule.appLabel} تأیید شد.", false, 1)
            } else {
                ruleDao.upsert(
                    ExternalRuleEntity.fromRule(
                        rule.copy(enabledInSource = true, syncState = ExternalRuleSyncState.APPROVED, softDisabledAtEpochMs = null)
                    )
                )
                appendLog(rule.sourceId, rule.sourceType, "REMOVED_KEPT", "قانون ${rule.appLabel} توسط کاربر حفظ شد.", false, 1)
            }
        }
    }

    fun clearLogs() {
        scope.launch {
            logDao.clearAll()
        }
    }

    private suspend fun runAdapterSync(
        config: ExternalSourceConfig,
        rawPayload: String?
    ) {
        _isBusy.value = true
        _lastError.value = null
        try {
            val adapter = registry.get(config.sourceType)
            val decryptedToken = withContext(Dispatchers.IO) {
                if (config.encryptedToken.isNotBlank() && config.tokenIv.isNotBlank()) {
                    tokenCipher.decrypt(config.encryptedToken, config.tokenIv)
                } else null
            }
            val fetchResult = withContext(Dispatchers.IO) {
                adapter.fetch(config = config, rawPayload = rawPayload, decryptedToken = decryptedToken)
            }
            val now = System.currentTimeMillis()
            when (fetchResult) {
                is ExternalFetchResult.NotModified -> {
                    sourceDao.upsert(
                        ExternalSourceEntity.fromConfig(
                            config.copy(
                                connected = true,
                                status = ExternalConnectionStatus.SUPPORTED_CONNECTED,
                                lastEtag = fetchResult.etag ?: config.lastEtag,
                                lastSyncEpochMs = now,
                                lastSyncError = null
                            )
                        )
                    )
                    _lastNotice.value = "تغییر جدیدی در منبع خارجی وجود ندارد."
                    appendLog(config.sourceId, config.sourceType, "NOT_MODIFIED", "پاسخ 304: تغییری یافت نشد.", false, 0)
                }

                is ExternalFetchResult.Failure -> {
                    sourceDao.upsert(
                        ExternalSourceEntity.fromConfig(
                            config.copy(
                                status = fetchResult.status,
                                lastSyncError = fetchResult.messageFa,
                                lastSyncEpochMs = now,
                                connected = config.connected && fetchResult.status != ExternalConnectionStatus.UNSUPPORTED
                            )
                        )
                    )
                    _lastError.value = fetchResult.messageFa
                    onStatusMessage(fetchResult.messageFa)
                    appendLog(
                        sourceId = config.sourceId,
                        sourceType = config.sourceType,
                        status = if (fetchResult.isSecurityError) "SECURITY_ERROR" else fetchResult.status.name,
                        message = fetchResult.messageFa,
                        isError = true,
                        rulesCount = 0
                    )
                }

                is ExternalFetchResult.Success -> {
                    val existingRules = ruleDao.getBySource(config.sourceId).map { it.toRule() }
                    val reconciled = ExternalTimeSyncEngine.reconcile(
                        incomingRules = fetchResult.rules,
                        existingExternalRules = existingRules,
                        existingSyncPolicies = existingPoliciesProvider(),
                        sourceId = config.sourceId,
                        isCompleteSnapshot = fetchResult.isCompleteSnapshot,
                        nowEpochMs = now
                    )
                    ruleDao.upsertAll(reconciled.mergedRules.map { ExternalRuleEntity.fromRule(it) })
                    sourceDao.upsert(
                        ExternalSourceEntity.fromConfig(
                            config.copy(
                                connected = true,
                                status = ExternalConnectionStatus.SUPPORTED_CONNECTED,
                                lastEtag = fetchResult.etag ?: config.lastEtag,
                                lastPayloadHash = fetchResult.payloadHash,
                                lastSyncEpochMs = now,
                                lastSyncError = null,
                                importedRulesCount = reconciled.mergedRules.size
                            )
                        )
                    )
                    val summary = "${reconciled.addedCount} جدید • ${reconciled.updatedCount} تغییریافته • ${reconciled.conflictCount} تعارض • ${reconciled.removedCount} حذف‌شده"
                    _lastNotice.value = summary
                    onStatusMessage(summary)
                    appendLog(
                        sourceId = config.sourceId,
                        sourceType = config.sourceType,
                        status = "SYNC_OK",
                        message = "${fetchResult.sourceLabel}: $summary",
                        isError = false,
                        rulesCount = fetchResult.rules.size
                    )
                }
            }
        } catch (e: Exception) {
            val msg = "خطای همگام‌سازی: ${e.message ?: "نامشخص"}"
            _lastError.value = msg
            appendLog(config.sourceId, config.sourceType, "UNEXPECTED_ERROR", msg, isError = true, 0)
        } finally {
            _isBusy.value = false
        }
    }

    private suspend fun appendLog(
        sourceId: String,
        sourceType: ExternalSourceType,
        status: String,
        message: String,
        isError: Boolean,
        rulesCount: Int
    ) {
        logDao.insert(
            ExternalSyncLogEntity(
                sourceId = sourceId,
                sourceType = sourceType.name,
                status = status,
                message = message,
                isError = isError,
                rulesCount = rulesCount,
                timestampEpochMs = System.currentTimeMillis()
            )
        )
        logDao.pruneOld()
    }
}
