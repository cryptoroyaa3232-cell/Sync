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
import com.example.data.local.ExtensionQuotaStore
import com.example.data.model.AppPolicy
import com.example.data.model.CommandType
import com.example.data.model.DeviceRecord
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.PolicyAckRecord
import com.example.data.model.PolicyAckState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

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
    val sharedUsage: Map<String, Long> = emptyMap(),
    val extensionState: ExtensionQuotaState? = null,
    val remoteLocked: Boolean? = null,
    val bedtimeEnabled: Boolean? = null,
    val bedtimeStartMin: Int? = null,
    val bedtimeEndMin: Int? = null,
    val serverTimeMs: Long = 0L,
    val rttMs: Long = -1L,
    val encrypted: Boolean = true
)

/**
 * Lightweight embedded HTTP LAN server + mDNS/NSD auto-discovery + AES-256-GCM encrypted client
 * for offline Parent <-> Child & Peer <-> Peer sync over home Wi-Fi or mobile Hotspot.
 */
class LanSyncEngine(private val context: Context) {

    @Volatile
    private var nsdExecutor: ExecutorService? = null
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var nsdManager: NsdManager? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
    private var nsdDiscoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var multicastReleaseJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val pendingCommands = ConcurrentLinkedQueue<LanCommandPacket>()
    private val seenMutations = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val nonceCache = LanCrypto.NonceCache()
    private val pairRateLimiter = LanCrypto.PairRateLimiter()
    private val peersMap = ConcurrentHashMap<String, LanDiscoveredPeer>()

    // Per-device today usage snapshot (deviceId -> (packageId -> minutesToday)) for offline shared quotas
    private val deviceQuotaReports = ConcurrentHashMap<String, Map<String, Long>>()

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

    fun updateLocalQuotaReport(deviceId: String, perAppMinutes: Map<String, Long>) {
        if (deviceId.isNotBlank()) {
            deviceQuotaReports[deviceId] = perAppMinutes
        }
    }

    fun aggregatedSharedUsage(): Map<String, Long> {
        val merged = HashMap<String, Long>()
        deviceQuotaReports.values.forEach { perPkg ->
            perPkg.forEach { (pkg, mins) ->
                merged[pkg] = (merged[pkg] ?: 0L) + mins.coerceAtLeast(0L)
            }
        }
        return merged
    }

    private fun ensureNsdExecutor(): ExecutorService {
        val existing = nsdExecutor
        if (existing != null && !existing.isShutdown) return existing
        return Executors.newSingleThreadExecutor { r ->
            Thread(r, "focus-nsd").apply { isDaemon = true }
        }.also { nsdExecutor = it }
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
        onIncomingAck: (PolicyAckRecord) -> Unit = {},
        onIncomingCommand: (LanCommandPacket) -> Unit = {},
        onSharedUsageUpdated: (Map<String, Long>) -> Unit = {},
        extensionStateProvider: () -> ExtensionQuotaState? = { null },
        onIncomingExtensionState: (ExtensionQuotaState) -> Unit = {}
    ) {
        stopParentServer()
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val ss = runCatching { ServerSocket(port) }.getOrElse { ServerSocket(0) }
                serverSocket = ss
                activePort = ss.localPort
                val devTag = Build.MODEL.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifBlank { "Node" }
                lastOwnServiceName = "Focus-$devTag-$activePort"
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
                            onIncomingAck = onIncomingAck,
                            onIncomingCommand = onIncomingCommand,
                            onSharedUsageUpdated = onSharedUsageUpdated,
                            extensionStateProvider = extensionStateProvider,
                            onIncomingExtensionState = onIncomingExtensionState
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
        runCatching { nsdExecutor?.shutdownNow() }
        nsdExecutor = null
    }

