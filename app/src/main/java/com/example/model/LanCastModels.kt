package com.example.model

enum class AppMode(val label: String) {
    CAST("Cast"),
    MIRROR("Mirror"),
    BOARD("Board"),
    SETTINGS("Settings"),
}

enum class MirrorQualityPreset(
    val label: String,
    val subtitle: String,
    val resolution: ResolutionPreset,
    val frameRate: FrameRatePreset,
    val bitrateMbps: Float,
) {
    SMOOTH("Smooth", "480p · 15 fps · Low Wi-Fi", ResolutionPreset.SD_480, FrameRatePreset.FPS_15, 2.0f),
    BALANCED("Balanced", "720p · 30 fps · Best mix", ResolutionPreset.HD_720, FrameRatePreset.FPS_30, 4.0f),
    SHARP("Sharp", "1080p · 60 fps · Crisp HD", ResolutionPreset.FHD_1080, FrameRatePreset.FPS_60, 8.0f),
    ;

    companion object {
        fun fromConfig(config: MirrorConfig): MirrorQualityPreset? = entries.firstOrNull {
            it.resolution == config.resolution && it.frameRate == config.frameRate
        }
    }
}

enum class StreamStatus(val label: String) {
    IDLE("IDLE"),
    READY("READY"),
    LIVE("LIVE"),
    EXTRACTING("EXTRACTING"),
    CASTING("CASTING"),
    RECONNECTING("RECONNECTING"),
}

enum class ResolutionPreset(
    val label: String,
    val width: Int,
    val height: Int,
) {
    SD_480("480p", 854, 480),
    HD_720("720p", 1280, 720),
    FHD_1080("1080p", 1920, 1080),
    NATIVE("Native", 0, 0),
}

enum class FrameRatePreset(val label: String, val fps: Int) {
    FPS_15("15 fps", 15),
    FPS_30("30 fps", 30),
    FPS_60("60 fps", 60),
}

enum class AudioQualityPreset(
    val label: String,
    val detail: String,
    val sampleRate: Int,
    val channels: Int,
    val rateCode: Byte,
) {
    HIFI_48K_STEREO("48k Stereo", "48 kHz · 2 ch · Studio clarity", 48000, 2, 0),
    BALANCED_44K_STEREO("44.1k Stereo", "44.1 kHz · 2 ch · Balanced Wi-Fi", 44100, 2, 1),
    VOICE_24K_MONO("24k Mono", "24 kHz · 1 ch · Low bandwidth", 24000, 1, 2),
    ;

    companion object {
        fun fromRateCode(code: Byte): AudioQualityPreset =
            entries.firstOrNull { it.rateCode == code } ?: HIFI_48K_STEREO
    }
}

enum class GraceWindowPreset(val label: String, val seconds: Int) {
    SHORT_15("15s", 15),
    MEDIUM_30("30s", 30),
    LONG_60("60s", 60),
}

/**
 * Video transport strategy. Raw WebSocket JPEG video has been removed due to TCP head-of-line lag.
 * WebSockets are now reserved exclusively for low-latency signaling, control, and reliable audio sync.
 */
enum class TransportMode(val label: String) {
    MJPEG_LEGACY("MJPEG (Default)"),
    WEBRTC_AUTO("WebRTC + Fallback"),
    WEBRTC_ONLY("WebRTC Only"),
}

enum class CastStreamMode(val label: String) {
    PHONE_AND_CAST("Phone + Cast"),
    REMOTE_ONLY("Link + Remote"),
}

enum class CastMediaKind(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    IMAGE("Photo"),
    PDF("File"),
    TEXT("Board"),
    YOUTUBE("YouTube"),
    WEBPAGE("Web Page"),
}

enum class CastSourceTab(val label: String) {
    URL("Web URL"),
    FILES("Files"),
    TEXT_BOARD("Board"),
}

enum class SlideshowIntervalPreset(val label: String, val seconds: Int) {
    SEC_3("3s", 3),
    SEC_5("5s", 5),
    SEC_8("8s", 8),
    SEC_12("12s", 12),
    MANUAL("Manual", 0),
}

