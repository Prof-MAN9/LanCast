package com.example.server

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.castor.YouTubeClientHeaders
import com.example.model.AudioQualityPreset
import com.example.model.BitrateSample
import com.example.model.ConnectedClientInfo
import com.example.model.DeviceClass
import com.example.model.ResilienceConfig
import com.example.model.ResilienceTelemetry
import com.example.model.SecurityConfig
import com.example.model.ServerEvent
import com.example.model.ServerHealthState
import com.example.model.StreamStatus
import com.example.model.TransportMode
import com.example.util.DiagnosticLogger
import com.example.util.SyncCodeUtils
import com.example.webrtc.WebRtcHostEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class ReceiverProgress(
    val positionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val isPaused: Boolean = false,
)

data class CachedFrame(
    val seq: Long,
    val timestampMs: Long,
    val jpegBytes: ByteArray,
)

/**
 * Embedded HTTP/1.1 + WebSocket (Signaling/Control/Audio ONLY) + WebRTC Host Signaling +
 * Dedicated /audio.pcm + MJPEG Legacy Fallback + HLS/MP4 Proxy + Pairing & Diagnostics API.
 *
 * Raw binary JPEG-over-WebSocket has been removed to eliminate TCP head-of-line lag.
 * Real low-latency video uses hardware-accelerated WebRTC (shared VideoTrack across peers)
 * with zero-blocking MJPEG fallback for older Smart TV browsers.
 */
