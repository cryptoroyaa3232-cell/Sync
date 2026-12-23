package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AppPolicy
import com.example.data.model.FocusSession
import com.example.data.model.OverrideLog
import com.example.externaltime.ExternalRuleDao
import com.example.externaltime.ExternalRuleEntity
import com.example.externaltime.ExternalSourceDao
import com.example.externaltime.ExternalSourceEntity
import com.example.externaltime.ExternalSyncLogDao
import com.example.externaltime.ExternalSyncLogEntity
import kotlinx.coroutines.flow.Flow

object PolicySyncStatus {
    const val SYNCED = "SYNCED"
    const val PENDING_UPSERT = "PENDING_UPSERT"
    const val PENDING_DELETE = "PENDING_DELETE"
}

@Entity(tableName = "cached_policies")
data class CachedPolicyEntity(
    @PrimaryKey val policyId: String,
    val packageId: String,
    val appLabel: String,
    val category: String,
    val listType: String,
    val dailyLimitMinutes: Long,
    val weeklyLimitMinutes: Long,
    val sharedQuota: Boolean,
    val maxLaunchesPerDay: Long,
    val minCooldownMinutes: Long,
    val breakIntervalMinutes: Long,
    val breakDurationMinutes: Long,
    val scheduleStartMin: Long,
    val scheduleEndMin: Long,
    val scheduleDaysMask: Long,
    val holidayExempt: Boolean,
    val strictLocked: Boolean,
    val enabled: Boolean,
    val version: Long,
    val updatedAtEpochMs: Long,
    val syncStatus: String = PolicySyncStatus.SYNCED,
    val localModifiedAtMs: Long = 0L,
    val targetDeviceIdsCsv: String = "",
    val targetGroupId: String = "",
    val updatedByDeviceId: String = "",
    val mutationId: String = "",
    val isDeleted: Boolean = false,
    val clientUpdatedAtEpochMs: Long = 0L
) {
    fun toAppPolicy(): AppPolicy = AppPolicy(
        id = policyId,
        packageId = packageId,
        appLabel = appLabel,
        category = category,
        listType = listType,
        dailyLimitMinutes = dailyLimitMinutes,
        weeklyLimitMinutes = weeklyLimitMinutes,
        sharedQuota = sharedQuota,
        targetDeviceIds = targetDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        targetGroupId = targetGroupId,
        maxLaunchesPerDay = maxLaunchesPerDay,
        minCooldownMinutes = minCooldownMinutes,
        breakIntervalMinutes = breakIntervalMinutes,
        breakDurationMinutes = breakDurationMinutes,
        scheduleStartMin = scheduleStartMin,
        scheduleEndMin = scheduleEndMin,
        scheduleDaysMask = scheduleDaysMask,
        holidayExempt = holidayExempt,
        strictLocked = strictLocked,
        enabled = enabled,
        version = version,
        updatedByDeviceId = updatedByDeviceId,
        mutationId = mutationId,
        isDeleted = isDeleted,
        clientUpdatedAtEpochMs = clientUpdatedAtEpochMs
    )
}

@Entity(tableName = "cached_quotas")
data class CachedQuotaEntity(
    @PrimaryKey val quotaKey: String,
    val dateKey: String,
    val packageId: String,
    val consumedMinutes: Long,
    val reservedMinutes: Long,
    val consumedLaunches: Long,
    val updatedAtEpochMs: Long,
    val reservedExpiryEpochMs: Long = 0L,
    val localConsumedMinutes: Long = 0L,
    val deviceId: String = ""
)

@Entity(tableName = "pending_usage_events")
data class PendingUsageEventEntity(
    @PrimaryKey val idempotencyKey: String,
    val sessionId: String,
    val deviceId: String,
    val packageId: String,
    val dateKey: String,
    val durationSeconds: Long,
    val monotonicElapsedMs: Long,
    val launchCount: Long,
    val hourOfDay: Long,
    val createdAtEpochMs: Long
)

@Entity(tableName = "local_tamper_events")
data class LocalTamperEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val eventType: String,
    val deviceId: String,
    val detail: String,
    val severity: String,
    val createdAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(tableName = "cached_focus_sessions")
