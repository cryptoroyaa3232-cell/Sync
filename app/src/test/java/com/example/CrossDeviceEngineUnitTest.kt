package com.example

import com.example.data.model.CommandStatus
import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.PairingTokenRecord
import com.example.data.model.PresenceState
import com.example.data.model.RemoteCommand
import com.example.data.model.TokenValidationResult
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class CrossDeviceEngineUnitTest {

    @Test
    fun pairingQrUri_roundTripsCodeAndSecret() {
        val secret = "abcdef0123456789".repeat(4)
        val uri = CrossDeviceEngine.buildPairingQrUri("482913", secret)
        val parsed = CrossDeviceEngine.parsePairingInput(uri)
        assertNotNull(parsed)
        assertEquals("482913", parsed?.code)
        assertEquals(secret, parsed?.secret)
    }

    @Test
    fun pairingInput_acceptsFormattedSixDigitCodeAndRejectsInvalid() {
        val spaced = CrossDeviceEngine.parsePairingInput("482 913")
        assertNotNull(spaced)
        assertEquals("482913", spaced?.code)
        assertNull(spaced?.secret)

        val dashed = CrossDeviceEngine.parsePairingInput("482-913")
        assertEquals("482913", dashed?.code)

        assertNull(CrossDeviceEngine.parsePairingInput("12345"))
        assertNull(CrossDeviceEngine.parsePairingInput("1234567"))
        assertNull(CrossDeviceEngine.parsePairingInput("focussync://pair?code=12"))
        assertNull(CrossDeviceEngine.parsePairingInput(""))
    }

    @Test
    fun pairingManualInput_requiresFull256BitSecret() {
        val secret = "0123456789abcdef".repeat(4)
        val parsed = CrossDeviceEngine.parsePairingInput("482913:$secret")
        assertNotNull(parsed)
        assertEquals("482913", parsed?.code)
        assertEquals(secret, parsed?.secret)

        assertNull(CrossDeviceEngine.parsePairingInput("482913:1234"))
        assertNull(CrossDeviceEngine.parsePairingInput("482913:$secret-extra"))
    }

    @Test
    fun validateTokenRedemption_enforcesExpiryUsedAndSecret() {
        val now = 1_000_000L
        val validToken = PairingTokenRecord(
            code = "123456",
            householdId = "hh_abc",
            householdName = "Home",
            createdByUid = "u1",
            defaultRole = DeviceRole.MEMBER.name,
            tokenSecret = "a".repeat(64),
            expiresAtEpochMs = now + 60_000L,
            used = false
        )
        assertEquals(TokenValidationResult.VALID, CrossDeviceEngine.validateTokenRedemption(validToken, "a".repeat(64), now))
        assertEquals(TokenValidationResult.INVALID_SECRET, CrossDeviceEngine.validateTokenRedemption(validToken, null, now))
        assertEquals(TokenValidationResult.INVALID_SECRET, CrossDeviceEngine.validateTokenRedemption(validToken, "b".repeat(64), now))
        assertEquals(TokenValidationResult.EXPIRED, CrossDeviceEngine.validateTokenRedemption(validToken, "a".repeat(64), now + 60_001L))
        assertEquals(TokenValidationResult.ALREADY_USED, CrossDeviceEngine.validateTokenRedemption(validToken.copy(used = true), "a".repeat(64), now))
    }

    @Test
    fun computePresence_distinguishesOnlineRecentOfflineAndRevoked() {
        val now = 10_000_000L
        val online = DeviceRecord(
            id = "d1",
            lastSeenAt = Timestamp(Date(now - 30_000L))
        )
        val recent = DeviceRecord(
            id = "d2",
            lastSeenAt = Timestamp(Date(now - 5 * 60_000L))
        )
        val offline = DeviceRecord(
            id = "d3",
            lastSeenAt = Timestamp(Date(now - 25 * 60_000L))
        )
        val revoked = DeviceRecord(
            id = "d4",
            status = DeviceStatus.REVOKED.name,
            revoked = true,
            lastSeenAt = Timestamp(Date(now - 5_000L))
        )

        assertEquals(PresenceState.ONLINE, CrossDeviceEngine.computePresence(online, now))
        assertEquals(PresenceState.RECENT, CrossDeviceEngine.computePresence(recent, now))
        assertEquals(PresenceState.OFFLINE, CrossDeviceEngine.computePresence(offline, now))
        assertEquals(PresenceState.REVOKED, CrossDeviceEngine.computePresence(revoked, now))
    }

    @Test
    fun roleAndManagerLockEnforcement_blocksMemberOverride() {
        val memberDev = DeviceRecord(id = "mem1", role = DeviceRole.MEMBER.name)
        val otherDev = DeviceRecord(id = "mem2", role = DeviceRole.MEMBER.name)

        assertTrue(CrossDeviceEngine.canControlTarget(DeviceRole.MANAGER.name, "mgr1", memberDev))
        assertFalse(CrossDeviceEngine.canControlTarget(DeviceRole.MEMBER.name, "mem1", otherDev))
        assertTrue(CrossDeviceEngine.canControlTarget(DeviceRole.MEMBER.name, "mem1", memberDev))

        assertFalse(CrossDeviceEngine.canOverrideManagerLock(DeviceRole.MEMBER.name, DeviceRole.MANAGER.name))
        assertTrue(CrossDeviceEngine.canOverrideManagerLock(DeviceRole.MANAGER.name, DeviceRole.MANAGER.name))
        assertTrue(CrossDeviceEngine.canOverrideManagerLock(DeviceRole.MEMBER.name, DeviceRole.MEMBER.name))
    }

    @Test
    fun shouldExecuteCommand_respectsTargetIdExpiryAndIdempotency() {
        val now = 5_000_000L
        val valid = RemoteCommand(
            id = "cmd1",
            targetDeviceId = "devA",
            status = CommandStatus.PENDING.name,
            expiresAtEpochMs = now + 60_000L
        )
        assertTrue(CrossDeviceEngine.shouldExecuteCommand(valid, "devA", emptySet(), now))
        assertFalse(CrossDeviceEngine.shouldExecuteCommand(valid, "devB", emptySet(), now))
        assertFalse(CrossDeviceEngine.shouldExecuteCommand(valid, "devA", setOf("cmd1"), now))
        assertFalse(CrossDeviceEngine.shouldExecuteCommand(valid.copy(expiresAtEpochMs = now - 10L), "devA", emptySet(), now))
        assertFalse(CrossDeviceEngine.shouldExecuteCommand(valid.copy(status = CommandStatus.EXECUTED.name), "devA", emptySet(), now))
    }

    @Test
    fun aggregateSharedQuota_sumsPositiveDeviceDeltas() {
        val map = mapOf(
            "phone_a" to 25L,
            "tablet_b" to 15L,
            "bad_neg" to -3L
        )
        assertEquals(40L, CrossDeviceEngine.aggregateSharedQuota(map))
    }
}