enum class SleepTimerPreset(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MIN_15("15m", 15),
    MIN_30("30m", 30),
    MIN_60("60m", 60),
    MIN_90("90m", 90),
}

data class CastQueueItem(
    val id: String,
    val title: String,
    val kind: CastMediaKind,
    val streamUrl: String,
    val localPlayerUrl: String = "",
    val directStreamUrl: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = -1L,
    val boardBody: String = "",
    val boardConfigJson: String = "",
    val localMediaId: String? = null,
    val isHls: Boolean = false,
    val audioUrl: String? = null,
    val directAudioUrl: String? = null,
)

enum class LogSource(val label: String) {
    APP("APP"),
    RECEIVER("RX"),
}

data class DiagnosticLogEntry(
    val id: Long,
    val timestampMs: Long,
    val source: LogSource,
    val level: String,
    val category: String,
    val clientId: String = "",
    val message: String,
)

enum class DeviceClass(val label: String) {
    PC("PC"),
    TV("TV"),
    MOBILE("Mobile"),
    UNKNOWN("Device"),
    ;

    companion object {
        fun fromWire(raw: String?): DeviceClass = when (raw?.uppercase()) {
            "PC", "DESKTOP" -> PC
            "TV", "SMARTTV" -> TV
            "MOBILE", "PHONE", "TABLET" -> MOBILE
            else -> UNKNOWN
        }
    }
}

data class ConnectedClientInfo(
    val id: String,
    val name: String,
    val ip: String,
    val deviceClass: DeviceClass,
    val transport: String,
    val rttMs: Int? = null,
    val offloadActive: Boolean = false,
    val connectedAtMs: Long = System.currentTimeMillis(),
)

data class ServerEvent(
    val id: Long,
    val timestampMs: Long,
    val level: String,
    val category: String,
    val message: String,
)

data class BitrateSample(
    val timestampMs: Long,
    val fps: Int,
    val mbps: Float,
)

enum class ServerHealthState(val label: String) {
    HEALTHY("Healthy"),
    RECOVERING("Recovering"),
    OFFLINE("Offline"),
    NO_WIFI("No Wi-Fi"),
}

data class SecurityConfig(
    val pinEnabled: Boolean = false,
    val accessPin: String = "",
) {
    val isPinValid: Boolean
        get() = accessPin.length in 4..6 && accessPin.all { it.isDigit() }

    val isLockActive: Boolean
        get() = pinEnabled && isPinValid

    companion object {
        private val pinRandom = java.security.SecureRandom()

        fun generateRandomSixDigitPin(random: java.security.SecureRandom = pinRandom): String {
            return String.format(java.util.Locale.US, "%06d", random.nextInt(1_000_000))
        }
    }
}

data class ResilienceConfig(
    val redundantStreamingEnabled: Boolean = true,
    val transportMode: TransportMode = TransportMode.MJPEG_LEGACY,
    val autoReconnectEnabled: Boolean = true,
    val graceWindow: GraceWindowPreset = GraceWindowPreset.MEDIUM_30,
    val keepWifiAwake: Boolean = true,
    val autoFailoverCast: Boolean = true,
    val stunFallbackEnabled: Boolean = false,
    val multiDeviceOptimizerEnabled: Boolean = true,
    val maxConcurrentClients: Int = 8,
    val heartbeatIntervalSec: Int = 5,
    val ringBufferSize: Int = 6,
)

data class ResilienceTelemetry(
    val healthState: ServerHealthState = ServerHealthState.HEALTHY,
    val webRtcViewers: Int = 0,
    val mjpegViewers: Int = 0,
    val wsControlClients: Int = 0,
    val audioStreamClients: Int = 0,
    val pcViewers: Int = 0,
    val tvViewers: Int = 0,
    val mobileViewers: Int = 0,
    val bufferedFrames: Int = 0,
    val lastFrameSeq: Long = 0L,
    val staleEvictions: Int = 0,
    val serverRestarts: Int = 0,
    val reconnectEvents: Int = 0,
    val failoversTriggered: Int = 0,
    val droppedFrames: Long = 0L,
    val audioPacketsSent: Long = 0L,
    val audioHealthState: String = "Standby",
    val heapUsedMb: Int = 0,
    val heapMaxMb: Int = 0,
    val lastHeartbeatMs: Long = 0L,
)

