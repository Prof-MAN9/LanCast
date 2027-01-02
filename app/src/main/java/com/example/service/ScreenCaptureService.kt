package com.example.service

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AudioQualityPreset
import com.example.model.MirrorConfig
import com.example.model.ResolutionPreset
import com.example.server.LanStreamServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tanh

data class CaptureTelemetry(
    val isCapturing: Boolean = false,
    val fps: Int = 0,
    val bitrateMbps: Float = 0f,
    val framesSent: Long = 0L,
    val uptimeSeconds: Long = 0L,
    val audioPeakSystem: Float = 0f,
    val audioPeakMic: Float = 0f,
    val audioSourceLabel: String = "Standby",
    val audioPacketsSent: Long = 0L,
)

/**
 * High-reliability Foreground Service:
 * - Single MediaProjection capture pipeline feeding BOTH:
 *     1) WebRtcHostEngine (shared single VideoTrack across all WebRTC viewers)
 *     2) Legacy MJPEG fan-out (single JPEG encode per frame for old Smart TVs)
 * - PC-Only Offload awareness: drops to 480p only when offload is ON and no low-power TV is watching.
 * - Independent non-blocking AudioRecord reader threads (System Playback + Mic) feeding lock-safe
 *   ring buffers so one blocked/stalled audio source can NEVER silence or stutter the other.
 * - Paced stereo mixer with tanh soft-limiter, auto-retry, and dual broadcast (WS + /audio.pcm).
 */
