package com.example.webrtc

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.JavaI420Buffer
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Multi-peer hardware-accelerated WebRTC engine supporting both:
 *  1) Local Wi-Fi (/watch) low-latency hosting
 *  2) Cross-network PeerJS Cloud + Metered TURN two-way screen & internal system audio casting
 *
 * Shares ONE single VideoSource/VideoTrack and ONE 48kHz AudioSource/AudioTrack
 * in the same MediaStream ("profman9cast_stream") for tight A/V sync across connected viewers.
 *
 * All PeerConnection native mutations and teardown are strictly serialized onto [pcExecutor]
 * and never call PeerConnection.close()/dispose() synchronously from WebRTC signaling callbacks,
 * preventing native signaling_thread use-after-free SIGSEGV crashes.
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
    private val released = AtomicBoolean(false)
    private val initLock = Any()
    private val videoSourceLock = Any()

    // Dedicated network/IO pool for blocking TURN credential fetches
    private val asyncExecutor: ExecutorService = Executors.newCachedThreadPool { r ->
        Thread(r, "WebRtcAsync").apply { isDaemon = true }
    }

    // Single-threaded executor serializing all PeerConnection creation, SDP/ICE ops, and teardown
    private val pcExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "WebRtcPcLifecycle").apply { isDaemon = true }
    }

    private var eglBase: EglBase? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null

    private val peers = ConcurrentHashMap<String, PeerEntry>()
    private val liveEntries = ConcurrentHashMap.newKeySet<PeerEntry>()
    private val earlyIceCandidates = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private val activePeerCount = AtomicInteger(0)

    @Volatile
    var onCloudIceCandidate: ((clientId: String, candidate: String, sdpMid: String, sdpMLineIndex: Int) -> Unit)? = null

    @Volatile
    var onCloudIceCandidateObserved: ((side: String, candidate: String) -> Unit)? = null

    @Volatile
    var onCloudRelayStatus: ((hasTurnRelay: Boolean, fallbackReason: String?) -> Unit)? = null

    @Volatile
    var onCloudPeerState: ((clientId: String, state: String, routeLabel: String) -> Unit)? = null

    @Volatile
    var onRemoteVideoTrack: ((clientId: String, track: VideoTrack?) -> Unit)? = null

    @Volatile
    var onSystemAudioSamples: ((samples: ShortArray, sampleRate: Int, channels: Int) -> Unit)? = null

    @Volatile
    var stunFallbackEnabled: Boolean = false

    @Volatile
    var maxPeers: Int = 8

    @Volatile
    var targetBitrateMbps: Float = 4.0f

    @Volatile
    var targetFps: Int = 30

    @Volatile
    private var activeProjection: MediaProjection? = null

    @Volatile
    private var systemAudioEnabled: Boolean = true

    @Volatile
    private var micAudioEnabled: Boolean = false

    @Volatile
    private var systemAudioMuted: Boolean = false

    @Volatile
    private var micAudioMuted: Boolean = false

    @Volatile
    private var stereoAudioEnabled: Boolean = true

    private val sysCaptureActive = AtomicBoolean(false)

    // Reusable I420 conversion scratch array (only reallocated when capture size changes)
    private val argbLock = Any()
    private var argbScratch: IntArray = IntArray(0)

    private class PeerEntry(
        val clientId: String,
        val pc: PeerConnection,
        val isCloud: Boolean = false,
        val deviceId: String? = null,
        var videoSender: RtpSender? = null,
        var audioSender: RtpSender? = null,
        var remoteVideoTrack: VideoTrack? = null,
        @Volatile var connected: Boolean = false,
        @Volatile var remoteDescSet: Boolean = false,
        @Volatile var routeLabel: String = "Connecting",
        val closed: AtomicBoolean = AtomicBoolean(false),
        val disposed: AtomicBoolean = AtomicBoolean(false),
        val pendingIce: MutableList<IceCandidate> = mutableListOf(),
    )

    fun hasConnectedOrPendingPeers(): Boolean = !released.get() && peers.isNotEmpty()

    fun hasCloudPeers(): Boolean = !released.get() && peers.values.any { it.isCloud && !it.closed.get() }

    fun getActivePeerIds(): Set<String> = peers.keys.toSet()

    fun getConnectedCount(): Int = activePeerCount.get()

    fun isAvailable(): Boolean = !released.get() && !initFailed.get()

    fun isSystemAudioCaptureActive(): Boolean = sysCaptureActive.get() && peers.isNotEmpty()

    private fun ensureEglBase(): EglBase? {
        if (released.get()) return null
        eglBase?.let { return it }
        synchronized(initLock) {
            if (released.get()) return null
            eglBase?.let { return it }
            return runCatching {
                EglBase.create().also { eglBase = it }
            }.getOrNull()
        }
    }

    fun getEglContext(): EglBase.Context? = ensureEglBase()?.eglBaseContext

    fun getConnectionRouteLabel(clientId: String): String =
        peers[clientId]?.routeLabel ?: "Waiting"

    fun attachMediaProjection(
        projection: MediaProjection?,
        systemAudio: Boolean,
        micAudio: Boolean,
        stereo: Boolean,
        systemMuted: Boolean = false,
        micMuted: Boolean = false,
    ) {
        activeProjection = projection
        updateAudioOptions(
            systemAudio = systemAudio,
            micAudio = micAudio,
            stereo = stereo,
            systemMuted = systemMuted,
            micMuted = micMuted,
        )
    }

    fun updateAudioOptions(
        systemAudio: Boolean,
        micAudio: Boolean,
        stereo: Boolean,
        systemMuted: Boolean,
        micMuted: Boolean,
    ) {
        systemAudioEnabled = systemAudio
        micAudioEnabled = micAudio
        stereoAudioEnabled = stereo
        systemAudioMuted = systemMuted
        micAudioMuted = micMuted

        if (!initialized.get() || released.get()) return
        val shouldCaptureSystem = systemAudioEnabled && activeProjection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val wantAudioUnmuted = when {
            shouldCaptureSystem -> !systemAudioMuted
            micAudioEnabled -> !micAudioMuted
            else -> false
        }
        try {
            audioTrack?.setEnabled(wantAudioUnmuted)
            audioDeviceModule?.setMicrophoneMute(!wantAudioUnmuted)
        } catch (_: Throwable) {
        }
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun shouldAttachOutgoingAudio(): Boolean {
        if (!hasRecordAudioPermission()) return false
        val canSys = systemAudioEnabled && activeProjection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        return canSys || micAudioEnabled
    }

    private fun runOnPcExecutor(task: () -> Unit) {
        if (released.get() || pcExecutor.isShutdown) return
        try {
            pcExecutor.execute {
                try {
                    task()
                } catch (t: Throwable) {
                    Log.w(tag, "WebRTC lifecycle task notice: ${t.message}")
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun ensureInitialized(): Boolean {
        if (released.get() || initFailed.get()) return false
        if (initialized.get()) return true
        synchronized(initLock) {
            if (released.get() || initFailed.get()) return false
            if (initialized.get()) return true
            return try {
                val initOpts = PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(initOpts)

                val egl = ensureEglBase()
                val adm = buildLowLatencyAudioDeviceModule()
                audioDeviceModule = adm

                val sharedEglContext = egl?.eglBaseContext
                val encFactory = DefaultVideoEncoderFactory(sharedEglContext, true, true)
                val decFactory = DefaultVideoDecoderFactory(sharedEglContext)

                val pcf = PeerConnectionFactory.builder()
                    .setAudioDeviceModule(adm)
                    .setVideoEncoderFactory(encFactory)
                    .setVideoDecoderFactory(decFactory)
                    .setOptions(PeerConnectionFactory.Options().apply {
                        disableEncryption = false
                    })
                    .createPeerConnectionFactory()

                val vSource = pcf.createVideoSource(false)
                val vTrack = pcf.createVideoTrack("profman9cast_video_0", vSource)
                vTrack.setEnabled(true)

                // Disable AEC, AGC, NS, HPF filters so music and game audio stay studio-clean
                val audioConstraints = MediaConstraints().apply {
                    optional.add(MediaConstraints.KeyValuePair("googEchoCancellation", "false"))
                    optional.add(MediaConstraints.KeyValuePair("googAutoGainControl", "false"))
                    optional.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "false"))
                    optional.add(MediaConstraints.KeyValuePair("googHighpassFilter", "false"))
                    optional.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", "false"))
                    optional.add(MediaConstraints.KeyValuePair("googAudioMirroring", "false"))
                }
                val aSource = pcf.createAudioSource(audioConstraints)
                val aTrack = pcf.createAudioTrack("profman9cast_audio_0", aSource)
                aTrack.setEnabled(true)

                factory = pcf
                videoSource = vSource
                videoTrack = vTrack
                audioSource = aSource
                audioTrack = aTrack
                initialized.set(true)
                onLog("OK", "WebRTC engine ready (HW Video + 48kHz Low-Latency Audio)")
                true
            } catch (t: Throwable) {
                initFailed.set(true)
                Log.e(tag, "Failed to initialize WebRTC: ${t.message}", t)
                onLog("WARN", "WebRTC unavailable: ${t.message}. Using fallback.")
                false
            }
        }
    }

    private fun buildLowLatencyAudioDeviceModule(): JavaAudioDeviceModule {
        lateinit var moduleRef: JavaAudioDeviceModule
        val builder = JavaAudioDeviceModule.builder(appContext)
            .setSampleRate(48_000)
            .setInputSampleRate(48_000)
            .setOutputSampleRate(48_000)
            .setUseStereoInput(true)
            .setUseStereoOutput(true)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .setUseLowLatency(true)
            .setAudioSource(MediaRecorder.AudioSource.UNPROCESSED)
            .setAudioFormat(AudioFormat.ENCODING_PCM_16BIT)
            .setAudioRecordStateCallback(object : JavaAudioDeviceModule.AudioRecordStateCallback {
                override fun onWebRtcAudioRecordStart() {
                    val proj = activeProjection
                    val wantSys = systemAudioEnabled && proj != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    if (wantSys && proj != null) {
                        val swapped = swapWebRtcAudioRecordToPlaybackCapture(moduleRef, proj)
                        sysCaptureActive.set(swapped)
                        if (swapped) {
                            onLog("OK", "WebRTC internal system audio capture active (48kHz)")
                        }
                    } else {
                        sysCaptureActive.set(false)
                    }
                    val wantUnmuted = (wantSys && !systemAudioMuted) || (micAudioEnabled && !micAudioMuted)
                    runCatching { moduleRef.setMicrophoneMute(!wantUnmuted) }
                }

                override fun onWebRtcAudioRecordStop() {
                    sysCaptureActive.set(false)
                }
            })
            .setSamplesReadyCallback { samples ->
                val listener = onSystemAudioSamples
                if (sysCaptureActive.get() && listener != null) {
                    val raw = samples.data
                    val sampleCount = raw.size / 2
                    if (sampleCount > 0) {
                        val shorts = ShortArray(sampleCount)
                        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                        listener(shorts, samples.sampleRate, samples.channelCount)
                    }
                }
            }
            .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                    sysCaptureActive.set(false)
                    onLog("WARN", "WebRTC Audio init notice: ${errorMessage ?: "unknown"}")
                }

                override fun onWebRtcAudioRecordStartError(
                    errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                    errorMessage: String?,
                ) {
                    sysCaptureActive.set(false)
                    onLog("WARN", "WebRTC Audio start notice ($errorCode): ${errorMessage ?: "unknown"}")
                }

                override fun onWebRtcAudioRecordError(errorMessage: String?) {
                    onLog("WARN", "WebRTC Audio error: ${errorMessage ?: "unknown"}")
                }
            })

        moduleRef = builder.createAudioDeviceModule()
        return moduleRef
    }

    /**
     * Seamlessly replaces WebRtcAudioRecord's internal AudioRecord with an Android 10+
     * AudioPlaybackCaptureConfiguration AudioRecord inside onWebRtcAudioRecordStart()
     * (right before AudioRecordThread enters its nativeDataIsRecorded read loop).
     */
    @SuppressLint("MissingPermission")
    private fun swapWebRtcAudioRecordToPlaybackCapture(
        adm: JavaAudioDeviceModule,
        projection: MediaProjection,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        if (!hasRecordAudioPermission()) return false
        return try {
            val webRtcAudioRecord = adm.audioInput ?: return false
            val field = webRtcAudioRecord.javaClass.getDeclaredField("audioRecord")
            field.isAccessible = true
            val oldRecord = field.get(webRtcAudioRecord) as? AudioRecord ?: return false

            val rate = oldRecord.sampleRate.takeIf { it > 0 } ?: 48_000
            val channelMask = oldRecord.channelConfiguration.takeIf {
                it == AudioFormat.CHANNEL_IN_STEREO || it == AudioFormat.CHANNEL_IN_MONO
            } ?: if (stereoAudioEnabled) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO

            val minBuf = AudioRecord.getMinBufferSize(rate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return false

            val apc = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate)
                .setChannelMask(channelMask)
                .build()

            val playbackRecord = AudioRecord.Builder()
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(apc)
                .build()

            if (playbackRecord.state != AudioRecord.STATE_INITIALIZED) {
                playbackRecord.release()
                return false
            }

            playbackRecord.startRecording()
            if (playbackRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                playbackRecord.release()
                return false
            }

            field.set(webRtcAudioRecord, playbackRecord)
            runCatching {
                if (oldRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) oldRecord.stop()
                oldRecord.release()
            }
            true
        } catch (t: Throwable) {
            Log.w(tag, "AudioPlaybackCapture swap failed: ${t.message}")
            false
        }
    }

    private fun buildLanIceServers(): List<PeerConnection.IceServer> {
        if (!stunFallbackEnabled) return emptyList()
        return TurnCredentialProvider.fallbackIceServers()
    }

    /**
     * Must only be invoked on [pcExecutor].
     */
    private fun createPeerEntryOnExecutor(
        clientId: String,
        isCloud: Boolean,
        iceServers: List<PeerConnection.IceServer>,
        attachVideo: Boolean,
        attachAudio: Boolean,
        deviceId: String? = null,
    ): PeerEntry? {
        if (released.get() || !ensureInitialized()) return null
        val pcf = factory ?: return null
        val vTrack = videoTrack ?: return null
        val aTrack = audioTrack

        // Tear down any prior peer entry with the same clientId cleanly before creating a replacement
        peers.remove(clientId)?.let { oldEntry ->
            teardownEntryOnExecutor(oldEntry)
        }

        // Remove any closed/stale cloud entries or older entries from the exact same deviceId
        if (isCloud) {
            val staleIds = peers.entries
                .filter { (id, entry) ->
                    entry.isCloud && (
                        entry.closed.get() ||
                            entry.disposed.get() ||
                            (!deviceId.isNullOrBlank() && entry.deviceId == deviceId && id != clientId)
                        )
                }
                .map { it.key }
                .toList()
            staleIds.forEach { staleId ->
                earlyIceCandidates.remove(staleId)
                peers.remove(staleId)?.let { teardownEntryOnExecutor(it) }
            }
        }

        if (peers.size >= maxPeers) {
            onLog("WARN", "WebRTC max peers ($maxPeers) reached; rejecting $clientId")
            return null
        }

        val rtcCfg = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
        }

        val entryRef = AtomicReference<PeerEntry?>(null)
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                val entry = entryRef.get() ?: return
                if (entry.closed.get() || released.get()) return
                val label = state?.name ?: "UNKNOWN"
                val wasConn = entry.connected
                val nowConn = state == PeerConnection.IceConnectionState.CONNECTED ||
                    state == PeerConnection.IceConnectionState.COMPLETED
                entry.connected = nowConn
                if (nowConn && !wasConn) {
                    activePeerCount.incrementAndGet()
                    runOnPcExecutor { detectConnectionRouteOnExecutor(entry) }
                } else if (!nowConn && wasConn) {
                    activePeerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
                }
                if (isCloud) {
                    onCloudPeerState?.invoke(clientId, label, entry.routeLabel)
                } else {
                    onPeerStateChanged(clientId, label)
                }

                if (state == PeerConnection.IceConnectionState.FAILED ||
                    state == PeerConnection.IceConnectionState.CLOSED
                ) {
                    markEntryClosedAndScheduleTeardown(clientId, entry)
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val entry = entryRef.get() ?: return
                if (entry.closed.get() || released.get()) return
                if (isCloud) {
                    onCloudIceCandidateObserved?.invoke("local", candidate.sdp)
                    onCloudIceCandidate?.invoke(
                        clientId,
                        candidate.sdp,
                        candidate.sdpMid ?: "0",
                        candidate.sdpMLineIndex,
                    )
                } else {
                    val obj = JSONObject().apply {
                        put("candidate", candidate.sdp)
                        put("sdpMid", candidate.sdpMid ?: "0")
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                    }
                    onSignalIce(clientId, obj)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                val entry = entryRef.get() ?: return
                if (entry.closed.get() || released.get()) return
                val incomingVideo = stream?.videoTracks?.firstOrNull() ?: return
                entry.remoteVideoTrack = incomingVideo
                if (isCloud) onRemoteVideoTrack?.invoke(clientId, incomingVideo)
            }

            override fun onRemoveStream(stream: MediaStream?) {
                val entry = entryRef.get() ?: return
                if (entry.closed.get() || released.get()) return
                if (isCloud && entry.remoteVideoTrack != null) {
                    entry.remoteVideoTrack = null
                    onRemoteVideoTrack?.invoke(clientId, null)
                }
            }

            override fun onDataChannel(dc: DataChannel?) {}

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val entry = entryRef.get() ?: return
                if (entry.closed.get() || released.get()) return
                val track = receiver?.track()
                if (track is VideoTrack) {
                    entry.remoteVideoTrack = track
                    if (isCloud) onRemoteVideoTrack?.invoke(clientId, track)
                }
            }
        }

        val pc = pcf.createPeerConnection(rtcCfg, observer) ?: return null
        val entry = PeerEntry(clientId = clientId, pc = pc, isCloud = isCloud, deviceId = deviceId)
        entryRef.set(entry)
        liveEntries.add(entry)

        earlyIceCandidates.remove(clientId)?.let { preBuffered ->
            synchronized(entry.pendingIce) {
                for (cand in preBuffered) {
                    if (entry.pendingIce.size < 48) entry.pendingIce.add(cand)
                }
            }
        }

        val streamIds = listOf("profman9cast_stream")
        if (attachVideo) {
            val vSender = pc.addTrack(vTrack, streamIds)
            entry.videoSender = vSender
            applyBitrateCapOnExecutor(entry, vSender)
        }
        if (attachAudio && aTrack != null) {
            val aSender = pc.addTrack(aTrack, streamIds)
            entry.audioSender = aSender
            applyAudioBitrateCapOnExecutor(entry, aSender)
        }

        peers[clientId] = entry
        return entry
    }

    private fun detectConnectionRouteOnExecutor(entry: PeerEntry) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        try {
            entry.pc.getStats { report ->
                if (entry.closed.get() || entry.disposed.get() || released.get()) return@getStats
                var selectedPairId: String? = null
                report.statsMap.values.forEach { st ->
                    if (st.type == "transport") {
                        selectedPairId = st.members["selectedCandidatePairId"] as? String
                    }
                }
                val pair = selectedPairId?.let { report.statsMap[it] } ?: report.statsMap.values.firstOrNull {
                    it.type == "candidate-pair" && it.members["nominated"] == true
                }
                val localId = pair?.members?.get("localCandidateId") as? String
                val remoteId = pair?.members?.get("remoteCandidateId") as? String
                val localType = localId?.let { report.statsMap[it]?.members?.get("candidateType") as? String }
                val remoteType = remoteId?.let { report.statsMap[it]?.members?.get("candidateType") as? String }

                val route = if (localType == "relay" || remoteType == "relay") "Relayed" else "Direct"
                entry.routeLabel = route
                if (entry.isCloud && !entry.closed.get()) {
                    onCloudPeerState?.invoke(entry.clientId, "CONNECTED", route)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun applyBitrateCapOnExecutor(entry: PeerEntry, sender: RtpSender?) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        try {
            val s = sender ?: return
            val params = s.parameters ?: return
            val maxBps = (targetBitrateMbps.coerceIn(0.6f, 12f) * 1_000_000f).toInt()
            val perPeerScale = when {
                peers.size >= 5 -> 0.55f
                peers.size >= 3 -> 0.75f
                else -> 1.0f
            }
            val effectiveBps = (maxBps * perPeerScale).toInt().coerceAtLeast(500_000)
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
            params.encodings.forEach { enc ->
                enc.maxBitrateBps = effectiveBps
                enc.minBitrateBps = 250_000
                enc.maxFramerate = targetFps.coerceIn(15, 60)
            }
            s.parameters = params
        } catch (_: Throwable) {
        }
    }

    private fun applyAudioBitrateCapOnExecutor(entry: PeerEntry, sender: RtpSender?) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        try {
            val s = sender ?: return
            val params = s.parameters ?: return
            params.encodings.forEach { enc ->
                enc.maxBitrateBps = if (stereoAudioEnabled) 128_000 else 64_000
            }
            s.parameters = params
        } catch (_: Throwable) {
        }
    }

    fun updateBitrateCap(mbps: Float) {
        targetBitrateMbps = mbps.coerceIn(0.6f, 12f)
        runOnPcExecutor {
            peers.values.forEach { applyBitrateCapOnExecutor(it, it.videoSender) }
        }
    }

    fun updateFrameRateCap(fps: Int) {
        targetFps = fps.coerceIn(15, 60)
        runOnPcExecutor {
            peers.values.forEach { applyBitrateCapOnExecutor(it, it.videoSender) }
        }
    }

    /**
     * Initiates an outbound PeerJS Cloud media call (Sender Mode) with dynamic Metered TURN ICE
     * and combined Video + Internal System Audio tracks inside one MediaStream.
     */
    fun initiateCloudCall(
        clientId: String,
        onOfferCreated: (sdpOffer: String, hasTurnRelay: Boolean) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        if (released.get() || asyncExecutor.isShutdown) {
            onFailure("WebRTC engine released")
            return
        }
        asyncExecutor.execute {
            try {
                val iceResult = TurnCredentialProvider.fetchIceServersBlocking()
                onCloudRelayStatus?.invoke(iceResult.hasTurnRelay, iceResult.fallbackReason)
                if (!iceResult.hasTurnRelay) {
                    onLog("WARN", "Relay unavailable (${iceResult.fallbackReason ?: "STUN only"}); continuing with STUN")
                } else if (iceResult.fallbackReason != null) {
                    onLog("INFO", "TURN cache reused (${iceResult.fallbackReason})")
                } else {
                    onLog("OK", "Metered TURN/STUN ICE ready (${iceResult.servers.size} servers)")
                }

                runOnPcExecutor {
                    if (released.get()) {
                        onFailure("WebRTC engine released")
                        return@runOnPcExecutor
                    }
                    val attachAudio = shouldAttachOutgoingAudio()
                    val entry = createPeerEntryOnExecutor(
                        clientId = clientId,
                        isCloud = true,
                        iceServers = iceResult.servers,
                        attachVideo = true,
                        attachAudio = attachAudio,
                    )
                    if (entry == null) {
                        onFailure("WebRTC engine failed to initialize")
                        return@runOnPcExecutor
                    }

                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
                    }
                    entry.pc.createOffer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(offerDesc: SessionDescription?) {
                            runOnPcExecutor {
                                if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                                if (offerDesc == null) {
                                    markEntryClosedAndScheduleTeardown(clientId, entry)
                                    onFailure("Empty SDP offer generated")
                                    return@runOnPcExecutor
                                }
                                val tunedSdp = tuneLowLatencySdp(offerDesc.description)
                                val tunedDesc = SessionDescription(SessionDescription.Type.OFFER, tunedSdp)
                                setLocalDescriptionWithFallback(
                                    entry = entry,
                                    primaryDesc = tunedDesc,
                                    fallbackDesc = offerDesc,
                                    onSuccess = { finalSdp ->
                                        onLog("OK", "Cloud WebRTC OFFER ready for $clientId (audio=$attachAudio)")
                                        onOfferCreated(finalSdp, iceResult.hasTurnRelay)
                                    },
                                    onFailure = { error ->
                                        markEntryClosedAndScheduleTeardown(clientId, entry)
                                        onFailure("setLocalDescription failed: $error")
                                    },
                                )
                            }
                        }

                        override fun onCreateFailure(error: String?) {
                            runOnPcExecutor {
                                markEntryClosedAndScheduleTeardown(clientId, entry)
                                onFailure("createOffer failed: ${error ?: "unknown"}")
                            }
                        }
                    }, constraints)
                }
            } catch (t: Throwable) {
                closePeer(clientId)
                onFailure(t.message ?: "Failed to initiate WebRTC call")
            }
        }
    }

    /** Applies a remote PeerJS ANSWER for an outbound initiateCloudCall(). */
    fun handleCloudAnswer(clientId: String, sdpAnswer: String) {
        runOnPcExecutor {
            val entry = peers[clientId] ?: return@runOnPcExecutor
            if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
            val desc = SessionDescription(SessionDescription.Type.ANSWER, sdpAnswer)
            entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    runOnPcExecutor {
                        if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                        entry.remoteDescSet = true
                        flushPendingIceOnExecutor(entry)
                        onLog("OK", "Cloud WebRTC ANSWER applied for $clientId")
                    }
                }

                override fun onSetFailure(error: String?) {
                    runOnPcExecutor {
                        onLog("WARN", "Cloud setRemoteDescription(ANSWER) failed for $clientId: $error")
                        markEntryClosedAndScheduleTeardown(clientId, entry)
                    }
                }
            }, desc)
        }
    }

    /**
     * Handles an incoming PeerJS Cloud OFFER (Two-Way support):
     * - isViewerDialIn = true: browser dialed Android's 6-digit code to watch Android's screen + audio.
     * - isViewerDialIn = false: remote peer is sharing its screen/media TO Android's 6-digit code.
     */
    fun handleCloudOffer(
        clientId: String,
        sdpOffer: String,
        isViewerDialIn: Boolean,
        deviceId: String? = null,
        onAnswerCreated: (sdpAnswer: String, hasTurnRelay: Boolean) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        if (released.get() || asyncExecutor.isShutdown) {
            onFailure("WebRTC engine released")
            return
        }
        asyncExecutor.execute {
            try {
                val iceResult = TurnCredentialProvider.fetchIceServersBlocking()
                onCloudRelayStatus?.invoke(iceResult.hasTurnRelay, iceResult.fallbackReason)
                if (!iceResult.hasTurnRelay) {
                    onLog("WARN", "Relay unavailable (${iceResult.fallbackReason ?: "STUN only"}); continuing with STUN")
                }
                runOnPcExecutor {
                    if (released.get()) {
                        onFailure("WebRTC engine released")
                        return@runOnPcExecutor
                    }
                    val entry = createPeerEntryOnExecutor(
                        clientId = clientId,
                        isCloud = true,
                        iceServers = iceResult.servers,
                        attachVideo = false,
                        attachAudio = false,
                        deviceId = deviceId,
                    )
                    if (entry == null) {
                        onFailure("WebRTC engine failed to initialize")
                        return@runOnPcExecutor
                    }

                    val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpOffer)
                    entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            runOnPcExecutor {
                                if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                                entry.remoteDescSet = true
                                flushPendingIceOnExecutor(entry)

                                if (isViewerDialIn) {
                                    bindLocalTracksToOfferTransceiversOnExecutor(entry)
                                } else {
                                    setTransceiversRecvOnlyOnExecutor(entry)
                                }

                                val constraints = MediaConstraints().apply {
                                    mandatory.add(
                                        MediaConstraints.KeyValuePair(
                                            "OfferToReceiveVideo",
                                            if (isViewerDialIn) "false" else "true",
                                        ),
                                    )
                                    mandatory.add(
                                        MediaConstraints.KeyValuePair(
                                            "OfferToReceiveAudio",
                                            if (isViewerDialIn) "false" else "true",
                                        ),
                                    )
                                }
                                entry.pc.createAnswer(object : SimpleSdpObserver() {
                                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                                        runOnPcExecutor {
                                            if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                                            if (answerDesc == null) {
                                                markEntryClosedAndScheduleTeardown(clientId, entry)
                                                onFailure("Empty SDP answer generated")
                                                return@runOnPcExecutor
                                            }
                                            val tunedSdp = tuneLowLatencySdp(answerDesc.description)
                                            val tunedDesc = SessionDescription(SessionDescription.Type.ANSWER, tunedSdp)
                                            setLocalDescriptionWithFallback(
                                                entry = entry,
                                                primaryDesc = tunedDesc,
                                                fallbackDesc = answerDesc,
                                                onSuccess = { finalSdp ->
                                                    onLog("OK", "Cloud WebRTC ANSWER ready for $clientId (viewerDialIn=$isViewerDialIn)")
                                                    onAnswerCreated(finalSdp, iceResult.hasTurnRelay)
                                                },
                                                onFailure = { error ->
                                                    markEntryClosedAndScheduleTeardown(clientId, entry)
                                                    onFailure("setLocalDescription(ANSWER) failed: $error")
                                                },
                                            )
                                        }
                                    }

                                    override fun onCreateFailure(error: String?) {
                                        runOnPcExecutor {
                                            markEntryClosedAndScheduleTeardown(clientId, entry)
                                            onFailure("createAnswer failed: ${error ?: "unknown"}")
                                        }
                                    }
                                }, constraints)
                            }
                        }

                        override fun onSetFailure(error: String?) {
                            runOnPcExecutor {
                                markEntryClosedAndScheduleTeardown(clientId, entry)
                                onFailure("setRemoteDescription(OFFER) failed: ${error ?: "unknown"}")
                            }
                        }
                    }, remoteDesc)
                }
            } catch (t: Throwable) {
                closePeer(clientId)
                onFailure(t.message ?: "Failed to answer incoming WebRTC offer")
            }
        }
    }

    private fun setLocalDescriptionWithFallback(
        entry: PeerEntry,
        primaryDesc: SessionDescription,
        fallbackDesc: SessionDescription,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit,
    ) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        entry.pc.setLocalDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                runOnPcExecutor {
                    if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                    onSuccess(primaryDesc.description)
                }
            }

            override fun onSetFailure(error: String?) {
                runOnPcExecutor {
                    if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                    if (primaryDesc.description != fallbackDesc.description) {
                        Log.w(tag, "Tuned SDP rejected ($error); retrying untuned SDP for ${entry.clientId}")
                        entry.pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                runOnPcExecutor {
                                    if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                                    onSuccess(fallbackDesc.description)
                                }
                            }

                            override fun onSetFailure(fallbackError: String?) {
                                runOnPcExecutor {
                                    onFailure(fallbackError ?: error ?: "unknown")
                                }
                            }
                        }, fallbackDesc)
                    } else {
                        onFailure(error ?: "unknown")
                    }
                }
            }
        }, primaryDesc)
    }

    private fun bindLocalTracksToOfferTransceiversOnExecutor(entry: PeerEntry) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        val vTrack = videoTrack
        val aTrack = audioTrack
        val sendAudio = shouldAttachOutgoingAudio()
        try {
            for (transceiver in entry.pc.transceivers) {
                if (transceiver.isStopped) continue
                when (transceiver.mediaType) {
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO -> {
                        if (vTrack != null && entry.videoSender == null && transceiver.sender.setTrack(vTrack, false)) {
                            transceiver.sender.setStreams(listOf("profman9cast_stream"))
                            transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_ONLY
                            entry.videoSender = transceiver.sender
                            applyBitrateCapOnExecutor(entry, transceiver.sender)
                        } else {
                            transceiver.direction = RtpTransceiver.RtpTransceiverDirection.INACTIVE
                        }
                    }
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO -> {
                        if (sendAudio && aTrack != null && entry.audioSender == null && transceiver.sender.setTrack(aTrack, false)) {
                            transceiver.sender.setStreams(listOf("profman9cast_stream"))
                            transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_ONLY
                            entry.audioSender = transceiver.sender
                            applyAudioBitrateCapOnExecutor(entry, transceiver.sender)
                        } else {
                            transceiver.direction = RtpTransceiver.RtpTransceiverDirection.INACTIVE
                        }
                    }
                    else -> Unit
                }
            }
        } catch (t: Throwable) {
            Log.w(tag, "Transceiver track binding notice: ${t.message}")
        }
    }

    private fun setTransceiversRecvOnlyOnExecutor(entry: PeerEntry) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        try {
            for (transceiver in entry.pc.transceivers) {
                if (!transceiver.isStopped) {
                    transceiver.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
                }
            }
        } catch (_: Throwable) {
        }
    }

    /** Handles a local LAN browser-generated SDP offer and replies with an SDP answer. */
    fun handleBrowserOffer(clientId: String, sdpOffer: String) {
        runOnPcExecutor {
            if (released.get()) return@runOnPcExecutor
            val iceServers = buildLanIceServers()
            val entry = createPeerEntryOnExecutor(
                clientId = clientId,
                isCloud = false,
                iceServers = iceServers,
                attachVideo = false,
                attachAudio = false,
            ) ?: return@runOnPcExecutor
            val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpOffer)
            entry.pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    runOnPcExecutor {
                        if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                        entry.remoteDescSet = true
                        flushPendingIceOnExecutor(entry)
                        bindLocalTracksToOfferTransceiversOnExecutor(entry)
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
                        }
                        entry.pc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(answerDesc: SessionDescription?) {
                                runOnPcExecutor {
                                    if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
                                    if (answerDesc == null) return@runOnPcExecutor
                                    val tunedSdp = tuneLowLatencySdp(answerDesc.description)
                                    val tunedDesc = SessionDescription(SessionDescription.Type.ANSWER, tunedSdp)
                                    setLocalDescriptionWithFallback(
                                        entry = entry,
                                        primaryDesc = tunedDesc,
                                        fallbackDesc = answerDesc,
                                        onSuccess = { finalSdp ->
                                            onSignalAnswer(clientId, finalSdp)
                                            onLog("OK", "WebRTC answer sent to $clientId")
                                        },
                                        onFailure = { error ->
                                            onLog("WARN", "WebRTC setLocalDesc failed for $clientId: $error")
                                            markEntryClosedAndScheduleTeardown(clientId, entry)
                                        },
                                    )
                                }
                            }

                            override fun onCreateFailure(error: String?) {
                                runOnPcExecutor {
                                    onLog("WARN", "WebRTC createAnswer failed for $clientId: $error")
                                    markEntryClosedAndScheduleTeardown(clientId, entry)
                                }
                            }
                        }, constraints)
                    }
                }

                override fun onSetFailure(error: String?) {
                    runOnPcExecutor {
                        onLog("WARN", "WebRTC setRemoteOffer failed for $clientId: $error")
                        markEntryClosedAndScheduleTeardown(clientId, entry)
                    }
                }
            }, remoteDesc)
        }
    }

    fun handleRemoteIce(clientId: String, candidateStr: String, sdpMid: String, sdpMLineIndex: Int) {
        if (clientId.startsWith("cloud_")) {
            onCloudIceCandidateObserved?.invoke("remote", candidateStr)
        }
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        runOnPcExecutor {
            val entry = peers[clientId]
            if (entry == null) {
                val list = earlyIceCandidates.computeIfAbsent(clientId) { mutableListOf() }
                if (list.size < 48) list.add(candidate)
                return@runOnPcExecutor
            }
            if (entry.closed.get() || entry.disposed.get() || released.get()) return@runOnPcExecutor
            synchronized(entry.pendingIce) {
                if (!entry.remoteDescSet) {
                    if (entry.pendingIce.size < 48) entry.pendingIce.add(candidate)
                    return@runOnPcExecutor
                }
            }
            try {
                entry.pc.addIceCandidate(candidate)
            } catch (_: Throwable) {
            }
        }
    }

    private fun flushPendingIceOnExecutor(entry: PeerEntry) {
        if (entry.closed.get() || entry.disposed.get() || released.get()) return
        val list = synchronized(entry.pendingIce) {
            val copy = entry.pendingIce.toList()
            entry.pendingIce.clear()
            copy
        }
        list.forEach {
            if (entry.closed.get() || entry.disposed.get() || released.get()) return
            try {
                entry.pc.addIceCandidate(it)
            } catch (_: Throwable) {
            }
        }
    }

    internal fun tuneLowLatencySdp(rawSdp: String): String {
        val maxKbps = (targetBitrateMbps.coerceIn(0.6f, 12f) * 1000).toInt()
        val startKbps = (maxKbps * 0.65f).toInt().coerceIn(450, 4000)
        val opusFmt = if (stereoAudioEnabled) {
            "minptime=10;useinbandfec=1;stereo=1;sprop-stereo=1;maxaveragebitrate=128000"
        } else {
            "minptime=10;useinbandfec=1;maxaveragebitrate=64000"
        }

        val lines = rawSdp.replace("\r\n", "\n")
            .trimEnd('\r', '\n')
            .split("\n")
            .toMutableList()
        if (lines.isEmpty()) return rawSdp

        var opusPt: String? = null
        val videoPts = mutableSetOf<String>()
        for (line in lines) {
            if (line.startsWith("a=rtpmap:")) {
                val pt = line.removePrefix("a=rtpmap:").substringBefore(" ").trim()
                if (opusPt == null && line.contains("opus/48000", ignoreCase = true)) {
                    opusPt = pt
                } else if (line.contains("H264/", true) || line.contains("VP8/", true) || line.contains("VP9/", true)) {
                    if (pt.isNotEmpty()) videoPts.add(pt)
                }
            }
        }

        if (opusPt != null) {
            for (i in lines.indices) {
                if (lines[i].startsWith("a=fmtp:$opusPt ")) {
                    lines[i] = "a=fmtp:$opusPt $opusFmt"
                }
            }
        }

        // Update existing a=fmtp:<pt> lines in place for video codecs so we never emit duplicate a=fmtp lines
        val handledVideoPts = mutableSetOf<String>()
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("a=fmtp:")) continue
            val rest = line.removePrefix("a=fmtp:")
            val pt = rest.substringBefore(" ").trim()
            if (pt in videoPts) {
                handledVideoPts.add(pt)
                if (!line.contains("x-google-max-bitrate")) {
                    val trimmed = line.trimEnd()
                    val sep = if (trimmed.endsWith(";")) "" else ";"
                    lines[i] = "$trimmed${sep}x-google-start-bitrate=$startKbps;x-google-max-bitrate=$maxKbps"
                }
            }
        }

        // Only insert a fresh a=fmtp line if that video PT had no a=fmtp line at all
        val out = StringBuilder(rawSdp.length + 128)
        for (line in lines) {
            out.append(line).append("\r\n")
            if (line.startsWith("a=rtpmap:")) {
                val pt = line.removePrefix("a=rtpmap:").substringBefore(" ").trim()
                if (pt in videoPts && handledVideoPts.add(pt)) {
                    out.append("a=fmtp:$pt x-google-start-bitrate=$startKbps;x-google-max-bitrate=$maxKbps\r\n")
                }
            }
        }
        return out.toString()
    }

    /**
     * Pushes a single Bitmap frame to ALL connected WebRTC peers using one shared I420 conversion.
     * Returns early with near-zero cost when no WebRTC peers are attached.
     */
    fun pushBitmapFrame(bitmap: Bitmap, timestampNs: Long) {
        if (released.get() || !initialized.get() || peers.isEmpty()) return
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
            try {
                synchronized(videoSourceLock) {
                    val source = if (released.get() || !initialized.get()) null else videoSource
                    source?.capturerObserver?.onFrameCaptured(frame)
                }
            } finally {
                frame.release()
            }
        } catch (_: Throwable) {
            runCatching { i420.release() }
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

    private fun markEntryClosedAndScheduleTeardown(clientId: String, expectedEntry: PeerEntry) {
        peers.remove(clientId, expectedEntry)
        markClosedAndNotify(expectedEntry)
        if (!pcExecutor.isShutdown) {
            runOnPcExecutor { teardownEntryOnExecutor(expectedEntry) }
        }
    }

    private fun markClosedAndNotify(entry: PeerEntry) {
        if (!entry.closed.compareAndSet(false, true)) return
        if (entry.connected) {
            entry.connected = false
            activePeerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
        }
        if (entry.isCloud && entry.remoteVideoTrack != null) {
            entry.remoteVideoTrack = null
            onRemoteVideoTrack?.invoke(entry.clientId, null)
        }
        if (peers.isEmpty()) sysCaptureActive.set(false)
    }

    /**
     * Closes the PeerConnection on [pcExecutor] and schedules native dispose() slightly afterward
     * so any queued signaling_thread JNI callbacks unwind safely before native memory is freed.
     */
    private fun teardownEntryOnExecutor(entry: PeerEntry) {
        markClosedAndNotify(entry)
        if (entry.disposed.get()) return
        runCatching { entry.pc.close() }
        if (!released.get() && !pcExecutor.isShutdown) {
            try {
                pcExecutor.schedule({
                    disposeEntryImmediatelyOnExecutor(entry)
                }, 200L, TimeUnit.MILLISECONDS)
                return
            } catch (_: Throwable) {
            }
        }
        disposeEntryImmediatelyOnExecutor(entry)
    }

    private fun disposeEntryImmediatelyOnExecutor(entry: PeerEntry) {
        if (!entry.disposed.compareAndSet(false, true)) return
        liveEntries.remove(entry)
        runCatching { entry.pc.close() }
        runCatching { entry.pc.dispose() }
    }

    fun closePeer(clientId: String) {
        earlyIceCandidates.remove(clientId)
        val removed = peers.remove(clientId) ?: return
        markClosedAndNotify(removed)
        runOnPcExecutor { teardownEntryOnExecutor(removed) }
    }

    fun closeAllPeers(cloudOnly: Boolean = false) {
        val ids = peers.entries
            .filter { !cloudOnly || it.value.isCloud }
            .map { it.key }
            .toList()
        ids.forEach { closePeer(it) }
        if (!cloudOnly) {
            earlyIceCandidates.clear()
            activePeerCount.set(0)
            sysCaptureActive.set(false)
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        initialized.set(false)
        activeProjection = null
        earlyIceCandidates.clear()
        val snapshot = peers.values.toList()
        peers.clear()
        snapshot.forEach { markClosedAndNotify(it) }
        activePeerCount.set(0)
        sysCaptureActive.set(false)

        // Drain all remaining PeerConnections synchronously on pcExecutor before disposing factory/tracks
        if (!pcExecutor.isShutdown) {
            val latch = CountDownLatch(1)
            try {
                pcExecutor.execute {
                    try {
                        val allEntries = liveEntries.toList()
                        allEntries.forEach { disposeEntryImmediatelyOnExecutor(it) }
                        liveEntries.clear()
                    } finally {
                        latch.countDown()
                    }
                }
                latch.await(1500L, TimeUnit.MILLISECONDS)
            } catch (_: Throwable) {
            }
        }

        synchronized(initLock) {
            synchronized(videoSourceLock) {
                runCatching { videoTrack?.dispose() }
                videoTrack = null
                runCatching { videoSource?.dispose() }
                videoSource = null
            }
            runCatching { audioTrack?.dispose() }
            audioTrack = null
            runCatching { audioSource?.dispose() }
            audioSource = null
            runCatching { audioDeviceModule?.release() }
            audioDeviceModule = null
            runCatching { factory?.dispose() }
            factory = null
            runCatching { eglBase?.release() }
            eglBase = null
        }
        runCatching { asyncExecutor.shutdownNow() }
        runCatching { pcExecutor.shutdownNow() }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
