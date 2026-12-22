package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.CommandType
import com.example.data.model.DeviceRecord
import com.example.data.model.DeviceRole
import com.example.data.model.DeviceStatus
import com.example.data.model.PolicyAckRecord
import com.example.data.model.PolicyAckState
import com.example.data.model.PolicyListType
import com.example.enforcement.AntiCheatGuard
import com.example.security.ParentPinManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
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

data class LanDiscoveredPeer(
    val serviceName: String,
    val host: String,
    val port: Int,
    val deviceId: String = "",
    val lastSeenMs: Long = System.currentTimeMillis()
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
    val serverTimeMs: Long = 0L,
    val rttMs: Long = -1L
)

/**
 * Hybrid embedded HTTP LAN server + mDNS/NSD auto-discovery + HMAC-signed push/sync client
 * for instant (<500ms) bidirectional Parent <-> Child & Peer <-> Peer lock synchronization
 * over home Wi-Fi or mobile Hotspot.
 */
class LanSyncEngine(private val context: Context) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val nsdExecutor = Executors.newSingleThreadExecutor()
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var nsdManager: NsdManager? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
    private var nsdDiscoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var multicastReleaseJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var activeCallbackScope: CoroutineScope? = null

    private val pendingCommands = ConcurrentLinkedQueue<LanCommandPacket>()
    private val seenMutations = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val peersMap = ConcurrentHashMap<String, LanDiscoveredPeer>()

    private val _discoveredPeers = MutableStateFlow<List<LanDiscoveredPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<LanDiscoveredPeer>> = _discoveredPeers.asStateFlow()

    var activePort: Int = DEFAULT_PORT
        private set

    private var lastOwnServiceName: String = ""
    private var lastOwnDeviceId: String = ""

    fun enqueueCommand(cmd: LanCommandPacket) {
        pendingCommands.add(cmd)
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
        onServerState: (Boolean, String?) -> Unit,
        onIncomingPolicies: (List<AppPolicy>, String) -> Unit = { _, _ -> },
        onIncomingAck: (PolicyAckRecord) -> Unit = {}
    ) {
        stopParentServer()
        activeCallbackScope = scope
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val ss = runCatching { ServerSocket(port) }.getOrElse { ServerSocket(0) }
                serverSocket = ss
                activePort = ss.localPort
                val devTag = android.os.Build.MODEL.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifBlank { "Node" }
                lastOwnServiceName = "Focus-$devTag-${activePort}"
                registerNsdService(activePort, lastOwnServiceName)
                startDiscovery(scope)
                registerNetworkWatcher(scope)
                val ip = getLocalIpv4Address()
                onServerState(true, if (ip.isNotBlank()) "$ip:$activePort" else ":$activePort")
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
                            onChildHeartbeat = onChildHeartbeat,
                            onIncomingPolicies = onIncomingPolicies,
                            onIncomingAck = onIncomingAck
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
        stopDiscovery()
        unregisterNetworkWatcher()
    }

    fun startDiscovery(scope: CoroutineScope, ownDeviceId: String = "") {
        if (ownDeviceId.isNotBlank()) lastOwnDeviceId = ownDeviceId
        stopDiscovery()
        scope.launch(Dispatchers.IO) {
            runCatching {
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wifi != null && multicastLock == null) {
                    multicastLock = wifi.createMulticastLock("focus_nsd_lock").apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                    // Release MulticastLock after a bounded burst so Wi-Fi can return to DTIM sleep
                    multicastReleaseJob?.cancel()
                    multicastReleaseJob = scope.launch(Dispatchers.IO) {
                        delay(MULTICAST_BURST_MS)
                        releaseMulticastLock()
                    }
                }
                val mgr = (nsdManager ?: context.getSystemService(Context.NSD_SERVICE) as? NsdManager) ?: return@launch
                nsdManager = mgr
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String?) {
                        Log.d(TAG, "NSD discovery started for $regType")
                    }

                    override fun onServiceFound(service: NsdServiceInfo?) {
                        val info = service ?: return
                        if (info.serviceType?.contains("_focussync") != true) return
                        if (info.serviceName == lastOwnServiceName) return
                        resolveDiscoveredService(mgr, info)
                    }

                    override fun onServiceLost(service: NsdServiceInfo?) {
                        val name = service?.serviceName ?: return
                        peersMap.remove(name)
                        _discoveredPeers.value = peersMap.values.sortedByDescending { it.lastSeenMs }
                    }

                    override fun onDiscoveryStopped(serviceType: String?) {}

                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                        Log.w(TAG, "NSD startDiscovery failed: $errorCode")
                    }

                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                }
                nsdDiscoveryListener = listener
                mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            }.onFailure { Log.w(TAG, "NSD discovery init error", it) }
        }
    }

    fun stopDiscovery() {
        multicastReleaseJob?.cancel()
        multicastReleaseJob = null
        runCatching {
            nsdDiscoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        }
        nsdDiscoveryListener = null
        releaseMulticastLock()
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun resolveDiscoveredService(mgr: NsdManager, info: NsdServiceInfo) {
        val ownIp = getLocalIpv4Address()
        val recordPeer: (NsdServiceInfo) -> Unit = { resolved ->
            val host = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                resolved.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                resolved.host?.hostAddress.orEmpty()
            }
            val port = resolved.port
            if (host.isNotBlank() && port in 1024..65535 && !(host == ownIp && port == activePort)) {
                val peer = LanDiscoveredPeer(
                    serviceName = resolved.serviceName.orEmpty(),
                    host = host,
                    port = port,
                    lastSeenMs = System.currentTimeMillis()
                )
                peersMap[peer.serviceName] = peer
                _discoveredPeers.value = peersMap.values.sortedByDescending { it.lastSeenMs }
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                mgr.registerServiceInfoCallback(
                    info,
                    nsdExecutor,
                    object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                        override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                            recordPeer(serviceInfo)
                        }
                        override fun onServiceLost() {
                            peersMap.remove(info.serviceName)
                            _discoveredPeers.value = peersMap.values.sortedByDescending { it.lastSeenMs }
                        }
                        override fun onServiceInfoCallbackUnregistered() {}
                    }
                )
            } else {
                @Suppress("DEPRECATION")
                mgr.resolveService(
                    info,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo?) {
                            if (serviceInfo != null) recordPeer(serviceInfo)
                        }
                    }
                )
            }
        }.onFailure { Log.w(TAG, "NSD resolve failed", it) }
    }

    private fun registerNetworkWatcher(scope: CoroutineScope) {
        unregisterNetworkWatcher()
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch(Dispatchers.IO) {
                        if (serverSocket != null && serverSocket?.isClosed == false) {
                            unregisterNsdService()
                            registerNsdService(activePort, lastOwnServiceName.ifBlank { "Focus-$activePort" })
                            startDiscovery(scope, lastOwnDeviceId)
                        }
                    }
                }
            }
            networkCallback = cb
            cm.registerNetworkCallback(req, cb)
        }
    }

    private fun unregisterNetworkWatcher() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            networkCallback?.let { cm.unregisterNetworkCallback(it) }
        }
        networkCallback = null
    }

    private fun handleClient(
        socket: Socket,
        familyNameProvider: () -> String,
        activeCodeProvider: () -> Pair<String, Long>,
        sharedSecretProvider: () -> String,
        policiesProvider: () -> List<AppPolicy>,
        onChildPaired: (DeviceRecord) -> Unit,
        onChildHeartbeat: (String, String, Long, Int, Boolean, String, List<String>) -> Unit,
        onIncomingPolicies: (List<AppPolicy>, String) -> Unit,
        onIncomingAck: (PolicyAckRecord) -> Unit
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
            val bodyChars = if (contentLength in 1..131_072) {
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
                    bodyChars, remoteIp, sharedSecretProvider(), policiesProvider(), onChildHeartbeat, onIncomingPolicies
                )

                method == "POST" && path == "/api/push" -> handlePushRequest(
                    bodyChars, remoteIp, sharedSecretProvider(), onIncomingPolicies
                )

                method == "POST" && path == "/api/ack" -> handleAckRequest(
                    bodyChars, sharedSecretProvider(), onIncomingAck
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
        onChildHeartbeat: (String, String, Long, Int, Boolean, String, List<String>) -> Unit,
        onIncomingPolicies: (List<AppPolicy>, String) -> Unit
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
            inner.optString("deviceName").ifBlank { "Peer Phone" }.take(60),
            inner.optLong("todayUsageMinutes", 0L),
            inner.optInt("batteryPct", -1),
            inner.optBoolean("isCharging", false),
            remoteIp,
            tampers
        )
        // Bidirectional sync: ingest peer's newer policies (HLC-checked downstream)
        val incomingPolicies = decodePolicies(inner.optJSONArray("policies"))
            .filter { p -> p.mutationId.isBlank() || seenMutations.add(p.mutationId) }
        if (incomingPolicies.isNotEmpty()) {
            trimSeenMutations()
            onIncomingPolicies(incomingPolicies, remoteIp)
        }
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

    private fun handlePushRequest(
        body: String,
        remoteIp: String,
        sharedSecret: String,
        onIncomingPolicies: (List<AppPolicy>, String) -> Unit
    ): Pair<Int, String> {
        val obj = runCatching { JSONObject(body) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_json"}"""
        val payload = obj.optString("payload")
        val sig = obj.optString("sig")
        if (sharedSecret.isNotBlank() && !ParentPinManager.verifyHmac(sharedSecret, payload, sig)) {
            return 403 to """{"ok":false,"error":"invalid_signature"}"""
        }
        val inner = runCatching { JSONObject(payload) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val incoming = decodePolicies(inner.optJSONArray("policies"))
            .filter { p -> p.mutationId.isBlank() || seenMutations.add(p.mutationId) }
        if (incoming.isNotEmpty()) {
            trimSeenMutations()
            onIncomingPolicies(incoming, remoteIp)
        }
        val ackArr = JSONArray()
        val a11yOk = com.example.enforcement.FocusAccessibilityService.isConnected.value
        incoming.forEach { p ->
            ackArr.put(JSONObject().apply {
                put("policyId", p.id)
                put("packageId", p.packageId)
                put("version", p.version)
                put("state", if (a11yOk) PolicyAckState.ENFORCED else PolicyAckState.DELIVERED)
                put("transport", "LAN")
                put("accessibilityEnabled", a11yOk)
                put("ackAtEpochMs", System.currentTimeMillis())
            })
        }
        return 200 to JSONObject().apply {
            put("ok", true)
            put("received", incoming.size)
            put("acks", ackArr)
            put("serverTimeMs", System.currentTimeMillis())
        }.toString()
    }

    private fun handleAckRequest(
        body: String,
        sharedSecret: String,
        onIncomingAck: (PolicyAckRecord) -> Unit
    ): Pair<Int, String> {
        val obj = runCatching { JSONObject(body) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_json"}"""
        val payload = obj.optString("payload")
        val sig = obj.optString("sig")
        if (sharedSecret.isNotBlank() && !ParentPinManager.verifyHmac(sharedSecret, payload, sig)) {
            return 403 to """{"ok":false,"error":"invalid_signature"}"""
        }
        val inner = runCatching { JSONObject(payload) }.getOrNull()
            ?: return 400 to """{"ok":false,"error":"bad_payload"}"""
        val ack = PolicyAckRecord(
            policyId = inner.optString("policyId"),
            packageId = inner.optString("packageId"),
            deviceId = inner.optString("deviceId"),
            deviceName = inner.optString("deviceName"),
            version = inner.optLong("version", 0L),
            state = inner.optString("state", PolicyAckState.DELIVERED),
            transport = "LAN",
            reason = inner.optString("reason"),
            accessibilityEnabled = inner.optBoolean("accessibilityEnabled", false),
            updatedAtEpochMs = inner.optLong("ackAtEpochMs", System.currentTimeMillis())
        )
        if (ack.policyId.isNotBlank()) onIncomingAck(ack)
        return 200 to """{"ok":true}"""
    }

    private fun trimSeenMutations() {
        if (seenMutations.size > 500) {
            seenMutations.clear()
        }
    }

    suspend fun sendPing(host: String, port: Int): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.nanoTime()
            val req = Request.Builder()
                .url("http://$host:$port/api/ping")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string()
                ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            }
        }
    }

    suspend fun sendInstantPush(
        host: String,
        port: Int,
        sharedSecret: String,
        policies: List<AppPolicy>
    ): Result<List<PolicyAckRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            val innerPayload = JSONObject().apply {
                put("sentAtMs", System.currentTimeMillis())
                put("policies", encodePolicies(policies))
            }.toString()
            val sig = if (sharedSecret.isNotBlank()) {
                ParentPinManager.hmacSha256Hex(sharedSecret, innerPayload)
            } else ""
            val envelope = JSONObject().apply {
                put("payload", innerPayload)
                put("sig", sig)
            }.toString()
            val req = Request.Builder()
                .url("http://$host:$port/api/push")
                .post(envelope.toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val raw = resp.body?.string().orEmpty()
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("acks") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val a = arr.optJSONObject(i) ?: continue
                        add(
                            PolicyAckRecord(
                                policyId = a.optString("policyId"),
                                packageId = a.optString("packageId"),
                                deviceId = host,
                                deviceName = host,
                                version = a.optLong("version", 0L),
                                state = a.optString("state", PolicyAckState.DELIVERED),
                                transport = "LAN",
                                accessibilityEnabled = a.optBoolean("accessibilityEnabled", false),
                                updatedAtEpochMs = a.optLong("ackAtEpochMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }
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
        tampers: List<String>,
        localPolicies: List<AppPolicy> = emptyList()
    ): LanSyncResponse = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.nanoTime()
            val innerPayload = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("todayUsageMinutes", todayUsageMinutes)
                put("batteryPct", batteryPct)
                put("isCharging", isCharging)
                put("lastSeq", lastSeq)
                put("sentAtMs", System.currentTimeMillis())
                put("tampers", JSONArray(tampers))
                if (localPolicies.isNotEmpty()) {
                    put("policies", encodePolicies(localPolicies))
                }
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
                val rtt = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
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
                    serverTimeMs = obj.optLong("serverTimeMs"),
                    rttMs = rtt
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

    private fun decodePolicies(arr: JSONArray?): List<AppPolicy> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val tArr = o.optJSONArray("targetDeviceIds") ?: JSONArray()
                val targets = buildList {
                    for (j in 0 until tArr.length()) {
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

    private fun registerNsdService(port: Int, serviceName: String) {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                this.serviceName = serviceName
                serviceType = SERVICE_TYPE
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) {
                    serviceInfo?.serviceName?.let { lastOwnServiceName = it }
                }
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                    Log.w(TAG, "NSD registration failed: $errorCode")
                }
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
        private const val MULTICAST_BURST_MS = 20_000L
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
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.orEmpty().lowercase()
                    if (name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("rmnet") ||
                        name.startsWith("ccmni") || name.startsWith("dummy") || name.startsWith("lo")
                    ) {
                        continue
                    }
                    val priority = when {
                        name.startsWith("wlan") || name.startsWith("wifi") -> 0
                        name.startsWith("ap") || name.startsWith("softap") || name.startsWith("swlan") || name.startsWith("rndis") -> 1
                        name.startsWith("eth") -> 2
                        else -> 3
                    }
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr.isLoopbackAddress || addr !is Inet4Address) continue
                        val ip = addr.hostAddress.orEmpty()
                        val isPrivate = ip.startsWith("192.168.") || ip.startsWith("10.") ||
                            Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\.").containsMatchIn(ip)
                        if (ip.isNotBlank() && !ip.startsWith("169.254.")) {
                            val score = priority * 2 + if (isPrivate) 0 else 1
                            candidates.add(score to ip)
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second ?: ""
            }.getOrDefault("")
        }
    }
}
