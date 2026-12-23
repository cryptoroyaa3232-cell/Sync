package com.example

import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.LocalFamilyConfig
import com.example.data.model.ActiveAppExtension
import com.example.data.model.DeviceMode
import com.example.data.model.ExtensionQuotaConfig
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.network.LanCrypto
import com.example.network.LanProtocol
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExtensionAndPersonalLanSyncTest {

    @Test
    fun mergeStates_sameWeekUsesMaxUsedCountsAndNeverDoubleSpends() {
        val week = "2026-W52"
        val day = "2026-12-23"
        val local = ExtensionQuotaState(
            weekKey = week,
            usedThisWeek = mapOf(
                ExtensionTier.MIN_5 to 3,
                ExtensionTier.MIN_10 to 1
            )
        )
        val remote = ExtensionQuotaState(
            weekKey = week,
            usedThisWeek = mapOf(
                ExtensionTier.MIN_5 to 2,
                ExtensionTier.MIN_10 to 2,
                ExtensionTier.HOUR_1 to 1
            )
        )

        val merged = ExtensionQuotaManager.mergeStates(local, remote, week, day)
        assertEquals(week, merged.weekKey)
        assertEquals(3, merged.usedCountFor(ExtensionTier.MIN_5, week))
        assertEquals(2, merged.usedCountFor(ExtensionTier.MIN_10, week))
        assertEquals(1, merged.usedCountFor(ExtensionTier.HOUR_1, week))
        assertEquals(0, merged.usedCountFor(ExtensionTier.MIN_30, week))
    }

    @Test
    fun mergeStates_newWeekResetsPreviousWeekCounters() {
        val oldWeek = "2026-W51"
        val newWeek = "2026-W52"
        val day = "2026-12-23"
        val local = ExtensionQuotaState(
            weekKey = oldWeek,
            usedThisWeek = mapOf(ExtensionTier.MIN_5 to 5)
        )
        val remote = ExtensionQuotaState(
            weekKey = newWeek,
            usedThisWeek = mapOf(ExtensionTier.MIN_5 to 1)
        )

        val merged = ExtensionQuotaManager.mergeStates(local, remote, newWeek, day)
        assertEquals(newWeek, merged.weekKey)
        assertEquals(1, merged.usedCountFor(ExtensionTier.MIN_5, newWeek))
    }

    @Test
    fun mergeStates_activeExtensionsKeepLaterExpiryAndPruneOldDays() {
        val week = "2026-W52"
        val today = "2026-12-23"
        val yesterday = "2026-12-22"
        val local = ExtensionQuotaState(
            weekKey = week,
            activeExtensions = mapOf(
                "com.example.video" to ActiveAppExtension(
                    packageId = "com.example.video",
                    tier = ExtensionTier.MIN_5,
                    grantedAtEpochMs = 1_000L,
                    expiresAtEpochMs = 301_000L,
                    dateKey = today,
                    reason = "local"
                ),
                "com.example.old" to ActiveAppExtension(
                    packageId = "com.example.old",
                    tier = ExtensionTier.MIN_10,
                    grantedAtEpochMs = 1_000L,
                    expiresAtEpochMs = 2_000L,
                    dateKey = yesterday
                )
            ),
            oneTimeUsedDateByPackage = mapOf(
                "com.example.video" to today,
                "com.example.old" to yesterday
            )
        )
        val remote = ExtensionQuotaState(
            weekKey = week,
            activeExtensions = mapOf(
                "com.example.video" to ActiveAppExtension(
                    packageId = "com.example.video",
                    tier = ExtensionTier.MIN_30,
                    grantedAtEpochMs = 2_000L,
                    expiresAtEpochMs = 1_802_000L,
                    dateKey = today,
                    reason = "remote"
                ),
                "com.example.social" to ActiveAppExtension(
                    packageId = "com.example.social",
                    tier = ExtensionTier.MIN_10,
                    grantedAtEpochMs = 5_000L,
                    expiresAtEpochMs = 605_000L,
                    dateKey = today
                )
            ),
            oneTimeUsedDateByPackage = mapOf(
                "com.example.social" to today
            )
        )

        val merged = ExtensionQuotaManager.mergeStates(local, remote, week, today)
        assertNull(merged.activeExtensions["com.example.old"])
        assertEquals(ExtensionTier.MIN_30, merged.activeExtensions["com.example.video"]?.tier)
        assertEquals(1_802_000L, merged.activeExtensions["com.example.video"]?.expiresAtEpochMs)
        assertNotNull(merged.activeExtensions["com.example.social"])
        assertTrue(merged.hasUsedToday("com.example.video", today))
        assertTrue(merged.hasUsedToday("com.example.social", today))
        assertFalse(merged.hasUsedToday("com.example.old", today))
    }

    @Test
    fun mergeStates_weeklyLimitsUseLastWriteWinsAndClearRemoteElapsedClock() {
        val week = "2026-W52"
        val day = "2026-12-23"
        val local = ExtensionQuotaState(
            config = ExtensionQuotaConfig(
                weeklyLimits = mapOf(ExtensionTier.MIN_5 to 5, ExtensionTier.MIN_10 to 3),
                lastEditedEpochMs = 100_000L,
                lastEditedElapsedMs = 50_000L
            ),
            weekKey = week
        )
        val remoteNewer = ExtensionQuotaState(
            config = ExtensionQuotaConfig(
                weeklyLimits = mapOf(ExtensionTier.MIN_5 to 2, ExtensionTier.MIN_10 to 1),
                lastEditedEpochMs = 200_000L,
                lastEditedElapsedMs = 999_999L
            ),
            weekKey = week
        )

        val merged = ExtensionQuotaManager.mergeStates(local, remoteNewer, week, day)
        assertEquals(2, merged.config.limitFor(ExtensionTier.MIN_5))
        assertEquals(1, merged.config.limitFor(ExtensionTier.MIN_10))
        assertEquals(200_000L, merged.config.lastEditedEpochMs)
        assertEquals(0L, merged.config.lastEditedElapsedMs)
    }

    @Test
    fun lanProtocol_syncAndPushExchangeExtensionsAndRemainBackwardCompatible() {
        val secret = "0123456789abcdef0123456789abcdef"
        val key = LanCrypto.deriveSessionKey(secret)
        val now = 1_700_000_000_000L
        val clientExt = ExtensionQuotaState(
            config = ExtensionQuotaConfig(
                weeklyLimits = mapOf(ExtensionTier.MIN_5 to 4),
                lastEditedEpochMs = now - 5_000L
            ),
            weekKey = "2026-W52",
            usedThisWeek = mapOf(ExtensionTier.MIN_5 to 2),
            activeExtensions = mapOf(
                "com.example.app" to ActiveAppExtension(
                    packageId = "com.example.app",
                    tier = ExtensionTier.MIN_5,
                    grantedAtEpochMs = now - 1_000L,
                    expiresAtEpochMs = now + 299_000L,
                    dateKey = "2026-12-23",
                    reason = "test"
                )
            ),
            oneTimeUsedDateByPackage = mapOf("com.example.app" to "2026-12-23")
        )
        val serverExt = ExtensionQuotaState(
            weekKey = "2026-W52",
            usedThisWeek = mapOf(ExtensionTier.MIN_10 to 1)
        )

        var receivedOnServer: ExtensionQuotaState? = null
        val syncReqPlain = JSONObject().apply {
            put("deviceId", "peer_a")
            put("deviceName", "Phone A")
            put("todayUsageMinutes", 15L)
            put("batteryPct", 80)
            put("isCharging", false)
            put("lastSeq", 0L)
            put("tampers", JSONArray())
            put("extensions", ExtensionQuotaStore.encodeStateJson(clientExt, includeElapsedClock = false))
        }.toString()
        val encSyncReq = LanProtocol.buildEncryptedRequest(LanProtocol.PATH_SYNC, key, syncReqPlain, ts = now)
        val nonceCache = LanCrypto.NonceCache()
        val (status, respBody) = LanProtocol.handleSync(
            body = encSyncReq,
            remoteIp = "192.168.1.12",
            sharedSecret = secret,
            policies = emptyList(),
            pendingCommands = emptyList(),
            sharedUsageProvider = { emptyMap() },
            seenMutations = mutableSetOf(),
            nonceCache = nonceCache,
            onHeartbeat = {},
            onIncomingPolicies = { _, _ -> },
            nowMs = now,
            extensionStateProvider = { serverExt },
            onIncomingExtensionState = { receivedOnServer = it }
        )

        assertEquals(200, status)
        assertNotNull(receivedOnServer)
        assertEquals(2, receivedOnServer?.usedThisWeek?.get(ExtensionTier.MIN_5))
        assertEquals(4, receivedOnServer?.config?.limitFor(ExtensionTier.MIN_5))
        assertEquals(ExtensionTier.MIN_5, receivedOnServer?.activeExtensions?.get("com.example.app")?.tier)

        val decResp = LanProtocol.decryptResponse(LanProtocol.PATH_SYNC, key, respBody, nowMs = now)
        assertNotNull(decResp)
        val decodedServerExt = ExtensionQuotaStore.decodeStateJson(JSONObject(decResp!!.plaintext).optJSONObject("extensions"))
        assertNotNull(decodedServerExt)
        assertEquals(1, decodedServerExt?.usedThisWeek?.get(ExtensionTier.MIN_10))

        // Backward compatibility: legacy sync request without "extensions" field still succeeds cleanly
        var legacyReceived: ExtensionQuotaState? = null
        val legacyPlain = JSONObject().apply {
            put("deviceId", "peer_legacy")
            put("deviceName", "Legacy")
            put("tampers", JSONArray())
        }.toString()
        val encLegacy = LanProtocol.buildEncryptedRequest(LanProtocol.PATH_SYNC, key, legacyPlain, ts = now)
        val (legacyStatus, _) = LanProtocol.handleSync(
            body = encLegacy,
            remoteIp = "192.168.1.15",
            sharedSecret = secret,
            policies = emptyList(),
            pendingCommands = emptyList(),
            sharedUsageProvider = { emptyMap() },
            seenMutations = mutableSetOf(),
            nonceCache = nonceCache,
            onHeartbeat = {},
            onIncomingPolicies = { _, _ -> },
            nowMs = now,
            onIncomingExtensionState = { legacyReceived = it }
        )
        assertEquals(200, legacyStatus)
        assertNull(legacyReceived)
    }

    @Test
    fun lanConfig_isPairedLanPeerSupportsBothPersonalAndChildModes() {
        val personalPaired = LocalFamilyConfig(
            deviceMode = DeviceMode.PERSONAL,
            lanSharedSecret = "abc",
            lanParentHost = "192.168.1.5"
        )
        val childPaired = LocalFamilyConfig(
            deviceMode = DeviceMode.CHILD,
            lanSharedSecret = "abc",
            lanParentHost = "192.168.1.5"
        )
        val parentWithFields = LocalFamilyConfig(
            deviceMode = DeviceMode.PARENT,
            lanSharedSecret = "abc",
            lanParentHost = "192.168.1.5"
        )
        val personalUnpaired = LocalFamilyConfig(
            deviceMode = DeviceMode.PERSONAL,
            lanSharedSecret = "",
            lanParentHost = ""
        )

        assertTrue(personalPaired.isPairedLanPeer)
        assertFalse(personalPaired.isPairedChild)
        assertTrue(childPaired.isPairedLanPeer)
        assertTrue(childPaired.isPairedChild)
        assertFalse(parentWithFields.isPairedLanPeer)
        assertFalse(personalUnpaired.isPairedLanPeer)
    }
}
