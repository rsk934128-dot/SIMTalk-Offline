package com.example.sim

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.WpsInfo
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.local.PacketType
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

enum class P2pLinkMode {
    IDLE,
    DISCOVERING,
    HOSTING_GROUP,
    CONNECTED
}

data class DiscoveredP2pPeer(
    val id: String,
    val deviceName: String,
    val deviceAddress: String,
    val peerNumber: String = "",
    val ipAddress: String? = null,
    val isWifiDirect: Boolean = true,
    val isConnected: Boolean = false,
    val statusLabel: String = "Available"
)

data class ConnectedP2pPeer(
    val nodeId: String,
    val peerNumber: String,
    val deviceName: String,
    val ipAddress: String,
    val port: Int = P2pWireCodec.TCP_PORT,
    val transportLabel: String = "Wi-Fi Direct (Free)",
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class ZeroCostP2pState(
    val isWifiP2pSupported: Boolean = true,
    val isWifiP2pEnabled: Boolean = false,
    val localNodeId: String = "",
    val localPeerNumber: String = "",
    val localDeviceName: String = "",
    val localIpAddress: String = "",
    val linkMode: P2pLinkMode = P2pLinkMode.IDLE,
    val isGroupOwner: Boolean = false,
    val statusText: String = "Ready for free peer-to-peer link",
    val discoveredPeers: List<DiscoveredP2pPeer> = emptyList(),
    val connectedPeers: List<ConnectedP2pPeer> = emptyList()
)

sealed interface P2pIncomingEvent {
    data class PeerConnected(val peer: ConnectedP2pPeer) : P2pIncomingEvent
    data class TextMessage(
        val senderNumber: String,
        val senderName: String,
        val packetType: PacketType,
        val body: String,
        val timestamp: Long
    ) : P2pIncomingEvent

    data class WalkieAudio(
        val senderNumber: String,
        val senderName: String,
        val channelNumber: Int,
        val channelName: String,
        val codecLabel: String,
        val bandLabel: String,
        val snrDb: Int,
        val isEncrypted: Boolean,
        val samples: ShortArray,
        val sampleRateHz: Int,
        val timestamp: Long
    ) : P2pIncomingEvent

    data class CallSignal(
        val action: String,
        val callId: String,
        val senderNumber: String,
        val senderName: String,
        val remoteIp: String
    ) : P2pIncomingEvent
}

data class P2pWireFrame(
    val type: String,
    val nodeId: String,
    val senderName: String = "",
    val senderNumber: String = "",
    val tcpPort: Int = P2pWireCodec.TCP_PORT,
    val packetType: String = PacketType.MSG.name,
    val body: String = "",
    val channelNumber: Int = 1,
    val channelName: String = "",
    val codecLabel: String = "",
    val bandLabel: String = "",
    val snrDb: Int = 20,
    val isEncrypted: Boolean = false,
    val sampleRateHz: Int = 16000,
    val pcmBase64: String = "",
    val callId: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

object P2pWireCodec {
    const val TCP_PORT = 49152
    const val UDP_DISCOVERY_PORT = 49153
    const val UDP_VOICE_PORT = 49154

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val adapter = moshi.adapter(P2pWireFrame::class.java)

    private const val BASE64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encodeFrame(frame: P2pWireFrame): String = adapter.toJson(frame)

    fun decodeFrame(rawJson: String): P2pWireFrame? = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) null else adapter.fromJson(trimmed)
    }.getOrNull()

    fun encodeSamplesToBase64(samples: ShortArray): String {
        if (samples.isEmpty()) return ""
        val bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val s = samples[i].toInt()
            bytes[i * 2] = (s and 0xFF).toByte()
            bytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
        }
        return encodeBase64(bytes)
    }

    fun decodeBase64ToSamples(b64: String): ShortArray {
        val bytes = decodeBase64(b64)
        if (bytes.size < 2) return ShortArray(0)
        val count = bytes.size / 2
        val out = ShortArray(count)
        for (i in 0 until count) {
            val lo = bytes[i * 2].toInt() and 0xFF
            val hi = bytes[i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    fun encodeBase64(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val b1 = if (i + 1 < input.size) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < input.size) input[i + 2].toInt() and 0xFF else 0
            out.append(BASE64_ALPHABET[(b0 ushr 2) and 0x3F])
            out.append(BASE64_ALPHABET[((b0 shl 4) or (b1 ushr 4)) and 0x3F])
            out.append(
                if (i + 1 < input.size) BASE64_ALPHABET[((b1 shl 2) or (b2 ushr 6)) and 0x3F]
                else '='
            )
            out.append(
                if (i + 2 < input.size) BASE64_ALPHABET[b2 and 0x3F]
                else '='
            )
            i += 3
        }
        return out.toString()
    }

    fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty() || clean.length % 4 != 0) return ByteArray(0)
        val padding = clean.takeLast(2).count { it == '=' }
        val outLen = (clean.length / 4) * 3 - padding
        if (outLen <= 0) return ByteArray(0)
        val out = ByteArray(outLen)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])
            if (c0 < 0 || c1 < 0 || c2 < 0 || c3 < 0) return ByteArray(0)
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            if (outIdx < outLen) out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (outIdx < outLen) out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            if (outIdx < outLen) out[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun decodeChar(ch: Char): Int = when (ch) {
        in 'A'..'Z' -> ch - 'A'
        in 'a'..'z' -> ch - 'a' + 26
        in '0'..'9' -> ch - '0' + 52
        '+' -> 62
        '/' -> 63
        else -> -1
    }
}

