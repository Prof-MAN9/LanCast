package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.util.Base64
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.castor.BrowserExtractionContext
import com.example.castor.DlnaDiscoveryManager
import com.example.castor.VideoExtractor
import com.example.castor.WebViewCookieHarvester
import com.example.castor.YouTubeClientHeaders
import com.example.data.LanCastPreferences
import com.example.model.AppMode
import com.example.model.AudioQualityPreset
import com.example.model.BoardAddonKind
import com.example.model.BoardBackgroundConfig
import com.example.model.BoardBackgroundType
import com.example.model.BoardConfig
import com.example.model.BoardEmbedHelper
import com.example.model.BoardLayout
import com.example.model.BoardPreset
import com.example.model.BoardSituation
import com.example.model.BoardTheme
import com.example.model.BoardTimerMode
import com.example.model.BroadcastUiState
import com.example.model.CastMediaKind
import com.example.model.CastPlaybackState
import com.example.model.CastQueueItem
import com.example.model.CastSourceTab
import com.example.model.CastStreamMode
import com.example.model.CloudCastPhase
import com.example.model.CloudCastUiState
import com.example.model.ExtractedMedia
import com.example.model.FrameRatePreset
import com.example.model.GraceWindowPreset
import com.example.model.MirrorConfig
import com.example.model.ReceiverDevice
import com.example.model.ReceiverType
import com.example.model.ResilienceConfig
import com.example.model.ResolutionPreset
import com.example.model.SecurityConfig
import com.example.model.ServerHealthState
import com.example.model.SleepTimerPreset
import com.example.model.SlideshowIntervalPreset
import com.example.model.StreamCandidate
import com.example.model.StreamStatus
import com.example.model.TransportMode
import com.example.server.LanStreamServer
import com.example.service.ScreenCaptureService
import com.example.ui.components.WebViewHarvestPayload
import com.example.util.DiagnosticLogger
import com.example.util.FrameCheckHelper
import com.example.util.FramingVerdict
import com.example.util.LinkCastHelper
import com.example.util.LinkRouteKind
import com.example.util.NetworkUtils
import com.example.util.YouTubeLinkInfo
import com.example.model.LinkCastPhase
import com.example.model.LinkCastUiState
import com.example.webrtc.CloudApprovalNotifications
import com.example.webrtc.CloudConnectionStep
import com.example.webrtc.CloudDiagnosticsLog
import com.example.webrtc.CloudReconnectPolicy
import com.example.webrtc.DeviceApprovalManager
import com.example.webrtc.PeerJsSignalingClient
import com.example.webrtc.PendingDeviceApprovalUi
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.webrtc.VideoTrack

class LanCastViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val prefs = LanCastPreferences(appContext)
    val server = LanStreamServer(appContext, defaultPort = 8080)
    private val extractor = VideoExtractor(appContext)
    private val dlna = DlnaDiscoveryManager(appContext)

    private val _uiState = MutableStateFlow(BroadcastUiState())
    val uiState: StateFlow<BroadcastUiState> = _uiState.asStateFlow()

    private var discoveredDlnaDevices: List<ReceiverDevice> = emptyList()
    private var savedManualDevices: List<ReceiverDevice> = emptyList()
    private var dlnaPollJob: Job? = null
    private var dlnaCastJob: Job? = null
    private var extractJob: Job? = null
    private var extractRequestSeq: Long = 0L
    private var activeHarvestDeferred: CompletableDeferred<WebViewHarvestPayload?>? = null
    private var activeHarvestNonce: Long = 0L
    private var watchdogJob: Job? = null
    private var slideshowJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var boardSyncJob: Job? = null
    private var linkCastJob: Job? = null
    private var failoversCount = 0
    private var lastHandledCastErrorTs = 0L
    private var lastHandledCastEndedTs = 0L
    private var lastHandledYoutubeErrorTs = 0L

    private data class CloudPeerSession(
        val clientId: String,
        val remotePeerId: String,
        val connectionId: String,
        val viaCaller: Boolean,
        val deviceId: String? = null,
    )

    private var cloudHostClient: PeerJsSignalingClient? = null
    private var cloudCallerClient: PeerJsSignalingClient? = null
    private var cloudHostReconnectJob: Job? = null
    private var cloudApprovalExpiryJob: Job? = null
    private var cloudHostRetryAttempt: Int = 0
    private val cloudSessions = ConcurrentHashMap<String, CloudPeerSession>()
    private val cloudApprovalManager = DeviceApprovalManager()
    private val cloudDiagnostics = CloudDiagnosticsLog()

    @Volatile
    private var persistedCloudCode: String = ""

    @Volatile
    private var persistedCloudToken: String = ""

    @Volatile
    private var idTakenFirstSeenMs: Long = 0L

    @Volatile
    private var idTakenAttempt: Int = 0

    @Volatile
    private var lastActiveNetworkHandle: Long = -1L

    @Volatile
    private var unifiedFallbackDigits: String? = null

    @Volatile
    private var peerIdTakenCode: String? = null

    @Volatile
    private var pendingCloudTargetPeerId: String? = null

    @Volatile
    private var pendingMirrorLaunchUrl: String? = null

    private val _openExternalUrlEvents = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val openExternalUrlEvents: SharedFlow<String> = _openExternalUrlEvents.asSharedFlow()

    private val _incomingRemoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val incomingRemoteVideoTrack: StateFlow<VideoTrack?> = _incomingRemoteVideoTrack.asStateFlow()

    private val connectivityManager =
        appContext.getSystemService(ConnectivityManager::class.java)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handleNetworkChanged(isAvailable = true, networkHandle = network.networkHandle)
        }

        override fun onLost(network: Network) {
            handleNetworkChanged(isAvailable = false, networkHandle = network.networkHandle)
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) {
            handleNetworkChanged(isAvailable = true, networkHandle = network.networkHandle)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (hasInternet) {
                handleNetworkChanged(isAvailable = true, networkHandle = network.networkHandle)
            }
        }
    }

    init {
        ScreenCaptureService.sharedServer = server
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
        }.getOrNull()
        val versionName = pkgInfo?.versionName.orEmpty().ifBlank { "1.0" }
        val versionCode = if (pkgInfo != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
            else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
        } else 1L
        val is24h = DateFormat.is24HourFormat(appContext)
        _uiState.update {
            it.copy(
                hasMicPermission = hasMic,
                appVersionName = versionName,
                appVersionCode = versionCode,
                boardDraft = BoardPreset.forSituation(BoardSituation.WELCOME, use24Hour = is24h),
            )
        }

        startLocalServer()
        initCloudPeerJs()
        observePreferences()
        observeServerAndCapture()
        registerNetworkWatchdog()
        startSelfHealingWatchdog()
        refreshDevicesList()
        viewModelScope.launch {
            WebViewCookieHarvester.cleanupStaleCookieFiles(appContext.cacheDir)
            extractor.warmUpYtDlp()
        }
    }

    fun updateThemePalette(palette: com.example.ui.theme.LanCastThemePalette) {
        server.updateThemePalette(palette)
    }

    private fun startLocalServer(isRestart: Boolean = false) {
        val ip = NetworkUtils.getLocalIpv4Address(appContext)
        val res = if (isRestart) server.restart(ip) else server.start(ip)
        val port = res.getOrDefault(8080)
        _uiState.update { state ->
            state.copy(
                telemetry = state.telemetry.copy(
                    serverRunning = res.isSuccess,
                    localIp = ip,
                    serverPort = port,
                    syncCode = server.getCurrentSyncCode(),
                ),
                serverError = res.exceptionOrNull()?.message,
            )
        }
        rebuildProxyUrlIfNeeded()
        refreshDevicesList()
    }

    private fun registerNetworkWatchdog() {
        try {
            // Default network callback tracks the active connection across Wi-Fi, Ethernet, AND mobile data.
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
    }

    private fun handleNetworkChanged(isAvailable: Boolean, networkHandle: Long = -1L) {
        viewModelScope.launch {
            val activeNetworkChanged = networkHandle != -1L &&
                lastActiveNetworkHandle != -1L &&
                networkHandle != lastActiveNetworkHandle
            if (!isAvailable) {
                cloudDiagnostics.record(
                    step = CloudConnectionStep.SIGNALING_SERVER,
                    category = "NET",
                    detail = "Active network lost",
                )
                if (networkHandle != -1L && networkHandle == lastActiveNetworkHandle) {
                    lastActiveNetworkHandle = -1L
                }
                val hasWifi = NetworkUtils.isWifiConnected(appContext)
                if (!hasWifi) {
                    server.setHealthState(ServerHealthState.NO_WIFI)
                }
                _uiState.update { s ->
                    s.copy(
                        resilienceTelemetry = s.resilienceTelemetry.copy(
                            healthState = if (!hasWifi) ServerHealthState.NO_WIFI else s.resilienceTelemetry.healthState,
                        ),
                        status = if (s.isMirroring || s.castPlayback.isActive) StreamStatus.RECONNECTING else s.status,
                    )
                }
                return@launch
            }

            if (networkHandle != -1L) {
                lastActiveNetworkHandle = networkHandle
            }
            delay(800L)
            val newIp = NetworkUtils.getLocalIpv4Address(appContext)
            val oldIp = _uiState.value.telemetry.localIp
            val autoReconnect = _uiState.value.resilienceConfig.autoReconnectEnabled

            // Only restart the local HTTP server when its IP actually changed (or stopped running).
            if (newIp != oldIp || !server.isRunning.value) {
                if (autoReconnect) {
                    val res = server.restart(newIp)
                    server.incrementReconnectEvent()
                    val port = res.getOrDefault(_uiState.value.telemetry.serverPort)
                    _uiState.update { s ->
                        s.copy(
                            telemetry = s.telemetry.copy(
                                localIp = newIp,
                                serverPort = port,
                                serverRunning = res.isSuccess,
                            ),
                            statusMessage = if (newIp != oldIp) "Network changed ($newIp) — local server updated." else "Server recovered on $newIp.",
                        )
                    }
                    rebuildProxyUrlIfNeeded()
                    refreshDevicesList()
                }
            } else {
                server.setHealthState(ServerHealthState.HEALTHY)
            }

            // Reconnect cloud signaling on active network switch (e.g. Wi-Fi <-> mobile data) using the SAME code + token.
            val hostOffline = cloudHostClient?.isOpen != true &&
                _uiState.value.cloudCast.phase != CloudCastPhase.REGISTERING &&
                cloudHostReconnectJob?.isActive != true
            if (activeNetworkChanged || hostOffline) {
                cloudDiagnostics.record(
                    step = CloudConnectionStep.SIGNALING_SERVER,
                    category = "NET",
                    detail = if (activeNetworkChanged) "Active network switched; reconnecting signaling" else "Network available; reconnecting signaling",
                )
                val stableDigits = resolveStableCloudDigits()
                if (stableDigits.length == 6) {
                    cloudHostRetryAttempt = 0
                    connectCloudHost(stableDigits)
                }
            }
        }
    }

    private fun startSelfHealingWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            while (isActive) {
                delay(6_000L)
                val cfg = _uiState.value.resilienceConfig
                val wifiUp = NetworkUtils.isWifiConnected(appContext)
                if (!wifiUp && !server.isRunning.value) {
                    server.setHealthState(ServerHealthState.NO_WIFI)
                } else if (cfg.autoReconnectEnabled && !server.isRunning.value) {
                    startLocalServer(isRestart = true)
                    server.incrementReconnectEvent()
                }
                if (cloudHostClient?.isOpen != true &&
                    _uiState.value.cloudCast.phase != CloudCastPhase.REGISTERING &&
                    cloudHostReconnectJob?.isActive != true
                ) {
                    scheduleCloudHostReconnect(resolveStableCloudDigits())
                }
            }
        }
    }

    private fun buildLocalLoopbackUrl(media: ExtractedMedia): String {
        if (!media.useProxy) return media.streamUrl
        val port = _uiState.value.telemetry.serverPort
        val base = extractor.buildProxyUrl(
            localBaseUrl = "http://127.0.0.1:$port",
            targetUrl = media.streamUrl,
            refererUrl = media.refererUrl,
            userAgent = media.userAgent,
            httpHeaders = media.httpHeaders,
        )
        return if (_uiState.value.securityConfig.isLockActive) {
            val tok = java.net.URLEncoder.encode(server.getOrCreateInternalToken(), "UTF-8")
            "$base&token=$tok"
        } else {
            base
        }
    }

    private fun buildLocalLoopbackAudioUrl(media: ExtractedMedia): String {
        val rawAudio = media.audioUrl ?: return ""
        if (!media.useProxy) return rawAudio
        val port = _uiState.value.telemetry.serverPort
        val headers = media.audioHeaders.ifEmpty { media.httpHeaders }
        val base = extractor.buildProxyUrl(
            localBaseUrl = "http://127.0.0.1:$port",
            targetUrl = rawAudio,
            refererUrl = media.refererUrl,
            userAgent = media.userAgent,
            httpHeaders = headers,
        )
        return if (_uiState.value.securityConfig.isLockActive) {
            val tok = java.net.URLEncoder.encode(server.getOrCreateInternalToken(), "UTF-8")
            "$base&token=$tok"
        } else {
            base
        }
    }

    private fun toLocalLoopbackAudioUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        val idx = rawUrl.indexOf("/api/proxy?")
        if (idx < 0) return rawUrl
        val port = _uiState.value.telemetry.serverPort
        val base = "http://127.0.0.1:$port" + rawUrl.substring(idx)
        return if (_uiState.value.securityConfig.isLockActive && !base.contains("token=")) {
            val tok = java.net.URLEncoder.encode(server.getOrCreateInternalToken(), "UTF-8")
            "$base&token=$tok"
        } else {
            base
        }
    }

    private fun buildAudioProxyUrl(baseUrl: String, media: ExtractedMedia): String? {
        val rawAudio = media.audioUrl ?: return null
        val headers = media.audioHeaders.ifEmpty { media.httpHeaders }
        return extractor.buildProxyUrl(
            localBaseUrl = baseUrl,
            targetUrl = rawAudio,
            refererUrl = media.refererUrl,
            userAgent = media.userAgent,
            httpHeaders = headers,
        )
    }

    private fun rebuildProxyUrlIfNeeded() {
        val media = _uiState.value.extractedMedia ?: return
        val baseUrl = _uiState.value.telemetry.baseUrl
        val freshProxy = extractor.buildProxyUrl(
            localBaseUrl = baseUrl,
            targetUrl = media.streamUrl,
            refererUrl = media.refererUrl,
            userAgent = media.userAgent,
            httpHeaders = media.httpHeaders,
        )
        val freshAudioProxy = buildAudioProxyUrl(baseUrl, media)
        if (freshProxy != media.proxyUrl || freshAudioProxy != media.audioProxyUrl) {
            val updated = media.copy(proxyUrl = freshProxy, audioProxyUrl = freshAudioProxy)
            val loopbackUrl = buildLocalLoopbackUrl(updated)
            val loopbackAudioUrl = buildLocalLoopbackAudioUrl(updated)
            _uiState.update { s ->
                val pb = if (s.castPlayback.isActive && s.castPlayback.targetDeviceId == "browser_watch" && media.useProxy) {
                    s.castPlayback.copy(
                        activeStreamUrl = freshProxy,
                        localPlayerUrl = loopbackUrl,
                        directStreamUrl = updated.streamUrl,
                        activeAudioUrl = updated.effectiveAudioUrl.orEmpty(),
                        localAudioUrl = loopbackAudioUrl,
                        directAudioUrl = updated.audioUrl.orEmpty(),
                    )
                } else s.castPlayback
                s.copy(extractedMedia = updated, castPlayback = pb)
            }
            if (_uiState.value.castPlayback.isActive && _uiState.value.castPlayback.targetDeviceId == "browser_watch") {
                server.updateCastState(
                    active = true,
                    title = updated.title,
                    streamUrl = updated.effectiveUrl,
                    status = StreamStatus.CASTING,
                    directUrl = updated.streamUrl,
                    isHls = updated.isHls,
                    audioUrl = updated.effectiveAudioUrl.orEmpty(),
                    directAudioUrl = updated.audioUrl.orEmpty(),
                )
            }
        }
    }

    fun forceRestartServer() {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Restarting local server…") }
            startLocalServer(isRestart = true)
            server.incrementReconnectEvent()
            _uiState.update {
                it.copy(
                    statusMessage = "Server restarted on ${it.telemetry.watchUrl}",
                )
            }
        }
    }

    fun refreshNetworkIp() {
        val ip = NetworkUtils.getLocalIpv4Address(appContext)
        server.updateNetworkInfo(ip)
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    localIp = ip,
                ),
            )
        }
        val stableDigits = resolveStableCloudDigits()
        val hostOffline = cloudHostClient?.isOpen != true &&
            _uiState.value.cloudCast.phase != CloudCastPhase.REGISTERING &&
            cloudHostReconnectJob?.isActive != true
        if (stableDigits.length == 6 && hostOffline) {
            connectCloudHost(stableDigits)
        }
        rebuildProxyUrlIfNeeded()
        refreshDevicesList()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            // One-time v7 migration switches legacy installs to MJPEG default & PC-only offload OFF
            prefs.runV7DefaultsMigrationIfNeeded()

            val res = prefs.savedResolution.first()
            val fps = prefs.savedFrameRate.first()
            val bitrate = prefs.savedBitrate.first()
            val audioQ = prefs.savedAudioQuality.first()
            val limiter = prefs.savedSoftLimiter.first()
            val offload = prefs.savedReceiverOffload.first()
            val initialCfg = _uiState.value.mirrorConfig.copy(
                resolution = res,
                frameRate = fps,
                bitrateMbps = bitrate,
                audioQuality = audioQ,
                softLimiterEnabled = limiter,
                receiverOffloadEnabled = offload,
            )
            ScreenCaptureService.updateConfig(initialCfg)
            server.updateStreamOptions(audioQ, offload)

            val security = prefs.ensureDefaultPinIfUnset()
            server.updateSecurityConfig(security)

            val resilience = prefs.savedResilienceConfig.first()
            server.updateResilienceConfig(resilience)
            ScreenCaptureService.keepWifiAwake = resilience.keepWifiAwake
            ScreenCaptureService.multiDeviceOptimizerEnabled = resilience.multiDeviceOptimizerEnabled

            val diagEnabled = prefs.savedDiagnosticsEnabled.first()
            server.setDiagnosticsEnabled(diagEnabled)

            val streamMode = prefs.savedCastStreamMode.first()
            val slideshow = prefs.savedSlideshowInterval.first()
            val keepAwake = prefs.savedKeepScreenAwake.first()
            val defaultLoop = prefs.savedDefaultLoop.first()
            val defaultSpeed = prefs.savedDefaultSpeed.first()
            val ytAutoUpdate = prefs.savedYtDlpAutoUpdate.first()
            val ytLastUpdateMs = prefs.savedYtDlpLastUpdateMs.first()
            val ytVersion = prefs.savedYtDlpVersion.first()

            _uiState.update { s ->
                s.copy(
                    mirrorConfig = initialCfg,
                    securityConfig = security,
                    resilienceConfig = resilience,
                    diagnosticsEnabled = diagEnabled,
                    castStreamMode = streamMode,
                    slideshowInterval = slideshow,
                    keepScreenAwake = keepAwake,
                    defaultLoopEnabled = defaultLoop,
                    defaultPlaybackSpeed = defaultSpeed,
                    ytDlpAutoUpdate = ytAutoUpdate,
                    ytDlpLastUpdateMs = ytLastUpdateMs,
                    ytDlpVersion = ytVersion,
                    telemetry = s.telemetry.copy(pinRequired = security.isLockActive),
                )
            }
            if (ytAutoUpdate) {
                val weekMs = 7L * 24 * 60 * 60 * 1000L
                val elapsed = System.currentTimeMillis() - ytLastUpdateMs
                if (ytLastUpdateMs == 0L || elapsed >= weekMs) {
                    launch {
                        delay(10_000L)
                        runYtDlpUpdate(manual = false)
                    }
                }
            }
        }
        viewModelScope.launch {
            prefs.savedManualDevices.collect { manual ->
                savedManualDevices = manual
                refreshDevicesList()
            }
        }
        viewModelScope.launch {
            prefs.recentUrls.collect { recent ->
                _uiState.update { it.copy(recentUrls = recent) }
            }
        }
        viewModelScope.launch {
            prefs.savedBoardPresets.collect { presets ->
                _uiState.update { it.copy(customBoardPresets = presets) }
            }
        }
        viewModelScope.launch {
            prefs.savedPlaybackHistory.collect { history ->
                _uiState.update { it.copy(playbackHistory = history) }
            }
        }
        viewModelScope.launch {
            prefs.savedSubtitlePreferences.collect { subPrefs ->
                _uiState.update { s ->
                    s.copy(
                        subtitlePrefs = subPrefs,
                        castPlayback = s.castPlayback.copy(
                            subtitleEnabled = subPrefs.enabled,
                            subtitleScale = subPrefs.size.scale,
                        ),
                    )
                }
                val pb = _uiState.value.castPlayback
                if (pb.isActive) {
                    server.updateCastSubtitle(pb.subtitleUrl, pb.subtitleLabel, subPrefs.enabled, subPrefs.size.scale)
                }
            }
        }
        viewModelScope.launch {
            ScreenCaptureService.privacyPausedFlow.collect { paused ->
                _uiState.update { it.copy(privacyPaused = paused) }
            }
        }
        viewModelScope.launch {
            prefs.savedScreens.collect { screens ->
                _uiState.update { it.copy(savedScreens = screens) }
            }
        }
        viewModelScope.launch {
            prefs.hasCompletedOnboarding.collect { done ->
                _uiState.update { it.copy(hasCompletedOnboarding = done) }
            }
        }
        viewModelScope.launch {
            prefs.savedRunOfShow.collect { items ->
                _uiState.update { it.copy(runOfShow = items) }
            }
        }
        viewModelScope.launch {
            prefs.savedScheduledBoards.collect { schedules ->
                _uiState.update { it.copy(scheduledBoards = schedules) }
            }
        }
        _uiState.update {
            it.copy(
                qaGuestToken = server.audienceQa.getCurrentGuestToken(),
                qaSubmissionsOpen = server.audienceQa.submissionsOpen,
            )
        }
        viewModelScope.launch {
            server.audienceQa.questions.collect { list ->
                _uiState.update { it.copy(qaQuestions = list) }
            }
        }
        viewModelScope.launch {
            server.audienceQa.activeQuestion.collect { active ->
                _uiState.update { it.copy(activeQaQuestion = active) }
            }
        }
        viewModelScope.launch {
            server.audienceQa.openState.collect { open ->
                _uiState.update { it.copy(qaSubmissionsOpen = open) }
            }
        }
        // Scheduled Board ticker: checks every 15s while a live cast/mirror session is active.
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                checkAndTriggerScheduledBoards(System.currentTimeMillis())
            }
        }
    }

    private fun observeServerAndCapture() {
        viewModelScope.launch {
            combine(
                ScreenCaptureService.captureTelemetry,
                server.viewerCount,
                server.isRunning,
                server.serverPort,
                server.resilienceTelemetry,
            ) { cap, viewers, running, port, resTel ->
                Quintuple(cap, viewers, running, port, resTel)
            }.collect { (cap, viewers, running, port, resTel) ->
                val state = _uiState.value
                val newStatus = when {
                    cap.isCapturing && !running -> StreamStatus.RECONNECTING
                    cap.isCapturing -> StreamStatus.LIVE
                    state.isExtracting -> StreamStatus.EXTRACTING
                    state.castPlayback.isActive && !running -> StreamStatus.RECONNECTING
                    state.castPlayback.isActive -> StreamStatus.CASTING
                    state.extractedMedia != null -> StreamStatus.READY
                    else -> StreamStatus.IDLE
                }
                server.updateAudioHealth(cap.audioSourceLabel)
                server.updateMirrorState(
                    mirroring = cap.isCapturing,
                    fps = cap.fps,
                    bitrate = cap.bitrateMbps,
                    status = newStatus,
                )
                _uiState.update { s ->
                    s.copy(
                        isMirroring = cap.isCapturing,
                        status = newStatus,
                        resilienceTelemetry = resTel.copy(failoversTriggered = failoversCount),
                        telemetry = s.telemetry.copy(
                            serverRunning = running,
                            serverPort = port,
                            syncCode = computeUnifiedPairingCode(),
                            viewerCount = viewers,
                            webRtcViewers = resTel.webRtcViewers,
                            actualFps = cap.fps,
                            bitrateMbps = cap.bitrateMbps,
                            uptimeSeconds = cap.uptimeSeconds,
                            framesSent = cap.framesSent,
                            audioPeakSystem = cap.audioPeakSystem,
                            audioPeakMic = cap.audioPeakMic,
                            audioSourceLabel = cap.audioSourceLabel,
                            audioPacketsSent = cap.audioPacketsSent,
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            server.connectedClients.collect { clients ->
                _uiState.update { it.copy(connectedClients = clients) }
            }
        }
        viewModelScope.launch {
            server.serverEvents.collect { events ->
                _uiState.update { it.copy(serverEvents = events) }
            }
        }
        viewModelScope.launch {
            server.bitrateHistory.collect { history ->
                _uiState.update { it.copy(bitrateHistory = history) }
            }
        }
        viewModelScope.launch {
            ScreenCaptureService.serviceError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _uiState.update { it.copy(statusMessage = err) }
                    ScreenCaptureService.clearError()
                }
            }
        }
        viewModelScope.launch {
            ScreenCaptureService.projectionInterrupted.collect { interrupted ->
                if (interrupted) {
                    ScreenCaptureService.clearInterruptedFlag()
                    _uiState.update {
                        it.copy(
                            statusMessage = "Screen projection stopped by system. Tap Start Mirroring to resume.",
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            server.receiverProgress.collect { prog ->
                if (_uiState.value.castPlayback.isActive && _uiState.value.castPlayback.targetDeviceId == "browser_watch") {
                    _uiState.update { s ->
                        s.copy(
                            castPlayback = s.castPlayback.copy(
                                positionSeconds = prog.positionSeconds,
                                durationSeconds = prog.durationSeconds,
                                isPlaying = !prog.isPaused,
                            ),
                        )
                    }
                    maybePersistVideoProgress(prog.positionSeconds, prog.durationSeconds)
                }
            }
        }
        viewModelScope.launch {
            server.castEndedSignal.collect { ts ->
                if (ts > lastHandledCastEndedTs) {
                    lastHandledCastEndedTs = ts
                    handleTrackEndedAutoAdvance()
                }
            }
        }
        viewModelScope.launch {
            server.castErrorSignal.collect { ts ->
                if (ts > lastHandledCastErrorTs) {
                    lastHandledCastErrorTs = ts
                    DiagnosticLogger.logApp("WARN", "FAILOVER", "Receiver signaled cast playback error (ts=$ts)")
                    attemptBackupStreamFailover(reason = "No playable frames on receiver")
                }
            }
        }
        viewModelScope.launch {
            server.youtubeErrorSignal.collect { (ts, msg) ->
                if (ts > lastHandledYoutubeErrorTs && msg.isNotBlank()) {
                    lastHandledYoutubeErrorTs = ts
                    _uiState.update { s ->
                        s.copy(
                            linkCast = s.linkCast.copy(youtubeErrorMessage = msg),
                            statusMessage = msg,
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            DiagnosticLogger.entries.collect { logs ->
                _uiState.update { it.copy(diagnosticLogs = logs) }
            }
        }
    }

    private fun attemptBackupStreamFailover(reason: String) {
        val state = _uiState.value
        if (!state.resilienceConfig.autoFailoverCast) return
        if (!state.castPlayback.isActive) return
        val media = state.extractedMedia ?: return
        val updatedCandidates = media.candidates.map {
            if (it.url == media.streamUrl) it.copy(failed = true) else it
        }
        val nextHealthy = updatedCandidates.firstOrNull { !it.failed && it.url != media.streamUrl }
        if (nextHealthy == null) {
            DiagnosticLogger.logApp("ERROR", "FAILOVER", "No healthy backup streams remaining (reason=$reason)")
            _uiState.update {
                it.copy(
                    extractedMedia = media.copy(candidates = updatedCandidates),
                    statusMessage = "Playback failed: no compatible backup stream remaining. Try a direct .mp4 URL.",
                )
            }
            return
        }
        DiagnosticLogger.logApp("INFO", "FAILOVER", "Switching stream -> ${nextHealthy.label} (reason=$reason)")

        failoversCount += 1
        val baseUrl = state.telemetry.baseUrl
        val nextRef = nextHealthy.refererUrl
        val nextUa = nextHealthy.userAgent
        val nextHeaders = nextHealthy.httpHeaders
        val nextAudioUrl = nextHealthy.audioUrl
        val nextAudioHeaders = nextHealthy.audioHeaders.ifEmpty { nextHeaders }
        val nextProxy = extractor.buildProxyUrl(baseUrl, nextHealthy.url, nextRef, nextUa, nextHeaders)
        val nextAudioProxy = if (!nextAudioUrl.isNullOrBlank()) {
            extractor.buildProxyUrl(baseUrl, nextAudioUrl, nextRef, nextUa, nextAudioHeaders)
        } else null
        val switchedMedia = media.copy(
            streamUrl = nextHealthy.url,
            proxyUrl = nextProxy,
            format = nextHealthy.format,
            isHls = nextHealthy.isHls,
            refererUrl = nextRef,
            userAgent = nextUa,
            httpHeaders = nextHeaders,
            audioUrl = nextAudioUrl,
            audioProxyUrl = nextAudioProxy,
            audioHeaders = nextAudioHeaders,
            contentType = YouTubeClientHeaders.mimeTypeForFormat(nextHealthy.format, nextHealthy.isHls),
            candidates = updatedCandidates,
        )
        val loopbackUrl = buildLocalLoopbackUrl(switchedMedia)
        val loopbackAudioUrl = buildLocalLoopbackAudioUrl(switchedMedia)
        _uiState.update { s ->
            s.copy(
                extractedMedia = switchedMedia,
                resilienceTelemetry = s.resilienceTelemetry.copy(failoversTriggered = failoversCount),
                castPlayback = s.castPlayback.copy(
                    activeStreamUrl = switchedMedia.effectiveUrl,
                    localPlayerUrl = loopbackUrl,
                    directStreamUrl = switchedMedia.streamUrl,
                    activeAudioUrl = switchedMedia.effectiveAudioUrl.orEmpty(),
                    localAudioUrl = loopbackAudioUrl,
                    directAudioUrl = switchedMedia.audioUrl.orEmpty(),
                    activeFailoverIndex = s.castPlayback.activeFailoverIndex + 1,
                ),
                statusMessage = "Switched to backup ${nextHealthy.label}",
            )
        }
        if (state.castPlayback.targetDeviceId == "browser_watch") {
            server.sendFailoverNotification(
                reason = reason,
                newStreamUrl = switchedMedia.effectiveUrl,
                directUrl = switchedMedia.streamUrl,
                isHls = switchedMedia.isHls,
                audioUrl = switchedMedia.effectiveAudioUrl.orEmpty(),
                directAudioUrl = switchedMedia.audioUrl.orEmpty(),
            )
            server.updateCastState(
                active = true,
                title = switchedMedia.title,
                streamUrl = switchedMedia.effectiveUrl,
                status = StreamStatus.CASTING,
                directUrl = switchedMedia.streamUrl,
                isHls = switchedMedia.isHls,
                audioUrl = switchedMedia.effectiveAudioUrl.orEmpty(),
                directAudioUrl = switchedMedia.audioUrl.orEmpty(),
            )
        } else {
            castMediaToSelected(switchedMedia, forceWatch = false)
        }
    }

    fun setMode(mode: AppMode) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun setShowQrModal(show: Boolean) {
        if (show) refreshNetworkIp()
        _uiState.update { it.copy(showQrModal = show) }
    }

    fun setShowManualTvDialog(show: Boolean) {
        _uiState.update { it.copy(showManualTvDialog = show) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun setMicPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
        if (granted) {
            updateMirrorConfig { copy(micEnabled = true) }
        }
    }

    // --- Opt-in Diagnostic Logging & Cast Stream Mode ---

    fun toggleDiagnostics() {
        val next = !_uiState.value.diagnosticsEnabled
        server.setDiagnosticsEnabled(next)
        _uiState.update {
            it.copy(
                diagnosticsEnabled = next,
                statusMessage = if (next) "Diagnostic logging enabled (app + receiver)." else "Diagnostic logging disabled.",
            )
        }
        viewModelScope.launch { prefs.saveDiagnosticsEnabled(next) }
    }

    fun clearDiagnosticLogs() {
        DiagnosticLogger.clear()
        _uiState.update { it.copy(statusMessage = "Diagnostic logs cleared.") }
    }

    fun onLocalPlayerLog(level: String, message: String) {
        DiagnosticLogger.logApp(level, "PLAYER", message)
    }

    fun setCastStreamMode(mode: CastStreamMode) {
        _uiState.update { it.copy(castStreamMode = mode) }
        DiagnosticLogger.logApp("INFO", "CAST", "Stream mode switched to ${mode.label}")
        viewModelScope.launch { prefs.saveCastStreamMode(mode) }
    }

    fun resetToRecommendedDefaults() {
        val defaultCfg = MirrorConfig(
            resolution = ResolutionPreset.HD_720,
            frameRate = FrameRatePreset.FPS_30,
            bitrateMbps = 4.0f,
            audioQuality = AudioQualityPreset.HIFI_48K_STEREO,
            softLimiterEnabled = true,
            receiverOffloadEnabled = false,
            systemAudioEnabled = _uiState.value.mirrorConfig.systemAudioEnabled,
            micEnabled = _uiState.value.mirrorConfig.micEnabled,
            systemGain = _uiState.value.mirrorConfig.systemGain,
            micGain = _uiState.value.mirrorConfig.micGain,
            systemMuted = _uiState.value.mirrorConfig.systemMuted,
            micMuted = _uiState.value.mirrorConfig.micMuted,
        )
        ScreenCaptureService.updateConfig(defaultCfg)
        server.updateStreamOptions(defaultCfg.audioQuality, false)
        val defaultResilience = _uiState.value.resilienceConfig.copy(
            transportMode = TransportMode.MJPEG_LEGACY,
            redundantStreamingEnabled = true,
            autoReconnectEnabled = true,
            multiDeviceOptimizerEnabled = true,
        )
        server.updateResilienceConfig(defaultResilience)
        _uiState.update {
            it.copy(
                mirrorConfig = defaultCfg,
                resilienceConfig = defaultResilience,
                statusMessage = "Restored recommended defaults (MJPEG · 720p · 30fps · Offload OFF).",
            )
        }
        DiagnosticLogger.logApp("INFO", "CONFIG", "Reset to recommended defaults")
        viewModelScope.launch {
            prefs.saveResolution(defaultCfg.resolution)
            prefs.saveFrameRate(defaultCfg.frameRate)
            prefs.saveBitrate(defaultCfg.bitrateMbps)
            prefs.saveAudioQuality(defaultCfg.audioQuality)
            prefs.saveSoftLimiter(true)
            prefs.saveReceiverOffload(false)
            prefs.saveResilienceConfig(defaultResilience)
        }
    }

    // --- Optional Access PIN Security Controls ---

    fun saveAccessPin(enabled: Boolean, rawPin: String) {
        val digits = rawPin.filter { it.isDigit() }.take(6)
        if (enabled && digits.length !in 4..6) {
            _uiState.update { it.copy(statusMessage = "PIN must be 4 to 6 digits.") }
            return
        }
        val next = SecurityConfig(pinEnabled = enabled, accessPin = if (enabled) digits else _uiState.value.securityConfig.accessPin)
        applySecurityConfig(
            next,
            message = if (next.isLockActive) "Access PIN enabled. Viewers must unlock /watch." else "PIN lock disabled (open on LAN).",
        )
    }

    fun clearAccessPin() {
        val next = SecurityConfig(pinEnabled = false, accessPin = "")
        applySecurityConfig(next, message = "Access PIN cleared.")
    }

    private fun applySecurityConfig(next: SecurityConfig, message: String) {
        server.updateSecurityConfig(next)
        _uiState.update { s ->
            s.copy(
                securityConfig = next,
                telemetry = s.telemetry.copy(pinRequired = next.isLockActive),
                statusMessage = message,
            )
        }
        viewModelScope.launch { prefs.saveSecurityConfig(next) }
    }

    // --- Resilience Config Controls ---

    fun toggleRedundantStreaming() = updateResilienceConfig {
        copy(redundantStreamingEnabled = !redundantStreamingEnabled)
    }

    fun setTransportMode(mode: TransportMode) = updateResilienceConfig {
        copy(transportMode = mode)
    }

    fun toggleAutoReconnect() = updateResilienceConfig {
        copy(autoReconnectEnabled = !autoReconnectEnabled)
    }

    fun setGraceWindow(preset: GraceWindowPreset) = updateResilienceConfig {
        copy(graceWindow = preset)
    }

    fun toggleKeepWifiAwake() = updateResilienceConfig {
        copy(keepWifiAwake = !keepWifiAwake)
    }

    fun toggleAutoFailoverCast() = updateResilienceConfig {
        copy(autoFailoverCast = !autoFailoverCast)
    }

    fun toggleStunFallback() = updateResilienceConfig {
        copy(stunFallbackEnabled = !stunFallbackEnabled)
    }

    fun toggleMultiDeviceOptimizer() = updateResilienceConfig {
        copy(multiDeviceOptimizerEnabled = !multiDeviceOptimizerEnabled)
    }

    fun kickConnectedClient(clientId: String) {
        server.kickClient(clientId)
        _uiState.update { it.copy(statusMessage = "Disconnected client $clientId.") }
    }

    private fun updateResilienceConfig(transform: ResilienceConfig.() -> ResilienceConfig) {
        val next = _uiState.value.resilienceConfig.transform()
        server.updateResilienceConfig(next)
        ScreenCaptureService.keepWifiAwake = next.keepWifiAwake
        ScreenCaptureService.multiDeviceOptimizerEnabled = next.multiDeviceOptimizerEnabled
        _uiState.update { it.copy(resilienceConfig = next) }
        viewModelScope.launch { prefs.saveResilienceConfig(next) }
    }

    // --- ScreenStream & Settings Controls ---

    fun setResolution(preset: ResolutionPreset) {
        updateMirrorConfig { copy(resolution = preset) }
        viewModelScope.launch { prefs.saveResolution(preset) }
    }

    fun setFrameRate(preset: FrameRatePreset) {
        updateMirrorConfig { copy(frameRate = preset) }
        viewModelScope.launch { prefs.saveFrameRate(preset) }
    }

    fun setBitrate(mbps: Float) {
        updateMirrorConfig { copy(bitrateMbps = mbps.coerceIn(1f, 12f)) }
        viewModelScope.launch { prefs.saveBitrate(mbps) }
    }

    fun applyMirrorQualityPreset(preset: com.example.model.MirrorQualityPreset) {
        updateMirrorConfig {
            copy(
                resolution = preset.resolution,
                frameRate = preset.frameRate,
                bitrateMbps = preset.bitrateMbps,
            )
        }
        viewModelScope.launch {
            prefs.saveResolution(preset.resolution)
            prefs.saveFrameRate(preset.frameRate)
            prefs.saveBitrate(preset.bitrateMbps)
        }
    }

    fun setAudioQuality(preset: AudioQualityPreset) {
        updateMirrorConfig { copy(audioQuality = preset) }
        server.updateStreamOptions(preset, _uiState.value.mirrorConfig.receiverOffloadEnabled)
        viewModelScope.launch { prefs.saveAudioQuality(preset) }
    }

    fun toggleSoftLimiter() {
        val next = !_uiState.value.mirrorConfig.softLimiterEnabled
        updateMirrorConfig { copy(softLimiterEnabled = next) }
        viewModelScope.launch { prefs.saveSoftLimiter(next) }
    }

    fun toggleReceiverOffload() {
        val next = !_uiState.value.mirrorConfig.receiverOffloadEnabled
        updateMirrorConfig { copy(receiverOffloadEnabled = next) }
        server.updateStreamOptions(_uiState.value.mirrorConfig.audioQuality, next)
        viewModelScope.launch { prefs.saveReceiverOffload(next) }
        _uiState.update {
            it.copy(
                statusMessage = if (next) {
                    "PC-Only Offload ON: desktops upscale; Smart TVs stay lightweight."
                } else {
                    "PC-Only Offload OFF: all devices use standard playback."
                },
            )
        }
    }

    fun toggleSystemAudio() = updateMirrorConfig { copy(systemAudioEnabled = !systemAudioEnabled) }

    fun toggleMicAudio() = updateMirrorConfig { copy(micEnabled = !micEnabled) }

    fun setSystemGain(gain: Float) = updateMirrorConfig { copy(systemGain = gain.coerceIn(0f, 1.5f), systemMuted = false) }

    fun setMicGain(gain: Float) = updateMirrorConfig { copy(micGain = gain.coerceIn(0f, 1.5f), micMuted = false) }

    fun toggleSystemMute() = updateMirrorConfig { copy(systemMuted = !systemMuted) }

    fun toggleMicMute() = updateMirrorConfig { copy(micMuted = !micMuted) }

    private fun updateMirrorConfig(transform: MirrorConfig.() -> MirrorConfig) {
        val next = _uiState.value.mirrorConfig.transform()
        ScreenCaptureService.updateConfig(next)
        _uiState.update { it.copy(mirrorConfig = next) }
    }

    fun startMirrorService(resultCode: Int, data: Intent) {
        if (!server.isRunning.value) startLocalServer()
        dlnaPollJob?.cancel()
        server.updateCastState(active = false, title = "", streamUrl = "", status = StreamStatus.LIVE)
        ScreenCaptureService.keepWifiAwake = _uiState.value.resilienceConfig.keepWifiAwake
        val intent = ScreenCaptureService.buildStartIntent(appContext, resultCode, data)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(appContext, intent)
        } else {
            appContext.startService(intent)
        }
        val queuedCloudTarget = pendingCloudTargetPeerId
        pendingCloudTargetPeerId = null
        val queuedMirrorUrl = pendingMirrorLaunchUrl
        pendingMirrorLaunchUrl = null
        _uiState.update {
            it.copy(
                linkCast = LinkCastUiState(),
                statusMessage = if (queuedCloudTarget != null) {
                    "Connecting to Cloud Receiver $queuedCloudTarget..."
                } else {
                    "Casting live at ${it.telemetry.watchUrl}"
                },
                castPlayback = CastPlaybackState(),
            )
        }
        if (!queuedMirrorUrl.isNullOrBlank()) {
            _openExternalUrlEvents.tryEmit(queuedMirrorUrl)
        }
        if (!queuedCloudTarget.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                delay(350L)
                dialCloudReceiver(queuedCloudTarget)
            }
        }
    }

    fun stopMirrorService(disconnectCloud: Boolean = true) {
        if (disconnectCloud) {
            pendingCloudTargetPeerId = null
            disconnectCloudCast()
        }
        appContext.startService(ScreenCaptureService.buildStopIntent(appContext))
        ScreenCaptureService.setPrivacyPaused(false)
        _uiState.update { it.copy(privacyPaused = false, statusMessage = "Screen broadcast stopped.") }
    }

    fun togglePrivacyPause() {
        setPrivacyPause(!_uiState.value.privacyPaused)
    }

    fun setPrivacyPause(paused: Boolean) {
        ScreenCaptureService.setPrivacyPaused(paused)
        _uiState.update {
            it.copy(
                privacyPaused = paused,
                statusMessage = if (paused) "Privacy pause ON — TV shows a blank screen and audio is muted." else "Privacy pause OFF — stream resumed.",
            )
        }
        if (_uiState.value.isMirroring) {
            runCatching {
                val intent = Intent(appContext, ScreenCaptureService::class.java).apply {
                    action = ScreenCaptureService.ACTION_TOGGLE_PRIVACY_PAUSE
                    putExtra(ScreenCaptureService.EXTRA_SET_PRIVACY_PAUSED, paused)
                }
                appContext.startService(intent)
            }
        }
    }

    fun saveScreenForCurrentTv(customName: String) {
        val cleanName = customName.trim().take(40)
        if (cleanName.isEmpty()) return
        val selected = _uiState.value.devices.firstOrNull { it.id == _uiState.value.selectedDeviceId }
        val screen = com.example.model.SavedScreen(
            id = "saved_${System.currentTimeMillis()}",
            name = cleanName,
            targetAddress = selected?.ip.orEmpty(),
            port = selected?.port ?: _uiState.value.telemetry.serverPort,
            type = selected?.type ?: ReceiverType.BROWSER_WATCH,
            pairingCode = _uiState.value.telemetry.syncCode,
            lastConnectedMs = System.currentTimeMillis(),
        )
        val next = (listOf(screen) + _uiState.value.savedScreens.filterNot {
            it.name.equals(cleanName, ignoreCase = true) ||
                (screen.targetAddress.isNotBlank() && it.targetAddress == screen.targetAddress && it.port == screen.port)
        }).take(com.example.model.SavedScreen.MAX_SAVED_SCREENS)
        _uiState.update { it.copy(savedScreens = next, statusMessage = "Saved \"$cleanName\".") }
        viewModelScope.launch { prefs.saveSavedScreens(next) }
    }

    fun reconnectSavedScreen(screen: com.example.model.SavedScreen) {
        val existing = _uiState.value.devices.firstOrNull {
            (screen.targetAddress.isNotBlank() && it.ip == screen.targetAddress) ||
                it.name.equals(screen.name, ignoreCase = true)
        }
        if (existing != null) {
            selectDevice(existing.id)
            showMessage("Selected ${screen.name}.")
        } else if (screen.targetAddress.isNotBlank()) {
            addManualTv(screen.name, screen.targetAddress, screen.port)
        } else if (screen.pairingCode.isNotBlank()) {
            setMode(AppMode.MIRROR)
            showMessage("Enter pairing code ${screen.pairingCode} on ${screen.name}.")
        }
    }

    fun forgetSavedScreen(screenId: String) {
        val next = _uiState.value.savedScreens.filterNot { it.id == screenId }
        _uiState.update { it.copy(savedScreens = next, statusMessage = "Forgot saved TV.") }
        viewModelScope.launch { prefs.saveSavedScreens(next) }
    }

    fun handleScannedPairingCode(code: String, hostUrl: String?) {
        val digits = code.filter { it.isDigit() }.take(6)
        if (digits.length != 6) {
            showMessage("Invalid pairing code.")
            return
        }
        if (!hostUrl.isNullOrBlank()) {
            val uri = runCatching { java.net.URI(hostUrl) }.getOrNull()
            val host = uri?.host
            val port = if (uri != null && uri.port > 0) uri.port else 8080
            if (!host.isNullOrBlank() && host != _uiState.value.telemetry.localIp) {
                addManualTv("TV $digits", host, port)
                return
            }
        }
        setShowQrModal(false)
        showMessage("Pairing code $digits verified.")
    }

    fun completeOnboarding(targetTab: AppMode?) {
        _uiState.update {
            it.copy(
                hasCompletedOnboarding = true,
                activeMode = targetTab ?: it.activeMode,
            )
        }
        viewModelScope.launch { prefs.setOnboardingCompleted(true) }
    }

    // --- Stage 4: Run of Show, Scheduled Boards, Laser Pointer, Audience Q&A ---

    fun addCurrentBoardToShow() {
        val draft = _uiState.value.boardDraft
        val title = draft.title.ifBlank { draft.situation.label }
        val json = draft.toJson().toString()
        val item = com.example.model.ShowItem(
            id = "show_${System.currentTimeMillis()}",
            title = title,
            kind = com.example.model.ShowItemKind.BOARD,
            targetRef = json,
        )
        val next = (_uiState.value.runOfShow + item).take(com.example.model.ShowItem.MAX_ITEMS)
        _uiState.update { it.copy(runOfShow = next, statusMessage = "Added Board \"$title\" to Run of Show.") }
        viewModelScope.launch { prefs.saveRunOfShow(next) }
    }

    fun addCurrentVideoToShow() {
        val pb = _uiState.value.castPlayback
        val url = pb.directStreamUrl.ifBlank { pb.activeStreamUrl }.trim()
        if (url.isEmpty()) return
        val item = com.example.model.ShowItem(
            id = "show_${System.currentTimeMillis()}",
            title = pb.activeTitle.ifBlank { "Video" },
            kind = com.example.model.ShowItemKind.VIDEO,
            targetRef = url,
        )
        val next = (_uiState.value.runOfShow + item).take(com.example.model.ShowItem.MAX_ITEMS)
        _uiState.update { it.copy(runOfShow = next, statusMessage = "Added \"${item.title}\" to Run of Show.") }
        viewModelScope.launch { prefs.saveRunOfShow(next) }
    }

    fun stepShowBy(delta: Int) {
        val list = _uiState.value.runOfShow
        if (list.isEmpty()) return
        val current = _uiState.value.activeShowIndex
        val nextIdx = if (current !in list.indices) {
            if (delta >= 0) 0 else list.lastIndex
        } else {
            (current + delta + list.size) % list.size
        }
        jumpShowTo(nextIdx)
    }

    fun jumpShowTo(index: Int) {
        val list = _uiState.value.runOfShow
        if (index !in list.indices) return
        val item = list[index]
        _uiState.update { it.copy(activeShowIndex = index) }
        when (item.kind) {
            com.example.model.ShowItemKind.BOARD -> {
                val cfg = BoardConfig.fromJsonString(item.targetRef)
                if (cfg != null) {
                    updateBoardDraft(cfg)
                    pushBoardLive(cfg)
                }
            }
            com.example.model.ShowItemKind.VIDEO,
            com.example.model.ShowItemKind.PRESENTATION, -> {
                castPastedLink(item.targetRef)
            }
        }
    }

    fun moveShowItem(from: Int, to: Int) {
        val list = _uiState.value.runOfShow.toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return
        val moved = list.removeAt(from)
        list.add(to, moved)
        _uiState.update { it.copy(runOfShow = list) }
        viewModelScope.launch { prefs.saveRunOfShow(list) }
    }

    fun removeShowItem(id: String) {
        val list = _uiState.value.runOfShow.filterNot { it.id == id }
        val nextIdx = _uiState.value.activeShowIndex.coerceAtMost(list.lastIndex)
        _uiState.update { it.copy(runOfShow = list, activeShowIndex = nextIdx) }
        viewModelScope.launch { prefs.saveRunOfShow(list) }
    }

    fun scheduleCurrentBoard(hour: Int, minute: Int) {
        val draft = _uiState.value.boardDraft
        val entry = com.example.model.ScheduledBoardEntry(
            id = "sched_${System.currentTimeMillis()}",
            boardName = draft.title.ifBlank { draft.situation.label },
            boardConfigJson = draft.toJson().toString(),
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            enabled = true,
        )
        val next = (listOf(entry) + _uiState.value.scheduledBoards).take(com.example.model.ScheduledBoardEntry.MAX_SCHEDULES)
        _uiState.update {
            it.copy(
                scheduledBoards = next,
                statusMessage = "Scheduled \"${entry.boardName}\" for ${entry.formattedTime}. Keep LanCast open.",
            )
        }
        viewModelScope.launch { prefs.saveScheduledBoards(next) }
    }

    fun toggleScheduledBoard(id: String) {
        val next = _uiState.value.scheduledBoards.map {
            if (it.id == id) it.copy(enabled = !it.enabled) else it
        }
        _uiState.update { it.copy(scheduledBoards = next) }
        viewModelScope.launch { prefs.saveScheduledBoards(next) }
    }

    fun removeScheduledBoard(id: String) {
        val next = _uiState.value.scheduledBoards.filterNot { it.id == id }
        _uiState.update { it.copy(scheduledBoards = next) }
        viewModelScope.launch { prefs.saveScheduledBoards(next) }
    }

    private fun checkAndTriggerScheduledBoards(nowMs: Long) {
        val state = _uiState.value
        if (!state.castPlayback.isActive && !state.isMirroring) return
        if (state.scheduledBoards.isEmpty()) return
        var changed = false
        var triggeredBoard: BoardConfig? = null
        var triggeredName = ""
        val updated = state.scheduledBoards.map { entry ->
            val (shouldFire, key) = entry.shouldTriggerNow(nowMs)
            if (shouldFire) {
                changed = true
                triggeredBoard = BoardConfig.fromJsonString(entry.boardConfigJson)
                triggeredName = entry.boardName
                entry.copy(lastTriggeredKey = key)
            } else entry
        }
        if (changed) {
            _uiState.update { it.copy(scheduledBoards = updated) }
            viewModelScope.launch { prefs.saveScheduledBoards(updated) }
            triggeredBoard?.let { cfg ->
                updateBoardDraft(cfg)
                pushBoardLive(cfg)
                showMessage("Switched to scheduled Board: $triggeredName")
            }
        }
    }

    fun sendLaserPoint(x: Float, y: Float, active: Boolean) {
        server.sendLaserPoint(x, y, active)
    }

    fun toggleQaSubmissionsOpen(open: Boolean) {
        server.audienceQa.setSubmissionsOpen(open)
        showMessage(if (open) "Audience questions open." else "Audience questions closed.")
    }

    fun rotateQaGuestLink() {
        val next = server.audienceQa.rotateGuestToken()
        _uiState.update { it.copy(qaGuestToken = next, statusMessage = "Created a new guest Q&A link.") }
    }

    fun approveQaQuestion(id: String) {
        server.audienceQa.approve(id)
    }

    fun dismissQaQuestion(id: String) {
        server.audienceQa.dismiss(id)
        server.notifyQaChanged()
    }

    fun showQaOnTv(id: String) {
        if (server.audienceQa.showOnTv(id) != null) {
            server.notifyQaChanged()
            showMessage("Showing audience question on TV.")
        }
    }

    fun clearQaFromTv() {
        server.audienceQa.clearFromTv()
        server.notifyQaChanged()
        showMessage("Cleared question from TV.")
    }

    // --- Cross-Network PeerJS + Metered TURN Casting ---

    private fun initCloudPeerJs() {
        CloudApprovalNotifications.ensureChannel(appContext)
        CloudApprovalNotifications.actionHandler = { requestId, allow ->
            viewModelScope.launch(Dispatchers.Main) {
                if (allow) {
                    allowPendingDevice(requestId)
                } else {
                    denyPendingDevice(requestId)
                }
            }
        }

        server.webRtcEngine.onCloudIceCandidate = { clientId, cand, mid, idx ->
            val session = cloudSessions[clientId]
            if (session != null) {
                val client = if (session.viaCaller) cloudCallerClient else cloudHostClient
                client?.sendCandidate(session.remotePeerId, session.connectionId, cand, mid, idx)
            }
        }
        server.webRtcEngine.onCloudIceCandidateObserved = { side, cand ->
            cloudDiagnostics.recordIceCandidateType(side, cand)
        }
        server.webRtcEngine.onCloudRelayStatus = { hasTurnRelay, fallbackReason ->
            val warning = if (!hasTurnRelay) {
                CloudConnectionStep.RELAY_DETAILS.failureMessage
            } else {
                null
            }
            cloudDiagnostics.record(
                step = CloudConnectionStep.RELAY_DETAILS,
                category = if (hasTurnRelay) "RELAY_OK" else "RELAY_STUN_ONLY",
                detail = if (hasTurnRelay) {
                    fallbackReason ?: "TURN relay available"
                } else {
                    "STUN only (${fallbackReason ?: "relay unavailable"})"
                },
            )
            _uiState.update { s ->
                s.copy(
                    cloudCast = s.cloudCast.copy(
                        turnReady = hasTurnRelay,
                        relayWarning = warning,
                    ),
                )
            }
        }
        server.webRtcEngine.onCloudPeerState = { clientId, iceState, routeLabel ->
            val session = cloudSessions[clientId]
            if (session != null) {
                cloudDiagnostics.record(
                    step = when (iceState) {
                        "CONNECTED", "COMPLETED" -> CloudConnectionStep.LIVE
                        "FAILED", "CLOSED", "DISCONNECTED" -> CloudConnectionStep.CONNECTING
                        else -> CloudConnectionStep.CONNECTING
                    },
                    category = "ICE_STATE",
                    detail = "state=$iceState route=$routeLabel",
                )
                when (iceState) {
                    "CHECKING" -> {
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = CloudCastPhase.CONNECTING,
                                    step = CloudConnectionStep.CONNECTING,
                                    statusText = CloudConnectionStep.CONNECTING.title,
                                    stepFailureMessage = null,
                                ),
                            )
                        }
                    }
                    "CONNECTED", "COMPLETED" -> {
                        val route = when {
                            routeLabel.equals("Relayed", ignoreCase = true) ||
                                routeLabel.equals("TURN Relay", ignoreCase = true) -> "Relayed"
                            else -> "Direct"
                        }
                        val hasMedia = _uiState.value.isMirroring ||
                            _incomingRemoteVideoTrack.value != null ||
                            session.viaCaller
                        val step = if (hasMedia) CloudConnectionStep.LIVE else CloudConnectionStep.WAITING_VIDEO
                        val statusText = if (hasMedia) {
                            "Live · $route"
                        } else {
                            CloudConnectionStep.WAITING_VIDEO.failureMessage
                        }
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = if (hasMedia) CloudCastPhase.LIVE else CloudCastPhase.WAITING_VIDEO,
                                    step = step,
                                    statusText = statusText,
                                    stepFailureMessage = null,
                                    routeLabel = route,
                                    activeRemotePeerId = session.remotePeerId,
                                    errorMessage = null,
                                    errorCode = null,
                                ),
                            )
                        }
                    }
                    "DISCONNECTED" -> {
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = CloudCastPhase.CONNECTING,
                                    step = CloudConnectionStep.CONNECTING,
                                    statusText = "Signal interrupted — reconnecting...",
                                ),
                            )
                        }
                    }
                    "FAILED", "CLOSED" -> {
                        cloudSessions.remove(clientId)
                        server.webRtcEngine.closePeer(clientId)
                        val hostReady = cloudHostClient?.isOpen == true
                        val failMsg = if (iceState == "FAILED") CloudConnectionStep.CONNECTING.failureMessage else null
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = if (hostReady) CloudCastPhase.WAITING else CloudCastPhase.DISCONNECTED,
                                    step = if (iceState == "FAILED") CloudConnectionStep.CONNECTING else CloudConnectionStep.FINDING_DEVICE,
                                    statusText = if (hostReady) "Waiting for device..." else CloudConnectionStep.SIGNALING_SERVER.title,
                                    stepFailureMessage = failMsg,
                                    routeLabel = "Standby",
                                    activeRemotePeerId = null,
                                    incomingStreamActive = false,
                                    errorCode = if (iceState == "FAILED") "ICE_FAILED" else null,
                                ),
                            )
                        }
                    }
                }
            }
        }
        server.webRtcEngine.onRemoteVideoTrack = { _, track ->
            _incomingRemoteVideoTrack.value = track
            _uiState.update { s ->
                val nowLive = track != null
                s.copy(
                    cloudCast = s.cloudCast.copy(
                        incomingStreamActive = nowLive,
                        phase = if (nowLive) CloudCastPhase.LIVE else s.cloudCast.phase,
                        step = if (nowLive) CloudConnectionStep.LIVE else s.cloudCast.step,
                    ),
                )
            }
        }

        // Load persisted pairing code, signaling token, and allowed devices BEFORE opening signaling.
        viewModelScope.launch(Dispatchers.IO) {
            val savedCode = prefs.savedCloudPairingCode.first().filter { it.isDigit() }.take(6)
            val savedToken = prefs.savedCloudSignalingToken.first().trim()
            val savedAllowed = prefs.savedAllowedCloudDevices.first()
            cloudApprovalManager.seedAllowedDevices(savedAllowed)
            persistedCloudCode = savedCode
            persistedCloudToken = savedToken
            _uiState.update { s ->
                s.copy(
                    cloudCast = s.cloudCast.copy(
                        allowedDeviceCount = cloudApprovalManager.getAllowedDeviceIds().size,
                    ),
                )
            }
            val initialCode = if (savedCode.length == 6) {
                savedCode
            } else {
                computeUnifiedPairingCode().filter { it.isDigit() }.take(6)
            }
            val tokenToUse = savedToken.ifEmpty { PeerJsSignalingClient.generateToken() }
            persistedCloudCode = initialCode
            persistedCloudToken = tokenToUse
            prefs.saveCloudPairingIdentity(initialCode, tokenToUse)
            connectCloudHost(initialCode, reuseToken = tokenToUse)
        }
    }

    private fun resolveStableCloudDigits(): String {
        val persisted = persistedCloudCode.filter { it.isDigit() }.take(6)
        if (persisted.length == 6) return persisted
        val current = _uiState.value.cloudCast.pairingCode.filter { it.isDigit() }.take(6)
        if (current.length == 6) return current
        return computeUnifiedPairingCode().filter { it.isDigit() }.take(6)
    }

    private fun computeUnifiedPairingCode(): String {
        val persisted = persistedCloudCode.filter { it.isDigit() }.take(6)
        if (persisted.length == 6 && persisted != peerIdTakenCode) {
            return PeerJsSignalingClient.formatDisplayCode(persisted)
        }
        val localIp = _uiState.value.telemetry.localIp.ifBlank { "0.0.0.0" }
        val serverCode = server.getCurrentSyncCode()
        val serverDigits = serverCode.filter { it.isDigit() }
        if (localIp != "0.0.0.0" && serverDigits.length == 6 && serverDigits != "000000" && serverDigits != peerIdTakenCode) {
            unifiedFallbackDigits = null
            return serverCode
        }
        val fallback = unifiedFallbackDigits ?: PeerJsSignalingClient.generateSixDigitCode().also {
            unifiedFallbackDigits = it
        }
        return PeerJsSignalingClient.formatDisplayCode(fallback)
    }

    private fun connectCloudHost(code: String, reuseToken: String? = null) {
        cloudHostReconnectJob?.cancel()
        val digits = code.filter { it.isDigit() }.take(6).ifBlank {
            resolveStableCloudDigits().ifBlank { PeerJsSignalingClient.generateSixDigitCode() }
        }
        val token = reuseToken?.trim()?.takeIf { it.isNotEmpty() }
            ?: persistedCloudToken.takeIf { it.isNotEmpty() && persistedCloudCode == digits }
            ?: PeerJsSignalingClient.generateToken()
        persistedCloudCode = digits
        persistedCloudToken = token
        viewModelScope.launch(Dispatchers.IO) {
            prefs.saveCloudPairingIdentity(digits, token)
        }

        val formatted = PeerJsSignalingClient.formatDisplayCode(digits)
        val peerId = "${PeerJsSignalingClient.PEER_PREFIX}$digits"
        cloudDiagnostics.record(
            step = CloudConnectionStep.SIGNALING_SERVER,
            category = "REGISTER",
            detail = "Connecting peerId=$peerId reusingToken=${reuseToken != null || token.isNotEmpty()}",
        )
        _uiState.update { s ->
            s.copy(
                telemetry = s.telemetry.copy(syncCode = formatted),
                cloudCast = s.cloudCast.copy(
                    pairingCode = digits,
                    hostPeerId = peerId,
                    phase = CloudCastPhase.REGISTERING,
                    step = CloudConnectionStep.SIGNALING_SERVER,
                    statusText = CloudConnectionStep.SIGNALING_SERVER.title,
                    stepFailureMessage = null,
                    errorMessage = null,
                    errorCode = null,
                ),
            )
        }

        cloudHostClient?.release()
        lateinit var hostClient: PeerJsSignalingClient
        hostClient = PeerJsSignalingClient(object : PeerJsSignalingClient.Listener {
            override fun onOpen(peerId: String) {
                if (cloudHostClient !== hostClient) return
                cloudHostRetryAttempt = 0
                idTakenFirstSeenMs = 0L
                idTakenAttempt = 0
                peerIdTakenCode = null
                cloudHostReconnectJob?.cancel()
                cloudDiagnostics.record(
                    step = CloudConnectionStep.FINDING_DEVICE,
                    category = "OPEN",
                    detail = "Signaling open for $peerId",
                )
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = CloudCastPhase.WAITING,
                            step = CloudConnectionStep.FINDING_DEVICE,
                            statusText = "Waiting for device...",
                            stepFailureMessage = null,
                            errorMessage = null,
                            errorCode = null,
                            idTakenNotice = null,
                        ),
                    )
                }
                server.logEvent("OK", "PEERJS", "Cloud Receiver registered as $peerId")
            }

            override fun onOffer(
                srcPeerId: String,
                connectionId: String,
                mediaType: String,
                sdp: String,
                metadata: JSONObject?,
            ) {
                if (cloudHostClient !== hostClient) return
                val role = metadata?.optString("role", "")?.lowercase().orEmpty()
                val isViewerDialIn = role == "viewer"
                val deviceId = metadata?.optString("deviceId", "")?.trim()?.takeIf { it.isNotEmpty() }
                val deviceLabel = metadata?.optString("deviceLabel", "")?.trim()?.takeIf { it.isNotEmpty() }
                val requestId = "req_${connectionId}_${System.currentTimeMillis()}"

                cloudDiagnostics.record(
                    step = CloudConnectionStep.WAITING_APPROVAL,
                    category = "OFFER",
                    detail = "Incoming offer role=${role.ifEmpty { "unknown" }} hasDeviceId=${deviceId != null}",
                )

                when (
                    val decision = cloudApprovalManager.handleIncomingOffer(
                        requestId = requestId,
                        srcPeerId = srcPeerId,
                        connectionId = connectionId,
                        mediaType = mediaType,
                        sdpOffer = sdp,
                        isViewerDialIn = isViewerDialIn,
                        rawDeviceId = deviceId,
                        rawDeviceLabel = deviceLabel,
                    )
                ) {
                    is DeviceApprovalManager.IncomingDecision.AutoAllowed -> {
                        cloudDiagnostics.record(
                            step = CloudConnectionStep.RELAY_DETAILS,
                            category = "ALLOW_AUTO",
                            detail = "Remembered device allowed automatically",
                        )
                        val approved = cloudApprovalManager.approve(requestId)
                        if (approved != null) {
                            proceedWithApprovedCloudOffer(hostClient, approved)
                        }
                    }
                    is DeviceApprovalManager.IncomingDecision.DeniedCooldown -> {
                        cloudDiagnostics.record(
                            step = CloudConnectionStep.WAITING_APPROVAL,
                            category = "DENY_COOLDOWN",
                            detail = "Ignored repeat offer during cooldown (${decision.remainingMs / 1000}s left)",
                        )
                        hostClient.sendDeny(srcPeerId, connectionId, reason = "denied")
                    }
                    is DeviceApprovalManager.IncomingDecision.PromptRequired -> {
                        val req = decision.request
                        val uiReq = PendingDeviceApprovalUi(
                            requestId = req.requestId,
                            remotePeerId = req.srcPeerId,
                            deviceId = req.deviceId,
                            deviceLabel = req.deviceLabel,
                            requestedAtMs = req.requestedAtMs,
                            expiresAtMs = req.expiresAtMs,
                        )
                        cloudDiagnostics.record(
                            step = CloudConnectionStep.WAITING_APPROVAL,
                            category = "PROMPT",
                            detail = "Waiting for user Allow/Deny (60s timeout, hasDeviceId=${req.deviceId != null})",
                        )
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = CloudCastPhase.AWAITING_APPROVAL,
                                    step = CloudConnectionStep.WAITING_APPROVAL,
                                    statusText = "Allow this device?",
                                    stepFailureMessage = null,
                                    pendingApproval = uiReq,
                                    activeRemotePeerId = srcPeerId,
                                    errorMessage = null,
                                ),
                            )
                        }
                        CloudApprovalNotifications.show(appContext, uiReq)
                        startApprovalExpiryWatcher()
                    }
                }
            }

            override fun onAnswer(srcPeerId: String, connectionId: String, sdp: String) {
                if (cloudHostClient !== hostClient) return
                val clientId = cloudSessions.values.firstOrNull { it.connectionId == connectionId }?.clientId ?: return
                server.webRtcEngine.handleCloudAnswer(clientId, sdp)
            }

            override fun onCandidate(
                srcPeerId: String,
                connectionId: String,
                candidate: String,
                sdpMid: String,
                sdpMLineIndex: Int,
            ) {
                if (cloudHostClient !== hostClient) return
                // Hold ICE candidates while waiting for approval; flush after Allow or drop on Deny/timeout.
                if (cloudApprovalManager.bufferIceCandidateIfPending(connectionId, candidate, sdpMid, sdpMLineIndex)) {
                    cloudDiagnostics.recordIceCandidateType("remote-held", candidate)
                    return
                }
                val clientId = cloudSessions.values.firstOrNull { it.connectionId == connectionId }?.clientId
                    ?: "cloud_rx_$connectionId"
                server.webRtcEngine.handleRemoteIce(clientId, candidate, sdpMid, sdpMLineIndex)
            }

            override fun onPeerGone(srcPeerId: String, reason: String) {
                if (cloudHostClient !== hostClient) return
                val removedPending = cloudApprovalManager.removeByPeerId(srcPeerId)
                removedPending.forEach { CloudApprovalNotifications.cancel(appContext, it.requestId) }
                if (removedPending.isNotEmpty()) {
                    syncPendingApprovalUi()
                }
                val matching = cloudSessions.values.filter { it.remotePeerId == srcPeerId }
                matching.forEach {
                    cloudSessions.remove(it.clientId)
                    server.webRtcEngine.closePeer(it.clientId)
                }
                if (matching.isNotEmpty()) {
                    cloudDiagnostics.record(
                        step = CloudConnectionStep.FINDING_DEVICE,
                        category = "PEER_GONE",
                        detail = "Remote peer gone ($reason)",
                    )
                }
            }

            override fun onError(errorType: String, message: String) {
                if (cloudHostClient !== hostClient) return
                cloudDiagnostics.record(
                    step = CloudConnectionStep.SIGNALING_SERVER,
                    category = "SIGNAL_ERR",
                    detail = "type=$errorType msg=$message",
                )
                if (errorType == "ID-TAKEN") {
                    val now = System.currentTimeMillis()
                    if (idTakenFirstSeenMs == 0L) idTakenFirstSeenMs = now
                    if (CloudReconnectPolicy.shouldRetrySameCodeOnIdTaken(idTakenFirstSeenMs, now)) {
                        val backoff = CloudReconnectPolicy.nextIdTakenBackoffMs(idTakenAttempt)
                        idTakenAttempt = (idTakenAttempt + 1).coerceAtMost(8)
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = CloudCastPhase.REGISTERING,
                                    step = CloudConnectionStep.SIGNALING_SERVER,
                                    statusText = "Reclaiming $formatted...",
                                    idTakenNotice = "Code is still releasing on the server. Retrying the same code...",
                                    errorCode = "ID-TAKEN",
                                ),
                            )
                        }
                        scheduleCloudHostReconnect(digits, explicitDelayMs = backoff)
                        return
                    }
                    // Exceeded 2-minute window; only NOW rotate to a new code and tell the user clearly.
                    peerIdTakenCode = digits
                    idTakenFirstSeenMs = 0L
                    idTakenAttempt = 0
                    val fresh = PeerJsSignalingClient.generateSixDigitCode()
                    val freshToken = PeerJsSignalingClient.generateToken()
                    val freshFormatted = PeerJsSignalingClient.formatDisplayCode(fresh)
                    unifiedFallbackDigits = fresh
                    persistedCloudCode = fresh
                    persistedCloudToken = freshToken
                    cloudHostRetryAttempt = 0
                    val notice = "Your previous code stayed busy for over 2 minutes, so it changed to $freshFormatted."
                    cloudDiagnostics.record(
                        step = CloudConnectionStep.SIGNALING_SERVER,
                        category = "CODE_ROTATED",
                        detail = "Rotated code after 2 min ID-TAKEN window",
                    )
                    _uiState.update { s ->
                        s.copy(
                            statusMessage = notice,
                            cloudCast = s.cloudCast.copy(
                                codeRotatedNotice = notice,
                                idTakenNotice = null,
                            ),
                        )
                    }
                    viewModelScope.launch(Dispatchers.IO) {
                        prefs.saveCloudPairingIdentity(fresh, freshToken)
                        connectCloudHost(fresh, reuseToken = freshToken)
                    }
                    return
                }
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = CloudCastPhase.ERROR,
                            step = CloudConnectionStep.SIGNALING_SERVER,
                            statusText = CloudConnectionStep.SIGNALING_SERVER.title,
                            stepFailureMessage = CloudConnectionStep.SIGNALING_SERVER.failureMessage,
                            errorMessage = message,
                            errorCode = errorType,
                        ),
                    )
                }
                if (errorType == "SOCKET" || errorType == "ERROR") {
                    scheduleCloudHostReconnect(digits)
                }
            }

            override fun onDisconnected(code: Int, reason: String) {
                if (cloudHostClient !== hostClient) return
                cloudDiagnostics.record(
                    step = CloudConnectionStep.SIGNALING_SERVER,
                    category = "WS_CLOSED",
                    detail = "code=$code reason=$reason",
                )
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = CloudCastPhase.DISCONNECTED,
                            step = CloudConnectionStep.SIGNALING_SERVER,
                            statusText = "Reconnecting to signaling server...",
                            stepFailureMessage = CloudConnectionStep.SIGNALING_SERVER.failureMessage,
                        ),
                    )
                }
                scheduleCloudHostReconnect(digits)
            }
        })
        cloudHostClient = hostClient
        viewModelScope.launch(Dispatchers.IO) {
            hostClient.connect(peerId, reusableToken = token)
        }
    }

    private fun proceedWithApprovedCloudOffer(
        hostClient: PeerJsSignalingClient,
        approved: DeviceApprovalManager.ApprovedPayload,
    ) {
        val req = approved.request
        val clientId = "cloud_rx_${req.connectionId}"
        // Remove any older session from the exact same deviceId so redials replace cleanly.
        if (!req.deviceId.isNullOrBlank()) {
            val staleSessions = cloudSessions.values.filter { it.deviceId == req.deviceId && it.clientId != clientId }
            staleSessions.forEach {
                cloudSessions.remove(it.clientId)
                server.webRtcEngine.closePeer(it.clientId)
            }
        }
        cloudSessions[clientId] = CloudPeerSession(
            clientId = clientId,
            remotePeerId = req.srcPeerId,
            connectionId = req.connectionId,
            viaCaller = false,
            deviceId = req.deviceId,
        )
        _uiState.update { s ->
            s.copy(
                cloudCast = s.cloudCast.copy(
                    phase = CloudCastPhase.FETCHING_TURN,
                    step = CloudConnectionStep.RELAY_DETAILS,
                    statusText = CloudConnectionStep.RELAY_DETAILS.title,
                    stepFailureMessage = null,
                    activeRemotePeerId = req.srcPeerId,
                    errorMessage = null,
                    errorCode = null,
                ),
            )
        }
        // Flush held ICE candidates now that user has allowed the device.
        approved.bufferedIce.forEach { cand ->
            server.webRtcEngine.handleRemoteIce(clientId, cand.candidate, cand.sdpMid, cand.sdpMLineIndex)
        }
        server.webRtcEngine.handleCloudOffer(
            clientId = clientId,
            sdpOffer = req.sdpOffer,
            isViewerDialIn = req.isViewerDialIn,
            deviceId = req.deviceId,
            onAnswerCreated = { answerSdp, hasTurn ->
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = CloudCastPhase.CONNECTING,
                            step = CloudConnectionStep.CONNECTING,
                            turnReady = hasTurn,
                            statusText = CloudConnectionStep.CONNECTING.title,
                            relayWarning = if (hasTurn) null else CloudConnectionStep.RELAY_DETAILS.failureMessage,
                        ),
                    )
                }
                if (cloudHostClient === hostClient) {
                    hostClient.sendAnswer(req.srcPeerId, req.connectionId, answerSdp)
                }
            },
            onFailure = { err ->
                cloudSessions.remove(clientId)
                cloudDiagnostics.record(
                    step = CloudConnectionStep.CONNECTING,
                    category = "OFFER_FAIL",
                    detail = err,
                )
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = CloudCastPhase.ERROR,
                            step = CloudConnectionStep.CONNECTING,
                            statusText = CloudConnectionStep.CONNECTING.title,
                            stepFailureMessage = CloudConnectionStep.CONNECTING.failureMessage,
                            errorMessage = err,
                            errorCode = "OFFER_FAILED",
                        ),
                    )
                }
            },
        )
    }

    private fun startApprovalExpiryWatcher() {
        cloudApprovalExpiryJob?.cancel()
        cloudApprovalExpiryJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive && cloudApprovalManager.getFirstPending() != null) {
                delay(1_000L)
                val expired = cloudApprovalManager.expireTimedOut()
                if (expired.isNotEmpty()) {
                    expired.forEach { req ->
                        CloudApprovalNotifications.cancel(appContext, req.requestId)
                        cloudHostClient?.sendDeny(req.srcPeerId, req.connectionId, reason = "timeout")
                        cloudDiagnostics.record(
                            step = CloudConnectionStep.WAITING_APPROVAL,
                            category = "ALLOW_TIMEOUT",
                            detail = "Approval timed out after 60s; treated as Deny",
                        )
                    }
                    syncPendingApprovalUi()
                }
            }
        }
    }

    private fun syncPendingApprovalUi() {
        val next = cloudApprovalManager.getFirstPending()
        val uiReq = next?.let {
            PendingDeviceApprovalUi(
                requestId = it.requestId,
                remotePeerId = it.srcPeerId,
                deviceId = it.deviceId,
                deviceLabel = it.deviceLabel,
                requestedAtMs = it.requestedAtMs,
                expiresAtMs = it.expiresAtMs,
            )
        }
        val hostReady = cloudHostClient?.isOpen == true
        _uiState.update { s ->
            val keepCurrent = uiReq == null && s.cloudCast.phase != CloudCastPhase.AWAITING_APPROVAL
            s.copy(
                cloudCast = s.cloudCast.copy(
                    pendingApproval = uiReq,
                    phase = when {
                        uiReq != null -> CloudCastPhase.AWAITING_APPROVAL
                        keepCurrent -> s.cloudCast.phase
                        hostReady -> CloudCastPhase.WAITING
                        else -> CloudCastPhase.DISCONNECTED
                    },
                    step = when {
                        uiReq != null -> CloudConnectionStep.WAITING_APPROVAL
                        keepCurrent -> s.cloudCast.step
                        hostReady -> CloudConnectionStep.FINDING_DEVICE
                        else -> CloudConnectionStep.SIGNALING_SERVER
                    },
                    statusText = when {
                        uiReq != null -> "Allow this device?"
                        keepCurrent -> s.cloudCast.statusText
                        hostReady -> "Waiting for device..."
                        else -> CloudConnectionStep.SIGNALING_SERVER.title
                    },
                ),
            )
        }
    }

    fun allowPendingDevice(requestId: String) {
        CloudApprovalNotifications.cancel(appContext, requestId)
        val approved = cloudApprovalManager.approve(requestId) ?: return
        cloudDiagnostics.record(
            step = CloudConnectionStep.WAITING_APPROVAL,
            category = "ALLOW_USER",
            detail = "User allowed device (remembered=${approved.request.deviceId != null})",
        )
        val allowedSet = cloudApprovalManager.getAllowedDeviceIds()
        viewModelScope.launch(Dispatchers.IO) {
            prefs.saveAllowedCloudDevices(allowedSet)
        }
        _uiState.update { s ->
            s.copy(
                cloudCast = s.cloudCast.copy(
                    allowedDeviceCount = allowedSet.size,
                ),
            )
        }
        syncPendingApprovalUi()
        val hostClient = cloudHostClient
        if (hostClient != null) {
            proceedWithApprovedCloudOffer(hostClient, approved)
        }
    }

    fun denyPendingDevice(requestId: String) {
        CloudApprovalNotifications.cancel(appContext, requestId)
        val denied = cloudApprovalManager.deny(requestId, applyCooldown = true) ?: return
        cloudDiagnostics.record(
            step = CloudConnectionStep.WAITING_APPROVAL,
            category = "DENY_USER",
            detail = "User denied device (cooldown=${denied.deviceId != null})",
        )
        cloudHostClient?.sendDeny(denied.srcPeerId, denied.connectionId, reason = "denied")
        syncPendingApprovalUi()
        _uiState.update { s ->
            s.copy(
                cloudCast = s.cloudCast.copy(
                    step = CloudConnectionStep.WAITING_APPROVAL,
                    stepFailureMessage = CloudConnectionStep.WAITING_APPROVAL.failureMessage,
                    activeRemotePeerId = null,
                ),
            )
        }
    }

    fun forgetAllowedDevices() {
        val count = cloudApprovalManager.forgetAllAllowedDevices()
        viewModelScope.launch(Dispatchers.IO) {
            prefs.saveAllowedCloudDevices(emptySet())
        }
        cloudDiagnostics.record(
            step = CloudConnectionStep.WAITING_APPROVAL,
            category = "FORGET_ALL",
            detail = "Forgot $count allowed device(s)",
        )
        _uiState.update { s ->
            s.copy(
                statusMessage = if (count > 0) "Forgot $count allowed device(s)." else "No remembered devices to forget.",
                cloudCast = s.cloudCast.copy(allowedDeviceCount = 0),
            )
        }
    }

    fun buildCloudDiagnosticsReport(): String {
        val cc = _uiState.value.cloudCast
        return cloudDiagnostics.formatReport(
            currentStep = cc.step,
            routeLabel = cc.routeLabel,
            relayWarning = cc.relayWarning,
            errorCode = cc.errorCode,
        )
    }

    private fun scheduleCloudHostReconnect(
        preferredDigits: String? = null,
        explicitDelayMs: Long? = null,
    ) {
        if (cloudHostReconnectJob?.isActive == true) return
        val delayMs = explicitDelayMs ?: run {
            val attempt = cloudHostRetryAttempt
            cloudHostRetryAttempt = (attempt + 1).coerceAtMost(8)
            CloudReconnectPolicy.nextBackoffMs(attempt)
        }
        cloudHostReconnectJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            if (!isActive || cloudHostClient?.isOpen == true) return@launch
            val nextDigits = (preferredDigits ?: resolveStableCloudDigits())
                .filter { it.isDigit() }
                .take(6)
            if (nextDigits.length == 6) {
                connectCloudHost(nextDigits, reuseToken = persistedCloudToken.takeIf { it.isNotEmpty() })
            }
        }
    }

    fun regenerateCloudCode() {
        cloudHostReconnectJob?.cancel()
        cloudHostRetryAttempt = 0
        idTakenFirstSeenMs = 0L
        idTakenAttempt = 0
        disconnectCloudCast()
        val next = PeerJsSignalingClient.generateSixDigitCode()
        val nextToken = PeerJsSignalingClient.generateToken()
        unifiedFallbackDigits = next
        persistedCloudCode = next
        persistedCloudToken = nextToken
        viewModelScope.launch(Dispatchers.IO) {
            prefs.saveCloudPairingIdentity(next, nextToken)
        }
        connectCloudHost(next, reuseToken = nextToken)
        _uiState.update {
            it.copy(
                statusMessage = "New Pairing Code: ${PeerJsSignalingClient.formatDisplayCode(next)}",
                cloudCast = it.cloudCast.copy(codeRotatedNotice = null, idTakenNotice = null),
            )
        }
    }

    fun reconnectCloudHost() {
        cloudHostReconnectJob?.cancel()
        cloudHostRetryAttempt = 0
        val digits = resolveStableCloudDigits()
        connectCloudHost(digits, reuseToken = persistedCloudToken.takeIf { it.isNotEmpty() })
    }

    fun updateCloudTargetCode(input: String) {
        val filtered = input.filter { it.isDigit() }.take(6)
        _uiState.update { s ->
            s.copy(
                cloudCast = s.cloudCast.copy(
                    targetCodeInput = filtered,
                    errorMessage = null,
                ),
            )
        }
    }

    /**
     * Initiates a PeerJS Cloud screen + internal audio call to a remote 6-digit code.
     * Outbound calls started by the phone never require an approval prompt.
     */
    fun castToCloudCode(rawCode: String? = null): Boolean {
        val code = (rawCode ?: _uiState.value.cloudCast.targetCodeInput).trim()
        val targetPeerId = PeerJsSignalingClient.peerIdForCode(code)
        if (targetPeerId == null) {
            _uiState.update { s ->
                s.copy(
                    cloudCast = s.cloudCast.copy(
                        errorMessage = "Enter a valid 6-digit pairing code.",
                    ),
                )
            }
            return true
        }
        if (!_uiState.value.isMirroring) {
            pendingCloudTargetPeerId = targetPeerId
            _uiState.update { s ->
                s.copy(
                    cloudCast = s.cloudCast.copy(
                        phase = CloudCastPhase.CONNECTING,
                        step = CloudConnectionStep.CONNECTING,
                        statusText = "Waiting for screen capture permission...",
                        errorMessage = null,
                    ),
                )
            }
            return false
        }
        viewModelScope.launch(Dispatchers.IO) {
            dialCloudReceiver(targetPeerId)
        }
        return true
    }

    private fun dialCloudReceiver(targetPeerId: String) {
        // Outbound calls never require user approval.
        check(!cloudApprovalManager.requiresApprovalForOutbound())
        cloudCallerClient?.release()
        val senderPeerId = PeerJsSignalingClient.generateRandomClientPeerId("s")
        val connId = PeerJsSignalingClient.generateConnectionId()
        val clientId = "cloud_tx_$connId"

        cloudSessions[clientId] = CloudPeerSession(
            clientId = clientId,
            remotePeerId = targetPeerId,
            connectionId = connId,
            viaCaller = true,
        )
        _uiState.update { s ->
            s.copy(
                cloudCast = s.cloudCast.copy(
                    phase = CloudCastPhase.FETCHING_TURN,
                    step = CloudConnectionStep.RELAY_DETAILS,
                    statusText = CloudConnectionStep.RELAY_DETAILS.title,
                    activeRemotePeerId = targetPeerId,
                    errorMessage = null,
                    errorCode = null,
                ),
            )
        }

        val caller = PeerJsSignalingClient(object : PeerJsSignalingClient.Listener {
            override fun onOpen(peerId: String) {
                server.webRtcEngine.initiateCloudCall(
                    clientId = clientId,
                    onOfferCreated = { offerSdp, hasTurn ->
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = CloudCastPhase.CONNECTING,
                                    step = CloudConnectionStep.CONNECTING,
                                    turnReady = hasTurn,
                                    relayWarning = if (hasTurn) null else CloudConnectionStep.RELAY_DETAILS.failureMessage,
                                    statusText = CloudConnectionStep.CONNECTING.title,
                                ),
                            )
                        }
                        val meta = JSONObject().put("role", "sender")
                        cloudCallerClient?.sendOffer(targetPeerId, connId, offerSdp, meta)
                    },
                    onFailure = { err ->
                        cloudSessions.remove(clientId)
                        _uiState.update { s ->
                            s.copy(
                                cloudCast = s.cloudCast.copy(
                                    phase = CloudCastPhase.ERROR,
                                    step = CloudConnectionStep.CONNECTING,
                                    statusText = CloudConnectionStep.CONNECTING.title,
                                    stepFailureMessage = CloudConnectionStep.CONNECTING.failureMessage,
                                    errorMessage = err,
                                    errorCode = "CALL_FAILED",
                                ),
                            )
                        }
                    },
                )
            }

            override fun onOffer(
                srcPeerId: String,
                connectionId: String,
                mediaType: String,
                sdp: String,
                metadata: JSONObject?,
            ) = Unit

            override fun onAnswer(srcPeerId: String, connectionId: String, sdp: String) {
                if (connectionId == connId) {
                    server.webRtcEngine.handleCloudAnswer(clientId, sdp)
                }
            }

            override fun onCandidate(
                srcPeerId: String,
                connectionId: String,
                candidate: String,
                sdpMid: String,
                sdpMLineIndex: Int,
            ) {
                if (connectionId == connId) {
                    server.webRtcEngine.handleRemoteIce(clientId, candidate, sdpMid, sdpMLineIndex)
                }
            }

            override fun onPeerGone(srcPeerId: String, reason: String) {
                cloudSessions.remove(clientId)
                server.webRtcEngine.closePeer(clientId)
                val hostReady = cloudHostClient?.isOpen == true
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = if (hostReady) CloudCastPhase.WAITING else CloudCastPhase.DISCONNECTED,
                            step = if (hostReady) CloudConnectionStep.FINDING_DEVICE else CloudConnectionStep.SIGNALING_SERVER,
                            statusText = if (hostReady) "Receiver disconnected" else "Offline",
                            activeRemotePeerId = null,
                        ),
                    )
                }
            }

            override fun onError(errorType: String, message: String) {
                cloudSessions.remove(clientId)
                server.webRtcEngine.closePeer(clientId)
                val step = if (errorType == "PEER-UNAVAILABLE") {
                    CloudConnectionStep.FINDING_DEVICE
                } else {
                    CloudConnectionStep.SIGNALING_SERVER
                }
                _uiState.update { s ->
                    s.copy(
                        cloudCast = s.cloudCast.copy(
                            phase = CloudCastPhase.ERROR,
                            step = step,
                            statusText = step.title,
                            stepFailureMessage = step.failureMessage,
                            errorMessage = message,
                            errorCode = errorType,
                            activeRemotePeerId = null,
                        ),
                    )
                }
            }

            override fun onDisconnected(code: Int, reason: String) {
                cloudSessions.remove(clientId)
            }
        })
        cloudCallerClient = caller
        caller.connect(senderPeerId)
    }

    fun disconnectCloudCast() {
        cloudApprovalManager.getPendingRequests().forEach { req ->
            CloudApprovalNotifications.cancel(appContext, req.requestId)
        }
        cloudApprovalManager.clearPending()
        val snapshot = cloudSessions.values.toList()
        cloudSessions.clear()
        snapshot.forEach { s ->
            val client = if (s.viaCaller) cloudCallerClient else cloudHostClient
            client?.sendLeave(s.remotePeerId, s.connectionId)
        }
        server.webRtcEngine.closeAllPeers(cloudOnly = true)
        cloudCallerClient?.release()
        cloudCallerClient = null
        pendingCloudTargetPeerId = null
        _incomingRemoteVideoTrack.value = null
        val hostReady = cloudHostClient?.isOpen == true
        _uiState.update { s ->
            s.copy(
                cloudCast = s.cloudCast.copy(
                    phase = if (hostReady) CloudCastPhase.WAITING else CloudCastPhase.DISCONNECTED,
                    step = if (hostReady) CloudConnectionStep.FINDING_DEVICE else CloudConnectionStep.SIGNALING_SERVER,
                    statusText = if (hostReady) "Waiting for device..." else CloudConnectionStep.SIGNALING_SERVER.title,
                    stepFailureMessage = null,
                    routeLabel = "Standby",
                    activeRemotePeerId = null,
                    incomingStreamActive = false,
                    pendingApproval = null,
                    errorMessage = null,
                    errorCode = null,
                ),
            )
        }
    }

    // --- Castor Extractor & Smart Link Cast Controls ---

    fun updateUrlInput(value: String) {
        linkCastJob?.cancel()
        _uiState.update {
            it.copy(
                urlInput = value,
                extractionError = null,
                linkCast = LinkCastUiState(),
            )
        }
    }

    fun handleSharedText(rawText: String?) {
        val url = com.example.util.SharedUrlParser.extractFirstHttpUrl(rawText) ?: return
        setMode(AppMode.CAST)
        setCastSourceTab(CastSourceTab.URL)
        castPastedLink(url)
    }

    /**
     * Smart "Paste a link" router:
     * - YouTube links -> official embedded player (no yt-dlp)
     * - Direct video/audio/image -> existing playback path unchanged
     * - Other web pages -> pre-flight framing check, iframe on TV or Screen Mirroring offer
     */
    fun castPastedLink(overrideUrl: String? = null) {
        val raw = (overrideUrl ?: _uiState.value.urlInput).trim()
        linkCastJob?.cancel()
        extractJob?.cancel()
        activeHarvestDeferred?.complete(null)
        activeHarvestDeferred = null

        val tel = _uiState.value.telemetry
        val classified = LinkCastHelper.classifyLink(
            rawInput = raw,
            localIp = tel.localIp,
            serverPort = tel.serverPort,
        )
        if (classified.kind == LinkRouteKind.INVALID) {
            _uiState.update {
                it.copy(
                    urlInput = raw,
                    extractionError = classified.errorReason ?: "Enter a valid http or https link.",
                    linkCast = LinkCastUiState(),
                )
            }
            return
        }

        val normalized = classified.normalizedUrl
        _uiState.update {
            it.copy(
                urlInput = normalized,
                extractionError = null,
                linkCast = LinkCastUiState(targetUrl = normalized),
            )
        }

        val selected = _uiState.value.devices.firstOrNull { it.id == _uiState.value.selectedDeviceId }
        val isBrowserWatch = selected == null || selected.type == ReceiverType.BROWSER_WATCH

        when (classified.kind) {
            LinkRouteKind.YOUTUBE -> {
                if (!isBrowserWatch) {
                    _uiState.update {
                        it.copy(
                            linkCast = LinkCastUiState(
                                phase = LinkCastPhase.DLNA_UNSUPPORTED,
                                targetUrl = normalized,
                                message = "YouTube player embeds need the browser receiver (/watch). Switch receiver to /watch to cast.",
                            ),
                        )
                    }
                    return
                }
                val yt = classified.youtube ?: return
                startYouTubeCast(normalized, classified.displayTitle, yt)
            }

            LinkRouteKind.DIRECT_VIDEO -> {
                castDirectVideoLink(normalized)
            }

            LinkRouteKind.DIRECT_AUDIO -> {
                castDirectAudioOrImageLink(
                    url = normalized,
                    title = classified.displayTitle,
                    kind = CastMediaKind.AUDIO,
                    mimeType = LinkCastHelper.guessMimeTypeForDirectUrl(normalized, LinkRouteKind.DIRECT_AUDIO),
                )
            }

            LinkRouteKind.DIRECT_IMAGE -> {
                castDirectAudioOrImageLink(
                    url = normalized,
                    title = classified.displayTitle,
                    kind = CastMediaKind.IMAGE,
                    mimeType = LinkCastHelper.guessMimeTypeForDirectUrl(normalized, LinkRouteKind.DIRECT_IMAGE),
                )
            }

            LinkRouteKind.WEB_PAGE -> {
                if (!isBrowserWatch) {
                    _uiState.update {
                        it.copy(
                            linkCast = LinkCastUiState(
                                phase = LinkCastPhase.DLNA_UNSUPPORTED,
                                targetUrl = normalized,
                                message = "Web pages need the browser receiver (/watch). Switch receiver to /watch to cast.",
                            ),
                        )
                    }
                    return
                }
                linkCastJob = viewModelScope.launch {
                    refreshNetworkIp()
                    val t = _uiState.value.telemetry
                    _uiState.update {
                        it.copy(
                            linkCast = LinkCastUiState(
                                phase = LinkCastPhase.CHECKING,
                                targetUrl = normalized,
                                message = "Checking if this site can be shown inside LanCast…",
                                isHttpTarget = normalized.startsWith("http://", ignoreCase = true),
                            ),
                        )
                    }
                    val check = FrameCheckHelper.checkPageFraming(
                        targetUrl = normalized,
                        receiverOrigin = t.baseUrl,
                        localIp = t.localIp,
                        serverPort = t.serverPort,
                    )
                    when (check.verdict) {
                        FramingVerdict.ALLOWED -> {
                            startWebPageCast(
                                url = check.finalUrl,
                                title = classified.displayTitle,
                                isHttpTarget = check.isHttpTarget,
                            )
                        }
                        FramingVerdict.BLOCKED -> {
                            _uiState.update {
                                it.copy(
                                    linkCast = LinkCastUiState(
                                        phase = LinkCastPhase.FRAMING_BLOCKED,
                                        targetUrl = check.finalUrl,
                                        message = "This site can't be shown inside LanCast. Use Screen Mirroring instead.",
                                        isHttpTarget = check.isHttpTarget,
                                    ),
                                )
                            }
                        }
                        FramingVerdict.CHECK_FAILED -> {
                            _uiState.update {
                                it.copy(
                                    linkCast = LinkCastUiState(
                                        phase = LinkCastPhase.CHECK_FAILED,
                                        targetUrl = check.finalUrl,
                                        message = check.reason ?: "Could not check whether this page allows embedding.",
                                        isHttpTarget = check.isHttpTarget,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            LinkRouteKind.INVALID -> Unit
        }
    }

    fun switchToWatchAndCastLink() {
        selectDevice("browser_watch")
        val target = _uiState.value.linkCast.targetUrl.ifBlank { _uiState.value.urlInput }
        if (target.isNotBlank()) {
            castPastedLink(target)
        }
    }

    fun tryCastWebPageAnyway() {
        val raw = _uiState.value.linkCast.targetUrl.ifBlank { _uiState.value.urlInput }.trim()
        val tel = _uiState.value.telemetry
        val classified = LinkCastHelper.classifyLink(raw, tel.localIp, tel.serverPort)
        if (classified.kind == LinkRouteKind.INVALID) {
            _uiState.update { it.copy(extractionError = classified.errorReason ?: "Enter a valid http or https link.") }
            return
        }
        if (classified.kind == LinkRouteKind.YOUTUBE && classified.youtube != null) {
            startYouTubeCast(classified.normalizedUrl, classified.displayTitle, classified.youtube)
        } else {
            startWebPageCast(
                url = classified.normalizedUrl,
                title = classified.displayTitle,
                isHttpTarget = classified.normalizedUrl.startsWith("http://", ignoreCase = true),
            )
        }
    }

    fun reloadWebPage() {
        val pb = _uiState.value.castPlayback
        if (!pb.isActive || pb.activeMediaKind != CastMediaKind.WEBPAGE) return
        server.sendWatchCommand("reload")
        _uiState.update { it.copy(statusMessage = "Reloaded page on TV.") }
    }

    /**
     * Queues [rawUrl] to open in the phone's browser once MediaProjection starts (or opens it
     * immediately if already mirroring). Returns true if already mirroring, false if caller
     * must request MediaProjection permission first.
     */
    fun prepareMirrorWithLink(rawUrl: String? = null): Boolean {
        val raw = (rawUrl ?: _uiState.value.linkCast.targetUrl.ifBlank { _uiState.value.urlInput }).trim()
        val normalized = LinkCastHelper.normalizeHttpUrl(raw).getOrNull()
        pendingMirrorLaunchUrl = normalized
        if (_uiState.value.isMirroring) {
            val ready = pendingMirrorLaunchUrl
            pendingMirrorLaunchUrl = null
            if (!ready.isNullOrBlank()) {
                _openExternalUrlEvents.tryEmit(ready)
            }
            return true
        }
        return false
    }

    fun cancelPendingMirrorLaunch() {
        pendingMirrorLaunchUrl = null
    }

    private fun startYouTubeCast(url: String, title: String, yt: YouTubeLinkInfo) {
        refreshNetworkIp()
        if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
        dlnaCastJob?.cancel()
        dlnaPollJob?.cancel()
        slideshowJob?.cancel()
        viewModelScope.launch { prefs.pushRecentUrl(url) }
        recordHistoryItem(title = title, urlOrMediaId = url, kind = CastMediaKind.YOUTUBE)
        val vid = yt.videoId.orEmpty()
        val pid = yt.playlistId.orEmpty()
        server.updateCastState(
            active = true,
            title = title,
            streamUrl = yt.canonicalUrl,
            status = StreamStatus.CASTING,
            directUrl = yt.canonicalUrl,
            mediaKind = CastMediaKind.YOUTUBE.name,
            youtubeVideoId = vid,
            youtubePlaylistId = pid,
            youtubeStartSec = yt.startSeconds,
        )
        _uiState.update { s ->
            s.copy(
                extractedMedia = null,
                status = StreamStatus.CASTING,
                linkCast = LinkCastUiState(targetUrl = url),
                castPlayback = CastPlaybackState(
                    targetDeviceId = "browser_watch",
                    targetDeviceName = "Smart TV Browser (/watch)",
                    isActive = true,
                    isPlaying = true,
                    volume = s.castPlayback.volume,
                    isMuted = s.castPlayback.isMuted,
                    activeTitle = title,
                    activeStreamUrl = yt.canonicalUrl,
                    directStreamUrl = yt.canonicalUrl,
                    activeMediaKind = CastMediaKind.YOUTUBE,
                    youtubeVideoId = vid,
                    youtubePlaylistId = pid,
                    youtubeStartSeconds = yt.startSeconds,
                ),
                statusMessage = "Sent YouTube link to /watch (${s.telemetry.watchUrl})",
            )
        }
    }

    private fun startWebPageCast(url: String, title: String, isHttpTarget: Boolean) {
        refreshNetworkIp()
        if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
        dlnaCastJob?.cancel()
        dlnaPollJob?.cancel()
        slideshowJob?.cancel()
        viewModelScope.launch { prefs.pushRecentUrl(url) }
        recordHistoryItem(title = title, urlOrMediaId = url, kind = CastMediaKind.WEBPAGE)
        val nonce = System.currentTimeMillis()
        server.updateCastState(
            active = true,
            title = title,
            streamUrl = url,
            status = StreamStatus.CASTING,
            directUrl = url,
            mediaKind = CastMediaKind.WEBPAGE.name,
            webReloadNonce = nonce,
        )
        _uiState.update { s ->
            s.copy(
                extractedMedia = null,
                status = StreamStatus.CASTING,
                linkCast = LinkCastUiState(
                    phase = LinkCastPhase.IDLE,
                    targetUrl = url,
                    isHttpTarget = isHttpTarget,
                ),
                castPlayback = CastPlaybackState(
                    targetDeviceId = "browser_watch",
                    targetDeviceName = "Smart TV Browser (/watch)",
                    isActive = true,
                    isPlaying = true,
                    volume = s.castPlayback.volume,
                    isMuted = s.castPlayback.isMuted,
                    activeTitle = title,
                    activeStreamUrl = url,
                    directStreamUrl = url,
                    activeMediaKind = CastMediaKind.WEBPAGE,
                ),
                statusMessage = "Showing webpage on /watch (${s.telemetry.watchUrl})",
            )
        }
    }

    private fun castDirectVideoLink(url: String) {
        linkCastJob = viewModelScope.launch {
            refreshNetworkIp()
            _uiState.update {
                it.copy(
                    linkCast = LinkCastUiState(
                        phase = LinkCastPhase.CHECKING,
                        targetUrl = url,
                        message = "Preparing direct stream…",
                    ),
                )
            }
            val baseUrl = _uiState.value.telemetry.baseUrl
            val res = extractor.extract(
                rawInput = url,
                localBaseUrl = baseUrl,
                forceRefresh = false,
                browserContext = null,
            )
            res.fold(
                onSuccess = { media ->
                    prefs.pushRecentUrl(url)
                    recordHistoryItem(title = media.title, urlOrMediaId = url, kind = CastMediaKind.VIDEO, thumbnailUrl = media.thumbnailUrl.orEmpty())
                    _uiState.update { it.copy(linkCast = LinkCastUiState(targetUrl = url)) }
                    castMediaToSelected(media, forceWatch = false)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            linkCast = LinkCastUiState(),
                            extractionError = err.message ?: "Could not open direct video link.",
                        )
                    }
                },
            )
        }
    }

    private fun castDirectAudioOrImageLink(
        url: String,
        title: String,
        kind: CastMediaKind,
        mimeType: String,
    ) {
        refreshNetworkIp()
        viewModelScope.launch { prefs.pushRecentUrl(url) }
        recordHistoryItem(title = title, urlOrMediaId = url, kind = kind)
        val target = _uiState.value.devices.firstOrNull { it.id == _uiState.value.selectedDeviceId }
        if (target == null || target.type == ReceiverType.BROWSER_WATCH ||
            (target.type == ReceiverType.MANUAL_IP && target.avTransportUrl == null)
        ) {
            if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
            dlnaCastJob?.cancel()
            dlnaPollJob?.cancel()
            slideshowJob?.cancel()
            server.updateCastState(
                active = true,
                title = title,
                streamUrl = url,
                status = StreamStatus.CASTING,
                directUrl = url,
                mediaKind = kind.name,
            )
            _uiState.update { s ->
                s.copy(
                    extractedMedia = null,
                    status = StreamStatus.CASTING,
                    linkCast = LinkCastUiState(targetUrl = url),
                    castPlayback = CastPlaybackState(
                        targetDeviceId = "browser_watch",
                        targetDeviceName = "Smart TV Browser (/watch)",
                        isActive = true,
                        isPlaying = true,
                        volume = s.castPlayback.volume,
                        isMuted = s.castPlayback.isMuted,
                        activeTitle = title,
                        activeStreamUrl = url,
                        directStreamUrl = url,
                        activeMediaKind = kind,
                    ),
                    statusMessage = "Casting ${kind.label.lowercase()} to /watch",
                )
            }
            return
        }

        server.allowExplicitCastUrl(url)
        val dlnaDirectUrl = appendPinTokenIfNeeded(
            url,
            url.contains("/api/proxy") || url.contains("/api/local/") || url.contains("/api/slides/"),
        )
        dlnaCastJob?.cancel()
        dlnaCastJob = viewModelScope.launch {
            val res = dlna.castToDlnaDevice(
                device = target,
                streamUrl = dlnaDirectUrl,
                title = title,
                contentType = mimeType,
            )
            res.fold(
                onSuccess = {
                    _uiState.update { s ->
                        s.copy(
                            extractedMedia = null,
                            status = StreamStatus.CASTING,
                            linkCast = LinkCastUiState(targetUrl = url),
                            castPlayback = CastPlaybackState(
                                targetDeviceId = target.id,
                                targetDeviceName = target.name,
                                isActive = true,
                                isPlaying = true,
                                volume = s.castPlayback.volume,
                                activeTitle = title,
                                activeStreamUrl = url,
                                directStreamUrl = url,
                                activeMediaKind = kind,
                            ),
                            statusMessage = "Casting \"$title\" to ${target.name}",
                        )
                    }
                    startDlnaPolling(target)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            linkCast = LinkCastUiState(),
                            extractionError = err.message ?: "Failed to cast to ${target.name}",
                        )
                    }
                },
            )
        }
    }

    fun extractStream(overrideUrl: String? = null, skipBrowserCookies: Boolean = false) {
        linkCastJob?.cancel()
        _uiState.update { it.copy(linkCast = LinkCastUiState()) }
        val target = (overrideUrl ?: _uiState.value.urlInput).trim()
        if (target.isEmpty()) {
            _uiState.update { it.copy(extractionError = "Paste a webpage URL or direct .mp4 / .m3u8 link.") }
            return
        }
        val reqSeq = ++extractRequestSeq
        extractJob?.cancel()
        activeHarvestDeferred?.complete(null)
        val harvestDeferred = CompletableDeferred<WebViewHarvestPayload?>()
        activeHarvestDeferred = harvestDeferred
        activeHarvestNonce = reqSeq

        val normalizedWebUrl = extractor.normalizeInputUrl(target)
        val isDirect = extractor.isDirectMediaInput(target)
        val forceRefresh = skipBrowserCookies || (overrideUrl != null) || (
            _uiState.value.extractedMedia?.sourceUrl.equals(target, ignoreCase = false)
            )

        extractJob = viewModelScope.launch {
            refreshNetworkIp()
            _uiState.update {
                it.copy(
                    urlInput = target,
                    isExtracting = true,
                    extractionError = null,
                    extractionOverlayVisible = !skipBrowserCookies,
                    extractionNonce = reqSeq,
                    extractionTargetUrl = normalizedWebUrl,
                    extractionStageText = when {
                        skipBrowserCookies -> "Retrying without cookies via yt-dlp…"
                        isDirect -> "Verifying direct stream…"
                        else -> "Opening desktop page & pressing play…"
                    },
                    extractionIsDirectUrl = isDirect,
                    extractionCompleted = false,
                    extractionCookieCount = 0,
                    extractionHitsCount = 0,
                    status = if (it.isMirroring) StreamStatus.LIVE else StreamStatus.EXTRACTING,
                )
            }

            val harvest = if (skipBrowserCookies) {
                null
            } else {
                withTimeoutOrNull(12_000L) { harvestDeferred.await() }
            }
            if (reqSeq != extractRequestSeq) return@launch

            val cookieCount = WebViewCookieHarvester.countCookies(harvest?.cookieHeader)
            val hitsCount = if (harvest != null) {
                (harvest.scriptResult.candidates.map { it.url } + harvest.networkCandidates.map { it.url })
                    .distinct()
                    .size
            } else {
                0
            }

            _uiState.update {
                it.copy(
                    extractionCookieCount = cookieCount,
                    extractionHitsCount = hitsCount,
                    extractionStageText = when {
                        skipBrowserCookies ->
                            "Resolving via cookieless yt-dlp…"
                        cookieCount > 0 && hitsCount > 0 ->
                            "$cookieCount cookies & $hitsCount hits captured — resolving HD stream…"
                        cookieCount > 0 ->
                            "$cookieCount cookies captured — resolving clean HD stream…"
                        hitsCount > 0 ->
                            "$hitsCount stream hits captured (cookieless) — resolving…"
                        else ->
                            "No cookies captured — resolving via cookieless yt-dlp…"
                    },
                )
            }

            val tempCookieFile = harvest?.netscapeCookiesContent?.takeIf { it.isNotBlank() }?.let { content ->
                WebViewCookieHarvester.writeTempNetscapeCookieFile(appContext.cacheDir, content, reqSeq)
            }

            val result = try {
                val browserCtx = if (harvest != null) {
                    BrowserExtractionContext(
                        cookiesFilePath = tempCookieFile?.absolutePath,
                        cookieHeader = harvest.cookieHeader,
                        userAgent = harvest.userAgent,
                        refererUrl = harvest.finalPageUrl.ifBlank { normalizedWebUrl },
                        capturedTitle = harvest.scriptResult.title,
                        capturedThumbnail = harvest.scriptResult.thumbnailUrl,
                        scriptCandidates = harvest.scriptResult.candidates,
                        networkCandidates = harvest.networkCandidates,
                    )
                } else {
                    null
                }
                val baseUrl = _uiState.value.telemetry.baseUrl
                server.allowExplicitCastUrl(target)
                extractor.extract(
                    rawInput = target,
                    localBaseUrl = baseUrl,
                    forceRefresh = forceRefresh,
                    browserContext = browserCtx,
                )
            } finally {
                runCatching { tempCookieFile?.delete() }
            }

            if (reqSeq != extractRequestSeq) return@launch
            result.fold(
                onSuccess = { media ->
                    val topLabel = media.candidates.firstOrNull()?.label ?: media.format
                    DiagnosticLogger.logApp(
                        "INFO",
                        "EXTRACT",
                        "OK format=${media.format} top=$topLabel hls=${media.isHls} proxy=${media.useProxy} candidates=${media.candidates.size} title=${media.title.take(60)} url=${media.streamUrl.take(120)}",
                    )
                    prefs.pushRecentUrl(target)
                    recordHistoryItem(title = media.title, urlOrMediaId = target, kind = CastMediaKind.VIDEO, thumbnailUrl = media.thumbnailUrl.orEmpty())
                    _uiState.update { s ->
                        s.copy(
                            isExtracting = false,
                            extractedMedia = media,
                            extractionError = null,
                            extractionCompleted = true,
                            extractionOverlayVisible = !skipBrowserCookies,
                            extractionStageText = "Extracted $topLabel — starting ${s.castStreamMode.label}…",
                            status = when {
                                s.isMirroring -> StreamStatus.LIVE
                                s.castPlayback.isActive -> StreamStatus.CASTING
                                else -> StreamStatus.READY
                            },
                            statusMessage = "Extracted $topLabel" +
                                if (media.backupCount > 0) " (${media.backupCount} backup${if (media.backupCount == 1) "" else "s"})." else ".",
                        )
                    }
                },
                onFailure = { err ->
                    DiagnosticLogger.logApp("ERROR", "EXTRACT", "FAIL url=${target.take(120)} err=${err.message}")
                    _uiState.update { s ->
                        s.copy(
                            isExtracting = false,
                            extractionOverlayVisible = false,
                            extractionCompleted = false,
                            extractionError = err.message ?: "Unable to extract stream from URL.",
                            status = if (s.isMirroring) StreamStatus.LIVE else StreamStatus.IDLE,
                        )
                    }
                },
            )
        }
    }

    fun submitWebViewHarvest(nonce: Long, payload: WebViewHarvestPayload) {
        if (nonce != activeHarvestNonce) return
        activeHarvestDeferred?.complete(payload)
    }

    fun updateExtractionStage(stageText: String) {
        _uiState.update { s ->
            if (s.extractionOverlayVisible && !s.extractionCompleted) {
                s.copy(extractionStageText = stageText)
            } else {
                s
            }
        }
    }

    fun cancelExtraction() {
        val current = _uiState.value
        if (current.extractionCompleted) {
            dismissExtractionOverlayOnly()
            return
        }
        extractRequestSeq++
        extractJob?.cancel()
        activeHarvestDeferred?.complete(null)
        activeHarvestDeferred = null
        _uiState.update { s ->
            s.copy(
                isExtracting = false,
                extractionOverlayVisible = false,
                extractionCompleted = false,
                extractionCookieCount = 0,
                extractionHitsCount = 0,
                extractionStageText = "",
                status = when {
                    s.isMirroring -> StreamStatus.LIVE
                    s.castPlayback.isActive -> StreamStatus.CASTING
                    s.extractedMedia != null -> StreamStatus.READY
                    else -> StreamStatus.IDLE
                },
                statusMessage = "Extraction cancelled.",
            )
        }
    }

    fun dismissExtractionOverlayOnly() {
        _uiState.update {
            it.copy(
                extractionOverlayVisible = false,
                extractionCompleted = false,
                extractionCookieCount = 0,
                extractionHitsCount = 0,
            )
        }
    }

    fun playExtractedInMode(mode: CastStreamMode) {
        val media = _uiState.value.extractedMedia ?: run {
            dismissExtractionOverlayOnly()
            return
        }
        setCastStreamMode(mode)
        _uiState.update {
            it.copy(
                extractionOverlayVisible = false,
                extractionCompleted = false,
            )
        }
        castMediaToSelected(media, forceWatch = false)
    }

    fun selectCandidate(candidate: StreamCandidate) {
        val current = _uiState.value.extractedMedia ?: return
        val baseUrl = _uiState.value.telemetry.baseUrl
        val ref = candidate.refererUrl
        val ua = candidate.userAgent
        val hdrs = candidate.httpHeaders
        val audUrl = candidate.audioUrl
        val audHdrs = candidate.audioHeaders.ifEmpty { hdrs }
        val audRef = com.example.castor.ProxyHeaderStore.headerIgnoreCase(audHdrs, "Referer")
        val audUa = com.example.castor.ProxyHeaderStore.headerIgnoreCase(audHdrs, "User-Agent") ?: ua
        val audProxy = if (!audUrl.isNullOrBlank()) {
            extractor.buildProxyUrl(baseUrl, audUrl, audRef, audUa, audHdrs)
        } else null
        _uiState.update { s ->
            s.copy(
                extractedMedia = current.copy(
                    streamUrl = candidate.url,
                    proxyUrl = extractor.buildProxyUrl(baseUrl, candidate.url, ref, ua, hdrs),
                    format = candidate.format,
                    isHls = candidate.isHls,
                    refererUrl = ref,
                    userAgent = ua,
                    httpHeaders = hdrs,
                    audioUrl = audUrl,
                    audioProxyUrl = audProxy,
                    audioHeaders = audHdrs,
                    contentType = YouTubeClientHeaders.mimeTypeForFormat(candidate.format, candidate.isHls),
                ),
            )
        }
    }

    fun toggleYtDlpAutoUpdate() {
        val next = !_uiState.value.ytDlpAutoUpdate
        _uiState.update { it.copy(ytDlpAutoUpdate = next) }
        viewModelScope.launch { prefs.saveYtDlpAutoUpdate(next) }
    }

    fun checkYtDlpUpdateNow() {
        if (_uiState.value.ytDlpUpdating) return
        viewModelScope.launch { runYtDlpUpdate(manual = true) }
    }

    private suspend fun runYtDlpUpdate(manual: Boolean) {
        if (_uiState.value.ytDlpUpdating) return
        _uiState.update { it.copy(ytDlpUpdating = true) }
        if (manual) _uiState.update { it.copy(statusMessage = "Checking for yt-dlp update…") }
        val res = extractor.updateYtDlpEngine(isBackground = !manual)
        val nowMs = System.currentTimeMillis()
        if (res.success) {
            prefs.saveYtDlpUpdateMeta(nowMs, res.version)
            _uiState.update {
                it.copy(
                    ytDlpUpdating = false,
                    ytDlpVersion = res.version,
                    ytDlpLastUpdateMs = nowMs,
                    statusMessage = if (manual || res.updated) res.message else it.statusMessage,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    ytDlpUpdating = false,
                    ytDlpVersion = res.version.ifBlank { it.ytDlpVersion },
                    statusMessage = if (manual) res.message else it.statusMessage,
                )
            }
        }
    }

    fun toggleProxyMode() {
        val current = _uiState.value.extractedMedia ?: return
        val baseUrl = _uiState.value.telemetry.baseUrl
        val freshProxy = extractor.buildProxyUrl(baseUrl, current.streamUrl, current.refererUrl, current.userAgent, current.httpHeaders)
        val freshAudioProxy = buildAudioProxyUrl(baseUrl, current)
        _uiState.update {
            it.copy(
                extractedMedia = current.copy(
                    proxyUrl = freshProxy,
                    audioProxyUrl = freshAudioProxy,
                    useProxy = !current.useProxy,
                ),
            )
        }
    }

    fun clearExtractedMedia() {
        _uiState.update { it.copy(extractedMedia = null, extractionError = null) }
    }

    // --- Device Scanner & Casting Controls ---

    fun scanLanDevices() {
        if (_uiState.value.isScanningDevices) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningDevices = true) }
            val found = dlna.scanLanDevices(timeoutMs = 3500)
            discoveredDlnaDevices = found
            refreshDevicesList()
            _uiState.update {
                it.copy(
                    isScanningDevices = false,
                    statusMessage = if (found.isEmpty()) {
                        "No DLNA TVs responded. Add a TV IP manually or cast to /watch."
                    } else {
                        "Found ${found.size} DLNA receiver${if (found.size == 1) "" else "s"} on Wi-Fi."
                    },
                )
            }
        }
    }

    fun addManualTv(name: String, ip: String, port: Int) {
        if (!NetworkUtils.isValidIpOrHost(ip)) {
            _uiState.update { it.copy(statusMessage = "Enter a valid IPv4 address (e.g. 192.168.1.45).") }
            return
        }
        viewModelScope.launch {
            prefs.addManualDevice(name, ip, port)
            val newId = "manual_${ip.trim()}_$port"
            _uiState.update { it.copy(selectedDeviceId = newId, showManualTvDialog = false, statusMessage = "Added $name ($ip:$port).") }
            refreshDevicesList()
        }
    }

    fun removeManualTv(device: ReceiverDevice) {
        if (device.type != ReceiverType.MANUAL_IP) return
        viewModelScope.launch {
            prefs.removeManualDevice(device.ip, device.port)
            if (_uiState.value.selectedDeviceId == device.id) {
                _uiState.update { it.copy(selectedDeviceId = "browser_watch") }
            }
        }
    }

    fun selectDevice(deviceId: String) {
        _uiState.update { it.copy(selectedDeviceId = deviceId) }
        refreshDevicesList()
    }

    private fun refreshDevicesList() {
        val tel = _uiState.value.telemetry
        val selectedId = _uiState.value.selectedDeviceId
        val browserWatch = ReceiverDevice(
            id = "browser_watch",
            name = "Smart TV Browser (/watch)",
            ip = tel.localIp,
            port = tel.serverPort,
            type = ReceiverType.BROWSER_WATCH,
            manufacturer = "Built-in LanCast",
            model = "Web Receiver",
            isOnline = tel.serverRunning,
        )
        val all = (listOf(browserWatch) + discoveredDlnaDevices + savedManualDevices).map {
            it.copy(isSelected = it.id == selectedId)
        }
        _uiState.update { it.copy(devices = all) }
    }

    fun routeToWatchReceiver() {
        selectDevice("browser_watch")
        val media = _uiState.value.extractedMedia ?: return
        castMediaToSelected(media, forceWatch = true)
    }

    fun castCurrentMedia() {
        val media = _uiState.value.extractedMedia ?: run {
            _uiState.update { it.copy(statusMessage = "Extract a video stream first.") }
            return
        }
        castMediaToSelected(media, forceWatch = false)
    }

    private fun castMediaToSelected(media: ExtractedMedia, forceWatch: Boolean) {
        refreshNetworkIp()
        val targetId = if (forceWatch) "browser_watch" else _uiState.value.selectedDeviceId
        val target = _uiState.value.devices.firstOrNull { it.id == targetId } ?: return
        val baseUrl = _uiState.value.telemetry.baseUrl

        // DLNA TVs only accept one URI via SetAVTransportURI and cannot sync a separate audio element.
        // Auto-select the highest-ranked single-URL muxed/HLS stream when targeting DLNA TVs.
        val resolvedMedia = if (target.type != ReceiverType.BROWSER_WATCH && !media.audioUrl.isNullOrBlank()) {
            val muxedCand = media.candidates.firstOrNull { !it.failed && it.audioUrl.isNullOrBlank() && it.hasAudio }
            if (muxedCand != null) {
                DiagnosticLogger.logApp("INFO", "DLNA", "Split A/V unsupported by UPnP TV; auto-selecting single-URL source: ${muxedCand.label}")
                media.copy(
                    streamUrl = muxedCand.url,
                    format = muxedCand.format,
                    isHls = muxedCand.isHls,
                    refererUrl = muxedCand.refererUrl,
                    userAgent = muxedCand.userAgent,
                    httpHeaders = muxedCand.httpHeaders,
                    audioUrl = null,
                    audioProxyUrl = null,
                    audioHeaders = emptyMap(),
                    contentType = YouTubeClientHeaders.mimeTypeForFormat(muxedCand.format, muxedCand.isHls),
                )
            } else media
        } else media

        val freshProxy = extractor.buildProxyUrl(
            localBaseUrl = baseUrl,
            targetUrl = resolvedMedia.streamUrl,
            refererUrl = resolvedMedia.refererUrl,
            userAgent = resolvedMedia.userAgent,
            httpHeaders = resolvedMedia.httpHeaders,
        )
        val freshAudioProxy = buildAudioProxyUrl(baseUrl, resolvedMedia)
        val syncedMedia = resolvedMedia.copy(proxyUrl = freshProxy, audioProxyUrl = freshAudioProxy)
        val streamUrl = syncedMedia.effectiveUrl
        val loopbackUrl = buildLocalLoopbackUrl(syncedMedia)
        val audioUrl = syncedMedia.effectiveAudioUrl.orEmpty()
        val loopbackAudioUrl = buildLocalLoopbackAudioUrl(syncedMedia)
        val directAudioUrl = syncedMedia.audioUrl.orEmpty()

        if (target.type == ReceiverType.BROWSER_WATCH) {
            if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
            DiagnosticLogger.logApp(
                "INFO",
                "CAST",
                "Cast -> /watch mode=${_uiState.value.castStreamMode.name} format=${syncedMedia.format} pairedAudio=${audioUrl.isNotBlank()} proxy=${syncedMedia.useProxy} url=${streamUrl.take(120)}",
            )
            server.updateCastState(
                active = true,
                title = syncedMedia.title,
                streamUrl = streamUrl,
                status = StreamStatus.CASTING,
                directUrl = syncedMedia.streamUrl,
                isHls = syncedMedia.isHls,
                audioUrl = audioUrl,
                directAudioUrl = directAudioUrl,
            )
            val subPrefs = _uiState.value.subtitlePrefs
            val initialSub = if (subPrefs.enabled) syncedMedia.subtitles.firstOrNull() else null
            server.updateCastSubtitle(
                url = initialSub?.url.orEmpty(),
                label = initialSub?.label.orEmpty(),
                enabled = subPrefs.enabled && initialSub != null,
                scale = subPrefs.size.scale,
            )
            dlnaPollJob?.cancel()
            _uiState.update { s ->
                s.copy(
                    extractedMedia = syncedMedia,
                    status = StreamStatus.CASTING,
                    castPlayback = CastPlaybackState(
                        targetDeviceId = target.id,
                        targetDeviceName = target.name,
                        isActive = true,
                        isPlaying = true,
                        volume = s.castPlayback.volume,
                        activeTitle = syncedMedia.title,
                        activeStreamUrl = streamUrl,
                        localPlayerUrl = loopbackUrl,
                        directStreamUrl = syncedMedia.streamUrl,
                        activeAudioUrl = audioUrl,
                        localAudioUrl = loopbackAudioUrl,
                        directAudioUrl = directAudioUrl,
                        subtitleUrl = initialSub?.url.orEmpty(),
                        subtitleLabel = initialSub?.label.orEmpty(),
                        subtitleEnabled = subPrefs.enabled && initialSub != null,
                        subtitleScale = subPrefs.size.scale,
                        availableSubtitles = syncedMedia.subtitles,
                    ),
                    statusMessage = "Streaming to /watch (${s.telemetry.watchUrl})",
                )
            }
            return
        }

        if (target.type == ReceiverType.MANUAL_IP && target.avTransportUrl == null) {
            _uiState.update {
                it.copy(
                    statusMessage = "${target.name} has no UPnP endpoint. Routing stream to /watch.",
                )
            }
            castMediaToSelected(media, forceWatch = true)
            return
        }

        val dlnaStreamUrl = appendPinTokenIfNeeded(streamUrl, syncedMedia.useProxy || streamUrl.contains("/api/local/"))
        dlnaCastJob?.cancel()
        dlnaCastJob = viewModelScope.launch {
            val res = dlna.castToDlnaDevice(
                device = target,
                streamUrl = dlnaStreamUrl,
                title = syncedMedia.title,
                contentType = syncedMedia.contentType,
            )
            res.fold(
                onSuccess = {
                    DiagnosticLogger.logApp("INFO", "DLNA", "OK target=${target.name} (${target.ip}) url=${streamUrl.take(120)}")
                    _uiState.update { s ->
                        s.copy(
                            extractedMedia = syncedMedia,
                            status = StreamStatus.CASTING,
                            castPlayback = CastPlaybackState(
                                targetDeviceId = target.id,
                                targetDeviceName = target.name,
                                isActive = true,
                                isPlaying = true,
                                volume = s.castPlayback.volume,
                                activeTitle = syncedMedia.title,
                                activeStreamUrl = streamUrl,
                                localPlayerUrl = loopbackUrl,
                                directStreamUrl = syncedMedia.streamUrl,
                                activeAudioUrl = audioUrl,
                                localAudioUrl = loopbackAudioUrl,
                                directAudioUrl = directAudioUrl,
                            ),
                            statusMessage = "Casting \"${syncedMedia.title}\" to ${target.name}",
                        )
                    }
                    startDlnaPolling(target)
                },
                onFailure = { err ->
                    DiagnosticLogger.logApp("ERROR", "DLNA", "FAIL target=${target.name} err=${err.message}")
                    if (_uiState.value.resilienceConfig.autoFailoverCast && syncedMedia.backupCount > 0) {
                        attemptBackupStreamFailover(reason = err.message ?: "DLNA cast failed")
                    } else {
                        _uiState.update { it.copy(statusMessage = err.message ?: "Failed to cast to ${target.name}") }
                    }
                },
            )
        }
    }

    private fun startDlnaPolling(device: ReceiverDevice) {
        dlnaPollJob?.cancel()
        dlnaPollJob = viewModelScope.launch {
            while (isActive && _uiState.value.castPlayback.isActive) {
                val info = dlna.getPositionDlna(device)
                if (info != null) {
                    _uiState.update { s ->
                        s.copy(
                            castPlayback = s.castPlayback.copy(
                                positionSeconds = info.positionSeconds,
                                durationSeconds = info.durationSeconds,
                            ),
                        )
                    }
                }
                delay(1500L)
            }
        }
    }

    fun toggleCastPlayPause() {
        val pb = _uiState.value.castPlayback
        if (!pb.isActive) return
        val newPlaying = !pb.isPlaying
        val target = _uiState.value.devices.firstOrNull { it.id == pb.targetDeviceId }
        if (target?.type == ReceiverType.BROWSER_WATCH) {
            server.sendWatchCommand(if (newPlaying) "play" else "pause")
            _uiState.update { it.copy(castPlayback = it.castPlayback.copy(isPlaying = newPlaying)) }
        } else if (target != null) {
            viewModelScope.launch {
                if (newPlaying) dlna.playDlna(target) else dlna.pauseDlna(target)
                _uiState.update { it.copy(castPlayback = it.castPlayback.copy(isPlaying = newPlaying)) }
            }
        }
    }

    fun seekCast(positionSeconds: Long) {
        val pb = _uiState.value.castPlayback
        if (!pb.isActive) return
        val maxDur = pb.durationSeconds
        val clamped = if (maxDur > 0L) positionSeconds.coerceIn(0L, maxDur) else positionSeconds.coerceAtLeast(0L)
        val target = _uiState.value.devices.firstOrNull { it.id == pb.targetDeviceId }
        _uiState.update { it.copy(castPlayback = it.castPlayback.copy(positionSeconds = clamped)) }
        if (target?.type == ReceiverType.BROWSER_WATCH) {
            server.sendWatchCommand("seek", position = clamped)
        } else if (target != null) {
            viewModelScope.launch { dlna.seekDlna(target, clamped) }
        }
    }

    fun skipCastBy(deltaSeconds: Long) {
        val pb = _uiState.value.castPlayback
        if (!pb.isActive) return
        seekCast(pb.positionSeconds + deltaSeconds)
    }

    fun setCastVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val pb = _uiState.value.castPlayback
        val target = _uiState.value.devices.firstOrNull { it.id == pb.targetDeviceId }
        _uiState.update { it.copy(castPlayback = it.castPlayback.copy(volume = clamped, isMuted = clamped == 0f)) }
        if (target?.type == ReceiverType.BROWSER_WATCH) {
            server.sendWatchCommand("volume", volume = clamped)
        } else if (target != null) {
            viewModelScope.launch { dlna.setVolumeDlna(target, clamped) }
        }
    }

    fun nudgeCastVolume(delta: Float) {
        val pb = _uiState.value.castPlayback
        if (!pb.isActive) return
        val next = (pb.volume + delta).coerceIn(0f, 1f)
        setCastVolume(next)
        val pct = (next * 100f).toInt()
        showMessage("TV volume: $pct%")
    }

    // --- Stage 2: History, Favourites, Continue Watching, Play Next & Subtitles ---

    private var lastSavedProgressMs: Long = 0L

    private fun maybePersistVideoProgress(posSec: Long, durSec: Long) {
        val pb = _uiState.value.castPlayback
        if (pb.activeMediaKind != CastMediaKind.VIDEO) return
        val now = System.currentTimeMillis()
        if (now - lastSavedProgressMs < 5_000L && posSec > 0L) return
        lastSavedProgressMs = now
        val key = pb.directStreamUrl.ifBlank { pb.activeStreamUrl }.trim()
        if (key.isEmpty()) return
        val current = _uiState.value.playbackHistory.toMutableList()
        val idx = current.indexOfFirst { it.urlOrMediaId == key }
        val updated = if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                title = pb.activeTitle.ifBlank { prev.title },
                positionSeconds = posSec.coerceAtLeast(0L),
                durationSeconds = durSec.coerceAtLeast(prev.durationSeconds),
                lastPlayedMs = now,
            )
            current
        } else {
            val item = com.example.model.HistoryItem(
                id = "hist_${key.hashCode().toUInt()}",
                title = pb.activeTitle.ifBlank { key.removePrefix("https://").removePrefix("http://").take(48) },
                urlOrMediaId = key,
                kind = pb.activeMediaKind,
                lastPlayedMs = now,
                positionSeconds = posSec.coerceAtLeast(0L),
                durationSeconds = durSec.coerceAtLeast(0L),
                isLocal = key.contains("/api/local/"),
            )
            (listOf(item) + current).take(com.example.model.HistoryItem.MAX_HISTORY_ITEMS)
        }
        _uiState.update { it.copy(playbackHistory = updated) }
        viewModelScope.launch { prefs.savePlaybackHistory(updated) }
    }

    fun recordHistoryItem(
        title: String,
        urlOrMediaId: String,
        kind: CastMediaKind,
        thumbnailUrl: String = "",
        isLocal: Boolean = false,
    ) {
        val clean = urlOrMediaId.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val current = _uiState.value.playbackHistory.toMutableList()
        val existingIdx = current.indexOfFirst { it.urlOrMediaId == clean }
        val updatedItem = if (existingIdx >= 0) {
            val old = current.removeAt(existingIdx)
            old.copy(
                title = title.ifBlank { old.title },
                kind = kind,
                thumbnailUrl = thumbnailUrl.ifBlank { old.thumbnailUrl },
                lastPlayedMs = now,
                isLocal = isLocal || old.isLocal,
            )
        } else {
            com.example.model.HistoryItem(
                id = "hist_${clean.hashCode().toUInt()}",
                title = title.ifBlank { clean.removePrefix("https://").removePrefix("http://").take(48) },
                urlOrMediaId = clean,
                kind = kind,
                thumbnailUrl = thumbnailUrl,
                lastPlayedMs = now,
                isLocal = isLocal,
            )
        }
        val next = (listOf(updatedItem) + current).take(com.example.model.HistoryItem.MAX_HISTORY_ITEMS)
        _uiState.update { it.copy(playbackHistory = next) }
        viewModelScope.launch { prefs.savePlaybackHistory(next) }
    }

    fun toggleHistoryFavorite(itemId: String) {
        val next = _uiState.value.playbackHistory.map { item ->
            if (item.id == itemId) item.copy(isFavorite = !item.isFavorite) else item
        }
        _uiState.update { it.copy(playbackHistory = next) }
        viewModelScope.launch { prefs.savePlaybackHistory(next) }
    }

    fun clearPlaybackHistory(keepFavorites: Boolean = true) {
        val next = if (keepFavorites) _uiState.value.playbackHistory.filter { it.isFavorite } else emptyList()
        _uiState.update { it.copy(playbackHistory = next) }
        viewModelScope.launch { prefs.clearPlaybackHistory(keepFavorites) }
        showMessage(if (keepFavorites) "Cleared recent items (favourites kept)." else "Cleared history.")
    }

    fun requestCastHistoryItem(item: com.example.model.HistoryItem) {
        if (item.canResume) {
            _uiState.update { it.copy(pendingResumePrompt = item) }
        } else {
            castHistoryItemNow(item, resumePositionSec = 0L)
        }
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(pendingResumePrompt = null) }
    }

    fun castHistoryItemNow(item: com.example.model.HistoryItem, resumePositionSec: Long) {
        _uiState.update { it.copy(pendingResumePrompt = null) }
        if (item.isLocal) {
            showMessage("Re-pick this local file from your phone to cast it again.")
            return
        }
        castPastedLink(item.urlOrMediaId)
        if (resumePositionSec > 0L) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(1_200L)
                seekCast(resumePositionSec)
            }
        }
    }

    fun playNextLink(rawUrl: String, title: String = "", kind: CastMediaKind = CastMediaKind.VIDEO) {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return
        val label = title.ifBlank { clean.removePrefix("https://").removePrefix("http://").take(42) }
        val newItem = CastQueueItem(
            id = "q_${System.currentTimeMillis()}_${clean.hashCode().toUInt()}",
            title = label,
            kind = kind,
            streamUrl = clean,
            directStreamUrl = clean,
        )
        val currentQueue = _uiState.value.castQueue.toMutableList()
        val insertAt = (_uiState.value.currentQueueIndex + 1).coerceIn(0, currentQueue.size)
        currentQueue.add(insertAt, newItem)
        _uiState.update { it.copy(castQueue = currentQueue) }
        recordHistoryItem(title = label, urlOrMediaId = clean, kind = kind)
        showMessage("Added \"$label\" to Play Next.")
    }

    fun loadLocalSubtitleUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (content.isNullOrBlank()) {
                withContext(Dispatchers.Main) { showMessage("Couldn't read that subtitle file.") }
                return@launch
            }
            val fileName = runCatching {
                getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
                }
            }.getOrNull()?.ifBlank { "Loaded Subtitles" } ?: "Loaded Subtitles"

            val subPath = server.registerSubtitleVtt("local_${System.currentTimeMillis()}", content)
            val track = com.example.model.SubtitleTrack(
                id = "local_${System.currentTimeMillis()}",
                label = fileName,
                language = "und",
                url = subPath,
                isLocal = true,
                isVtt = true,
            )
            withContext(Dispatchers.Main) {
                val subPrefs = _uiState.value.subtitlePrefs.copy(enabled = true)
                _uiState.update { s ->
                    val existing = s.castPlayback.availableSubtitles.filterNot { it.url == track.url }
                    s.copy(
                        subtitlePrefs = subPrefs,
                        castPlayback = s.castPlayback.copy(
                            subtitleUrl = track.url,
                            subtitleLabel = track.label,
                            subtitleEnabled = true,
                            subtitleScale = subPrefs.size.scale,
                            availableSubtitles = listOf(track) + existing,
                        ),
                    )
                }
                server.updateCastSubtitle(track.url, track.label, true, subPrefs.size.scale)
                viewModelScope.launch { prefs.saveSubtitlePreferences(subPrefs) }
                showMessage("Loaded subtitles: $fileName")
            }
        }
    }

    fun selectSubtitleTrack(track: com.example.model.SubtitleTrack) {
        val subPrefs = _uiState.value.subtitlePrefs.copy(enabled = true)
        _uiState.update { s ->
            s.copy(
                subtitlePrefs = subPrefs,
                castPlayback = s.castPlayback.copy(
                    subtitleUrl = track.url,
                    subtitleLabel = track.label,
                    subtitleEnabled = true,
                    subtitleScale = subPrefs.size.scale,
                ),
            )
        }
        server.updateCastSubtitle(track.url, track.label, true, subPrefs.size.scale)
        viewModelScope.launch { prefs.saveSubtitlePreferences(subPrefs) }
    }

    fun toggleSubtitlesEnabled() {
        val next = _uiState.value.subtitlePrefs.copy(enabled = !_uiState.value.subtitlePrefs.enabled)
        _uiState.update { s ->
            s.copy(
                subtitlePrefs = next,
                castPlayback = s.castPlayback.copy(subtitleEnabled = next.enabled),
            )
        }
        val pb = _uiState.value.castPlayback
        server.updateCastSubtitle(pb.subtitleUrl, pb.subtitleLabel, next.enabled, next.size.scale)
        viewModelScope.launch { prefs.saveSubtitlePreferences(next) }
    }

    fun selectSubtitleSize(size: com.example.model.SubtitleSize) {
        val next = _uiState.value.subtitlePrefs.copy(size = size)
        _uiState.update { s ->
            s.copy(
                subtitlePrefs = next,
                castPlayback = s.castPlayback.copy(subtitleScale = size.scale),
            )
        }
        val pb = _uiState.value.castPlayback
        server.updateCastSubtitle(pb.subtitleUrl, pb.subtitleLabel, next.enabled, size.scale)
        viewModelScope.launch { prefs.saveSubtitlePreferences(next) }
    }

    fun toggleCastMute() {
        val pb = _uiState.value.castPlayback
        val newMuted = !pb.isMuted
        val target = _uiState.value.devices.firstOrNull { it.id == pb.targetDeviceId }
        _uiState.update { it.copy(castPlayback = it.castPlayback.copy(isMuted = newMuted)) }
        if (target?.type == ReceiverType.BROWSER_WATCH) {
            server.sendWatchCommand("mute", muted = newMuted)
        } else if (target != null) {
            viewModelScope.launch { dlna.setVolumeDlna(target, if (newMuted) 0f else pb.volume) }
        }
    }

    fun stopCast() {
        dlnaPollJob?.cancel()
        slideshowJob?.cancel()
        val pb = _uiState.value.castPlayback
        val target = _uiState.value.devices.firstOrNull { it.id == pb.targetDeviceId }
        if (target?.type == ReceiverType.BROWSER_WATCH) {
            server.sendWatchCommand("stop")
            server.updateCastState(
                active = false,
                title = "",
                streamUrl = "",
                status = if (_uiState.value.isMirroring) StreamStatus.LIVE else StreamStatus.IDLE,
                mediaKind = "VIDEO",
                boardTitle = "",
                boardBody = "",
                boardConfigJson = "",
            )
        } else if (target != null) {
            viewModelScope.launch { dlna.stopDlna(target) }
        }
        _uiState.update { s ->
            s.copy(
                linkCast = LinkCastUiState(),
                castPlayback = CastPlaybackState(
                    loopEnabled = s.defaultLoopEnabled,
                    playbackSpeed = s.defaultPlaybackSpeed,
                ),
                status = when {
                    s.isMirroring -> StreamStatus.LIVE
                    s.extractedMedia != null -> StreamStatus.READY
                    else -> StreamStatus.IDLE
                },
                statusMessage = "Casting stopped.",
            )
        }
    }

    fun broadcastPresentationSlide(
        deckKey: String,
        slideFileName: String,
        title: String,
        revision: Long,
    ) {
        val t = _uiState.value.telemetry
        val baseUrl = "http://${t.localIp}:${t.serverPort}"
        val slideUrl = "$baseUrl/api/slides/$deckKey/$slideFileName?v=$revision"
        if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
        dlnaCastJob?.cancel()
        dlnaPollJob?.cancel()
        slideshowJob?.cancel()
        server.updateCastState(
            active = true,
            title = title,
            streamUrl = slideUrl,
            status = StreamStatus.CASTING,
            directUrl = "",
            isHls = false,
            mediaKind = CastMediaKind.IMAGE.name,
            boardTitle = "",
            boardBody = "",
            boardConfigJson = "",
            loop = false,
            speed = 1f,
        )
        _uiState.update { s ->
            s.copy(
                status = StreamStatus.CASTING,
                castPlayback = CastPlaybackState(
                    targetDeviceId = "browser_watch",
                    targetDeviceName = "Smart TV / Receiver",
                    isActive = true,
                    isPlaying = true,
                    volume = s.castPlayback.volume,
                    isMuted = s.castPlayback.isMuted,
                    activeTitle = title,
                    activeStreamUrl = slideUrl,
                    activeMediaKind = CastMediaKind.IMAGE,
                ),
            )
        }
    }

    fun broadcastPresentationBlankScreen(isWhite: Boolean, title: String) {
        val bgHex = if (isWhite) "#FFFFFF" else "#000000"
        val cfg = BoardConfig(
            theme = if (isWhite) BoardTheme.MINIMAL_LIGHT else BoardTheme.MIDNIGHT,
            background = BoardBackgroundConfig(
                type = BoardBackgroundType.SOLID,
                startHex = bgHex,
                midHex = bgHex,
                endHex = bgHex,
                ledGridEnabled = false,
            ),
            showClockCorner = false,
            elements = emptyList(),
        )
        val cfgJson = cfg.toJsonString()
        if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
        dlnaCastJob?.cancel()
        dlnaPollJob?.cancel()
        slideshowJob?.cancel()
        server.updateCastState(
            active = true,
            title = title,
            streamUrl = "lancast://blank/${if (isWhite) "white" else "black"}",
            status = StreamStatus.CASTING,
            mediaKind = CastMediaKind.TEXT.name,
            boardTitle = "",
            boardBody = "",
            boardConfigJson = cfgJson,
        )
        _uiState.update { s ->
            s.copy(
                status = StreamStatus.CASTING,
                castPlayback = CastPlaybackState(
                    targetDeviceId = "browser_watch",
                    targetDeviceName = "Smart TV / Receiver",
                    isActive = true,
                    isPlaying = true,
                    volume = s.castPlayback.volume,
                    isMuted = s.castPlayback.isMuted,
                    activeTitle = title,
                    activeStreamUrl = "lancast://blank/${if (isWhite) "white" else "black"}",
                    activeMediaKind = CastMediaKind.TEXT,
                    boardConfigJson = cfgJson,
                ),
            )
        }
    }

    fun broadcastPresentationEmbed(embedUrl: String, label: String) {
        if (!BoardEmbedHelper.isSafeHttpUrl(embedUrl)) return
        val cfg = _uiState.value.boardDraft.withEmbedPresentation(embedUrl, label)
        pushBoardLive(cfg, preserveTimers = false)
    }

    // --- Local Files, Text Board, Cast Queue & New Features ---

    fun setCastSourceTab(tab: CastSourceTab) {
        _uiState.update { it.copy(castSourceTab = tab) }
    }

    fun toggleAddPickedToQueue() {
        _uiState.update { it.copy(addPickedToQueue = !it.addPickedToQueue) }
    }

    private fun buildLocalServedUrl(mediaId: String, hostBase: String, includeInternalToken: Boolean): String {
        val base = "$hostBase/api/local/$mediaId"
        return if (includeInternalToken && _uiState.value.securityConfig.isLockActive) {
            val tok = URLEncoder.encode(server.getOrCreateInternalToken(), "UTF-8")
            "$base?token=$tok"
        } else {
            base
        }
    }

    fun castLocalUris(uris: List<Uri>, hintKind: CastMediaKind? = null) {
        if (uris.isEmpty()) return
        refreshNetworkIp()
        viewModelScope.launch {
            val baseUrl = _uiState.value.telemetry.baseUrl
            val port = _uiState.value.telemetry.serverPort
            val newItems = uris.map { uri ->
                val entry = server.localMediaStore.register(uri, hintKind)
                val lanUrl = buildLocalServedUrl(entry.id, baseUrl, includeInternalToken = false)
                val localUrl = buildLocalServedUrl(entry.id, "http://127.0.0.1:$port", includeInternalToken = true)
                CastQueueItem(
                    id = UUID.randomUUID().toString(),
                    title = entry.displayName,
                    kind = entry.kind,
                    streamUrl = lanUrl,
                    localPlayerUrl = localUrl,
                    directStreamUrl = lanUrl,
                    mimeType = entry.mimeType,
                    sizeBytes = entry.sizeBytes,
                    localMediaId = entry.id,
                    isHls = false,
                )
            }
            newItems.firstOrNull()?.let { first ->
                recordHistoryItem(
                    title = first.title,
                    urlOrMediaId = first.localMediaId?.let { "local://$it" } ?: first.streamUrl,
                    kind = first.kind,
                    isLocal = true,
                )
            }
            val addToQueueOnly = _uiState.value.addPickedToQueue && _uiState.value.castPlayback.isActive
            if (addToQueueOnly) {
                _uiState.update { s ->
                    s.copy(
                        castQueue = s.castQueue + newItems,
                        statusMessage = "Added ${newItems.size} item${if (newItems.size == 1) "" else "s"} to Cast Queue.",
                    )
                }
            } else {
                val startIdx = _uiState.value.castQueue.size
                val updatedQueue = _uiState.value.castQueue + newItems
                _uiState.update { it.copy(castQueue = updatedQueue) }
                playQueueItemAt(startIdx)
            }
        }
    }

    fun updateBoardDraft(draft: BoardConfig) {
        _uiState.update { it.copy(boardDraft = draft) }
        if (_uiState.value.boardInstantSync &&
            _uiState.value.castPlayback.isActive &&
            _uiState.value.castPlayback.activeMediaKind == CastMediaKind.TEXT
        ) {
            boardSyncJob?.cancel()
            boardSyncJob = viewModelScope.launch {
                delay(220L)
                pushBoardLive(_uiState.value.boardDraft, preserveTimers = true)
            }
        }
    }

    fun toggleBoardInstantSync() {
        val next = !_uiState.value.boardInstantSync
        _uiState.update { it.copy(boardInstantSync = next) }
        if (next &&
            _uiState.value.castPlayback.isActive &&
            _uiState.value.castPlayback.activeMediaKind == CastMediaKind.TEXT
        ) {
            pushBoardLive(_uiState.value.boardDraft, preserveTimers = true)
        }
    }

    fun setBoardBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            val entry = server.localMediaStore.register(uri, CastMediaKind.IMAGE)
            val path = "/api/local/${entry.id}"
            val dataUri = withContext(Dispatchers.IO) { encodeDownscaledBoardPhotoDataUri(uri) }.orEmpty()
            val current = _uiState.value.boardDraft
            val nextBgType = if (current.layout == BoardLayout.CUSTOM) {
                BoardBackgroundType.IMAGE
            } else {
                current.background.type
            }
            val nextAddon = if (current.layout != BoardLayout.CUSTOM &&
                current.layout != BoardLayout.WELCOME_SPLIT &&
                current.addonKind != BoardAddonKind.PHOTO
            ) {
                BoardAddonKind.PHOTO
            } else {
                current.addonKind
            }
            val next = current.copy(
                addonKind = nextAddon,
                background = current.background.copy(
                    type = nextBgType,
                    imageMediaId = entry.id,
                    imagePath = path,
                    imageDataUri = dataUri,
                ),
            )
            updateBoardDraft(next)
            _uiState.update { it.copy(statusMessage = "Loaded board photo.") }
        }
    }

    private fun encodeDownscaledBoardPhotoDataUri(uri: Uri): String? = runCatching {
        val resolver = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > 1280) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val scale = if (maxOf(decoded.width, decoded.height) > 1280) {
            1280f / maxOf(decoded.width, decoded.height).toFloat()
        } else 1f
        val bmp = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        var bytes = baos.toByteArray()
        if (bytes.size > 250_000) {
            baos.reset()
            bmp.compress(Bitmap.CompressFormat.JPEG, 66, baos)
            bytes = baos.toByteArray()
        }
        if (bmp !== decoded) bmp.recycle()
        decoded.recycle()
        "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }.getOrNull()

    fun resolveLocalBoardImageUrl(path: String): String {
        if (path.isBlank()) return ""
        val port = _uiState.value.telemetry.serverPort
        val raw = if (path.startsWith("http")) path else "http://127.0.0.1:$port$path"
        return if (_uiState.value.securityConfig.isLockActive && !raw.contains("token=")) {
            val tok = URLEncoder.encode(server.getOrCreateInternalToken(), "UTF-8")
            "$raw${if (raw.contains("?")) "&" else "?"}token=$tok"
        } else {
            raw
        }
    }

    fun castBoard(rawConfig: BoardConfig) {
        pushBoardLive(rawConfig, preserveTimers = false)
    }

    fun pushBoardLive(rawConfig: BoardConfig, preserveTimers: Boolean = false) {
        if (!rawConfig.hasDisplayableContent()) {
            _uiState.update { it.copy(statusMessage = "Add text, a shape, QR, or enable a timer before displaying.") }
            return
        }
        val currentPb = _uiState.value.castPlayback
        val existingLive = if (preserveTimers && currentPb.isActive && currentPb.activeMediaKind == CastMediaKind.TEXT) {
            BoardConfig.fromJsonString(currentPb.boardConfigJson)
        } else null

        val activeConfig = if (existingLive != null && existingLive.timerMode == rawConfig.timerMode) {
            rawConfig.copy(
                timerEndEpochMs = existingLive.timerEndEpochMs,
                timerStartEpochMs = existingLive.timerStartEpochMs,
                timerRunning = existingLive.timerRunning,
                timerPausedRemainingSec = existingLive.timerPausedRemainingSec,
            )
        } else {
            rawConfig.activateTimers()
        }

        val displayTitle = activeConfig.title.trim().ifBlank {
            when (activeConfig.timerMode) {
                BoardTimerMode.COUNTDOWN -> "Countdown Timer"
                BoardTimerMode.COUNTDOWN_TO_TIME -> "Until ${activeConfig.formattedTargetTime()}"
                BoardTimerMode.STOPWATCH -> "Stopwatch"
                BoardTimerMode.CLOCK -> "Live Clock"
                BoardTimerMode.NONE -> "LanCast Board"
            }
        }
        val cfgJson = activeConfig.toJsonString()

        // If already casting a board on browser_watch, push state update in place (instant smooth CSS transition on TV!)
        if (currentPb.isActive && currentPb.activeMediaKind == CastMediaKind.TEXT && currentPb.targetDeviceId == "browser_watch") {
            server.updateCastState(
                active = true,
                title = displayTitle,
                streamUrl = currentPb.activeStreamUrl.ifBlank { "lancast://board/${System.currentTimeMillis()}" },
                status = StreamStatus.CASTING,
                directUrl = currentPb.directStreamUrl,
                mediaKind = CastMediaKind.TEXT.name,
                boardTitle = displayTitle,
                boardBody = activeConfig.body.trim(),
                boardConfigJson = cfgJson,
                loop = currentPb.loopEnabled,
                speed = currentPb.playbackSpeed,
            )
            _uiState.update { s ->
                val qIdx = s.currentQueueIndex
                val nextQueue = if (qIdx in s.castQueue.indices) {
                    s.castQueue.toMutableList().apply {
                        this[qIdx] = this[qIdx].copy(
                            title = displayTitle,
                            boardBody = activeConfig.body.trim(),
                            boardConfigJson = cfgJson,
                        )
                    }
                } else s.castQueue
                s.copy(
                    boardDraft = rawConfig,
                    castQueue = nextQueue,
                    castPlayback = s.castPlayback.copy(
                        activeTitle = displayTitle,
                        boardTitle = displayTitle,
                        boardBody = activeConfig.body.trim(),
                        boardConfigJson = cfgJson,
                    ),
                )
            }
            return
        }

        val item = CastQueueItem(
            id = UUID.randomUUID().toString(),
            title = displayTitle,
            kind = CastMediaKind.TEXT,
            streamUrl = "lancast://board/${System.currentTimeMillis()}",
            boardBody = activeConfig.body.trim(),
            boardConfigJson = cfgJson,
        )
        val startIdx = _uiState.value.castQueue.size
        _uiState.update { it.copy(boardDraft = rawConfig, castQueue = it.castQueue + item) }
        playQueueItemAt(startIdx)
    }

    fun saveBoardPreset(name: String, config: BoardConfig) {
        val cleanName = name.trim().ifBlank { "Custom Board" }
        val newPreset = BoardPreset(
            name = cleanName,
            config = config.copy(timerEndEpochMs = 0L, timerStartEpochMs = 0L, timerRunning = false),
            isBuiltIn = false,
        )
        val updated = (listOf(newPreset) + _uiState.value.customBoardPresets).take(24)
        _uiState.update { it.copy(customBoardPresets = updated, statusMessage = "Saved preset \"$cleanName\".") }
        viewModelScope.launch { prefs.saveBoardPresets(updated) }
    }

    fun duplicateBoardPreset(preset: BoardPreset) {
        val copyName = "${preset.name} Copy".take(28)
        saveBoardPreset(copyName, preset.config)
    }

    fun deleteBoardPreset(presetId: String) {
        val updated = _uiState.value.customBoardPresets.filterNot { it.id == presetId }
        _uiState.update { it.copy(customBoardPresets = updated, statusMessage = "Removed board preset.") }
        viewModelScope.launch { prefs.saveBoardPresets(updated) }
    }

    fun addBoardToSlideQueue(name: String, config: BoardConfig) {
        val clean = name.trim().ifBlank { config.title.ifBlank { "Slide ${_uiState.value.boardSlideQueue.size + 1}" } }.take(28)
        val slide = BoardPreset(
            id = UUID.randomUUID().toString(),
            name = clean,
            config = config.copy(timerEndEpochMs = 0L, timerStartEpochMs = 0L, timerRunning = false),
            isBuiltIn = false,
        )
        _uiState.update { s ->
            s.copy(
                boardSlideQueue = (s.boardSlideQueue + slide).take(24),
                statusMessage = "Added \"$clean\" to Slide Queue.",
            )
        }
    }

    fun removeBoardSlide(slideId: String) {
        _uiState.update { s ->
            val next = s.boardSlideQueue.filterNot { it.id == slideId }
            val nextIdx = s.activeBoardSlideIndex.coerceAtMost(next.lastIndex)
            s.copy(boardSlideQueue = next, activeBoardSlideIndex = if (next.isEmpty()) -1 else nextIdx)
        }
    }

    fun moveBoardSlide(index: Int, delta: Int) {
        _uiState.update { s ->
            val list = s.boardSlideQueue.toMutableList()
            if (index !in list.indices) return@update s
            val target = (index + delta).coerceIn(0, list.lastIndex)
            if (target == index) return@update s
            val item = list.removeAt(index)
            list.add(target, item)
            s.copy(boardSlideQueue = list)
        }
    }

    fun playBoardSlideAt(index: Int) {
        val slides = _uiState.value.boardSlideQueue
        if (index !in slides.indices) return
        val slide = slides[index]
        _uiState.update { it.copy(activeBoardSlideIndex = index, boardDraft = slide.config) }
        pushBoardLive(slide.config, preserveTimers = false)
    }

    fun adjustActiveBoardTimer(action: String) {
        val pb = _uiState.value.castPlayback
        if (!pb.isActive || pb.activeMediaKind != CastMediaKind.TEXT) return
        val cfg = BoardConfig.fromJsonString(pb.boardConfigJson) ?: return
        val now = System.currentTimeMillis()
        val nextCfg = when (action) {
            "add60" -> if (cfg.timerMode.isCountdownLike) {
                if (cfg.timerRunning) {
                    val base = maxOf(cfg.timerEndEpochMs, now)
                    cfg.copy(timerEndEpochMs = base + 60_000L, countdownDurationSec = cfg.countdownDurationSec + 60)
                } else {
                    val nextRem = cfg.timerPausedRemainingSec + 60
                    cfg.copy(
                        timerRunning = true,
                        timerEndEpochMs = now + nextRem * 1000L,
                        timerPausedRemainingSec = nextRem,
                        countdownDurationSec = maxOf(cfg.countdownDurationSec, nextRem),
                    )
                }
            } else cfg
            "add300" -> if (cfg.timerMode.isCountdownLike) {
                if (cfg.timerRunning) {
                    val base = maxOf(cfg.timerEndEpochMs, now)
                    cfg.copy(timerEndEpochMs = base + 300_000L, countdownDurationSec = cfg.countdownDurationSec + 300)
                } else {
                    val nextRem = cfg.timerPausedRemainingSec + 300
                    cfg.copy(
                        timerRunning = true,
                        timerEndEpochMs = now + nextRem * 1000L,
                        timerPausedRemainingSec = nextRem,
                        countdownDurationSec = maxOf(cfg.countdownDurationSec, nextRem),
                    )
                }
            } else cfg
            "sub60" -> if (cfg.timerMode.isCountdownLike) {
                if (cfg.timerRunning) {
                    cfg.copy(timerEndEpochMs = maxOf(now + 1000L, cfg.timerEndEpochMs - 60_000L))
                } else {
                    cfg.copy(timerPausedRemainingSec = (cfg.timerPausedRemainingSec - 60).coerceAtLeast(0))
                }
            } else cfg
            "start_now" -> if (cfg.timerMode.isCountdownLike) {
                cfg.copy(
                    timerRunning = false,
                    timerEndEpochMs = now,
                    timerPausedRemainingSec = 0,
                )
            } else cfg
            "serving_inc" -> if (cfg.isNumericServing()) {
                cfg.withIncrementedServing()
            } else cfg
            "reset" -> cfg.activateTimers(now)
            "toggle" -> when {
                cfg.timerMode.isCountdownLike -> if (cfg.timerRunning) {
                    val rem = ((cfg.timerEndEpochMs - now) / 1000L).toInt().coerceAtLeast(0)
                    cfg.copy(timerRunning = false, timerPausedRemainingSec = rem, timerEndEpochMs = 0L)
                } else {
                    val rem = cfg.timerPausedRemainingSec.coerceAtLeast(1)
                    cfg.copy(timerRunning = true, timerEndEpochMs = now + rem * 1000L)
                }
                cfg.timerMode == BoardTimerMode.STOPWATCH -> if (cfg.timerRunning) {
                    val elapsed = ((now - cfg.timerStartEpochMs) / 1000L).toInt().coerceAtLeast(0)
                    cfg.copy(timerRunning = false, timerPausedRemainingSec = elapsed)
                } else {
                    cfg.copy(timerRunning = true, timerStartEpochMs = now - cfg.timerPausedRemainingSec * 1000L)
                }
                else -> cfg
            }
            else -> cfg
        }
        val nextJson = nextCfg.toJsonString()
        val nextTitle = if (action == "serving_inc") nextCfg.title.ifBlank { pb.activeTitle } else pb.activeTitle
        server.updateCastState(
            active = true,
            title = nextTitle,
            streamUrl = pb.activeStreamUrl,
            status = StreamStatus.CASTING,
            directUrl = pb.directStreamUrl,
            mediaKind = CastMediaKind.TEXT.name,
            boardTitle = nextTitle,
            boardBody = pb.boardBody,
            boardConfigJson = nextJson,
            loop = pb.loopEnabled,
            speed = pb.playbackSpeed,
        )
        _uiState.update { s ->
            val qIdx = s.currentQueueIndex
            val nextQueue = if (qIdx in s.castQueue.indices) {
                s.castQueue.toMutableList().apply {
                    this[qIdx] = this[qIdx].copy(title = nextTitle, boardConfigJson = nextJson)
                }
            } else s.castQueue
            val nextDraft = if (action == "serving_inc" && s.boardDraft.layout == BoardLayout.NOW_SERVING) {
                s.boardDraft.withIncrementedServing()
            } else {
                s.boardDraft
            }
            s.copy(
                boardDraft = nextDraft,
                castQueue = nextQueue,
                castPlayback = s.castPlayback.copy(
                    activeTitle = nextTitle,
                    boardTitle = nextTitle,
                    boardConfigJson = nextJson,
                ),
            )
        }
    }

    fun enqueueCurrentExtractedMedia() {
        val media = _uiState.value.extractedMedia ?: return
        val baseUrl = _uiState.value.telemetry.baseUrl
        val freshProxy = extractor.buildProxyUrl(baseUrl, media.streamUrl, media.refererUrl, media.userAgent, media.httpHeaders)
        val freshAudioProxy = buildAudioProxyUrl(baseUrl, media)
        val synced = media.copy(proxyUrl = freshProxy, audioProxyUrl = freshAudioProxy)
        val item = CastQueueItem(
            id = UUID.randomUUID().toString(),
            title = synced.title,
            kind = CastMediaKind.VIDEO,
            streamUrl = synced.effectiveUrl,
            localPlayerUrl = buildLocalLoopbackUrl(synced),
            directStreamUrl = synced.streamUrl,
            mimeType = synced.contentType,
            sizeBytes = synced.sizeBytes ?: -1L,
            isHls = synced.isHls,
            audioUrl = synced.effectiveAudioUrl,
            directAudioUrl = synced.audioUrl,
        )
        _uiState.update { s ->
            val nextQueue = s.castQueue.toMutableList()
            val insertAt = if (s.castPlayback.isActive && s.currentQueueIndex in nextQueue.indices) {
                (s.currentQueueIndex + 1).coerceIn(0, nextQueue.size)
            } else {
                nextQueue.size
            }
            nextQueue.add(insertAt, item)
            s.copy(
                castQueue = nextQueue,
                statusMessage = "Added \"${synced.title}\" to Play Next.",
            )
        }
    }

    private fun refreshLocalEndpointUrl(rawUrl: String, newBaseUrl: String): String {
        if (rawUrl.isBlank()) return rawUrl
        val apiIdx = rawUrl.indexOf("/api/")
        return if (apiIdx > 0 && rawUrl.startsWith("http://", ignoreCase = true)) {
            "$newBaseUrl${rawUrl.substring(apiIdx)}"
        } else {
            rawUrl
        }
    }

    private fun appendPinTokenIfNeeded(url: String, isLocalOrProxy: Boolean): String {
        if (!isLocalOrProxy || !_uiState.value.securityConfig.isLockActive) {
            return url
        }
        return if (url.contains("dlna_sig=") || url.contains("token=")) {
            url
        } else {
            server.signDlnaMediaUrl(url)
        }
    }

    fun playQueueItemAt(index: Int) {
        val queue = _uiState.value.castQueue
        if (index !in queue.indices) return
        val item = queue[index]
        refreshNetworkIp()
        val baseUrl = _uiState.value.telemetry.baseUrl
        val loopbackBase = "http://127.0.0.1:${_uiState.value.telemetry.serverPort}"
        val selected = _uiState.value.devices.firstOrNull { it.id == _uiState.value.selectedDeviceId }
        val useWatch = selected == null ||
            selected.type == ReceiverType.BROWSER_WATCH ||
            item.kind in listOf(CastMediaKind.IMAGE, CastMediaKind.PDF, CastMediaKind.TEXT)

        val loop = _uiState.value.castPlayback.loopEnabled.takeIf { _uiState.value.castPlayback.isActive }
            ?: _uiState.value.defaultLoopEnabled
        val speed = _uiState.value.castPlayback.playbackSpeed.takeIf { _uiState.value.castPlayback.isActive }
            ?: _uiState.value.defaultPlaybackSpeed

        slideshowJob?.cancel()

        val refreshedStreamUrl = item.localMediaId?.let {
            buildLocalServedUrl(it, baseUrl, includeInternalToken = false)
        } ?: refreshLocalEndpointUrl(item.streamUrl, baseUrl)
        val refreshedLocalUrl = item.localMediaId?.let {
            buildLocalServedUrl(it, loopbackBase, includeInternalToken = true)
        } ?: refreshLocalEndpointUrl(item.localPlayerUrl, loopbackBase)
        val itemAudioUrl = item.audioUrl?.let { refreshLocalEndpointUrl(it, baseUrl) }.orEmpty()
        val itemDirectAudioUrl = item.directAudioUrl.orEmpty()
        val itemLocalAudioUrl = toLocalLoopbackAudioUrl(itemAudioUrl.ifBlank { itemDirectAudioUrl })

        if (useWatch) {
            if (_uiState.value.isMirroring) stopMirrorService(disconnectCloud = false)
            dlnaCastJob?.cancel()
            DiagnosticLogger.logApp("INFO", "CAST", "Queue play [$index] kind=${item.kind.name} title=${item.title}")
            server.updateCastState(
                active = true,
                title = item.title,
                streamUrl = refreshedStreamUrl,
                status = StreamStatus.CASTING,
                directUrl = item.directStreamUrl,
                isHls = item.isHls,
                mediaKind = item.kind.name,
                boardTitle = if (item.kind == CastMediaKind.TEXT) item.title else "",
                boardBody = item.boardBody,
                boardConfigJson = if (item.kind == CastMediaKind.TEXT) item.boardConfigJson else "",
                loop = loop,
                speed = speed,
                audioUrl = itemAudioUrl,
                directAudioUrl = itemDirectAudioUrl,
            )
            dlnaPollJob?.cancel()
            _uiState.update { s ->
                s.copy(
                    currentQueueIndex = index,
                    status = StreamStatus.CASTING,
                    castPlayback = CastPlaybackState(
                        targetDeviceId = "browser_watch",
                        targetDeviceName = "Smart TV Browser (/watch)",
                        isActive = true,
                        isPlaying = true,
                        volume = s.castPlayback.volume,
                        isMuted = s.castPlayback.isMuted,
                        activeTitle = item.title,
                        activeStreamUrl = refreshedStreamUrl,
                        localPlayerUrl = refreshedLocalUrl,
                        directStreamUrl = item.directStreamUrl,
                        activeAudioUrl = itemAudioUrl,
                        localAudioUrl = itemLocalAudioUrl,
                        directAudioUrl = itemDirectAudioUrl,
                        activeMediaKind = item.kind,
                        boardTitle = if (item.kind == CastMediaKind.TEXT) item.title else "",
                        boardBody = item.boardBody,
                        boardConfigJson = if (item.kind == CastMediaKind.TEXT) item.boardConfigJson else "",
                        playbackSpeed = speed,
                        loopEnabled = loop,
                    ),
                    statusMessage = "Casting ${item.kind.label.lowercase()}: ${item.title}",
                )
            }
            if (item.kind == CastMediaKind.IMAGE) {
                restartSlideshowTimerIfNeeded()
            }
        } else {
            val dlnaTarget = selected
            val dlnaStreamUrl = appendPinTokenIfNeeded(
                refreshedStreamUrl,
                isLocalOrProxy = item.localMediaId != null || refreshedStreamUrl.contains("/api/proxy") || refreshedStreamUrl.contains("/api/local/"),
            )
            dlnaCastJob?.cancel()
            dlnaCastJob = viewModelScope.launch {
                val res = dlna.castToDlnaDevice(
                    device = dlnaTarget,
                    streamUrl = dlnaStreamUrl,
                    title = item.title,
                    contentType = item.mimeType.ifBlank { "video/mp4" },
                )
                res.fold(
                    onSuccess = {
                        _uiState.update { s ->
                            s.copy(
                                currentQueueIndex = index,
                                status = StreamStatus.CASTING,
                                castPlayback = CastPlaybackState(
                                    targetDeviceId = dlnaTarget.id,
                                    targetDeviceName = dlnaTarget.name,
                                    isActive = true,
                                    isPlaying = true,
                                    volume = s.castPlayback.volume,
                                    activeTitle = item.title,
                                    activeStreamUrl = refreshedStreamUrl,
                                    localPlayerUrl = refreshedLocalUrl,
                                    directStreamUrl = item.directStreamUrl,
                                    activeAudioUrl = itemAudioUrl,
                                    localAudioUrl = itemLocalAudioUrl,
                                    directAudioUrl = itemDirectAudioUrl,
                                    activeMediaKind = item.kind,
                                    playbackSpeed = speed,
                                    loopEnabled = loop,
                                ),
                                statusMessage = "Casting \"${item.title}\" to ${dlnaTarget.name}",
                            )
                        }
                        startDlnaPolling(dlnaTarget)
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(statusMessage = err.message ?: "Failed to cast to ${dlnaTarget.name}") }
                    },
                )
            }
        }
    }

    fun skipQueueBy(delta: Int) {
        val state = _uiState.value
        val queue = state.castQueue
        if (queue.isEmpty()) return
        val next = state.currentQueueIndex + delta
        val targetIdx = when {
            next in queue.indices -> next
            state.castPlayback.loopEnabled && delta > 0 -> 0
            state.castPlayback.loopEnabled && delta < 0 -> queue.lastIndex
            else -> return
        }
        playQueueItemAt(targetIdx)
    }

    fun removeQueueItem(itemId: String) {
        _uiState.update { s ->
            val idx = s.castQueue.indexOfFirst { it.id == itemId }
            if (idx < 0) return@update s
            val removed = s.castQueue[idx]
            removed.localMediaId?.let { server.localMediaStore.remove(it) }
            val updated = s.castQueue.filterNot { it.id == itemId }
            val newCurrentIdx = when {
                updated.isEmpty() -> -1
                idx < s.currentQueueIndex -> s.currentQueueIndex - 1
                idx == s.currentQueueIndex -> s.currentQueueIndex.coerceAtMost(updated.lastIndex)
                else -> s.currentQueueIndex
            }
            s.copy(castQueue = updated, currentQueueIndex = newCurrentIdx)
        }
    }

    fun clearCastQueue() {
        slideshowJob?.cancel()
        _uiState.value.castQueue.forEach { it.localMediaId?.let { id -> server.localMediaStore.remove(id) } }
        _uiState.update { it.copy(castQueue = emptyList(), currentQueueIndex = -1, statusMessage = "Cast queue cleared.") }
    }

    private fun handleTrackEndedAutoAdvance() {
        val s = _uiState.value
        if (!s.castPlayback.isActive || s.castPlayback.loopEnabled) return
        val next = s.currentQueueIndex + 1
        if (next in s.castQueue.indices) {
            playQueueItemAt(next)
        }
    }

    private fun restartSlideshowTimerIfNeeded() {
        slideshowJob?.cancel()
        val s = _uiState.value
        if (!s.castPlayback.isActive || s.castPlayback.activeMediaKind != CastMediaKind.IMAGE) return
        val intervalSec = s.slideshowInterval.seconds
        if (intervalSec <= 0) return
        if (s.castQueue.size < 2) return
        slideshowJob = viewModelScope.launch {
            while (isActive) {
                delay(intervalSec * 1000L)
                val cur = _uiState.value
                if (!cur.castPlayback.isActive || cur.castPlayback.activeMediaKind != CastMediaKind.IMAGE || !cur.castPlayback.isPlaying) {
                    continue
                }
                skipQueueBy(1)
                break
            }
        }
    }

    fun setSlideshowInterval(preset: SlideshowIntervalPreset) {
        _uiState.update { it.copy(slideshowInterval = preset) }
        viewModelScope.launch { prefs.saveSlideshowInterval(preset) }
        restartSlideshowTimerIfNeeded()
    }

    fun setCastPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _uiState.update { s ->
            s.copy(
                defaultPlaybackSpeed = clamped,
                castPlayback = s.castPlayback.copy(playbackSpeed = clamped),
            )
        }
        viewModelScope.launch { prefs.saveDefaultSpeed(clamped) }
        if (_uiState.value.castPlayback.isActive && _uiState.value.castPlayback.targetDeviceId == "browser_watch") {
            server.sendWatchCommand("speed", speed = clamped)
        }
    }

    fun toggleCastLoop() {
        val next = !_uiState.value.defaultLoopEnabled
        _uiState.update { s ->
            s.copy(
                defaultLoopEnabled = next,
                castPlayback = s.castPlayback.copy(loopEnabled = next),
            )
        }
        viewModelScope.launch { prefs.saveDefaultLoop(next) }
        if (_uiState.value.castPlayback.isActive && _uiState.value.castPlayback.targetDeviceId == "browser_watch") {
            server.sendWatchCommand("loop", loop = next)
        }
    }

    fun toggleKeepScreenAwake() {
        val next = !_uiState.value.keepScreenAwake
        _uiState.update { it.copy(keepScreenAwake = next) }
        viewModelScope.launch { prefs.saveKeepScreenAwake(next) }
    }

    fun setSleepTimer(preset: SleepTimerPreset) {
        sleepTimerJob?.cancel()
        if (preset == SleepTimerPreset.OFF) {
            _uiState.update { it.copy(sleepTimer = SleepTimerPreset.OFF, sleepRemainingSeconds = 0L, statusMessage = "Sleep timer turned off.") }
            return
        }
        val totalSec = preset.minutes * 60L
        _uiState.update {
            it.copy(
                sleepTimer = preset,
                sleepRemainingSeconds = totalSec,
                statusMessage = "Sleep timer set for ${preset.label}.",
            )
        }
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (isActive && remaining > 0L) {
                delay(1_000L)
                remaining -= 1L
                _uiState.update { it.copy(sleepRemainingSeconds = remaining) }
            }
            if (isActive && remaining <= 0L) {
                _uiState.update { it.copy(sleepTimer = SleepTimerPreset.OFF, sleepRemainingSeconds = 0L) }
                if (_uiState.value.castPlayback.isActive) stopCast()
                if (_uiState.value.isMirroring) stopMirrorService()
                _uiState.update { it.copy(statusMessage = "Sleep timer finished — streaming stopped.") }
            }
        }
    }

    override fun onCleared() {
        linkCastJob?.cancel()
        extractJob?.cancel()
        activeHarvestDeferred?.complete(null)
        activeHarvestDeferred = null
        WebViewCookieHarvester.cleanupStaleCookieFiles(appContext.cacheDir)
        dlnaCastJob?.cancel()
        dlnaPollJob?.cancel()
        watchdogJob?.cancel()
        slideshowJob?.cancel()
        sleepTimerJob?.cancel()
        boardSyncJob?.cancel()
        cloudHostReconnectJob?.cancel()
        cloudApprovalExpiryJob?.cancel()
        CloudApprovalNotifications.actionHandler = null
        cloudHostClient?.release()
        cloudHostClient = null
        cloudCallerClient?.release()
        cloudCallerClient = null
        cloudSessions.clear()
        _incomingRemoteVideoTrack.value = null
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        if (!_uiState.value.isMirroring) {
            server.shutdownCompletely()
        }
        super.onCleared()
    }

    private data class Quintuple<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}
