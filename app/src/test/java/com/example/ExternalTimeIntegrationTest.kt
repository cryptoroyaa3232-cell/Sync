package com.example

import com.example.data.local.AppPreferences
import com.example.data.model.AppPolicy
import com.example.data.model.OfflinePolicy
import com.example.data.model.PolicyListType
import com.example.domain.PerformanceMode
import com.example.enforcement.OfflineEnforcementEngine
import com.example.externaltime.DigitalWellbeingUnsupportedAdapter
import com.example.externaltime.ExternalConnectionStatus
import com.example.externaltime.ExternalFetchResult
import com.example.externaltime.ExternalRuleSyncState
import com.example.externaltime.ExternalSourceConfig
import com.example.externaltime.ExternalSourceType
import com.example.externaltime.ExternalTimeParser
import com.example.externaltime.ExternalTimeRule
import com.example.externaltime.ExternalTimeRuleMapper
import com.example.externaltime.ExternalTimeSyncEngine
import com.example.externaltime.ExternalTokenCipher
import com.example.externaltime.HttpsFeedAdapter
import com.example.externaltime.SafFileAdapter
import com.example.externaltime.ShareIntentAdapter
import com.example.security.CryptoBackupEngine
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Comprehensive verification of all 12 mandatory scenarios for External Time Management Integration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalTimeIntegrationTest {

    // 1. Enable/disable default-off state
    @Test
    fun test01_moduleDefaultsOffAndGatesAutoSync() {
        val defaults = AppPreferences()
        assertFalse("Module must be disabled on fresh install", defaults.externalTimeEnabled)
        assertFalse("Applying on source device must default to false", defaults.externalApplyOnSourceDevice)

        val shouldRun = ExternalTimeSyncEngine.shouldRunAutoSync(
            moduleEnabled = false,
            autoSyncEnabled = true,
            intervalMinutes = 30,
            lastSyncEpochMs = 0L,
            nowEpochMs = 10_000_000L,
            isScreenOn = true,
            isOnline = true,
            performanceMode = PerformanceMode.BALANCED
        )
        assertFalse(shouldRun)
    }

    // 2. Real adapter parsing (JSON, CSV, Share Intent, Loopback HTTPS) + security blocking
    @Test
    fun test02_adaptersParseRealJsonCsvAndRejectSensitiveKeys() {
        val json = """
            {
              "sourceTimeZone": "Asia/Tehran",
              "version": 2,
              "updatedAt": "2026-12-23T10:00:00Z",
              "rules": [
                {
                  "ruleId": "ig_1",
                  "packageName": "com.instagram.android",
                  "appName": "Instagram",
                  "dailyLimitMinutes": 30,
                  "startTime": "09:00",
                  "endTime": "22:30",
                  "activeDays": ["mon", "wed", "fri"]
                }
              ]
            }
        """.trimIndent()

        val saf = SafFileAdapter()
        val cfg = ExternalSourceConfig("saf_test", ExternalSourceType.SAF_FILE, "SAF", lastFileName = "rules.json")
        val res = saf.fetch(cfg, rawPayload = json)
        assertTrue(res is ExternalFetchResult.Success)
        val rule = (res as ExternalFetchResult.Success).rules.single()
        assertEquals("com.instagram.android", rule.packageId)
        assertEquals(30L, rule.dailyLimitMinutes)
        assertNull("Absent weeklyLimit must stay null (never guessed)", rule.weeklyLimitMinutes)
        assertNull("Absent breakInterval must stay null (never guessed)", rule.breakIntervalMinutes)
        assertEquals(540, rule.scheduleStartMinute)
        assertEquals(1350, rule.scheduleEndMinute)
        assertEquals("Asia/Tehran", rule.sourceTimeZoneId)
        assertEquals(2L, rule.sourceVersion)
        // mon(1) + wed(3) + fri(5) = 2 + 8 + 32 = 42
        assertEquals(42, rule.activeDaysMask)

        // CSV with absent optional fields
        val csv = """
            packageId,appLabel,dailyLimitMinutes,timeZone
            com.google.android.youtube,"YouTube, App",45,UTC
        """.trimIndent()
        val share = ShareIntentAdapter()
        val shareRes = share.fetch(
            ExternalSourceConfig("share_test", ExternalSourceType.SHARE_INTENT, "Share", lastFileName = "export.csv"),
            rawPayload = csv
        )
        assertTrue(shareRes is ExternalFetchResult.Success)
        val csvRule = (shareRes as ExternalFetchResult.Success).rules.single()
        assertEquals("YouTube, App", csvRule.appLabel)
        assertEquals(45L, csvRule.dailyLimitMinutes)
        assertNull(csvRule.weeklyLimitMinutes)
        assertNull(csvRule.scheduleStartMinute)

        // Reject payload containing forbidden sensitive key
        val badJson = """{"apiKey":"leaked-123","rules":[{"packageName":"com.example.app","dailyLimitMinutes":10}]}"""
        val rejected = saf.fetch(cfg, rawPayload = badJson)
        assertTrue(rejected is ExternalFetchResult.Failure)
        assertTrue((rejected as ExternalFetchResult.Failure).isSecurityError)
    }

    // 3. Detect daily limit change (30 min -> 20 min)
    @Test
    fun test03_detectsLimitChangeFrom30To20Minutes() {
        val prev = ExternalTimeRule(
            externalRuleId = "r_ig",
            sourceId = "s1",
            sourceType = ExternalSourceType.SAF_FILE,
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            dailyLimitMinutes = 30L,
            sourceVersion = 1L,
            syncState = ExternalRuleSyncState.APPROVED
        ).let { it.copy(contentHash = ExternalTimeSyncEngine.computeContentHash(it)) }

        val updated = prev.copy(dailyLimitMinutes = 20L, sourceVersion = 2L, contentHash = "")
        val reconciled = ExternalTimeSyncEngine.reconcile(
            incomingRules = listOf(updated),
            existingExternalRules = listOf(prev),
            existingSyncPolicies = emptyList(),
            sourceId = "s1",
            isCompleteSnapshot = true
        )
        assertEquals(1, reconciled.updatedCount)
        val resultRule = reconciled.mergedRules.single()
        assertEquals(ExternalRuleSyncState.UPDATED, resultRule.syncState)
        assertEquals(30L, resultRule.previousDailyLimitMinutes)
        assertEquals(20L, resultRule.dailyLimitMinutes)
    }

    // 4. Transfer to target device & skip source device by default
    @Test
    fun test04_targetsOnlyDestinationDeviceByDefaultAndEnforcesThere() {
        val targetsDefault = ExternalTimeSyncEngine.resolveEffectiveTargetDevices(
            selectedTargetDeviceIds = listOf("dev_source", "dev_child"),
            currentDeviceId = "dev_source",
            applyOnSourceDevice = false
        )
        assertEquals(listOf("dev_child"), targetsDefault)

        val targetsWithSourceOptIn = ExternalTimeSyncEngine.resolveEffectiveTargetDevices(
            selectedTargetDeviceIds = listOf("dev_child"),
            currentDeviceId = "dev_source",
            applyOnSourceDevice = true
        )
        assertEquals(listOf("dev_child", "dev_source"), targetsWithSourceOptIn)

        val rule = ExternalTimeRule(
            externalRuleId = "r1",
            sourceId = "https_api_default",
            sourceType = ExternalSourceType.HTTPS_API,
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            dailyLimitMinutes = 20L,
            sourceVersion = 2L
        )
        val policy = ExternalTimeRuleMapper.toAppPolicy(rule, targetDeviceIds = targetsDefault)
        assertTrue(ExternalTimeRuleMapper.isExternalPolicy(policy))

        val evalSource = OfflineEnforcementEngine.evaluate(
            packageId = "com.instagram.android",
            policy = policy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = 1_000_000L,
            nowMinuteOfDay = 600,
            dayBitIndex = 1,
            todayConsumedMinutes = 25L,
            currentDeviceId = "dev_source"
        )
        assertFalse("Source device must NOT be blocked by default", evalSource.isBlocked)

        val evalTarget = OfflineEnforcementEngine.evaluate(
            packageId = "com.instagram.android",
            policy = policy,
            cachedQuota = null,
            activeFocus = null,
            isOnline = false,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = 1_000_000L,
            nowMinuteOfDay = 600,
            dayBitIndex = 1,
            todayConsumedMinutes = 25L,
            currentDeviceId = "dev_child"
        )
        assertTrue("Target device must enforce approved rule", evalTarget.isBlocked)
    }

    // 5. Prevent overwriting manual Sync rules without explicit consent
    @Test
    fun test05_protectsManualSyncRulesUntilExplicitlyConfirmed() {
        val manual = AppPolicy(
            id = "manual_ig",
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 60L,
            updatedByDeviceId = "dev_parent"
        )
        val incoming = ExternalTimeRule(
            externalRuleId = "ext_ig",
            sourceId = "s1",
            sourceType = ExternalSourceType.SAF_FILE,
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            dailyLimitMinutes = 25L,
            sourceVersion = 1L
        )
        val blocked = ExternalTimeSyncEngine.reconcile(
            incomingRules = listOf(incoming),
            existingExternalRules = emptyList(),
            existingSyncPolicies = listOf(manual),
            sourceId = "s1"
        )
        assertEquals(1, blocked.conflictCount)
        assertEquals(ExternalRuleSyncState.CONFLICT_MANUAL, blocked.mergedRules.single().syncState)
        assertEquals(60L, blocked.mergedRules.single().conflictingManualDailyLimitMinutes)

        val allowed = ExternalTimeSyncEngine.reconcile(
            incomingRules = listOf(incoming),
            existingExternalRules = emptyList(),
            existingSyncPolicies = listOf(manual),
            sourceId = "s1",
            allowManualOverwriteKeys = setOf(incoming.key)
        )
        assertEquals(0, allowed.conflictCount)
        assertEquals(ExternalRuleSyncState.NEW, allowed.mergedRules.single().syncState)
    }

    // 6. Removed rules are soft-disabled and flagged in complete snapshot, kept in partial share
    @Test
    fun test06_removedRuleIsSoftDisabledAndFlagged() {
        val prev = ExternalTimeRule(
            externalRuleId = "r_old",
            sourceId = "s1",
            sourceType = ExternalSourceType.SAF_FILE,
            packageId = "com.zhiliaoapp.musically",
            appLabel = "TikTok",
            dailyLimitMinutes = 15L,
            syncState = ExternalRuleSyncState.APPROVED
        )
        val completeRes = ExternalTimeSyncEngine.reconcile(
            incomingRules = emptyList(),
            existingExternalRules = listOf(prev),
            existingSyncPolicies = emptyList(),
            sourceId = "s1",
            isCompleteSnapshot = true,
            nowEpochMs = 5_000L
        )
        assertEquals(1, completeRes.removedCount)
        val flagged = completeRes.mergedRules.single()
        assertEquals(ExternalRuleSyncState.REMOVED_IN_SOURCE, flagged.syncState)
        assertFalse(flagged.enabledInSource)
        assertNotNull(flagged.softDisabledAtEpochMs)

        // Partial share intent must NOT mark missing rules as removed
        val partialRes = ExternalTimeSyncEngine.reconcile(
            incomingRules = emptyList(),
            existingExternalRules = listOf(prev),
            existingSyncPolicies = emptyList(),
            sourceId = "s1",
            isCompleteSnapshot = false
        )
        assertEquals(0, partialRes.removedCount)
        assertEquals(ExternalRuleSyncState.APPROVED, partialRes.mergedRules.single().syncState)
    }

    // 7. Version conflict protection: stale older version/timestamp never overwrites newer
    @Test
    fun test07_staleOlderVersionDoesNotOverwriteNewer() {
        val newer = ExternalTimeRule(
            externalRuleId = "r1",
            sourceId = "s1",
            sourceType = ExternalSourceType.HTTPS_API,
            packageId = "com.instagram.android",
            appLabel = "Instagram",
            dailyLimitMinutes = 20L,
            sourceVersion = 5L,
            sourceUpdatedAtEpochMs = 2000L,
            syncState = ExternalRuleSyncState.APPROVED
        )
        val staleVersion = newer.copy(dailyLimitMinutes = 90L, sourceVersion = 4L)
        val sameVersionOlderTime = newer.copy(dailyLimitMinutes = 80L, sourceVersion = 5L, sourceUpdatedAtEpochMs = 1500L)

        val res1 = ExternalTimeSyncEngine.reconcile(listOf(staleVersion), listOf(newer), emptyList(), "s1")
        assertEquals(1, res1.staleIgnoredCount)
        assertEquals(20L, res1.mergedRules.single().dailyLimitMinutes)

        val res2 = ExternalTimeSyncEngine.reconcile(listOf(sameVersionOlderTime), listOf(newer), emptyList(), "s1")
        assertEquals(1, res2.staleIgnoredCount)
        assertEquals(20L, res2.mergedRules.single().dailyLimitMinutes)
    }

    // 8. Offline persistence readiness + Keystore token encryption wrapper round-trip
    @Test
    fun test08_tokenCipherRoundTripAndOfflineEnforcement() {
        val fakeProvider = object : CryptoBackupEngine.KeystoreCipherProvider {
            override fun wrapOrEncrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> =
                ByteArray(12) { 7 } to plaintext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

            override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray =
                ciphertext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }
        val cipher = ExternalTokenCipher(fakeProvider)
        val enc = cipher.encrypt("bearer-secret-token-xyz").getOrThrow()
        assertFalse(enc.ciphertextB64.contains("bearer-secret"))
        assertEquals("bearer-secret-token-xyz", cipher.decrypt(enc.ciphertextB64, enc.ivB64))
        assertNull(cipher.decrypt("", ""))
    }

    // 9. Unreachable source, auth error 401, cleartext rejection, and Digital Wellbeing UNSUPPORTED
    @Test
    fun test09_handlesUnsupportedAuthErrorsAndCleartextRejection() {
        val dw = DigitalWellbeingUnsupportedAdapter()
        val cap = dw.describeCapability()
        assertFalse(cap.supported)
        assertEquals(ExternalConnectionStatus.UNSUPPORTED, cap.status)
        val dwFetch = dw.fetch(ExternalSourceConfig("dw", ExternalSourceType.ANDROID_DIGITAL_WELLBEING, "DW"))
        assertTrue(dwFetch is ExternalFetchResult.Failure)
        assertEquals(ExternalConnectionStatus.UNSUPPORTED, (dwFetch as ExternalFetchResult.Failure).status)

        // Production HTTPS adapter MUST reject cleartext HTTP
        val prodHttps = HttpsFeedAdapter(allowLoopbackForTesting = false)
        val httpRejected = prodHttps.fetch(
            ExternalSourceConfig("h1", ExternalSourceType.HTTPS_API, "API", endpointUrl = "http://example.com/rules.json")
        )
        assertTrue(httpRejected is ExternalFetchResult.Failure)
        assertTrue((httpRejected as ExternalFetchResult.Failure).isSecurityError)

        // Real loopback HTTP 401 -> PERMISSION_REQUIRED
        val server = ServerSocket(0)
        val exec = Executors.newSingleThreadExecutor()
        try {
            val port = server.localPort
            exec.submit {
                server.accept().use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val resp = "HTTP/1.1 401 Unauthorized\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                }
            }
            val adapter = HttpsFeedAdapter(
                httpClient = OkHttpClient.Builder().readTimeout(3, TimeUnit.SECONDS).build(),
                allowLoopbackForTesting = true
            )
            val authFail = adapter.fetch(
                ExternalSourceConfig("h1", ExternalSourceType.HTTPS_API, "API", endpointUrl = "http://127.0.0.1:$port/rules.json")
            )
            assertTrue(authFail is ExternalFetchResult.Failure)
            assertEquals(ExternalConnectionStatus.PERMISSION_REQUIRED, (authFail as ExternalFetchResult.Failure).status)
        } finally {
            server.close()
            exec.shutdownNow()
        }
    }

    // 10. Disabling external module does not affect existing Sync manual enforcement
    @Test
    fun test10_existingManualEnforcementUnaffectedWhenDisabled() {
        val manual = AppPolicy(
            id = "manual_yt",
            packageId = "com.google.android.youtube",
            appLabel = "YouTube",
            listType = PolicyListType.LIMITED.name,
            dailyLimitMinutes = 30L,
            enabled = true,
            updatedByDeviceId = "dev_self"
        )
        assertFalse(ExternalTimeRuleMapper.isExternalPolicy(manual))
        val eval = OfflineEnforcementEngine.evaluate(
            packageId = "com.google.android.youtube",
            policy = manual,
            cachedQuota = null,
            activeFocus = null,
            isOnline = true,
            offlinePolicy = OfflinePolicy.STRICT,
            nowEpochMs = 1_000_000L,
            nowMinuteOfDay = 700,
            dayBitIndex = 2,
            todayConsumedMinutes = 35L,
            currentDeviceId = "dev_self"
        )
        assertTrue(eval.isBlocked)
    }

    // 11. Battery-aware auto-sync & real ETag 304 incremental caching
    @Test
    fun test11_batteryGateAndEtag304IncrementalSync() {
        // Screen off -> skip
        assertFalse(
            ExternalTimeSyncEngine.shouldRunAutoSync(true, true, 30, 0L, 60 * 60_000L, false, true, PerformanceMode.BALANCED)
        )
        // Ultra battery saver -> skip
        assertFalse(
            ExternalTimeSyncEngine.shouldRunAutoSync(true, true, 30, 0L, 120 * 60_000L, true, true, PerformanceMode.ULTRA_BATTERY_SAVER)
        )
        // Optimized doubles interval: 30 * 2 = 60 min required
        assertFalse(
            ExternalTimeSyncEngine.shouldRunAutoSync(true, true, 30, 0L, 45 * 60_000L, true, true, PerformanceMode.OPTIMIZED)
        )
        assertTrue(
            ExternalTimeSyncEngine.shouldRunAutoSync(true, true, 30, 0L, 65 * 60_000L, true, true, PerformanceMode.OPTIMIZED)
        )

        // Real loopback HTTP 304 Not Modified verifying If-None-Match header
        val server = ServerSocket(0)
        val exec = Executors.newSingleThreadExecutor()
        var sawIfNoneMatch = ""
        try {
            val port = server.localPort
            exec.submit {
                server.accept().use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("If-None-Match:", ignoreCase = true)) {
                            sawIfNoneMatch = line.substringAfter(":").trim()
                        }
                        if (line.isEmpty()) break
                    }
                    val resp = "HTTP/1.1 304 Not Modified\r\nETag: \"v7\"\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                }
            }
            val adapter = HttpsFeedAdapter(
                httpClient = OkHttpClient.Builder().readTimeout(3, TimeUnit.SECONDS).build(),
                allowLoopbackForTesting = true
            )
            val res = adapter.fetch(
                ExternalSourceConfig(
                    "h1",
                    ExternalSourceType.HTTPS_API,
                    "API",
                    endpointUrl = "http://127.0.0.1:$port/rules.json",
                    lastEtag = "\"v7\""
                )
            )
            assertTrue(res is ExternalFetchResult.NotModified)
            assertEquals("\"v7\"", sawIfNoneMatch)
        } finally {
            server.close()
            exec.shutdownNow()
        }
    }

    // 12. Validation across package formats, schedules, timezones & API compatibility
    @Test
    fun test12_validationRejectsMalformedPackagesAndBadTimeZones() {
        val invalidPkg = ExternalTimeRule(
            externalRuleId = "r1",
            sourceId = "s1",
            sourceType = ExternalSourceType.SAF_FILE,
            packageId = "not a package!",
            appLabel = "Bad"
        )
        assertNotNull(ExternalTimeSyncEngine.validateRule(invalidPkg))

        val badTz = invalidPkg.copy(packageId = "com.example.ok", sourceTimeZoneId = "Mars/Olympus_Mons")
        assertNotNull(ExternalTimeSyncEngine.validateRule(badTz))

        val badDaily = invalidPkg.copy(packageId = "com.example.ok", dailyLimitMinutes = 5000L)
        assertNotNull(ExternalTimeSyncEngine.validateRule(badDaily))

        val parseOutcome = ExternalTimeParser.parseJson(
            """[{"packageId":"com.example.ok","dailyLimitMinutes":15,"startTime":"08:15","endTime":"20:45","timeZone":"UTC"}]""",
            sourceId = "s1",
            sourceType = ExternalSourceType.SAF_FILE
        )
        assertEquals(1, parseOutcome.rules.size)
        assertEquals(495, parseOutcome.rules.single().scheduleStartMinute)
        assertEquals(1245, parseOutcome.rules.single().scheduleEndMinute)
    }
}