class ZeroCostP2pEngine(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val nodeId = UUID.randomUUID().toString().take(12)
    private val deviceName: String = listOfNotNull(
        Build.MANUFACTURER?.takeIf { it.isNotBlank() },
        Build.MODEL?.takeIf { it.isNotBlank() }
    ).joinToString(" ").ifBlank { "Android Phone" }

    private val wifiP2pManager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var wifiP2pChannel: WifiP2pManager.Channel? = null

    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var tcpServerJob: Job? = null
    private var udpListenerJob: Job? = null
    private var beaconJob: Job? = null
    private var receiverRegistered = false
    private var activeTcpPort: Int = P2pWireCodec.TCP_PORT

    private val _state = MutableStateFlow(
        ZeroCostP2pState(
            isWifiP2pSupported = wifiP2pManager != null,
            localNodeId = nodeId,
            localDeviceName = deviceName,
            localIpAddress = resolveBestLocalIpv4()
        )
    )
    val state: StateFlow<ZeroCostP2pState> = _state.asStateFlow()

    private val _incomingEvents = MutableSharedFlow<P2pIncomingEvent>(extraBufferCapacity = 64)
    val incomingEvents: SharedFlow<P2pIncomingEvent> = _incomingEvents.asSharedFlow()

    private val peerListListener = WifiP2pManager.PeerListListener { peers: WifiP2pDeviceList ->
        val wifiPeers = peers.deviceList.map { dev ->
            DiscoveredP2pPeer(
                id = dev.deviceAddress,
                deviceName = dev.deviceName.ifBlank { "SimTalk Device" },
                deviceAddress = dev.deviceAddress,
                isWifiDirect = true,
                isConnected = dev.status == WifiP2pDevice.CONNECTED,
                statusLabel = when (dev.status) {
                    WifiP2pDevice.CONNECTED -> "Connected"
                    WifiP2pDevice.INVITED -> "Invited"
                    WifiP2pDevice.FAILED -> "Failed"
                    WifiP2pDevice.UNAVAILABLE -> "Unavailable"
                    else -> "Available"
                }
            )
        }
        val lanPeers = _state.value.discoveredPeers.filter { !it.isWifiDirect }
        _state.value = _state.value.copy(
            discoveredPeers = (wifiPeers + lanPeers).distinctBy { it.id },
            statusText = if (wifiPeers.isEmpty()) {
                _state.value.statusText
            } else {
                "Found ${wifiPeers.size} nearby Wi-Fi Direct phone(s)"
            }
        )
    }

    private val connectionInfoListener = WifiP2pManager.ConnectionInfoListener { info: WifiP2pInfo ->
        if (!info.groupFormed) return@ConnectionInfoListener
        val ownerIp = info.groupOwnerAddress?.hostAddress.orEmpty()
        _state.value = _state.value.copy(
            linkMode = P2pLinkMode.CONNECTED,
            isGroupOwner = info.isGroupOwner,
            localIpAddress = resolveBestLocalIpv4().ifBlank {
                if (info.isGroupOwner) ownerIp else ""
            },
            statusText = if (info.isGroupOwner) {
                "Wi-Fi Direct Group Host active ($ownerIp)"
            } else {
                "Connected to Wi-Fi Direct Host ($ownerIp)"
            }
        )
        if (!info.isGroupOwner && ownerIp.isNotBlank()) {
            scope.launch {
                connectAndHello(ownerIp, P2pWireCodec.TCP_PORT, "Wi-Fi Direct (Free)")
            }
        } else {
            broadcastBeaconBurst(3)
        }
    }

    private val p2pReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val stateInt = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    val enabled = stateInt == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _state.value = _state.value.copy(isWifiP2pEnabled = enabled)
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    if (hasNearbyPermission()) {
                        runCatching {
                            wifiP2pChannel?.let { ch ->
                                wifiP2pManager?.requestPeers(ch, peerListListener)
                            }
                        }
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val connected = isP2pNetworkConnected(intent)
                    if (connected) {
                        runCatching {
                            wifiP2pChannel?.let { ch ->
                                wifiP2pManager?.requestConnectionInfo(ch, connectionInfoListener)
                            }
                        }
                    } else if (_state.value.connectedPeers.isEmpty()) {
                        _state.value = _state.value.copy(
                            linkMode = P2pLinkMode.IDLE,
                            isGroupOwner = false,
                            localIpAddress = resolveBestLocalIpv4()
                        )
                    }
                }
                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val device: WifiP2pDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE, WifiP2pDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                    }
                    if (device != null && device.deviceName.isNotBlank()) {
                        _state.value = _state.value.copy(localDeviceName = device.deviceName)
                    }
                }
            }
        }
    }

    fun start(localPeerNumber: String) {
        _state.value = _state.value.copy(
            localPeerNumber = localPeerNumber,
            localIpAddress = resolveBestLocalIpv4()
        )
        initWifiP2pChannelAndReceiver()
        startTcpServer()
        startUdpDiscoveryListener()
        startPeriodicLanBeacons()
    }

    fun updateLocalIdentity(localPeerNumber: String) {
        _state.value = _state.value.copy(
            localPeerNumber = localPeerNumber,
            localIpAddress = resolveBestLocalIpv4()
        )
        broadcastBeaconBurst(2)
    }

    fun stop() {
        tcpServerJob?.cancel()
        udpListenerJob?.cancel()
        beaconJob?.cancel()
        runCatching { serverSocket?.close() }
        runCatching { udpSocket?.close() }
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(p2pReceiver) }
            receiverRegistered = false
        }
    }

    @SuppressLint("MissingPermission")
    fun discoverPeers() {
        _state.value = _state.value.copy(
            localIpAddress = resolveBestLocalIpv4(),
            linkMode = if (_state.value.connectedPeers.isNotEmpty()) P2pLinkMode.CONNECTED else P2pLinkMode.DISCOVERING,
            statusText = "Scanning nearby phones (Wi-Fi Direct & Local Hotspot)..."
        )
        broadcastBeaconBurst(4)

        val manager = wifiP2pManager
        val channel = wifiP2pChannel
        if (manager == null || channel == null) {
            _state.value = _state.value.copy(
                statusText = "Scanning offline hotspot/Wi-Fi network for peers..."
            )
            return
        }
        if (!hasNearbyPermission()) {
            _state.value = _state.value.copy(
                statusText = "Grant Nearby Wi-Fi permission for Wi-Fi Direct discovery (Local Hotspot scan active)"
            )
            return
        }
        runCatching {
            manager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _state.value = _state.value.copy(
                        statusText = "Searching nearby phones via Wi-Fi Direct..."
                    )
                }

                override fun onFailure(reason: Int) {
                    _state.value = _state.value.copy(
                        statusText = wifiP2pFailureMessage("Wi-Fi Direct scan", reason)
                    )
                }
            })
        }
    }

    @SuppressLint("MissingPermission")
    fun createHostGroup() {
        val manager = wifiP2pManager
        val channel = wifiP2pChannel
        if (manager == null || channel == null) {
            broadcastBeaconBurst(4)
            _state.value = _state.value.copy(
                localIpAddress = resolveBestLocalIpv4(),
                statusText = "Hotspot/LAN listener active on ${_state.value.localIpAddress.ifBlank { "local IP" }}"
            )
            return
        }
        if (!hasNearbyPermission()) {
            _state.value = _state.value.copy(
                statusText = "Grant Nearby Wi-Fi permission to host Wi-Fi Direct group"
            )
            return
        }
        runCatching {
            manager.createGroup(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _state.value = _state.value.copy(
                        linkMode = P2pLinkMode.HOSTING_GROUP,
                        isGroupOwner = true,
                        statusText = "Hosting free Wi-Fi Direct group — other phone can tap Connect"
                    )
                    broadcastBeaconBurst(3)
                }

                override fun onFailure(reason: Int) {
                    _state.value = _state.value.copy(
                        statusText = wifiP2pFailureMessage("Host group", reason)
                    )
                }
            })
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(peer: DiscoveredP2pPeer) {
        if (!peer.isWifiDirect && !peer.ipAddress.isNullOrBlank()) {
            connectByIpAddress(peer.ipAddress)
            return
        }
        val manager = wifiP2pManager ?: return
        val channel = wifiP2pChannel ?: return
        if (!hasNearbyPermission()) {
            _state.value = _state.value.copy(
                statusText = "Grant Nearby Wi-Fi permission to connect via Wi-Fi Direct"
            )
            return
        }
        val config = WifiP2pConfig().apply {
            deviceAddress = peer.deviceAddress
            wps.setup = WpsInfo.PBC
        }
        _state.value = _state.value.copy(statusText = "Connecting to ${peer.deviceName}...")
        runCatching {
            manager.connect(channel, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _state.value = _state.value.copy(
                        statusText = "Invitation sent to ${peer.deviceName} — accept prompt if shown"
                    )
                }

                override fun onFailure(reason: Int) {
                    _state.value = _state.value.copy(
                        statusText = wifiP2pFailureMessage("Connect", reason)
                    )
                }
            })
        }
    }

    fun connectByIpAddress(rawIp: String, port: Int = P2pWireCodec.TCP_PORT) {
        val cleanIp = rawIp.trim()
        if (cleanIp.isBlank()) return
        _state.value = _state.value.copy(statusText = "Linking directly to $cleanIp...")
        scope.launch {
            val ok = connectAndHello(cleanIp, port, "Local Hotspot / Wi-Fi (Free)")
            if (!ok) {
                _state.value = _state.value.copy(
                    statusText = "Could not reach SimTalk on $cleanIp:$port (ensure app is open on both phones)"
                )
            }
        }
    }

    fun disconnectAll() {
        runCatching {
            wifiP2pChannel?.let { ch ->
                wifiP2pManager?.removeGroup(ch, null)
            }
        }
        _state.value = _state.value.copy(
            connectedPeers = emptyList(),
            linkMode = P2pLinkMode.IDLE,
            isGroupOwner = false,
            statusText = "Disconnected free P2P link"
        )
    }

    suspend fun sendFreeMessage(
        targetPeerNumber: String?,
        senderName: String,
        senderNumber: String,
        packetType: PacketType,
        body: String
    ): Boolean = withContext(Dispatchers.IO) {
        val targets = resolveTargetPeers(targetPeerNumber)
        if (targets.isEmpty()) return@withContext false

        val frame = P2pWireFrame(
            type = "MSG",
            nodeId = nodeId,
            senderName = senderName.ifBlank { deviceName },
            senderNumber = senderNumber,
            tcpPort = activeTcpPort,
            packetType = packetType.name,
            body = body,
            timestamp = System.currentTimeMillis()
        )
        var deliveredCount = 0
        targets.forEach { peer ->
            if (sendTcpFrame(peer.ipAddress, peer.port, frame)) {
                deliveredCount++
            }
        }
        deliveredCount > 0
    }

    suspend fun sendFreeWalkieAudio(
        targetPeerNumbers: Collection<String>,
        senderName: String,
        senderNumber: String,
        channelNumber: Int,
        channelName: String,
        codecLabel: String,
        bandLabel: String,
        snrDb: Int,
        isEncrypted: Boolean,
        samples: ShortArray,
        sampleRateHz: Int
    ): Int = withContext(Dispatchers.IO) {
        if (samples.isEmpty()) return@withContext 0
        val peers = _state.value.connectedPeers
        if (peers.isEmpty()) return@withContext 0

        val targets = if (targetPeerNumbers.isEmpty()) {
            peers
        } else {
            val matched = peers.filter { p ->
                targetPeerNumbers.any { it == p.peerNumber }
            }
            matched.ifEmpty { peers }
        }

        val frame = P2pWireFrame(
            type = "AUDIO",
            nodeId = nodeId,
            senderName = senderName.ifBlank { deviceName },
            senderNumber = senderNumber,
            tcpPort = activeTcpPort,
            channelNumber = channelNumber,
            channelName = channelName,
            codecLabel = codecLabel,
            bandLabel = bandLabel,
            snrDb = snrDb,
            isEncrypted = isEncrypted,
            sampleRateHz = sampleRateHz,
            pcmBase64 = P2pWireCodec.encodeSamplesToBase64(samples),
            timestamp = System.currentTimeMillis()
        )
        var delivered = 0
        targets.forEach { peer ->
            if (sendTcpFrame(peer.ipAddress, peer.port, frame)) {
                delivered++
            }
        }
        return@withContext delivered
    }

    suspend fun sendCallSignal(
        targetPeerNumber: String?,
        targetIp: String?,
        action: String,
        callId: String,
        senderNumber: String
    ): ConnectedP2pPeer? = withContext(Dispatchers.IO) {
        val peers = _state.value.connectedPeers
        val chosen = when {
            !targetIp.isNullOrBlank() -> peers.firstOrNull { it.ipAddress == targetIp }
            else -> resolveTargetPeers(targetPeerNumber).firstOrNull()
        } ?: return@withContext null

        val frame = P2pWireFrame(
            type = action,
            nodeId = nodeId,
            senderName = deviceName,
            senderNumber = senderNumber,
            tcpPort = activeTcpPort,
            callId = callId,
            timestamp = System.currentTimeMillis()
        )
        if (sendTcpFrame(chosen.ipAddress, chosen.port, frame)) chosen else null
    }

    fun findConnectedPeer(peerNumber: String): ConnectedP2pPeer? {
        if (peerNumber.isBlank()) return null
        return _state.value.connectedPeers.firstOrNull { it.peerNumber == peerNumber }
    }

    fun isPeerConnected(peerNumber: String): Boolean {
        if (peerNumber.isBlank()) return false
        return _state.value.connectedPeers.any { it.peerNumber == peerNumber }
    }

    private fun resolveTargetPeers(targetPeerNumber: String?): List<ConnectedP2pPeer> {
        val peers = _state.value.connectedPeers
        if (peers.isEmpty()) return emptyList()
        if (targetPeerNumber.isNullOrBlank()) return peers
        return peers.filter { it.peerNumber == targetPeerNumber }
            .ifEmpty { if (peers.size == 1) peers else emptyList() }
    }

    private fun initWifiP2pChannelAndReceiver() {
        val manager = wifiP2pManager ?: return
        if (wifiP2pChannel == null) {
            wifiP2pChannel = runCatching {
                manager.initialize(appContext, Looper.getMainLooper(), null)
            }.getOrNull()
        }
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                appContext,
                p2pReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    private fun startTcpServer() {
        if (tcpServerJob?.isActive == true) return
        tcpServerJob = scope.launch {
            val ss = runCatching { ServerSocket(P2pWireCodec.TCP_PORT) }.getOrElse {
                runCatching { ServerSocket(0) }.getOrNull()
            } ?: return@launch
            serverSocket = ss
            activeTcpPort = ss.localPort
            while (isActive && !ss.isClosed) {
                val client = runCatching { ss.accept() }.getOrNull() ?: continue
                launch {
                    handleIncomingSocket(client)
                }
            }
        }
    }

    private fun handleIncomingSocket(socket: Socket) {
        val remoteIp = socket.inetAddress?.hostAddress.orEmpty()
        socket.use { s ->
            runCatching {
                s.soTimeout = 10_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val line = reader.readLine() ?: return
                if (line.length > 4_000_000) return
                val frame = P2pWireCodec.decodeFrame(line) ?: return
                if (frame.nodeId == nodeId) return
                processIncomingFrame(frame, remoteIp)
            }
        }
    }

    private fun processIncomingFrame(frame: P2pWireFrame, remoteIp: String) {
        val peerNumber = frame.senderNumber.ifBlank { "9900${frame.nodeId.takeLast(4)}" }
        val peerName = frame.senderName.ifBlank { "SimTalk Peer" }
        val transport = if (remoteIp.startsWith("192.168.49.")) {
            "Wi-Fi Direct (Free)"
        } else {
            "Local Wi-Fi / Hotspot (Free)"
        }
        val alreadyKnown = _state.value.connectedPeers.any { it.nodeId == frame.nodeId }
        val connectedPeer = ConnectedP2pPeer(
            nodeId = frame.nodeId,
            peerNumber = peerNumber,
            deviceName = peerName,
            ipAddress = remoteIp,
            port = frame.tcpPort.takeIf { it in 1024..65535 } ?: P2pWireCodec.TCP_PORT,
            transportLabel = transport,
            lastSeenMs = System.currentTimeMillis()
        )
        registerConnectedPeer(connectedPeer)

        when (frame.type) {
            "HELLO" -> {
                if (!alreadyKnown && remoteIp.isNotBlank()) {
                    scope.launch {
                        sendTcpFrame(
                            remoteIp,
                            connectedPeer.port,
                            buildHelloFrame()
                        )
                    }
                }
            }
            "MSG" -> {
                val pType = runCatching { PacketType.valueOf(frame.packetType) }
                    .getOrDefault(PacketType.MSG)
                _incomingEvents.tryEmit(
                    P2pIncomingEvent.TextMessage(
                        senderNumber = peerNumber,
                        senderName = peerName,
                        packetType = pType,
                        body = frame.body,
                        timestamp = frame.timestamp
                    )
                )
            }
            "AUDIO" -> {
                val samples = P2pWireCodec.decodeBase64ToSamples(frame.pcmBase64)
                if (samples.isNotEmpty()) {
                    _incomingEvents.tryEmit(
                        P2pIncomingEvent.WalkieAudio(
                            senderNumber = peerNumber,
                            senderName = peerName,
                            channelNumber = frame.channelNumber,
                            channelName = frame.channelName.ifBlank { "Channel ${frame.channelNumber}" },
                            codecLabel = frame.codecLabel.ifBlank { "AMR-WB" },
                            bandLabel = frame.bandLabel.ifBlank { "Wi-Fi Direct Free" },
                            snrDb = frame.snrDb,
                            isEncrypted = frame.isEncrypted,
                            samples = samples,
                            sampleRateHz = frame.sampleRateHz.coerceIn(8000, 48000),
                            timestamp = frame.timestamp
                        )
                    )
                }
            }
            "CALL_INVITE", "CALL_ACCEPT", "CALL_REJECT", "CALL_END" -> {
                _incomingEvents.tryEmit(
                    P2pIncomingEvent.CallSignal(
                        action = frame.type,
                        callId = frame.callId,
                        senderNumber = peerNumber,
                        senderName = peerName,
                        remoteIp = remoteIp
                    )
                )
            }
        }
    }

    private fun registerConnectedPeer(peer: ConnectedP2pPeer) {
        val current = _state.value.connectedPeers.filterNot {
            it.nodeId == peer.nodeId || it.ipAddress == peer.ipAddress
        }
        val updated = listOf(peer) + current
        _state.value = _state.value.copy(
            connectedPeers = updated,
            linkMode = P2pLinkMode.CONNECTED,
            localIpAddress = resolveBestLocalIpv4(),
            statusText = "Connected free to ${peer.deviceName} (${peer.transportLabel})"
        )
        _incomingEvents.tryEmit(P2pIncomingEvent.PeerConnected(peer))
    }

    private suspend fun connectAndHello(
        ip: String,
        port: Int,
        transportLabel: String
    ): Boolean = withContext(Dispatchers.IO) {
        val sent = sendTcpFrame(ip, port, buildHelloFrame())
        if (sent) {
            _state.value = _state.value.copy(
                linkMode = P2pLinkMode.CONNECTED,
                statusText = "Linked via $transportLabel ($ip)"
            )
        }
        sent
    }

    private fun sendTcpFrame(ip: String, port: Int, frame: P2pWireFrame): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 3500)
                socket.soTimeout = 5000
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                writer.write(P2pWireCodec.encodeFrame(frame))
                writer.newLine()
                writer.flush()
            }
            true
        }.getOrDefault(false)
    }

    private fun startUdpDiscoveryListener() {
        if (udpListenerJob?.isActive == true) return
        udpListenerJob = scope.launch {
            val sock = runCatching {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(P2pWireCodec.UDP_DISCOVERY_PORT))
                }
            }.getOrNull() ?: return@launch
            udpSocket = sock
            val buf = ByteArray(2048)
            while (isActive && !sock.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                val received = runCatching {
                    sock.receive(packet)
                    true
                }.getOrDefault(false)
                if (!received) continue
                val remoteIp = packet.address?.hostAddress.orEmpty()
                if (remoteIp.isBlank()) continue
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val frame = P2pWireCodec.decodeFrame(text) ?: continue
                if (frame.nodeId == nodeId || frame.type != "BEACON") continue

                val peerNumber = frame.senderNumber.ifBlank { "9900${frame.nodeId.takeLast(4)}" }
                val peerName = frame.senderName.ifBlank { "SimTalk Peer" }
                val existingWifi = _state.value.discoveredPeers.filter { it.isWifiDirect }
                val existingLan = _state.value.discoveredPeers.filter { !it.isWifiDirect && it.id != remoteIp }
                val lanEntry = DiscoveredP2pPeer(
                    id = remoteIp,
                    deviceName = peerName,
                    deviceAddress = remoteIp,
                    peerNumber = peerNumber,
                    ipAddress = remoteIp,
                    isWifiDirect = false,
                    isConnected = _state.value.connectedPeers.any { it.ipAddress == remoteIp },
                    statusLabel = "Hotspot / Local Wi-Fi ($remoteIp)"
                )
                _state.value = _state.value.copy(
                    discoveredPeers = existingWifi + listOf(lanEntry) + existingLan
                )
                if (_state.value.connectedPeers.none { it.ipAddress == remoteIp }) {
                    connectAndHello(
                        remoteIp,
                        frame.tcpPort.takeIf { it in 1024..65535 } ?: P2pWireCodec.TCP_PORT,
                        "Local Wi-Fi / Hotspot (Free)"
                    )
                }
            }
        }
    }

    private fun startPeriodicLanBeacons() {
        if (beaconJob?.isActive == true) return
        beaconJob = scope.launch {
            while (isActive) {
                if (hasLocalNetworkLink()) {
                    sendUdpBeaconOnce()
                }
                delay(4000L)
            }
        }
    }

    private fun broadcastBeaconBurst(count: Int) {
        scope.launch {
            repeat(count) {
                sendUdpBeaconOnce()
                delay(450L)
            }
        }
    }

    private fun sendUdpBeaconOnce() {
        val frame = P2pWireFrame(
            type = "BEACON",
            nodeId = nodeId,
            senderName = deviceName,
            senderNumber = _state.value.localPeerNumber,
            tcpPort = activeTcpPort
        )
        val bytes = P2pWireCodec.encodeFrame(frame).toByteArray(Charsets.UTF_8)
        val targets = collectBroadcastAddresses()
        runCatching {
            DatagramSocket().use { ds ->
                ds.broadcast = true
                targets.forEach { addr ->
                    runCatching {
                        ds.send(DatagramPacket(bytes, bytes.size, addr, P2pWireCodec.UDP_DISCOVERY_PORT))
                    }
                }
            }
        }
    }

    private fun buildHelloFrame(): P2pWireFrame = P2pWireFrame(
        type = "HELLO",
        nodeId = nodeId,
        senderName = deviceName,
        senderNumber = _state.value.localPeerNumber,
        tcpPort = activeTcpPort
    )

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val out = linkedSetOf<InetAddress>()
        runCatching { out.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                iface.interfaceAddresses.forEach { ia ->
                    ia.broadcast?.let { out.add(it) }
                }
            }
        }
        return out.toList()
    }

    private fun resolveBestLocalIpv4(): String {
        return runCatching {
            val candidates = mutableListOf<String>()
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                iface.inetAddresses.toList().forEach { addr ->
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress.orEmpty()
                        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                            candidates.add(host)
                        }
                    }
                }
            }
            candidates.firstOrNull { it.startsWith("192.168.49.") }
                ?: candidates.firstOrNull { it.startsWith("192.168.") }
                ?: candidates.firstOrNull().orEmpty()
        }.getOrDefault("")
    }

    private fun hasLocalNetworkLink(): Boolean {
        if (resolveBestLocalIpv4().isNotBlank()) return true
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun hasNearbyPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            android.Manifest.permission.ACCESS_FINE_LOCATION
        }
        return ContextCompat.checkSelfPermission(appContext, perm) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun isP2pNetworkConnected(intent: Intent): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val netInfo = intent.getParcelableExtra<android.net.NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)
            if (netInfo != null) return netInfo.isConnected
        }
        @Suppress("DEPRECATION")
        val legacyInfo = intent.getParcelableExtra<android.net.NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)
        return legacyInfo?.isConnected == true
    }

    private fun wifiP2pFailureMessage(action: String, reason: Int): String {
        val reasonStr = when (reason) {
            WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct unsupported (use Offline Hotspot connect)"
            WifiP2pManager.BUSY -> "Wi-Fi radio busy — wait a moment and retry"
            WifiP2pManager.ERROR -> "Turn ON Wi-Fi and try again"
            else -> "Code $reason"
        }
        return "$action: $reasonStr"
    }
}
