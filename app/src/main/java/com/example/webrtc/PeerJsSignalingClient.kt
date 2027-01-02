package com.example.webrtc

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Standard PeerJS Cloud WebSocket signaling client compatible with 0.peerjs.com and peerjs@1.5.x.
 *
 * Connects to:
 *   wss://0.peerjs.com/peerjs?key=peerjs&id=<PEER_ID>&token=<RANDOM_TOKEN>
 *
 * Supports two-way PeerJS media signaling: OPEN, OFFER, ANSWER, CANDIDATE, LEAVE, EXPIRE, ERROR.
 */
/**
 * Single configuration object for the PeerJS signaling server in the Android app.
 * Keep this in sync with PEERJS_CONFIG in netlify-receiver/index.html.
 */
data class PeerJsServerConfig(
    val host: String = "0.peerjs.com",
    val port: Int = 443,
    val path: String = "/",
    val key: String = "peerjs",
    val secure: Boolean = true,
    val peerPrefix: String = "profman9cast-",
)

class PeerJsSignalingClient(
    private val listener: Listener,
    private val serverConfig: PeerJsServerConfig = DEFAULT_SERVER_CONFIG,
) {
    interface Listener {
        fun onOpen(peerId: String)
        fun onOffer(srcPeerId: String, connectionId: String, mediaType: String, sdp: String, metadata: JSONObject?)
        fun onAnswer(srcPeerId: String, connectionId: String, sdp: String)
        fun onCandidate(srcPeerId: String, connectionId: String, candidate: String, sdpMid: String, sdpMLineIndex: Int)
        fun onPeerGone(srcPeerId: String, reason: String)
        fun onError(errorType: String, message: String)
        fun onDisconnected(code: Int, reason: String)
    }

    companion object {
        val DEFAULT_SERVER_CONFIG = PeerJsServerConfig()

        val BROKER_HOST: String get() = DEFAULT_SERVER_CONFIG.host
        val BROKER_PORT: Int get() = DEFAULT_SERVER_CONFIG.port
        val BROKER_PATH: String get() = DEFAULT_SERVER_CONFIG.path
        val BROKER_SECURE: Boolean get() = DEFAULT_SERVER_CONFIG.secure
        val PEER_PREFIX: String get() = DEFAULT_SERVER_CONFIG.peerPrefix

        private const val HEARTBEAT_INTERVAL_SEC = 15L
        private val rng = SecureRandom()
        private val ALPHANUM = "abcdefghijkmnpqrstuvwxyz23456789"

        fun generateSixDigitCode(): String {
            val value = 100_000 + rng.nextInt(900_000)
            return String.format(Locale.US, "%06d", value)
        }

        fun formatDisplayCode(raw: String): String {
            val digits = raw.filter { it.isDigit() }
            return if (digits.length == 6) "${digits.substring(0, 3)} ${digits.substring(3, 6)}" else digits
        }

        fun peerIdForCode(rawCode: String): String? {
            val trimmed = rawCode.trim()
            if (trimmed.startsWith(PEER_PREFIX) && trimmed.length > PEER_PREFIX.length) {
                return trimmed
            }
            val digits = trimmed.filter { it.isDigit() }
            return if (digits.length == 6) "$PEER_PREFIX$digits" else null
        }

        fun generateRandomClientPeerId(roleTag: String = "s"): String =
            "$PEER_PREFIX$roleTag${randomAlnum(8)}"

        fun generateToken(): String = randomAlnum(14)

        fun generateConnectionId(): String = "mc_${randomAlnum(10)}"

        fun buildWebSocketUrl(
            peerId: String,
            token: String,
            config: PeerJsServerConfig = DEFAULT_SERVER_CONFIG,
        ): String {
            val scheme = if (config.secure) "wss" else "ws"
            val defaultPort = if (config.secure) 443 else 80
            val portPart = if (config.port == defaultPort || config.port <= 0) "" else ":${config.port}"
            val rawPath = config.path.trim().ifEmpty { "/" }
            val normalizedPath = buildString {
                if (!rawPath.startsWith("/")) append("/")
                append(rawPath.trimEnd('/'))
                append("/peerjs")
            }
            return "$scheme://${config.host}$portPart$normalizedPath?key=${config.key}&id=$peerId&token=$token"
        }

        fun buildDenyPayload(connectionId: String?, reason: String = "denied"): JSONObject =
            JSONObject().apply {
                if (!connectionId.isNullOrBlank()) put("connectionId", connectionId)
                put("reason", reason)
                put("denied", true)
            }

        private val sharedWsClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .build()
        }

        private fun randomAlnum(len: Int): String {
            val chars = CharArray(len)
            for (i in 0 until len) {
                chars[i] = ALPHANUM[rng.nextInt(ALPHANUM.length)]
            }
            return String(chars)
        }
    }

    private val tag = "PeerJsSignaling"

    private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "PeerJsHeartbeat").apply { isDaemon = true }
    }

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    var currentPeerId: String? = null
        private set

    @Volatile
    var currentToken: String? = null
        private set

    @Volatile
    var isOpen: Boolean = false
        private set

    private val closing = AtomicBoolean(false)
    private val pendingOutgoing = ConcurrentLinkedQueue<String>()
    private var heartbeatFuture: ScheduledFuture<*>? = null

    @Synchronized
    fun connect(peerId: String, reusableToken: String? = null) {
        disconnectInternal(notifyDisconnect = false)
        closing.set(false)
        currentPeerId = peerId
        isOpen = false

        val token = reusableToken?.trim()?.takeIf { it.isNotEmpty() } ?: generateToken()
        currentToken = token
        val url = buildWebSocketUrl(peerId, token, serverConfig)
        val req = Request.Builder().url(url).build()

        webSocket = sharedWsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (webSocket !== ws || closing.get()) return
                startHeartbeat(ws)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (webSocket !== ws || closing.get()) return
                handleRawMessage(text)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                if (webSocket !== ws) return
                ws.close(code, reason)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (webSocket !== ws) return
                stopHeartbeat()
                isOpen = false
                if (!closing.get()) {
                    listener.onDisconnected(code, reason)
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== ws) return
                stopHeartbeat()
                isOpen = false
                if (!closing.get()) {
                    listener.onError("SOCKET", t.message ?: "PeerJS WebSocket failed")
                    listener.onDisconnected(-1, t.message ?: "Connection failed")
                }
            }
        })
    }

    fun disconnect() {
        disconnectInternal(notifyDisconnect = false)
    }

    @Synchronized
    private fun disconnectInternal(notifyDisconnect: Boolean) {
        closing.set(true)
        stopHeartbeat()
        isOpen = false
        pendingOutgoing.clear()
        val ws = webSocket
        webSocket = null
        try {
            ws?.close(1000, "Client closed")
        } catch (_: Exception) {
        }
        if (notifyDisconnect) {
            listener.onDisconnected(1000, "Client closed")
        }
    }

    fun release() {
        disconnect()
        try {
            scheduler.shutdownNow()
        } catch (_: Exception) {
        }
    }

    fun sendOffer(
        dstPeerId: String,
        connectionId: String,
        sdp: String,
        metadata: JSONObject? = null,
    ): Boolean {
        val payload = JSONObject().apply {
            put("sdp", JSONObject().apply {
                put("type", "offer")
                put("sdp", sdp)
            })
            put("type", "media")
            put("connectionId", connectionId)
            put("browser", "Android")
            if (metadata != null) put("metadata", metadata)
        }
        return sendEnvelope("OFFER", dstPeerId, payload)
    }

    fun sendAnswer(
        dstPeerId: String,
        connectionId: String,
        sdp: String,
    ): Boolean {
        val payload = JSONObject().apply {
            put("sdp", JSONObject().apply {
                put("type", "answer")
                put("sdp", sdp)
            })
            put("type", "media")
            put("connectionId", connectionId)
            put("browser", "Android")
        }
        return sendEnvelope("ANSWER", dstPeerId, payload)
    }

    fun sendCandidate(
        dstPeerId: String,
        connectionId: String,
        candidate: String,
        sdpMid: String,
        sdpMLineIndex: Int,
    ): Boolean {
        val payload = JSONObject().apply {
            put("candidate", JSONObject().apply {
                put("candidate", candidate)
                put("sdpMid", sdpMid)
                put("sdpMLineIndex", sdpMLineIndex)
            })
            put("type", "media")
            put("connectionId", connectionId)
        }
        return sendEnvelope("CANDIDATE", dstPeerId, payload)
    }

    fun sendLeave(dstPeerId: String, connectionId: String? = null) {
        val payload = JSONObject().apply {
            if (!connectionId.isNullOrBlank()) put("connectionId", connectionId)
        }
        sendEnvelope("LEAVE", dstPeerId, payload)
    }

    /**
     * Explicitly notifies a dialing receiver that the user denied the request (or timed out),
     * so the browser stops auto-redialing and displays the "Not allowed" message.
     */
    fun sendDeny(dstPeerId: String, connectionId: String? = null, reason: String = "denied"): Boolean {
        return sendEnvelope("LEAVE", dstPeerId, buildDenyPayload(connectionId, reason))
    }

    private fun sendEnvelope(type: String, dstPeerId: String, payload: JSONObject): Boolean {
        val msg = JSONObject().apply {
            put("type", type)
            put("dst", dstPeerId)
            put("payload", payload)
        }.toString()
        val ws = webSocket
        if (ws == null || !isOpen) {
            if (pendingOutgoing.size < 64) pendingOutgoing.add(msg)
            return false
        }
        return ws.send(msg)
    }

    private fun flushPending(ws: WebSocket) {
        while (true) {
            val next = pendingOutgoing.poll() ?: break
            ws.send(next)
        }
    }

    private fun startHeartbeat(ws: WebSocket) {
        stopHeartbeat()
        if (scheduler.isShutdown) return
        val hb = """{"type":"HEARTBEAT"}"""
        try {
            heartbeatFuture = scheduler.scheduleAtFixedRate({
                try {
                    if (webSocket === ws && !closing.get()) {
                        ws.send(hb)
                    }
                } catch (_: Exception) {
                }
            }, HEARTBEAT_INTERVAL_SEC, HEARTBEAT_INTERVAL_SEC, TimeUnit.SECONDS)
        } catch (_: Exception) {
        }
    }

    private fun stopHeartbeat() {
        try {
            heartbeatFuture?.cancel(false)
        } catch (_: Exception) {
        }
        heartbeatFuture = null
    }

    internal fun handleRawMessage(raw: String) {
        val obj = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return
        }
        val type = obj.optString("type", "").uppercase(Locale.US)
        val src = obj.optString("src", "")
        val payload = obj.optJSONObject("payload")

        when (type) {
            "OPEN" -> {
                isOpen = true
                webSocket?.let { flushPending(it) }
                listener.onOpen(currentPeerId.orEmpty())
            }
            "HEARTBEAT" -> Unit
            "OFFER" -> {
                if (payload == null) return
                val mediaType = payload.optString("type", "media")
                val connId = payload.optString("connectionId", "")
                val sdpObj = payload.optJSONObject("sdp")
                val sdp = sdpObj?.optString("sdp", "").orEmpty()
                val metadata = payload.optJSONObject("metadata")
                if (src.isNotBlank() && connId.isNotBlank() && sdp.isNotBlank()) {
                    listener.onOffer(src, connId, mediaType, sdp, metadata)
                }
            }
            "ANSWER" -> {
                if (payload == null) return
                val connId = payload.optString("connectionId", "")
                val sdpObj = payload.optJSONObject("sdp")
                val sdp = sdpObj?.optString("sdp", "").orEmpty()
                if (src.isNotBlank() && connId.isNotBlank() && sdp.isNotBlank()) {
                    listener.onAnswer(src, connId, sdp)
                }
            }
            "CANDIDATE" -> {
                if (payload == null) return
                val connId = payload.optString("connectionId", "")
                val candObj = payload.optJSONObject("candidate") ?: return
                val candStr = candObj.optString("candidate", "")
                val sdpMid = candObj.optString("sdpMid", "0")
                val mLineIdx = candObj.optInt("sdpMLineIndex", 0)
                if (src.isNotBlank() && connId.isNotBlank() && candStr.isNotBlank()) {
                    listener.onCandidate(src, connId, candStr, sdpMid, mLineIdx)
                }
            }
            "LEAVE", "EXPIRE" -> {
                if (src.isNotBlank()) {
                    listener.onPeerGone(src, type)
                }
            }
            "ID-TAKEN", "INVALID-ID", "INVALID-KEY", "ERROR", "PEER-UNAVAILABLE" -> {
                val msg = payload?.optString("msg").orEmpty()
                    .ifBlank { obj.optString("msg").ifBlank { type } }
                Log.w(tag, "PeerJS signal [$type] src=$src msg=$msg")
                listener.onError(type, msg)
            }
        }
    }
}