data class CachedFocusSessionEntity(
    @PrimaryKey val sessionId: String,
    val title: String,
    val durationMinutes: Long,
    val remainingSeconds: Long,
    val status: String,
    val blockedPackagesCsv: String,
    val allowedEssentialsCsv: String,
    val strictMode: Boolean,
    val crossDevice: Boolean,
    val participatingDeviceIdsCsv: String,
    val startedAtEpochMs: Long,
    val endsAtEpochMs: Long,
    val pendingSync: Boolean = false,
    val updatedAtEpochMs: Long = 0L
) {
    fun toFocusSession(): FocusSession = FocusSession(
        id = sessionId,
        title = title,
        durationMinutes = durationMinutes,
        remainingSeconds = remainingSeconds,
        status = status,
        blockedPackages = blockedPackagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        allowedEssentials = allowedEssentialsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        strictMode = strictMode,
        crossDevice = crossDevice,
        participatingDeviceIds = participatingDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        startedAtEpochMs = startedAtEpochMs,
        endsAtEpochMs = endsAtEpochMs
    )
}

@Entity(tableName = "pending_override_logs")
data class PendingOverrideEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val packageId: String,
    val durationMinutes: Long,
    val reason: String,
    val deviceId: String,
    val createdAtEpochMs: Long,
    val synced: Boolean = false
) {
    fun toOverrideLog(): OverrideLog = OverrideLog(
        id = "local_ovr_$localId",
        packageId = packageId,
        durationMinutes = durationMinutes,
        reason = reason,
        deviceId = deviceId
    )
}

@Entity(tableName = "local_usage_snapshots")
data class LocalUsageSnapshotEntity(
    @PrimaryKey val dateKey: String,
    val totalMinutes: Long,
    val perAppMinutesJson: String,
    val hourlyMinutesCsv: String,
    val breakAdherencePct: Int = 100,
    val updatedAtEpochMs: Long = 0L
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val key: String = KEY_GLOBAL,
    val lastSuccessfulSyncEpochMs: Long = 0L,
    val lastSyncError: String? = null,
    val lastPolicyVersion: Long = 0L
) {
    companion object {
        const val KEY_GLOBAL = "global"
    }
}

@Dao
interface PolicyCacheDao {
    @Query("SELECT * FROM cached_policies WHERE syncStatus != '${PolicySyncStatus.PENDING_DELETE}' AND isDeleted = 0 ORDER BY appLabel ASC")
    fun observeAll(): Flow<List<CachedPolicyEntity>>

    @Query("SELECT * FROM cached_policies WHERE policyId = :policyId LIMIT 1")
    suspend fun getById(policyId: String): CachedPolicyEntity?

    @Query("SELECT * FROM cached_policies WHERE syncStatus != '${PolicySyncStatus.SYNCED}'")
    suspend fun getPendingSync(): List<CachedPolicyEntity>

    @Query("SELECT COUNT(*) FROM cached_policies WHERE syncStatus != '${PolicySyncStatus.SYNCED}'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM cached_policies")
    suspend fun getAllIncludingDeleted(): List<CachedPolicyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedPolicyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedPolicyEntity>)

    @Query("DELETE FROM cached_policies WHERE policyId = :policyId")
    suspend fun deleteById(policyId: String)

    @Query("DELETE FROM cached_policies WHERE syncStatus = '${PolicySyncStatus.SYNCED}' AND policyId NOT IN (:activeIds)")
    suspend fun deleteSyncedNotIn(activeIds: List<String>)

    @Query("DELETE FROM cached_policies WHERE syncStatus = '${PolicySyncStatus.SYNCED}'")
    suspend fun deleteAllSynced()

    @Query("DELETE FROM cached_policies")
    suspend fun clearAll()
}

@Dao
interface QuotaCacheDao {
    @Query("SELECT * FROM cached_quotas WHERE dateKey = :dateKey")
    fun observeForDate(dateKey: String): Flow<List<CachedQuotaEntity>>

    @Query("SELECT * FROM cached_quotas WHERE dateKey = :dateKey")
    suspend fun getForDate(dateKey: String): List<CachedQuotaEntity>

