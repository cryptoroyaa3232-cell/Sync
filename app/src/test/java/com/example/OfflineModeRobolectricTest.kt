package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedFocusSessionEntity
import com.example.data.local.CachedPolicyEntity
import com.example.data.local.CachedQuotaEntity
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalUsageSnapshotEntity
import com.example.data.local.PendingOverrideEntity
import com.example.data.local.PendingUsageEventEntity
import com.example.data.local.PolicySyncStatus
import com.example.data.local.SyncMetadataEntity
import com.example.data.model.AppPolicy
import com.example.data.model.BlockReason
import com.example.data.model.FocusSession
import com.example.data.model.FocusSessionStatus
import com.example.data.model.OfflinePolicy
import com.example.data.model.PolicyListType
import com.example.enforcement.OfflineEnforcementEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineModeRobolectricTest {

    @Test
    fun migration1To2_preservesAllExistingRowsAndAddsNewTables(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v1_v2.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic v1 schema and seed user data
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE cached_policies (
                policyId TEXT NOT NULL PRIMARY KEY,
                packageId TEXT NOT NULL,
                appLabel TEXT NOT NULL,
                category TEXT NOT NULL,
                listType TEXT NOT NULL,
                dailyLimitMinutes INTEGER NOT NULL,
                weeklyLimitMinutes INTEGER NOT NULL,
                sharedQuota INTEGER NOT NULL,
                maxLaunchesPerDay INTEGER NOT NULL,
                minCooldownMinutes INTEGER NOT NULL,
                breakIntervalMinutes INTEGER NOT NULL,
                breakDurationMinutes INTEGER NOT NULL,
                scheduleStartMin INTEGER NOT NULL,
                scheduleEndMin INTEGER NOT NULL,
                scheduleDaysMask INTEGER NOT NULL,
                holidayExempt INTEGER NOT NULL,
                strictLocked INTEGER NOT NULL,
                enabled INTEGER NOT NULL,
                version INTEGER NOT NULL,
                updatedAtEpochMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO cached_policies VALUES (
                'pol_yt', 'com.google.android.youtube', 'YouTube', 'VIDEO', 'LIMITED',
                45, 300, 1, 10, 5, 25, 5, 0, 1439, 127, 0, 0, 1, 3, 1700000000000
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE cached_quotas (
                quotaKey TEXT NOT NULL PRIMARY KEY,
                dateKey TEXT NOT NULL,
                packageId TEXT NOT NULL,
                consumedMinutes INTEGER NOT NULL,
                reservedMinutes INTEGER NOT NULL,
                consumedLaunches INTEGER NOT NULL,
                updatedAtEpochMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO cached_quotas VALUES (
                '2026-12-19_com.google.android.youtube', '2026-12-19', 'com.google.android.youtube',
                35, 10, 4, 1700000000000
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE pending_usage_events (
                idempotencyKey TEXT NOT NULL PRIMARY KEY,
                sessionId TEXT NOT NULL,
                deviceId TEXT NOT NULL,
                packageId TEXT NOT NULL,
                dateKey TEXT NOT NULL,
                durationSeconds INTEGER NOT NULL,
                monotonicElapsedMs INTEGER NOT NULL,
                launchCount INTEGER NOT NULL,
                hourOfDay INTEGER NOT NULL,
                createdAtEpochMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO pending_usage_events VALUES (
                'evt_1', 'sess_1', 'dev_1', 'com.google.android.youtube', '2026-12-19',
                120, 5000, 1, 14, 1700000000000
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE local_tamper_events (
                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                eventType TEXT NOT NULL,
                deviceId TEXT NOT NULL,
                detail TEXT NOT NULL,
                severity TEXT NOT NULL,
                createdAtEpochMs INTEGER NOT NULL,
                synced INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO local_tamper_events (eventType, deviceId, detail, severity, createdAtEpochMs, synced)
            VALUES ('CLOCK_DRIFT', 'dev_1', 'drift detected', 'WARNING', 1700000000000, 0)
            """.trimIndent()
        )
        sqlite.version = 1
        sqlite.close()

        val roomDb = Room.databaseBuilder(context, FocusSyncDatabase::class.java, dbName)
            .addMigrations(
                FocusSyncDatabase.MIGRATION_1_2,
                FocusSyncDatabase.MIGRATION_2_3,
                FocusSyncDatabase.MIGRATION_3_4,
                FocusSyncDatabase.MIGRATION_4_5
            )
            .allowMainThreadQueries()
            .build()

        // Assert v1 rows survived intact with safe defaults
        val policy = roomDb.policyDao().getById("pol_yt")
        assertEquals("YouTube", policy?.appLabel)
        assertEquals(45L, policy?.dailyLimitMinutes)
        assertEquals(PolicySyncStatus.SYNCED, policy?.syncStatus)

        val quota = roomDb.quotaDao().getByKey("2026-12-19_com.google.android.youtube")
        assertEquals(35L, quota?.consumedMinutes)
        assertEquals(10L, quota?.reservedMinutes)
        assertEquals(0L, quota?.localConsumedMinutes)

        val events = roomDb.pendingEventDao().getPendingAll()
        assertEquals(1, events.size)
        assertEquals("evt_1", events.first().idempotencyKey)

        val tampers = roomDb.tamperDao().getUnsynced()
        assertEquals(1, tampers.size)

        // Assert new v2 tables read & write cleanly
        roomDb.focusSessionDao().upsert(
            CachedFocusSessionEntity(
                sessionId = "focus_offline_1",
                title = "Study",
                durationMinutes = 30L,
                remainingSeconds = 1800L,
                status = FocusSessionStatus.ACTIVE.name,
                blockedPackagesCsv = "com.google.android.youtube",
                allowedEssentialsCsv = "com.android.dialer",
                strictMode = true,
                crossDevice = true,
                participatingDeviceIdsCsv = "dev_1",
                startedAtEpochMs = 1700000000000L,
                endsAtEpochMs = 1700001800000L,
                pendingSync = true,
                updatedAtEpochMs = 1700000000000L
            )
        )
        assertEquals(1, roomDb.focusSessionDao().getPendingSync().size)

        roomDb.overrideDao().insert(
            PendingOverrideEntity(
                packageId = "com.google.android.youtube",
                durationMinutes = 5L,
                reason = "Work video",
                deviceId = "dev_1",
                createdAtEpochMs = 1700000000000L
            )
        )
        assertEquals(1, roomDb.overrideDao().getUnsynced().size)

        roomDb.usageSnapshotDao().upsert(
            LocalUsageSnapshotEntity(
                dateKey = "2026-12-19",
                totalMinutes = 90L,
                perAppMinutesJson = "{\"com.google.android.youtube\":35}",
                hourlyMinutesCsv = List(24) { "0" }.joinToString(",")
            )
        )
        assertEquals(90L, roomDb.usageSnapshotDao().getByDate("2026-12-19")?.totalMinutes)

        roomDb.syncMetadataDao().upsert(SyncMetadataEntity(lastSuccessfulSyncEpochMs = 12345L, lastPolicyVersion = 3L))
        assertEquals(12345L, roomDb.syncMetadataDao().getGlobal()?.lastSuccessfulSyncEpochMs)

        roomDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun offlineQueue_deduplicatesByIdempotencyKey_andPreservesPendingPolicyEdits(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.inMemoryDatabaseBuilder(context, FocusSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val event = PendingUsageEventEntity(
            idempotencyKey = "evt_dup_check",
            sessionId = "sess_1",
            deviceId = "dev_1",
            packageId = "com.instagram.android",
            dateKey = "2026-12-19",
            durationSeconds = 300L,
            monotonicElapsedMs = 1000L,
            launchCount = 2L,
            hourOfDay = 15L,
            createdAtEpochMs = 1700000000000L
        )
        val firstInsert = roomDb.pendingEventDao().enqueue(event)
        val duplicateInsert = roomDb.pendingEventDao().enqueue(event)

        assertTrue(firstInsert > 0L)
        assertEquals(-1L, duplicateInsert)
        assertEquals(1, roomDb.pendingEventDao().getPendingAll().size)

        // Pending upsert shows in UI stream & pending queue
        roomDb.policyDao().upsert(
            CachedPolicyEntity(
                policyId = "pol_ig",
                packageId = "com.instagram.android",
                appLabel = "Instagram",
                category = "SOCIAL",
                listType = "LIMITED",
                dailyLimitMinutes = 30L,
                weeklyLimitMinutes = 200L,
                sharedQuota = true,
                maxLaunchesPerDay = 5L,
                minCooldownMinutes = 10L,
                breakIntervalMinutes = 15L,
                breakDurationMinutes = 5L,
                scheduleStartMin = 480L,
                scheduleEndMin = 1320L,
                scheduleDaysMask = 127L,
                holidayExempt = false,
                strictLocked = true,
                enabled = true,
                version = 2L,
                updatedAtEpochMs = 100L,
                syncStatus = PolicySyncStatus.PENDING_UPSERT,
                localModifiedAtMs = 100L
            )
        )
        assertEquals(1, roomDb.policyDao().observeAll().first().size)
        assertEquals(1, roomDb.policyDao().getPendingSync().size)

        // Pending delete hides from UI stream but stays queued for server deletion
        val current = roomDb.policyDao().getById("pol_ig")!!
        roomDb.policyDao().upsert(current.copy(syncStatus = PolicySyncStatus.PENDING_DELETE))
        assertEquals(0, roomDb.policyDao().observeAll().first().size)
        assertEquals(1, roomDb.policyDao().getPendingSync().size)

        roomDb.close()
    }

    @Test
    fun offlineEnforcementEngine_enforcesQuotaReservationStrictVsFlexibleAndNeverResets() {
        val now = 1_700_000_000_000L
        val policy = AppPolicy(
            id = "pol_yt",
            packageId = "com.google.android.youtube",
            appLabel = "YouTube",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 45L,
            weeklyLimitMinutes = 300L,
            sharedQuota = true,
            breakIntervalMinutes = 20L,
            scheduleStartMin = 0L,
            scheduleEndMin = 1439L,
            scheduleDaysMask = 127L,
            enabled = true
        )

        // 1. Valid offline reservation with 6 min left
        val validLeaseQuota = CachedQuotaEntity(
            quotaKey = "k",
            dateKey = "2026-12-19",
            packageId = policy.packageId,
            consumedMinutes = 24L,
            reservedMinutes = 10L,
            consumedLaunches = 2L,
            updatedAtEpochMs = now,
            reservedExpiryEpochMs = now + 60_000L,
            localConsumedMinutes = 4L
        )
        val allowed = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = validLeaseQuota,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2,
            continuousUseMinutes = 22L
        )
        assertFalse(allowed.isBlocked)
        assertEquals(6L, allowed.remainingMinutes)
        assertTrue(allowed.shouldRemindBreak)

        // 2. Exhausted lease under STRICT -> blocked (never resets to 0!)
        val exhaustedLease = validLeaseQuota.copy(localConsumedMinutes = 10L, consumedMinutes = 30L)
        val strictBlocked = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = exhaustedLease,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2
        )
        assertTrue(strictBlocked.isBlocked)
        assertEquals(BlockReason.OFFLINE_QUOTA_EXHAUSTED, strictBlocked.reason)
        assertEquals(0L, strictBlocked.remainingMinutes)

        // 3. Exhausted lease under FLEXIBLE -> capped at remaining daily limit (15 min), never 45!
        val flexAllowed = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = exhaustedLease,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.FLEXIBLE,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2
        )
        assertFalse(flexAllowed.isBlocked)
        assertEquals(15L, flexAllowed.remainingMinutes)

        // 4. Exhausted daily pool -> even FLEXIBLE blocks
        val dailyExhausted = exhaustedLease.copy(consumedMinutes = 45L)
        val flexBlocked = OfflineEnforcementEngine.evaluate(
            packageId = policy.packageId,
            policy = policy,
            cachedQuota = dailyExhausted,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.FLEXIBLE,
            nowEpochMs = now,
            nowMinuteOfDay = 720,
            dayBitIndex = 2
        )
        assertTrue(flexBlocked.isBlocked)
        assertEquals(BlockReason.DAILY_LIMIT, flexBlocked.reason)

        // 5. Fair reservation math never exceeds remaining shared pool
        assertEquals(5L, OfflineEnforcementEngine.computeReservationMinutes(45L, 35L, 2))
        assertEquals(0L, OfflineEnforcementEngine.computeReservationMinutes(45L, 45L, 3))
    }

    @Test
    fun offlineEnforcementEngine_handlesWhitelistBlacklistFocusScheduleAndLimits() {
        val now = 1_700_000_000_000L

        val whitelist = AppPolicy(
            packageId = "com.android.dialer",
            listType = PolicyListType.ALWAYS_ALLOWED.name,
            enabled = true
        )
        assertFalse(
            OfflineEnforcementEngine.evaluate(
                whitelist.packageId, whitelist, null, null, false, OfflinePolicy.STRICT, now, 100, 1
            ).isBlocked
        )

        val blacklist = AppPolicy(
            packageId = "com.bad.app",
            listType = PolicyListType.ALWAYS_BLOCKED.name,
            enabled = true
        )
        assertEquals(
            BlockReason.BLACKLIST,
            OfflineEnforcementEngine.evaluate(
                blacklist.packageId, blacklist, null, null, false, OfflinePolicy.FLEXIBLE, now, 100, 1
            ).reason
        )

        val focus = FocusSession(
            id = "f1",
            status = FocusSessionStatus.ACTIVE.name,
            blockedPackages = listOf("com.tiktok.app"),
            allowedEssentials = listOf("com.android.dialer"),
            strictMode = true
        )
        assertEquals(
            BlockReason.FOCUS_MODE,
            OfflineEnforcementEngine.evaluate(
                "com.tiktok.app", null, null, focus, false, OfflinePolicy.STRICT, now, 600, 3
            ).reason
        )

        val overnightSchedule = AppPolicy(
            packageId = "com.reddit.app",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 60L,
            sharedQuota = false,
            scheduleStartMin = 22 * 60L,
            scheduleEndMin = 6 * 60L,
            scheduleDaysMask = 127L,
            enabled = true
        )
        assertFalse(
            OfflineEnforcementEngine.evaluate(
                overnightSchedule.packageId, overnightSchedule, null, null, false, OfflinePolicy.STRICT, now, 23 * 60, 2
            ).isBlocked
        )
        assertEquals(
            BlockReason.SCHEDULE,
            OfflineEnforcementEngine.evaluate(
                overnightSchedule.packageId, overnightSchedule, null, null, false, OfflinePolicy.STRICT, now, 12 * 60, 2
            ).reason
        )

        val weeklyLaunchCooldown = AppPolicy(
            packageId = "com.games.app",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 60L,
            weeklyLimitMinutes = 120L,
            maxLaunchesPerDay = 3L,
            minCooldownMinutes = 15L,
            sharedQuota = false,
            enabled = true
        )
        assertEquals(
            BlockReason.LAUNCH_LIMIT,
            OfflineEnforcementEngine.evaluate(
                weeklyLaunchCooldown.packageId, weeklyLaunchCooldown, null, null, true, OfflinePolicy.STRICT, now, 600, 2,
                todayLaunches = 3L
            ).reason
        )
        assertEquals(
            BlockReason.COOLDOWN,
            OfflineEnforcementEngine.evaluate(
                weeklyLaunchCooldown.packageId, weeklyLaunchCooldown, null, null, true, OfflinePolicy.STRICT, now, 600, 2,
                minutesSinceLastLaunch = 5L
            ).reason
        )
        assertEquals(
            BlockReason.WEEKLY_LIMIT,
            OfflineEnforcementEngine.evaluate(
                weeklyLaunchCooldown.packageId, weeklyLaunchCooldown, null, null, true, OfflinePolicy.STRICT, now, 600, 2,
                weeklyConsumedMinutes = 125L
            ).reason
        )
    }

    @Test
    fun zeroMinuteLimit_blocksImmediatelyOnlineAndOffline() {
        val now = 1_700_000_000_000L
        val zeroLimitPolicy = AppPolicy(
            packageId = "com.instagram.android",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 0L,
            weeklyLimitMinutes = 0L,
            sharedQuota = true,
            enabled = true
        )
        val onlineRes = OfflineEnforcementEngine.evaluate(
            packageId = zeroLimitPolicy.packageId,
            policy = zeroLimitPolicy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.FLEXIBLE,
            nowEpochMs = now,
            nowMinuteOfDay = 600,
            dayBitIndex = 2
        )
        assertTrue(onlineRes.isBlocked)
        assertEquals(BlockReason.DAILY_LIMIT, onlineRes.reason)
        assertEquals(0L, onlineRes.remainingMinutes)

        val offlineRes = OfflineEnforcementEngine.evaluate(
            packageId = zeroLimitPolicy.packageId,
            policy = zeroLimitPolicy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = now,
            nowMinuteOfDay = 600,
            dayBitIndex = 2
        )
        assertTrue(offlineRes.isBlocked)
        assertEquals(BlockReason.DAILY_LIMIT, offlineRes.reason)
        assertEquals(0L, offlineRes.remainingMinutes)
    }

    @Test
    fun migration3To4_preservesExistingRowsAndAddsGovernanceTables(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v3_v4.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE cached_policies (
                policyId TEXT NOT NULL PRIMARY KEY, packageId TEXT NOT NULL, appLabel TEXT NOT NULL,
                category TEXT NOT NULL, listType TEXT NOT NULL, dailyLimitMinutes INTEGER NOT NULL,
                weeklyLimitMinutes INTEGER NOT NULL, sharedQuota INTEGER NOT NULL,
                maxLaunchesPerDay INTEGER NOT NULL, minCooldownMinutes INTEGER NOT NULL,
                breakIntervalMinutes INTEGER NOT NULL, breakDurationMinutes INTEGER NOT NULL,
                scheduleStartMin INTEGER NOT NULL, scheduleEndMin INTEGER NOT NULL,
                scheduleDaysMask INTEGER NOT NULL, holidayExempt INTEGER NOT NULL,
                strictLocked INTEGER NOT NULL, enabled INTEGER NOT NULL, version INTEGER NOT NULL,
                updatedAtEpochMs INTEGER NOT NULL, syncStatus TEXT NOT NULL, localModifiedAtMs INTEGER NOT NULL,
                targetDeviceIdsCsv TEXT NOT NULL, targetGroupId TEXT NOT NULL,
                updatedByDeviceId TEXT NOT NULL, mutationId TEXT NOT NULL,
                isDeleted INTEGER NOT NULL, clientUpdatedAtEpochMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO cached_policies VALUES (
                'pol_v3', 'com.instagram.android', 'Instagram', 'SOCIAL', 'LIMITED',
                30, 210, 1, 5, 5, 20, 5, 0, 1439, 127, 0, 0, 1, 4, 1700000000000,
                'SYNCED', 0, '', '', 'dev_1', 'mut_1', 0, 1700000000000
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE TABLE cached_quotas (quotaKey TEXT NOT NULL PRIMARY KEY, dateKey TEXT NOT NULL, packageId TEXT NOT NULL, consumedMinutes INTEGER NOT NULL, reservedMinutes INTEGER NOT NULL, consumedLaunches INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, reservedExpiryEpochMs INTEGER NOT NULL, localConsumedMinutes INTEGER NOT NULL, deviceId TEXT NOT NULL)")
        sqlite.execSQL("CREATE TABLE pending_usage_events (idempotencyKey TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, deviceId TEXT NOT NULL, packageId TEXT NOT NULL, dateKey TEXT NOT NULL, durationSeconds INTEGER NOT NULL, monotonicElapsedMs INTEGER NOT NULL, launchCount INTEGER NOT NULL, hourOfDay INTEGER NOT NULL, createdAtEpochMs INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE local_tamper_events (localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, eventType TEXT NOT NULL, deviceId TEXT NOT NULL, detail TEXT NOT NULL, severity TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, synced INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE cached_focus_sessions (sessionId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, durationMinutes INTEGER NOT NULL, remainingSeconds INTEGER NOT NULL, status TEXT NOT NULL, blockedPackagesCsv TEXT NOT NULL, allowedEssentialsCsv TEXT NOT NULL, strictMode INTEGER NOT NULL, crossDevice INTEGER NOT NULL, participatingDeviceIdsCsv TEXT NOT NULL, startedAtEpochMs INTEGER NOT NULL, endsAtEpochMs INTEGER NOT NULL, pendingSync INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE pending_override_logs (localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, packageId TEXT NOT NULL, durationMinutes INTEGER NOT NULL, reason TEXT NOT NULL, deviceId TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, synced INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE local_usage_snapshots (dateKey TEXT NOT NULL PRIMARY KEY, totalMinutes INTEGER NOT NULL, perAppMinutesJson TEXT NOT NULL, hourlyMinutesCsv TEXT NOT NULL, breakAdherencePct INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE sync_metadata (key TEXT NOT NULL PRIMARY KEY, lastSuccessfulSyncEpochMs INTEGER NOT NULL, lastSyncError TEXT, lastPolicyVersion INTEGER NOT NULL)")
        sqlite.version = 3
        sqlite.close()

        val roomDb = Room.databaseBuilder(context, FocusSyncDatabase::class.java, dbName)
            .addMigrations(FocusSyncDatabase.MIGRATION_3_4, FocusSyncDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()

        assertEquals("Instagram", roomDb.policyDao().getById("pol_v3")?.appLabel)
        assertEquals(0, roomDb.timeRequestDao().observeAll().first().size)
        assertEquals(0, roomDb.timeLedgerDao().getAll().size)
        assertEquals(0, roomDb.ruleProfileDao().getAll().size)

        roomDb.healthAlertStateDao().upsert(
            com.example.data.local.HealthAlertStateEntity("dev_1", "k1", 100L, "WARNING")
        )
        assertEquals("k1", roomDb.healthAlertStateDao().getByDevice("dev_1")?.lastAlertKey)

        // Verify v4 -> v5 external time management tables migrated cleanly
        assertEquals(0, roomDb.externalSourceDao().getAll().size)
        assertEquals(0, roomDb.externalRuleDao().getAll().size)
        roomDb.externalSourceDao().upsert(
            com.example.externaltime.ExternalSourceEntity(
                sourceId = "saf_file_default",
                sourceType = com.example.externaltime.ExternalSourceType.SAF_FILE.name,
                displayName = "SAF"
            )
        )
        assertEquals(1, roomDb.externalSourceDao().getAll().size)

        roomDb.close()
        context.deleteDatabase(dbName)
    }
}
