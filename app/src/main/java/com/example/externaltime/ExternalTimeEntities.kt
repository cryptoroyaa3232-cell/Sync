package com.example.externaltime

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "external_time_sources")
data class ExternalSourceEntity(
    @PrimaryKey val sourceId: String,
    val sourceType: String,
    val displayName: String,
    val connected: Boolean = false,
    val status: String = ExternalConnectionStatus.NOT_CONNECTED.name,
    val endpointUrl: String = "",
    val encryptedToken: String = "",
    val tokenIv: String = "",
    val lastFileName: String = "",
    val lastEtag: String = "",
    val lastPayloadHash: String = "",
    val autoSyncEnabled: Boolean = false,
    val autoSyncIntervalMinutes: Int = 60,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncError: String? = null,
    val importedRulesCount: Int = 0
) {
    fun toConfig(): ExternalSourceConfig = ExternalSourceConfig(
        sourceId = sourceId,
        sourceType = ExternalSourceType.fromRaw(sourceType),
        displayName = displayName,
        connected = connected,
        status = ExternalConnectionStatus.fromRaw(status),
        endpointUrl = endpointUrl,
        encryptedToken = encryptedToken,
        tokenIv = tokenIv,
        lastFileName = lastFileName,
        lastEtag = lastEtag,
        lastPayloadHash = lastPayloadHash,
        autoSyncEnabled = autoSyncEnabled,
        autoSyncIntervalMinutes = autoSyncIntervalMinutes,
        lastSyncEpochMs = lastSyncEpochMs,
        lastSyncError = lastSyncError,
        importedRulesCount = importedRulesCount
    )

    companion object {
        fun fromConfig(cfg: ExternalSourceConfig): ExternalSourceEntity = ExternalSourceEntity(
            sourceId = cfg.sourceId,
            sourceType = cfg.sourceType.name,
            displayName = cfg.displayName,
            connected = cfg.connected,
            status = cfg.status.name,
            endpointUrl = cfg.endpointUrl,
            encryptedToken = cfg.encryptedToken,
            tokenIv = cfg.tokenIv,
            lastFileName = cfg.lastFileName,
            lastEtag = cfg.lastEtag,
            lastPayloadHash = cfg.lastPayloadHash,
            autoSyncEnabled = cfg.autoSyncEnabled,
            autoSyncIntervalMinutes = cfg.autoSyncIntervalMinutes,
            lastSyncEpochMs = cfg.lastSyncEpochMs,
            lastSyncError = cfg.lastSyncError,
            importedRulesCount = cfg.importedRulesCount
        )
    }
}

