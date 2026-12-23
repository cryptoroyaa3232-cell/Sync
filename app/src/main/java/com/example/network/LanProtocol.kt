package com.example.network

import com.example.data.local.ExtensionQuotaStore
import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.CommandType
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.PolicyAckRecord
import com.example.data.model.PolicyAckState
import com.example.data.model.PolicyListType
import com.example.enforcement.AntiCheatGuard
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

data class LanHttpRequest(
    val method: String,
    val path: String,
    val body: String,
    val errorStatus: Int? = null
)

data class LanQuotaEntry(
    val packageId: String,
    val appLabel: String,
    val minutesToday: Long
)

data class LanHeartbeatPayload(
    val deviceId: String,
    val deviceName: String,
    val todayUsageMinutes: Long,
    val batteryPct: Int,
    val isCharging: Boolean,
    val remoteIp: String,
    val tampers: List<String>,
    val perAppUsage: List<LanQuotaEntry>,
    val focusActive: Boolean
)

/**
 * Pure-JVM HTTP/1.1 byte-accurate framing + AES-256-GCM protocol codecs and server handlers
 * for Focus local Wi-Fi sync. Fully testable over loopback TCP without Android runtime.
 */
object LanProtocol {
    const val PATH_PING = "/api/ping"
    const val PATH_PAIR = "/api/pair"
    const val PATH_SYNC = "/api/sync"
    const val PATH_PUSH = "/api/push"
    const val PATH_ACK = "/api/ack"
    const val PATH_COMMAND = "/api/command"

    fun aadForRequest(path: String): String = "POST:$path"
    fun aadForResponse(path: String): String = "RESP:$path"

