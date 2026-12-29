package com.example.webrtc

import android.content.Context
import android.util.Log
import com.example.util.SyncCodeUtils
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.JavaI420Buffer
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Multi-peer hardware-accelerated WebRTC host engine sharing ONE single VideoSource/VideoTrack
 * across all connected browsers (PC, modern TV, Netlify fallback).
 *
 * Frames are pushed directly from ScreenCaptureService's single ImageReader RGBA buffer
 * so MediaProjection only captures once regardless of how many devices are watching.
 */
class WebRtcHostEngine(
    private val appContext: Context,
    private val onSignalIce: (clientId: String, candidateJson: JSONObject) -> Unit,
    private val onSignalAnswer: (clientId: String, sdp: String) -> Unit,
    private val onPeerStateChanged: (clientId: String, state: String) -> Unit,
    private val onLog: (level: String, message: String) -> Unit,
) {
    private val tag = "WebRtcHostEngine"
    private val initialized = AtomicBoolean(false)
    private val initFailed = AtomicBoolean(false)
    private val initLock = Any()

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null

    private val peers = ConcurrentHashMap<String, PeerEntry>()
    private val activePeerCount = AtomicInteger(0)

    @Volatile
    var stunFallbackEnabled: Boolean = false

    @Volatile
    var maxPeers: Int = 8

    @Volatile
    var targetBitrateMbps: Float = 4.0f

    @Volatile
    var targetFps: Int = 30

    // Reusable I420 conversion scratch array (only reallocated when capture size changes)
    private val argbLock = Any()
    private var argbScratch: IntArray = IntArray(0)

    private data class PeerEntry(
        val clientId: String,
        val pc: PeerConnection,
        var videoSender: RtpSender? = null,
        @Volatile var connected: Boolean = false,
        @Volatile var remoteDescSet: Boolean = false,
        val pendingIce: MutableList<IceCandidate> = mutableListOf(),
        val gatheredIce: MutableList<JSONObject> = mutableListOf(),
    )

    fun hasConnectedOrPendingPeers(): Boolean = peers.isNotEmpty()

    fun getActivePeerIds(): Set<String> = peers.keys.toSet()

    fun getConnectedCount(): Int = activePeerCount.get()

    fun isAvailable(): Boolean = !initFailed.get()

    private fun ensureInitialized(): Boolean {
        if (initialized.get()) return true
        if (initFailed.get()) return false
        synchronized(initLock) {
            if (initialized.get()) return true
            if (initFailed.get()) return false
            return try {
                val initOpts = PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(initOpts)

                val egl = EglBase.create()
                eglBase = egl

                val encFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
                val decFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)

                val pcf = PeerConnectionFactory.builder()
                    .setVideoEncoderFactory(encFactory)
                    .setVideoDecoderFactory(decFactory)
                    .setOptions(PeerConnectionFactory.Options().apply {
                        disableEncryption = false
                    })
                    .createPeerConnectionFactory()

                val vSource = pcf.createVideoSource(false)
                val vTrack = pcf.createVideoTrack("lancast_video_0", vSource)
                vTrack.setEnabled(true)

                factory = pcf
                videoSource = vSource
                videoTrack = vTrack
                initialized.set(true)
                onLog("OK", "WebRTC engine ready (shared HW VideoTrack)")
                true
            } catch (t: Throwable) {
                initFailed.set(true)
                Log.e(tag, "Failed to initialize WebRTC: ${t.message}", t)
                onLog("WARN", "WebRTC unavailable: ${t.message}. Using MJPEG fallback.")
                false
            }
        }
    }

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        if (!stunFallbackEnabled) return emptyList()
        return listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        )
    }

    private fun createPeerEntry(clientId: String): PeerEntry? {
        if (!ensureInitialized()) return null
        val pcf = factory ?: return null
        val vTrack = videoTrack ?: return null

        // Clean up existing entry for same clientId on reconnect
        closePeer(clientId)

        if (peers.size >= maxPeers) {
            onLog("WARN", "WebRTC max peers ($maxPeers) reached; rejecting $clientId")
            return null
        }

        val rtcCfg = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
        }

        lateinit var entry: PeerEntry
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                val label = state?.name ?: "UNKNOWN"
                val wasConn = entry.connected
                val nowConn = state == PeerConnection.IceConnectionState.CONNECTED ||
                    state == PeerConnection.IceConnectionState.COMPLETED
                entry.connected = nowConn
                if (nowConn && !wasConn) activePeerCount.incrementAndGet()
                else if (!nowConn && wasConn) activePeerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
                onPeerStateChanged(clientId, label)

                if (state == PeerConnection.IceConnectionState.FAILED ||
                    state == PeerConnection.IceConnectionState.CLOSED
                ) {
                    // Never dispose PeerConnection synchronously inside WebRTC's own callback thread
                    closePeerAsync(clientId, entry)
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val obj = JSONObject().apply {
                    put("candidate", candidate.sdp)
                    put("sdpMid", candidate.sdpMid ?: "0")
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                }
                synchronized(entry.gatheredIce) {
                    if (entry.gatheredIce.size < 24) entry.gatheredIce.add(obj)
                }
                onSignalIce(clientId, obj)
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {}

            override fun onRemoveStream(stream: MediaStream?) {}

            override fun onDataChannel(dc: DataChannel?) {}

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        }

        val pc = pcf.createPeerConnection(rtcCfg, observer) ?: return null
        entry = PeerEntry(clientId = clientId, pc = pc)

        // Attach shared single VideoTrack as SEND_ONLY
        val sender = pc.addTrack(vTrack, listOf("lancast_stream"))
        entry.videoSender = sender
        applyBitrateCap(sender)

        peers[clientId] = entry
        return entry
    }

    private fun applyBitrateCap(sender: RtpSender?) {
        try {
            val s = sender ?: return
            val params = s.parameters ?: return
            val maxBps = (targetBitrateMbps.coerceIn(0.6f, 12f) * 1_000_000f).toInt()
            // Scale per-peer slightly when hosting many devices simultaneously
            val perPeerScale = when {
                peers.size >= 5 -> 0.55f
                peers.size >= 3 -> 0.75f
                else -> 1.0f
            }
            val effectiveBps = (maxBps * perPeerScale).toInt().coerceAtLeast(500_000)
            params.encodings.forEach { enc ->
                enc.maxBitrateBps = effectiveBps
                enc.minBitrateBps = 250_000
                enc.maxFramerate = targetFps.coerceIn(15, 60)
            }
            s.parameters = params
        } catch (_: Exception) {
        }
    }

    fun updateBitrateCap(mbps: Float) {
        targetBitrateMbps = mbps.coerceIn(0.6f, 12f)
        peers.values.forEach { applyBitrateCap(it.videoSender) }
    }

    fun updateFrameRateCap(fps: Int) {
        targetFps = fps.coerceIn(15, 60)
        peers.values.forEach { applyBitrateCap(it.videoSender) }
    }

    /** Handles a browser-generated SDP offer and replies with an SDP answer. */
    fun handleBrowserOffer(clientId: String, sdpOffer: String) {
        val entry = createPeerEntry(clientId) ?: return
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpOffer)
        entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                entry.remoteDescSet = true
                flushPendingIce(entry)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
                }
                entry.pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null) return
                        entry.pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                onSignalAnswer(clientId, answerDesc.description)
                                onLog("OK", "WebRTC answer sent to $clientId")
                            }

                            override fun onSetFailure(error: String?) {
                                onLog("WARN", "WebRTC setLocalDesc failed for $clientId: $error")
                            }
                        }, answerDesc)
                    }

                    override fun onCreateFailure(error: String?) {
                        onLog("WARN", "WebRTC createAnswer failed for $clientId: $error")
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                onLog("WARN", "WebRTC setRemoteOffer failed for $clientId: $error")
                closePeer(clientId)
            }
        }, remoteDesc)
    }

    fun handleRemoteIce(clientId: String, candidateStr: String, sdpMid: String, sdpMLineIndex: Int) {
        val entry = peers[clientId] ?: return
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        synchronized(entry.pendingIce) {
            if (!entry.remoteDescSet) {
                if (entry.pendingIce.size < 32) entry.pendingIce.add(candidate)
                return
            }
        }
        try {
            entry.pc.addIceCandidate(candidate)
        } catch (_: Exception) {
        }
    }

    private fun flushPendingIce(entry: PeerEntry) {
        val list = synchronized(entry.pendingIce) {
            val copy = entry.pendingIce.toList()
            entry.pendingIce.clear()
            copy
        }
        list.forEach {
            try {
                entry.pc.addIceCandidate(it)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Generates a self-contained compressed Offer Code (with gathered ICE candidates baked in)
     * so a user on the Netlify fallback page can pair manually even if direct HTTP local IP is blocked.
     */
    fun createManualRoomOffer(
        clientId: String = "netlify_manual",
        onResult: (Result<String>) -> Unit,
    ) {
        val entry = createPeerEntry(clientId)
        if (entry == null) {
            onResult(Result.failure(IllegalStateException("WebRTC engine unavailable")))
            return
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        }
        entry.pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(offer: SessionDescription?) {
                if (offer == null) {
                    onResult(Result.failure(IllegalStateException("Offer creation returned null")))
                    return
                }
                entry.pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        // Brief ICE gathering wait (1.5s) to bundle host/srflx candidates cleanly
                        Thread {
                            try {
                                Thread.sleep(1500L)
                            } catch (_: InterruptedException) {
                            }
                            if (peers[clientId] !== entry) return@Thread
                            val finalSdp = entry.pc.localDescription?.description ?: offer.description
                            val iceSnapshot = synchronized(entry.gatheredIce) {
                                JSONArray().apply { entry.gatheredIce.forEach { put(it) } }
                            }
                            val payload = JSONObject().apply {
                                put("type", "offer")
                                put("sdp", finalSdp)
                                put("ice", iceSnapshot)
                            }.toString()
                            onResult(Result.success(SyncCodeUtils.compressSignalPayload(payload)))
                        }.apply { isDaemon = true; start() }
                    }

                    override fun onSetFailure(error: String?) {
                        onResult(Result.failure(IllegalStateException(error ?: "setLocalDescription failed")))
                    }
                }, offer)
            }

            override fun onCreateFailure(error: String?) {
                onResult(Result.failure(IllegalStateException(error ?: "createOffer failed")))
            }
        }, constraints)
    }

    fun acceptManualRoomAnswer(answerToken: String, clientId: String = "netlify_manual"): Result<Unit> {
        val raw = SyncCodeUtils.decompressSignalPayload(answerToken)
            ?: return Result.failure(IllegalArgumentException("Invalid Answer Code format."))
        val entry = peers[clientId]
            ?: return Result.failure(IllegalStateException("Generate an Offer Code first."))
        return try {
            val json = JSONObject(raw)
            val sdp = json.optString("sdp")
            if (sdp.isBlank()) return Result.failure(IllegalArgumentException("Answer Code missing SDP."))
            val desc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
            entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    entry.remoteDescSet = true
                    flushPendingIce(entry)
                    val iceArr = json.optJSONArray("ice")
                    if (iceArr != null) {
                        for (i in 0 until iceArr.length()) {
                            val c = iceArr.optJSONObject(i) ?: continue
                            handleRemoteIce(
                                clientId,
                                c.optString("candidate"),
                                c.optString("sdpMid", "0"),
                                c.optInt("sdpMLineIndex", 0),
                            )
                        }
                    }
                    onLog("OK", "Netlify manual WebRTC answer accepted")
                }

                override fun onSetFailure(error: String?) {
                    onLog("WARN", "Manual WebRTC answer failed: $error")
                }
            }, desc)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pushes a single Bitmap frame to ALL connected WebRTC peers using one shared I420 conversion.
     * Returns early with near-zero cost when no WebRTC peers are attached.
     */
    fun pushBitmapFrame(bitmap: android.graphics.Bitmap, timestampNs: Long) {
        if (!initialized.get() || peers.isEmpty()) return
        val source = videoSource ?: return
        val width = bitmap.width
        val height = bitmap.height
        if (width < 2 || height < 2) return
        val evenW = width and 1.inv()
        val evenH = height and 1.inv()

        val i420 = try {
            JavaI420Buffer.allocate(evenW, evenH)
        } catch (_: Throwable) {
            return
        }

        try {
            synchronized(argbLock) {
                val pixelCount = evenW * evenH
                if (argbScratch.size < pixelCount) argbScratch = IntArray(pixelCount)
                bitmap.getPixels(argbScratch, 0, evenW, 0, 0, evenW, evenH)
                convertArgbToI420(
                    argbScratch,
                    evenW,
                    evenH,
                    i420.dataY,
                    i420.strideY,
                    i420.dataU,
                    i420.strideU,
                    i420.dataV,
                    i420.strideV,
                )
            }
            val frame = VideoFrame(i420, 0, timestampNs)
            source.capturerObserver.onFrameCaptured(frame)
            frame.release()
        } catch (_: Throwable) {
            i420.release()
        }
    }

    private fun convertArgbToI420(
        argb: IntArray,
        width: Int,
        height: Int,
        yBuf: ByteBuffer,
        strideY: Int,
        uBuf: ByteBuffer,
        strideU: Int,
        vBuf: ByteBuffer,
        strideV: Int,
    ) {
        var idx = 0
        for (y in 0 until height) {
            val yRowOffset = y * strideY
            val uvRowOffset = (y shr 1) * strideU
            val vRowOffset = (y shr 1) * strideV
            val isEvenY = (y and 1) == 0
            for (x in 0 until width) {
                val px = argb[idx++]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(yRowOffset + x, yVal.coerceIn(0, 255).toByte())

                if (isEvenY && (x and 1) == 0) {
                    val uvX = x shr 1
                    val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uBuf.put(uvRowOffset + uvX, uVal.coerceIn(0, 255).toByte())
                    vBuf.put(vRowOffset + uvX, vVal.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun closePeerAsync(clientId: String, expectedEntry: PeerEntry) {
        Thread({
            if (peers.remove(clientId, expectedEntry)) {
                if (expectedEntry.connected) {
                    expectedEntry.connected = false
                    activePeerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
                }
                try {
                    expectedEntry.pc.close()
                    expectedEntry.pc.dispose()
                } catch (_: Exception) {
                }
            }
        }, "WebRtcClose-$clientId").apply { isDaemon = true; start() }
    }

    fun closePeer(clientId: String) {
        val removed = peers.remove(clientId) ?: return
        if (removed.connected) {
            removed.connected = false
            activePeerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
        }
        try {
            removed.pc.close()
            removed.pc.dispose()
        } catch (_: Exception) {
        }
    }

    fun closeAllPeers() {
        val ids = peers.keys.toList()
        ids.forEach { closePeer(it) }
        activePeerCount.set(0)
    }

    fun release() {
        closeAllPeers()
        synchronized(initLock) {
            try {
                videoTrack?.dispose()
            } catch (_: Exception) {
            }
            videoTrack = null
            try {
                videoSource?.dispose()
            } catch (_: Exception) {
            }
            videoSource = null
            try {
                factory?.dispose()
            } catch (_: Exception) {
            }
            factory = null
            try {
                eglBase?.release()
            } catch (_: Exception) {
            }
            eglBase = null
            initialized.set(false)
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