    fun startDiscovery(scope: CoroutineScope, ownDeviceId: String = "") {
        if (ownDeviceId.isNotBlank()) lastOwnDeviceId = ownDeviceId
        stopDiscovery()
        if (!isWifiOrHotspotConnected(context)) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wifi != null && multicastLock == null) {
                    multicastLock = wifi.createMulticastLock("focus_nsd_lock").apply {
                        setReferenceCounted(false)
                        acquire()
                    }
                    // Release MulticastLock after a bounded burst so Wi-Fi returns to low-power DTIM sleep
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
                    ensureNsdExecutor(),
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
        onIncomingAck: (PolicyAckRecord) -> Unit,
        onIncomingCommand: (LanCommandPacket) -> Unit,
        onSharedUsageUpdated: (Map<String, Long>) -> Unit,
        extensionStateProvider: () -> ExtensionQuotaState?,
        onIncomingExtensionState: (ExtensionQuotaState) -> Unit
    ) {
        socket.use { s ->
            // Allow enough headroom for PBKDF2 pairing verification on mid-range CPUs
            s.soTimeout = 15_000
            val req = LanProtocol.readHttpRequest(s.getInputStream()) ?: return
            if (req.errorStatus != null) {
                LanProtocol.writeHttpResponse(s.getOutputStream(), req.errorStatus, """{"ok":false,"error":"invalid_request"}""")
                return
            }
            val remoteIp = s.inetAddress?.hostAddress.orEmpty()
            val a11yOk = com.example.enforcement.FocusAccessibilityService.isConnected.value
            val (status, jsonResp) = when {
                req.method == "GET" && req.path == LanProtocol.PATH_PING -> 200 to JSONObject().apply {
                    put("ok", true)
                    put("family", familyNameProvider())
                    put("time", System.currentTimeMillis())
                    put("enc", "AES-256-GCM")
                    put("v", LanCrypto.PROTOCOL_VERSION)
                }.toString()

                req.method == "POST" && req.path == LanProtocol.PATH_PAIR -> LanProtocol.handlePair(
                    body = req.body,
                    remoteIp = remoteIp,
                    familyName = familyNameProvider(),
                    activeCodePair = activeCodeProvider(),
                    sharedSecret = sharedSecretProvider(),
                    policies = policiesProvider(),
                    rateLimiter = pairRateLimiter,
                    nonceCache = nonceCache,
                    onChildPaired = onChildPaired,
                    extensionStateProvider = extensionStateProvider
                )

                req.method == "POST" && req.path == LanProtocol.PATH_SYNC -> LanProtocol.handleSync(
                    body = req.body,
                    remoteIp = remoteIp,
                    sharedSecret = sharedSecretProvider(),
                    policies = policiesProvider(),
                    pendingCommands = pendingCommands,
                    sharedUsageProvider = { aggregatedSharedUsage() },
                    seenMutations = seenMutations,
                    nonceCache = nonceCache,
                    onHeartbeat = { hb ->
                        if (hb.deviceId.isNotBlank() && hb.perAppUsage.isNotEmpty()) {
                            deviceQuotaReports[hb.deviceId] = hb.perAppUsage.associate { it.packageId to it.minutesToday }
                            onSharedUsageUpdated(aggregatedSharedUsage())
                        }
                        onChildHeartbeat(
                            hb.deviceId,
                            hb.deviceName,
                            hb.todayUsageMinutes,
                            hb.batteryPct,
                            hb.isCharging,
                            hb.remoteIp,
                            hb.tampers
                        )
                    },
                    onIncomingPolicies = onIncomingPolicies,
                    extensionStateProvider = extensionStateProvider,
                    onIncomingExtensionState = onIncomingExtensionState
                )

                req.method == "POST" && req.path == LanProtocol.PATH_PUSH -> LanProtocol.handlePush(
                    body = req.body,
                    remoteIp = remoteIp,
                    sharedSecret = sharedSecretProvider(),
                    accessibilityEnabled = a11yOk,
                    seenMutations = seenMutations,
                    nonceCache = nonceCache,
                    onIncomingPolicies = onIncomingPolicies,
                    onIncomingExtensionState = onIncomingExtensionState
                )

                req.method == "POST" && req.path == LanProtocol.PATH_ACK -> LanProtocol.handleAck(
                    body = req.body,
                    sharedSecret = sharedSecretProvider(),
                    nonceCache = nonceCache,
                    onIncomingAck = onIncomingAck
                )

                req.method == "POST" && req.path == LanProtocol.PATH_COMMAND -> LanProtocol.handleCommand(
                    body = req.body,
                    sharedSecret = sharedSecretProvider(),
                    nonceCache = nonceCache,
                    onIncomingCommand = onIncomingCommand
                )

                else -> 404 to """{"ok":false,"error":"not_found"}"""
            }

            LanProtocol.writeHttpResponse(s.getOutputStream(), status, jsonResp)
        }
    }

    private data class LanHttpResp(val code: Int, val body: String) {
        val isSuccessful: Boolean get() = code in 200..299
    }