data class MirrorConfig(
    val resolution: ResolutionPreset = ResolutionPreset.HD_720,
    val frameRate: FrameRatePreset = FrameRatePreset.FPS_30,
    val bitrateMbps: Float = 4.0f,
    val systemAudioEnabled: Boolean = true,
    val micEnabled: Boolean = false,
    val systemGain: Float = 0.85f,
    val micGain: Float = 0.75f,
    val systemMuted: Boolean = false,
    val micMuted: Boolean = false,
    val audioQuality: AudioQualityPreset = AudioQualityPreset.HIFI_48K_STEREO,
    val softLimiterEnabled: Boolean = true,
    /** PC-only graphics offload: OFF by default so receivers use smooth native playback. */
    val receiverOffloadEnabled: Boolean = false,
) {
    /**
     * Effective capture resolution. Only drops to 480p when PC-Only Offload is explicitly ON
     * AND we aren't actively serving a low-powered TV that needs clean pre-scaled frames.
     */
    fun effectiveCaptureResolution(hasTvViewer: Boolean = false): ResolutionPreset =
        if (receiverOffloadEnabled && !hasTvViewer) ResolutionPreset.SD_480 else resolution

    val effectiveCaptureResolution: ResolutionPreset
        get() = effectiveCaptureResolution(hasTvViewer = false)

    fun adaptiveJpegQuality(viewerCount: Int, multiDeviceOptimizer: Boolean): Int {
        val base = ((bitrateMbps / 12f).coerceIn(0f, 1f) * 45f + 42f).toInt().coerceIn(42, 88)
        val offloadAdj = if (receiverOffloadEnabled) -4 else 0
        val multiAdj = if (!multiDeviceOptimizer) 0 else when {
            viewerCount >= 5 -> -12
            viewerCount >= 3 -> -6
            else -> 0
        }
        return (base + offloadAdj + multiAdj).coerceIn(36, 86)
    }

    val jpegQuality: Int
        get() = adaptiveJpegQuality(viewerCount = 1, multiDeviceOptimizer = false)
}

data class StreamCandidate(
    val url: String,
    val label: String,
    val format: String,
    val isHls: Boolean,
    val failed: Boolean = false,
    val refererUrl: String? = null,
    val userAgent: String? = null,
    val httpHeaders: Map<String, String> = emptyMap(),
    val audioUrl: String? = null,
    val audioHeaders: Map<String, String> = emptyMap(),
    val height: Int = 0,
    val hasAudio: Boolean = true,
)

data class ExtractedMedia(
    val sourceUrl: String,
    val streamUrl: String,
    val proxyUrl: String,
    val title: String,
    val format: String,
    val contentType: String,
    val isHls: Boolean,
    val useProxy: Boolean = true,
    val refererUrl: String? = null,
    val userAgent: String? = null,
    val httpHeaders: Map<String, String> = emptyMap(),
    val audioUrl: String? = null,
    val audioProxyUrl: String? = null,
    val audioHeaders: Map<String, String> = emptyMap(),
    val sizeBytes: Long? = null,
    val thumbnailUrl: String? = null,
    val candidates: List<StreamCandidate> = emptyList(),
    val extractionSource: String = "",
    val subtitles: List<SubtitleTrack> = emptyList(),
) {
    val effectiveUrl: String
        get() = if (useProxy) proxyUrl else streamUrl

    val effectiveAudioUrl: String?
        get() = if (useProxy) (audioProxyUrl ?: audioUrl) else audioUrl

    val backupCount: Int
        get() = candidates.count { it.url != streamUrl && !it.failed }
}

enum class ReceiverType(val label: String) {
    BROWSER_WATCH("Browser /watch"),
    DLNA_UPNP("DLNA / UPnP"),
    MANUAL_IP("Manual TV"),
}

data class ReceiverDevice(
    val id: String,
    val name: String,
    val ip: String,
    val port: Int,
    val type: ReceiverType,
    val manufacturer: String = "",
    val model: String = "",
    val avTransportUrl: String? = null,
    val renderingControlUrl: String? = null,
    val isOnline: Boolean = true,
    val isSelected: Boolean = false,
) {
    val displayAddress: String
        get() = if (type == ReceiverType.BROWSER_WATCH) "http://$ip:$port/watch" else "$ip:$port"
}

