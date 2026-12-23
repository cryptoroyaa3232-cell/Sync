package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.R
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.CommandStatus
import com.example.data.model.CommandType
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceGroup
import com.example.data.model.DevicePlatform
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.ExtensionQuotaConfig
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.HouseholdRecord
import com.example.data.model.InstalledAppInfo
import com.example.data.model.PairingTokenRecord
import com.example.data.model.PolicyAckRecord
import com.example.data.model.PolicyAckState
import com.example.data.model.PolicyListType
import com.example.data.model.RemoteCommand
import com.example.data.model.SharedQuota
import com.example.data.model.SyncedDeviceApp
import com.example.data.model.TamperEvent
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class HouseholdBootstrapResult(
    val householdId: String,
    val householdName: String,
    val deviceRole: String,
    val locked: Boolean,
    val lockSourceRole: String,
    val revoked: Boolean
)

data class JoinedHouseholdResult(
    val householdId: String,
    val householdName: String,
    val assignedRole: String
)

/**
 * Hub-and-Spoke Firestore cross-device sync layer supporting both same-account devices
 * and separate Google accounts (Manager/Parent ↔ Member/Child) via expiring QR / 6-digit tokens.
 */
class HouseholdSyncService(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = null,
    private val functions: FirebaseFunctions? = null
) {
    constructor(context: Context) : this(
        db = runCatching {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        }.getOrNull(),
        auth = runCatching { Firebase.auth }.getOrNull(),
        functions = runCatching { FirebaseFunctions.getInstance("us-central1") }.getOrNull()
    )


    private fun requireDb(): FirebaseFirestore =
        db ?: throw IllegalStateException("Firebase is not configured.")

    private fun requireUserId(): String =
        auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")

    private fun requireFunctions(): FirebaseFunctions =
        functions ?: throw IllegalStateException("Firebase Cloud Functions are not configured.")

    private fun householdDoc(hid: String) = requireDb().collection("households").document(hid)
    private fun legacyUserDoc(uid: String) = requireDb().collection("users").document(uid)

    private fun sha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }.take(64)
    }

    private fun <T> observeHouseholdSub(
        householdId: String,
        subcollection: String,
        mapper: (List<DocumentSnapshot>) -> List<T>
    ): Flow<List<T>> = flow {
        if (householdId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "households/$householdId/$subcollection"
        emitAll(
            householdDoc(householdId).collection(subcollection)
                .snapshots()
                .map { snapshot -> mapper(snapshot.documents) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser != null) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHousehold(householdId: String): Flow<HouseholdRecord?> = flow {
        if (householdId.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            householdDoc(householdId)
                .snapshots()
                .map { it.toObject(HouseholdRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    throw error
                }
        )
    }

    fun observeDevices(householdId: String): Flow<List<DeviceRecord>> =
        observeHouseholdSub(householdId, "devices") { docs ->
            docs.mapNotNull { it.toObject(DeviceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedWith(
                    compareByDescending<DeviceRecord> { CrossDeviceEngine.isManagerRole(it.role) }
                        .thenByDescending { it.lastSeenAt?.toDate()?.time ?: it.lastSyncEpochMs }
                )
        }

    fun observeGroups(householdId: String): Flow<List<DeviceGroup>> =
        observeHouseholdSub(householdId, "deviceGroups") { docs ->
            docs.mapNotNull { it.toObject(DeviceGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observePolicies(householdId: String): Flow<List<AppPolicy>> =
        observeHouseholdSub(householdId, "policies") { docs ->
            docs.mapNotNull { it.toObject(AppPolicy::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedBy { it.appLabel.lowercase(Locale.ROOT) }
        }

    fun observePolicyAcks(householdId: String): Flow<List<PolicyAckRecord>> =
        observeHouseholdSub(householdId, "policyAcks") { docs ->
            docs.mapNotNull { d ->
                runCatching {
                    PolicyAckRecord(
                        id = d.id,
                        policyId = d.getString("policyId").orEmpty(),
                        packageId = d.getString("packageId").orEmpty(),
                        deviceId = d.getString("deviceId").orEmpty(),
                        deviceName = d.getString("deviceName").orEmpty(),
                        version = d.getLong("version") ?: 0L,
                        state = d.getString("state").orEmpty().ifBlank { PolicyAckState.DELIVERED },
                        transport = d.getString("transport").orEmpty(),
                        reason = d.getString("reason").orEmpty(),
                        accessibilityEnabled = d.getBoolean("accessibilityEnabled") ?: false,
                        updatedAtEpochMs = d.getLong("ackAtEpochMs") ?: 0L
                    )
                }.getOrNull()
            }.sortedByDescending { it.updatedAtEpochMs }
        }

    suspend fun reportPolicyAck(
        householdId: String,
        ack: PolicyAckRecord
    ): Result<Unit> {
        if (householdId.isBlank() || ack.policyId.isBlank() || ack.deviceId.isBlank()) {
            return Result.success(Unit)
        }
        val docId = FocusSyncRepository.sanitizeDocId("${ack.policyId}__${ack.deviceId}")
        return try {
            requireUserId()
            householdDoc(householdId).collection("policyAcks").document(docId).set(
                mapOf(
                    "policyId" to ack.policyId.take(150),
                    "packageId" to ack.packageId.take(150),
                    "deviceId" to ack.deviceId.take(128),
                    "deviceName" to ack.deviceName.take(80),
                    "version" to ack.version.coerceIn(0L, 1_000_000L),
                    "state" to ack.state.take(24),
                    "transport" to ack.transport.take(24),
                    "reason" to ack.reason.take(240),
                    "accessibilityEnabled" to ack.accessibilityEnabled,
                    "ackAtEpochMs" to ack.updatedAtEpochMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeSharedQuotas(householdId: String): Flow<List<SharedQuota>> = flow {
        if (householdId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val minDate = FocusSyncRepository.dateKeyDaysAgo(6)
        emitAll(
            householdDoc(householdId).collection("sharedQuotas")
                .whereGreaterThanOrEqualTo("dateKey", minDate)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(SharedQuota::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    throw error
                }
        )
    }

    fun observeCommands(householdId: String): Flow<List<RemoteCommand>> =
        observeHouseholdSub(householdId, "commands") { docs ->
            docs.mapNotNull { it.toObject(RemoteCommand::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    fun observeCommandsForDevice(householdId: String, deviceId: String): Flow<List<RemoteCommand>> = flow {
        if (householdId.isBlank() || deviceId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            householdDoc(householdId).collection("commands")
                .whereEqualTo("targetDeviceId", deviceId)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(RemoteCommand::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    throw error
                }
        )
    }

    fun observeDeviceApps(householdId: String, deviceId: String): Flow<List<SyncedDeviceApp>> = flow {
        if (householdId.isBlank() || deviceId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            householdDoc(householdId).collection("devices")
                .document(deviceId)
                .collection("apps")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(SyncedDeviceApp::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.sortedWith(
                        compareByDescending<SyncedDeviceApp> { it.isBlocked }
                            .thenByDescending { it.todayMinutes }
                            .thenBy { it.appLabel.lowercase(Locale.ROOT) }
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    throw error
                }
        )
    }

    fun observeFocusSessions(householdId: String): Flow<List<FocusSession>> =
        observeHouseholdSub(householdId, "focusSessions") { docs ->
            docs.mapNotNull { it.toObject(FocusSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.startedAtEpochMs }
        }

    fun observeTamperEvents(householdId: String): Flow<List<TamperEvent>> =
        observeHouseholdSub(householdId, "tamperEvents") { docs ->
            docs.mapNotNull { it.toObject(TamperEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    suspend fun bootstrapHouseholdAndDevice(
        deviceId: String,
        preferredHouseholdId: String,
        displayName: String,
        email: String?,
        batteryPct: Int,
        isCharging: Boolean,
        shouldMigrateLegacy: Boolean
    ): Result<HouseholdBootstrapResult> {
        return try {
            val uid = requireUserId()
            val userRef = legacyUserDoc(uid)
            val userSnap = runCatching { userRef.get().await() }.getOrNull()
            val remoteHouseholdId = userSnap?.getString("activeHouseholdId").orEmpty()
            var hid = preferredHouseholdId.ifBlank { remoteHouseholdId }
                .ifBlank { CrossDeviceEngine.defaultHouseholdIdFor(uid) }

            val hhSnap = runCatching { householdDoc(hid).get().await() }.getOrNull()
            val isMemberOfPreferred = hhSnap?.exists() == true &&
                (hhSnap.get("memberUids") as? List<*>)?.contains(uid) == true

            if (!isMemberOfPreferred) {
                hid = CrossDeviceEngine.defaultHouseholdIdFor(uid)
            }

            val defaultName = displayName.ifBlank { email?.substringBefore('@') ?: "My Devices" }.take(60)
            val targetHhRef = householdDoc(hid)
            val targetHhSnap = runCatching { targetHhRef.get().await() }.getOrNull()
            val hhName: String
            val isManager: Boolean
            if (targetHhSnap == null || !targetHhSnap.exists()) {
                hhName = defaultName
                isManager = true
                targetHhRef.set(
                    mapOf(
                        "name" to hhName,
                        "ownerUid" to uid,
                        "memberUids" to listOf(uid),
                        "managerUids" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                seedDefaultGroupsIfEmpty(hid)
            } else {
                hhName = targetHhSnap.getString("name").orEmpty().ifBlank { defaultName }
                val managers = (targetHhSnap.get("managerUids") as? List<*>).orEmpty()
                isManager = managers.contains(uid)
            }

            // Remember active household on user profile for cross-reinstall recovery
            if (userSnap?.exists() == true && remoteHouseholdId != hid) {
                runCatching {
                    userRef.update(
                        mapOf(
                            "activeHouseholdId" to hid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // One-time non-destructive migration of legacy /users/{uid}/... data into personal household
            if (shouldMigrateLegacy && hid == CrossDeviceEngine.defaultHouseholdIdFor(uid)) {
                runCatching { migrateLegacyUserDataToHousehold(uid, hid) }
            }

            // Register or update current real device
            val devRef = targetHhRef.collection("devices").document(deviceId)
            val devSnap = devRef.get().await()
            val modelName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }.take(80)
            val nowMs = System.currentTimeMillis()
            val role: String
            val locked: Boolean
            val lockSourceRole: String
            val revoked: Boolean

            if (!devSnap.exists()) {
                role = if (isManager) DeviceRole.MANAGER.name else DeviceRole.MEMBER.name
                locked = false
                lockSourceRole = ""
                revoked = false
                devRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "deviceName" to modelName,
                        "model" to modelName,
                        "platform" to DevicePlatform.ANDROID.name,
                        "appVersion" to "2.0.0",
                        "role" to role,
                        "status" to DeviceStatus.ONLINE.name,
                        "todayUsageMinutes" to 0L,
                        "batteryPct" to batteryPct,
                        "isCharging" to isCharging,
                        "policyVersion" to 1L,
                        "locked" to false,
                        "lockSourceRole" to "",
                        "revoked" to false,
                        "lastSyncEpochMs" to nowMs,
                        "lastExecutedCommandId" to "",
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                role = devSnap.getString("role").orEmpty().ifBlank {
                    if (isManager) DeviceRole.MANAGER.name else DeviceRole.MEMBER.name
                }
                locked = devSnap.getBoolean("locked") ?: false
                lockSourceRole = devSnap.getString("lockSourceRole").orEmpty()
                revoked = devSnap.getBoolean("revoked") ?: false
                devRef.update(
                    mapOf(
                        "status" to if (revoked) DeviceStatus.REVOKED.name else DeviceStatus.ONLINE.name,
                        "batteryPct" to batteryPct,
                        "isCharging" to isCharging,
                        "lastSyncEpochMs" to nowMs,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                HouseholdBootstrapResult(
                    householdId = hid,
                    householdName = hhName,
                    deviceRole = role,
                    locked = locked,
                    lockSourceRole = lockSourceRole,
                    revoked = revoked
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "households")
            Result.failure(e)
        }
    }

    private suspend fun migrateLegacyUserDataToHousehold(uid: String, hid: String) {
        val collectionsToCopy = listOf("policies", "sharedQuotas", "deviceGroups", "focusSessions", "tamperEvents")
        for (name in collectionsToCopy) {
            val targetCol = householdDoc(hid).collection(name)
            if (!targetCol.limit(1).get().await().isEmpty && name != "deviceGroups") continue
            val legacyDocs = legacyUserDoc(uid).collection(name).limit(50).get().await()
            for (doc in legacyDocs.documents) {
                val data = doc.data ?: continue
                targetCol.document(doc.id).set(data, SetOptions.merge()).await()
            }
        }
    }

    private suspend fun seedDefaultGroupsIfEmpty(hid: String) {
        val groupsCol = householdDoc(hid).collection("deviceGroups")
        if (groupsCol.limit(1).get().await().isEmpty) {
            val defaults = listOf(
                Triple("grp_personal", "Personal", "smartphone"),
                Triple("grp_work", "Work", "work"),
                Triple("grp_family", "Family", "groups")
            )
            for ((id, name, icon) in defaults) {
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
     * Creates an invitation through the trusted backend. The secret is returned only
     * to this manager and is never stored in a client-readable Firestore document.
     */
    suspend fun createPairingToken(
        householdId: String,
        householdName: String,
        defaultRole: DeviceRole
    ): Result<PairingTokenRecord> {
        return try {
            val uid = requireUserId()
            if (householdId.isBlank()) {
                return Result.failure(IllegalStateException("Household not ready."))
            }
            val normalizedRole = if (defaultRole == DeviceRole.MEMBER) {
                DeviceRole.MEMBER
            } else {
                DeviceRole.MANAGER
            }
            val response = requireFunctions()
                .getHttpsCallable("createHouseholdPairingToken")
                .call(
                    mapOf(
                        "householdId" to householdId,
                        "householdName" to householdName.ifBlank { "Focus Group" }.take(80),
                        "defaultRole" to normalizedRole.name
                    )
                )
                .await()
            val payload = response.data as? Map<*, *>
                ?: throw IllegalStateException("Invalid invitation response.")
            val code = payload["code"] as? String
                ?: throw IllegalStateException("Invitation code missing.")
            val secret = payload["secret"] as? String
                ?: throw IllegalStateException("Invitation secret missing.")
            val expiresAt = (payload["expiresAtEpochMs"] as? Number)?.toLong()
                ?: throw IllegalStateException("Invitation expiry missing.")
            val resolvedHouseholdId = payload["householdId"] as? String
                ?: throw IllegalStateException("Household identifier missing.")
            val resolvedHouseholdName = payload["householdName"] as? String ?: "Focus Group"

            if (!code.matches(Regex("^[0-9]{6}$")) ||
                !secret.matches(Regex("^[a-fA-F0-9]{64}$")) ||
                expiresAt <= System.currentTimeMillis()
            ) {
                throw IllegalStateException("Backend returned an invalid invitation.")
            }

            Result.success(
                PairingTokenRecord(
                    code = code,
                    householdId = resolvedHouseholdId,
                    householdName = resolvedHouseholdName,
                    createdByUid = uid,
                    defaultRole = normalizedRole.name,
                    tokenSecret = secret,
                    expiresAtEpochMs = expiresAt,
                    used = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "pairingTokens")
            Result.failure(e)
        }
    }

    suspend fun revokePairingToken(code: String): Result<Unit> {
        return try {
            val clean = code.filter { it.isDigit() }
            if (clean.length != 6) return Result.success(Unit)
            requireFunctions()
                .getHttpsCallable("revokeHouseholdPairingToken")
                .call(mapOf("code" to clean))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * QR and manual redemption both require the 256-bit secret and are performed
     * by a server-side transaction protected by Firebase Authentication and App Check.
     */
    suspend fun redeemPairingTokenAndJoin(
        rawInput: String,
        deviceId: String,
        deviceName: String,
        batteryPct: Int,
        isCharging: Boolean
    ): Result<JoinedHouseholdResult> {
        return try {
            val uid = requireUserId()
            val parsed = CrossDeviceEngine.parsePairingInput(rawInput)
                ?: return Result.failure(IllegalArgumentException("INVALID_CODE"))
            val secret = parsed.secret?.takeIf { it.matches(Regex("^[a-fA-F0-9]{64}$")) }
                ?: return Result.failure(IllegalArgumentException("INVALID_SECRET"))

            val response = requireFunctions()
                .getHttpsCallable("redeemHouseholdPairingToken")
                .call(mapOf("code" to parsed.code, "secret" to secret))
                .await()
            val payload = response.data as? Map<*, *>
                ?: throw IllegalStateException("Invalid invitation redemption response.")
            val targetHid = payload["householdId"] as? String
                ?: throw IllegalStateException("Household identifier missing.")
            val householdName = payload["householdName"] as? String ?: "Focus Group"
            val assignedRole = payload["assignedRole"] as? String
                ?: throw IllegalStateException("Assigned role missing.")
            if (assignedRole !in setOf(DeviceRole.MANAGER.name, DeviceRole.MEMBER.name)) {
                throw IllegalStateException("Invalid assigned household role.")
            }

            // The server adds this UID to the household atomically before device registration.
            val hhRef = householdDoc(targetHid)
            val now = System.currentTimeMillis()
            val modelName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                .ifBlank { "Android Device" }.take(80)
            val resolvedName = deviceName.trim().ifBlank { modelName }.take(80)
            hhRef.collection("devices").document(deviceId).set(
                mapOf(
                    "ownerUid" to uid,
                    "deviceName" to resolvedName,
                    "model" to modelName,
                    "platform" to DevicePlatform.ANDROID.name,
                    "appVersion" to "2.0.0",
                    "role" to assignedRole,
                    "status" to DeviceStatus.ONLINE.name,
                    "todayUsageMinutes" to 0L,
                    "batteryPct" to batteryPct,
                    "isCharging" to isCharging,
                    "policyVersion" to 1L,
                    "locked" to false,
                    "lockSourceRole" to "",
                    "revoked" to false,
                    "lastSyncEpochMs" to now,
                    "lastExecutedCommandId" to "",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                legacyUserDoc(uid).update(
                    mapOf(
                        "activeHouseholdId" to targetHid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                JoinedHouseholdResult(
                    householdId = targetHid,
                    householdName = householdName,
                    assignedRole = assignedRole
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "pairingTokens")
            Result.failure(e)
        }
    }

    suspend fun sendHeartbeat(
        householdId: String,
        deviceId: String,
        batteryPct: Int,
        isCharging: Boolean,
        todayUsageMinutes: Long,
        policyVersion: Long
    ): Result<Unit> {
        if (householdId.isBlank() || deviceId.isBlank()) return Result.success(Unit)
        return try {
            requireUserId()
            householdDoc(householdId).collection("devices").document(deviceId).update(
                mapOf(
                    "status" to DeviceStatus.ONLINE.name,
                    "batteryPct" to batteryPct.coerceIn(-1, 100),
                    "isCharging" to isCharging,
                    "todayUsageMinutes" to todayUsageMinutes.coerceIn(0L, 1440L),
                    "policyVersion" to policyVersion.coerceAtLeast(0L),
                    "lastSyncEpochMs" to System.currentTimeMillis(),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads launchable app catalog so Managers see a real searchable app picker instead of raw package IDs.
     */
    suspend fun syncInstalledAppsCatalog(
        householdId: String,
        deviceId: String,
        apps: List<InstalledAppInfo>,
        blockedPackages: Set<String>
    ): Result<String> {
        if (householdId.isBlank() || deviceId.isBlank()) return Result.success("")
        return try {
            requireUserId()
            val trimmed = apps
                .sortedWith(compareByDescending<InstalledAppInfo> { it.todayMinutes }.thenBy { it.label })
                .take(100)
            val hashInput = trimmed.joinToString("|") {
                "${it.packageId}:${it.todayMinutes}:${it.packageId in blockedPackages}"
            }
            val newHash = sha256(hashInput)

            val appsCol = householdDoc(householdId)
                .collection("devices")
                .document(deviceId)
                .collection("apps")

            val batch = requireDb().batch()
            for (app in trimmed) {
                val docId = FocusSyncRepository.sanitizeDocId(app.packageId)
                batch.set(
                    appsCol.document(docId),
                    mapOf(
                        "packageId" to app.packageId.take(150),
                        "appLabel" to app.label.ifBlank { app.packageId }.take(100),
                        "category" to app.category.name,
                        "todayMinutes" to app.todayMinutes.coerceIn(0L, 1440L),
                        "isBlocked" to (app.packageId in blockedPackages),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(newHash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "households/$householdId/devices/$deviceId/apps")
            Result.failure(e)
        }
    }

    suspend fun updateDeviceMetadata(
        householdId: String,
        deviceId: String,
        deviceName: String? = null,
        groupId: String? = null,
        role: DeviceRole? = null,
        revoked: Boolean? = null
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (!deviceName.isNullOrBlank()) updates["deviceName"] = deviceName.trim().take(80)
            if (groupId != null) updates["groupId"] = groupId.take(64)
            if (role != null) updates["role"] = role.name
            if (revoked != null) {
                updates["revoked"] = revoked
                if (revoked) updates["status"] = DeviceStatus.REVOKED.name
            }
            householdDoc(householdId).collection("devices").document(deviceId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "households/$householdId/devices/$deviceId")
            Result.failure(e)
        }
    }

    /**
     * Real command queue writer — NEVER cheats by toggling `locked` from the sender side!
     * Target device executes the command in background and transitions PENDING → DELIVERED → EXECUTED/FAILED.
     */
    suspend fun sendCommand(
        householdId: String,
        targetDeviceId: String,
        issuerRole: String,
        commandType: CommandType,
        payload: String,
        targetGroupId: String = "",
        policyVersion: Long = 1L,
        ttlMinutes: Long = 60L
    ): Result<String> {
        val cmdId = "cmd_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return try {
            val uid = requireUserId()
            val expiresAt = System.currentTimeMillis() + ttlMinutes * 60_000L
            val cleanIssuerRole = if (CrossDeviceEngine.isManagerRole(issuerRole)) DeviceRole.MANAGER.name else DeviceRole.MEMBER.name
            val sig = sha256("$householdId|$uid|$cleanIssuerRole|$targetDeviceId|${commandType.name}|$payload|$expiresAt")
            val data = mutableMapOf<String, Any>(
                "issuerUid" to uid,
                "issuerRole" to cleanIssuerRole,
                "targetDeviceId" to targetDeviceId.take(128),
                "commandType" to commandType.name,
                "payload" to payload.take(500),
                "policyVersion" to policyVersion.coerceAtLeast(0L),
                "status" to CommandStatus.PENDING.name,
                "failureReason" to "",
                "executedAtEpochMs" to 0L,
                "signatureHash" to sig,
                "expiresAtEpochMs" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (targetGroupId.isNotBlank()) data["targetGroupId"] = targetGroupId.take(64)
            householdDoc(householdId).collection("commands").document(cmdId).set(data).await()
            Result.success(cmdId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "households/$householdId/commands")
            Result.failure(e)
        }
    }

    suspend fun updateCommandStatus(
        householdId: String,
        commandId: String,
        status: CommandStatus,
        failureReason: String = ""
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "failureReason" to failureReason.take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status == CommandStatus.EXECUTED || status == CommandStatus.FAILED || status == CommandStatus.EXPIRED) {
                updates["executedAtEpochMs"] = System.currentTimeMillis()
            }
            householdDoc(householdId).collection("commands").document(commandId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Called by the TARGET device ONLY after real lock/unlock enforcement succeeded.
     */
    suspend fun applyDeviceLockStateFromCommand(
        householdId: String,
        deviceId: String,
        commandId: String,
        locked: Boolean,
        lockSourceRole: String
    ): Result<Unit> {
        return try {
            requireUserId()
            householdDoc(householdId).collection("devices").document(deviceId).update(
                mapOf(
                    "locked" to locked,
                    "lockSourceRole" to if (locked) lockSourceRole else "",
                    "lastExecutedCommandId" to commandId,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "households/$householdId/devices/$deviceId")
            Result.failure(e)
        }
    }

    suspend fun revokeAndRemoveDevice(householdId: String, deviceId: String): Result<Unit> {
        return try {
            requireUserId()
            val hhRef = householdDoc(householdId)
            val devRef = hhRef.collection("devices").document(deviceId)
            val devSnap = devRef.get().await()
            val ownerUid = devSnap.getString("ownerUid").orEmpty()

            // First mark revoked & enqueue REVOKE_DEVICE command so online device responds immediately
            devRef.update(
                mapOf(
                    "revoked" to true,
                    "status" to DeviceStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logTamperEvent(householdId, TamperEventType.DEVICE_REVOKED, deviceId, "Device revoked by manager", TamperSeverity.WARNING)
            sendCommand(householdId, deviceId, DeviceRole.MANAGER.name, CommandType.REVOKE_DEVICE, "Revoked")

            // If another account owns this device and has no other active devices, remove from memberUids
            if (ownerUid.isNotBlank() && ownerUid != auth?.currentUser?.uid) {
                val others = hhRef.collection("devices")
                    .whereEqualTo("ownerUid", ownerUid)
                    .get().await()
                    .documents
                    .count { it.id != deviceId && it.getBoolean("revoked") != true }
                if (others == 0) {
                    hhRef.update(
                        mapOf(
                            "memberUids" to FieldValue.arrayRemove(ownerUid),
                            "managerUids" to FieldValue.arrayRemove(ownerUid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "households/$householdId/devices/$deviceId")
            Result.failure(e)
        }
    }

    suspend fun createGroup(householdId: String, name: String, iconKey: String = "devices"): Result<Unit> {
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        return try {
            requireUserId()
            householdDoc(householdId).collection("deviceGroups").document(groupId).set(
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
            handleFirestoreError(e, OperationType.CREATE, "households/$householdId/deviceGroups")
            Result.failure(e)
        }
    }

    suspend fun upsertPolicy(householdId: String, policy: AppPolicy): Result<AppPolicy> {
        val docId = policy.id.ifBlank { FocusSyncRepository.sanitizeDocId(policy.packageId) }
        return try {
            requireUserId()
            val ref = householdDoc(householdId).collection("policies").document(docId)
            val snap = ref.get().await()
            val remoteVer = snap.getLong("version") ?: 0L
            val nextVer = (maxOf(remoteVer, policy.version) + 1L).coerceIn(1L, 1_000_000L)
            val nowMs = policy.clientUpdatedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            val mutId = policy.mutationId.ifBlank { "mut_${nowMs}_${UUID.randomUUID().toString().take(6)}" }
            val resolved = policy.copy(
                id = docId,
                version = nextVer,
                enabled = policy.enabled && !policy.isDeleted,
                mutationId = mutId,
                clientUpdatedAtEpochMs = nowMs
            )
            val base = mutableMapOf<String, Any>(
                "packageId" to resolved.packageId.take(150),
                "appLabel" to resolved.appLabel.ifBlank { resolved.packageId }.take(100),
                "category" to AppCategory.fromRaw(resolved.category).name,
                "listType" to PolicyListType.fromRaw(resolved.listType).name,
                "dailyLimitMinutes" to resolved.dailyLimitMinutes.coerceIn(0L, 1440L),
                "weeklyLimitMinutes" to resolved.weeklyLimitMinutes.coerceIn(0L, 10080L),
                "sharedQuota" to resolved.sharedQuota,
                "targetDeviceIds" to resolved.targetDeviceIds.take(50),
                "targetGroupId" to resolved.targetGroupId.take(64),
                "maxLaunchesPerDay" to resolved.maxLaunchesPerDay.coerceIn(0L, 500L),
                "minCooldownMinutes" to resolved.minCooldownMinutes.coerceIn(0L, 180L),
                "breakIntervalMinutes" to resolved.breakIntervalMinutes.coerceIn(0L, 240L),
                "breakDurationMinutes" to resolved.breakDurationMinutes.coerceIn(0L, 60L),
                "scheduleStartMin" to resolved.scheduleStartMin.coerceIn(0L, 1439L),
                "scheduleEndMin" to resolved.scheduleEndMin.coerceIn(0L, 1439L),
                "scheduleDaysMask" to resolved.scheduleDaysMask.coerceIn(0L, 127L),
                "holidayExempt" to resolved.holidayExempt,
                "strictLocked" to resolved.strictLocked,
                "enabled" to resolved.enabled,
                "version" to nextVer,
                "updatedByDeviceId" to resolved.updatedByDeviceId.take(128),
                "mutationId" to resolved.mutationId.take(128),
                "isDeleted" to resolved.isDeleted,
                "clientUpdatedAtEpochMs" to resolved.clientUpdatedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!snap.exists()) {
                base["createdAt"] = FieldValue.serverTimestamp()
                ref.set(base).await()
            } else {
                ref.update(base).await()
            }
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "households/$householdId/policies")
            Result.failure(e)
        }
    }

    suspend fun deletePolicy(householdId: String, policyId: String): Result<Unit> {
        return try {
            requireUserId()
            householdDoc(householdId).collection("policies").document(policyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Race-free atomic delta usage sync across multiple devices into household sharedQuotas.
     * Each device only adds its own NEW delta for the day into `deviceUsageMap[deviceId]`,
     * and `consumedMinutes` is ALWAYS computed as sum(deviceUsageMap.values).
     */
    suspend fun syncPerAppDeltaUsage(
        householdId: String,
        deviceId: String,
        dateKey: String,
        perAppTotalMinutesToday: Map<String, Long>,
        previousUploadedToday: Map<String, Long>
    ): Result<Unit> {
        if (householdId.isBlank() || deviceId.isBlank()) return Result.success(Unit)
        val changed = perAppTotalMinutesToday.filter { (pkg, mins) ->
            mins > 0L && mins != (previousUploadedToday[pkg] ?: 0L)
        }
        if (changed.isEmpty()) return Result.success(Unit)

        return try {
            requireUserId()
            val hhRef = householdDoc(householdId)
            for ((pkg, totalMins) in changed.entries.take(25)) {
                val safeTotal = totalMins.coerceIn(0L, 1440L)
                val qRef = hhRef.collection("sharedQuotas").document(FocusSyncRepository.quotaDocId(dateKey, pkg))
                requireDb().runTransaction { tx ->
                    val snap = tx.get(qRef)
                    val nextMap = mutableMapOf<String, Long>()
                    if (snap.exists()) {
                        val raw = snap.get("deviceUsageMap") as? Map<*, *>
                        raw?.forEach { (k, v) ->
                            if (k is String && v is Number) nextMap[k] = v.toLong().coerceAtLeast(0L)
                        }
                    }
                    nextMap[deviceId] = safeTotal
                    val globalTotal = CrossDeviceEngine.aggregateSharedQuota(nextMap).coerceAtMost(10000L)
                    if (!snap.exists()) {
                        tx.set(
                            qRef,
                            mapOf(
                                "dateKey" to dateKey,
                                "packageId" to pkg.take(150),
                                "consumedMinutes" to globalTotal,
                                "consumedLaunches" to 0L,
                                "deviceUsageMap" to nextMap,
                                "writerDeviceId" to deviceId,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.update(
                            qRef,
                            mapOf(
                                "consumedMinutes" to globalTotal,
                                "deviceUsageMap" to nextMap,
                                "writerDeviceId" to deviceId,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "households/$householdId/sharedQuotas")
            Result.failure(e)
        }
    }

    private fun decodeExtensionDoc(snapshot: DocumentSnapshot): ExtensionQuotaState? {
        if (!snapshot.exists()) return null
        return runCatching {
            val weekKey = snapshot.getString("weekKey").orEmpty().take(16)
            val lastEditedEpochMs = (snapshot.get("lastEditedEpochMs") as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            val rawLimits = snapshot.get("weeklyLimits") as? Map<*, *>
            val limits = ExtensionTier.entries.associateWith { tier ->
                (rawLimits?.get(tier.name) as? Number)?.toInt()?.coerceIn(0, 50)
                    ?: tier.defaultWeeklyQuota
            }
            val rawUsed = snapshot.get("usedThisWeek") as? Map<*, *>
            val used = mutableMapOf<ExtensionTier, Int>()
            ExtensionTier.entries.forEach { tier ->
                val count = (rawUsed?.get(tier.name) as? Number)?.toInt()?.coerceIn(0, 500) ?: 0
                if (count > 0) used[tier] = count
            }
            val activeJson = snapshot.getString("activeExtensionsJson").orEmpty().ifBlank { "[]" }
            val usedTodayJson = snapshot.getString("oneTimeUsedJson").orEmpty().ifBlank { "{}" }
            val combined = org.json.JSONObject().apply {
                put("activeExtensions", org.json.JSONArray(activeJson))
                put("oneTimeUsedDateByPackage", org.json.JSONObject(usedTodayJson))
            }
            val parsedExtras = ExtensionQuotaStore.decodeStateJson(combined)
            ExtensionQuotaState(
                config = ExtensionQuotaConfig(
                    weeklyLimits = limits,
                    lastEditedEpochMs = lastEditedEpochMs,
                    lastEditedElapsedMs = 0L
                ),
                weekKey = weekKey,
                usedThisWeek = used,
                activeExtensions = parsedExtras?.activeExtensions.orEmpty(),
                oneTimeUsedDateByPackage = parsedExtras?.oneTimeUsedDateByPackage.orEmpty()
            )
        }.getOrNull()
    }

    private fun encodeExtensionFirestoreMap(state: ExtensionQuotaState): Map<String, Any> {
        val fullJson = ExtensionQuotaStore.encodeStateJson(state, includeElapsedClock = false)
        val activeArrStr = fullJson.optJSONArray("activeExtensions")?.toString().orEmpty().ifBlank { "[]" }
        val usedTodayStr = fullJson.optJSONObject("oneTimeUsedDateByPackage")?.toString().orEmpty().ifBlank { "{}" }
        val limitsMap = ExtensionTier.entries.associate { tier ->
            tier.name to state.config.limitFor(tier)
        }
        val usedMap = buildMap<String, Int> {
            ExtensionTier.entries.forEach { tier ->
                val count = (state.usedThisWeek[tier] ?: 0).coerceIn(0, 500)
                if (count > 0) put(tier.name, count)
            }
        }
        return mapOf(
            "weekKey" to state.weekKey.take(16),
            "weeklyLimits" to limitsMap,
            "lastEditedEpochMs" to state.config.lastEditedEpochMs.coerceAtLeast(0L),
            "usedThisWeek" to usedMap,
            "activeExtensionsJson" to activeArrStr.take(12_000),
            "oneTimeUsedJson" to usedTodayStr.take(8_000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun observeExtensionDoc(
        docRef: com.google.firebase.firestore.DocumentReference,
        path: String
    ): Flow<ExtensionQuotaState?> = flow {
        emitAll(
            docRef.snapshots()
                .map { decodeExtensionDoc(it) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser != null) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    private suspend fun pushMergedExtensionDoc(
        docRef: com.google.firebase.firestore.DocumentReference,
        path: String,
        localState: ExtensionQuotaState
    ): Result<Unit> {
        return try {
            requireUserId()
            val now = System.currentTimeMillis()
            val currentWeekKey = ExtensionQuotaManager.currentWeekKey(now)
            val currentDateKey = ExtensionQuotaManager.currentDateKey(now)
            requireDb().runTransaction { tx ->
                val snap = tx.get(docRef)
                val remote = decodeExtensionDoc(snap)
                val merged = if (remote != null) {
                    ExtensionQuotaManager.mergeStates(remote, localState, currentWeekKey, currentDateKey)
                } else {
                    ExtensionQuotaManager.normalizeForWeek(localState, currentWeekKey)
                }
                tx.set(docRef, encodeExtensionFirestoreMap(merged))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeExtensionState(householdId: String): Flow<ExtensionQuotaState?> {
        if (householdId.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return observeExtensionDoc(
            docRef = householdDoc(householdId).collection("extensionState").document("current"),
            path = "households/$householdId/extensionState/current"
        )
    }

    /**
     * Requests a server-authoritative extension grant. The backend verifies household
     * membership, device ownership, weekly allowance and one-time-per-app use, then
     * computes and persists the expiry; clients never write shared grant JSON directly.
     */
    suspend fun grantHouseholdExtension(
        householdId: String,
        deviceId: String,
        packageId: String,
        tier: ExtensionTier,
        reason: String,
        timeZoneId: String
    ): Result<ExtensionQuotaState> {
        return try {
            requireUserId()
            if (householdId.isBlank() || deviceId.isBlank()) {
                return Result.failure(IllegalArgumentException("Household or device not ready."))
            }
            val response = requireFunctions()
                .getHttpsCallable("grantHouseholdExtension")
                .call(
                    mapOf(
                        "householdId" to householdId,
                        "deviceId" to deviceId,
                        "packageId" to packageId,
                        "tier" to tier.name,
                        "reason" to reason.take(200),
                        "timeZone" to timeZoneId
                    )
                )
                .await()
            val payload = response.data as? Map<*, *>
                ?: throw IllegalStateException("Invalid extension response.")
            if (payload["success"] != true) {
                throw IllegalStateException("Server did not confirm the extension.")
            }
            val statePayload = payload["state"] as? Map<*, *>
                ?: throw IllegalStateException("Authoritative extension state missing.")
            val stateJson = org.json.JSONObject()
            statePayload.forEach { (key, value) ->
                if (key is String) stateJson.put(key, value)
            }
            val authoritativeState = ExtensionQuotaStore.decodeStateJson(stateJson)
                ?: throw IllegalStateException("Authoritative extension state is invalid.")
            if (authoritativeState.activeExtensions[packageId]?.tier != tier) {
                throw IllegalStateException("Server did not confirm the requested extension.")
            }
            Result.success(authoritativeState)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "households/$householdId/extensionState/current")
            Result.failure(e)
        }
    }

    suspend fun pushExtensionState(householdId: String, state: ExtensionQuotaState): Result<Unit> {
        if (householdId.isBlank()) return Result.success(Unit)
        return pushMergedExtensionDoc(
            docRef = householdDoc(householdId).collection("extensionState").document("current"),
            path = "households/$householdId/extensionState/current",
            localState = state
        )
    }

    fun observeUserExtensionState(userId: String): Flow<ExtensionQuotaState?> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return observeExtensionDoc(
            docRef = legacyUserDoc(userId).collection("extensionState").document("current"),
            path = "users/$userId/extensionState/current"
        )
    }

    suspend fun pushUserExtensionState(userId: String, state: ExtensionQuotaState): Result<Unit> {
        if (userId.isBlank()) return Result.success(Unit)
        return pushMergedExtensionDoc(
            docRef = legacyUserDoc(userId).collection("extensionState").document("current"),
            path = "users/$userId/extensionState/current",
            localState = state
        )
    }

    suspend fun startFocusSession(
        householdId: String,
        title: String,
        durationMinutes: Long,
        blockedPackages: List<String>,
        allowedEssentials: List<String>,
        strictMode: Boolean,
        crossDevice: Boolean,
        deviceIds: List<String>
    ): Result<String> {
        val sid = "focus_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        val safeDur = durationMinutes.coerceIn(1L, 480L)
        return try {
            requireUserId()
            householdDoc(householdId).collection("focusSessions").document(sid).set(
                mapOf(
                    "title" to title.trim().ifBlank { "Deep Focus" }.take(80),
                    "durationMinutes" to safeDur,
                    "remainingSeconds" to safeDur * 60L,
                    "status" to FocusSessionStatus.ACTIVE.name,
                    "blockedPackages" to blockedPackages.take(100),
                    "allowedEssentials" to allowedEssentials.take(50),
                    "strictMode" to strictMode,
                    "crossDevice" to crossDevice,
                    "participatingDeviceIds" to deviceIds.take(50),
                    "startedAtEpochMs" to now,
                    "endsAtEpochMs" to now + safeDur * 60_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(sid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logTamperEvent(
        householdId: String,
        eventType: TamperEventType,
        deviceId: String,
        detail: String,
        severity: TamperSeverity
    ): Result<Unit> {
        val id = "tmp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return try {
            requireUserId()
            householdDoc(householdId).collection("tamperEvents").document(id).set(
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
            Result.failure(e)
        }
    }
}