    private fun extractServerErrorCode(resp: LanHttpResp): String {
        val code = runCatching { JSONObject(resp.body).optString("error").trim() }.getOrDefault("")
        val allowed = setOf(
            "rate_limited", "pairing_unavailable", "invalid_or_expired_code",
            "invalid_code", "not_paired", "decryption_failed", "command_expired",
            "missing_salt", "bad_json", "bad_payload", "not_found"
        )
        return if (code in allowed) code else "HTTP ${resp.code}"
    }

    private fun executePrivateLanRequest(
        host: String,
        port: Int,
        method: String,
        path: String,
        body: String? = null,
        readTimeoutMs: Int = 6_000
    ): LanHttpResp {
        val cleanHost = sanitizeHost(host)
        require(isPrivateLanHost(cleanHost)) { "lan_non_private_host_blocked" }
        val safePort = port.coerceIn(1, 65535)
        val socket = Socket()
        return socket.use { s ->
            s.connect(java.net.InetSocketAddress(cleanHost, safePort), 4_000)
            s.soTimeout = readTimeoutMs
            val out = s.getOutputStream()
            val payloadBytes = body?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
            require(payloadBytes.size <= LanCrypto.MAX_BODY_BYTES) { "lan_request_too_large" }
            val header = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $cleanHost:$safePort\r\n")
                append("Connection: close\r\n")
                if (method == "POST") {
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${payloadBytes.size}\r\n")
                }
                append("\r\n")
            }.toByteArray(Charsets.US_ASCII)
            out.write(header)
            if (payloadBytes.isNotEmpty()) out.write(payloadBytes)
            out.flush()

            val input = java.io.BufferedInputStream(s.getInputStream())
            val headerBytes = java.io.ByteArrayOutputStream()
            var matchState = 0
            while (headerBytes.size() < 8192) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                matchState = when {
                    matchState == 0 && b == '\r'.code -> 1
                    matchState == 1 && b == '\n'.code -> 2
                    matchState == 2 && b == '\r'.code -> 3
                    matchState == 3 && b == '\n'.code -> 4
                    b == '\r'.code -> 1
                    else -> 0
                }
                if (matchState == 4) break
            }
            val headerText = headerBytes.toString(Charsets.US_ASCII.name())
            val lines = headerText.split("\r\n")
            val statusCode = lines.firstOrNull()
                ?.trim()
                ?.split(Regex("\\s+"))
                ?.getOrNull(1)
                ?.toIntOrNull() ?: 0
            val contentLength = lines.drop(1)
                .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(":")?.trim()?.toIntOrNull()

