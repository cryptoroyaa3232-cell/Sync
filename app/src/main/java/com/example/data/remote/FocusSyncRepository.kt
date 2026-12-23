package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.R
import com.example.data.local.CachedFocusSessionEntity
import com.example.data.local.CachedPolicyEntity
import com.example.data.local.CachedQuotaEntity
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalTamperEntity
import com.example.data.local.LocalUsageSnapshotEntity
import com.example.data.local.PendingOverrideEntity
import com.example.data.local.PendingUsageEventEntity
import com.example.data.local.PolicySyncStatus
import com.example.data.local.SyncMetadataEntity
import com.example.data.model.AppCategory
import com.example.data.model.AppLanguage
import com.example.data.model.AppPolicy
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceGroup
import com.example.data.model.DevicePlatform
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.GoalRecord
import com.example.data.model.GoalType
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.OfflinePolicy
import com.example.data.model.OverrideLog
import com.example.data.model.PolicyListType
import com.example.data.model.RecommendationSource
import com.example.data.model.RecommendationStatus
import com.example.data.model.RemoteCommand
import com.example.data.model.SharedQuota
import com.example.data.model.SmartRecommendation
import com.example.data.model.SyncFlushResult
import com.example.data.model.TamperEvent
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.example.data.model.ThemeMode
import com.example.data.model.UsageEvent
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class FocusSyncRepository(
    private val db: FirebaseFirestore?,
    private val localDb: FocusSyncDatabase,
    private val auth: FirebaseAuth? = null
) {
    constructor(context: Context) : this(
        db = runCatching {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        }.getOrNull(),
        localDb = FocusSyncDatabase.getInstance(context.applicationContext),
        auth = runCatching { Firebase.auth }.getOrNull()
    )

    private val secureRandom = SecureRandom()

    private fun generatePairingCode(): String =
        (100000 + secureRandom.nextInt(900000)).toString()

    private fun requireDb(): FirebaseFirestore =
        db ?: throw IllegalStateException("Firebase is not configured (missing google-services.json).")

    private fun requireUserId(): String =
        auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun userDoc(uid: String) = requireDb().collection("users").document(uid)

    fun observePendingQueueCount(): Flow<Int> = combine(
        localDb.pendingEventDao().observePendingCount(),
        localDb.policyDao().observePendingCount(),
        localDb.focusSessionDao().observePendingCount(),
        localDb.overrideDao().observeUnsyncedCount(),
        localDb.tamperDao().observeUnsyncedCount()
    ) { events, policies, sessions, overrides, tampers ->
        events + policies + sessions + overrides + tampers
    }

    fun observeCachedPolicies(): Flow<List<CachedPolicyEntity>> = localDb.policyDao().observeAll()

    fun observeCachedQuotas(dateKey: String = todayDateKey()): Flow<List<CachedQuotaEntity>> =
        localDb.quotaDao().observeForDate(dateKey)

    fun observeCachedFocusSessions(): Flow<List<FocusSession>> =
        localDb.focusSessionDao().observeAll().map { list -> list.map { it.toFocusSession() } }

    fun observePendingOverrides(): Flow<List<OverrideLog>> =
        localDb.overrideDao().observeAll().map { list -> list.map { it.toOverrideLog() } }

    fun observeLocalUsageSnapshots(): Flow<List<LocalUsageSnapshotEntity>> =
        localDb.usageSnapshotDao().observeRecent()

    fun observeSyncMetadata(): Flow<SyncMetadataEntity?> =
        localDb.syncMetadataDao().observeGlobal()

    suspend fun saveLocalUsageSnapshot(summary: LocalAppUsageSummary, dateKey: String = todayDateKey()) {
        val json = JSONObject()
        summary.perAppMinutes.forEach { (pkg, mins) -> json.put(pkg, mins) }
        localDb.usageSnapshotDao().upsert(
            LocalUsageSnapshotEntity(
                dateKey = dateKey,
                totalMinutes = summary.totalMinutesToday,
                perAppMinutesJson = json.toString(),
                hourlyMinutesCsv = summary.hourlyMinutes.joinToString(","),
                breakAdherencePct = 100,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun getWeeklyConsumedMinutes(packageId: String, fromDateKey: String): Long {
        return localDb.quotaDao().getForPackageSince(packageId, fromDateKey)
            .sumOf { maxOf(it.consumedMinutes, it.localConsumedMinutes) }
    }

    private fun <T> observeSubcollection(
        uid: String,
        collectionName: String,
        mapper: (List<DocumentSnapshot>) -> List<T>
    ): Flow<List<T>> = flow {
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map { snapshot -> mapper(snapshot.documents) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDevices(uid: String): Flow<List<DeviceRecord>> =
        observeSubcollection(uid, "devices") { docs ->
            docs.mapNotNull { it.toObject(DeviceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.role == DeviceRole.PRIMARY.name }
        }

    fun observeDeviceGroups(uid: String): Flow<List<DeviceGroup>> =
        observeSubcollection(uid, "deviceGroups") { docs ->
            docs.mapNotNull { it.toObject(DeviceGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observePolicies(uid: String): Flow<List<AppPolicy>> =
        observeSubcollection(uid, "policies") { docs ->
            docs.mapNotNull { it.toObject(AppPolicy::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedBy { it.appLabel.lowercase(Locale.ROOT) }
        }

    fun observeSharedQuotas(uid: String): Flow<List<SharedQuota>> = flow {
        val path = "users/$uid/sharedQuotas"
        val minDate = dateKeyDaysAgo(6)
        emitAll(
            userDoc(uid).collection("sharedQuotas")
                .whereGreaterThanOrEqualTo("dateKey", minDate)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull {
                        it.toObject(SharedQuota::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUsageEvents(uid: String): Flow<List<UsageEvent>> =
        observeSubcollection(uid, "usageEvents") { docs ->
            docs.mapNotNull { it.toObject(UsageEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeCommands(uid: String): Flow<List<RemoteCommand>> =
        observeSubcollection(uid, "commands") { docs ->
            docs.mapNotNull { it.toObject(RemoteCommand::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    fun observeFocusSessions(uid: String): Flow<List<FocusSession>> =
        observeSubcollection(uid, "focusSessions") { docs ->
            docs.mapNotNull { it.toObject(FocusSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.startedAtEpochMs }
        }

    fun observeGoals(uid: String): Flow<List<GoalRecord>> =
        observeSubcollection(uid, "goals") { docs ->
            docs.mapNotNull { it.toObject(GoalRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeTamperEvents(uid: String): Flow<List<TamperEvent>> =
        observeSubcollection(uid, "tamperEvents") { docs ->
            docs.mapNotNull { it.toObject(TamperEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    fun observeOverrideLogs(uid: String): Flow<List<OverrideLog>> =
        observeSubcollection(uid, "overrideLogs") { docs ->
            docs.mapNotNull { it.toObject(OverrideLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    fun observeRecommendations(uid: String): Flow<List<SmartRecommendation>> =
        observeSubcollection(uid, "recommendations") { docs ->
            docs.mapNotNull { it.toObject(SmartRecommendation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    suspend fun ensureUserAndDeviceRegistered(
        deviceId: String,
        displayName: String,
        email: String?,
        language: AppLanguage,
        themeMode: ThemeMode,
        offlinePolicy: OfflinePolicy
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val profileRef = userDoc(uid)
            path = profileRef.path
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.ifBlank { "FocusSync User" }.take(100),
                    "email" to (email ?: "").take(200),
                    "offlinePolicy" to offlinePolicy.name,
                    "language" to language.name,
                    "themeMode" to themeMode.name,
                    "reduceMotion" to false,
                    "blurEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                profileRef.set(payload).await()
            } else {
                profileRef.update(
                    mapOf(
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val devRef = profileRef.collection("devices").document(deviceId)
            path = devRef.path
            val devSnap = devRef.get().await()
            val modelName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }.take(80)
            if (!devSnap.exists()) {
                val code = generatePairingCode()
                devRef.set(
                    mapOf(
                        "deviceName" to modelName,
                        "model" to modelName,
                        "platform" to DevicePlatform.ANDROID.name,
                        "appVersion" to "2.0.0",
                        "role" to DeviceRole.PRIMARY.name,
                        "status" to DeviceStatus.ONLINE.name,
                        "todayUsageMinutes" to 0L,
                        "policyVersion" to 1L,
                        "pairingCode" to code,
                        "locked" to false,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                devRef.update(
                    mapOf(
                        "status" to DeviceStatus.ONLINE.name,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            seedDefaultGoalsIfEmpty(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun seedDefaultGoalsIfEmpty(uid: String) {
        val goalsCol = userDoc(uid).collection("goals")
        if (goalsCol.limit(1).get().await().isEmpty) {
            val defaults = listOf(
                Triple("goal_daily_under_5h", GoalType.MAX_DAILY_MINUTES, 300L),
                Triple("goal_social_under_30m", GoalType.SOCIAL_UNDER_MINUTES, 30L),
                Triple("goal_7day_streak", GoalType.LIMIT_STREAK_DAYS, 7L),
                Triple("goal_2_focus_sessions", GoalType.DAILY_FOCUS_SESSIONS, 2L)
            )
            for ((key, type, target) in defaults) {
                goalsCol.document(key).set(
                    mapOf(
                        "titleKey" to key,
                        "goalType" to type.name,
                        "targetValue" to target,
                        "currentValue" to 0L,
                        "streakDays" to 0L,
                        "unlocked" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        val groupsCol = userDoc(uid).collection("deviceGroups")
        if (groupsCol.limit(1).get().await().isEmpty) {
            val defaultGroups = listOf(
                Triple("grp_personal", "Personal", "smartphone"),
                Triple("grp_work", "Work", "work"),
                Triple("grp_family", "Family", "groups")
            )
            for ((id, name, icon) in defaultGroups) {
                groupsCol.document(id).set(
                    mapOf(
                        "name" to name,
                        "iconKey" to icon,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    /**
     * Conflict-free hybrid policy merge (HLC + tombstones).
     * Never blindly wipes locally active LAN-synced policies when a cloud snapshot lags or is empty.
     */
    suspend fun cachePoliciesLocally(policies: List<AppPolicy>) {
        val now = System.currentTimeMillis()
        val existingById = localDb.policyDao().getAllIncludingDeleted().associateBy { it.policyId }
        val toUpsert = policies.mapNotNull { remote ->
            val docId = remote.id.ifBlank { sanitizeDocId(remote.packageId) }
            val local = existingById[docId]
            // Never overwrite unsynced local edits/deletes before reconnect reconciliation
            if (local != null && local.syncStatus != PolicySyncStatus.SYNCED) {
                return@mapNotNull null
            }
            if (local != null) {
                val localModel = local.toAppPolicy()
                val remoteMs = remote.clientUpdatedAtEpochMs.takeIf { it > 0L }
                    ?: remote.updatedAt?.toDate()?.time
                    ?: 0L
                val winner = CrossDeviceEngine.resolvePolicyConflict(
                    local = localModel,
                    incoming = remote.copy(id = docId, clientUpdatedAtEpochMs = maxOf(remoteMs, remote.clientUpdatedAtEpochMs))
                )
                // Keep local if local (e.g., newer LAN push) wins the HLC comparison
                if (winner === localModel) return@mapNotNull null
            }
            val remoteTs = remote.clientUpdatedAtEpochMs.takeIf { it > 0L }
                ?: remote.updatedAt?.toDate()?.time
                ?: now
            CachedPolicyEntity(
                policyId = docId,
                packageId = remote.packageId,
                appLabel = remote.appLabel,
                category = remote.category,
                listType = remote.listType,
                dailyLimitMinutes = remote.dailyLimitMinutes,
                weeklyLimitMinutes = remote.weeklyLimitMinutes,
                sharedQuota = remote.sharedQuota,
                maxLaunchesPerDay = remote.maxLaunchesPerDay,
                minCooldownMinutes = remote.minCooldownMinutes,
                breakIntervalMinutes = remote.breakIntervalMinutes,
                breakDurationMinutes = remote.breakDurationMinutes,
                scheduleStartMin = remote.scheduleStartMin,
                scheduleEndMin = remote.scheduleEndMin,
                scheduleDaysMask = remote.scheduleDaysMask,
                holidayExempt = remote.holidayExempt,
                strictLocked = remote.strictLocked,
                enabled = remote.enabled,
                version = remote.version,
                updatedAtEpochMs = now,
                syncStatus = PolicySyncStatus.SYNCED,
                localModifiedAtMs = local?.localModifiedAtMs ?: 0L,
                targetDeviceIdsCsv = remote.targetDeviceIds.joinToString(","),
                targetGroupId = remote.targetGroupId,
                updatedByDeviceId = remote.updatedByDeviceId,
                mutationId = remote.mutationId,
                isDeleted = remote.isDeleted,
                clientUpdatedAtEpochMs = remoteTs
            )
        }
        if (toUpsert.isNotEmpty()) {
            localDb.policyDao().upsertAll(toUpsert)
        }
        val maxVer = policies.maxOfOrNull { it.version } ?: 0L
        if (maxVer > 0L) {
            val prev = localDb.syncMetadataDao().getGlobal()
            localDb.syncMetadataDao().upsert(
                SyncMetadataEntity(
                    lastSuccessfulSyncEpochMs = prev?.lastSuccessfulSyncEpochMs ?: now,
                    lastSyncError = prev?.lastSyncError,
                    lastPolicyVersion = maxOf(prev?.lastPolicyVersion ?: 0L, maxVer)
                )
            )
        }
    }

    /**
     * Merges a single policy received over LAN P2P push, bidirectional LAN sync, or remote command.
     * Returns true if the incoming policy won HLC conflict resolution and was applied locally.
     */
    suspend fun upsertPolicyFromSync(incoming: AppPolicy, sourceLabel: String = "SYNC"): Boolean {
        val cleanPkg = incoming.packageId.trim()
        if (cleanPkg.isBlank()) return false
        val docId = incoming.id.ifBlank { sanitizeDocId(cleanPkg) }
        val normalized = incoming.copy(
            id = docId,
            packageId = cleanPkg,
            appLabel = incoming.appLabel.ifBlank { cleanPkg },
            clientUpdatedAtEpochMs = incoming.clientUpdatedAtEpochMs.takeIf { it > 0L }
                ?: incoming.updatedAt?.toDate()?.time
                ?: System.currentTimeMillis()
        )
        val local = localDb.policyDao().getById(docId)
        if (local != null) {
            if (normalized.mutationId.isNotBlank() && normalized.mutationId == local.mutationId) {
                return false
            }
            val winner = CrossDeviceEngine.resolvePolicyConflict(local.toAppPolicy(), normalized)
            if (winner.mutationId == local.mutationId &&
                winner.version == local.version &&
                winner.clientUpdatedAtEpochMs == local.clientUpdatedAtEpochMs &&
                winner.isDeleted == local.isDeleted &&
                local.updatedByDeviceId == winner.updatedByDeviceId
            ) {
                return false
            }
        }
        val now = System.currentTimeMillis()
        localDb.policyDao().upsert(
            CachedPolicyEntity(
                policyId = docId,
                packageId = normalized.packageId,
                appLabel = normalized.appLabel,
                category = AppCategory.fromRaw(normalized.category).name,
                listType = PolicyListType.fromRaw(normalized.listType).name,
                dailyLimitMinutes = normalized.dailyLimitMinutes.coerceIn(0L, 1440L),
                weeklyLimitMinutes = normalized.weeklyLimitMinutes.coerceIn(0L, 10080L),
                sharedQuota = normalized.sharedQuota,
                maxLaunchesPerDay = normalized.maxLaunchesPerDay.coerceIn(0L, 500L),
                minCooldownMinutes = normalized.minCooldownMinutes.coerceIn(0L, 180L),
                breakIntervalMinutes = normalized.breakIntervalMinutes.coerceIn(0L, 240L),
                breakDurationMinutes = normalized.breakDurationMinutes.coerceIn(0L, 60L),
                scheduleStartMin = normalized.scheduleStartMin.coerceIn(0L, 1439L),
                scheduleEndMin = normalized.scheduleEndMin.coerceIn(0L, 1439L),
                scheduleDaysMask = normalized.scheduleDaysMask.coerceIn(0L, 127L),
                holidayExempt = normalized.holidayExempt,
                strictLocked = normalized.strictLocked,
                enabled = normalized.enabled && !normalized.isDeleted,
                version = normalized.version.coerceAtLeast(1L),
                updatedAtEpochMs = now,
                syncStatus = PolicySyncStatus.SYNCED,
                localModifiedAtMs = local?.localModifiedAtMs ?: 0L,
                targetDeviceIdsCsv = normalized.targetDeviceIds.take(50).joinToString(","),
                targetGroupId = normalized.targetGroupId.take(64),
                updatedByDeviceId = normalized.updatedByDeviceId.ifBlank { sourceLabel },
                mutationId = normalized.mutationId.ifBlank { "mut_${UUID.randomUUID().toString().take(10)}" },
                isDeleted = normalized.isDeleted,
                clientUpdatedAtEpochMs = normalized.clientUpdatedAtEpochMs
            )
        )
        return true
    }

    /**
     * Soft-deletes a policy with a tombstone so deletion propagates cleanly to offline & LAN peers.
     */
    suspend fun markPolicyDeletedTombstone(
        policyId: String,
        deviceId: String,
        packageId: String = ""
    ): AppPolicy? {
        val now = System.currentTimeMillis()
        val existing = localDb.policyDao().getById(policyId) ?: return null
        val nextVer = (existing.version + 1L).coerceAtMost(1_000_000L)
        val mutId = "del_${deviceId.take(8)}_${now}_${UUID.randomUUID().toString().take(6)}"
        val tombstone = existing.copy(
            enabled = false,
            isDeleted = true,
            version = nextVer,
            syncStatus = PolicySyncStatus.PENDING_DELETE,
            localModifiedAtMs = now,
            updatedAtEpochMs = now,
            updatedByDeviceId = deviceId,
            mutationId = mutId,
            clientUpdatedAtEpochMs = now
        )
        localDb.policyDao().upsert(tombstone)
        return tombstone.toAppPolicy().copy(packageId = existing.packageId.ifBlank { packageId })
    }

    suspend fun cacheQuotasLocally(quotas: List<SharedQuota>) {
        val now = System.currentTimeMillis()
        val pendingKeys = localDb.pendingEventDao().getPendingAll()
            .map { quotaDocId(it.dateKey, it.packageId) }
            .toSet()
        val toUpsert = quotas.map { q ->
            val key = quotaDocId(q.dateKey, q.packageId)
            val hasPendingForKey = key in pendingKeys
            val existing = localDb.quotaDao().getByKey(key)
            val mergedConsumed = if (hasPendingForKey && existing != null) {
                maxOf(existing.consumedMinutes, q.consumedMinutes)
            } else {
                q.consumedMinutes
            }
            val mergedLaunches = if (hasPendingForKey && existing != null) {
                maxOf(existing.consumedLaunches, q.consumedLaunches)
            } else {
                q.consumedLaunches
            }
            CachedQuotaEntity(
                quotaKey = key,
                dateKey = q.dateKey,
                packageId = q.packageId,
                consumedMinutes = mergedConsumed,
                reservedMinutes = existing?.reservedMinutes ?: 0L,
                consumedLaunches = mergedLaunches,
                updatedAtEpochMs = now,
                reservedExpiryEpochMs = existing?.reservedExpiryEpochMs ?: 0L,
                localConsumedMinutes = if (hasPendingForKey) (existing?.localConsumedMinutes ?: 0L) else 0L,
                deviceId = existing?.deviceId.orEmpty()
            )
        }
        if (toUpsert.isNotEmpty()) {
            localDb.quotaDao().upsertAll(toUpsert)
        }
    }

    suspend fun cacheFocusSessionsLocally(sessions: List<FocusSession>) {
        val now = System.currentTimeMillis()
        val toUpsert = sessions.mapNotNull { s ->
            val sid = s.id
            if (sid.isBlank()) return@mapNotNull null
            val existing = localDb.focusSessionDao().getById(sid)
            if (existing != null && existing.pendingSync) return@mapNotNull null
            val existingTerminal = existing?.status == FocusSessionStatus.COMPLETED.name ||
                existing?.status == FocusSessionStatus.CANCELLED.name
            val resolvedStatus = if (existingTerminal &&
                (s.status == FocusSessionStatus.ACTIVE.name || s.status == FocusSessionStatus.PAUSED.name)
            ) {
                existing.status
            } else {
                s.status
            }
            CachedFocusSessionEntity(
                sessionId = sid,
                title = s.title,
                durationMinutes = s.durationMinutes,
                remainingSeconds = s.remainingSeconds,
                status = resolvedStatus,
                blockedPackagesCsv = s.blockedPackages.joinToString(","),
                allowedEssentialsCsv = s.allowedEssentials.joinToString(","),
                strictMode = s.strictMode,
                crossDevice = s.crossDevice,
                participatingDeviceIdsCsv = s.participatingDeviceIds.joinToString(","),
                startedAtEpochMs = s.startedAtEpochMs,
                endsAtEpochMs = s.endsAtEpochMs,
                pendingSync = false,
                updatedAtEpochMs = now
            )
        }
        if (toUpsert.isNotEmpty()) {
            localDb.focusSessionDao().upsertAll(toUpsert)
        }
        val activeIds = sessions.mapNotNull { it.id.takeIf(String::isNotBlank) }.distinct()
        if (activeIds.isEmpty()) {
            localDb.focusSessionDao().deleteAllSynced()
        } else {
            localDb.focusSessionDao().deleteSyncedNotIn(activeIds)
        }
    }

    suspend fun reserveQuotaForOffline(
        deviceId: String,
        packageId: String,
        requestedMinutes: Long,
        leaseDurationMinutes: Long = 120L,
        dateKey: String = todayDateKey()
    ) {
        val now = System.currentTimeMillis()
        val key = quotaDocId(dateKey, packageId)
        val existing = localDb.quotaDao().getByKey(key)
        val safeReserved = requestedMinutes.coerceAtLeast(0L)
        val expiry = now + leaseDurationMinutes.coerceAtLeast(15L) * 60_000L
        // Reset localConsumedMinutes to 0 because safeReserved is computed from total consumedMinutes
        // (which already includes any locally recorded consumption), preventing double subtraction.
        localDb.quotaDao().upsert(
            CachedQuotaEntity(
                quotaKey = key,
                dateKey = dateKey,
                packageId = packageId,
                consumedMinutes = existing?.consumedMinutes ?: 0L,
                reservedMinutes = safeReserved,
                consumedLaunches = existing?.consumedLaunches ?: 0L,
                updatedAtEpochMs = now,
                reservedExpiryEpochMs = expiry,
                localConsumedMinutes = 0L,
                deviceId = deviceId
            )
        )
    }

    suspend fun recordLocalUsageEventOffline(
        deviceId: String,
        packageId: String,
        durationSeconds: Long,
        monotonicElapsedMs: Long,
        launchCount: Long,
        hourOfDay: Int,
        dateKey: String = todayDateKey(),
        idempotencyKey: String = "evt_${deviceId}_${sanitizeDocId(packageId)}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    ): Boolean {
        val safeSeconds = durationSeconds.coerceIn(0L, 86400L)
        val safeLaunches = launchCount.coerceIn(0L, 500L)
        val deltaMinutes = (safeSeconds / 60L).coerceAtLeast(if (safeSeconds >= 30L) 1L else 0L)
        val now = System.currentTimeMillis()
        val insertedRowId = localDb.pendingEventDao().enqueue(
            PendingUsageEventEntity(
                idempotencyKey = idempotencyKey,
                sessionId = "sess_${deviceId}_$dateKey",
                deviceId = deviceId,
                packageId = packageId,
                dateKey = dateKey,
                durationSeconds = safeSeconds,
                monotonicElapsedMs = monotonicElapsedMs.coerceAtLeast(0L),
                launchCount = safeLaunches,
                hourOfDay = hourOfDay.toLong().coerceIn(0L, 23L),
                createdAtEpochMs = now
            )
        )
        // Guard against duplicate idempotencyKey double-counting local quota
        if (insertedRowId == -1L) return false

        val key = quotaDocId(dateKey, packageId)
        val existing = localDb.quotaDao().getByKey(key)
        localDb.quotaDao().upsert(
            CachedQuotaEntity(
                quotaKey = key,
                dateKey = dateKey,
                packageId = packageId,
                consumedMinutes = (existing?.consumedMinutes ?: 0L) + deltaMinutes,
                reservedMinutes = existing?.reservedMinutes ?: 0L,
                consumedLaunches = (existing?.consumedLaunches ?: 0L) + safeLaunches,
                updatedAtEpochMs = now,
                reservedExpiryEpochMs = existing?.reservedExpiryEpochMs ?: 0L,
                localConsumedMinutes = (existing?.localConsumedMinutes ?: 0L) + deltaMinutes,
                deviceId = deviceId
            )
        )
        return true
    }

    suspend fun upsertPolicy(policy: AppPolicy, isOnline: Boolean = true): Result<Unit> {
        val docId = policy.id.ifBlank { sanitizeDocId(policy.packageId) }
        val cleanPackage = policy.packageId.trim().take(150)
        if (cleanPackage.isBlank()) {
            return Result.failure(IllegalArgumentException("Package ID required"))
        }
        val safeLabel = policy.appLabel.trim().ifBlank { cleanPackage }.take(100)
        val safeDaily = policy.dailyLimitMinutes.coerceIn(0L, 1440L)
        val safeWeekly = policy.weeklyLimitMinutes.coerceIn(0L, 10080L)
        val now = System.currentTimeMillis()
        val existingLocal = localDb.policyDao().getById(docId)
        val nextLocalVersion = maxOf(policy.version, existingLocal?.version ?: 0L) + 1L

        val mutId = policy.mutationId.ifBlank { "mut_${now}_${UUID.randomUUID().toString().take(6)}" }
        val localEntity = CachedPolicyEntity(
            policyId = docId,
            packageId = cleanPackage,
            appLabel = safeLabel,
            category = AppCategory.fromRaw(policy.category).name,
            listType = PolicyListType.fromRaw(policy.listType).name,
            dailyLimitMinutes = safeDaily,
            weeklyLimitMinutes = safeWeekly,
            sharedQuota = policy.sharedQuota,
            maxLaunchesPerDay = policy.maxLaunchesPerDay.coerceIn(0L, 500L),
            minCooldownMinutes = policy.minCooldownMinutes.coerceIn(0L, 180L),
            breakIntervalMinutes = policy.breakIntervalMinutes.coerceIn(0L, 240L),
            breakDurationMinutes = policy.breakDurationMinutes.coerceIn(0L, 60L),
            scheduleStartMin = policy.scheduleStartMin.coerceIn(0L, 1439L),
            scheduleEndMin = policy.scheduleEndMin.coerceIn(0L, 1439L),
            scheduleDaysMask = policy.scheduleDaysMask.coerceIn(0L, 127L),
            holidayExempt = policy.holidayExempt,
            strictLocked = policy.strictLocked,
            enabled = policy.enabled && !policy.isDeleted,
            version = nextLocalVersion,
            updatedAtEpochMs = now,
            syncStatus = PolicySyncStatus.PENDING_UPSERT,
            localModifiedAtMs = now,
            targetDeviceIdsCsv = policy.targetDeviceIds.take(50).joinToString(","),
            targetGroupId = policy.targetGroupId.take(64),
            updatedByDeviceId = policy.updatedByDeviceId,
            mutationId = mutId,
            isDeleted = policy.isDeleted,
            clientUpdatedAtEpochMs = policy.clientUpdatedAtEpochMs.takeIf { it > 0L } ?: now
        )
        localDb.policyDao().upsert(localEntity)

        if (!isOnline) {
            return Result.success(Unit)
        }
        return pushPolicyEntityToRemote(localEntity)
    }

    private suspend fun pushPolicyEntityToRemote(entity: CachedPolicyEntity): Result<Unit> {
        var path = "users/policies/${entity.policyId}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("policies").document(entity.policyId)
            path = ref.path
            val existing = ref.get().await()
            val deviceIds = entity.targetDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(50)
            val resolvedVersion: Long
            if (!existing.exists()) {
                resolvedVersion = entity.version.coerceAtLeast(1L)
                val payload = mutableMapOf<String, Any>(
                    "packageId" to entity.packageId,
                    "appLabel" to entity.appLabel,
                    "category" to AppCategory.fromRaw(entity.category).name,
                    "listType" to PolicyListType.fromRaw(entity.listType).name,
                    "dailyLimitMinutes" to entity.dailyLimitMinutes.coerceIn(0L, 1440L),
                    "weeklyLimitMinutes" to entity.weeklyLimitMinutes.coerceIn(0L, 10080L),
                    "sharedQuota" to entity.sharedQuota,
                    "targetDeviceIds" to deviceIds,
                    "maxLaunchesPerDay" to entity.maxLaunchesPerDay.coerceIn(0L, 500L),
                    "minCooldownMinutes" to entity.minCooldownMinutes.coerceIn(0L, 180L),
                    "breakIntervalMinutes" to entity.breakIntervalMinutes.coerceIn(0L, 240L),
                    "breakDurationMinutes" to entity.breakDurationMinutes.coerceIn(0L, 60L),
                    "scheduleStartMin" to entity.scheduleStartMin.coerceIn(0L, 1439L),
                    "scheduleEndMin" to entity.scheduleEndMin.coerceIn(0L, 1439L),
                    "scheduleDaysMask" to entity.scheduleDaysMask.coerceIn(0L, 127L),
                    "holidayExempt" to entity.holidayExempt,
                    "strictLocked" to entity.strictLocked,
                    "enabled" to entity.enabled,
                    "version" to resolvedVersion,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (entity.targetGroupId.isNotBlank()) {
                    payload["targetGroupId"] = entity.targetGroupId.take(64)
                }
                ref.set(payload).await()
            } else {
                val remoteVersion = existing.getLong("version") ?: 1L
                val remoteUpdatedMs = existing.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                // Conflict resolution: if remote has strictly newer version AND newer timestamp than local edit, keep remote
                if (remoteVersion > entity.version && remoteUpdatedMs > entity.localModifiedAtMs) {
                    val remoteObj = existing.toObject(AppPolicy::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (remoteObj != null) {
                        localDb.policyDao().upsert(
                            entity.copy(
                                appLabel = remoteObj.appLabel,
                                category = remoteObj.category,
                                listType = remoteObj.listType,
                                dailyLimitMinutes = remoteObj.dailyLimitMinutes,
                                weeklyLimitMinutes = remoteObj.weeklyLimitMinutes,
                                sharedQuota = remoteObj.sharedQuota,
                                maxLaunchesPerDay = remoteObj.maxLaunchesPerDay,
                                minCooldownMinutes = remoteObj.minCooldownMinutes,
                                breakIntervalMinutes = remoteObj.breakIntervalMinutes,
                                breakDurationMinutes = remoteObj.breakDurationMinutes,
                                scheduleStartMin = remoteObj.scheduleStartMin,
                                scheduleEndMin = remoteObj.scheduleEndMin,
                                scheduleDaysMask = remoteObj.scheduleDaysMask,
                                holidayExempt = remoteObj.holidayExempt,
                                strictLocked = remoteObj.strictLocked,
                                enabled = remoteObj.enabled,
                                version = remoteVersion,
                                syncStatus = PolicySyncStatus.SYNCED,
                                updatedAtEpochMs = System.currentTimeMillis(),
                                targetDeviceIdsCsv = remoteObj.targetDeviceIds.take(50).joinToString(","),
                                targetGroupId = remoteObj.targetGroupId.take(64)
                            )
                        )
                    }
                    return Result.success(Unit)
                }
                resolvedVersion = (maxOf(remoteVersion, entity.version) + 1L).coerceAtMost(1000000L)
                val updateMap = mutableMapOf<String, Any>(
                    "appLabel" to entity.appLabel,
                    "category" to AppCategory.fromRaw(entity.category).name,
                    "listType" to PolicyListType.fromRaw(entity.listType).name,
                    "dailyLimitMinutes" to entity.dailyLimitMinutes.coerceIn(0L, 1440L),
                    "weeklyLimitMinutes" to entity.weeklyLimitMinutes.coerceIn(0L, 10080L),
                    "sharedQuota" to entity.sharedQuota,
                    "targetDeviceIds" to deviceIds,
                    "targetGroupId" to entity.targetGroupId.take(64),
                    "maxLaunchesPerDay" to entity.maxLaunchesPerDay.coerceIn(0L, 500L),
                    "minCooldownMinutes" to entity.minCooldownMinutes.coerceIn(0L, 180L),
                    "breakIntervalMinutes" to entity.breakIntervalMinutes.coerceIn(0L, 240L),
                    "breakDurationMinutes" to entity.breakDurationMinutes.coerceIn(0L, 60L),
                    "scheduleStartMin" to entity.scheduleStartMin.coerceIn(0L, 1439L),
                    "scheduleEndMin" to entity.scheduleEndMin.coerceIn(0L, 1439L),
                    "scheduleDaysMask" to entity.scheduleDaysMask.coerceIn(0L, 127L),
                    "holidayExempt" to entity.holidayExempt,
                    "strictLocked" to entity.strictLocked,
                    "enabled" to entity.enabled,
                    "version" to resolvedVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updateMap).await()
            }
            localDb.policyDao().upsert(
                entity.copy(
                    version = resolvedVersion,
                    syncStatus = PolicySyncStatus.SYNCED,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePolicy(policyId: String, isOnline: Boolean = true): Result<Unit> {
        val existing = localDb.policyDao().getById(policyId)
        val now = System.currentTimeMillis()
        if (existing != null) {
            localDb.policyDao().upsert(
                existing.copy(
                    syncStatus = PolicySyncStatus.PENDING_DELETE,
                    localModifiedAtMs = now,
                    updatedAtEpochMs = now
                )
            )
        }
        if (!isOnline) return Result.success(Unit)

        var path = "users/policies/$policyId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("policies").document(policyId)
            path = ref.path
            ref.delete().await()
            localDb.policyDao().deleteById(policyId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addPairedDevice(
        deviceName: String,
        model: String,
        groupId: String,
        role: DeviceRole
    ): Result<String> {
        val deviceId = "dev_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        var path = "users/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("devices").document(deviceId)
            path = ref.path
            val code = generatePairingCode()
            val payload = mutableMapOf<String, Any>(
                "deviceName" to deviceName.trim().ifBlank { "New Device" }.take(80),
                "model" to model.trim().ifBlank { "Android Phone" }.take(80),
                "platform" to DevicePlatform.ANDROID.name,
                "appVersion" to "2.0.0",
                "role" to role.name,
                "status" to DeviceStatus.ONLINE.name,
                "todayUsageMinutes" to 0L,
                "policyVersion" to 1L,
                "pairingCode" to code,
                "locked" to false,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (groupId.isNotBlank()) payload["groupId"] = groupId.take(64)
            ref.set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDevice(
        deviceId: String,
        deviceName: String? = null,
        groupId: String? = null,
        locked: Boolean? = null,
        status: DeviceStatus? = null,
        todayUsageMinutes: Long? = null
    ): Result<Unit> {
        var path = "users/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("devices").document(deviceId)
            path = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (!deviceName.isNullOrBlank()) updates["deviceName"] = deviceName.trim().take(80)
            if (groupId != null) updates["groupId"] = groupId.take(64)
            if (locked != null) updates["locked"] = locked
            if (status != null) updates["status"] = status.name
            if (todayUsageMinutes != null) updates["todayUsageMinutes"] = todayUsageMinutes.coerceIn(0L, 1440L)
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeOrRemoveDevice(deviceId: String): Result<Unit> {
        var path = "users/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("devices").document(deviceId)
            path = ref.path
            ref.delete().await()
            logTamperEvent(TamperEventType.DEVICE_REVOKED, deviceId, "Device removed from account", TamperSeverity.WARNING)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createDeviceGroup(name: String, iconKey: String = "devices"): Result<Unit> {
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        var path = "users/deviceGroups/$groupId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("deviceGroups").document(groupId)
            path = ref.path
            ref.set(
                mapOf(
                    "name" to name.trim().ifBlank { "Group" }.take(60),
                    "iconKey" to iconKey.take(32),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendRemoteCommand(
        targetDeviceId: String,
        commandType: CommandType,
        payload: String,
        targetGroupId: String = "",
        policyVersion: Long = 1L,
        ttlMinutes: Long = 60L
    ): Result<Unit> {
        val cmdId = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        var path = "users/commands/$cmdId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("commands").document(cmdId)
            path = ref.path
            val expiresAt = System.currentTimeMillis() + ttlMinutes * 60_000L
            val signature = sha256("$uid|$targetDeviceId|${commandType.name}|$payload|$expiresAt")
            val data = mutableMapOf<String, Any>(
                "targetDeviceId" to targetDeviceId.take(128),
                "commandType" to commandType.name,
                "payload" to payload.take(500),
                "policyVersion" to policyVersion.coerceAtLeast(0L),
                "status" to CommandStatus.PENDING.name,
                "signatureHash" to signature,
                "expiresAtEpochMs" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (targetGroupId.isNotBlank()) data["targetGroupId"] = targetGroupId.take(64)
            ref.set(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeCommand(commandId: String, status: CommandStatus): Result<Unit> {
        var path = "users/commands/$commandId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("commands").document(commandId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Race-condition-proof atomic shared quota recording using append-only idempotent events.
     * Falls back to Room offline queue when offline or write fails.
     */
    suspend fun recordUsageAtomically(
        deviceId: String,
        packageId: String,
        durationSeconds: Long,
        monotonicElapsedMs: Long,
        launchCount: Long,
        hourOfDay: Int,
        dateKey: String = todayDateKey(),
        idempotencyKey: String = "evt_${deviceId}_${sanitizeDocId(packageId)}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    ): Result<Unit> {
        val safeSeconds = durationSeconds.coerceIn(0L, 86400L)
        val safeLaunches = launchCount.coerceIn(0L, 500L)
        val deltaMinutes = (safeSeconds / 60L).coerceAtLeast(if (safeSeconds >= 30L) 1L else 0L)
        val event = PendingUsageEventEntity(
            idempotencyKey = idempotencyKey,
            sessionId = "sess_${deviceId}_$dateKey",
            deviceId = deviceId,
            packageId = packageId,
            dateKey = dateKey,
            durationSeconds = safeSeconds,
            monotonicElapsedMs = monotonicElapsedMs.coerceAtLeast(0L),
            launchCount = safeLaunches,
            hourOfDay = hourOfDay.toLong().coerceIn(0L, 23L),
            createdAtEpochMs = System.currentTimeMillis()
        )
        return try {
            val uid = requireUserId()
            val eventRef = userDoc(uid).collection("usageEvents").document(sanitizeDocId(idempotencyKey))
            val quotaRef = userDoc(uid).collection("sharedQuotas").document(quotaDocId(dateKey, packageId))

            requireDb().runTransaction { tx ->
                val existingEvent = tx.get(eventRef)
                if (existingEvent.exists()) {
                    // Idempotency guard: already processed
                    return@runTransaction
                }
                val quotaSnap = tx.get(quotaRef)
                tx.set(
                    eventRef,
                    mapOf(
                        "sessionId" to event.sessionId,
                        "idempotencyKey" to event.idempotencyKey,
                        "deviceId" to event.deviceId,
                        "packageId" to event.packageId,
                        "dateKey" to event.dateKey,
                        "durationSeconds" to event.durationSeconds,
                        "monotonicElapsedMs" to event.monotonicElapsedMs,
                        "launchCount" to event.launchCount,
                        "hourOfDay" to event.hourOfDay,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (!quotaSnap.exists()) {
                    tx.set(
                        quotaRef,
                        mapOf(
                            "dateKey" to dateKey,
                            "packageId" to packageId,
                            "consumedMinutes" to deltaMinutes,
                            "consumedLaunches" to safeLaunches,
                            "deviceUsageMap" to mapOf(deviceId to deltaMinutes),
                            "writerDeviceId" to deviceId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val prevMinutes = (quotaSnap.getLong("consumedMinutes") ?: 0L).coerceAtLeast(0L)
                    val prevLaunches = (quotaSnap.getLong("consumedLaunches") ?: 0L).coerceAtLeast(0L)
                    val rawMap = quotaSnap.get("deviceUsageMap") as? Map<*, *>
                    val nextMap = mutableMapOf<String, Long>()
                    rawMap?.forEach { (k, v) ->
                        if (k is String && v is Number) nextMap[k] = v.toLong()
                    }
                    nextMap[deviceId] = (nextMap[deviceId] ?: 0L) + deltaMinutes
                    tx.update(
                        quotaRef,
                        mapOf(
                            "consumedMinutes" to (prevMinutes + deltaMinutes).coerceAtMost(10000L),
                            "consumedLaunches" to (prevLaunches + safeLaunches).coerceAtMost(2000L),
                            "deviceUsageMap" to nextMap,
                            "writerDeviceId" to deviceId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            localDb.pendingEventDao().deleteByKey(idempotencyKey)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Queue locally & immediately update local quota cache (only on first insert)
            val insertedRowId = localDb.pendingEventDao().enqueue(event)
            if (insertedRowId != -1L) {
                val now = System.currentTimeMillis()
                val key = quotaDocId(dateKey, packageId)
                val existing = localDb.quotaDao().getByKey(key)
                localDb.quotaDao().upsert(
                    CachedQuotaEntity(
                        quotaKey = key,
                        dateKey = dateKey,
                        packageId = packageId,
                        consumedMinutes = (existing?.consumedMinutes ?: 0L) + deltaMinutes,
                        reservedMinutes = existing?.reservedMinutes ?: 0L,
                        consumedLaunches = (existing?.consumedLaunches ?: 0L) + safeLaunches,
                        updatedAtEpochMs = now,
                        reservedExpiryEpochMs = existing?.reservedExpiryEpochMs ?: 0L,
                        localConsumedMinutes = (existing?.localConsumedMinutes ?: 0L) + deltaMinutes,
                        deviceId = deviceId
                    )
                )
            }
            handleFirestoreError(e, OperationType.WRITE, "users/sharedQuotas")
            Result.failure(e)
        }
    }

    suspend fun flushOfflineQueue(): Result<Int> {
        return flushOfflineQueueDetailed().map {
            it.uploadedEvents + it.syncedPolicies + it.syncedFocusSessions + it.syncedOverrides + it.syncedTampers
        }
    }

    suspend fun flushOfflineQueueDetailed(): Result<SyncFlushResult> {
        return try {
            val uid = requireUserId()
            var uploadedEvents = 0
            var syncedPolicies = 0
            var syncedFocus = 0
            var syncedOverrides = 0
            var syncedTampers = 0
            var firstError: String? = null

            // 1. Replay pending usage events atomically with idempotencyKey guard (zero double-counting)
            val pendingEvents = localDb.pendingEventDao().getPendingAll()
            for (evt in pendingEvents) {
                val res = replayPendingUsageEvent(uid, evt)
                if (res.isSuccess) {
                    localDb.pendingEventDao().deleteByKey(evt.idempotencyKey)
                    uploadedEvents++
                } else {
                    firstError = firstError ?: res.exceptionOrNull()?.localizedMessage
                }
            }

            // 2. Reconcile pending local policy edits/deletes with server versions
            val pendingPolicies = localDb.policyDao().getPendingSync()
            for (policy in pendingPolicies) {
                val res = if (policy.syncStatus == PolicySyncStatus.PENDING_DELETE) {
                    runCatching {
                        userDoc(uid).collection("policies").document(policy.policyId).delete().await()
                        localDb.policyDao().deleteById(policy.policyId)
                    }
                } else {
                    pushPolicyEntityToRemote(policy)
                }
                if (res.isSuccess) syncedPolicies++
                else firstError = firstError ?: res.exceptionOrNull()?.localizedMessage
            }

            // 3. Replay pending focus sessions & status transitions (respecting terminal state lock)
            val pendingSessions = localDb.focusSessionDao().getPendingSync()
            for (session in pendingSessions) {
                val res = pushFocusSessionEntityToRemote(uid, session)
                if (res.isSuccess) syncedFocus++
                else firstError = firstError ?: res.exceptionOrNull()?.localizedMessage
            }

            // 4. Replay pending emergency overrides (append-only)
            val pendingOverrides = localDb.overrideDao().getUnsynced()
            for (ovr in pendingOverrides) {
                val res = runCatching {
                    val id = "ovr_sync_${ovr.localId}_${ovr.createdAtEpochMs}"
                    userDoc(uid).collection("overrideLogs").document(id).set(
                        mapOf(
                            "packageId" to ovr.packageId.ifBlank { "global" }.take(150),
                            "durationMinutes" to ovr.durationMinutes.coerceIn(1L, 120L),
                            "reason" to ovr.reason.trim().ifBlank { "Urgent access" }.take(300),
                            "deviceId" to ovr.deviceId.ifBlank { "unknown" }.take(128),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                if (res.isSuccess) {
                    localDb.overrideDao().markSynced(ovr.localId)
                    syncedOverrides++
                } else {
                    firstError = firstError ?: res.exceptionOrNull()?.localizedMessage
                }
            }

            // 5. Replay unsynced tamper events with deterministic IDs (prevents duplicate Room/Firestore entries)
            val unsyncedTampers = localDb.tamperDao().getUnsynced()
            for (t in unsyncedTampers) {
                val res = pushTamperEventToRemote(uid, t)
                if (res.isSuccess) {
                    localDb.tamperDao().markSynced(t.localId)
                    syncedTampers++
                } else {
                    firstError = firstError ?: res.exceptionOrNull()?.localizedMessage
                }
            }

            // Connectivity & remote rules sanity ping
            userDoc(uid).collection("devices").get().await()

            val remainingPending = localDb.pendingEventDao().getPendingAll().size +
                localDb.policyDao().getPendingSync().size +
                localDb.focusSessionDao().getPendingSync().size +
                localDb.overrideDao().getUnsynced().size +
                localDb.tamperDao().getUnsynced().size

            val prevMeta = localDb.syncMetadataDao().getGlobal()
            val now = System.currentTimeMillis()
            localDb.syncMetadataDao().upsert(
                SyncMetadataEntity(
                    lastSuccessfulSyncEpochMs = if (firstError == null) now else (prevMeta?.lastSuccessfulSyncEpochMs ?: 0L),
                    lastSyncError = firstError,
                    lastPolicyVersion = prevMeta?.lastPolicyVersion ?: 0L
                )
            )

            val result = SyncFlushResult(
                uploadedEvents = uploadedEvents,
                syncedPolicies = syncedPolicies,
                syncedFocusSessions = syncedFocus,
                syncedOverrides = syncedOverrides,
                syncedTampers = syncedTampers,
                remainingPending = remainingPending,
                errorMessage = firstError
            )
            if (firstError != null && remainingPending > 0) {
                Result.failure(IllegalStateException(firstError))
            } else {
                Result.success(result)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val prevMeta = localDb.syncMetadataDao().getGlobal()
            localDb.syncMetadataDao().upsert(
                SyncMetadataEntity(
                    lastSuccessfulSyncEpochMs = prevMeta?.lastSuccessfulSyncEpochMs ?: 0L,
                    lastSyncError = e.localizedMessage ?: "Network unavailable",
                    lastPolicyVersion = prevMeta?.lastPolicyVersion ?: 0L
                )
            )
            Result.failure(e)
        }
    }

    private suspend fun replayPendingUsageEvent(uid: String, event: PendingUsageEventEntity): Result<Unit> {
        return try {
            val deltaMinutes = (event.durationSeconds / 60L).coerceAtLeast(if (event.durationSeconds >= 30L) 1L else 0L)
            val eventRef = userDoc(uid).collection("usageEvents").document(sanitizeDocId(event.idempotencyKey))
            val quotaRef = userDoc(uid).collection("sharedQuotas").document(quotaDocId(event.dateKey, event.packageId))
            requireDb().runTransaction { tx ->
                if (tx.get(eventRef).exists()) return@runTransaction
                val quotaSnap = tx.get(quotaRef)
                tx.set(
                    eventRef,
                    mapOf(
                        "sessionId" to event.sessionId,
                        "idempotencyKey" to event.idempotencyKey,
                        "deviceId" to event.deviceId,
                        "packageId" to event.packageId,
                        "dateKey" to event.dateKey,
                        "durationSeconds" to event.durationSeconds,
                        "monotonicElapsedMs" to event.monotonicElapsedMs,
                        "launchCount" to event.launchCount,
                        "hourOfDay" to event.hourOfDay,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (!quotaSnap.exists()) {
                    tx.set(
                        quotaRef,
                        mapOf(
                            "dateKey" to event.dateKey,
                            "packageId" to event.packageId,
                            "consumedMinutes" to deltaMinutes,
                            "consumedLaunches" to event.launchCount,
                            "deviceUsageMap" to mapOf(event.deviceId to deltaMinutes),
                            "writerDeviceId" to event.deviceId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val prevMinutes = (quotaSnap.getLong("consumedMinutes") ?: 0L).coerceAtLeast(0L)
                    val prevLaunches = (quotaSnap.getLong("consumedLaunches") ?: 0L).coerceAtLeast(0L)
                    val rawMap = quotaSnap.get("deviceUsageMap") as? Map<*, *>
                    val nextMap = mutableMapOf<String, Long>()
                    rawMap?.forEach { (k, v) ->
                        if (k is String && v is Number) nextMap[k] = v.toLong()
                    }
                    nextMap[event.deviceId] = (nextMap[event.deviceId] ?: 0L) + deltaMinutes
                    tx.update(
                        quotaRef,
                        mapOf(
                            "consumedMinutes" to (prevMinutes + deltaMinutes).coerceAtMost(10000L),
                            "consumedLaunches" to (prevLaunches + event.launchCount).coerceAtMost(2000L),
                            "deviceUsageMap" to nextMap,
                            "writerDeviceId" to event.deviceId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startFocusSession(
        title: String,
        durationMinutes: Long,
        blockedPackages: List<String>,
        allowedEssentials: List<String>,
        strictMode: Boolean,
        crossDevice: Boolean,
        deviceIds: List<String>,
        isOnline: Boolean = true
    ): Result<String> {
        val sessionId = "focus_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        val safeDuration = durationMinutes.coerceIn(1L, 480L)
        val endsAt = now + safeDuration * 60_000L
        val entity = CachedFocusSessionEntity(
            sessionId = sessionId,
            title = title.trim().ifBlank { "Deep Focus" }.take(80),
            durationMinutes = safeDuration,
            remainingSeconds = safeDuration * 60L,
            status = FocusSessionStatus.ACTIVE.name,
            blockedPackagesCsv = blockedPackages.take(100).joinToString(","),
            allowedEssentialsCsv = allowedEssentials.take(50).joinToString(","),
            strictMode = strictMode,
            crossDevice = crossDevice,
            participatingDeviceIdsCsv = deviceIds.take(50).joinToString(","),
            startedAtEpochMs = now,
            endsAtEpochMs = endsAt,
            pendingSync = true,
            updatedAtEpochMs = now
        )
        localDb.focusSessionDao().upsert(entity)
        if (!isOnline) {
            return Result.success(sessionId)
        }
        val uid = auth?.currentUser?.uid ?: return Result.success(sessionId)
        pushFocusSessionEntityToRemote(uid, entity)
        return Result.success(sessionId)
    }

    private suspend fun pushFocusSessionEntityToRemote(uid: String, entity: CachedFocusSessionEntity): Result<Unit> {
        var path = "users/$uid/focusSessions/${entity.sessionId}"
        return try {
            val ref = userDoc(uid).collection("focusSessions").document(entity.sessionId)
            path = ref.path
            val existing = ref.get().await()
            val blocked = entity.blockedPackagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(100)
            val essentials = entity.allowedEssentialsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(50)
            val devices = entity.participatingDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(50)
            if (!existing.exists()) {
                ref.set(
                    mapOf(
                        "title" to entity.title,
                        "durationMinutes" to entity.durationMinutes,
                        "remainingSeconds" to entity.remainingSeconds.coerceIn(0L, 28800L),
                        "status" to entity.status,
                        "blockedPackages" to blocked,
                        "allowedEssentials" to essentials,
                        "strictMode" to entity.strictMode,
                        "crossDevice" to entity.crossDevice,
                        "participatingDeviceIds" to devices,
                        "startedAtEpochMs" to entity.startedAtEpochMs,
                        "endsAtEpochMs" to entity.endsAtEpochMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val remoteStatus = existing.getString("status").orEmpty()
                val remoteTerminal = remoteStatus == FocusSessionStatus.COMPLETED.name ||
                    remoteStatus == FocusSessionStatus.CANCELLED.name
                val localActive = entity.status == FocusSessionStatus.ACTIVE.name ||
                    entity.status == FocusSessionStatus.PAUSED.name
                // Terminal state lock: never resurrect a completed/cancelled session
                if (remoteTerminal && localActive) {
                    localDb.focusSessionDao().upsert(entity.copy(status = remoteStatus, pendingSync = false))
                    return Result.success(Unit)
                }
                ref.update(
                    mapOf(
                        "status" to entity.status,
                        "remainingSeconds" to entity.remainingSeconds.coerceIn(0L, 28800L),
                        "endsAtEpochMs" to entity.endsAtEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            localDb.focusSessionDao().upsert(entity.copy(pendingSync = false, updatedAtEpochMs = System.currentTimeMillis()))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFocusSessionStatus(
        sessionId: String,
        status: FocusSessionStatus,
        remainingSeconds: Long,
        isOnline: Boolean = true
    ): Result<Unit> {
        val now = System.currentTimeMillis()
        val existing = localDb.focusSessionDao().getById(sessionId)
        val existingTerminal = existing?.status == FocusSessionStatus.COMPLETED.name ||
            existing?.status == FocusSessionStatus.CANCELLED.name
        if (existingTerminal && (status == FocusSessionStatus.ACTIVE || status == FocusSessionStatus.PAUSED)) {
            return Result.success(Unit)
        }
        val endsAt = if (status == FocusSessionStatus.ACTIVE) {
            now + remainingSeconds.coerceAtLeast(0L) * 1000L
        } else {
            now
        }
        val updatedEntity = existing?.copy(
            status = status.name,
            remainingSeconds = remainingSeconds.coerceIn(0L, 28800L),
            endsAtEpochMs = endsAt,
            pendingSync = true,
            updatedAtEpochMs = now
        )
        if (updatedEntity != null) {
            localDb.focusSessionDao().upsert(updatedEntity)
        }
        if (!isOnline) {
            return Result.success(Unit)
        }
        var path = "users/focusSessions/$sessionId"
        return try {
            val uid = requireUserId()
            if (updatedEntity != null) {
                pushFocusSessionEntityToRemote(uid, updatedEntity)
            } else {
                val ref = userDoc(uid).collection("focusSessions").document(sessionId)
                path = ref.path
                ref.update(
                    mapOf(
                        "status" to status.name,
                        "remainingSeconds" to remainingSeconds.coerceIn(0L, 28800L),
                        "endsAtEpochMs" to endsAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logTamperEvent(
        eventType: TamperEventType,
        deviceId: String,
        detail: String,
        severity: TamperSeverity
    ): Result<Unit> {
        val id = "tmp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        var path = "users/tamperEvents/$id"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("tamperEvents").document(id)
            path = ref.path
            ref.set(
                mapOf(
                    "eventType" to eventType.name,
                    "deviceId" to deviceId.ifBlank { "unknown" }.take(128),
                    "detail" to detail.ifBlank { eventType.name }.take(300),
                    "severity" to severity.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localDb.tamperDao().insert(
                LocalTamperEntity(
                    eventType = eventType.name,
                    deviceId = deviceId,
                    detail = detail,
                    severity = severity.name,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun pushTamperEventToRemote(uid: String, entity: LocalTamperEntity): Result<Unit> {
        val docId = "tmp_sync_${entity.localId}_${entity.createdAtEpochMs}"
        var path = "users/$uid/tamperEvents/$docId"
        return try {
            val ref = userDoc(uid).collection("tamperEvents").document(docId)
            path = ref.path
            ref.set(
                mapOf(
                    "eventType" to TamperEventType.fromRaw(entity.eventType).name,
                    "deviceId" to entity.deviceId.ifBlank { "unknown" }.take(128),
                    "detail" to entity.detail.ifBlank { entity.eventType }.take(300),
                    "severity" to TamperSeverity.fromRaw(entity.severity).name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun logEmergencyOverride(
        packageId: String,
        durationMinutes: Long,
        reason: String,
        deviceId: String,
        isOnline: Boolean = true
    ): Result<Unit> {
        val now = System.currentTimeMillis()
        val safePkg = packageId.ifBlank { "global" }.take(150)
        val safeDuration = durationMinutes.coerceIn(1L, 120L)
        val safeReason = reason.trim().ifBlank { "Urgent access" }.take(300)
        val safeDevice = deviceId.ifBlank { "unknown" }.take(128)
        if (!isOnline) {
            localDb.overrideDao().insert(
                PendingOverrideEntity(
                    packageId = safePkg,
                    durationMinutes = safeDuration,
                    reason = safeReason,
                    deviceId = safeDevice,
                    createdAtEpochMs = now,
                    synced = false
                )
            )
            return Result.success(Unit)
        }
        val id = "ovr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        var path = "users/overrideLogs/$id"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("overrideLogs").document(id)
            path = ref.path
            ref.set(
                mapOf(
                    "packageId" to safePkg,
                    "durationMinutes" to safeDuration,
                    "reason" to safeReason,
                    "deviceId" to safeDevice,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localDb.overrideDao().insert(
                PendingOverrideEntity(
                    packageId = safePkg,
                    durationMinutes = safeDuration,
                    reason = safeReason,
                    deviceId = safeDevice,
                    createdAtEpochMs = now,
                    synced = false
                )
            )
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveRecommendations(recs: List<SmartRecommendation>): Result<Unit> {
        var path = "users/recommendations"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("recommendations")
            path = col.path
            for (rec in recs.take(5)) {
                val id = "rec_${UUID.randomUUID().toString().replace("-", "").take(10)}"
                val payload = mutableMapOf<String, Any>(
                    "title" to rec.title.trim().ifBlank { "Focus Tip" }.take(120),
                    "rationale" to rec.rationale.trim().ifBlank { "Based on recent usage." }.take(500),
                    "suggestedLimitMinutes" to rec.suggestedLimitMinutes.coerceIn(0L, 1440L),
                    "source" to RecommendationSource.fromRaw(rec.source).name,
                    "status" to RecommendationStatus.NEW.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (rec.suggestedPackageId.isNotBlank()) {
                    payload["suggestedPackageId"] = rec.suggestedPackageId.take(150)
                }
                if (rec.suggestedAppLabel.isNotBlank()) {
                    payload["suggestedAppLabel"] = rec.suggestedAppLabel.take(100)
                }
                col.document(id).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRecommendationStatus(recId: String, status: RecommendationStatus): Result<Unit> {
        var path = "users/recommendations/$recId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("recommendations").document(recId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferencesRemote(
        language: AppLanguage? = null,
        themeMode: ThemeMode? = null,
        offlinePolicy: OfflinePolicy? = null,
        reduceMotion: Boolean? = null,
        blurEnabled: Boolean? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (language != null) updates["language"] = language.name
            if (themeMode != null) updates["themeMode"] = themeMode.name
            if (offlinePolicy != null) updates["offlinePolicy"] = offlinePolicy.name
            if (reduceMotion != null) updates["reduceMotion"] = reduceMotion
            if (blurEnabled != null) updates["blurEnabled"] = blurEnabled
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUsageReports(): Result<Unit> {
        var path = "users/usageEvents"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("usageEvents")
            path = col.path
            val snap = col.get().await()
            for (doc in snap.documents) doc.reference.delete().await()
            val qCol = userDoc(uid).collection("sharedQuotas")
            val qSnap = qCol.get().await()
            for (doc in qSnap.documents) doc.reference.delete().await()
            localDb.quotaDao().clearAll()
            localDb.pendingEventDao().clearAll()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountData(): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val subCollections = listOf(
                "devices", "deviceGroups", "policies", "sharedQuotas",
                "usageEvents", "commands", "focusSessions", "goals",
                "tamperEvents", "overrideLogs", "recommendations"
            )
            for (name in subCollections) {
                val snap = userDoc(uid).collection(name).get().await()
                for (doc in snap.documents) doc.reference.delete().await()
            }
            userDoc(uid).delete().await()
            localDb.policyDao().clearAll()
            localDb.quotaDao().clearAll()
            localDb.pendingEventDao().clearAll()
            localDb.tamperDao().clearAll()
            localDb.focusSessionDao().clearAll()
            localDb.overrideDao().clearAll()
            localDb.usageSnapshotDao().clearAll()
            localDb.syncMetadataDao().clearAll()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun todayDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun dateKeyDaysAgo(daysAgo: Int): String {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo.coerceAtLeast(0))
            }
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }

        fun sanitizeDocId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_").take(100).ifBlank { "default" }

        fun quotaDocId(dateKey: String, packageId: String): String =
            "${dateKey}_${sanitizeDocId(packageId)}".take(120)

        private fun sha256(input: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }.take(64)
        }
    }
}
