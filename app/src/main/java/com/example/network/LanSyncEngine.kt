package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.example.data.model.AppPolicy
import com.example.data.model.CommandType
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.enforcement.AntiCheatGuard
import com.example.security.ParentPinManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit

data class LanCommandPacket(
    val seq: Long,
    val targetDeviceId: String,
    val type: CommandType,
    val payload: String,
    val issuedAtMs: Long,
    val expiresAtMs: Long
)

data class LanPairingPayload(
    val host: String,
    val port: Int,
    val code: String,
    val secretHex: String,
    val familyName: String
)

data class LanSyncResponse(
    val ok: Boolean,
    val error: String? = null,
    val policies: List<AppPolicy> = emptyList(),
    val commands: List<LanCommandPacket> = emptyList(),
    val remoteLocked: Boolean? = null,
    val bedtimeEnabled: Boolean? = null,
    val bedtimeStartMin: Int? = null,
    val bedtimeEndMin: Int? = null,
    val serverTimeMs: Long = 0L
)

/**
 * Lightweight embedded HTTP LAN server + signed client for instant Parent <-> Child sync
 * over home Wi-Fi or mobile Hotspot — zero Firebase, zero accounts, zero cloud servers.
 */
class LanSyncEngine(private val context: Context) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var nsdManager: NsdManager? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
    private val pendingCommands = ConcurrentLinkedQueue<LanCommandPacket>()

    var activePort: Int = DEFAULT_PORT
        private set

    fun enqueueCommand(cmd: LanCommandPacket) {
        pendingCommands.add(cmd)
        // Keep queue bounded to avoid unbounded memory growth if a child stays offline long
        while (pendingCommands.size > 100) pendingCommands.poll()
    }

    fun startParentServer(
        scope: CoroutineScope,
        port: Int = DEFAULT_PORT,
        familyNameProvider: () -> String,
        activeCodeProvider: () -> Pair<String, Long>,
        sharedSecretProvider: () -> String,
        policiesProvider: () -> List<AppPolicy>,
        onChildPaired: (DeviceRecord) -> Unit,
        onChildHeartbeat: (deviceId: String, name: String, usageMin: Long, battery: Int, charging: Boolean, address: String, tamperDetails: List<String>) -> Unit,
        onServerState: (Boolean, String?) -> Unit
    ) {
        stopParentServer()
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val ss = ServerSocket(port)
                serverSocket = ss
                activePort = ss.localPort
                registerNsdService(activePort)
                val ip = getLocalIpv4Address()
                onServerState(true, "$ip:$activePort")
                while (!ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) {
                        handleClient(
                            socket = client,
                            familyNameProvider = familyNameProvider,
                            activeCodeProvider = activeCodeProvider,
                            sharedSecretProvider = sharedSecretProvider,
                            policiesProvider = policiesProvider,
                            onChildPaired = onChildPaired,
                            onChildHeartbeat = onChildHeartbeat
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LAN server stopped: ${e.message}")
                onServerState(false, null)
            }
        }
    }

    fun stopParentServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        unregisterNsdService()
    }

    private fun handleClient(
        socket: Socket,
        familyNameProvider: () -> String,
        activeCodeProvider: () -> Pair<String, Long>,
        sharedSecretProvider: () -> String,
        policiesProvider: () -> List<AppPolicy>,
        onChildPaired: (DeviceRecord) -> Unit,
        onChildHeartbeat: (String, String, Long, Int, Boolean, String, List<String>) -> Unit
    ) {
        socket.use { s ->
            s.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore("?")

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }
            val bodyChars = if (contentLength in 1..65_536) {
                val buf = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = reader.read(buf, read, contentLength - read)
                    if (r <= 0) break
                    read += r
                }
                String(buf, 0, read)
            } else ""

            val remoteIp = s.inetAddress?.hostAddress.orEmpty()
            val (status, jsonResp) = when {
                method == "GET" && path == "/api/ping" -> 200 to JSONObject().apply {
                    put("ok", true)
                    put("family", familyNameProvider())
                    put("time", System.currentTimeMillis())
                }.toString()

                method == "POST" && path == "/api/pair" -> handlePairRequest(
                    bodyChars, remoteIp, familyNameProvider(), activeCodeProvider(), sharedSecretProvider(), policiesProvider(), onChildPaired
                )

                method == "POST" && path == "/api/sync" -> handleSyncRequest(
                    bodyChars, remoteIp, sharedSecretProvider(), policiesProvider(), onChildHeartbeat
                )

                else -> 404 to """{"ok":false,"error":"not_found"}"""
            }

            val bytes = jsonResp.toByteArray(Charsets.UTF_8)
            val writer = OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8)
            writer.write("HTTP/1.1 $status OK\r\n")
            writer.write("Content-Type: application/json; charset=utf-8\r\n")
            writer.write("Content-Length: ${bytes.size}\r\n")
            writer.write("Connection: close\r\n\r\n")
            writer.write(jsonResp)
            writer.flush()
        }
    }

    private fun handlePairRequest(
        body: String,
        remoteIp: String,
        familyName: String,
        activeCodePair: Pair<String, Long>,
        sharedSecret: String,
        policies: List<AppPolicy>,
        onChildPaired: (DeviceRecord) -> Unit
    ): Pair<Int, String> {
        val obj = runCatching { JSONObject(body) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_json"}"""
        val providedCode = obj.optString("code").filter { it.isDigit() }
        val (expectedCode, expiresAt) = activeCodePair
        val now = System.currentTimeMillis()
        if (expectedCode.isBlank() || expiresAt <= now || !ParentPinManager.constantTimeEquals(providedCode, expectedCode)) {
            return 403 to """{"ok":false,"error":"invalid_or_expired_code"}"""
        }
        val devId = obj.optString("deviceId").take(64).ifBlank { return 400 to """{"ok":false,"error":"missing_device_id"}""" }
        val devName = obj.optString("deviceName").ifBlank { "Child Phone" }.take(60)
        val model = obj.optString("model").ifBlank { "Android" }.take(60)
        val device = DeviceRecord(
            id = devId,
            deviceName = devName,
            model = model,
            role = DeviceRole.MEMBER.name,
            status = DeviceStatus.ONLINE.name,
            lastSyncEpochMs = now,
            lanAddress = remoteIp,
            batteryPct = obj.optInt("batteryPct", -1),
            isCharging = obj.optBoolean("isCharging", false)
        )
        onChildPaired(device)
        val resp = JSONObject().apply {
            put("ok", true)
            put("familyName", familyName)
            put("secret", sharedSecret)
            put("serverTimeMs", now)
            put("policies", encodePolicies(policies))
        }
        return 200 to resp.toString()
    }

    private fun handleSyncRequest(
        body: String,
        remoteIp: String,
        sharedSecret: String,
        policies: List<AppPolicy>,
        onChildHeartbeat: (String, String, Long, Int, Boolean, String, List<String>) -> Unit
    ): Pair<Int, String> {
        val obj = runCatching { JSONObject(body) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_json"}"""
        val payload = obj.optString("payload")
        val sig = obj.optString("sig")
        if (!ParentPinManager.verifyHmac(sharedSecret, payload, sig)) {
            return 403 to """{"ok":false,"error":"invalid_signature"}"""
        }
        val inner = runCatching { JSONObject(payload) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val now = System.currentTimeMillis()
        val devId = inner.optString("deviceId").take(64)
        val lastSeq = inner.optLong("lastSeq", 0L)
        val tamperArr = inner.optJSONArray("tampers")
        val tampers = buildList {
            if (tamperArr != null) {
                for (i in 0 until tamperArr.length().coerceAtMost(20)) {
                    add(tamperArr.optString(i))
                }
            }
        }
        onChildHeartbeat(
            devId,
            inner.optString("deviceName").ifBlank { "Child Phone" }.take(60),
            inner.optLong("todayUsageMinutes", 0L),
            inner.optInt("batteryPct", -1),
            inner.optBoolean("isCharging", false),
            remoteIp,
            tampers
        )
        val outCmds = JSONArray()
        pendingCommands.filter {
            (it.targetDeviceId == devId || it.targetDeviceId.isBlank()) &&
                !AntiCheatGuard.isReplayOrExpiredCommand(it.seq, lastSeq, it.issuedAtMs, it.expiresAtMs, now)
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
        val respPayload = JSONObject().apply {
            put("ok", true)
            put("serverTimeMs", now)
            put("policies", encodePolicies(policies))
            put("commands", outCmds)
        }.toString()
        val respSig = ParentPinManager.hmacSha256Hex(sharedSecret, respPayload)
        return 200 to JSONObject().apply {
            put("payload", respPayload)
            put("sig", respSig)
        }.toString()
    }

    suspend fun pairChildToParent(
        host: String,
        port: Int,
        code: String,
        deviceId: String,
        deviceName: String,
        model: String,
        batteryPct: Int,
        isCharging: Boolean
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyJson = JSONObject().apply {
                put("code", code.filter { it.isDigit() })
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("model", model)
                put("batteryPct", batteryPct)
                put("isCharging", isCharging)
            }.toString()
            val req = Request.Builder()
                .url("http://$host:$port/api/pair")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
                val obj = JSONObject(raw)
                if (!obj.optBoolean("ok")) error(obj.optString("error", "pair_failed"))
                obj.optString("secret") to obj.optString("familyName", "Family")
            }
        }
    }

    suspend fun syncChildWithParent(
        host: String,
        port: Int,
        sharedSecret: String,
        deviceId: String,
        deviceName: String,
        todayUsageMinutes: Long,
        batteryPct: Int,
        isCharging: Boolean,
        lastSeq: Long,
        tampers: List<String>
    ): LanSyncResponse = withContext(Dispatchers.IO) {
        runCatching {
            val innerPayload = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("todayUsageMinutes", todayUsageMinutes)
                put("batteryPct", batteryPct)
                put("isCharging", isCharging)
                put("lastSeq", lastSeq)
                put("sentAtMs", System.currentTimeMillis())
                put("tampers", JSONArray(tampers))
            }.toString()
            val sig = ParentPinManager.hmacSha256Hex(sharedSecret, innerPayload)
            val envelope = JSONObject().apply {
                put("payload", innerPayload)
                put("sig", sig)
            }.toString()
            val req = Request.Builder()
                .url("http://$host:$port/api/sync")
                .post(envelope.toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext LanSyncResponse(ok = false, error = "HTTP ${resp.code}")
                val env = JSONObject(resp.body?.string().orEmpty())
                val respPayload = env.optString("payload")
                val respSig = env.optString("sig")
                if (!ParentPinManager.verifyHmac(sharedSecret, respPayload, respSig)) {
                    return@withContext LanSyncResponse(ok = false, error = "signature_mismatch")
                }
                val obj = JSONObject(respPayload)
                val cmdArr = obj.optJSONArray("commands") ?: JSONArray()
                val cmds = buildList {
                    for (i in 0 until cmdArr.length()) {
                        val c = cmdArr.optJSONObject(i) ?: continue
                        add(
                            LanCommandPacket(
                                seq = c.optLong("seq"),
                                targetDeviceId = c.optString("targetDeviceId"),
                                type = CommandType.fromRaw(c.optString("type")),
                                payload = c.optString("payload"),
                                issuedAtMs = c.optLong("issuedAtMs"),
                                expiresAtMs = c.optLong("expiresAtMs")
                            )
                        )
                    }
                }
                LanSyncResponse(
                    ok = obj.optBoolean("ok"),
                    policies = decodePolicies(obj.optJSONArray("policies")),
                    commands = cmds,
                    serverTimeMs = obj.optLong("serverTimeMs")
                )
            }
        }.getOrElse { e ->
            LanSyncResponse(ok = false, error = e.message ?: "lan_unreachable")
        }
    }

    private fun encodePolicies(policies: List<AppPolicy>): JSONArray {
        val arr = JSONArray()
        policies.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("packageId", p.packageId)
                put("appLabel", p.appLabel)
                put("listType", p.listType)
                put("dailyLimitMinutes", p.dailyLimitMinutes)
                put("weeklyLimitMinutes", p.weeklyLimitMinutes)
                put("strictLocked", p.strictLocked)
                put("enabled", p.enabled)
                put("scheduleStartMin", p.scheduleStartMin)
                put("scheduleEndMin", p.scheduleEndMin)
                put("scheduleDaysMask", p.scheduleDaysMask)
            })
        }
        return arr
    }

    private fun decodePolicies(arr: JSONArray?): List<AppPolicy> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    AppPolicy(
                        id = o.optString("id"),
                        packageId = o.optString("packageId"),
                        appLabel = o.optString("appLabel"),
                        listType = o.optString("listType"),
                        dailyLimitMinutes = o.optLong("dailyLimitMinutes", 60L),
                        weeklyLimitMinutes = o.optLong("weeklyLimitMinutes", 420L),
                        strictLocked = o.optBoolean("strictLocked", false),
                        enabled = o.optBoolean("enabled", true),
                        scheduleStartMin = o.optLong("scheduleStartMin", 0L),
                        scheduleEndMin = o.optLong("scheduleEndMin", 1439L),
                        scheduleDaysMask = o.optLong("scheduleDaysMask", 127L)
                    )
                )
            }
        }
    }

    private fun registerNsdService(port: Int) {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                serviceName = "FocusParent"
                serviceType = SERVICE_TYPE
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) {}
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
            }
            nsdRegistrationListener = listener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun unregisterNsdService() {
        runCatching {
            nsdRegistrationListener?.let { nsdManager?.unregisterService(it) }
        }
        nsdRegistrationListener = null
    }

    companion object {
        private const val TAG = "LanSyncEngine"
        const val DEFAULT_PORT = 47831
        const val SERVICE_TYPE = "_focussync._tcp."

        fun buildLanQrUri(host: String, port: Int, code: String, secretHex: String, familyName: String): String {
            val encFamily = URLEncoder.encode(familyName.ifBlank { "Family" }, "UTF-8")
            return "focuslan://pair?host=$host&port=$port&code=$code&secret=$secretHex&family=$encFamily"
        }

        fun parseLanPairingInput(raw: String): LanPairingPayload? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("focuslan://pair", ignoreCase = true)) return null
            val query = trimmed.substringAfter("?", "")
            val params = query.split("&").mapNotNull { part ->
                val idx = part.indexOf("=")
                if (idx <= 0) null
                else part.substring(0, idx).lowercase() to URLDecoder.decode(part.substring(idx + 1), "UTF-8")
            }.toMap()
            val host = params["host"]?.takeIf { it.isNotBlank() } ?: return null
            val port = params["port"]?.toIntOrNull()?.coerceIn(1024, 65535) ?: DEFAULT_PORT
            val code = params["code"]?.filter { it.isDigit() }?.takeIf { it.length == 6 } ?: return null
            val secret = params["secret"].orEmpty()
            val family = params["family"].orEmpty().ifBlank { "Family" }
            return LanPairingPayload(host, port, code, secret, family)
        }

        fun getLocalIpv4Address(): String {
            return runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList()?.flatMap { it.inetAddresses.toList() }
                    ?.firstOrNull { addr ->
                        !addr.isLoopbackAddress && addr is Inet4Address
                    }?.hostAddress ?: "192.168.1.1"
            }.getOrDefault("192.168.1.1")
        }
    }
}