            val respOut = java.io.ByteArrayOutputStream()
            val buf = ByteArray(2048)
            var remaining = (contentLength ?: LanCrypto.MAX_BODY_BYTES).coerceAtMost(LanCrypto.MAX_BODY_BYTES)
            while (remaining > 0) {
                val read = input.read(buf, 0, minOf(buf.size, remaining))
                if (read <= 0) break
                respOut.write(buf, 0, read)
                remaining -= read
            }
            LanHttpResp(code = statusCode, body = respOut.toString(Charsets.UTF_8.name()))
        }
    }

    suspend fun sendPing(host: String, port: Int): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.nanoTime()
            val resp = executePrivateLanRequest(host, port, "GET", LanProtocol.PATH_PING, readTimeoutMs = 4_000)
            if (!resp.isSuccessful) error(extractServerErrorCode(resp))
            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        }
    }

    private suspend fun fetchServerTime(host: String, port: Int): Long = withContext(Dispatchers.IO) {
        runCatching {
            val resp = executePrivateLanRequest(host, port, "GET", LanProtocol.PATH_PING, readTimeoutMs = 4_000)
            if (!resp.isSuccessful) return@runCatching System.currentTimeMillis()
            JSONObject(resp.body).optLong("time", System.currentTimeMillis())
        }.getOrDefault(System.currentTimeMillis())
    }

    suspend fun sendInstantPush(
        host: String,
        port: Int,
        sharedSecret: String,
        policies: List<AppPolicy>,
        extensionState: ExtensionQuotaState? = null
    ): Result<List<PolicyAckRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            if (sharedSecret.isBlank()) error("not_paired")
            val key = LanCrypto.deriveSessionKey(sharedSecret)
            val innerPayload = JSONObject().apply {
                put("sentAtMs", System.currentTimeMillis())
                put("policies", LanProtocol.encodePolicies(policies))
                if (extensionState != null) {
                    put("extensions", ExtensionQuotaStore.encodeStateJson(extensionState, includeElapsedClock = false))
                }
            }.toString()
            val encBody = LanProtocol.buildEncryptedRequest(LanProtocol.PATH_PUSH, key, innerPayload)
            val resp = executePrivateLanRequest(host, port, "POST", LanProtocol.PATH_PUSH, encBody)
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val dec = LanProtocol.decryptResponse(LanProtocol.PATH_PUSH, key, resp.body)
                ?: error("decrypt_failed")
            val obj = JSONObject(dec.plaintext)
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
                            transport = "LAN_ENC",
                            accessibilityEnabled = a.optBoolean("accessibilityEnabled", false),
                            updatedAtEpochMs = a.optLong("ackAtEpochMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }
    }

    suspend fun sendInstantCommand(
        host: String,
        port: Int,
        sharedSecret: String,
        cmd: LanCommandPacket
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (sharedSecret.isBlank()) error("not_paired")
            val key = LanCrypto.deriveSessionKey(sharedSecret)
            val innerPayload = JSONObject().apply {
                put("seq", cmd.seq)
                put("targetDeviceId", cmd.targetDeviceId)
                put("type", cmd.type.name)
                put("payload", cmd.payload)
                put("issuedAtMs", cmd.issuedAtMs)
                put("expiresAtMs", cmd.expiresAtMs)
            }.toString()
            val encBody = LanProtocol.buildEncryptedRequest(LanProtocol.PATH_COMMAND, key, innerPayload)
            val resp = executePrivateLanRequest(host, port, "POST", LanProtocol.PATH_COMMAND, encBody)
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val dec = LanProtocol.decryptResponse(LanProtocol.PATH_COMMAND, key, resp.body)
                ?: error("decrypt_failed")
            JSONObject(dec.plaintext).optBoolean("ok", false)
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
            val digits = code.filter { it.isDigit() }
            if (digits.length != 6) error("invalid_code")
            val serverTimeMs = fetchServerTime(host, port)
            val salt = LanCrypto.randomBytes(LanCrypto.PAIR_SALT_BYTES)
            val saltB64 = LanCrypto.base64Encode(salt)
            val pairKey = LanCrypto.derivePairingKey(digits, salt)
            val bodyJson = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("model", model)
                put("batteryPct", batteryPct)
                put("isCharging", isCharging)
            }.toString()
            val encBody = LanProtocol.buildEncryptedRequest(
                path = LanProtocol.PATH_PAIR,
                keyBytes = pairKey,
                plaintextJson = bodyJson,
                ts = serverTimeMs,
                saltB64 = saltB64
            )
            val resp = executePrivateLanRequest(
                host = host,
                port = port,
                method = "POST",
                path = LanProtocol.PATH_PAIR,
                body = encBody,
                readTimeoutMs = 15_000
            )
            val raw = resp.body
            if (!resp.isSuccessful) error(extractServerErrorCode(resp))
            val respObj = JSONObject(raw)
            val respSaltB64 = respObj.optString("salt")
            val respSalt = LanCrypto.base64Decode(respSaltB64)
            val respKey = LanCrypto.derivePairingKey(digits, respSalt)
            val dec = LanProtocol.decryptResponse(LanProtocol.PATH_PAIR, respKey, raw)
                ?: error("pair_decrypt_failed")
            val obj = JSONObject(dec.plaintext)
            if (!obj.optBoolean("ok")) error(obj.optString("error", "pair_failed"))
            obj.optString("secret") to obj.optString("familyName", "Family")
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
        localPolicies: List<AppPolicy> = emptyList(),
        perAppUsage: List<LanQuotaEntry> = emptyList(),
        focusActive: Boolean = false,
        localExtensionState: ExtensionQuotaState? = null
    ): LanSyncResponse = withContext(Dispatchers.IO) {
        if (sharedSecret.isBlank()) return@withContext LanSyncResponse(ok = false, error = "not_paired")
        runCatching {
            val start = System.nanoTime()
            val key = LanCrypto.deriveSessionKey(sharedSecret)
            val innerPayload = JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceName", deviceName)
                put("todayUsageMinutes", todayUsageMinutes)
                put("batteryPct", batteryPct)
                put("isCharging", isCharging)
                put("lastSeq", lastSeq)
                put("focusActive", focusActive)
                put("sentAtMs", System.currentTimeMillis())
                put("tampers", JSONArray(tampers))
                if (localPolicies.isNotEmpty()) {
                    put("policies", LanProtocol.encodePolicies(localPolicies))
                }
                if (perAppUsage.isNotEmpty()) {
                    put("perAppUsage", LanProtocol.encodeQuotaEntries(perAppUsage))
                }
                if (localExtensionState != null) {
                    put("extensions", ExtensionQuotaStore.encodeStateJson(localExtensionState, includeElapsedClock = false))
                }
            }.toString()
            val encBody = LanProtocol.buildEncryptedRequest(LanProtocol.PATH_SYNC, key, innerPayload)
            val resp = executePrivateLanRequest(host, port, "POST", LanProtocol.PATH_SYNC, encBody, readTimeoutMs = 8_000)
            if (!resp.isSuccessful) return@withContext LanSyncResponse(ok = false, error = extractServerErrorCode(resp))
            val dec = LanProtocol.decryptResponse(LanProtocol.PATH_SYNC, key, resp.body)
                ?: return@withContext LanSyncResponse(ok = false, error = "decrypt_failed")
            val rtt = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            val obj = JSONObject(dec.plaintext)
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
                policies = LanProtocol.decodePolicies(obj.optJSONArray("policies")),
                commands = cmds,
                sharedUsage = LanProtocol.decodeSharedUsageMap(obj.optJSONObject("sharedUsage")),
                extensionState = ExtensionQuotaStore.decodeStateJson(obj.optJSONObject("extensions")),
                serverTimeMs = obj.optLong("serverTimeMs"),
                rttMs = rtt,
                encrypted = true
            )
        }.getOrElse { e ->
            LanSyncResponse(ok = false, error = e.message ?: "lan_unreachable")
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

        fun sanitizeHost(raw: String): String {
            return raw.filter { ch ->
                !ch.isWhitespace() &&
                    ch != '[' && ch != ']' &&
                    ch != '\u200B' && ch != '\u200C' && ch != '\u200D' &&
                    ch != '\u200E' && ch != '\u200F' &&
                    ch != '\u202A' && ch != '\u202B' && ch != '\u202C' &&
                    ch != '\u202D' && ch != '\u202E' &&
                    ch != '\u2066' && ch != '\u2067' && ch != '\u2068' && ch != '\u2069' &&
                    ch != '\uFEFF'
            }
        }

        fun parseHostPort(raw: String, fallbackPort: Int = DEFAULT_PORT): Pair<String, Int> {
            val cleaned = sanitizeHost(raw)
            val sep = cleaned.lastIndexOf(':')
            return if (sep > 0 && sep < cleaned.lastIndex) {
                val h = cleaned.substring(0, sep)
                val p = cleaned.substring(sep + 1).toIntOrNull()?.takeIf { it in 1024..65535 } ?: fallbackPort
                h to p
            } else {
                cleaned to fallbackPort
            }
        }

        fun isPrivateLanHost(host: String): Boolean {
            val clean = sanitizeHost(host)
            if (clean.equals("localhost", ignoreCase = true) || clean == "127.0.0.1") return true
            val parts = clean.split('.')
            if (parts.size != 4) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            return when {
                octets[0] == 10 -> true
                octets[0] == 192 && octets[1] == 168 -> true
                octets[0] == 172 && octets[1] in 16..31 -> true
                // Link-local APIPA used by some Wi-Fi Direct / P2P hotspots (exclude cloud metadata IP)
                octets[0] == 169 && octets[1] == 254 && !(octets[2] == 169 && octets[3] == 254) -> true
                else -> false
            }
        }

        fun isWifiOrHotspotConnected(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val active = cm?.activeNetwork
                val caps = if (active != null) cm.getNetworkCapabilities(active) else null
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) return@runCatching true
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) return@runCatching true
                // Hotspot (SoftAP) devices have a local ap/wlan IPv4 even when activeNetwork is cellular or null
                getLocalIpv4Address().isNotBlank()
            }.getOrDefault(false)
        }

        fun buildLanQrUri(host: String, port: Int, code: String, secretHex: String, familyName: String): String {
            val encFamily = URLEncoder.encode(familyName.ifBlank { "Family" }, "UTF-8")
            // Omit raw sharedSecret from QR URI — secret is exchanged exclusively inside the AES-256-GCM /api/pair response
            return "focuslan://pair?host=$host&port=$port&code=$code&v=2&family=$encFamily"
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