class LanStreamServer(
    appContext: Context,
    private val defaultPort: Int = 8080,
) {
    private val tag = "LanStreamServer"
    private val context: Context = appContext.applicationContext
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()
    private var heartbeatScheduler: ScheduledExecutorService? = null
    private val secureRandom = SecureRandom()

    private val wsClients = CopyOnWriteArrayList<WsClient>()
    private val mjpegClients = CopyOnWriteArrayList<MjpegClient>()
    private val audioHttpClients = CopyOnWriteArrayList<AudioHttpClient>()
    private val clientRegistry = ConcurrentHashMap<String, ClientMeta>()
    private val validTokens = ConcurrentHashMap<String, Long>()
    private val failedAuthByIp = ConcurrentHashMap<String, AuthAttempt>()

    private val frameRingLock = Any()
    private val frameRing = ArrayDeque<CachedFrame>(16)
    private val frameSeq = AtomicLong(0L)
    private val audioSeq = AtomicInteger(0)
    private val audioPacketsSent = AtomicLong(0L)

    private val eventsLock = Any()
    private val eventSeq = AtomicLong(0L)
    private val serverEventsRing = ArrayDeque<ServerEvent>(60)

    private val bitrateLock = Any()
    private val bitrateRing = ArrayDeque<BitrateSample>(64)

    private val droppedFrames = AtomicLong(0L)
    private val staleEvictions = AtomicInteger(0)
    private val serverRestarts = AtomicInteger(0)
    private val reconnectEvents = AtomicInteger(0)

    val webRtcEngine: WebRtcHostEngine = WebRtcHostEngine(
        appContext = appContext.applicationContext,
        onSignalIce = { clientId, candJson ->
            sendTextToClient(
                clientId,
                JSONObject().apply {
                    put("type", "rtc_ice")
                    put("candidate", candJson)
                }.toString(),
            )
        },
        onSignalAnswer = { clientId, sdp ->
            httpAnswerWaiters.remove(clientId)?.invoke(sdp)
            sendTextToClient(
                clientId,
                JSONObject().apply {
                    put("type", "rtc_answer")
                    put("sdp", sdp)
                }.toString(),
            )
        },
        onPeerStateChanged = { clientId, state ->
            val meta = clientRegistry[clientId]
            if (state == "CONNECTED" || state == "COMPLETED") {
                if (meta != null) clientRegistry[clientId] = meta.copy(transport = "WebRTC")
                logEvent("OK", "WEBRTC", "${meta?.name ?: clientId} connected via WebRTC")
            } else if (state == "FAILED" || state == "DISCONNECTED" || state == "CLOSED") {
                logEvent("WARN", "WEBRTC", "${meta?.name ?: clientId} WebRTC state: $state")
            }
            updateViewerCount()
        },
        onLog = { level, message -> logEvent(level, "WEBRTC", message) },
    )

    private data class ClientMeta(
        val id: String,
        val name: String,
        val ip: String,
        val deviceClass: DeviceClass,
        val transport: String,
        val rttMs: Int? = null,
        val offloadActive: Boolean = false,
        val connectedAtMs: Long = System.currentTimeMillis(),
    )

    private data class AuthAttempt(
        val failures: Int,
        val lockedUntilMs: Long,
    )

    private val _viewerCount = MutableStateFlow(0)
    val viewerCount: StateFlow<Int> = _viewerCount.asStateFlow()

    private val _serverPort = MutableStateFlow(defaultPort)
    val serverPort: StateFlow<Int> = _serverPort.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _receiverProgress = MutableStateFlow(ReceiverProgress())
    val receiverProgress: StateFlow<ReceiverProgress> = _receiverProgress.asStateFlow()

    private val _resilienceTelemetry = MutableStateFlow(ResilienceTelemetry())
    val resilienceTelemetry: StateFlow<ResilienceTelemetry> = _resilienceTelemetry.asStateFlow()

    private val _connectedClients = MutableStateFlow<List<ConnectedClientInfo>>(emptyList())
    val connectedClients: StateFlow<List<ConnectedClientInfo>> = _connectedClients.asStateFlow()

    private val _serverEvents = MutableStateFlow<List<ServerEvent>>(emptyList())
    val serverEvents: StateFlow<List<ServerEvent>> = _serverEvents.asStateFlow()

    private val _bitrateHistory = MutableStateFlow<List<BitrateSample>>(emptyList())
    val bitrateHistory: StateFlow<List<BitrateSample>> = _bitrateHistory.asStateFlow()

    val localMediaStore: LocalMediaStore = LocalMediaStore(appContext.applicationContext)

    private val _castErrorSignal = MutableStateFlow(0L)
    val castErrorSignal: StateFlow<Long> = _castErrorSignal.asStateFlow()

    private val _castEndedSignal = MutableStateFlow(0L)
    val castEndedSignal: StateFlow<Long> = _castEndedSignal.asStateFlow()

    private val _youtubeErrorSignal = MutableStateFlow(0L to "")
    val youtubeErrorSignal: StateFlow<Pair<Long, String>> = _youtubeErrorSignal.asStateFlow()

    @Volatile
    private var resilienceConfig: ResilienceConfig = ResilienceConfig()

    @Volatile
    private var securityConfig: SecurityConfig = SecurityConfig()

    @Volatile
    private var audioQuality: AudioQualityPreset = AudioQualityPreset.HIFI_48K_STEREO

    @Volatile
    private var receiverOffloadEnabled: Boolean = false

    @Volatile
    private var diagnosticsEnabled: Boolean = false

    @Volatile
    private var localIp: String = "127.0.0.1"

    @Volatile
    private var currentStatus: StreamStatus = StreamStatus.IDLE

    @Volatile
    private var isMirroring: Boolean = false

    @Volatile
    private var actualFps: Int = 0

    @Volatile
    private var bitrateMbps: Float = 0f

    @Volatile
    private var audioHealthState: String = "Standby"

    @Volatile
    private var castActive: Boolean = false

    @Volatile
    private var castTitle: String = ""

    @Volatile
    private var castStreamUrl: String = ""

    @Volatile
    private var castDirectUrl: String = ""

    @Volatile
    private var castAudioUrl: String = ""

    @Volatile
    private var castDirectAudioUrl: String = ""

    @Volatile
    private var castIsHls: Boolean = false

    @Volatile
    private var castMediaKind: String = "VIDEO"

    @Volatile
    private var castBoardTitle: String = ""

    @Volatile
    private var castBoardBody: String = ""

    @Volatile
    private var castBoardConfigJson: String = ""

    @Volatile
    private var castLoop: Boolean = false

    @Volatile
    private var castSpeed: Float = 1.0f

    @Volatile
    private var castIsRelativeProxy: Boolean = false

    @Volatile
    private var castYoutubeVideoId: String = ""

    @Volatile
    private var castYoutubePlaylistId: String = ""

    @Volatile
    private var castYoutubeStartSec: Long = 0L

    @Volatile
    private var castWebReloadNonce: Long = 0L

    @Volatile
    private var internalLoopbackToken: String? = null

    @Volatile
    private var lastStateBroadcastMs: Long = 0L

    @Volatile
    private var lastStateSignature: String = ""

    @Volatile
    private var lastHeartbeatMs: Long = 0L

    @Volatile
    private var healthState: ServerHealthState = ServerHealthState.OFFLINE

    @Volatile
    private var themePalette: com.example.ui.theme.LanCastThemePalette = com.example.ui.theme.LanCastThemePalette.DEFAULT

    private val winningProxyProfileByHost = ConcurrentHashMap<String, String>()
    @Volatile
    private var cachedHlsJsBytes: ByteArray? = null

    private val proxyClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getCurrentSyncCode(): String = SyncCodeUtils.encodeEndpoint(localIp, _serverPort.value)

    fun hasMjpegViewers(): Boolean = mjpegClients.isNotEmpty()

    fun hasAudioListeners(): Boolean = wsClients.isNotEmpty() || audioHttpClients.isNotEmpty()

    fun hasTvViewer(): Boolean = clientRegistry.values.any { it.deviceClass == DeviceClass.TV }

    fun setDiagnosticsEnabled(enabled: Boolean) {
        val changed = this.diagnosticsEnabled != enabled
        this.diagnosticsEnabled = enabled
        DiagnosticLogger.setEnabled(enabled)
        if (changed) broadcastState(force = true)
    }

    fun logEvent(level: String, category: String, message: String) {
        DiagnosticLogger.logApp(level, category, message)
        val evt = ServerEvent(
            id = eventSeq.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = category,
            message = message,
        )
        val snapshot = synchronized(eventsLock) {
            while (serverEventsRing.size >= 50) serverEventsRing.pollFirst()
            serverEventsRing.addLast(evt)
            serverEventsRing.toList().asReversed()
        }
        _serverEvents.value = snapshot
    }

    fun recordBitrateSample(fps: Int, mbps: Float) {
        val sample = BitrateSample(System.currentTimeMillis(), fps, mbps)
        val snapshot = synchronized(bitrateLock) {
            while (bitrateRing.size >= 60) bitrateRing.pollFirst()
            bitrateRing.addLast(sample)
            bitrateRing.toList()
        }
        _bitrateHistory.value = snapshot
    }

    fun updateResilienceConfig(config: ResilienceConfig) {
        this.resilienceConfig = config
        webRtcEngine.stunFallbackEnabled = config.stunFallbackEnabled
        webRtcEngine.maxPeers = config.maxConcurrentClients.coerceIn(1, 16)
        trimRingBuffer()
        publishResilienceTelemetry()
        broadcastState(force = true)
    }

    fun updateSecurityConfig(config: SecurityConfig) {
        val changed = this.securityConfig != config
        this.securityConfig = config
        if (changed) {
            validTokens.clear()
            failedAuthByIp.clear()
            logEvent("INFO", "AUTH", if (config.isLockActive) "PIN lock enabled; sessions reset" else "PIN lock disabled")
            if (config.isLockActive) {
                kickAllClientsInternal()
            } else {
                broadcastState(force = true)
            }
        }
    }

    fun updateStreamOptions(audioPreset: AudioQualityPreset, receiverOffload: Boolean) {
        val changed = this.audioQuality != audioPreset || this.receiverOffloadEnabled != receiverOffload
        this.audioQuality = audioPreset
        this.receiverOffloadEnabled = receiverOffload
        if (changed) broadcastState(force = true)
    }

    fun updateAudioHealth(state: String) {
        this.audioHealthState = state
    }

    fun kickClient(clientId: String) {
        var removedAny = false
        webRtcEngine.closePeer(clientId)
        wsClients.filter { it.clientId == clientId }.forEach {
            wsClients.remove(it)
            it.close()
            removedAny = true
        }
        mjpegClients.filter { it.clientId == clientId }.forEach {
            mjpegClients.remove(it)
            it.close()
            removedAny = true
        }
        audioHttpClients.filter { it.clientId == clientId }.forEach {
            audioHttpClients.remove(it)
            it.close()
            removedAny = true
        }
        clientRegistry.remove(clientId)
        if (removedAny) {
            logEvent("INFO", "CLIENT", "Disconnected $clientId")
            updateViewerCount()
        }
    }

    private fun kickAllClientsInternal() {
        webRtcEngine.closeAllPeers()
        wsClients.forEach { it.close() }
        wsClients.clear()
        mjpegClients.forEach { it.close() }
        mjpegClients.clear()
        audioHttpClients.forEach { it.close() }
        audioHttpClients.clear()
        clientRegistry.clear()
        updateViewerCount()
    }

    fun start(ip: String, isRestart: Boolean = false): Result<Int> {
        this.localIp = ip
        if (running.get()) {
            healthState = ServerHealthState.HEALTHY
            publishResilienceTelemetry()
            return Result.success(_serverPort.value)
        }

        if (isRestart) {
            serverRestarts.incrementAndGet()
            healthState = ServerHealthState.RECOVERING
            publishResilienceTelemetry()
        }

        var chosenPort = defaultPort
        var socket: ServerSocket? = null
        for (attempt in 0..10) {
            try {
                val candidate = ServerSocket()
                candidate.reuseAddress = true
                candidate.bind(InetSocketAddress("0.0.0.0", defaultPort + attempt))
                socket = candidate
                chosenPort = defaultPort + attempt
                break
            } catch (_: Exception) {
            }
        }
        if (socket == null) {
            healthState = ServerHealthState.OFFLINE
            publishResilienceTelemetry()
            logEvent("WARN", "SERVER", "Failed to bind port $defaultPort..${defaultPort + 10}")
            return Result.failure(
                IllegalStateException("Unable to bind local streaming port ($defaultPort..${defaultPort + 10})"),
            )
        }

        serverSocket = socket
        _serverPort.value = chosenPort
        running.set(true)
        _isRunning.value = true
        healthState = ServerHealthState.HEALTHY
        publishResilienceTelemetry()
        logEvent("OK", "SERVER", "Listening on http://$localIp:$chosenPort (Sync ${getCurrentSyncCode()})")

        startHeartbeatAndReaper()

        executor.execute {
            while (running.get()) {
                try {
                    val client = socket.accept()
                    client.tcpNoDelay = true
                    client.soTimeout = 15_000
                    executor.execute { handleClient(client) }
                } catch (e: Exception) {
                    if (running.get()) {
                        Log.w(tag, "Accept error: ${e.message}")
                        healthState = ServerHealthState.RECOVERING
                        publishResilienceTelemetry()
                    }
                }
            }
        }
        return Result.success(chosenPort)
    }

    fun restart(newIp: String): Result<Int> {
        stop(keepState = true)
        return start(newIp, isRestart = true)
    }

    fun setHealthState(state: ServerHealthState) {
        healthState = state
        publishResilienceTelemetry()
    }

    fun incrementReconnectEvent() {
        reconnectEvents.incrementAndGet()
        publishResilienceTelemetry()
    }

    fun stop(keepState: Boolean = false) {
        running.set(false)
        _isRunning.value = false
        heartbeatScheduler?.shutdownNow()
        heartbeatScheduler = null

        if (!keepState) {
            currentStatus = StreamStatus.IDLE
            isMirroring = false
            castActive = false
            synchronized(frameRingLock) { frameRing.clear() }
        }

        kickAllClientsInternal()

        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        healthState = if (keepState) ServerHealthState.RECOVERING else ServerHealthState.OFFLINE
        publishResilienceTelemetry()
    }

    fun shutdownCompletely() {
        stop(keepState = false)
        webRtcEngine.release()
        runCatching { proxyClient.connectionPool.evictAll() }
    }

    fun updateNetworkInfo(ip: String) {
        val changed = this.localIp != ip
        this.localIp = ip
        if (changed) broadcastState(force = true)
    }

    fun updateThemePalette(palette: com.example.ui.theme.LanCastThemePalette) {
        if (this.themePalette == palette) return
        this.themePalette = palette
        if (wsClients.isNotEmpty()) {
            val msg = JSONObject()
                .put("type", "theme")
                .put("palette", palette.toJson())
                .toString()
            broadcastText(msg)
        }
    }

    fun updateMirrorState(
        mirroring: Boolean,
        fps: Int,
        bitrate: Float,
        status: StreamStatus,
    ) {
        this.isMirroring = mirroring
        this.actualFps = fps
        this.bitrateMbps = bitrate
        this.currentStatus = status
        broadcastState(force = false)
    }

    fun updateCastState(
        active: Boolean,
        title: String,
        streamUrl: String,
        status: StreamStatus,
        directUrl: String = "",
        isHls: Boolean = false,
        mediaKind: String = "VIDEO",
        boardTitle: String = "",
        boardBody: String = "",
        boardConfigJson: String = "",
        loop: Boolean = this.castLoop,
        speed: Float = this.castSpeed,
        audioUrl: String = "",
        directAudioUrl: String = "",
        youtubeVideoId: String = "",
        youtubePlaylistId: String = "",
        youtubeStartSec: Long = 0L,
        webReloadNonce: Long = 0L,
    ) {
        this.castActive = active
        this.castTitle = title
        this.castStreamUrl = streamUrl
        this.castDirectUrl = directUrl
        this.castAudioUrl = audioUrl
        this.castDirectAudioUrl = directAudioUrl
        this.castIsHls = isHls
        this.castMediaKind = mediaKind
        this.castBoardTitle = boardTitle
        this.castBoardBody = boardBody
        this.castBoardConfigJson = boardConfigJson
        this.castLoop = loop
        this.castSpeed = speed.coerceIn(0.5f, 2.5f)
        this.castIsRelativeProxy = streamUrl.contains("/api/proxy?") || streamUrl.contains("/api/local/") || streamUrl.contains("/api/slides/")
        this.castYoutubeVideoId = youtubeVideoId
        this.castYoutubePlaylistId = youtubePlaylistId
        this.castYoutubeStartSec = youtubeStartSec.coerceAtLeast(0L)
        this.castWebReloadNonce = webReloadNonce
        this.currentStatus = status
        broadcastState(force = true)
    }

    fun sendWatchCommand(
        action: String,
        position: Long? = null,
        volume: Float? = null,
        muted: Boolean? = null,
        speed: Float? = null,
        loop: Boolean? = null,
    ) {
        if (action == "reload") {
            this.castWebReloadNonce = System.currentTimeMillis()
        }
        val obj = JSONObject().apply {
            put("type", "command")
            put("action", action)
            if (position != null) put("position", position)
            if (volume != null) put("volume", volume.toDouble())
            if (muted != null) put("muted", muted)
            if (speed != null) {
                this@LanStreamServer.castSpeed = speed.coerceIn(0.5f, 2.5f)
                put("speed", this@LanStreamServer.castSpeed.toDouble())
            }
            if (loop != null) {
                this@LanStreamServer.castLoop = loop
                put("loop", loop)
            }
        }
        broadcastText(obj.toString())
    }

    fun sendFailoverNotification(
        reason: String,
        newStreamUrl: String,
        directUrl: String = "",
        isHls: Boolean = false,
        audioUrl: String = "",
        directAudioUrl: String = "",
    ) {
        val obj = JSONObject().apply {
            put("type", "failover")
            put("reason", reason)
            put("streamUrl", toWatchSafeUrl(newStreamUrl))
            put("directUrl", directUrl)
            put("isHls", isHls)
            put("audioUrl", toWatchSafeUrl(audioUrl))
            put("directAudioUrl", directAudioUrl)
        }
        broadcastText(obj.toString())
    }

    private fun toWatchSafeUrl(url: String): String {
        if (url.isBlank()) return ""
        val proxyIdx = url.indexOf("/api/proxy?")
        if (proxyIdx >= 0) return url.substring(proxyIdx)
        val localIdx = url.indexOf("/api/local/")
        if (localIdx >= 0) return url.substring(localIdx)
        return url
    }

    /** Single-encode MJPEG fan-out: zero-copy ByteArray reference shared across all legacy TV clients. */
    fun broadcastMjpegFrame(jpegBytes: ByteArray) {
        val seq = frameSeq.incrementAndGet()
        val now = System.currentTimeMillis()
        val cached = CachedFrame(seq = seq, timestampMs = now, jpegBytes = jpegBytes)

        synchronized(frameRingLock) {
            val maxBuf = resilienceConfig.ringBufferSize.coerceIn(2, 16)
            while (frameRing.size >= maxBuf) frameRing.pollFirst()
            frameRing.addLast(cached)
        }

        if (mjpegClients.isNotEmpty()) {
            val header = (
                "--lancast\r\n" +
                    "Content-Type: image/jpeg\r\n" +
                    "X-Frame-Seq: $seq\r\n" +
                    "Content-Length: ${jpegBytes.size}\r\n\r\n"
                ).toByteArray(StandardCharsets.US_ASCII)
            val tail = "\r\n".toByteArray(StandardCharsets.US_ASCII)
            for (client in mjpegClients) {
                client.enqueueFrame(header, jpegBytes, tail) { droppedFrames.incrementAndGet() }
            }
        }
    }

    /**
     * Broadcasts 16-bit LE PCM with 5-byte header:
     * [0x02, rateCode(0=48k,1=44.1k,2=24k), channels(1|2), seqHi, seqLo, ...pcm]
     * Delivered over BOTH WebSocket (no longer blocked by video frames!) AND /audio.pcm HTTP chunked stream.
     */
    fun broadcastAudioPcm(pcmBytes: ByteArray, rateCode: Byte, channels: Byte) {
        if (pcmBytes.isEmpty()) return
        if (wsClients.isEmpty() && audioHttpClients.isEmpty()) return
        val seq = audioSeq.incrementAndGet() and 0xFFFF
        val packet = ByteArray(5 + pcmBytes.size)
        packet[0] = 0x02
        packet[1] = rateCode
        packet[2] = channels
        packet[3] = ((seq shr 8) and 0xFF).toByte()
        packet[4] = (seq and 0xFF).toByte()
        System.arraycopy(pcmBytes, 0, packet, 5, pcmBytes.size)

        audioPacketsSent.incrementAndGet()

        for (client in wsClients) {
            client.enqueueAudio(packet)
        }

        if (audioHttpClients.isNotEmpty()) {
            val lenHex = Integer.toHexString(packet.size)
            val framed = ByteArrayOutputStream(packet.size + lenHex.length + 6)
            framed.write("$lenHex\r\n".toByteArray(StandardCharsets.US_ASCII))
            framed.write(packet)
            framed.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
            val chunkBytes = framed.toByteArray()
            for (ac in audioHttpClients) {
                ac.enqueueChunk(chunkBytes)
            }
        }
    }

    private fun trimRingBuffer() {
        synchronized(frameRingLock) {
            val maxBuf = resilienceConfig.ringBufferSize.coerceIn(2, 16)
            while (frameRing.size > maxBuf) frameRing.pollFirst()
        }
    }

    private fun getLatestCachedFrame(): CachedFrame? = synchronized(frameRingLock) { frameRing.peekLast() }

    private fun startHeartbeatAndReaper() {
        heartbeatScheduler?.shutdownNow()
        val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "LanCastHeartbeat").apply { isDaemon = true }
        }
        heartbeatScheduler = scheduler
        scheduler.scheduleWithFixedDelay({
            if (!running.get()) return@scheduleWithFixedDelay
            val now = System.currentTimeMillis()
            lastHeartbeatMs = now
            val staleTimeoutMs = 15_000L
            var evictedAny = false

            val pingPayload = ByteBuffer.allocate(8).putLong(now).array()
            for (ws in wsClients) {
                if (now - ws.lastSeenMs > staleTimeoutMs) {
                    wsClients.remove(ws)
                    ws.close()
                    staleEvictions.incrementAndGet()
                    evictedAny = true
                } else if (!ws.sendControlPing(pingPayload)) {
                    wsClients.remove(ws)
                    ws.close()
                    staleEvictions.incrementAndGet()
                    evictedAny = true
                }
            }

            for (mj in mjpegClients) {
                if (mj.isClosedOrDead()) {
                    mjpegClients.remove(mj)
                    mj.close()
                    staleEvictions.incrementAndGet()
                    evictedAny = true
                }
            }

            for (ac in audioHttpClients) {
                if (ac.isClosedOrDead()) {
                    audioHttpClients.remove(ac)
                    ac.close()
                    evictedAny = true
                }
            }

            // Prune client registry for completely disconnected IDs
            val liveIds = mutableSetOf<String>()
            wsClients.forEach { liveIds.add(it.clientId) }
            mjpegClients.forEach { liveIds.add(it.clientId) }
            audioHttpClients.forEach { liveIds.add(it.clientId) }
            liveIds.addAll(webRtcEngine.getActivePeerIds())
            clientRegistry.keys.removeIf { it !in liveIds }

            validTokens.entries.removeIf { now - it.value > 86_400_000L }
            failedAuthByIp.entries.removeIf { now > it.value.lockedUntilMs && it.value.failures == 0 }

            if (evictedAny) updateViewerCount()
            else publishResilienceTelemetry()
        }, 5L, 5L, TimeUnit.SECONDS)
    }

    private fun sendTextToClient(clientId: String, message: String) {
        val bytes = message.toByteArray(StandardCharsets.UTF_8)
        wsClients.firstOrNull { it.clientId == clientId }?.sendText(bytes)
    }

    private fun broadcastState(force: Boolean) {
        if (wsClients.isEmpty()) return
        val sig = "$currentStatus|$isMirroring|$actualFps|$castActive|$castStreamUrl|$castAudioUrl|$castMediaKind|$castYoutubeVideoId|$castYoutubePlaylistId|$castYoutubeStartSec|$castWebReloadNonce|$castBoardTitle|$castBoardBody|$castBoardConfigJson|$castLoop|$castSpeed|$localIp|" +
            "${resilienceConfig.graceWindow.seconds}|${resilienceConfig.transportMode.name}|" +
            "${resilienceConfig.stunFallbackEnabled}|$receiverOffloadEnabled|$diagnosticsEnabled|${audioQuality.name}|${securityConfig.isLockActive}"
        val now = System.currentTimeMillis()
        if (!force && (sig == lastStateSignature || now - lastStateBroadcastMs < 450L)) return
        lastStateSignature = sig
        lastStateBroadcastMs = now
        broadcastText(buildStatusJson(type = "state").toString())
    }

    private fun broadcastText(message: String) {
        val payload = message.toByteArray(StandardCharsets.UTF_8)
        for (client in wsClients) {
            if (!client.sendText(payload)) {
                wsClients.remove(client)
                client.close()
                updateViewerCount()
            }
        }
    }

    private fun updateViewerCount() {
        val uniqueIds = linkedSetOf<String>()
        wsClients.forEach { uniqueIds.add(it.clientId) }
        mjpegClients.forEach { uniqueIds.add(it.clientId) }
        audioHttpClients.forEach { uniqueIds.add(it.clientId) }
        uniqueIds.addAll(webRtcEngine.getActivePeerIds())
        _viewerCount.value = uniqueIds.size

        val clientsList = uniqueIds.map { cid ->
            val meta = clientRegistry[cid]
            val isRtc = webRtcEngine.getActivePeerIds().contains(cid)
            val isMj = mjpegClients.any { it.clientId == cid }
            val transport = when {
                isRtc -> "WebRTC"
                isMj -> "MJPEG"
                audioHttpClients.any { it.clientId == cid } -> "Audio"
                else -> "Control"
            }
            val dc = meta?.deviceClass ?: DeviceClass.UNKNOWN
            ConnectedClientInfo(
                id = cid,
                name = meta?.name ?: "${dc.label} (${cid.takeLast(4)})",
                ip = meta?.ip ?: "LAN",
                deviceClass = dc,
                transport = transport,
                rttMs = meta?.rttMs,
                offloadActive = receiverOffloadEnabled && dc == DeviceClass.PC,
                connectedAtMs = meta?.connectedAtMs ?: System.currentTimeMillis(),
            )
        }.sortedBy { it.connectedAtMs }
        _connectedClients.value = clientsList

        publishResilienceTelemetry()
    }

    private fun publishResilienceTelemetry() {
        val buffered = synchronized(frameRingLock) { frameRing.size }
        val clients = _connectedClients.value
        val rt = Runtime.getRuntime()
        val heapUsedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
        val heapMaxMb = (rt.maxMemory() / (1024L * 1024L)).toInt()

        _resilienceTelemetry.value = ResilienceTelemetry(
            healthState = healthState,
            webRtcViewers = webRtcEngine.getActivePeerIds().size,
            mjpegViewers = mjpegClients.size,
            wsControlClients = wsClients.size,
            audioStreamClients = audioHttpClients.size,
            pcViewers = clients.count { it.deviceClass == DeviceClass.PC },
            tvViewers = clients.count { it.deviceClass == DeviceClass.TV },
            mobileViewers = clients.count { it.deviceClass == DeviceClass.MOBILE },
            bufferedFrames = buffered,
            lastFrameSeq = frameSeq.get(),
            staleEvictions = staleEvictions.get(),
            serverRestarts = serverRestarts.get(),
            reconnectEvents = reconnectEvents.get(),
            droppedFrames = droppedFrames.get(),
            audioPacketsSent = audioPacketsSent.get(),
            audioHealthState = audioHealthState,
            heapUsedMb = heapUsedMb,
            heapMaxMb = heapMaxMb,
            lastHeartbeatMs = lastHeartbeatMs,
        )
    }

    private fun buildStatusJson(type: String? = null): JSONObject = JSONObject().apply {
        val cfg = resilienceConfig
        if (type != null) put("type", type)
        put("status", currentStatus.label)
        put("pinRequired", securityConfig.isLockActive)
        put("syncCode", getCurrentSyncCode())
        put("localIp", localIp)
        put("serverPort", _serverPort.value)
        put("viewerCount", _viewerCount.value)
        put("webRtcViewers", webRtcEngine.getActivePeerIds().size)
        put("webRtcAvailable", webRtcEngine.isAvailable())
        put("mjpegViewers", mjpegClients.size)
        put("wsControlClients", wsClients.size)
        put("isMirroring", isMirroring)
        put("actualFps", actualFps)
        put("bitrateMbps", bitrateMbps.toDouble())
        put("castActive", castActive)
        put("castTitle", castTitle)
        put("castStreamUrl", if (castIsRelativeProxy) toWatchSafeUrl(castStreamUrl) else castStreamUrl)
        put("castDirectUrl", castDirectUrl)
        put("castAudioUrl", toWatchSafeUrl(castAudioUrl))
        put("castDirectAudioUrl", castDirectAudioUrl)
        put("castIsHls", castIsHls)
        put("castMediaKind", castMediaKind)
        put("youtubeVideoId", castYoutubeVideoId)
        put("youtubePlaylistId", castYoutubePlaylistId)
        put("youtubeStartSec", castYoutubeStartSec)
        put("castWebReloadNonce", castWebReloadNonce)
        put("castBoardTitle", castBoardTitle)
        put("castBoardBody", castBoardBody)
        if (castBoardConfigJson.isNotBlank()) {
            runCatching { JSONObject(castBoardConfigJson) }.getOrNull()?.let { put("castBoardConfig", it) }
        }
        put("castLoop", castLoop)
        put("castSpeed", castSpeed.toDouble())
        put("themePalette", themePalette.toJson())
        put("castMimeType", if (castIsHls) "application/vnd.apple.mpegurl" else normalizeProxyMimeType(castDirectUrl.ifBlank { castStreamUrl }, ""))
        put("lastFrameSeq", frameSeq.get())
        put("autoReconnect", cfg.autoReconnectEnabled)
        put("redundantStreaming", cfg.redundantStreamingEnabled)
        put("transportMode", cfg.transportMode.name)
        put("stunFallback", cfg.stunFallbackEnabled)
        put("graceWindowSec", cfg.graceWindow.seconds)
        // Server explicitly tells receivers: offload is ONLY permitted on PC class devices (off by default)!
        put("pcOnlyOffload", receiverOffloadEnabled)
        put("receiverOffload", receiverOffloadEnabled)
        put("diagnosticsEnabled", diagnosticsEnabled)
        put("audioSampleRate", audioQuality.sampleRate)
        put("audioChannels", audioQuality.channels)
        put("audioHealthState", audioHealthState)
        put("audioPacketsSent", audioPacketsSent.get())
        put("healthState", healthState.label)
        put("serverTimeMs", System.currentTimeMillis())
    }

    private fun buildMetricsJson(): JSONObject = buildStatusJson().apply {
        val rt = Runtime.getRuntime()
        put("heapUsedMb", (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L))
        put("heapMaxMb", rt.maxMemory() / (1024L * 1024L))
        put("droppedFrames", droppedFrames.get())
        put("staleEvictions", staleEvictions.get())
        put("serverRestarts", serverRestarts.get())
        put("reconnectEvents", reconnectEvents.get())
        put("maxClients", resilienceConfig.maxConcurrentClients)
        put("multiDeviceOptimizer", resilienceConfig.multiDeviceOptimizerEnabled)
        val historyArr = JSONArray()
        _bitrateHistory.value.forEach {
            historyArr.put(JSONObject().put("t", it.timestampMs).put("fps", it.fps).put("mbps", it.mbps.toDouble()))
        }
        put("bitrateHistory", historyArr)
    }

    private fun isRateLimited(ip: String): Boolean {
        val a = failedAuthByIp[ip] ?: return false
        return System.currentTimeMillis() < a.lockedUntilMs
    }

    private fun recordAuthFailure(ip: String) {
        val prev = failedAuthByIp[ip]
        val fails = (prev?.failures ?: 0) + 1
        val lockedUntil = if (fails >= 5) System.currentTimeMillis() + 30_000L else 0L
        failedAuthByIp[ip] = AuthAttempt(if (fails >= 5) 0 else fails, lockedUntil)
        if (lockedUntil > 0L) {
            logEvent("WARN", "AUTH", "Rate-limited $ip for 30s after 5 failed PIN attempts")
        }
    }

    private fun isAuthorized(headers: Map<String, String>, params: Map<String, String>): Boolean {
        if (!securityConfig.isLockActive) return true
        val queryToken = params["token"]
        if (!queryToken.isNullOrBlank() && validTokens.containsKey(queryToken)) return true

        val cookieHeader = headers["cookie"].orEmpty()
        if (cookieHeader.isNotBlank()) {
            cookieHeader.split(";").forEach { part ->
                val trimmed = part.trim()
                if (trimmed.startsWith("lc_token=")) {
                    val tok = trimmed.removePrefix("lc_token=").trim()
                    if (validTokens.containsKey(tok)) return true
                }
            }
        }
        return false
    }

    fun getOrCreateInternalToken(): String {
        val existing = internalLoopbackToken
        if (!existing.isNullOrBlank()) {
            validTokens[existing] = System.currentTimeMillis()
            return existing
        }
        val token = issueSessionToken()
        internalLoopbackToken = token
        return token
    }

    private fun issueSessionToken(): String {
        val bytes = ByteArray(18)
        secureRandom.nextBytes(bytes)
        val token = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        validTokens[token] = System.currentTimeMillis()
        return token
    }

    private fun verifyPinConstantTime(submitted: String): Boolean {
        val expected = securityConfig.accessPin
        if (!securityConfig.isLockActive) return true
        if (submitted.isEmpty()) return false
        return MessageDigest.isEqual(
            submitted.toByteArray(StandardCharsets.UTF_8),
            expected.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun readHttpHeaders(input: InputStream): Pair<String, Map<String, String>>? {
        val lineBuf = ByteArrayOutputStream(256)
        fun readAsciiLine(): String? {
            lineBuf.reset()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) return if (lineBuf.size() == 0) null else lineBuf.toString("US-ASCII")
                if (b == '\n'.code) {
                    val bytes = lineBuf.toByteArray()
                    val end = if (bytes.isNotEmpty() && prev == '\r'.code) bytes.size - 1 else bytes.size
                    return String(bytes, 0, end, StandardCharsets.US_ASCII)
                }
                if (lineBuf.size() > 32768) {
                    DiagnosticLogger.logApp("WARN", "HTTP", "Dropped oversized request/header line (>32KB)")
                    return null
                }
                lineBuf.write(b)
                prev = b
            }
        }

        val requestLine = readAsciiLine() ?: return null
        val headers = mutableMapOf<String, String>()
        var headerCount = 0
        while (headerCount < 64) {
            val line = readAsciiLine() ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase(Locale.US)] =
                    line.substring(idx + 1).trim()
            }
            headerCount++
        }
        return requestLine to headers
    }

    private fun readJsonBody(input: InputStream, headers: Map<String, String>): JSONObject? {
        val contentLen = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
        if (contentLen <= 0) return null
        val buf = ByteArray(contentLen)
        return try {
            readFully(input, buf)
            JSONObject(String(buf, StandardCharsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            val input = BufferedInputStream(socket.getInputStream(), 8192)
            val output = BufferedOutputStream(socket.getOutputStream(), 16384)

            val parsed = readHttpHeaders(input) ?: run {
                socket.close()
                return
            }
            val (requestLine, headers) = parsed
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                socket.close()
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val fullTarget = parts[1]

            if (method == "OPTIONS") {
                writeCorsPreflight(output)
                socket.close()
                return
            }

            val path = fullTarget.substringBefore('?')
            val query = fullTarget.substringAfter('?', "")
            val params = parseQuery(query)
            val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
            val clientId = params["cid"]?.take(28)?.takeIf { it.isNotBlank() } ?: remoteIp
            val dcParam = DeviceClass.fromWire(params["dc"])
            val clientNameParam = params["name"]?.take(32)?.takeIf { it.isNotBlank() }

            if (path == "/ws" && headers["upgrade"]?.equals("websocket", ignoreCase = true) == true) {
                var issuedToken: String? = null
                if (!isAuthorized(headers, params)) {
                    val submittedPin = params["pin"].orEmpty().trim()
                    if (securityConfig.isLockActive && submittedPin.isNotEmpty()) {
                        if (isRateLimited(remoteIp)) {
                            writeResponse(output, 429, "Too Many Requests", "application/json", """{"error":"Too many attempts. Wait 30s."}""".toByteArray())
                            socket.close()
                            return
                        }
                        if (verifyPinConstantTime(submittedPin)) {
                            issuedToken = issueSessionToken()
                        } else {
                            recordAuthFailure(remoteIp)
                            writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"Invalid PIN"}""".toByteArray())
                            socket.close()
                            return
                        }
                    } else {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                        socket.close()
                        return
                    }
                }
                if (_viewerCount.value >= resilienceConfig.maxConcurrentClients && !clientRegistry.containsKey(clientId)) {
                    writeResponse(output, 503, "Service Unavailable", "application/json", """{"error":"Max clients reached"}""".toByteArray())
                    socket.close()
                    return
                }
                val isReconnect = params["re"] == "1"
                if (isReconnect) incrementReconnectEvent()
                registerOrUpdateMeta(clientId, remoteIp, dcParam, clientNameParam, "Control")
                handleWebSocketUpgrade(socket, input, output, headers, clientId, remoteIp, issuedToken)
                return
            }

            when (path) {
                "/", "/index.html" -> {
                    val html = WatchWebAssets.buildStudioHomeHtml(
                        localIp = localIp,
                        port = _serverPort.value,
                        syncCode = getCurrentSyncCode(),
                        pinRequired = securityConfig.isLockActive,
                        palette = themePalette,
                    )
                    writeResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8))
                }
                "/watch" -> {
                    val html = WatchWebAssets.buildWatchReceiverHtml(
                        pinRequired = securityConfig.isLockActive,
                        palette = themePalette,
                    )
                    writeResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8))
                }
                "/favicon.svg", "/favicon.ico" -> {
                    writeResponse(
                        output,
                        200,
                        "OK",
                        "image/svg+xml",
                        WatchWebAssets.buildFaviconSvg(themePalette).toByteArray(StandardCharsets.UTF_8),
                        mapOf("Cache-Control" to "no-cache"),
                    )
                }
                "/fonts/space_grotesk.ttf",
                "/fonts/inter.ttf",
                "/fonts/jetbrains_mono.ttf",
                "/fonts/outfit.ttf",
                "/fonts/plus_jakarta_sans.ttf",
                "/fonts/playfair_display.ttf",
                "/fonts/pacifico.ttf",
                "/fonts/bebas_neue.ttf", -> {
                    val fontRes = when (path) {
                        "/fonts/space_grotesk.ttf" -> com.example.R.font.space_grotesk
                        "/fonts/inter.ttf" -> com.example.R.font.inter
                        "/fonts/outfit.ttf" -> com.example.R.font.outfit
                        "/fonts/plus_jakarta_sans.ttf" -> com.example.R.font.plus_jakarta_sans
                        "/fonts/playfair_display.ttf" -> com.example.R.font.playfair_display
                        "/fonts/pacifico.ttf" -> com.example.R.font.pacifico
                        "/fonts/bebas_neue.ttf" -> com.example.R.font.bebas_neue
                        else -> com.example.R.font.jetbrains_mono
                    }
                    val bytes = runCatching {
                        context.resources.openRawResource(fontRes).use { it.readBytes() }
                    }.getOrNull()
                    if (bytes != null) {
                        writeResponse(
                            output,
                            200,
                            "OK",
                            "font/ttf",
                            bytes,
                            mapOf("Cache-Control" to "public, max-age=86400"),
                        )
                    } else {
                        writeResponse(output, 404, "Not Found", "text/plain", "Font unavailable".toByteArray())
                    }
                }
                "/js/hls.min.js" -> {
                    val bytes = cachedHlsJsBytes ?: runCatching {
                        context.assets.open("hls.min.js").use { it.readBytes() }
                    }.getOrNull()?.also { cachedHlsJsBytes = it }
                    if (bytes != null) {
                        writeResponse(
                            output,
                            200,
                            "OK",
                            "application/javascript; charset=utf-8",
                            bytes,
                            mapOf("Cache-Control" to "public, max-age=86400"),
                        )
                    } else {
                        writeResponse(output, 404, "Not Found", "text/plain", "hls.min.js unavailable".toByteArray())
                    }
                }
                "/api/verify-pin" -> {
                    if (isRateLimited(remoteIp)) {
                        writeResponse(output, 429, "Too Many Requests", "application/json", """{"ok":false,"error":"Too many attempts. Wait 30s."}""".toByteArray())
                        socket.close()
                        return
                    }
                    val bodyJson = if (method == "POST") readJsonBody(input, headers) else null
                    val candidatePin = bodyJson?.optString("pin", params["pin"].orEmpty()) ?: params["pin"].orEmpty()
                    if (verifyPinConstantTime(candidatePin)) {
                        failedAuthByIp.remove(remoteIp)
                        val tok = issueSessionToken()
                        val body = JSONObject().put("ok", true).put("token", tok).toString()
                        writeResponse(
                            output,
                            200,
                            "OK",
                            "application/json",
                            body.toByteArray(StandardCharsets.UTF_8),
                            mapOf("Set-Cookie" to "lc_token=$tok; Path=/; HttpOnly; SameSite=Lax"),
                        )
                    } else {
                        recordAuthFailure(remoteIp)
                        val body = JSONObject().put("ok", false).put("error", "Invalid PIN").toString()
                        writeResponse(output, 401, "Unauthorized", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                    }
                }
                "/api/pair" -> {
                    if (isRateLimited(remoteIp)) {
                        writeResponse(output, 429, "Too Many Requests", "application/json", """{"ok":false,"error":"Rate limited. Wait 30s."}""".toByteArray())
                        socket.close()
                        return
                    }
                    val bodyJson = if (method == "POST") readJsonBody(input, headers) else null
                    val submittedPin = bodyJson?.optString("pin", params["pin"].orEmpty()) ?: params["pin"].orEmpty()
                    if (securityConfig.isLockActive && !verifyPinConstantTime(submittedPin)) {
                        recordAuthFailure(remoteIp)
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"ok":false,"pinRequired":true,"error":"Invalid PIN"}""".toByteArray())
                    } else {
                        failedAuthByIp.remove(remoteIp)
                        val cid = bodyJson?.optString("cid", clientId)?.take(28)?.ifBlank { clientId } ?: clientId
                        val dc = DeviceClass.fromWire(bodyJson?.optString("deviceClass") ?: params["dc"])
                        val name = bodyJson?.optString("name")?.take(32)?.takeIf { it.isNotBlank() }
                        registerOrUpdateMeta(cid, remoteIp, dc, name, "Paired")
                        val tok = issueSessionToken()
                        val resp = buildStatusJson().apply {
                            put("ok", true)
                            put("token", tok)
                            put("pairedClientId", cid)
                            put("watchUrl", "http://$localIp:${_serverPort.value}/watch")
                            put("mjpegUrl", "http://$localIp:${_serverPort.value}/stream.mjpg")
                            put("audioUrl", "http://$localIp:${_serverPort.value}/audio.pcm")
                        }
                        logEvent("OK", "PAIR", "Paired ${name ?: cid} (${dc.label}) from $remoteIp")
                        writeResponse(
                            output,
                            200,
                            "OK",
                            "application/json",
                            resp.toString().toByteArray(StandardCharsets.UTF_8),
                            mapOf("Set-Cookie" to "lc_token=$tok; Path=/; HttpOnly; SameSite=Lax"),
                        )
                    }
                }
                "/api/status", "/api/health" -> {
                    val json = if (isAuthorized(headers, params)) {
                        buildStatusJson().toString()
                    } else {
                        JSONObject()
                            .put("status", currentStatus.label)
                            .put("pinRequired", true)
                            .put("syncCode", getCurrentSyncCode())
                            .put("localIp", localIp)
                            .put("serverPort", _serverPort.value)
                            .put("healthState", healthState.label)
                            .toString()
                    }
                    writeResponse(output, 200, "OK", "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8))
                }
                "/api/metrics" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else {
                        writeResponse(output, 200, "OK", "application/json; charset=utf-8", buildMetricsJson().toString().toByteArray(StandardCharsets.UTF_8))
                    }
                }
                "/api/clients" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else {
                        val arr = JSONArray()
                        _connectedClients.value.forEach { c ->
                            arr.put(
                                JSONObject()
                                    .put("id", c.id)
                                    .put("name", c.name)
                                    .put("ip", c.ip)
                                    .put("deviceClass", c.deviceClass.label)
                                    .put("transport", c.transport)
                                    .put("rttMs", c.rttMs ?: -1)
                                    .put("offloadActive", c.offloadActive),
                            )
                        }
                        writeResponse(output, 200, "OK", "application/json", JSONObject().put("clients", arr).toString().toByteArray(StandardCharsets.UTF_8))
                    }
                }
                "/api/events" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else {
                        val arr = JSONArray()
                        _serverEvents.value.forEach { e ->
                            arr.put(
                                JSONObject()
                                    .put("id", e.id)
                                    .put("ts", e.timestampMs)
                                    .put("level", e.level)
                                    .put("category", e.category)
                                    .put("message", e.message),
                            )
                        }
                        writeResponse(output, 200, "OK", "application/json", JSONObject().put("events", arr).toString().toByteArray(StandardCharsets.UTF_8))
                    }
                }
                "/api/bitrate-history" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else {
                        val arr = JSONArray()
                        _bitrateHistory.value.forEach { s ->
                            arr.put(JSONObject().put("t", s.timestampMs).put("fps", s.fps).put("mbps", s.mbps.toDouble()))
                        }
                        writeResponse(output, 200, "OK", "application/json", JSONObject().put("samples", arr).toString().toByteArray(StandardCharsets.UTF_8))
                    }
                }
                "/api/webrtc/offer" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else if (method == "POST") {
                        if (!webRtcEngine.isAvailable()) {
                            writeResponse(output, 503, "Service Unavailable", "application/json", """{"error":"WebRTC unavailable on host"}""".toByteArray())
                        } else {
                            val bodyJson = readJsonBody(input, headers)
                            val cid = bodyJson?.optString("cid", clientId)?.take(28)?.ifBlank { clientId } ?: clientId
                            val sdp = bodyJson?.optString("sdp").orEmpty()
                            if (sdp.isBlank()) {
                                writeResponse(output, 400, "Bad Request", "application/json", """{"error":"Missing sdp"}""".toByteArray())
                            } else {
                                val latch = java.util.concurrent.CountDownLatch(1)
                                var answerSdp: String? = null
                                val engine = webRtcEngine
                                val tempCb = { s: String -> answerSdp = s; latch.countDown() }
                                registerOrUpdateMeta(cid, remoteIp, DeviceClass.fromWire(bodyJson?.optString("deviceClass")), bodyJson?.optString("name"), "WebRTC")
                                httpAnswerWaiters[cid] = tempCb
                                try {
                                    engine.handleBrowserOffer(cid, sdp)
                                    latch.await(5, TimeUnit.SECONDS)
                                } finally {
                                    httpAnswerWaiters.remove(cid)
                                }
                                if (answerSdp != null) {
                                    val resp = JSONObject().put("type", "answer").put("sdp", answerSdp).toString()
                                    writeResponse(output, 200, "OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
                                } else {
                                    writeResponse(output, 504, "Gateway Timeout", "application/json", """{"error":"WebRTC answer timeout"}""".toByteArray())
                                }
                            }
                        }
                    } else {
                        writeResponse(output, 405, "Method Not Allowed", "application/json", """{"error":"Use POST"}""".toByteArray())
                    }
                }
                "/api/webrtc/ice" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else if (method == "POST") {
                        val bodyJson = readJsonBody(input, headers)
                        val cid = bodyJson?.optString("cid", clientId)?.take(28)?.ifBlank { clientId } ?: clientId
                        val cand = bodyJson?.optJSONObject("candidate")
                        if (cand != null) {
                            webRtcEngine.handleRemoteIce(
                                cid,
                                cand.optString("candidate"),
                                cand.optString("sdpMid", "0"),
                                cand.optInt("sdpMLineIndex", 0),
                            )
                        }
                        writeResponse(output, 200, "OK", "application/json", """{"ok":true}""".toByteArray())
                    } else {
                        writeResponse(output, 405, "Method Not Allowed", "application/json", """{"error":"Use POST"}""".toByteArray())
                    }
                }
                "/api/frame.jpg" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "text/plain", "PIN required".toByteArray())
                    } else {
                        val frame = getLatestCachedFrame()
                        if (frame != null) {
                            val extra = mapOf(
                                "X-Frame-Seq" to frame.seq.toString(),
                                "ETag" to "\"${frame.seq}\"",
                                "X-Frame-Age-Ms" to (System.currentTimeMillis() - frame.timestampMs).coerceAtLeast(0L).toString(),
                            )
                            writeResponse(output, 200, "OK", "image/jpeg", frame.jpegBytes, extra)
                        } else {
                            writeResponse(output, 204, "No Content", "text/plain", ByteArray(0))
                        }
                    }
                }
                "/stream.mjpg" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "text/plain", "PIN required".toByteArray())
                    } else {
                        registerOrUpdateMeta(clientId, remoteIp, dcParam, clientNameParam, "MJPEG")
                        handleMjpegStream(socket, output, clientId)
                        return
                    }
                }
                "/audio.pcm" -> {
                    if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "text/plain", "PIN required".toByteArray())
                    } else {
                        registerOrUpdateMeta(clientId, remoteIp, dcParam, clientNameParam, "Audio")
                        handleAudioHttpStream(socket, output, clientId)
                        return
                    }
                }
                "/api/client-log" -> {
                    if (method != "POST") {
                        writeResponse(output, 405, "Method Not Allowed", "application/json", """{"error":"Use POST"}""".toByteArray())
                    } else if (!isAuthorized(headers, params)) {
                        writeResponse(output, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
                    } else {
                        val bodyJson = readJsonBody(input, headers)
                        if (diagnosticsEnabled && bodyJson != null) {
                            val rawCid = bodyJson.optString("cid").ifBlank { bodyJson.optString("clientId") }
                            val cid = rawCid.take(20).ifBlank { clientId }
                            val batch = bodyJson.optJSONArray("events")
                            if (batch != null) {
                                for (i in 0 until minOf(batch.length(), 40)) {
                                    val item = batch.optJSONObject(i) ?: continue
                                    DiagnosticLogger.logReceiver(
                                        clientId = cid,
                                        level = item.optString("level", "INFO"),
                                        category = item.optString("category", "RX"),
                                        message = item.optString("message", ""),
                                    )
                                }
                            } else {
                                DiagnosticLogger.logReceiver(
                                    clientId = cid,
                                    level = bodyJson.optString("level", "INFO"),
                                    category = bodyJson.optString("category", "RX"),
                                    message = bodyJson.optString("message", ""),
                                )
                            }
                        }
                        writeResponse(output, 200, "OK", "application/json", """{"ok":true}""".toByteArray())
                    }
                }
                "/api/proxy" -> {
                    if (securityConfig.isLockActive && !isAuthorized(headers, params)) {
                        DiagnosticLogger.logApp("WARN", "PROXY", "Rejected unauthorized /api/proxy request from $remoteIp")
                        writeResponse(output, 401, "Unauthorized", "text/plain", "PIN required".toByteArray())
                    } else {
                        val targetUrl = params["url"].orEmpty()
                        val referer = params["ref"]
                        val userAgent = params["ua"]
                        val headerId = params["hid"]
                        val tok = params["token"]
                        handleProxyRequest(targetUrl, method == "HEAD", headers["range"], referer, userAgent, headerId, tok, output)
                    }
                }
                else -> {
                    if (path.startsWith("/api/local/") || path == "/api/local") {
                        if (securityConfig.isLockActive && !isAuthorized(headers, params)) {
                            writeResponse(output, 401, "Unauthorized", "text/plain", "PIN required".toByteArray())
                        } else {
                            val mediaId = if (path == "/api/local") {
                                params["id"].orEmpty()
                            } else {
                                path.removePrefix("/api/local/").substringBefore('/')
                            }
                            handleLocalMediaRequest(mediaId, method == "HEAD", headers["range"], output)
                        }
                    } else if (path.startsWith("/api/slides/")) {
                        if (securityConfig.isLockActive && !isAuthorized(headers, params)) {
                            writeResponse(output, 401, "Unauthorized", "text/plain", "PIN required".toByteArray())
                        } else {
                            handleSlideImageRequest(path, method == "HEAD", output)
                        }
                    } else {
                        val body = JSONObject().put("error", "Not found").put("path", path.take(120)).toString()
                        writeResponse(output, 404, "Not Found", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                    }
                }
            }
            socket.close()
        } catch (_: Exception) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private val httpAnswerWaiters = ConcurrentHashMap<String, (String) -> Unit>()

    private fun registerOrUpdateMeta(
        clientId: String,
        ip: String,
        deviceClass: DeviceClass,
        name: String?,
        transport: String,
    ) {
        val existing = clientRegistry[clientId]
        val resolvedDc = if (deviceClass != DeviceClass.UNKNOWN) deviceClass else (existing?.deviceClass ?: DeviceClass.UNKNOWN)
        val sanitizedName = name?.replace(Regex("[\\r\\n\\t]"), " ")?.trim()?.take(32)?.takeIf { it.isNotBlank() }
        val resolvedName = sanitizedName ?: existing?.name ?: "${resolvedDc.label} (${ip.substringAfterLast('.')})"
        clientRegistry[clientId] = ClientMeta(
            id = clientId,
            name = resolvedName,
            ip = ip,
            deviceClass = resolvedDc,
            transport = transport,
            rttMs = existing?.rttMs,
            offloadActive = receiverOffloadEnabled && resolvedDc == DeviceClass.PC,
            connectedAtMs = existing?.connectedAtMs ?: System.currentTimeMillis(),
        )
    }

    private fun handleMjpegStream(socket: Socket, output: OutputStream, clientId: String) {
        try {
            socket.soTimeout = 10_000
            socket.tcpNoDelay = true
            runCatching { socket.sendBufferSize = 128 * 1024 }
            val header = (
                "HTTP/1.1 200 OK\r\n" +
                    "Cache-Control: no-store, no-cache, must-revalidate, pre-check=0, post-check=0, max-age=0\r\n" +
                    "Pragma: no-cache\r\n" +
                    "Connection: keep-alive\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Cross-Origin-Resource-Policy: cross-origin\r\n" +
                    "Content-Type: multipart/x-mixed-replace; boundary=lancast\r\n\r\n"
                ).toByteArray(StandardCharsets.US_ASCII)
            output.write(header)
            output.flush()

            val client = MjpegClient(clientId, socket, output)
            mjpegClients.add(client)
            updateViewerCount()

            getLatestCachedFrame()?.let { frame ->
                val part = (
                    "--lancast\r\nContent-Type: image/jpeg\r\nX-Frame-Seq: ${frame.seq}\r\nContent-Length: ${frame.jpegBytes.size}\r\n\r\n"
                    ).toByteArray(StandardCharsets.US_ASCII)
                client.enqueueFrame(part, frame.jpegBytes, "\r\n".toByteArray(StandardCharsets.US_ASCII)) {}
            }

            executor.execute {
                try {
                    client.runSenderLoop(running)
                } finally {
                    mjpegClients.remove(client)
                    client.close()
                    updateViewerCount()
                }
            }
        } catch (_: Exception) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    /** Dedicated HTTP chunked audio stream — completely independent from video and WebSocket! */
    private fun handleAudioHttpStream(socket: Socket, output: OutputStream, clientId: String) {
        try {
            socket.soTimeout = 0
            val header = (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: application/octet-stream\r\n" +
                    "Transfer-Encoding: chunked\r\n" +
                    "Cache-Control: no-store, no-cache\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Cross-Origin-Resource-Policy: cross-origin\r\n" +
                    "X-Audio-Sample-Rate: ${audioQuality.sampleRate}\r\n" +
                    "X-Audio-Channels: ${audioQuality.channels}\r\n" +
                    "Connection: keep-alive\r\n\r\n"
                ).toByteArray(StandardCharsets.US_ASCII)
            output.write(header)
            output.flush()

            val ac = AudioHttpClient(clientId, socket, output)
            audioHttpClients.add(ac)
            updateViewerCount()

            executor.execute {
                try {
                    ac.runSenderLoop(running)
                } finally {
                    audioHttpClients.remove(ac)
                    ac.close()
                    updateViewerCount()
                }
            }
        } catch (_: Exception) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun handleWebSocketUpgrade(
        socket: Socket,
        input: InputStream,
        output: OutputStream,
        headers: Map<String, String>,
        clientId: String,
        remoteIp: String,
        issuedSessionToken: String? = null,
    ) {
        val key = headers["sec-websocket-key"] ?: run {
            socket.close()
            return
        }
        val acceptRaw = key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        val digest = MessageDigest.getInstance("SHA-1").digest(acceptRaw.toByteArray(StandardCharsets.US_ASCII))
        val accept = Base64.encodeToString(digest, Base64.NO_WRAP)

        val response = (
            "HTTP/1.1 101 Switching Protocols\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: $accept\r\n\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)
        output.write(response)
        output.flush()
        socket.soTimeout = 0

        val wsClient = WsClient(clientId, socket, output)
        wsClients.add(wsClient)
        logEvent("INFO", "WS", "Control socket joined: $clientId ($remoteIp)")
        updateViewerCount()

        executor.execute {
            try {
                wsClient.runSenderLoop(running)
            } finally {
                wsClients.remove(wsClient)
                wsClient.close()
                updateViewerCount()
            }
        }

        val initialState = buildStatusJson(type = "state").apply {
            if (!issuedSessionToken.isNullOrBlank()) put("sessionToken", issuedSessionToken)
        }
        wsClient.sendText(initialState.toString().toByteArray(StandardCharsets.UTF_8))

        try {
            while (running.get() && !socket.isClosed) {
                val b0 = input.read()
                if (b0 == -1) break
                val b1 = input.read()
                if (b1 == -1) break
                wsClient.markAlive()

                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var len = (b1 and 0x7F).toLong()
                if (len == 126L) {
                    val h = input.read()
                    val l = input.read()
                    if (h < 0 || l < 0) break
                    len = ((h shl 8) or l).toLong()
                } else if (len == 127L) {
                    val lenBytes = ByteArray(8)
                    readFully(input, lenBytes)
                    len = ByteBuffer.wrap(lenBytes).long
                    if (len < 0L) break
                }

                if (opcode == 0x8) break
                val mask = if (masked) ByteArray(4).also { readFully(input, it) } else null
                if (len > 524_288L) break
                val payload = ByteArray(len.toInt())
                readFully(input, payload)
                if (mask != null) {
                    for (i in payload.indices) {
                        payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                    }
                }

                when (opcode) {
                    0x9 -> wsClient.sendControlPong(payload)
                    0xA -> wsClient.markAlive()
                    0x1 -> handleIncomingWsJson(wsClient, remoteIp, String(payload, StandardCharsets.UTF_8))
                }
            }
        } catch (_: EOFException) {
        } catch (_: Exception) {
        } finally {
            wsClients.remove(wsClient)
            wsClient.close()
            updateViewerCount()
        }
    }

    private fun handleIncomingWsJson(wsClient: WsClient, remoteIp: String, jsonStr: String) {
        try {
            val json = JSONObject(jsonStr)
            when (json.optString("type")) {
                "hello" -> {
                    val dc = DeviceClass.fromWire(json.optString("deviceClass"))
                    val name = json.optString("name").take(32).takeIf { it.isNotBlank() }
                    val transport = json.optString("transport", "Control")
                    registerOrUpdateMeta(wsClient.clientId, remoteIp, dc, name, transport)
                    updateViewerCount()
                }
                "rtc_offer" -> {
                    val sdp = json.optString("sdp")
                    if (sdp.isNotBlank()) {
                        webRtcEngine.handleBrowserOffer(wsClient.clientId, sdp)
                    }
                }
                "rtc_ice" -> {
                    val cand = json.optJSONObject("candidate")
                    if (cand != null) {
                        webRtcEngine.handleRemoteIce(
                            wsClient.clientId,
                            cand.optString("candidate"),
                            cand.optString("sdpMid", "0"),
                            cand.optInt("sdpMLineIndex", 0),
                        )
                    }
                }
                "rtc_close" -> {
                    webRtcEngine.closePeer(wsClient.clientId)
                    updateViewerCount()
                }
                "progress" -> {
                    _receiverProgress.value = ReceiverProgress(
                        positionSeconds = json.optLong("position", 0L),
                        durationSeconds = json.optLong("duration", 0L),
                        isPaused = json.optBoolean("paused", false),
                    )
                }
                "ended" -> {
                    DiagnosticLogger.logReceiver(wsClient.clientId, "INFO", "CAST", "Receiver reported track ended")
                    _castEndedSignal.value = System.currentTimeMillis()
                }
                "ping" -> {
                    val clientRtt = json.optInt("rtt", -1)
                    if (clientRtt >= 0) {
                        clientRegistry[wsClient.clientId]?.let {
                            clientRegistry[wsClient.clientId] = it.copy(rttMs = clientRtt)
                        }
                    }
                    val reply = JSONObject().apply {
                        put("type", "pong")
                        put("ts", json.optLong("ts", System.currentTimeMillis()))
                    }
                    wsClient.sendText(reply.toString().toByteArray(StandardCharsets.UTF_8))
                }
                "stream_error" -> {
                    val reason = json.optString("reason")
                    val errUrl = json.optString("url").take(120)
                    logEvent("WARN", "CAST", "Receiver playback error: $reason")
                    DiagnosticLogger.logReceiver(wsClient.clientId, "ERROR", "CAST", "$reason${if (errUrl.isNotBlank()) " url=$errUrl" else ""}")
                    _castErrorSignal.value = System.currentTimeMillis()
                }
                "yt_error" -> {
                    val code = json.optInt("code", -1)
                    val msg = json.optString("message").ifBlank {
                        when (code) {
                            101, 150 -> "This YouTube video cannot be embedded by its owner (Error $code). Use Screen Mirroring instead."
                            153 -> "YouTube refused the embedded player (Error 153). Use Screen Mirroring instead."
                            100 -> "This YouTube video is private or unavailable (Error 100)."
                            else -> "YouTube could not play this video in the receiver (Error $code). Use Screen Mirroring instead."
                        }
                    }
                    logEvent("WARN", "YOUTUBE", "Player error code=$code: $msg")
                    DiagnosticLogger.logReceiver(wsClient.clientId, "ERROR", "YOUTUBE", msg)
                    _youtubeErrorSignal.value = System.currentTimeMillis() to msg
                }
                "client_log" -> {
                    if (diagnosticsEnabled) {
                        DiagnosticLogger.logReceiver(
                            clientId = wsClient.clientId,
                            level = json.optString("level", "INFO"),
                            category = json.optString("category", "RX"),
                            message = json.optString("message", ""),
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun handleSlideImageRequest(
        path: String,
        isHead: Boolean,
        output: OutputStream,
    ) {
        val parts = path.removePrefix("/api/slides/").split('/')
        if (parts.size != 2) {
            writeResponse(output, 400, "Bad Request", "text/plain", "Invalid slide path".toByteArray(StandardCharsets.UTF_8))
            return
        }
        val file = com.example.slides.SlidePdfRenderer.resolveSafeSlideFile(context, parts[0], parts[1])
        if (file == null) {
            writeResponse(output, 404, "Not Found", "text/plain", "Slide not found".toByteArray(StandardCharsets.UTF_8))
            return
        }
        val size = file.length()
        val header = (
            "HTTP/1.1 200 OK\r\n" +
                "Content-Type: image/png\r\n" +
                "Content-Length: $size\r\n" +
                "Cache-Control: no-cache\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Cross-Origin-Resource-Policy: cross-origin\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)
        output.write(header)
        output.flush()
        if (isHead) return
        file.inputStream().use { input ->
            input.copyTo(output, 16 * 1024)
        }
        output.flush()
    }

    private fun handleLocalMediaRequest(
        mediaId: String,
        isHead: Boolean,
        rangeHeader: String?,
        output: OutputStream,
    ) {
        val entry = localMediaStore.get(mediaId)
        if (entry == null) {
            writeResponse(output, 404, "Not Found", "text/plain", "Local media not found".toByteArray(StandardCharsets.UTF_8))
            return
        }

        val totalSize = localMediaStore.queryExactSize(entry)
        var startByte = 0L
        var endByte = if (totalSize > 0L) totalSize - 1L else -1L
        var isPartial = false

        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true) && totalSize > 0L) {
            val spec = rangeHeader.substring(6).substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash >= 0) {
                val startStr = spec.substring(0, dash).trim()
                val endStr = spec.substring(dash + 1).trim()
                if (startStr.isNotEmpty()) {
                    startByte = startStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    endByte = endStr.toLongOrNull()?.coerceAtMost(totalSize - 1L) ?: (totalSize - 1L)
                } else if (endStr.isNotEmpty()) {
                    val suffix = endStr.toLongOrNull() ?: 0L
                    startByte = (totalSize - suffix).coerceAtLeast(0L)
                    endByte = totalSize - 1L
                }
                if (startByte > endByte || startByte >= totalSize) {
                    val resp = (
                        "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                            "Content-Range: bytes */$totalSize\r\n" +
                            "Access-Control-Allow-Origin: *\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(StandardCharsets.US_ASCII)
                    output.write(resp)
                    output.flush()
                    return
                }
                isPartial = true
            }
        }

        val contentLength = if (totalSize > 0L) (endByte - startByte + 1L) else -1L
        val statusCode = if (isPartial) 206 else 200
        val statusText = if (isPartial) "Partial Content" else "OK"

        val sb = StringBuilder()
        sb.append("HTTP/1.1 $statusCode $statusText\r\n")
        sb.append("Content-Type: ${entry.mimeType}\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\n")
        sb.append("Cross-Origin-Resource-Policy: cross-origin\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("Accept-Ranges: ${if (totalSize > 0L) "bytes" else "none"}\r\n")
        if (isPartial) {
            sb.append("Content-Range: bytes $startByte-$endByte/$totalSize\r\n")
        }
        if (contentLength >= 0L) {
            sb.append("Content-Length: $contentLength\r\n")
        }
        val safeName = entry.displayName.replace("\"", "").replace("\r", "").replace("\n", "")
        sb.append("Content-Disposition: inline; filename=\"$safeName\"\r\n")
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        output.flush()

        if (isHead) return

        val pfd = localMediaStore.openFileDescriptor(entry)
        var bytesStarted = false
        if (pfd != null) {
            try {
                pfd.use { fd ->
                    java.io.FileInputStream(fd.fileDescriptor).use { fis ->
                        val channel = fis.channel
                        if (startByte > 0L) {
                            channel.position(startByte)
                        }
                        bytesStarted = true
                        copyChannelRange(
                            channel = channel,
                            contentLength = contentLength,
                            isRunning = { running.get() },
                            output = output,
                        )
                        return
                    }
                }
            } catch (_: IOException) {
                // Non-seekable pipe/socket FD before writing bytes falls through to InputStream path;
                // mid-stream socket errors abort cleanly without re-sending from offset 0.
                if (bytesStarted) return
            }
        }

        val stream = localMediaStore.openStream(entry) ?: return
        stream.use { input ->
            if (startByte > 0L) {
                var skipped = 0L
                val skipBuf = ByteArray(16 * 1024)
                while (skipped < startByte) {
                    val s = input.skip(startByte - skipped)
                    if (s > 0L) {
                        skipped += s
                    } else {
                        val toRead = minOf(skipBuf.size.toLong(), startByte - skipped).toInt()
                        val r = input.read(skipBuf, 0, toRead)
                        if (r <= 0) break
                        skipped += r
                    }
                }
            }
            val buf = ByteArray(64 * 1024)
            var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
            var copied = 0L
            while (running.get() && remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read == -1) break
                try {
                    output.write(buf, 0, read)
                    copied += read
                    if (contentLength >= 0L) remaining -= read
                    if (copied <= 262_144L) output.flush()
                } catch (_: IOException) {
                    return
                }
            }
            try {
                output.flush()
            } catch (_: IOException) {
            }
        }
    }

    private data class ProxyHeaderProfile(
        val name: String,
        val userAgent: String,
        val referer: String?,
        val origin: String?,
        val extraHeaders: Map<String, String> = emptyMap(),
    )

    private fun handleProxyRequest(
        targetUrl: String,
        isHead: Boolean,
        rangeHeader: String?,
        refererHeader: String?,
        userAgentParam: String?,
        headerIdParam: String?,
        token: String?,
        output: OutputStream,
    ) {
        if (!targetUrl.startsWith("http://", ignoreCase = true) && !targetUrl.startsWith("https://", ignoreCase = true)) {
            DiagnosticLogger.logApp("WARN", "PROXY", "Invalid proxy target URL: ${targetUrl.take(80)}")
            writeResponse(output, 400, "Bad Request", "text/plain", "Invalid URL parameter".toByteArray())
            return
        }

        val chromeDesktopUa = YouTubeClientHeaders.CHROME_DESKTOP_UA
        val androidMobileUa = YouTubeClientHeaders.ANDROID_MOBILE_UA

        val storedHeaders = com.example.castor.ProxyHeaderStore.sanitizeHeaders(
            com.example.castor.ProxyHeaderStore.get(headerIdParam),
            targetUrl,
        )
        val storedRef = com.example.castor.ProxyHeaderStore.headerIgnoreCase(storedHeaders, "Referer")
        val storedUa = com.example.castor.ProxyHeaderStore.headerIgnoreCase(storedHeaders, "User-Agent")
        val storedOrigin = com.example.castor.ProxyHeaderStore.headerIgnoreCase(storedHeaders, "Origin")
        val extraHeaders = storedHeaders.filterKeys {
            !it.equals("Referer", true) && !it.equals("User-Agent", true) && !it.equals("Origin", true)
        }

        val targetHost = extractHostLower(targetUrl)
        val effRefererInput = refererHeader?.takeIf { it.isNotBlank() } ?: storedRef
        val refererHost = effRefererInput?.let { extractHostLower(it) }
        val safeExternalReferer = effRefererInput?.takeIf {
            it.isNotBlank() && (refererHost == null || targetHost == null || refererHost != targetHost)
        }
        val detectedYtUa = detectYouTubeClientUa(targetUrl)
        val preferredUa = userAgentParam?.takeIf { it.isNotBlank() } ?: storedUa ?: detectedYtUa ?: chromeDesktopUa
        val isGoogleVideo = YouTubeClientHeaders.isGoogleVideoUrl(targetUrl)
        val isYtWebRef = safeExternalReferer?.contains("youtube.com", ignoreCase = true) == true

        val baseProfiles = buildList {
            if (extraHeaders.isNotEmpty() || !storedOrigin.isNullOrBlank()) {
                val cleanRef = if (isGoogleVideo && isYtWebRef) null else safeExternalReferer
                val cleanOrg = if (isGoogleVideo && storedOrigin?.contains("youtube.com", true) == true) {
                    null
                } else {
                    storedOrigin ?: cleanRef?.let { deriveOrigin(it) }
                }
                add(ProxyHeaderProfile("extracted-headers", preferredUa, cleanRef, cleanOrg, extraHeaders))
            }
            if (!safeExternalReferer.isNullOrBlank() && !(isGoogleVideo && isYtWebRef)) {
                add(ProxyHeaderProfile("ext-ref", preferredUa, safeExternalReferer, deriveOrigin(safeExternalReferer), extraHeaders))
            }
            // Clean direct profile (NO Referer / NO Origin) — best match for yt-dlp, CloudFront, S3, R2, direct MP4
            add(ProxyHeaderProfile("clean-ua", preferredUa, null, null, extraHeaders))
            // Truly cookieless fallback when an upstream CDN rejects forwarded Cookie headers (401/403)
            if (extraHeaders.keys.any { it.equals("Cookie", ignoreCase = true) }) {
                val noCookieExtras = extraHeaders.filterKeys { !it.equals("Cookie", ignoreCase = true) }
                add(ProxyHeaderProfile("clean-ua-no-cookie", preferredUa, null, null, noCookieExtras))
            }
            if (isGoogleVideo) {
                if (!detectedYtUa.isNullOrBlank() && detectedYtUa != preferredUa) {
                    add(ProxyHeaderProfile("yt-client-ua", detectedYtUa, null, null))
                }
                add(
                    ProxyHeaderProfile(
                        name = "yt-origin",
                        userAgent = chromeDesktopUa,
                        referer = "https://www.youtube.com/",
                        origin = "https://www.youtube.com",
                    ),
                )
            }
            if (preferredUa != androidMobileUa) {
                add(ProxyHeaderProfile("mobile-clean", androidMobileUa, null, null))
            }
        }
        val cachedWinner = targetHost?.let { winningProxyProfileByHost[it] }
        val profiles = if (cachedWinner != null) {
            val idxWin = baseProfiles.indexOfFirst { it.name == cachedWinner }
            if (idxWin > 0) listOf(baseProfiles[idxWin]) + baseProfiles.filterIndexed { i, _ -> i != idxWin }
            else baseProfiles
        } else {
            baseProfiles
        }

        var lastError: Exception? = null
        var lastFailedCode = 502
        var lastErrorBody = ""
        var headersSentToClient = false
        var activeRangeHeader = rangeHeader
        var retriedWithoutRange = false

        for ((idx, profile) in profiles.withIndex()) {
            val isLast = idx == profiles.lastIndex
            try {
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", profile.userAgent)
                    .header("Accept-Encoding", "identity")
                    .header("Accept", "*/*")
                profile.extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                if (!profile.referer.isNullOrBlank()) reqBuilder.header("Referer", profile.referer)
                if (!profile.origin.isNullOrBlank()) reqBuilder.header("Origin", profile.origin)
                if (!activeRangeHeader.isNullOrBlank()) reqBuilder.header("Range", activeRangeHeader)
                if (isHead) reqBuilder.head()

                val tStartMs = System.currentTimeMillis()
                proxyClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val ttfbMs = System.currentTimeMillis() - tStartMs
                    lastFailedCode = resp.code

                    val rawContentType = resp.header("Content-Type") ?: ""
                    val contentType = normalizeProxyMimeType(targetUrl, rawContentType)
                    val isHlsPlaylist = !isHead && (
                        targetUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                            contentType.contains("mpegurl", ignoreCase = true)
                        )
                    val looksLikeTextError = !isHlsPlaylist && !isHead &&
                        (resp.isSuccessful || resp.code == 206) &&
                        (rawContentType.startsWith("text/", true) || rawContentType.contains("json", true) || rawContentType.contains("xml", true))

                    if (resp.code == 416 && !activeRangeHeader.isNullOrBlank() && !retriedWithoutRange) {
                        DiagnosticLogger.logApp("WARN", "PROXY", "HTTP 416 on range=$activeRangeHeader; retrying without Range")
                        activeRangeHeader = null
                        retriedWithoutRange = true
                        return@use
                    }

                    val shouldRetryProfile = !isLast && (
                        resp.code in listOf(400, 401, 403, 404, 410, 429, 502, 503, 504) || looksLikeTextError
                        )
                    if (shouldRetryProfile) {
                        val snippet = if (!isHead) {
                            runCatching { resp.peekBody(200).string().replace(Regex("\\s+"), " ").trim().take(120) }.getOrDefault("")
                        } else ""
                        lastErrorBody = snippet
                        DiagnosticLogger.logApp(
                            "WARN",
                            "PROXY",
                            "Profile=${profile.name} HTTP ${resp.code} ct=$rawContentType (${ttfbMs}ms) retrying next${if (snippet.isNotEmpty()) " body=$snippet" else ""} · ${targetUrl.take(90)}",
                        )
                        if (resp.code >= 500 || resp.code == 429) Thread.sleep(150L * (idx + 1))
                        return@use
                    }

                    if (!resp.isSuccessful && resp.code != 206 && !isHead) {
                        lastErrorBody = runCatching { resp.peekBody(240).string().replace(Regex("\\s+"), " ").trim().take(160) }.getOrDefault("")
                    } else if ((resp.isSuccessful || resp.code == 206) && targetHost != null) {
                        if (winningProxyProfileByHost.size > 128) winningProxyProfileByHost.clear()
                        winningProxyProfileByHost[targetHost] = profile.name
                    }

                    DiagnosticLogger.logApp(
                        if (resp.isSuccessful || resp.code == 206) "INFO" else "WARN",
                        "PROXY",
                        "${if (isHead) "HEAD" else "GET"} ${resp.code} (${ttfbMs}ms) profile=${profile.name} type=$contentType len=${resp.header("Content-Length") ?: "?"} range=${activeRangeHeader ?: "none"}${if (lastErrorBody.isNotEmpty() && !resp.isSuccessful && resp.code != 206) " body=$lastErrorBody" else ""} ${targetUrl.take(100)}",
                    )

                    if (isHlsPlaylist && resp.isSuccessful) {
                        val playlist = resp.body?.string().orEmpty()
                        val resolvedBaseUrl = resp.request.url.toString()
                        val rewritten = rewriteHlsPlaylist(
                            playlist = playlist,
                            baseUrl = resolvedBaseUrl,
                            referer = safeExternalReferer,
                            userAgent = userAgentParam ?: storedUa,
                            headerId = headerIdParam,
                            token = token,
                        )
                        val bytes = rewritten.toByteArray(StandardCharsets.UTF_8)
                        headersSentToClient = true
                        writeResponse(output, resp.code, resp.message.ifBlank { "OK" }, "application/vnd.apple.mpegurl", bytes)
                        return
                    }

                    val statusText = resp.message.ifBlank { if (resp.code == 206) "Partial Content" else "OK" }
                    val contentEncoding = resp.header("Content-Encoding").orEmpty()
                    val acceptRanges = resp.header("Accept-Ranges")
                    val sb = StringBuilder()
                    sb.append("HTTP/1.1 ${resp.code} $statusText\r\n")
                    sb.append("Content-Type: $contentType\r\n")
                    sb.append("Access-Control-Allow-Origin: *\r\n")
                    sb.append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\n")
                    sb.append("Cross-Origin-Resource-Policy: cross-origin\r\n")
                    sb.append("Cache-Control: no-store\r\n")
                    if (!acceptRanges.isNullOrBlank()) {
                        sb.append("Accept-Ranges: $acceptRanges\r\n")
                    } else if (resp.code == 206 || resp.header("Content-Range") != null) {
                        sb.append("Accept-Ranges: bytes\r\n")
                    }
                    resp.header("Content-Range")?.let { sb.append("Content-Range: $it\r\n") }
                    if (contentEncoding.isBlank() || contentEncoding.equals("identity", true)) {
                        resp.header("Content-Length")?.let { sb.append("Content-Length: $it\r\n") }
                    }
                    sb.append("Connection: close\r\n\r\n")
                    output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
                    output.flush()
                    headersSentToClient = true

                    if (!isHead) {
                        val bodyStream = resp.body?.byteStream() ?: return
                        val buf = ByteArray(64 * 1024)
                        var bytesCopied = 0L
                        while (running.get()) {
                            val read = bodyStream.read(buf)
                            if (read == -1) break
                            try {
                                output.write(buf, 0, read)
                                bytesCopied += read
                                if (bytesCopied <= 262_144L) output.flush()
                            } catch (_: IOException) {
                                if (bytesCopied < 16_384L) {
                                    DiagnosticLogger.logApp("INFO", "PROXY", "Client closed early after ${bytesCopied}B (range=${activeRangeHeader ?: "none"})")
                                }
                                return
                            }
                        }
                    }
                    try {
                        output.flush()
                    } catch (_: IOException) {
                    }
                    return
                }
            } catch (e: IOException) {
                if (headersSentToClient) return
                lastError = e
                DiagnosticLogger.logApp("WARN", "PROXY", "Upstream IO error profile=${profile.name}: ${e.message} ${targetUrl.take(100)}")
                if (!isLast) {
                    try {
                        Thread.sleep(200L * (idx + 1))
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            } catch (e: Exception) {
                if (headersSentToClient) return
                lastError = e
                DiagnosticLogger.logApp("ERROR", "PROXY", "Unexpected error profile=${profile.name}: ${e.javaClass.simpleName}: ${e.message}")
                break
            }
        }

        if (!headersSentToClient) {
            val detail = lastErrorBody.ifBlank { lastError?.message ?: "Upstream rejected request" }
            writeResponse(
                output,
                if (lastFailedCode in 400..599) lastFailedCode else 502,
                if (lastFailedCode == 403) "Forbidden" else "Bad Gateway",
                "text/plain",
                "Proxy error (HTTP $lastFailedCode): $detail".toByteArray(StandardCharsets.UTF_8),
            )
        }
    }

    private fun extractHostLower(url: String): String? = try {
        URI(url).host?.lowercase(Locale.US)
    } catch (_: Exception) {
        null
    }

    private fun detectYouTubeClientUa(url: String): String? =
        YouTubeClientHeaders.detectClientUserAgent(url)

    private fun deriveOrigin(url: String): String? = try {
        val uri = URI(url)
        if (uri.scheme != null && uri.host != null) {
            val portPart = if (uri.port != -1) ":${uri.port}" else ""
            "${uri.scheme}://${uri.host}$portPart"
        } else null
    } catch (_: Exception) {
        null
    }

    private fun normalizeProxyMimeType(targetUrl: String, upstream: String): String {
        val clean = targetUrl.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        val lower = upstream.lowercase(Locale.US)
        if (lower.isNotBlank() && lower != "application/octet-stream" && lower != "binary/octet-stream") {
            return upstream
        }
        // Inspect URL-decoded mime= query parameter (fixes yt-dlp /videoplayback?mime=video%2Fmp4)
        val query = targetUrl.substringAfter('?', "").substringBefore('#')
        if (query.isNotBlank()) {
            val queryMime = query.split('&').firstNotNullOfOrNull { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0 && pair.substring(0, eq).equals("mime", ignoreCase = true)) {
                    try {
                        URLDecoder.decode(pair.substring(eq + 1), "UTF-8").lowercase(Locale.US)
                    } catch (_: Exception) {
                        pair.substring(eq + 1).lowercase(Locale.US)
                    }
                } else null
            }
            if (!queryMime.isNullOrBlank() && (queryMime.startsWith("video/") || queryMime.startsWith("audio/") || queryMime.contains("mpegurl"))) {
                return queryMime
            }
        }
        return when {
            clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            clean.endsWith(".ts") -> "video/mp2t"
            clean.endsWith(".m4s") -> "video/iso.segment"
            clean.endsWith(".mp4") || clean.endsWith(".m4v") || clean.endsWith("/videoplayback") -> "video/mp4"
            clean.endsWith(".webm") -> "video/webm"
            clean.endsWith(".mov") -> "video/quicktime"
            clean.endsWith(".mkv") -> "video/x-matroska"
            else -> upstream.ifBlank { "application/octet-stream" }
        }
    }

    private fun rewriteHlsPlaylist(
        playlist: String,
        baseUrl: String,
        referer: String?,
        userAgent: String?,
        headerId: String?,
        token: String?,
    ): String {
        val base = try {
            URI(baseUrl)
        } catch (_: Exception) {
            return playlist
        }
        val refParam = if (!referer.isNullOrBlank()) "&ref=${URLEncoder.encode(referer, "UTF-8")}" else ""
        val uaParam = if (!userAgent.isNullOrBlank()) "&ua=${URLEncoder.encode(userAgent, "UTF-8")}" else ""
        val hidParam = if (!headerId.isNullOrBlank()) "&hid=${URLEncoder.encode(headerId, "UTF-8")}" else ""
        val tokParam = if (!token.isNullOrBlank()) "&token=${URLEncoder.encode(token, "UTF-8")}" else ""
        val uriAttrRegex = Regex("""URI="([^"]+)"""")

        fun proxyWrap(raw: String): String = try {
            val resolved = base.resolve(raw).toString()
            "/api/proxy?url=${URLEncoder.encode(resolved, "UTF-8")}$refParam$uaParam$hidParam$tokParam"
        } catch (_: Exception) {
            raw
        }

        return playlist.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> line
                trimmed.startsWith("#") -> uriAttrRegex.replace(line) { m ->
                    """URI="${proxyWrap(m.groupValues[1])}""""
                }
                else -> proxyWrap(trimmed)
            }
        }
    }

    private fun writeCorsPreflight(output: OutputStream) {
        val resp = (
            "HTTP/1.1 204 No Content\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, HEAD, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Range, Content-Type, Authorization, Cache-Control, Origin, Accept\r\n" +
                "Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\n" +
                "Access-Control-Max-Age: 600\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)
        output.write(resp)
        output.flush()
    }

    private fun writeResponse(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $code $reason\r\n")
        sb.append("Content-Type: $contentType\r\n")
        sb.append("Content-Length: ${body.size}\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Cross-Origin-Resource-Policy: cross-origin\r\n")
        sb.append("Cache-Control: no-store\r\n")
        extraHeaders.forEach { (k, v) -> sb.append("$k: $v\r\n") }
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            try {
                URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                    URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            } catch (_: Exception) {
                null
            }
        }.toMap()
    }

    private fun readFully(input: InputStream, dest: ByteArray) {
        var offset = 0
        while (offset < dest.size) {
            val n = input.read(dest, offset, dest.size - offset)
            if (n < 0) throw EOFException()
            offset += n
        }
    }

    private class MjpegClient(
        val clientId: String,
        private val socket: Socket,
        private val out: OutputStream,
    ) {
        private val lock = Object()
        private var pendingFrame: Triple<ByteArray, ByteArray, ByteArray>? = null
        private val closed = AtomicBoolean(false)

        fun isClosedOrDead(): Boolean = closed.get() || socket.isClosed

        fun enqueueFrame(header: ByteArray, jpeg: ByteArray, tail: ByteArray, onDropped: () -> Unit) {
            if (isClosedOrDead()) return
            synchronized(lock) {
                if (pendingFrame != null) onDropped()
                pendingFrame = Triple(header, jpeg, tail)
                lock.notifyAll()
            }
        }

        fun runSenderLoop(serverRunning: AtomicBoolean) {
            while (serverRunning.get() && !isClosedOrDead()) {
                val next = synchronized(lock) {
                    while (pendingFrame == null && serverRunning.get() && !isClosedOrDead()) {
                        try {
                            lock.wait(2000L)
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                    val f = pendingFrame
                    pendingFrame = null
                    f
                } ?: continue

                try {
                    out.write(next.first)
                    out.write(next.second)
                    out.write(next.third)
                    out.flush()
                } catch (_: Exception) {
                    close()
                    return
                }
            }
        }

        fun close() {
            if (closed.compareAndSet(false, true)) {
                synchronized(lock) { lock.notifyAll() }
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private class AudioHttpClient(
        val clientId: String,
        private val socket: Socket,
        private val out: OutputStream,
    ) {
        private val lock = Object()
        private val queue = ArrayDeque<ByteArray>(24)
        private val closed = AtomicBoolean(false)

        fun isClosedOrDead(): Boolean = closed.get() || socket.isClosed

        fun enqueueChunk(chunk: ByteArray) {
            if (isClosedOrDead()) return
            synchronized(lock) {
                if (queue.size >= 24) queue.pollFirst()
                queue.addLast(chunk)
                lock.notifyAll()
            }
        }

        fun runSenderLoop(serverRunning: AtomicBoolean) {
            while (serverRunning.get() && !isClosedOrDead()) {
                val chunk = synchronized(lock) {
                    while (queue.isEmpty() && serverRunning.get() && !isClosedOrDead()) {
                        try {
                            lock.wait(2000L)
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                    queue.pollFirst()
                } ?: continue
                try {
                    out.write(chunk)
                    out.flush()
                } catch (_: Exception) {
                    close()
                    return
                }
            }
        }

        fun close() {
            if (closed.compareAndSet(false, true)) {
                synchronized(lock) { lock.notifyAll() }
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    /** Signaling, control & reliable low-latency audio WebSocket (ZERO video frames!). */
    private class WsClient(
        val clientId: String,
        private val socket: Socket,
        private val out: OutputStream,
    ) {
        private val lock = Object()
        private val writeLock = Any()
        private val controlQueue = ArrayDeque<Pair<Int, ByteArray>>()
        private val audioQueue = ArrayDeque<ByteArray>()
        private val closed = AtomicBoolean(false)

        @Volatile
        var lastSeenMs: Long = System.currentTimeMillis()

        fun markAlive() {
            lastSeenMs = System.currentTimeMillis()
        }

        fun sendText(data: ByteArray): Boolean {
            if (closed.get() || socket.isClosed) return false
            synchronized(lock) {
                if (controlQueue.size > 48) controlQueue.pollFirst()
                controlQueue.addLast(0x1 to data)
                lock.notifyAll()
            }
            return true
        }

        fun sendControlPing(data: ByteArray): Boolean {
            if (closed.get() || socket.isClosed) return false
            synchronized(lock) {
                if (controlQueue.size > 48) return false
                controlQueue.addLast(0x9 to data)
                lock.notifyAll()
            }
            return true
        }

        fun sendControlPong(data: ByteArray) {
            if (closed.get() || socket.isClosed) return
            synchronized(lock) {
                controlQueue.addLast(0xA to data)
                lock.notifyAll()
            }
        }

        fun enqueueAudio(data: ByteArray) {
            if (closed.get() || socket.isClosed) return
            synchronized(lock) {
                // 24 chunks (~960 ms safety buffer) with zero video competition
                if (audioQueue.size >= 24) audioQueue.pollFirst()
                audioQueue.addLast(data)
                lock.notifyAll()
            }
        }

        fun runSenderLoop(serverRunning: AtomicBoolean) {
            while (serverRunning.get() && !closed.get() && !socket.isClosed) {
                val item: Pair<Int, ByteArray>? = synchronized(lock) {
                    while (controlQueue.isEmpty() && audioQueue.isEmpty() &&
                        serverRunning.get() && !closed.get() && !socket.isClosed
                    ) {
                        try {
                            lock.wait(2000L)
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                    when {
                        controlQueue.isNotEmpty() -> controlQueue.pollFirst()
                        audioQueue.isNotEmpty() -> 0x2 to audioQueue.pollFirst()!!
                        else -> null
                    }
                }
                if (item != null && !writeFrameImmediate(item.first, item.second)) {
                    close()
                    return
                }
            }
        }

        private fun writeFrameImmediate(opcode: Int, data: ByteArray): Boolean = synchronized(writeLock) {
            try {
                if (closed.get() || socket.isClosed) return false
                val baos = ByteArrayOutputStream(data.size + 10)
                baos.write(0x80 or (opcode and 0x0F))
                when {
                    data.size < 126 -> baos.write(data.size)
                    data.size <= 65535 -> {
                        baos.write(126)
                        baos.write((data.size shr 8) and 0xFF)
                        baos.write(data.size and 0xFF)
                    }
                    else -> {
                        baos.write(127)
                        baos.write(ByteBuffer.allocate(8).putLong(data.size.toLong()).array())
                    }
                }
                baos.write(data)
                out.write(baos.toByteArray())
                out.flush()
                true
            } catch (_: Exception) {
                false
            }
        }

        fun close() {
            if (closed.compareAndSet(false, true)) {
                synchronized(lock) { lock.notifyAll() }
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    companion object {
        internal fun copyChannelRange(
            channel: java.nio.channels.ReadableByteChannel,
            contentLength: Long,
            isRunning: () -> Boolean,
            output: OutputStream,
        ) {
            val buf = ByteArray(64 * 1024)
            val byteBuf = ByteBuffer.wrap(buf)
            var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
            var copied = 0L
            while (isRunning() && remaining > 0L) {
                byteBuf.clear()
                val maxRead = minOf(buf.size.toLong(), remaining).toInt()
                byteBuf.limit(maxRead)
                val read = channel.read(byteBuf)
                if (read <= 0) {
                    if (read == -1) break
                    continue
                }
                output.write(buf, 0, read)
                copied += read
                if (contentLength >= 0L) remaining -= read
                if (copied <= 262_144L) output.flush()
            }
            try {
                output.flush()
            } catch (_: IOException) {
            }
        }
    }
}
