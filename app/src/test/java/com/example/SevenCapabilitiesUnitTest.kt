package com.example

import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupSection
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.HealthSeverity
import com.example.data.model.LedgerEventType
import com.example.data.model.PermissionStatuses
import com.example.data.model.PolicyListType
import com.example.data.model.ProfileApplyMode
import com.example.data.model.RuleProfilePolicySnapshot
import com.example.data.model.SyncFreshnessState
import com.example.data.model.TimeRequestStatus
import com.example.domain.CalendarAggregator
import com.example.domain.HealthMonitorEngine
import com.example.domain.ProfileDiffEngine
import com.example.domain.TimeGovernanceEngine
import com.example.security.CryptoBackupEngine
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SevenCapabilitiesUnitTest {

    // -----------------------------------------------------------------------
    // 1 & 2. Extra Time Requests + Immutable Ledger
    // -----------------------------------------------------------------------

    @Test
    fun timeGovernance_validatesRangeAndCapAt120() {
        assertEquals(listOf(10L, 15L, 30L), TimeGovernanceEngine.PRESET_MINUTES)
        assertTrue(TimeGovernanceEngine.validateRequestInput(1L, "Homework") is TimeGovernanceEngine.RequestValidation.Valid)
        assertTrue(TimeGovernanceEngine.validateRequestInput(120L, "") is TimeGovernanceEngine.RequestValidation.Valid)
        assertTrue(TimeGovernanceEngine.validateRequestInput(0L, "Bad") is TimeGovernanceEngine.RequestValidation.Invalid)
        assertTrue(TimeGovernanceEngine.validateRequestInput(121L, "Over cap") is TimeGovernanceEngine.RequestValidation.Invalid)
        assertTrue(TimeGovernanceEngine.validateRequestInput(15L, "a".repeat(250)) is TimeGovernanceEngine.RequestValidation.Invalid)
    }

    @Test
    fun timeGovernance_enforcesRoleIdempotencyExpiryAndAtomicLedger() {
        val now = 1_700_000_000_000L
        val req = TimeGovernanceEngine.buildNewRequest(
            id = "req_1",
            householdId = "hh_1",
            requesterUid = "child_uid",
            requesterDeviceId = "dev_child",
            requesterDeviceName = "Kid Phone",
            requestedMinutes = 30L,
            reason = "Math video",
            nowEpochMs = now
        ).getOrThrow()

        // Member cannot self-approve
        val memberAttempt = TimeGovernanceEngine.decideRequest(
            request = req,
            approve = true,
            actorUid = "child_uid",
            actorRole = DeviceRole.MEMBER.name,
            actorDeviceId = "dev_child",
            actorDeviceName = "Kid Phone",
            currentSharedBalanceMinutes = 60L,
            processedTransactionKeys = emptySet(),
            decisionNote = "self",
            nowEpochMs = now + 1000L,
            transactionId = "tx_1"
        )
        assertTrue(memberAttempt is TimeGovernanceEngine.DecisionOutcome.Rejected)
        assertEquals("UNAUTHORIZED", (memberAttempt as TimeGovernanceEngine.DecisionOutcome.Rejected).code)

        // Manager approval succeeds and emits exact ledger entry
        val approved = TimeGovernanceEngine.decideRequest(
            request = req,
            approve = true,
            actorUid = "parent_uid",
            actorRole = DeviceRole.MANAGER.name,
            actorDeviceId = "dev_parent",
            actorDeviceName = "Parent Phone",
            currentSharedBalanceMinutes = 60L,
            processedTransactionKeys = emptySet(),
            decisionNote = "Approved for homework",
            nowEpochMs = now + 2000L,
            transactionId = "tx_2"
        )
        assertTrue(approved is TimeGovernanceEngine.DecisionOutcome.Applied)
        val ok = approved as TimeGovernanceEngine.DecisionOutcome.Applied
        assertEquals(TimeRequestStatus.APPROVED.name, ok.updatedRequest.status)
        assertEquals(90L, ok.newSharedBalanceMinutes)
        assertEquals(60L, ok.ledgerEvent.previousBalanceMinutes)
        assertEquals(30L, ok.ledgerEvent.deltaMinutes)
        assertEquals(90L, ok.ledgerEvent.newBalanceMinutes)

        // Duplicate idempotency key rejected
        val replay = TimeGovernanceEngine.decideRequest(
            request = req,
            approve = true,
            actorUid = "parent_uid",
            actorRole = DeviceRole.MANAGER.name,
            actorDeviceId = "dev_parent",
            actorDeviceName = "Parent Phone",
            currentSharedBalanceMinutes = 90L,
            processedTransactionKeys = setOf(req.idempotencyKey),
            decisionNote = "Replay",
            nowEpochMs = now + 3000L,
            transactionId = "tx_3"
        )
        assertTrue(replay is TimeGovernanceEngine.DecisionOutcome.Rejected)
        assertEquals("DUPLICATE_TRANSACTION", (replay as TimeGovernanceEngine.DecisionOutcome.Rejected).code)

        // Expired request rejected
        val expiredAttempt = TimeGovernanceEngine.decideRequest(
            request = req,
            approve = true,
            actorUid = "parent_uid",
            actorRole = DeviceRole.MANAGER.name,
            actorDeviceId = "dev_parent",
            actorDeviceName = "Parent Phone",
            currentSharedBalanceMinutes = 90L,
            processedTransactionKeys = emptySet(),
            decisionNote = "Late",
            nowEpochMs = req.expiresAtEpochMs + 1000L,
            transactionId = "tx_4"
        )
        assertTrue(expiredAttempt is TimeGovernanceEngine.DecisionOutcome.Rejected)
        assertEquals("EXPIRED", (expiredAttempt as TimeGovernanceEngine.DecisionOutcome.Rejected).code)

        // Compensating correction never mutates original event
        val corr = TimeGovernanceEngine.buildCorrectionEvent(
            originalEvent = ok.ledgerEvent,
            actorUid = "parent_uid",
            actorRole = DeviceRole.PRIMARY.name,
            actorDeviceId = "dev_parent",
            actorDeviceName = "Parent Phone",
            currentBalanceMinutes = 90L,
            deltaMinutes = -15L,
            reason = "Manual correction",
            nowEpochMs = now + 5000L,
            transactionId = "tx_corr"
        ).getOrThrow()
        assertEquals(LedgerEventType.TIME_CORRECTION.name, corr.eventType)
        assertEquals(ok.ledgerEvent.id, corr.correctionOfEventId)
        assertEquals(75L, corr.newBalanceMinutes)
    }

    @Test
    fun ledger_filtersSearchesAndPaginatesByCursor() {
        val base = 1_700_000_000_000L
        val events = (1..5).map { i ->
            val req = TimeGovernanceEngine.buildNewRequest("r$i", "hh", "u", "d$i", "Phone $i", 10L, "Reason $i", nowEpochMs = base + i * 1000L).getOrThrow()
            (TimeGovernanceEngine.decideRequest(req, true, "m", DeviceRole.MANAGER.name, "dm", "Mom", 0L, emptySet(), "Grant $i", base + i * 1000L, "t$i") as TimeGovernanceEngine.DecisionOutcome.Applied).ledgerEvent
        }
        val page1 = TimeGovernanceEngine.filterAndPaginateLedger(events, TimeGovernanceEngine.LedgerFilter(), pageSize = 2)
        assertEquals(2, page1.items.size)
        assertTrue(page1.hasMore)
        assertNotNull(page1.nextCursorEpochMs)

        val page2 = TimeGovernanceEngine.filterAndPaginateLedger(events, TimeGovernanceEngine.LedgerFilter(), cursorEpochMs = page1.nextCursorEpochMs, pageSize = 2)
        assertEquals(2, page2.items.size)
        assertTrue(page2.items.all { it.eventEpochMs < page1.nextCursorEpochMs!! })

        val searched = TimeGovernanceEngine.filterAndPaginateLedger(events, TimeGovernanceEngine.LedgerFilter(searchQuery = "Grant 3"))
        assertEquals(1, searched.items.size)
    }

    // -----------------------------------------------------------------------
    // 4. Reusable Rule Profiles
    // -----------------------------------------------------------------------

    @Test
    fun profileDiffEngine_computesAccurateMergeAndReplaceDiffs() {
        val presets = ProfileDiffEngine.systemPresets(isFa = false, householdId = "hh_1")
        assertEquals(6, presets.size)
        val study = presets.first { it.id == "preset_study" }

        val current = listOf(
            AppPolicy(id = "p1", packageId = "com.instagram.android", appLabel = "Instagram", listType = PolicyListType.LIMITED.name, dailyLimitMinutes = 60L, enabled = true, version = 2L),
            AppPolicy(id = "p2", packageId = "com.reddit.app", appLabel = "Reddit", listType = PolicyListType.LIMITED.name, dailyLimitMinutes = 30L, enabled = true, version = 1L)
        )

        val mergeDiff = ProfileDiffEngine.computeDiff(current, study, ProfileApplyMode.MERGE)
        assertEquals(2, mergeDiff.addedCount) // TikTok + YouTube
        assertEquals(1, mergeDiff.modifiedCount) // Instagram
        assertEquals(0, mergeDiff.disabledCount) // Reddit kept in Merge

        val replaceDiff = ProfileDiffEngine.computeDiff(current, study, ProfileApplyMode.REPLACE)
        assertEquals(2, replaceDiff.addedCount)
        assertEquals(1, replaceDiff.modifiedCount)
        assertEquals(1, replaceDiff.disabledCount) // Reddit disabled in Replace

        val applied = ProfileDiffEngine.applyProfile(current, study, ProfileApplyMode.REPLACE, "dev_1", 1000L)
        val redditAfter = applied.first { it.packageId == "com.reddit.app" }
        assertFalse(redditAfter.enabled)
        assertEquals(2L, redditAfter.version)
        val igAfter = applied.first { it.packageId == "com.instagram.android" }
        assertEquals(3L, igAfter.version)

        val roundTrip = ProfileDiffEngine.parseSnapshots(
            ProfileDiffEngine.serializeSnapshots(listOf(RuleProfilePolicySnapshot("com.test.app", "Test", AppCategory.OTHER.name)))
        )
        assertEquals(1, roundTrip.size)
        assertEquals("com.test.app", roundTrip.first().packageId)
    }

    // -----------------------------------------------------------------------
    // 5. Device Health Center
    // -----------------------------------------------------------------------

    @Test
    fun healthMonitor_evaluatesSeverityFreshnessAndDeduplicatesAlerts() {
        val now = 1_700_000_000_000L
        assertEquals(SyncFreshnessState.FRESH, HealthMonitorEngine.evaluateFreshness(now - 60_000L, now))
        assertEquals(SyncFreshnessState.AGING, HealthMonitorEngine.evaluateFreshness(now - 10 * 60_000L, now))
        assertEquals(SyncFreshnessState.STALE, HealthMonitorEngine.evaluateFreshness(now - 30 * 60_000L, now))

        val critical = HealthMonitorEngine.evaluateLocalDevice(
            deviceId = "d1",
            deviceName = "Pixel",
            permissions = PermissionStatuses(usageAccess = false, accessibilityService = false),
            batteryPct = 10,
            isCharging = false,
            pendingQueueCount = 25,
            lastSyncEpochMs = now - 30 * 60_000L,
            lastSyncError = "timeout",
            accessibilityRunning = false,
            nowEpochMs = now
        )
        assertEquals(HealthSeverity.CRITICAL, critical.severity)
        assertTrue(critical.issues.any { it.code == "PERM_USAGE" })
        assertTrue(critical.issues.any { it.code == "LOW_BATTERY" })
        assertTrue(critical.issues.any { it.code == "QUEUE_BACKLOG" })

        val healthy = HealthMonitorEngine.evaluateLocalDevice(
            deviceId = "d1",
            deviceName = "Pixel",
            permissions = PermissionStatuses(true, true, true, true, true, true, true),
            batteryPct = 85,
            isCharging = true,
            pendingQueueCount = 0,
            lastSyncEpochMs = now - 10_000L,
            lastSyncError = null,
            accessibilityRunning = true,
            nowEpochMs = now
        )
        assertEquals(HealthSeverity.HEALTHY, healthy.severity)
        assertEquals(100, healthy.scorePct)

        // Alert deduplication
        assertTrue(HealthMonitorEngine.shouldEmitAlert("k1", null, 0L, now))
        assertFalse(HealthMonitorEngine.shouldEmitAlert("k1", "k1", now - 60_000L, now))
        assertTrue(HealthMonitorEngine.shouldEmitAlert("k2", "k1", now - 60_000L, now))
        assertTrue(HealthMonitorEngine.shouldEmitAlert("k1", "k1", now - 7L * 3_600_000L, now))

        val offlineDev = DeviceRecord(id = "d2", deviceName = "Tab", status = DeviceStatus.OFFLINE.name, lastSyncEpochMs = now - 2L * 3_600_000L)
        assertEquals(HealthSeverity.OFFLINE, HealthMonitorEngine.evaluateRemoteDevice(offlineDev, null, now).severity)
    }

    // -----------------------------------------------------------------------
    // 6. Visual Usage Calendar Heatmap
    // -----------------------------------------------------------------------

    @Test
    fun calendarAggregator_computes5TierIntensityAndSeparatesSharedMinutes() {
        val now = 1_700_000_000_000L
        val today = CalendarAggregator.formatDateKey(now)
        val yesterday = CalendarAggregator.formatDateKey(now - 86_400_000L)
        val inputs = listOf(
            CalendarAggregator.DayUsageInput(yesterday, totalDeviceMinutes = 120L, sharedAccountMinutes = 40L, launches = 10L),
            CalendarAggregator.DayUsageInput(today, totalDeviceMinutes = 240L, sharedAccountMinutes = 90L, launches = 25L, focusMinutes = 50L)
        )
        val summary = CalendarAggregator.buildTrailingHeatmap(inputs, days = 7, endEpochMs = now)
        assertEquals(7, summary.cells.size)
        assertEquals(2, summary.totalRecordedDays)
        assertEquals(360L, summary.totalDeviceMinutesSum)
        assertEquals(130L, summary.totalSharedMinutesSum)
        assertEquals(180L, summary.periodAverageMinutes)

        val todayCell = summary.cells.last()
        assertEquals(4, todayCell.intensityLevel)
        assertEquals(120L, todayCell.deltaVsPreviousDayMinutes)
        assertEquals(60L, todayCell.deltaVsPeriodAverageMinutes)
    }

    // -----------------------------------------------------------------------
    // 7. Dual-Mode AES-256-GCM Encrypted Backup & Restore
    // -----------------------------------------------------------------------

    @Test
    fun cryptoBackup_portableRoundTripRejectsWrongPasswordTamperAndStripsSecrets() {
        val payload = JSONObject()
            .put("rules", JSONArray().put(JSONObject().put("packageId", "com.youtube").put("dailyLimitMinutes", 45L).put("listType", "LIMITED").put("enabled", true)))
            .put("authToken", "SECRET_MUST_NEVER_BE_EXPORTED")
            .put("parentPinHash", "HASH_MUST_NEVER_BE_EXPORTED")
            .put("activeSession", "LIVE_SESSION_EXCLUDED")

        val weakRes = CryptoBackupEngine.encryptPortable(payload, "1234".toCharArray(), listOf(BackupSection.RULES), "2.0.0")
        assertTrue(weakRes.isFailure)

        val encrypted = CryptoBackupEngine.encryptPortable(
            rawPayload = payload,
            password = "StrongPassword!9".toCharArray(),
            includedSections = listOf(BackupSection.RULES),
            appVersion = "2.0.0",
            iterations = 20_000
        ).getOrThrow()

        // Plaintext secret never appears in ciphertext envelope
        assertFalse(encrypted.contains("SECRET_MUST_NEVER_BE_EXPORTED"))

        // Wrong password fails cleanly
        assertTrue(CryptoBackupEngine.decrypt(encrypted, "WrongPassword!9".toCharArray()).isFailure)

        // Tampered ciphertext fails GCM authentication
        val env = JSONObject(encrypted)
        val rawCt = env.getString("ciphertextB64")
        val flipped = rawCt.substring(0, rawCt.length - 2) + (if (rawCt.endsWith("AA")) "BB" else "AA")
        env.put("ciphertextB64", flipped)
        assertTrue(CryptoBackupEngine.decrypt(env.toString(), "StrongPassword!9".toCharArray()).isFailure)

        // Valid password decrypts AND confirms sensitive fields were stripped before encryption
        val decrypted = CryptoBackupEngine.decrypt(encrypted, "StrongPassword!9".toCharArray()).getOrThrow()
        assertFalse(decrypted.payload.has("authToken"))
        assertFalse(decrypted.payload.has("parentPinHash"))
        assertFalse(decrypted.payload.has("activeSession"))
        assertEquals(1, decrypted.payload.getJSONArray("rules").length())

        val diff = CryptoBackupEngine.computeDiff(decrypted, emptyList(), emptyList(), BackupRestoreMode.MERGE)
        assertEquals(1, diff.addedRules)
    }

    @Test
    fun cryptoBackup_localKeystoreProviderRoundTripWorks() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val fakeProvider = object : CryptoBackupEngine.KeystoreCipherProvider {
            override fun wrapOrEncrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.ENCRYPT_MODE, key)
                return c.iv to c.doFinal(plaintext)
            }
            override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                return c.doFinal(ciphertext)
            }
        }
        val payload = JSONObject().put("rules", JSONArray()).put("pairingSecret", "DROP_ME")
        val enc = CryptoBackupEngine.encryptLocalKeystore(
            rawPayload = payload,
            includedSections = listOf(BackupSection.RULES),
            appVersion = "2.0.0",
            provider = fakeProvider
        ).getOrThrow()
        val dec = CryptoBackupEngine.decrypt(enc, password = null, provider = fakeProvider).getOrThrow()
        assertFalse(dec.payload.has("pairingSecret"))
    }
}