data class CastPlaybackState(
    val targetDeviceId: String? = null,
    val targetDeviceName: String = "",
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isMuted: Boolean = false,
    val volume: Float = 0.8f,
    val positionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val activeTitle: String = "",
    val activeStreamUrl: String = "",
    val localPlayerUrl: String = "",
    val directStreamUrl: String = "",
    val activeAudioUrl: String = "",
    val localAudioUrl: String = "",
    val directAudioUrl: String = "",
    val activeMediaKind: CastMediaKind = CastMediaKind.VIDEO,
    val boardTitle: String = "",
    val boardBody: String = "",
    val boardConfigJson: String = "",
    val playbackSpeed: Float = 1.0f,
    val loopEnabled: Boolean = false,
    val activeFailoverIndex: Int = 0,
    val youtubeVideoId: String = "",
    val youtubePlaylistId: String = "",
    val youtubeStartSeconds: Long = 0L,
    val subtitleUrl: String = "",
    val subtitleLabel: String = "",
    val subtitleEnabled: Boolean = false,
    val subtitleScale: Float = 1.0f,
    val availableSubtitles: List<SubtitleTrack> = emptyList(),
)

data class LiveTelemetry(
    val serverRunning: Boolean = false,
    val localIp: String = "0.0.0.0",
    val serverPort: Int = 8080,
    val syncCode: String = "",
    val pinRequired: Boolean = false,
    val viewerCount: Int = 0,
    val webRtcViewers: Int = 0,
    val actualFps: Int = 0,
    val bitrateMbps: Float = 0f,
    val uptimeSeconds: Long = 0L,
    val framesSent: Long = 0L,
    val audioPeakSystem: Float = 0f,
    val audioPeakMic: Float = 0f,
    val audioSourceLabel: String = "Standby",
    val audioPacketsSent: Long = 0L,
) {
    val baseUrl: String
        get() = "http://$localIp:$serverPort"
    val watchUrl: String
        get() = "http://$localIp:$serverPort/watch"
    val mjpegUrl: String
        get() = "http://$localIp:$serverPort/stream.mjpg"
    val audioUrl: String
        get() = "http://$localIp:$serverPort/audio.pcm"
    val snapshotUrl: String
        get() = "http://$localIp:$serverPort/api/frame.jpg"
}

enum class CloudCastPhase(val label: String) {
    DISCONNECTED("Offline"),
    REGISTERING("Registering"),
    WAITING("Waiting"),
    AWAITING_APPROVAL("Approval"),
    FETCHING_TURN("Fetching ICE"),
    CONNECTING("Connecting"),
    WAITING_VIDEO("Connected"),
    LIVE("Live"),
    ERROR("Error"),
}

data class CloudCastUiState(
    val pairingCode: String = "",
    val hostPeerId: String = "",
    val targetCodeInput: String = "",
    val phase: CloudCastPhase = CloudCastPhase.DISCONNECTED,
    val step: com.example.webrtc.CloudConnectionStep = com.example.webrtc.CloudConnectionStep.SIGNALING_SERVER,
    val statusText: String = "Reaching the signaling server...",
    val stepFailureMessage: String? = null,
    val relayWarning: String? = null,
    val routeLabel: String = "Standby",
    val activeRemotePeerId: String? = null,
    val turnReady: Boolean = false,
    val incomingStreamActive: Boolean = false,
    val errorMessage: String? = null,
    val errorCode: String? = null,
    val pendingApproval: com.example.webrtc.PendingDeviceApprovalUi? = null,
    val allowedDeviceCount: Int = 0,
    val codeRotatedNotice: String? = null,
    val idTakenNotice: String? = null,
)