    fun readHttpRequest(rawInput: InputStream): LanHttpRequest? {
        val input = if (rawInput is BufferedInputStream) rawInput else BufferedInputStream(rawInput, 4096)
        val requestLine = readAsciiLine(input) ?: return null
        val parts = requestLine.trim().split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val path = parts[1].substringBefore("?")

        var contentLength = 0
        var headerCount = 0
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            headerCount++
            if (headerCount > 64) return LanHttpRequest(method, path, "", errorStatus = 400)
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                val parsed = line.substringAfter(":").trim().toIntOrNull()
                if (parsed == null || parsed < 0) {
                    return LanHttpRequest(method, path, "", errorStatus = 400)
                }
                if (parsed > LanCrypto.MAX_BODY_BYTES) {
                    return LanHttpRequest(method, path, "", errorStatus = 413)
                }
                contentLength = parsed
            }
        }

        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buf, offset, contentLength - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset < contentLength) return LanHttpRequest(method, path, "", errorStatus = 400)
            buf
        } else {
            ByteArray(0)
        }

        return LanHttpRequest(
            method = method,
            path = path,
            body = String(bodyBytes, Charsets.UTF_8)
        )
    }

    fun writeHttpResponse(output: OutputStream, status: Int, jsonBody: String) {
        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val header = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("X-Focus-Enc: AES-256-GCM\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.ISO_8859_1)
        output.write(header)
        output.write(bytes)
        output.flush()
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var gotAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (gotAny) baos.toString("ISO-8859-1") else null
            gotAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                baos.write(b)
                if (baos.size() > 8192) return null
            }
        }
        return baos.toString("ISO-8859-1")
    }

    fun encodePolicies(policies: List<AppPolicy>): JSONArray {
        val arr = JSONArray()
        policies.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("packageId", p.packageId)
                put("appLabel", p.appLabel)
                put("category", p.category)
                put("listType", p.listType)
                put("dailyLimitMinutes", p.dailyLimitMinutes)
                put("weeklyLimitMinutes", p.weeklyLimitMinutes)
                put("sharedQuota", p.sharedQuota)
                put("targetDeviceIds", JSONArray(p.targetDeviceIds))
                put("targetGroupId", p.targetGroupId)
                put("maxLaunchesPerDay", p.maxLaunchesPerDay)
                put("minCooldownMinutes", p.minCooldownMinutes)
                put("breakIntervalMinutes", p.breakIntervalMinutes)
                put("breakDurationMinutes", p.breakDurationMinutes)
                put("holidayExempt", p.holidayExempt)
                put("strictLocked", p.strictLocked)
                put("enabled", p.enabled)
                put("scheduleStartMin", p.scheduleStartMin)
                put("scheduleEndMin", p.scheduleEndMin)
                put("scheduleDaysMask", p.scheduleDaysMask)
                put("version", p.version)
                put("updatedByDeviceId", p.updatedByDeviceId)
                put("mutationId", p.mutationId)
                put("isDeleted", p.isDeleted)
                put("clientUpdatedAtEpochMs", p.clientUpdatedAtEpochMs)
            })
        }
        return arr
    }

    fun decodePolicies(arr: JSONArray?): List<AppPolicy> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length().coerceAtMost(300)) {
                val o = arr.optJSONObject(i) ?: continue
                val tArr = o.optJSONArray("targetDeviceIds") ?: JSONArray()
                val targets = buildList {
                    for (j in 0 until tArr.length().coerceAtMost(50)) {
                        val v = tArr.optString(j)
                        if (v.isNotBlank()) add(v)
                    }
                }
                add(
                    AppPolicy(
                        id = o.optString("id"),
                        packageId = o.optString("packageId"),
                        appLabel = o.optString("appLabel"),
                        category = AppCategory.fromRaw(o.optString("category")).name,
                        listType = PolicyListType.fromRaw(o.optString("listType")).name,
                        dailyLimitMinutes = o.optLong("dailyLimitMinutes", 60L),
                        weeklyLimitMinutes = o.optLong("weeklyLimitMinutes", 420L),
                        sharedQuota = o.optBoolean("sharedQuota", true),
                        targetDeviceIds = targets,
                        targetGroupId = o.optString("targetGroupId"),
                        maxLaunchesPerDay = o.optLong("maxLaunchesPerDay", 0L),
                        minCooldownMinutes = o.optLong("minCooldownMinutes", 0L),
                        breakIntervalMinutes = o.optLong("breakIntervalMinutes", 0L),
                        breakDurationMinutes = o.optLong("breakDurationMinutes", 0L),
                        holidayExempt = o.optBoolean("holidayExempt", false),
                        strictLocked = o.optBoolean("strictLocked", false),
                        enabled = o.optBoolean("enabled", true),
                        scheduleStartMin = o.optLong("scheduleStartMin", 0L),
                        scheduleEndMin = o.optLong("scheduleEndMin", 1439L),
                        scheduleDaysMask = o.optLong("scheduleDaysMask", 127L),
                        version = o.optLong("version", 1L),
                        updatedByDeviceId = o.optString("updatedByDeviceId"),
                        mutationId = o.optString("mutationId"),
                        isDeleted = o.optBoolean("isDeleted", false),
                        clientUpdatedAtEpochMs = o.optLong("clientUpdatedAtEpochMs", 0L)
                    )
                )
            }
        }
    }

    fun encodeQuotaEntries(entries: List<LanQuotaEntry>): JSONArray {
        val arr = JSONArray()
        entries.take(25).forEach { e ->
            arr.put(JSONObject().apply {
                put("pkg", e.packageId)
                put("lbl", e.appLabel.take(40))
                put("min", e.minutesToday.coerceAtLeast(0L))
            })
        }
        return arr
    }

    fun decodeQuotaEntries(arr: JSONArray?): List<LanQuotaEntry> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length().coerceAtMost(25)) {
                val o = arr.optJSONObject(i) ?: continue
                val pkg = o.optString("pkg").take(140)
                if (pkg.isBlank()) continue
                add(
                    LanQuotaEntry(
                        packageId = pkg,
                        appLabel = o.optString("lbl").take(40),
                        minutesToday = o.optLong("min", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }
    }

    fun decodeSharedUsageMap(obj: JSONObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, Long>()
        val keys = obj.keys()
        var count = 0
        while (keys.hasNext() && count < 100) {
            val k = keys.next()
            out[k] = obj.optLong(k, 0L).coerceAtLeast(0L)
            count++
        }
        return out
    }

    fun buildEncryptedRequest(path: String, keyBytes: ByteArray, plaintextJson: String, ts: Long = System.currentTimeMillis(), saltB64: String = ""): String {
        return LanCrypto.encrypt(keyBytes, aadForRequest(path), plaintextJson, ts = ts, saltB64 = saltB64).json
    }

    fun buildEncryptedResponse(path: String, keyBytes: ByteArray, plaintextJson: String, ts: Long = System.currentTimeMillis(), saltB64: String = ""): String {
        return LanCrypto.encrypt(keyBytes, aadForResponse(path), plaintextJson, ts = ts, saltB64 = saltB64).json
    }

    fun decryptRequest(
        path: String,
        keyBytes: ByteArray,
        envelopeJson: String,
        nonceCache: LanCrypto.NonceCache,
        nowMs: Long = System.currentTimeMillis()
    ): LanCrypto.DecryptedEnvelope? {
        val dec = LanCrypto.decrypt(keyBytes, aadForRequest(path), envelopeJson, nowMs = nowMs) ?: return null
        if (!nonceCache.accept(dec.nonce, nowMs)) return null
        return dec
    }

    fun decryptResponse(
        path: String,
        keyBytes: ByteArray,
        envelopeJson: String,
        nowMs: Long = System.currentTimeMillis()
    ): LanCrypto.DecryptedEnvelope? {
        return LanCrypto.decrypt(keyBytes, aadForResponse(path), envelopeJson, nowMs = nowMs, enforceFreshWindow = false)
    }

    fun handlePair(
        body: String,
        remoteIp: String,
        familyName: String,
        activeCodePair: Pair<String, Long>,
        sharedSecret: String,
        policies: List<AppPolicy>,
        rateLimiter: LanCrypto.PairRateLimiter,
        nonceCache: LanCrypto.NonceCache,
        onChildPaired: (DeviceRecord) -> Unit,
        nowMs: Long = System.currentTimeMillis(),
        extensionStateProvider: () -> ExtensionQuotaState? = { null }
    ): Pair<Int, String> {
        if (rateLimiter.isBlocked(remoteIp, nowMs)) {
            return 429 to """{"ok":false,"error":"rate_limited"}"""
        }
        val (expectedCode, expiresAt) = activeCodePair
        if (expectedCode.length != 6 || expiresAt <= nowMs || sharedSecret.isBlank()) {
            rateLimiter.recordFailure(remoteIp, nowMs)
            return 403 to """{"ok":false,"error":"pairing_unavailable"}"""
        }
        val envObj = runCatching { JSONObject(body) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_json"}"""
        val saltB64 = envObj.optString("salt")
        val salt = runCatching { LanCrypto.base64Decode(saltB64) }.getOrNull()
        if (salt == null || salt.size < 8) {
            rateLimiter.recordFailure(remoteIp, nowMs)
            return 400 to """{"ok":false,"error":"missing_salt"}"""
        }
        val pairKey = runCatching { LanCrypto.derivePairingKey(expectedCode, salt) }.getOrNull()
            ?: return 403 to """{"ok":false,"error":"invalid_code"}"""

        val dec = decryptRequest(PATH_PAIR, pairKey, body, nonceCache, nowMs)
        if (dec == null) {
            rateLimiter.recordFailure(remoteIp, nowMs)
            return 403 to """{"ok":false,"error":"invalid_or_expired_code"}"""
        }

        val inner = runCatching { JSONObject(dec.plaintext) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val devId = inner.optString("deviceId").take(64).ifBlank {
            return 400 to """{"ok":false,"error":"missing_device_id"}"""
        }
        val devName = inner.optString("deviceName").ifBlank { "Child Phone" }.take(60)
        val model = inner.optString("model").ifBlank { "Android" }.take(60)
        val device = DeviceRecord(
            id = devId,
            deviceName = devName,
            model = model,
            role = DeviceRole.MEMBER.name,
            status = DeviceStatus.ONLINE.name,
            lastSyncEpochMs = nowMs,
            lanAddress = remoteIp,
            batteryPct = inner.optInt("batteryPct", -1),
            isCharging = inner.optBoolean("isCharging", false)
        )
        rateLimiter.recordSuccess(remoteIp)
        onChildPaired(device)

        val respPlain = JSONObject().apply {
            put("ok", true)
            put("familyName", familyName)
            put("secret", sharedSecret)
            put("serverTimeMs", nowMs)
            put("policies", encodePolicies(policies))
            extensionStateProvider()?.let { ext ->
                put("extensions", ExtensionQuotaStore.encodeStateJson(ext, includeElapsedClock = false))
            }
        }.toString()
        val respSalt = LanCrypto.randomBytes(LanCrypto.PAIR_SALT_BYTES)
        val respSaltB64 = LanCrypto.base64Encode(respSalt)
        val respKey = LanCrypto.derivePairingKey(expectedCode, respSalt)
        return 200 to buildEncryptedResponse(PATH_PAIR, respKey, respPlain, ts = nowMs, saltB64 = respSaltB64)
    }

    fun handleSync(
        body: String,
        remoteIp: String,
        sharedSecret: String,
        policies: List<AppPolicy>,
        pendingCommands: Collection<LanCommandPacket>,
        sharedUsageProvider: () -> Map<String, Long>,
        seenMutations: MutableSet<String>,
        nonceCache: LanCrypto.NonceCache,
        onHeartbeat: (LanHeartbeatPayload) -> Unit,
        onIncomingPolicies: (List<AppPolicy>, String) -> Unit,
        nowMs: Long = System.currentTimeMillis(),
        extensionStateProvider: () -> ExtensionQuotaState? = { null },
        onIncomingExtensionState: (ExtensionQuotaState) -> Unit = {}
    ): Pair<Int, String> {
        if (sharedSecret.isBlank()) return 403 to """{"ok":false,"error":"not_paired"}"""
        val key = LanCrypto.deriveSessionKey(sharedSecret)
        val dec = decryptRequest(PATH_SYNC, key, body, nonceCache, nowMs)
            ?: return 403 to """{"ok":false,"error":"decryption_failed"}"""
        val inner = runCatching { JSONObject(dec.plaintext) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""

        val devId = inner.optString("deviceId").take(64)
        val lastSeq = inner.optLong("lastSeq", 0L)
        val tamperArr = inner.optJSONArray("tampers")
        val tampers = buildList {
            if (tamperArr != null) {
                for (i in 0 until tamperArr.length().coerceAtMost(20)) {
                    add(tamperArr.optString(i).take(160))
                }
            }
        }
        val perApp = decodeQuotaEntries(inner.optJSONArray("perAppUsage"))
        onHeartbeat(
            LanHeartbeatPayload(
                deviceId = devId,
                deviceName = inner.optString("deviceName").ifBlank { "Peer Phone" }.take(60),
                todayUsageMinutes = inner.optLong("todayUsageMinutes", 0L).coerceAtLeast(0L),
                batteryPct = inner.optInt("batteryPct", -1).coerceIn(-1, 100),
                isCharging = inner.optBoolean("isCharging", false),
                remoteIp = remoteIp,
                tampers = tampers,
                perAppUsage = perApp,
                focusActive = inner.optBoolean("focusActive", false)
            )
        )

        val incomingPolicies = decodePolicies(inner.optJSONArray("policies"))
            .filter { p -> p.mutationId.isBlank() || seenMutations.add(p.mutationId) }
        if (incomingPolicies.isNotEmpty()) {
            if (seenMutations.size > 500) seenMutations.clear()
            onIncomingPolicies(incomingPolicies, remoteIp)
        }
        ExtensionQuotaStore.decodeStateJson(inner.optJSONObject("extensions"))?.let { incomingExt ->
            onIncomingExtensionState(incomingExt)
        }

        val outCmds = JSONArray()
        pendingCommands.filter {
            (it.targetDeviceId == devId || it.targetDeviceId.isBlank()) &&
                !AntiCheatGuard.isReplayOrExpiredCommand(it.seq, lastSeq, it.issuedAtMs, it.expiresAtMs, nowMs)
        }.forEach { cmd ->
            outCmds.put(JSONObject().apply {
                put("seq", cmd.seq)
                put("targetDeviceId", cmd.targetDeviceId)
                put("type", cmd.type.name)
                put("payload", cmd.payload)
                put("issuedAtMs", cmd.issuedAtMs)
                put("expiresAtMs", cmd.expiresAtMs)
            })
        }

        val sharedObj = JSONObject()
        sharedUsageProvider().forEach { (pkg, mins) -> sharedObj.put(pkg, mins.coerceAtLeast(0L)) }

        val respPlain = JSONObject().apply {
            put("ok", true)
            put("serverTimeMs", nowMs)
            put("policies", encodePolicies(policies))
            put("commands", outCmds)
            put("sharedUsage", sharedObj)
            extensionStateProvider()?.let { ext ->
                put("extensions", ExtensionQuotaStore.encodeStateJson(ext, includeElapsedClock = false))
            }
        }.toString()
        return 200 to buildEncryptedResponse(PATH_SYNC, key, respPlain, ts = nowMs)
    }

    fun handlePush(
        body: String,
        remoteIp: String,
        sharedSecret: String,
        accessibilityEnabled: Boolean,
        seenMutations: MutableSet<String>,
        nonceCache: LanCrypto.NonceCache,
        onIncomingPolicies: (List<AppPolicy>, String) -> Unit,
        nowMs: Long = System.currentTimeMillis(),
        onIncomingExtensionState: (ExtensionQuotaState) -> Unit = {}
    ): Pair<Int, String> {
        if (sharedSecret.isBlank()) return 403 to """{"ok":false,"error":"not_paired"}"""
        val key = LanCrypto.deriveSessionKey(sharedSecret)
        val dec = decryptRequest(PATH_PUSH, key, body, nonceCache, nowMs)
            ?: return 403 to """{"ok":false,"error":"decryption_failed"}"""
        val inner = runCatching { JSONObject(dec.plaintext) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val incoming = decodePolicies(inner.optJSONArray("policies"))
            .filter { p -> p.mutationId.isBlank() || seenMutations.add(p.mutationId) }
        if (incoming.isNotEmpty()) {
            if (seenMutations.size > 500) seenMutations.clear()
            onIncomingPolicies(incoming, remoteIp)
        }
        ExtensionQuotaStore.decodeStateJson(inner.optJSONObject("extensions"))?.let { incomingExt ->
            onIncomingExtensionState(incomingExt)
        }
        val ackArr = JSONArray()
        incoming.forEach { p ->
            ackArr.put(JSONObject().apply {
                put("policyId", p.id)
                put("packageId", p.packageId)
                put("version", p.version)
                put("state", if (accessibilityEnabled) PolicyAckState.ENFORCED else PolicyAckState.DELIVERED)
                put("transport", "LAN_ENC")
                put("accessibilityEnabled", accessibilityEnabled)
                put("ackAtEpochMs", nowMs)
            })
        }
        val respPlain = JSONObject().apply {
            put("ok", true)
            put("received", incoming.size)
            put("acks", ackArr)
            put("serverTimeMs", nowMs)
        }.toString()
        return 200 to buildEncryptedResponse(PATH_PUSH, key, respPlain, ts = nowMs)
    }

    fun handleAck(
        body: String,
        sharedSecret: String,
        nonceCache: LanCrypto.NonceCache,
        onIncomingAck: (PolicyAckRecord) -> Unit,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, String> {
        if (sharedSecret.isBlank()) return 403 to """{"ok":false,"error":"not_paired"}"""
        val key = LanCrypto.deriveSessionKey(sharedSecret)
        val dec = decryptRequest(PATH_ACK, key, body, nonceCache, nowMs)
            ?: return 403 to """{"ok":false,"error":"decryption_failed"}"""
        val inner = runCatching { JSONObject(dec.plaintext) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val ack = PolicyAckRecord(
            policyId = inner.optString("policyId"),
            packageId = inner.optString("packageId"),
            deviceId = inner.optString("deviceId"),
            deviceName = inner.optString("deviceName"),
            version = inner.optLong("version", 0L),
            state = inner.optString("state", PolicyAckState.DELIVERED),
            transport = "LAN_ENC",
            reason = inner.optString("reason"),
            accessibilityEnabled = inner.optBoolean("accessibilityEnabled", false),
            updatedAtEpochMs = inner.optLong("ackAtEpochMs", nowMs)
        )
        if (ack.policyId.isNotBlank()) onIncomingAck(ack)
        val respPlain = JSONObject().put("ok", true).toString()
        return 200 to buildEncryptedResponse(PATH_ACK, key, respPlain, ts = nowMs)
    }

    fun handleCommand(
        body: String,
        sharedSecret: String,
        nonceCache: LanCrypto.NonceCache,
        onIncomingCommand: (LanCommandPacket) -> Unit,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, String> {
        if (sharedSecret.isBlank()) return 403 to """{"ok":false,"error":"not_paired"}"""
        val key = LanCrypto.deriveSessionKey(sharedSecret)
        val dec = decryptRequest(PATH_COMMAND, key, body, nonceCache, nowMs)
            ?: return 403 to """{"ok":false,"error":"decryption_failed"}"""
        val inner = runCatching { JSONObject(dec.plaintext) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val cmd = LanCommandPacket(
            seq = inner.optLong("seq"),
            targetDeviceId = inner.optString("targetDeviceId").take(64),
            type = CommandType.fromRaw(inner.optString("type")),
            payload = inner.optString("payload").take(256),
            issuedAtMs = inner.optLong("issuedAtMs"),
            expiresAtMs = inner.optLong("expiresAtMs")
        )
        if (cmd.expiresAtMs <= nowMs) {
            return 403 to """{"ok":false,"error":"command_expired"}"""
        }
        onIncomingCommand(cmd)
        val respPlain = JSONObject().apply {
            put("ok", true)
            put("seq", cmd.seq)
            put("appliedAtMs", nowMs)
        }.toString()
        return 200 to buildEncryptedResponse(PATH_COMMAND, key, respPlain, ts = nowMs)
    }
}
