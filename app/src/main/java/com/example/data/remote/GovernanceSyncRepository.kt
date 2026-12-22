package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.CachedPolicyEntity
import com.example.data.local.CachedRuleProfileEntity
import com.example.data.local.CachedTimeLedgerEntity
import com.example.data.local.CachedTimeRequestEntity
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.HealthAlertStateEntity
import com.example.data.local.PolicySyncStatus
import com.example.data.model.AppPolicy
import com.example.data.model.DeviceHealthSnapshot
import com.example.data.model.LedgerEventType
import com.example.data.model.RuleProfile
import com.example.data.model.SharedTimeLedgerEvent
import com.example.data.model.TimeExtensionRequest
import com.example.data.model.TimeRequestStatus
import com.example.domain.HealthMonitorEngine
import com.example.domain.TimeGovernanceEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Dedicated Firestore + Room repository for the 7 production capabilities:
 * Extra Time Requests (atomic transaction), Immutable Shared-Time Ledger (cursor pagination),
 * Reusable Rule Profiles (versioned CRUD), and Device Health Center snapshots.
 * Always targets the named Firestore database ID from strings.xml.
 */
class GovernanceSyncRepository(
    private val context: Context,
    private val db: FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    }.getOrNull(),
    private val localDb: FocusSyncDatabase = FocusSyncDatabase.getInstance(context.applicationContext),
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()
) {

    private fun householdRef(householdId: String) =
        db?.collection("households")?.document(householdId)

    // -----------------------------------------------------------------------
    // 1. Extra Time Requests
    // -----------------------------------------------------------------------

    fun observeCachedRequests(): Flow<List<TimeExtensionRequest>> =
        localDb.timeRequestDao().observeAll().map { rows ->
            rows.map { it.toModel() }
        }

    fun observeRemoteRequests(householdId: String): Flow<List<TimeExtensionRequest>> {
        val hh = householdRef(householdId) ?: return flowOf(emptyList())
        return hh.collection("timeRequests")
            .orderBy("createdAtEpochMs", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(TimeExtensionRequest::class.java)?.copy(id = doc.id)
                }
                localDb.timeRequestDao().upsertAll(list.map { it.toEntity() })
                list
            }
            .catch { emit(emptyList()) }
    }

    suspend fun createTimeRequest(
        householdId: String,
        requesterDeviceId: String,
        requesterDeviceName: String,
        requestedMinutes: Long,
        reason: String,
        targetPackageId: String = "",
        targetAppLabel: String = ""
    ): Result<TimeExtensionRequest> {
        val uid = auth?.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val now = System.currentTimeMillis()
        val reqId = "tr_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val req = TimeGovernanceEngine.buildNewRequest(
            id = reqId,
            householdId = householdId,
            requesterUid = uid,
            requesterDeviceId = requesterDeviceId,
            requesterDeviceName = requesterDeviceName,
            requestedMinutes = requestedMinutes,
            reason = reason,
            targetPackageId = targetPackageId,
            targetAppLabel = targetAppLabel,
            nowEpochMs = now,
            idempotencyKey = "idem_${requesterDeviceId}_${now}_${reqId.takeLast(6)}"
        ).getOrElse { return Result.failure(it) }

        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return runCatching {
            val hh = firestore.collection("households").document(householdId)
            val data = hashMapOf<String, Any>(
                "householdId" to req.householdId,
                "requesterUid" to req.requesterUid,
                "requesterDeviceId" to req.requesterDeviceId,
                "requesterDeviceName" to req.requesterDeviceName,
                "requestedMinutes" to req.requestedMinutes,
                "reason" to req.reason,
                "status" to TimeRequestStatus.PENDING.name,
                "targetPackageId" to req.targetPackageId,
                "targetAppLabel" to req.targetAppLabel,
                "createdAtEpochMs" to req.createdAtEpochMs,
                "expiresAtEpochMs" to req.expiresAtEpochMs,
                "decidedAtEpochMs" to 0L,
                "decidedByUid" to "",
                "decidedByDeviceId" to "",
                "decisionNote" to "",
                "transactionId" to "",
                "idempotencyKey" to req.idempotencyKey,
                "createdAt" to FieldValue.serverTimestamp()
            )
            hh.collection("timeRequests").document(req.id).set(data).await()
            localDb.timeRequestDao().upsert(req.toEntity())
            req
        }
    }

    /**
     * Atomic Firestore transaction guaranteeing a time request can only be decided once,
     * only by a manager, before expiry, within 1..120m, and simultaneously appends a ledger entry.
     */
    suspend fun decideTimeRequestAtomic(
        householdId: String,
        requestId: String,
        approve: Boolean,
        actorRole: String,
        actorDeviceId: String,
        actorDeviceName: String,
        currentSharedBalanceMinutes: Long,
        decisionNote: String
    ): Result<TimeGovernanceEngine.DecisionOutcome.Applied> {
        val uid = auth?.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val now = System.currentTimeMillis()
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        return runCatching {
            val hh = firestore.collection("households").document(householdId)
            val reqRef = hh.collection("timeRequests").document(requestId)
            val ledgerRef = hh.collection("timeLedger").document("led_$txId")

            val outcome = firestore.runTransaction { tx ->
                val snap = tx.get(reqRef)
                val current = snap.toObject(TimeExtensionRequest::class.java)?.copy(id = snap.id)
                    ?: throw IllegalStateException("Request not found")

                val decision = TimeGovernanceEngine.decideRequest(
                    request = current,
                    approve = approve,
                    actorUid = uid,
                    actorRole = actorRole,
                    actorDeviceId = actorDeviceId,
                    actorDeviceName = actorDeviceName,
                    currentSharedBalanceMinutes = currentSharedBalanceMinutes,
                    processedTransactionKeys = emptySet(),
                    decisionNote = decisionNote,
                    nowEpochMs = now,
                    transactionId = txId
                )

                when (decision) {
                    is TimeGovernanceEngine.DecisionOutcome.Rejected ->
                        throw IllegalStateException(decision.messageEn)
                    is TimeGovernanceEngine.DecisionOutcome.Applied -> {
                        tx.update(
                            reqRef,
                            mapOf(
                                "status" to decision.updatedRequest.status,
                                "decidedAtEpochMs" to decision.updatedRequest.decidedAtEpochMs,
                                "decidedByUid" to decision.updatedRequest.decidedByUid,
                                "decidedByDeviceId" to decision.updatedRequest.decidedByDeviceId,
                                "decisionNote" to decision.updatedRequest.decisionNote,
                                "transactionId" to decision.updatedRequest.transactionId,
                                "decidedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(ledgerRef, decision.ledgerEvent.toFirestoreMap())
                        decision
                    }
                }
            }.await()

            localDb.timeRequestDao().upsert(outcome.updatedRequest.toEntity())
            localDb.timeLedgerDao().upsert(outcome.ledgerEvent.toEntity())
            outcome
        }
    }

    suspend fun cancelTimeRequest(
        householdId: String,
        request: TimeExtensionRequest,
        actorRole: String
    ): Result<TimeExtensionRequest> {
        val uid = auth?.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val now = System.currentTimeMillis()
        val updated = TimeGovernanceEngine.cancelRequest(request, uid, actorRole, now)
            .getOrElse { return Result.failure(it) }
        return runCatching {
            firestore.collection("households").document(householdId)
                .collection("timeRequests").document(request.id)
                .update(
                    mapOf(
                        "status" to TimeRequestStatus.CANCELLED.name,
                        "decidedAtEpochMs" to now,
                        "decidedByUid" to uid,
                        "decidedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            localDb.timeRequestDao().upsert(updated.toEntity())
            updated
        }
    }

    // -----------------------------------------------------------------------
    // 2. Immutable Shared-Time Ledger
    // -----------------------------------------------------------------------

    fun observeCachedLedger(limit: Int = 200): Flow<List<SharedTimeLedgerEvent>> =
        localDb.timeLedgerDao().observeRecent(limit).map { rows -> rows.map { it.toModel() } }

    suspend fun fetchLedgerPage(
        householdId: String,
        cursorEpochMs: Long? = null,
        pageSize: Long = 30L
    ): Result<List<SharedTimeLedgerEvent>> {
        val hh = householdRef(householdId) ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return runCatching {
            var query = hh.collection("timeLedger")
                .orderBy("eventEpochMs", Query.Direction.DESCENDING)
                .limit(pageSize.coerceIn(1L, 100L))
            if (cursorEpochMs != null) {
                query = query.whereLessThan("eventEpochMs", cursorEpochMs)
            }
            val snap = query.get().await()
            val list = snap.documents.mapNotNull { doc ->
                doc.toObject(SharedTimeLedgerEvent::class.java)?.copy(id = doc.id)
            }
            if (list.isNotEmpty()) {
                localDb.timeLedgerDao().upsertAll(list.map { it.toEntity() })
            }
            list
        }
    }

    suspend fun appendLedgerEvent(
        householdId: String,
        eventType: LedgerEventType,
        actorRole: String,
        actorDeviceId: String,
        actorDeviceName: String,
        previousBalanceMinutes: Long,
        deltaMinutes: Long,
        reason: String,
        targetDeviceId: String = "",
        relatedRequestId: String = "",
        relatedSessionId: String = "",
        correctionOfEventId: String = ""
    ): Result<SharedTimeLedgerEvent> {
        val uid = auth?.currentUser?.uid ?: "local"
        val now = System.currentTimeMillis()
        val txId = "evt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val safePrev = previousBalanceMinutes.coerceAtLeast(0L)
        val safeNew = (safePrev + deltaMinutes).coerceAtLeast(0L)
        val evt = SharedTimeLedgerEvent(
            id = txId,
            householdId = householdId,
            eventType = eventType.name,
            actorUid = uid,
            actorRole = actorRole,
            actorDeviceId = actorDeviceId,
            actorDeviceName = actorDeviceName.trim().take(80),
            targetDeviceId = targetDeviceId,
            previousBalanceMinutes = safePrev,
            deltaMinutes = safeNew - safePrev,
            newBalanceMinutes = safeNew,
            reason = reason.trim().take(240),
            relatedRequestId = relatedRequestId,
            relatedSessionId = relatedSessionId,
            transactionId = txId,
            eventEpochMs = now,
            correctionOfEventId = correctionOfEventId
        )
        localDb.timeLedgerDao().upsert(evt.toEntity())
        val hh = householdRef(householdId) ?: return Result.success(evt)
        if (auth?.currentUser == null) return Result.success(evt)
        return runCatching {
            hh.collection("timeLedger").document(evt.id).set(evt.toFirestoreMap()).await()
            evt
        }
    }

    // -----------------------------------------------------------------------
    // 3. Reusable Rule Profiles
    // -----------------------------------------------------------------------

    fun observeCachedProfiles(): Flow<List<RuleProfile>> =
        localDb.ruleProfileDao().observeAll().map { rows -> rows.map { it.toModel() } }

    suspend fun saveRuleProfile(profile: RuleProfile): Result<RuleProfile> {
        val now = System.currentTimeMillis()
        val uid = auth?.currentUser?.uid.orEmpty()
        val id = profile.id.ifBlank { "prof_${UUID.randomUUID().toString().replace("-", "").take(14)}" }
        val updated = profile.copy(
            id = id,
            ownerUid = profile.ownerUid.ifBlank { uid },
            updatedAtEpochMs = now,
            createdAtEpochMs = profile.createdAtEpochMs.takeIf { it > 0L } ?: now
        )
        localDb.ruleProfileDao().upsert(updated.toEntity())
        if (!updated.isSystemPreset && updated.householdId.isNotBlank() && auth?.currentUser != null) {
            householdRef(updated.householdId)?.collection("ruleProfiles")?.document(updated.id)
                ?.set(
                    hashMapOf(
                        "householdId" to updated.householdId,
                        "name" to updated.name.take(80),
                        "description" to updated.description.take(240),
                        "iconKey" to updated.iconKey.take(32),
                        "accentHex" to updated.accentHex.take(16),
                        "isSystemPreset" to false,
                        "ownerUid" to updated.ownerUid,
                        "version" to updated.version.coerceAtLeast(1L),
                        "enabled" to updated.enabled,
                        "policiesJson" to updated.policiesJson.ifBlank { "[]" },
                        "targetDeviceIds" to updated.targetDeviceIds.take(50),
                        "targetGroupId" to updated.targetGroupId.take(64),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
        }
        return Result.success(updated)
    }

    suspend fun deleteRuleProfile(profile: RuleProfile) {
        if (profile.isSystemPreset) return
        localDb.ruleProfileDao().deleteById(profile.id)
        if (profile.householdId.isNotBlank() && auth?.currentUser != null) {
            runCatching {
                householdRef(profile.householdId)?.collection("ruleProfiles")?.document(profile.id)?.delete()?.await()
            }
        }
    }

    suspend fun persistPoliciesLocally(policies: List<AppPolicy>, nowMs: Long) {
        val entities = policies.map { p ->
            CachedPolicyEntity(
                policyId = p.id,
                packageId = p.packageId,
                appLabel = p.appLabel,
                category = p.category,
                listType = p.listType,
                dailyLimitMinutes = p.dailyLimitMinutes,
                weeklyLimitMinutes = p.weeklyLimitMinutes,
                sharedQuota = p.sharedQuota,
                maxLaunchesPerDay = p.maxLaunchesPerDay,
                minCooldownMinutes = p.minCooldownMinutes,
                breakIntervalMinutes = p.breakIntervalMinutes,
                breakDurationMinutes = p.breakDurationMinutes,
                scheduleStartMin = p.scheduleStartMin,
                scheduleEndMin = p.scheduleEndMin,
                scheduleDaysMask = p.scheduleDaysMask,
                holidayExempt = p.holidayExempt,
                strictLocked = p.strictLocked,
                enabled = p.enabled,
                version = p.version,
                updatedAtEpochMs = nowMs,
                syncStatus = PolicySyncStatus.PENDING_UPSERT,
                localModifiedAtMs = nowMs,
                targetDeviceIdsCsv = p.targetDeviceIds.joinToString(","),
                targetGroupId = p.targetGroupId,
                updatedByDeviceId = p.updatedByDeviceId,
                mutationId = p.mutationId,
                isDeleted = p.isDeleted,
                clientUpdatedAtEpochMs = p.clientUpdatedAtEpochMs
            )
        }
        localDb.policyDao().upsertAll(entities)
    }

    // -----------------------------------------------------------------------
    // 4. Device Health Center
    // -----------------------------------------------------------------------

    fun observeRemoteHealth(householdId: String): Flow<List<DeviceHealthSnapshot>> {
        val hh = householdRef(householdId) ?: return flowOf(emptyList())
        return hh.collection("deviceHealth")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(DeviceHealthSnapshot::class.java)?.copy(deviceId = doc.id)
                }
            }
            .catch { emit(emptyList()) }
    }

    suspend fun publishLocalHealth(snapshot: DeviceHealthSnapshot) {
        if (snapshot.householdId.isBlank() || snapshot.deviceId.isBlank()) return
        if (auth?.currentUser == null) return
        val hh = householdRef(snapshot.householdId) ?: return
        runCatching {
            hh.collection("deviceHealth").document(snapshot.deviceId)
                .set(
                    hashMapOf(
                        "householdId" to snapshot.householdId,
                        "appVersion" to snapshot.appVersion.take(24),
                        "batteryPct" to snapshot.batteryPct.coerceIn(-1, 100),
                        "isCharging" to snapshot.isCharging,
                        "pendingQueueCount" to snapshot.pendingQueueCount.coerceAtLeast(0),
                        "lastSyncEpochMs" to snapshot.lastSyncEpochMs.coerceAtLeast(0L),
                        "lastSyncError" to snapshot.lastSyncError.take(240),
                        "usageAccess" to snapshot.usageAccess,
                        "accessibility" to snapshot.accessibility,
                        "notifications" to snapshot.notifications,
                        "overlay" to snapshot.overlay,
                        "exactAlarms" to snapshot.exactAlarms,
                        "batteryUnrestricted" to snapshot.batteryUnrestricted,
                        "dndAccess" to snapshot.dndAccess,
                        "servicesRunning" to snapshot.servicesRunning,
                        "freshnessState" to snapshot.freshnessState,
                        "severity" to snapshot.severity,
                        "errorCode" to snapshot.errorCode.take(64),
                        "recommendedAction" to snapshot.recommendedAction.take(64),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
        }
    }

    suspend fun shouldEmitDeduplicatedAlert(deviceId: String, alertKey: String, severity: String, nowMs: Long): Boolean {
        val prev = localDb.healthAlertStateDao().getByDevice(deviceId)
        val shouldEmit = HealthMonitorEngine.shouldEmitAlert(
            newAlertKey = alertKey,
            lastAlertKey = prev?.lastAlertKey,
            lastAlertEpochMs = prev?.lastAlertEpochMs ?: 0L,
            nowEpochMs = nowMs
        )
        if (shouldEmit) {
            localDb.healthAlertStateDao().upsert(
                HealthAlertStateEntity(deviceId = deviceId, lastAlertKey = alertKey, lastAlertEpochMs = nowMs, lastSeverity = severity)
            )
        }
        return shouldEmit
    }
}

private fun SharedTimeLedgerEvent.toFirestoreMap(): Map<String, Any> = hashMapOf(
    "householdId" to householdId,
    "eventType" to eventType,
    "actorUid" to actorUid,
    "actorRole" to actorRole,
    "actorDeviceId" to actorDeviceId,
    "actorDeviceName" to actorDeviceName,
    "targetDeviceId" to targetDeviceId,
    "previousBalanceMinutes" to previousBalanceMinutes,
    "deltaMinutes" to deltaMinutes,
    "newBalanceMinutes" to newBalanceMinutes,
    "reason" to reason,
    "relatedRequestId" to relatedRequestId,
    "relatedSessionId" to relatedSessionId,
    "transactionId" to transactionId,
    "eventEpochMs" to eventEpochMs,
    "correctionOfEventId" to correctionOfEventId,
    "serverTimestamp" to FieldValue.serverTimestamp()
)

private fun TimeExtensionRequest.toEntity() = CachedTimeRequestEntity(
    requestId = id,
    householdId = householdId,
    requesterUid = requesterUid,
    requesterDeviceId = requesterDeviceId,
    requesterDeviceName = requesterDeviceName,
    requestedMinutes = requestedMinutes,
    reason = reason,
    status = status,
    targetPackageId = targetPackageId,
    targetAppLabel = targetAppLabel,
    createdAtEpochMs = createdAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
    decidedAtEpochMs = decidedAtEpochMs,
    decidedByUid = decidedByUid,
    decidedByDeviceId = decidedByDeviceId,
    decisionNote = decisionNote,
    transactionId = transactionId,
    idempotencyKey = idempotencyKey
)

private fun CachedTimeRequestEntity.toModel() = TimeExtensionRequest(
    id = requestId,
    householdId = householdId,
    requesterUid = requesterUid,
    requesterDeviceId = requesterDeviceId,
    requesterDeviceName = requesterDeviceName,
    requestedMinutes = requestedMinutes,
    reason = reason,
    status = status,
    targetPackageId = targetPackageId,
    targetAppLabel = targetAppLabel,
    createdAtEpochMs = createdAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
    decidedAtEpochMs = decidedAtEpochMs,
    decidedByUid = decidedByUid,
    decidedByDeviceId = decidedByDeviceId,
    decisionNote = decisionNote,
    transactionId = transactionId,
    idempotencyKey = idempotencyKey
)

private fun SharedTimeLedgerEvent.toEntity() = CachedTimeLedgerEntity(
    eventId = id,
    householdId = householdId,
    eventType = eventType,
    actorUid = actorUid,
    actorRole = actorRole,
    actorDeviceId = actorDeviceId,
    actorDeviceName = actorDeviceName,
    targetDeviceId = targetDeviceId,
    previousBalanceMinutes = previousBalanceMinutes,
    deltaMinutes = deltaMinutes,
    newBalanceMinutes = newBalanceMinutes,
    reason = reason,
    relatedRequestId = relatedRequestId,
    relatedSessionId = relatedSessionId,
    transactionId = transactionId,
    eventEpochMs = eventEpochMs,
    correctionOfEventId = correctionOfEventId
)

private fun CachedTimeLedgerEntity.toModel() = SharedTimeLedgerEvent(
    id = eventId,
    householdId = householdId,
    eventType = eventType,
    actorUid = actorUid,
    actorRole = actorRole,
    actorDeviceId = actorDeviceId,
    actorDeviceName = actorDeviceName,
    targetDeviceId = targetDeviceId,
    previousBalanceMinutes = previousBalanceMinutes,
    deltaMinutes = deltaMinutes,
    newBalanceMinutes = newBalanceMinutes,
    reason = reason,
    relatedRequestId = relatedRequestId,
    relatedSessionId = relatedSessionId,
    transactionId = transactionId,
    eventEpochMs = eventEpochMs,
    correctionOfEventId = correctionOfEventId
)

private fun RuleProfile.toEntity() = CachedRuleProfileEntity(
    profileId = id,
    householdId = householdId,
    name = name,
    description = description,
    iconKey = iconKey,
    accentHex = accentHex,
    isSystemPreset = isSystemPreset,
    ownerUid = ownerUid,
    version = version,
    enabled = enabled,
    policiesJson = policiesJson,
    targetDeviceIdsCsv = targetDeviceIds.joinToString(","),
    targetGroupId = targetGroupId,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

private fun CachedRuleProfileEntity.toModel() = RuleProfile(
    id = profileId,
    householdId = householdId,
    name = name,
    description = description,
    iconKey = iconKey,
    accentHex = accentHex,
    isSystemPreset = isSystemPreset,
    ownerUid = ownerUid,
    version = version,
    enabled = enabled,
    policiesJson = policiesJson,
    targetDeviceIds = targetDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    targetGroupId = targetGroupId,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)