data class BroadcastUiState(
    val activeMode: AppMode = AppMode.CAST,
    val status: StreamStatus = StreamStatus.IDLE,
    val isMirroring: Boolean = false,
    val isScanningDevices: Boolean = false,
    val isExtracting: Boolean = false,
    val mirrorConfig: MirrorConfig = MirrorConfig(),
    val securityConfig: SecurityConfig = SecurityConfig(),
    val resilienceConfig: ResilienceConfig = ResilienceConfig(),
    val resilienceTelemetry: ResilienceTelemetry = ResilienceTelemetry(),
    val telemetry: LiveTelemetry = LiveTelemetry(),
    val connectedClients: List<ConnectedClientInfo> = emptyList(),
    val serverEvents: List<ServerEvent> = emptyList(),
    val bitrateHistory: List<BitrateSample> = emptyList(),
    val urlInput: String = "",
    val extractedMedia: ExtractedMedia? = null,
    val extractionError: String? = null,
    val recentUrls: List<String> = emptyList(),
    val devices: List<ReceiverDevice> = emptyList(),
    val selectedDeviceId: String = "browser_watch",
    val castPlayback: CastPlaybackState = CastPlaybackState(),
    val showQrModal: Boolean = false,
    val showManualTvDialog: Boolean = false,
    val statusMessage: String? = null,
    val hasMicPermission: Boolean = false,
    val serverError: String? = null,
    val diagnosticsEnabled: Boolean = false,
    val diagnosticLogs: List<DiagnosticLogEntry> = emptyList(),
    val castStreamMode: CastStreamMode = CastStreamMode.PHONE_AND_CAST,
    val castSourceTab: CastSourceTab = CastSourceTab.URL,
    val castQueue: List<CastQueueItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val addPickedToQueue: Boolean = false,
    val slideshowInterval: SlideshowIntervalPreset = SlideshowIntervalPreset.SEC_5,
    val sleepTimer: SleepTimerPreset = SleepTimerPreset.OFF,
    val sleepRemainingSeconds: Long = 0L,
    val keepScreenAwake: Boolean = true,
    val defaultLoopEnabled: Boolean = false,
    val defaultPlaybackSpeed: Float = 1.0f,
    val appVersionName: String = "",
    val appVersionCode: Long = 0L,
    val boardDraft: BoardConfig = BoardPreset.forSituation(BoardSituation.WELCOME),
    val customBoardPresets: List<BoardPreset> = emptyList(),
    val boardInstantSync: Boolean = false,
    val boardSlideQueue: List<BoardPreset> = emptyList(),
    val activeBoardSlideIndex: Int = -1,
    val ytDlpAutoUpdate: Boolean = true,
    val ytDlpVersion: String = "",
    val ytDlpLastUpdateMs: Long = 0L,
    val ytDlpUpdating: Boolean = false,
    val extractionOverlayVisible: Boolean = false,
    val extractionNonce: Long = 0L,
    val extractionTargetUrl: String = "",
    val extractionStageText: String = "",
    val extractionIsDirectUrl: Boolean = false,
    val extractionCompleted: Boolean = false,
    val extractionCookieCount: Int = 0,
    val extractionHitsCount: Int = 0,
    val cloudCast: CloudCastUiState = CloudCastUiState(),
    val linkCast: LinkCastUiState = LinkCastUiState(),
    val playbackHistory: List<HistoryItem> = emptyList(),
    val subtitlePrefs: SubtitlePreferences = SubtitlePreferences(),
    val pendingResumePrompt: HistoryItem? = null,
    val privacyPaused: Boolean = false,
    val savedScreens: List<SavedScreen> = emptyList(),
    val hasCompletedOnboarding: Boolean = true,
    val runOfShow: List<ShowItem> = emptyList(),
    val activeShowIndex: Int = -1,
    val scheduledBoards: List<ScheduledBoardEntry> = emptyList(),
    val qaGuestToken: String = "",
    val qaSubmissionsOpen: Boolean = true,
    val qaQuestions: List<AudienceQuestion> = emptyList(),
    val activeQaQuestion: AudienceQuestion? = null,
)

enum class LinkCastPhase {
    IDLE,
    CHECKING,
    FRAMING_BLOCKED,
    CHECK_FAILED,
    DLNA_UNSUPPORTED,
}

data class LinkCastUiState(
    val phase: LinkCastPhase = LinkCastPhase.IDLE,
    val targetUrl: String = "",
    val message: String? = null,
    val isHttpTarget: Boolean = false,
    val youtubeErrorMessage: String? = null,
)