    @Query("SELECT * FROM cached_quotas WHERE quotaKey = :quotaKey LIMIT 1")
    suspend fun getByKey(quotaKey: String): CachedQuotaEntity?

    @Query("SELECT * FROM cached_quotas WHERE packageId = :packageId AND dateKey >= :fromDateKey")
    suspend fun getForPackageSince(packageId: String, fromDateKey: String): List<CachedQuotaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedQuotaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedQuotaEntity>)

    @Query("DELETE FROM cached_quotas")
    suspend fun clearAll()
}

@Dao
interface PendingEventDao {
    @Query("SELECT * FROM pending_usage_events ORDER BY createdAtEpochMs ASC")
    fun observePending(): Flow<List<PendingUsageEventEntity>>

    @Query("SELECT * FROM pending_usage_events ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingAll(): List<PendingUsageEventEntity>

    @Query("SELECT COUNT(*) FROM pending_usage_events")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(event: PendingUsageEventEntity): Long

    @Query("DELETE FROM pending_usage_events WHERE idempotencyKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM pending_usage_events")
    suspend fun clearAll()
}

@Dao
interface LocalTamperDao {
    @Query("SELECT * FROM local_tamper_events WHERE synced = 0 ORDER BY createdAtEpochMs ASC")
    suspend fun getUnsynced(): List<LocalTamperEntity>

    @Query("SELECT COUNT(*) FROM local_tamper_events WHERE synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: LocalTamperEntity)

    @Query("UPDATE local_tamper_events SET synced = 1 WHERE localId = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM local_tamper_events")
    suspend fun clearAll()
}

@Dao
interface FocusSessionCacheDao {
    @Query("SELECT * FROM cached_focus_sessions ORDER BY startedAtEpochMs DESC")
    fun observeAll(): Flow<List<CachedFocusSessionEntity>>