@Entity(tableName = "external_time_rules")
data class ExternalRuleEntity(
    @PrimaryKey val ruleKey: String,
    val externalRuleId: String,
    val sourceId: String,
    val sourceType: String,
    val packageId: String,
    val appLabel: String,
    val dailyLimitMinutes: Long?,
    val weeklyLimitMinutes: Long?,
    val scheduleStartMinute: Int?,
    val scheduleEndMinute: Int?,
    val activeDaysMask: Int?,
    val customSchedulesJson: String = "[]",
    val breakIntervalMinutes: Long?,
    val breakDurationMinutes: Long?,
    val sourceUpdatedAtEpochMs: Long?,
    val sourceTimeZoneId: String?,
    val sourceVersion: Long = 1L,
    val contentHash: String = "",
    val enabledInSource: Boolean = true,
    val syncState: String = ExternalRuleSyncState.NEW.name,
    val previousDailyLimitMinutes: Long? = null,
    val conflictingManualPolicyId: String? = null,
    val conflictingManualDailyLimitMinutes: Long? = null,
    val targetDeviceIdsCsv: String = "",
    val lastSyncedPolicyId: String? = null,
    val softDisabledAtEpochMs: Long? = null,
    val localUpdatedAtEpochMs: Long = 0L
) {
    fun toRule(): ExternalTimeRule = ExternalTimeRule(
        externalRuleId = externalRuleId,
        sourceId = sourceId,
        sourceType = ExternalSourceType.fromRaw(sourceType),
        packageId = packageId,
        appLabel = appLabel,
        dailyLimitMinutes = dailyLimitMinutes,
        weeklyLimitMinutes = weeklyLimitMinutes,
        scheduleStartMinute = scheduleStartMinute,
        scheduleEndMinute = scheduleEndMinute,
        activeDaysMask = activeDaysMask,
        customSchedules = decodeCustomSchedules(customSchedulesJson),
        breakIntervalMinutes = breakIntervalMinutes,
        breakDurationMinutes = breakDurationMinutes,
        sourceUpdatedAtEpochMs = sourceUpdatedAtEpochMs,
        sourceTimeZoneId = sourceTimeZoneId,
        sourceVersion = sourceVersion,
        contentHash = contentHash,
        enabledInSource = enabledInSource,
        syncState = ExternalRuleSyncState.fromRaw(syncState),
        previousDailyLimitMinutes = previousDailyLimitMinutes,
        conflictingManualPolicyId = conflictingManualPolicyId,
        conflictingManualDailyLimitMinutes = conflictingManualDailyLimitMinutes,
        targetDeviceIds = targetDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        lastSyncedPolicyId = lastSyncedPolicyId,
        softDisabledAtEpochMs = softDisabledAtEpochMs,
        localUpdatedAtEpochMs = localUpdatedAtEpochMs
    )

    companion object {
        fun fromRule(rule: ExternalTimeRule): ExternalRuleEntity = ExternalRuleEntity(
            ruleKey = rule.key,
            externalRuleId = rule.externalRuleId,
            sourceId = rule.sourceId,
            sourceType = rule.sourceType.name,
            packageId = rule.packageId,
            appLabel = rule.appLabel,
            dailyLimitMinutes = rule.dailyLimitMinutes,
            weeklyLimitMinutes = rule.weeklyLimitMinutes,
            scheduleStartMinute = rule.scheduleStartMinute,
            scheduleEndMinute = rule.scheduleEndMinute,
            activeDaysMask = rule.activeDaysMask,
            customSchedulesJson = encodeCustomSchedules(rule.customSchedules),
            breakIntervalMinutes = rule.breakIntervalMinutes,
            breakDurationMinutes = rule.breakDurationMinutes,
            sourceUpdatedAtEpochMs = rule.sourceUpdatedAtEpochMs,
            sourceTimeZoneId = rule.sourceTimeZoneId,
            sourceVersion = rule.sourceVersion,
            contentHash = rule.contentHash,
            enabledInSource = rule.enabledInSource,
            syncState = rule.syncState.name,
            previousDailyLimitMinutes = rule.previousDailyLimitMinutes,
            conflictingManualPolicyId = rule.conflictingManualPolicyId,
            conflictingManualDailyLimitMinutes = rule.conflictingManualDailyLimitMinutes,
            targetDeviceIdsCsv = rule.targetDeviceIds.joinToString(","),
            lastSyncedPolicyId = rule.lastSyncedPolicyId,
            softDisabledAtEpochMs = rule.softDisabledAtEpochMs,
            localUpdatedAtEpochMs = rule.localUpdatedAtEpochMs
        )

        private fun encodeCustomSchedules(items: List<ExternalCustomSchedule>): String {
            if (items.isEmpty()) return "[]"
            val arr = JSONArray()
            items.forEach { win ->
                arr.put(
                    JSONObject()
                        .put("s", win.startMinuteOfDay)
                        .put("e", win.endMinuteOfDay)
                        .put("d", win.activeDaysMask)
                )
            }
            return arr.toString()
        }

        private fun decodeCustomSchedules(raw: String): List<ExternalCustomSchedule> {
            if (raw.isBlank() || raw == "[]") return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(ExternalCustomSchedule(obj.optInt("s"), obj.optInt("e"), obj.optInt("d")))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

@Entity(tableName = "external_sync_logs")
data class ExternalSyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceId: String,
    val sourceType: String,
    val status: String,
    val message: String,
    val isError: Boolean = false,
    val rulesCount: Int = 0,
    val timestampEpochMs: Long = System.currentTimeMillis()
) {
    fun toEntry(): ExternalSyncLogEntry = ExternalSyncLogEntry(
        id = id,
        sourceId = sourceId,
        sourceType = ExternalSourceType.fromRaw(sourceType),
        status = status,
        message = message,
        isError = isError,
        rulesCount = rulesCount,
        timestampEpochMs = timestampEpochMs
    )
}

@Dao
interface ExternalSourceDao {
    @Query("SELECT * FROM external_time_sources ORDER BY sourceType ASC")
    fun observeAll(): Flow<List<ExternalSourceEntity>>

    @Query("SELECT * FROM external_time_sources")
    suspend fun getAll(): List<ExternalSourceEntity>

    @Query("SELECT * FROM external_time_sources WHERE sourceId = :sourceId LIMIT 1")
    suspend fun getById(sourceId: String): ExternalSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExternalSourceEntity)

    @Query("DELETE FROM external_time_sources WHERE sourceId = :sourceId")
    suspend fun deleteById(sourceId: String)

    @Query("DELETE FROM external_time_sources")
    suspend fun clearAll()
}

@Dao
interface ExternalRuleDao {
    @Query("SELECT * FROM external_time_rules ORDER BY appLabel ASC")
    fun observeAll(): Flow<List<ExternalRuleEntity>>

    @Query("SELECT * FROM external_time_rules WHERE sourceId = :sourceId ORDER BY appLabel ASC")
    suspend fun getBySource(sourceId: String): List<ExternalRuleEntity>

    @Query("SELECT * FROM external_time_rules")
    suspend fun getAll(): List<ExternalRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExternalRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ExternalRuleEntity>)

    @Query("DELETE FROM external_time_rules WHERE ruleKey = :ruleKey")
    suspend fun deleteByKey(ruleKey: String)

    @Query("DELETE FROM external_time_rules WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM external_time_rules")
    suspend fun clearAll()
}

@Dao
interface ExternalSyncLogDao {
    @Query("SELECT * FROM external_sync_logs ORDER BY timestampEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 40): Flow<List<ExternalSyncLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ExternalSyncLogEntity)

    @Query("DELETE FROM external_sync_logs WHERE id NOT IN (SELECT id FROM external_sync_logs ORDER BY timestampEpochMs DESC LIMIT 60)")
    suspend fun pruneOld()

    @Query("DELETE FROM external_sync_logs")
    suspend fun clearAll()
}
