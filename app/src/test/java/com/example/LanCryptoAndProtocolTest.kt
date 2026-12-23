package com.example

import com.example.data.model.AppPolicy
import com.example.data.model.CommandType
import com.example.data.model.DeviceRecord
import com.example.network.LanCommandPacket
import com.example.network.LanCrypto
import com.example.network.LanProtocol
import com.example.network.LanQuotaEntry
import com.example.network.LanSyncEngine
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
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LanCryptoAndProtocolTest {

    @Test
    fun base64RoundTripAndPadding() {
        listOf("", "a", "ab", "abc", "سلام دنیا 🌍").forEach { text ->
            val raw = text.toByteArray(Charsets.UTF_8)
            val encoded = LanCrypto.base64Encode(raw)
            val decoded = LanCrypto.base64Decode(encoded)
            assertEquals(text, String(decoded, Charsets.UTF_8))
        }
    }

    @Test
    fun aesGcmEncryptDecryptRejectsTamperingAndWrongAad() {
        val key = LanCrypto.deriveSessionKey("0123456789abcdef0123456789abcdef")
        val plain = """{"msg":"سلام همگام‌سازی"}"""
        val env = LanCrypto.encrypt(key, LanProtocol.aadForRequest(LanProtocol.PATH_SYNC), plain)

        val ok = LanCrypto.decrypt(key, LanProtocol.aadForRequest(LanProtocol.PATH_SYNC), env.json)
        assertNotNull(ok)
        assertEquals(plain, ok!!.plaintext)

        // Wrong endpoint AAD must fail authentication
        val wrongAad = LanCrypto.decrypt(key, LanProtocol.aadForRequest(LanProtocol.PATH_PUSH), env.json)
        assertNull(wrongAad)

        // Wrong key must fail authentication
        val wrongKey = LanCrypto.deriveSessionKey("fedcba9876543210fedcba9876543210")
        assertNull(LanCrypto.decrypt(wrongKey, LanProtocol.aadForRequest(LanProtocol.PATH_SYNC), env.json))

        // Tampered ciphertext must fail authentication
        val obj = JSONObject(env.json)
        val ct = LanCrypto.base64Decode(obj.getString("ct"))
        ct[0] = (ct[0].toInt() xor 0xFF).toByte()
        obj.put("ct", LanCrypto.base64Encode(ct))
        assertNull(LanCrypto.decrypt(key, LanProtocol.aadForRequest(LanProtocol.PATH_SYNC), obj.toString()))
    }

    @Test
    fun replayNonceAndPairRateLimiterEnforceSecurity() {
        val now = 1_700_000_000_000L
        val nonces = LanCrypto.NonceCache()
        assertTrue(nonces.accept("n1", now))
        assertFalse(nonces.accept("n1", now + 1000L))
        assertTrue(nonces.accept("n2", now + 1000L))

        val limiter = LanCrypto.PairRateLimiter(maxAttempts = 5, windowMs = 120_000L)
        repeat(4) {
            limiter.recordFailure("192.168.1.99", now)
            assertFalse(limiter.isBlocked("192.168.1.99", now))
        }
        limiter.recordFailure("192.168.1.99", now)
        assertTrue(limiter.isBlocked("192.168.1.99", now))
        // Different IP is unaffected
        assertFalse(limiter.isBlocked("192.168.1.42", now))
        // Window expires
        assertFalse(limiter.isBlocked("192.168.1.99", now + 121_000L))
    }

    @Test
    fun failClosedWhenSecretBlankAndQrOmitsSecret() {
        val nonces = LanCrypto.NonceCache()
        val seen = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        val (pushCode, _) = LanProtocol.handlePush("{}", "192.168.1.5", "", true, seen, nonces, onIncomingPolicies = { _, _ -> })
        assertEquals(403, pushCode)
        val (ackCode, _) = LanProtocol.handleAck("{}", "", nonces, onIncomingAck = {})
        assertEquals(403, ackCode)
        val (cmdCode, _) = LanProtocol.handleCommand("{}", "", nonces, onIncomingCommand = {})
        assertEquals(403, cmdCode)

        val qr = LanSyncEngine.buildLanQrUri("192.168.1.10", 47831, "123456", "SUPERSECRET", "خانواده")
        assertFalse(qr.contains("SUPERSECRET"))
        val parsed = LanSyncEngine.parseLanPairingInput(qr)
        assertNotNull(parsed)
        assertEquals("192.168.1.10", parsed!!.host)
        assertEquals(47831, parsed.port)
        assertEquals("123456", parsed.code)
        assertEquals("", parsed.secretHex)
    }

    @Test
    fun loopbackTcpFullEncryptedPairSyncAndInstantCommand() {
        val now = System.currentTimeMillis()
        val pairCode = "482915"
        val sharedSecret = "aabbccddeeff00112233445566778899"
        val familyName = "خانواده آریا"
        val paired = mutableListOf<DeviceRecord>()
        val receivedCmds = mutableListOf<LanCommandPacket>()
        val quotaReports = ConcurrentHashMap<String, Map<String, Long>>()
        val rateLimiter = LanCrypto.PairRateLimiter()
        val nonceCache = LanCrypto.NonceCache()
        val seen = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        val parentPolicies = listOf(
            AppPolicy(id = "p1", packageId = "com.instagram.android", appLabel = "اینستاگرام", dailyLimitMinutes = 30L)
        )
        val pendingCmds = listOf(
            LanCommandPacket(
                seq = 1L,
                targetDeviceId = "child-1",
                type = CommandType.LOCK_DEVICE,
                payload = "",
                issuedAtMs = now,
                expiresAtMs = now + 60_000L
            )
        )

        val pool = Executors.newSingleThreadExecutor()
        val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val port = server.localPort
        try {
            pool.submit {
                repeat(3) {
                    server.accept().use { s ->
                        val req = LanProtocol.readHttpRequest(s.getInputStream()) ?: return@use
                        val (code, body) = when (req.path) {
                            LanProtocol.PATH_PAIR -> LanProtocol.handlePair(
                                body = req.body,
                                remoteIp = "127.0.0.1",
                                familyName = familyName,
                                activeCodePair = pairCode to (now + 600_000L),
                                sharedSecret = sharedSecret,
                                policies = parentPolicies,
                                rateLimiter = rateLimiter,
                                nonceCache = nonceCache,
                                onChildPaired = { paired.add(it) },
                                nowMs = now
                            )
                            LanProtocol.PATH_SYNC -> LanProtocol.handleSync(
                                body = req.body,
                                remoteIp = "127.0.0.1",
                                sharedSecret = sharedSecret,
                                policies = parentPolicies,
                                pendingCommands = pendingCmds,
                                sharedUsageProvider = {
                                    quotaReports.values.flatMap { it.entries }
                                        .groupingBy { it.key }
                                        .fold(0L) { acc, e -> acc + e.value }
                                },
                                seenMutations = seen,
                                nonceCache = nonceCache,
                                onHeartbeat = { hb ->
                                    quotaReports[hb.deviceId] = hb.perAppUsage.associate { it.packageId to it.minutesToday }
                                },
                                onIncomingPolicies = { _, _ -> },
                                nowMs = now
                            )
                            LanProtocol.PATH_COMMAND -> LanProtocol.handleCommand(
                                body = req.body,
                                sharedSecret = sharedSecret,
                                nonceCache = nonceCache,
                                onIncomingCommand = { receivedCmds.add(it) },
                                nowMs = now
                            )
                            else -> 404 to """{"ok":false}"""
                        }
                        LanProtocol.writeHttpResponse(s.getOutputStream(), code, body)
                    }
                }
            }

            // 1. Encrypted /api/pair with Persian device name (verifies UTF-8 byte framing)
            val salt = LanCrypto.randomBytes(LanCrypto.PAIR_SALT_BYTES)
            val pairKey = LanCrypto.derivePairingKey(pairCode, salt)
            val pairBody = JSONObject().apply {
                put("deviceId", "child-1")
                put("deviceName", "گوشی کودک")
                put("model", "Pixel")
                put("batteryPct", 82)
                put("isCharging", false)
            }.toString()
            val pairEnv = LanProtocol.buildEncryptedRequest(
                LanProtocol.PATH_PAIR, pairKey, pairBody, ts = now, saltB64 = LanCrypto.base64Encode(salt)
            )
            val (pairStatus, pairResp) = sendLoopbackPost(port, LanProtocol.PATH_PAIR, pairEnv)
            assertEquals(200, pairStatus)
            val respSalt = LanCrypto.base64Decode(JSONObject(pairResp).getString("salt"))
            val decPair = LanProtocol.decryptResponse(LanProtocol.PATH_PAIR, LanCrypto.derivePairingKey(pairCode, respSalt), pairResp, now)
            assertNotNull(decPair)
            val pairObj = JSONObject(decPair!!.plaintext)
            assertEquals(sharedSecret, pairObj.getString("secret"))
            assertEquals(familyName, pairObj.getString("familyName"))

            // 2. Encrypted /api/sync carrying offline shared quota usage + receiving command
            val sessionKey = LanCrypto.deriveSessionKey(sharedSecret)
            val syncBody = JSONObject().apply {
                put("deviceId", "child-1")
                put("deviceName", "گوشی کودک")
                put("todayUsageMinutes", 45L)
                put("batteryPct", 80)
                put("isCharging", true)
                put("lastSeq", 0L)
                put("focusActive", true)
                put("perAppUsage", LanProtocol.encodeQuotaEntries(listOf(LanQuotaEntry("com.instagram.android", "اینستاگرام", 18L))))
                put("tampers", JSONArray())
            }.toString()
            val (syncStatus, syncResp) = sendLoopbackPost(port, LanProtocol.PATH_SYNC, LanProtocol.buildEncryptedRequest(LanProtocol.PATH_SYNC, sessionKey, syncBody, now))
            assertEquals(200, syncStatus)
            val decSync = LanProtocol.decryptResponse(LanProtocol.PATH_SYNC, sessionKey, syncResp, now)
            assertNotNull(decSync)
            val syncObj = JSONObject(decSync!!.plaintext)
            assertEquals(18L, syncObj.getJSONObject("sharedUsage").getLong("com.instagram.android"))
            assertEquals(1, syncObj.getJSONArray("commands").length())
            assertEquals("اینستاگرام", syncObj.getJSONArray("policies").getJSONObject(0).getString("appLabel"))

            // 3. Encrypted instant /api/command
            val cmdBody = JSONObject().apply {
                put("seq", 2L)
                put("targetDeviceId", "child-1")
                put("type", CommandType.START_FOCUS.name)
                put("payload", "25")
                put("issuedAtMs", now)
                put("expiresAtMs", now + 60_000L)
            }.toString()
            val (cmdStatus, cmdResp) = sendLoopbackPost(port, LanProtocol.PATH_COMMAND, LanProtocol.buildEncryptedRequest(LanProtocol.PATH_COMMAND, sessionKey, cmdBody, now))
            assertEquals(200, cmdStatus)
            assertNotNull(LanProtocol.decryptResponse(LanProtocol.PATH_COMMAND, sessionKey, cmdResp, now))
            assertEquals(1, receivedCmds.size)
            assertEquals(CommandType.START_FOCUS, receivedCmds[0].type)
            assertEquals("گوشی کودک", paired.single().deviceName)
        } finally {
            server.close()
            pool.shutdownNow()
        }
    }

    private fun sendLoopbackPost(port: Int, path: String, body: String): Pair<Int, String> {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        Socket(InetAddress.getLoopbackAddress(), port).use { sock ->
            val out = sock.getOutputStream()
            val header = "POST $path HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
            out.write(header.toByteArray(Charsets.ISO_8859_1))
            out.write(bodyBytes)
            out.flush()
            val raw = sock.getInputStream().readBytes().toString(Charsets.UTF_8)
            val status = raw.lineSequence().first().split(" ")[1].toInt()
            val respBody = raw.substringAfter("\r\n\r\n")
            return status to respBody
        }
    }
}