class ScreenCaptureService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_MIRROR"
        const val ACTION_STOP = "com.example.action.STOP_MIRROR"
        const val ACTION_TOGGLE_PRIVACY_PAUSE = "com.example.action.TOGGLE_PRIVACY_PAUSE"
        const val EXTRA_SET_PRIVACY_PAUSED = "extra_set_privacy_paused"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "lancast_mirror_channel"
        private const val NOTIFICATION_ID = 4102

        @Volatile
        var sharedServer: LanStreamServer? = null

        @Volatile
        var keepWifiAwake: Boolean = true

        @Volatile
        var multiDeviceOptimizerEnabled: Boolean = true

        @Volatile
        var privacyPaused: Boolean = false
            private set

        private val _privacyPausedFlow = MutableStateFlow(false)
        val privacyPausedFlow: StateFlow<Boolean> = _privacyPausedFlow.asStateFlow()

        @Volatile
        private var cachedBlankJpeg: ByteArray? = null

        fun setPrivacyPaused(paused: Boolean) {
            privacyPaused = paused
            _privacyPausedFlow.value = paused
            val srv = sharedServer
            srv?.setPrivacyPaused(paused)
            if (paused) {
                cachedBlankJpeg?.let { srv?.broadcastMjpegFrame(it) }
            }
            srv?.logEvent(
                if (paused) "INFO" else "OK",
                "PRIVACY",
                if (paused) "Privacy pause ON — video blanked and audio muted" else "Privacy pause OFF — resumed live mirror",
            )
        }

        fun buildTogglePrivacyPauseIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_TOGGLE_PRIVACY_PAUSE
            }

        private val _config = MutableStateFlow(MirrorConfig())
        val configFlow: StateFlow<MirrorConfig> = _config.asStateFlow()

        private val _captureTelemetry = MutableStateFlow(CaptureTelemetry())
        val captureTelemetry: StateFlow<CaptureTelemetry> = _captureTelemetry.asStateFlow()

        private val _serviceError = MutableStateFlow<String?>(null)
        val serviceError: StateFlow<String?> = _serviceError.asStateFlow()

        private val _projectionInterrupted = MutableStateFlow(false)
        val projectionInterrupted: StateFlow<Boolean> = _projectionInterrupted.asStateFlow()

        fun updateConfig(newConfig: MirrorConfig) {
            _config.value = newConfig
            sharedServer?.webRtcEngine?.apply {
                updateBitrateCap(newConfig.bitrateMbps)
                updateFrameRateCap(newConfig.frameRate.fps)
                updateAudioOptions(
                    systemAudio = newConfig.systemAudioEnabled,
                    micAudio = newConfig.micEnabled,
                    stereo = newConfig.audioQuality.channels == 2,
                    systemMuted = newConfig.systemMuted,
                    micMuted = newConfig.micMuted,
                )
            }
        }

        fun clearError() {
            _serviceError.value = null
        }

        fun clearInterruptedFlag() {
            _projectionInterrupted.value = false
        }

        fun buildStartIntent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }

        fun buildStopIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
        internal fun computeDimensionsForDisplay(
            nativeWidthPx: Int,
            nativeHeightPx: Int,
            densityDpi: Int,
            preset: ResolutionPreset,
        ): Triple<Int, Int, Int> {
            val nativeW = if (nativeWidthPx > 0) nativeWidthPx else 1080
            val nativeH = if (nativeHeightPx > 0) nativeHeightPx else 1920
            val density = if (densityDpi > 0) densityDpi else DisplayMetrics.DENSITY_HIGH

            if (preset == ResolutionPreset.NATIVE) {
                val maxEdge = 1600f
                val scale = if (max(nativeW, nativeH) > maxEdge) maxEdge / max(nativeW, nativeH) else 1f
                val w = ((nativeW * scale).toInt() / 2) * 2
                val h = ((nativeH * scale).toInt() / 2) * 2
                return Triple(w.coerceAtLeast(320), h.coerceAtLeast(320), density)
            }

            val targetMax = preset.width.toFloat()
            val currentMax = max(nativeW, nativeH).toFloat()
            val scale = (targetMax / currentMax).coerceAtMost(1f)
            val w = ((nativeW * scale).toInt() / 2) * 2
            val h = ((nativeH * scale).toInt() / 2) * 2
            return Triple(w.coerceAtLeast(320), h.coerceAtLeast(320), density)
        }
    }

    private val tag = "ScreenCaptureService"
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var activeResolutionPreset: ResolutionPreset = ResolutionPreset.HD_720
    private var activeCaptureWidth: Int = 0
    private var activeCaptureHeight: Int = 0
    private var activeCaptureDensity: Int = 0

    private val bitmapLock = Any()
    private var reusableFullBitmap: Bitmap? = null
    private var reusableCropBitmap: Bitmap? = null
    private var reusableBlankBitmap: Bitmap? = null
    private val jpegBuffer = ByteArrayOutputStream(96 * 1024)

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private var mixerThread: Thread? = null
    private var sysReaderThread: Thread? = null
    private var micReaderThread: Thread? = null
    @Volatile
    private var activeAudioSessionFlag: AtomicBoolean? = null
    private val isCapturing = AtomicBoolean(false)
    private val audioPacketsTotal = AtomicLong(0L)

    @Volatile
    private var sysAudioActive: Boolean = false

    @Volatile
    private var micAudioActive: Boolean = false

    private var lastFrameTimestampNs = 0L
    private var startTimeMs = 0L
    private val framesSentTotal = AtomicLong(0L)
    private val framesInWindow = AtomicLong(0L)
    private val bytesInWindow = AtomicLong(0L)
    private var windowStartMs = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(tag, "MediaProjection stopped by system")
            _projectionInterrupted.value = isCapturing.get()
            stopCaptureInternal()
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _projectionInterrupted.value = false
                stopCaptureInternal()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PRIVACY_PAUSE -> {
                val target = if (intent.hasExtra(EXTRA_SET_PRIVACY_PAUSED)) {
                    intent.getBooleanExtra(EXTRA_SET_PRIVACY_PAUSED, !privacyPaused)
                } else {
                    !privacyPaused
                }
                setPrivacyPaused(target)
                updateNotification()
                return START_STICKY
            }
            ACTION_START -> {
                promoteToForeground()
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || data == null) {
                    _serviceError.value = "Screen capture permission was not granted."
                    stopCaptureInternal()
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (isCapturing.get()) stopCaptureInternal()
                _projectionInterrupted.value = false
                startCapture(resultCode, data)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopCaptureInternal()
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireKeepAliveLocks() {
        if (!keepWifiAwake) return
        try {
            val pm = getSystemService(PowerManager::class.java)
            if (wakeLock == null && pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LanCast::BroadcastWake").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiLock == null && wm != null) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "LanCast::WifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Could not acquire keep-alive locks: ${e.message}")
        }
    }

    private fun releaseKeepAliveLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {
        }
        wifiLock = null
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        try {
            val projMgr = getSystemService(MediaProjectionManager::class.java)
            val projection = projMgr?.getMediaProjection(resultCode, data)
                ?: throw IllegalStateException("MediaProjection service unavailable")
            mediaProjection = projection
            captureThread = HandlerThread("LanCastCapture").apply { start() }
            captureHandler = Handler(captureThread!!.looper)
            projection.registerCallback(projectionCallback, captureHandler)

            val hasTv = sharedServer?.hasTvViewer() == true
            activeResolutionPreset = _config.value.effectiveCaptureResolution(hasTvViewer = hasTv)
            val (width, height, density) = computeCaptureDimensions(activeResolutionPreset)
            activeCaptureWidth = width
            activeCaptureHeight = height
            activeCaptureDensity = density
            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            startTimeMs = System.currentTimeMillis()
            windowStartMs = startTimeMs
            framesSentTotal.set(0L)
            framesInWindow.set(0L)
            bytesInWindow.set(0L)
            audioPacketsTotal.set(0L)
            lastFrameTimestampNs = 0L
            isCapturing.set(true)
            _captureTelemetry.value = CaptureTelemetry(isCapturing = true)

            acquireKeepAliveLocks()

            reader.setOnImageAvailableListener({ r ->
                processAvailableFrame(r)
            }, captureHandler)

            virtualDisplay = projection.createVirtualDisplay(
                "LanCastMirror",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                captureHandler,
            )

            val dm = getSystemService(DisplayManager::class.java)
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {}
                override fun onDisplayRemoved(displayId: Int) {}
                override fun onDisplayChanged(displayId: Int) {
                    if (displayId != Display.DEFAULT_DISPLAY || !isCapturing.get()) return
                    val hasTvNow = sharedServer?.hasTvViewer() == true
                    val desired = _config.value.effectiveCaptureResolution(hasTvViewer = hasTvNow)
                    maybeResizeVirtualDisplay(desired)
                }
            }
            dm?.registerDisplayListener(listener, captureHandler)
            displayListener = listener

            val cfgNow = _config.value
            sharedServer?.webRtcEngine?.apply {
                updateBitrateCap(cfgNow.bitrateMbps)
                updateFrameRateCap(cfgNow.frameRate.fps)
                attachMediaProjection(
                    projection = projection,
                    systemAudio = cfgNow.systemAudioEnabled,
                    micAudio = cfgNow.micEnabled,
                    stereo = cfgNow.audioQuality.channels == 2,
                    systemMuted = cfgNow.systemMuted,
                    micMuted = cfgNow.micMuted,
                )
            }
            startReliableAudioEngine(projection)
            sharedServer?.logEvent("OK", "CAPTURE", "Screen capture started (${width}x$height)")
        } catch (e: Exception) {
            Log.e(tag, "Failed to start capture", e)
            _serviceError.value = e.message ?: "Unable to start screen capture"
            sharedServer?.logEvent("WARN", "CAPTURE", "Failed to start: ${e.message}")
            stopCaptureInternal()
            stopSelf()
        }
    }

    private fun maybeResizeVirtualDisplay(requestedPreset: ResolutionPreset) {
        val display = virtualDisplay ?: return
        val handler = captureHandler ?: return
        try {
            val (newW, newH, newDensity) = computeCaptureDimensions(requestedPreset)
            if (requestedPreset == activeResolutionPreset &&
                newW == activeCaptureWidth &&
                newH == activeCaptureHeight &&
                newDensity == activeCaptureDensity
            ) {
                return
            }
            val newReader = ImageReader.newInstance(newW, newH, PixelFormat.RGBA_8888, 2)
            newReader.setOnImageAvailableListener({ r -> processAvailableFrame(r) }, handler)
            val oldReader = imageReader
            display.resize(newW, newH, newDensity)
            display.surface = newReader.surface
            imageReader = newReader
            activeResolutionPreset = requestedPreset
            activeCaptureWidth = newW
            activeCaptureHeight = newH
            activeCaptureDensity = newDensity
            recycleBitmaps()
            oldReader?.close()
            sharedServer?.logEvent("INFO", "CAPTURE", "Resized capture to ${newW}x$newH ($requestedPreset)")
        } catch (e: Exception) {
            Log.w(tag, "Dynamic resize failed: ${e.message}")
        }
    }

    private fun computeCaptureDimensions(preset: ResolutionPreset): Triple<Int, Int, Int> {
        val dm = DisplayMetrics()
        val displayManager = getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        @Suppress("DEPRECATION")
        display?.getRealMetrics(dm)
        return computeDimensionsForDisplay(
            nativeWidthPx = dm.widthPixels,
            nativeHeightPx = dm.heightPixels,
            densityDpi = dm.densityDpi,
            preset = preset,
        )
    }

    private fun processAvailableFrame(reader: ImageReader) {
        val cfg = _config.value
        val srv = sharedServer
        val hasTv = srv?.hasTvViewer() == true
        val desiredPreset = cfg.effectiveCaptureResolution(hasTvViewer = hasTv)
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        try {
            val nowMs = System.currentTimeMillis()
            val viewerCount = srv?.viewerCount?.value ?: 0
            val needMjpeg = srv?.hasMjpegViewers() == true
            val needWebRtc = srv?.webRtcEngine?.hasConnectedOrPendingPeers() == true

            // Zero CPU encode work when nobody is actively consuming video
            if (!needMjpeg && !needWebRtc) {
                val uptime = (nowMs - startTimeMs) / 1000L
                val elapsedMs = nowMs - windowStartMs
                if (elapsedMs >= 1000L) {
                    _captureTelemetry.value = _captureTelemetry.value.copy(
                        isCapturing = true,
                        fps = 0,
                        bitrateMbps = 0f,
                        uptimeSeconds = uptime,
                    )
                    windowStartMs = nowMs
                    framesInWindow.set(0L)
                    bytesInWindow.set(0L)
                }
                return
            }

            // Adaptive multi-device pacing caps frame spikes when 4+ devices watch on one Wi-Fi radio
            val targetFps = when {
                multiDeviceOptimizerEnabled && viewerCount >= 5 -> cfg.frameRate.fps.coerceAtMost(24)
                multiDeviceOptimizerEnabled && viewerCount >= 3 -> cfg.frameRate.fps.coerceAtMost(30)
                else -> cfg.frameRate.fps
            }.coerceAtLeast(10)

            val minIntervalNs = 1_000_000_000L / targetFps
            val nowNs = System.nanoTime()
            if (nowNs - lastFrameTimestampNs < minIntervalNs) {
                return
            }
            lastFrameTimestampNs = nowNs

            val plane = image.planes[0]
            val buffer = plane.buffer
            buffer.rewind()
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + rowPadding / pixelStride

            var frameBytes = 0L
            synchronized(bitmapLock) {
                if (privacyPaused) {
                    var blank = reusableBlankBitmap
                    if (blank == null || blank.isRecycled || blank.width != image.width || blank.height != image.height) {
                        blank?.recycle()
                        blank = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
                        blank.eraseColor(android.graphics.Color.rgb(14, 17, 23))
                        reusableBlankBitmap = blank
                        jpegBuffer.reset()
                        blank.compress(Bitmap.CompressFormat.JPEG, 60, jpegBuffer)
                        cachedBlankJpeg = jpegBuffer.toByteArray()
                    }
                    if (needWebRtc && srv != null) {
                        srv.webRtcEngine.pushBitmapFrame(blank, nowNs)
                    }
                    if (needMjpeg && srv != null) {
                        val blankBytes = cachedBlankJpeg ?: ByteArray(0)
                        if (blankBytes.isNotEmpty()) {
                            srv.broadcastMjpegFrame(blankBytes)
                            frameBytes += blankBytes.size.toLong()
                        }
                    }
                } else {
                    var fullBitmap = reusableFullBitmap
                    if (fullBitmap == null || fullBitmap.isRecycled || fullBitmap.width != paddedWidth || fullBitmap.height != image.height) {
                        fullBitmap?.recycle()
                        fullBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                        reusableFullBitmap = fullBitmap
                    }
                    fullBitmap.copyPixelsFromBuffer(buffer)

                    val outputBitmap: Bitmap = if (paddedWidth != image.width) {
                        var crop = reusableCropBitmap
                        if (crop == null || crop.isRecycled || crop.width != image.width || crop.height != image.height) {
                            crop?.recycle()
                            crop = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
                            reusableCropBitmap = crop
                        }
                        val canvas = android.graphics.Canvas(crop)
                        canvas.drawBitmap(fullBitmap, 0f, 0f, null)
                        crop
                    } else {
                        fullBitmap
                    }

                    val encodeStartNs = if (com.example.util.DiagnosticLogger.isEnabled) System.nanoTime() else 0L

                    // 1) Shared hardware WebRTC track fan-out (ONLY when a WebRTC viewer is active)
                    if (needWebRtc && srv != null) {
                        srv.webRtcEngine.pushBitmapFrame(outputBitmap, nowNs)
                        frameBytes += ((cfg.bitrateMbps * 1_000_000f) / 8f / targetFps).toLong()
                    }

                    // 2) Single JPEG encode fan-out (MJPEG default + legacy TV fallback)
                    if (needMjpeg && srv != null) {
                        val quality = cfg.adaptiveJpegQuality(viewerCount, multiDeviceOptimizerEnabled)
                        jpegBuffer.reset()
                        outputBitmap.compress(Bitmap.CompressFormat.JPEG, quality, jpegBuffer)
                        val jpegBytes = jpegBuffer.toByteArray()
                        srv.broadcastMjpegFrame(jpegBytes)
                        frameBytes += jpegBytes.size.toLong()
                    }

                    if (encodeStartNs > 0L) {
                        val encMs = (System.nanoTime() - encodeStartNs) / 1_000_000L
                        if (encMs >= 45L) {
                            com.example.util.DiagnosticLogger.logApp(
                                "PERF",
                                "CAPTURE",
                                "Slow frame encode: ${encMs}ms (${image.width}x${image.height}, ${frameBytes / 1024}KB, viewers=$viewerCount, mjpeg=$needMjpeg, rtc=$needWebRtc)",
                            )
                        }
                    }
                }
            }

            val total = framesSentTotal.incrementAndGet()
            val winFrames = framesInWindow.incrementAndGet()
            val winBytes = bytesInWindow.addAndGet(frameBytes)

            val elapsedMs = nowMs - windowStartMs
            if (elapsedMs >= 500L) {
                val fps = (winFrames * 1000.0 / elapsedMs).roundToInt()
                val mbps = ((winBytes * 8.0) / (elapsedMs * 1000.0)).toFloat()
                val uptime = (nowMs - startTimeMs) / 1000L
                val prev = _captureTelemetry.value
                _captureTelemetry.value = prev.copy(
                    isCapturing = true,
                    fps = fps,
                    bitrateMbps = mbps,
                    framesSent = total,
                    uptimeSeconds = uptime,
                )
                srv?.recordBitrateSample(fps, mbps)
                windowStartMs = nowMs
                framesInWindow.set(0L)
                bytesInWindow.set(0L)
            }
        } catch (e: Exception) {
            Log.w(tag, "Frame error: ${e.message}")
        } finally {
            image.close()
            if (desiredPreset != activeResolutionPreset) {
                maybeResizeVirtualDisplay(desiredPreset)
            }
        }
    }

    // --- Lock-Safe Short Ring Buffer for Non-Blocking Dual-Source Audio ---
    private class PcmRingBuffer(capacity: Int) {
        private val data = ShortArray(capacity)
        private var readPos = 0
        private var writePos = 0
        private var count = 0
        val channels = AtomicInteger(2)

        @Synchronized
        fun write(src: ShortArray, len: Int, actualChannels: Int) {
            channels.set(actualChannels)
            for (i in 0 until len) {
                if (count == data.size) {
                    // Drop oldest sample to prevent unbounded latency buildup
                    readPos = (readPos + 1) % data.size
                    count--
                }
                data[writePos] = src[i]
                writePos = (writePos + 1) % data.size
                count++
            }
        }

        @Synchronized
        fun read(dst: ShortArray, requested: Int): Pair<Int, Int> {
            val ch = channels.get().coerceIn(1, 2)
            val avail = count
            val toRead = minOf(requested, avail)
            for (i in 0 until toRead) {
                dst[i] = data[readPos]
                readPos = (readPos + 1) % data.size
                count--
            }
            return toRead to ch
        }

        @Synchronized
        fun clear() {
            readPos = 0
            writePos = 0
            count = 0
        }
    }

    @SuppressLint("MissingPermission")
    private fun startReliableAudioEngine(projection: MediaProjection) {
        activeAudioSessionFlag?.set(false)
        val sessionRunning = AtomicBoolean(true)
        activeAudioSessionFlag = sessionRunning
        val sysRing = PcmRingBuffer(48000 * 2) // ~1s stereo safety ring
        val micRing = PcmRingBuffer(48000 * 2)
        val activePresetRef = java.util.concurrent.atomic.AtomicReference(_config.value.audioQuality)

        sharedServer?.webRtcEngine?.onSystemAudioSamples = { samples, _, ch ->
            if (sessionRunning.get() && isCapturing.get() && !privacyPaused) {
                sysAudioActive = true
                sysRing.write(samples, samples.size, ch)
            }
        }

        // Independent System Playback reader thread — yields automatically when WebRTC internal audio is active
        sysReaderThread = Thread({
            var record: AudioRecord? = null
            var recCh = 2
            var activeRate = activePresetRef.get().sampleRate
            var activeCh = activePresetRef.get().channels
            var readBuf = ShortArray(2048 * 2)
            var backoffMs = 400L

            try {
                while (sessionRunning.get() && isCapturing.get() && !Thread.currentThread().isInterrupted) {
                    val cfg = _config.value
                    val preset = cfg.audioQuality
                    val rtcSysActive = sharedServer?.webRtcEngine?.isSystemAudioCaptureActive() == true
                    if (!cfg.systemAudioEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || rtcSysActive) {
                        safeReleaseAudioRecord(record)
                        record = null
                        if (!rtcSysActive) {
                            sysAudioActive = false
                            sysRing.clear()
                        } else {
                            sysAudioActive = true
                        }
                        Thread.sleep(150L)
                        continue
                    }
                    if (preset.sampleRate != activeRate || preset.channels != activeCh) {
                        safeReleaseAudioRecord(record)
                        record = null
                        sysRing.clear()
                        activeRate = preset.sampleRate
                        activeCh = preset.channels
                        readBuf = ShortArray(2048 * activeCh)
                    }
                    if (record == null) {
                        val (rec, ch) = openSystemRecord(projection, activeRate, activeCh)
                        if (rec != null) {
                            record = rec
                            recCh = ch
                            backoffMs = 400L
                            sysAudioActive = true
                            sharedServer?.logEvent("OK", "AUDIO", "System playback capture ready (${activeRate}Hz ${ch}ch)")
                        } else {
                            sysAudioActive = false
                            Thread.sleep(backoffMs)
                            backoffMs = (backoffMs * 2).coerceAtMost(4000L)
                            continue
                        }
                    }

                    val n = try {
                        record.read(readBuf, 0, minOf(readBuf.size, 1024 * recCh))
                    } catch (_: Exception) {
                        -1
                    }
                    if (n > 0) {
                        sysAudioActive = true
                        sysRing.write(readBuf, n, recCh)
                    } else if (n < 0) {
                        sharedServer?.logEvent("WARN", "AUDIO", "System AudioRecord read error ($n); restarting")
                        safeReleaseAudioRecord(record)
                        record = null
                        sysAudioActive = false
                        Thread.sleep(backoffMs)
                        backoffMs = (backoffMs * 2).coerceAtMost(4000L)
                    } else {
                        Thread.sleep(8L)
                    }
                }
            } catch (_: InterruptedException) {
            } finally {
                safeReleaseAudioRecord(record)
                sysAudioActive = false
            }
        }, "LanCastSysAudio").apply {
            priority = Thread.MAX_PRIORITY - 1
            isDaemon = true
            start()
        }

        // Independent Microphone reader thread — never blocks system capture or mixer!
        micReaderThread = Thread({
            var record: AudioRecord? = null
            var recCh = 1
            var activeRate = activePresetRef.get().sampleRate
            var activeCh = activePresetRef.get().channels
            var readBuf = ShortArray(2048 * 2)
            var backoffMs = 400L

            try {
                while (sessionRunning.get() && isCapturing.get() && !Thread.currentThread().isInterrupted) {
                    val cfg = _config.value
                    val preset = cfg.audioQuality
                    if (!cfg.micEnabled) {
                        safeReleaseAudioRecord(record)
                        record = null
                        micAudioActive = false
                        micRing.clear()
                        Thread.sleep(150L)
                        continue
                    }
                    if (preset.sampleRate != activeRate || preset.channels != activeCh) {
                        safeReleaseAudioRecord(record)
                        record = null
                        micRing.clear()
                        activeRate = preset.sampleRate
                        activeCh = preset.channels
                        readBuf = ShortArray(2048 * activeCh)
                    }
                    if (record == null) {
                        val (rec, ch) = openMicRecord(activeRate, activeCh)
                        if (rec != null) {
                            record = rec
                            recCh = ch
                            backoffMs = 400L
                            micAudioActive = true
                            sharedServer?.logEvent("OK", "AUDIO", "Mic capture ready (${activeRate}Hz ${ch}ch)")
                        } else {
                            micAudioActive = false
                            Thread.sleep(backoffMs)
                            backoffMs = (backoffMs * 2).coerceAtMost(4000L)
                            continue
                        }
                    }

                    val n = try {
                        record.read(readBuf, 0, minOf(readBuf.size, 1024 * recCh))
                    } catch (_: Exception) {
                        -1
                    }
                    if (n > 0) {
                        micAudioActive = true
                        micRing.write(readBuf, n, recCh)
                    } else if (n < 0) {
                        sharedServer?.logEvent("WARN", "AUDIO", "Mic AudioRecord read error ($n); restarting")
                        safeReleaseAudioRecord(record)
                        record = null
                        micAudioActive = false
                        Thread.sleep(backoffMs)
                        backoffMs = (backoffMs * 2).coerceAtMost(4000L)
                    } else {
                        Thread.sleep(8L)
                    }
                }
            } catch (_: InterruptedException) {
            } finally {
                safeReleaseAudioRecord(record)
                micAudioActive = false
            }
        }, "LanCastMicAudio").apply {
            priority = Thread.MAX_PRIORITY - 1
            isDaemon = true
            start()
        }

        // Steady clock-paced mixer thread sends crisp ~32–42ms headered PCM chunks
        mixerThread = Thread({
            var activePreset = _config.value.audioQuality
            var sampleRate = activePreset.sampleRate
            var channels = activePreset.channels
            var chunkFrames = when (sampleRate) {
                48000 -> 1920 // 40 ms
                44100 -> 1764 // 40 ms
                else -> 960   // 40 ms
            }
            var sysTmp = ShortArray(chunkFrames * 2)
            var micTmp = ShortArray(chunkFrames * 2)
            var mixedBuf = ByteArray(chunkFrames * channels * 2)
            var mixByteBuffer = ByteBuffer.wrap(mixedBuf).order(ByteOrder.LITTLE_ENDIAN)
            var nextTickNs = System.nanoTime()

            try {
                while (sessionRunning.get() && isCapturing.get() && !Thread.currentThread().isInterrupted) {
                    val cfg = _config.value
                    if (cfg.audioQuality != activePreset) {
                        activePreset = cfg.audioQuality
                        activePresetRef.set(activePreset)
                        sampleRate = activePreset.sampleRate
                        channels = activePreset.channels
                        chunkFrames = when (sampleRate) {
                            48000 -> 1920
                            44100 -> 1764
                            else -> 960
                        }
                        sysTmp = ShortArray(chunkFrames * 2)
                        micTmp = ShortArray(chunkFrames * 2)
                        mixedBuf = ByteArray(chunkFrames * channels * 2)
                        mixByteBuffer = ByteBuffer.wrap(mixedBuf).order(ByteOrder.LITTLE_ENDIAN)
                        nextTickNs = System.nanoTime()
                    }

                    val intervalNs = (chunkFrames.toLong() * 1_000_000_000L) / sampleRate
                    nextTickNs += intervalNs
                    val sleepNs = nextTickNs - System.nanoTime()
                    if (sleepNs > 1_000_000L) {
                        Thread.sleep(sleepNs / 1_000_000L, (sleepNs % 1_000_000L).toInt())
                    } else if (sleepNs < -intervalNs * 3) {
                        nextTickNs = System.nanoTime()
                    }

                    val mGain = if (privacyPaused || cfg.micMuted || !cfg.micEnabled) 0f else cfg.micGain
                    val sGain = if (privacyPaused || cfg.systemMuted || !cfg.systemAudioEnabled) 0f else cfg.systemGain
                    if (privacyPaused) {
                        sysRing.clear()
                        micRing.clear()
                        val srv = sharedServer
                        if (srv?.hasAudioListeners() == true) {
                            val byteLen = chunkFrames * channels * 2
                            srv.broadcastAudioPcm(
                                pcmBytes = ByteArray(byteLen),
                                rateCode = activePreset.rateCode,
                                channels = channels.toByte(),
                            )
                        }
                        _captureTelemetry.value = _captureTelemetry.value.copy(
                            audioPeakMic = 0f,
                            audioPeakSystem = 0f,
                            audioSourceLabel = "Privacy Pause",
                        )
                        continue
                    }
                    val (sysRead, sysCh) = sysRing.read(sysTmp, chunkFrames * sysRing.channels.get().coerceIn(1, 2))
                    val (micRead, micCh) = micRing.read(micTmp, chunkFrames * micRing.channels.get().coerceIn(1, 2))

                    val sourceLabel = when {
                        sysAudioActive && micAudioActive && sGain > 0f && mGain > 0f -> "System + Mic"
                        sysAudioActive && sGain > 0f -> "System ${activePreset.label}"
                        micAudioActive && mGain > 0f -> "Mic ${activePreset.label}"
                        !cfg.systemAudioEnabled && !cfg.micEnabled -> "Disabled"
                        sGain == 0f && mGain == 0f -> "Muted"
                        else -> "Waiting"
                    }

                    if (sysRead <= 0 && micRead <= 0) {
                        _captureTelemetry.value = _captureTelemetry.value.copy(
                            audioPeakMic = 0f,
                            audioPeakSystem = 0f,
                            audioSourceLabel = sourceLabel,
                        )
                        continue
                    }

                    val sysFrames = if (sysCh > 0) sysRead / sysCh else 0
                    val micFrames = if (micCh > 0) micRead / micCh else 0
                    val actualFrames = max(sysFrames, micFrames).coerceAtMost(chunkFrames)

                    var micPeak = 0f
                    var sysPeak = 0f
                    val useLimiter = cfg.softLimiterEnabled
                    mixByteBuffer.clear()

                    for (f in 0 until chunkFrames) {
                        if (f >= actualFrames) {
                            // Zero-pad tail to exact chunkFrames so /audio.pcm HTTP framing never desyncs
                            for (c in 0 until channels) mixByteBuffer.putShort(0)
                            continue
                        }
                        for (c in 0 until channels) {
                            val mRaw = when {
                                f >= micFrames -> 0f
                                micCh == 1 -> if (f < micRead) micTmp[f].toFloat() else 0f
                                channels == 1 -> {
                                    val i0 = f * 2
                                    val l = if (i0 < micRead) micTmp[i0].toFloat() else 0f
                                    val r = if (i0 + 1 < micRead) micTmp[i0 + 1].toFloat() else l
                                    (l + r) * 0.5f
                                }
                                else -> {
                                    val idx = f * 2 + c
                                    if (idx < micRead) micTmp[idx].toFloat() else 0f
                                }
                            }
                            val sRaw = when {
                                f >= sysFrames -> 0f
                                sysCh == 1 -> if (f < sysRead) sysTmp[f].toFloat() else 0f
                                channels == 1 -> {
                                    val i0 = f * 2
                                    val l = if (i0 < sysRead) sysTmp[i0].toFloat() else 0f
                                    val r = if (i0 + 1 < sysRead) sysTmp[i0 + 1].toFloat() else l
                                    (l + r) * 0.5f
                                }
                                else -> {
                                    val idx = f * 2 + c
                                    if (idx < sysRead) sysTmp[idx].toFloat() else 0f
                                }
                            }
                            val mSample = mRaw * mGain
                            val sSample = sRaw * sGain
                            if (abs(mSample) > micPeak) micPeak = abs(mSample)
                            if (abs(sSample) > sysPeak) sysPeak = abs(sSample)

                            val sumNorm = (mSample + sSample) / 32768f
                            val limited = if (useLimiter) {
                                if (abs(sumNorm) > 0.72f) tanh(sumNorm.toDouble()).toFloat() else sumNorm
                            } else {
                                sumNorm.coerceIn(-1f, 1f)
                            }
                            mixByteBuffer.putShort((limited * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                        }
                    }

                    val srv = sharedServer
                    val hasAudioListeners = srv?.hasAudioListeners() == true
                    var totalPkts = audioPacketsTotal.get()
                    if (hasAudioListeners && (mGain > 0f || sGain > 0f) && actualFrames > 0) {
                        val byteLen = chunkFrames * channels * 2
                        srv?.broadcastAudioPcm(
                            pcmBytes = mixedBuf.copyOf(byteLen),
                            rateCode = activePreset.rateCode,
                            channels = channels.toByte(),
                        )
                        totalPkts = audioPacketsTotal.incrementAndGet()
                    }

                    _captureTelemetry.value = _captureTelemetry.value.copy(
                        audioPeakMic = (micPeak / 20000f).coerceIn(0f, 1f),
                        audioPeakSystem = (sysPeak / 20000f).coerceIn(0f, 1f),
                        audioSourceLabel = sourceLabel,
                        audioPacketsSent = totalPkts,
                    )
                }
            } catch (_: InterruptedException) {
            }
        }, "LanCastAudioMixer").apply {
            priority = Thread.MAX_PRIORITY - 1
            isDaemon = true
            start()
        }
    }

    @SuppressLint("MissingPermission")
    private fun openMicRecord(sampleRate: Int, desiredChannels: Int): Pair<AudioRecord?, Int> {
        val masks = if (desiredChannels == 2) {
            listOf(AudioFormat.CHANNEL_IN_STEREO to 2, AudioFormat.CHANNEL_IN_MONO to 1)
        } else {
            listOf(AudioFormat.CHANNEL_IN_MONO to 1)
        }
        val sources = listOf(MediaRecorder.AudioSource.CAMCORDER, MediaRecorder.AudioSource.MIC)
        for (src in sources) {
            for ((mask, ch) in masks) {
                val minBytes = AudioRecord.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
                if (minBytes <= 0) continue
                val candidate = try {
                    AudioRecord(
                        src,
                        sampleRate,
                        mask,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBytes * 3,
                    )
                } catch (_: Exception) {
                    null
                }
                if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                    try {
                        candidate.startRecording()
                        return candidate to ch
                    } catch (_: Exception) {
                        candidate.release()
                    }
                } else {
                    candidate?.release()
                }
            }
        }
        return null to desiredChannels
    }

    @SuppressLint("MissingPermission")
    private fun openSystemRecord(
        projection: MediaProjection,
        sampleRate: Int,
        desiredChannels: Int,
    ): Pair<AudioRecord?, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null to desiredChannels
        val masks = if (desiredChannels == 2) {
            listOf(AudioFormat.CHANNEL_IN_STEREO to 2, AudioFormat.CHANNEL_IN_MONO to 1)
        } else {
            listOf(AudioFormat.CHANNEL_IN_MONO to 1)
        }
        for ((mask, ch) in masks) {
            val minBytes = AudioRecord.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
            if (minBytes <= 0) continue
            val candidate = try {
                val apc = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val fmt = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(mask)
                    .build()
                AudioRecord.Builder()
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(minBytes * 3)
                    .setAudioPlaybackCaptureConfig(apc)
                    .build()
            } catch (_: Exception) {
                null
            }
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                try {
                    candidate.startRecording()
                    return candidate to ch
                } catch (_: Exception) {
                    candidate.release()
                }
            } else {
                candidate?.release()
            }
        }
        return null to desiredChannels
    }

    private fun safeReleaseAudioRecord(record: AudioRecord?) {
        if (record == null) return
        try {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                record.stop()
            }
        } catch (_: Exception) {
        }
        try {
            record.release()
        } catch (_: Exception) {
        }
    }

    private fun recycleBitmaps() {
        synchronized(bitmapLock) {
            try {
                reusableFullBitmap?.recycle()
            } catch (_: Exception) {
            }
            reusableFullBitmap = null
            try {
                reusableCropBitmap?.recycle()
            } catch (_: Exception) {
            }
            reusableCropBitmap = null
            try {
                reusableBlankBitmap?.recycle()
            } catch (_: Exception) {
            }
            reusableBlankBitmap = null
        }
    }

    private fun stopCaptureInternal() {
        isCapturing.set(false)
        activeAudioSessionFlag?.set(false)
        activeAudioSessionFlag = null
        sysAudioActive = false
        micAudioActive = false
        releaseKeepAliveLocks()
        displayListener?.let { listener ->
            runCatching { getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(listener) }
        }
        displayListener = null
        activeCaptureWidth = 0
        activeCaptureHeight = 0
        activeCaptureDensity = 0
        sharedServer?.webRtcEngine?.apply {
            onSystemAudioSamples = null
            attachMediaProjection(
                projection = null,
                systemAudio = _config.value.systemAudioEnabled,
                micAudio = _config.value.micEnabled,
                stereo = _config.value.audioQuality.channels == 2,
                systemMuted = _config.value.systemMuted,
                micMuted = _config.value.micMuted,
            )
            closeAllPeers()
        }
        listOf(mixerThread, sysReaderThread, micReaderThread).forEach {
            try {
                it?.interrupt()
            } catch (_: Exception) {
            }
        }
        mixerThread = null
        sysReaderThread = null
        micReaderThread = null
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        captureThread = null
        captureHandler = null
        recycleBitmaps()
        _captureTelemetry.value = CaptureTelemetry(isCapturing = false)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val privacyPending = PendingIntent.getService(
            this,
            2,
            buildTogglePrivacyPauseIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            buildStopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val paused = privacyPaused
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(getString(R.string.notification_mirror_title))
            .setContentText(
                getString(
                    if (paused) R.string.notification_mirror_paused_text else R.string.notification_mirror_text,
                ),
            )
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(
                R.drawable.ic_pause,
                getString(
                    if (paused) R.string.notification_action_resume_privacy else R.string.notification_action_pause_privacy,
                ),
                privacyPending,
            )
            .addAction(
                R.drawable.ic_stop,
                getString(R.string.notification_action_stop),
                stopPending,
            )
            .build()
    }
}