    @Query("SELECT * FROM cached_focus_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getById(sessionId: String): CachedFocusSessionEntity?

    @Query("SELECT * FROM cached_focus_sessions WHERE pendingSync = 1 ORDER BY updatedAtEpochMs ASC")
    suspend fun getPendingSync(): List<CachedFocusSessionEntity>

    @Query("SELECT COUNT(*) FROM cached_focus_sessions WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: CachedFocusSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<CachedFocusSessionEntity>)

    @Query("DELETE FROM cached_focus_sessions WHERE pendingSync = 0 AND sessionId NOT IN (:activeIds)")
    suspend fun deleteSyncedNotIn(activeIds: List<String>)

    @Query("DELETE FROM cached_focus_sessions WHERE pendingSync = 0")
    suspend fun deleteAllSynced()

    @Query("DELETE FROM cached_focus_sessions")
    suspend fun clearAll()
}

@Dao
interface PendingOverrideDao {
    @Query("SELECT * FROM pending_override_logs ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<PendingOverrideEntity>>

    @Query("SELECT * FROM pending_override_logs WHERE synced = 0 ORDER BY createdAtEpochMs ASC")
    suspend fun getUnsynced(): List<PendingOverrideEntity>

    @Query("SELECT COUNT(*) FROM pending_override_logs WHERE synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PendingOverrideEntity): Long

    @Query("UPDATE pending_override_logs SET synced = 1 WHERE localId = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM pending_override_logs")
    suspend fun clearAll()
}

@Dao
interface LocalUsageSnapshotDao {
    @Query("SELECT * FROM local_usage_snapshots ORDER BY dateKey DESC LIMIT 30")
    fun observeRecent(): Flow<List<LocalUsageSnapshotEntity>>

    @Query("SELECT * FROM local_usage_snapshots WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getByDate(dateKey: String): LocalUsageSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: LocalUsageSnapshotEntity)

    @Query("DELETE FROM local_usage_snapshots")
    suspend fun clearAll()
}

@Dao
interface SyncMetadataDao {
    @Query("SELECT * FROM sync_metadata WHERE key = '${SyncMetadataEntity.KEY_GLOBAL}' LIMIT 1")
    fun observeGlobal(): Flow<SyncMetadataEntity?>

    @Query("SELECT * FROM sync_metadata WHERE key = '${SyncMetadataEntity.KEY_GLOBAL}' LIMIT 1")
    suspend fun getGlobal(): SyncMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: SyncMetadataEntity)

    @Query("DELETE FROM sync_metadata")
    suspend fun clearAll()
}

@Entity(tableName = "cached_time_requests")
data class CachedTimeRequestEntity(
    @PrimaryKey val requestId: String,
    val householdId: String,
    val requesterUid: String,
    val requesterDeviceId: String,
    val requesterDeviceName: String,
    val requestedMinutes: Long,
    val reason: String,
    val status: String,
    val targetPackageId: String,
    val targetAppLabel: String,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val decidedAtEpochMs: Long,
    val decidedByUid: String,
    val decidedByDeviceId: String,
    val decisionNote: String,
    val transactionId: String,
    val idempotencyKey: String
)

@Entity(tableName = "cached_time_ledger")
data class CachedTimeLedgerEntity(
    @PrimaryKey val eventId: String,
    val householdId: String,
    val eventType: String,
    val actorUid: String,
    val actorRole: String,
    val actorDeviceId: String,
    val actorDeviceName: String,
    val targetDeviceId: String,
    val previousBalanceMinutes: Long,
    val deltaMinutes: Long,
    val newBalanceMinutes: Long,
    val reason: String,
    val relatedRequestId: String,
    val relatedSessionId: String,
    val transactionId: String,
    val eventEpochMs: Long,
    val correctionOfEventId: String
)

@Entity(tableName = "cached_rule_profiles")
data class CachedRuleProfileEntity(
    @PrimaryKey val profileId: String,
    val householdId: String,
    val name: String,
    val description: String,
    val iconKey: String,
    val accentHex: String,
    val isSystemPreset: Boolean,
    val ownerUid: String,
    val version: Long,
    val enabled: Boolean,
    val policiesJson: String,
    val targetDeviceIdsCsv: String,
    val targetGroupId: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "health_alert_state")
data class HealthAlertStateEntity(
    @PrimaryKey val deviceId: String,
    val lastAlertKey: String,
    val lastAlertEpochMs: Long,
    val lastSeverity: String
)

@Dao
interface TimeRequestCacheDao {
    @Query("SELECT * FROM cached_time_requests ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<CachedTimeRequestEntity>>

    @Query("SELECT * FROM cached_time_requests WHERE requestId = :id LIMIT 1")
    suspend fun getById(id: String): CachedTimeRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedTimeRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedTimeRequestEntity>)

    @Query("DELETE FROM cached_time_requests")
    suspend fun clearAll()
}

@Dao
interface TimeLedgerCacheDao {
    @Query("SELECT * FROM cached_time_ledger ORDER BY eventEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<CachedTimeLedgerEntity>>

    @Query("SELECT * FROM cached_time_ledger ORDER BY eventEpochMs DESC")
    suspend fun getAll(): List<CachedTimeLedgerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedTimeLedgerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedTimeLedgerEntity>)

    @Query("DELETE FROM cached_time_ledger")
    suspend fun clearAll()
}

@Dao
interface RuleProfileCacheDao {
    @Query("SELECT * FROM cached_rule_profiles ORDER BY isSystemPreset DESC, name ASC")
    fun observeAll(): Flow<List<CachedRuleProfileEntity>>

    @Query("SELECT * FROM cached_rule_profiles WHERE profileId = :id LIMIT 1")
    suspend fun getById(id: String): CachedRuleProfileEntity?

    @Query("SELECT * FROM cached_rule_profiles")
    suspend fun getAll(): List<CachedRuleProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedRuleProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedRuleProfileEntity>)

    @Query("DELETE FROM cached_rule_profiles WHERE profileId = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM cached_rule_profiles")
    suspend fun clearAll()
}

@Dao
interface HealthAlertStateDao {
    @Query("SELECT * FROM health_alert_state WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getByDevice(deviceId: String): HealthAlertStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: HealthAlertStateEntity)

    @Query("DELETE FROM health_alert_state")
    suspend fun clearAll()
}

@Database(
    entities = [
        CachedPolicyEntity::class,
        CachedQuotaEntity::class,
        PendingUsageEventEntity::class,
        LocalTamperEntity::class,
        CachedFocusSessionEntity::class,
        PendingOverrideEntity::class,
        LocalUsageSnapshotEntity::class,
        SyncMetadataEntity::class,
        CachedTimeRequestEntity::class,
        CachedTimeLedgerEntity::class,
        CachedRuleProfileEntity::class,
        HealthAlertStateEntity::class,
        ExternalSourceEntity::class,
        ExternalRuleEntity::class,
        ExternalSyncLogEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class FocusSyncDatabase : RoomDatabase() {
    abstract fun policyDao(): PolicyCacheDao
    abstract fun quotaDao(): QuotaCacheDao
    abstract fun pendingEventDao(): PendingEventDao
    abstract fun tamperDao(): LocalTamperDao
    abstract fun focusSessionDao(): FocusSessionCacheDao
    abstract fun overrideDao(): PendingOverrideDao
    abstract fun usageSnapshotDao(): LocalUsageSnapshotDao
    abstract fun syncMetadataDao(): SyncMetadataDao
    abstract fun timeRequestDao(): TimeRequestCacheDao
    abstract fun timeLedgerDao(): TimeLedgerCacheDao
    abstract fun ruleProfileDao(): RuleProfileCacheDao
    abstract fun healthAlertStateDao(): HealthAlertStateDao
    abstract fun externalSourceDao(): ExternalSourceDao
    abstract fun externalRuleDao(): ExternalRuleDao
    abstract fun externalSyncLogDao(): ExternalSyncLogDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE cached_policies ADD COLUMN syncStatus TEXT NOT NULL DEFAULT '${PolicySyncStatus.SYNCED}'"
                )
                db.execSQL(
                    "ALTER TABLE cached_policies ADD COLUMN localModifiedAtMs INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cached_policies ADD COLUMN targetDeviceIdsCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE cached_policies ADD COLUMN targetGroupId TEXT NOT NULL DEFAULT ''"
                )

                db.execSQL(
                    "ALTER TABLE cached_quotas ADD COLUMN reservedExpiryEpochMs INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cached_quotas ADD COLUMN localConsumedMinutes INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cached_quotas ADD COLUMN deviceId TEXT NOT NULL DEFAULT ''"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_focus_sessions (
                        sessionId TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        remainingSeconds INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        blockedPackagesCsv TEXT NOT NULL,
                        allowedEssentialsCsv TEXT NOT NULL,
                        strictMode INTEGER NOT NULL,
                        crossDevice INTEGER NOT NULL,
                        participatingDeviceIdsCsv TEXT NOT NULL,
                        startedAtEpochMs INTEGER NOT NULL,
                        endsAtEpochMs INTEGER NOT NULL,
                        pendingSync INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_override_logs (
                        localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packageId TEXT NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        deviceId TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        synced INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_usage_snapshots (
                        dateKey TEXT NOT NULL PRIMARY KEY,
                        totalMinutes INTEGER NOT NULL,
                        perAppMinutesJson TEXT NOT NULL,
                        hourlyMinutesCsv TEXT NOT NULL,
                        breakAdherencePct INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_metadata (
                        key TEXT NOT NULL PRIMARY KEY,
                        lastSuccessfulSyncEpochMs INTEGER NOT NULL,
                        lastSyncError TEXT,
                        lastPolicyVersion INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_policies ADD COLUMN updatedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_policies ADD COLUMN mutationId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_policies ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cached_policies ADD COLUMN clientUpdatedAtEpochMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_time_requests (
                        requestId TEXT NOT NULL PRIMARY KEY,
                        householdId TEXT NOT NULL,
                        requesterUid TEXT NOT NULL,
                        requesterDeviceId TEXT NOT NULL,
                        requesterDeviceName TEXT NOT NULL,
                        requestedMinutes INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        status TEXT NOT NULL,
                        targetPackageId TEXT NOT NULL,
                        targetAppLabel TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        expiresAtEpochMs INTEGER NOT NULL,
                        decidedAtEpochMs INTEGER NOT NULL,
                        decidedByUid TEXT NOT NULL,
                        decidedByDeviceId TEXT NOT NULL,
                        decisionNote TEXT NOT NULL,
                        transactionId TEXT NOT NULL,
                        idempotencyKey TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_time_ledger (
                        eventId TEXT NOT NULL PRIMARY KEY,
                        householdId TEXT NOT NULL,
                        eventType TEXT NOT NULL,
                        actorUid TEXT NOT NULL,
                        actorRole TEXT NOT NULL,
                        actorDeviceId TEXT NOT NULL,
                        actorDeviceName TEXT NOT NULL,
                        targetDeviceId TEXT NOT NULL,
                        previousBalanceMinutes INTEGER NOT NULL,
                        deltaMinutes INTEGER NOT NULL,
                        newBalanceMinutes INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        relatedRequestId TEXT NOT NULL,
                        relatedSessionId TEXT NOT NULL,
                        transactionId TEXT NOT NULL,
                        eventEpochMs INTEGER NOT NULL,
                        correctionOfEventId TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_rule_profiles (
                        profileId TEXT NOT NULL PRIMARY KEY,
                        householdId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        iconKey TEXT NOT NULL,
                        accentHex TEXT NOT NULL,
                        isSystemPreset INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        enabled INTEGER NOT NULL,
                        policiesJson TEXT NOT NULL,
                        targetDeviceIdsCsv TEXT NOT NULL,
                        targetGroupId TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS health_alert_state (
                        deviceId TEXT NOT NULL PRIMARY KEY,
                        lastAlertKey TEXT NOT NULL,
                        lastAlertEpochMs INTEGER NOT NULL,
                        lastSeverity TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS external_time_sources (
                        sourceId TEXT NOT NULL PRIMARY KEY,
                        sourceType TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        connected INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        endpointUrl TEXT NOT NULL,
                        encryptedToken TEXT NOT NULL,
                        tokenIv TEXT NOT NULL,
                        lastFileName TEXT NOT NULL,
                        lastEtag TEXT NOT NULL,
                        lastPayloadHash TEXT NOT NULL,
                        autoSyncEnabled INTEGER NOT NULL,
                        autoSyncIntervalMinutes INTEGER NOT NULL,
                        lastSyncEpochMs INTEGER NOT NULL,
                        lastSyncError TEXT,
                        importedRulesCount INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS external_time_rules (
                        ruleKey TEXT NOT NULL PRIMARY KEY,
                        externalRuleId TEXT NOT NULL,
                        sourceId TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        packageId TEXT NOT NULL,
                        appLabel TEXT NOT NULL,
                        dailyLimitMinutes INTEGER,
                        weeklyLimitMinutes INTEGER,
                        scheduleStartMinute INTEGER,
                        scheduleEndMinute INTEGER,
                        activeDaysMask INTEGER,
                        customSchedulesJson TEXT NOT NULL,
                        breakIntervalMinutes INTEGER,
                        breakDurationMinutes INTEGER,
                        sourceUpdatedAtEpochMs INTEGER,
                        sourceTimeZoneId TEXT,
                        sourceVersion INTEGER NOT NULL,
                        contentHash TEXT NOT NULL,
                        enabledInSource INTEGER NOT NULL,
                        syncState TEXT NOT NULL,
                        previousDailyLimitMinutes INTEGER,
                        conflictingManualPolicyId TEXT,
                        conflictingManualDailyLimitMinutes INTEGER,
                        targetDeviceIdsCsv TEXT NOT NULL,
                        lastSyncedPolicyId TEXT,
                        softDisabledAtEpochMs INTEGER,
                        localUpdatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS external_sync_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sourceId TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        status TEXT NOT NULL,
                        message TEXT NOT NULL,
                        isError INTEGER NOT NULL,
                        rulesCount INTEGER NOT NULL,
                        timestampEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: FocusSyncDatabase? = null

        fun getInstance(context: Context): FocusSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FocusSyncDatabase::class.java,
                    "focussync_offline.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
