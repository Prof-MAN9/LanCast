package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.castor.ScriptHarvestResult
import com.example.castor.WebViewCookieHarvester
import com.example.castor.YouTubeClientHeaders
import com.example.model.CastStreamMode
import com.example.model.ExtractedMedia
import com.example.model.StreamCandidate
import com.example.ui.theme.JetBrainsMono
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class WebViewHarvestPayload(
    val finalPageUrl: String,
    val userAgent: String,
    val cookieHeader: String?,
    val netscapeCookiesContent: String,
    val scriptResult: ScriptHarvestResult,
    val networkCandidates: List<StreamCandidate>,
)

private tailrec fun Context.findActivityContext(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityContext()
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun ExtractionOverlayDialog(
    nonce: Long,
    targetUrl: String,
    stageText: String,
    isDirectUrl: Boolean,
    isCompleted: Boolean,
    extractedMedia: ExtractedMedia?,
    activeStreamMode: CastStreamMode,
    cookieCount: Int = 0,
    hitsCount: Int = 0,
    onHarvestReady: (Long, WebViewHarvestPayload) -> Unit,
    onStageUpdate: (String) -> Unit,
    onPlayInMode: (CastStreamMode) -> Unit,
    onCancel: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnHarvestReady by rememberUpdatedState(onHarvestReady)
    val latestOnStageUpdate by rememberUpdatedState(onStageUpdate)
    val latestOnPlayInMode by rememberUpdatedState(onPlayInMode)
    val latestActiveStreamMode by rememberUpdatedState(activeStreamMode)

    val extractorScript = remember(context) { WebViewCookieHarvester.loadExtractorScript(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var pageProgress by remember(nonce) { mutableIntStateOf(0) }
    var webViewRef by remember(nonce) { mutableStateOf<WebView?>(null) }
    var webViewReleased by remember(nonce) { mutableStateOf(false) }
    val webViewReleasedFlag = remember(nonce) { AtomicBoolean(false) }
    var rendererCrashed by remember(nonce) { mutableStateOf(false) }
    val rendererCrashedFlag = remember(nonce) { AtomicBoolean(false) }
    var elapsedMs by remember(nonce) { mutableLongStateOf(0L) }
    var liveSniffedCount by remember(nonce) { mutableIntStateOf(0) }
    var autoPlayProgress by remember(nonce, isCompleted) { mutableFloatStateOf(1f) }
    val pendingHarvestRunnable = remember(nonce) { mutableStateOf<Runnable?>(null) }
    val pendingPlayRunnable = remember(nonce) { mutableStateOf<Runnable?>(null) }
    val activeFinalizeHarvest = remember(nonce) { mutableStateOf<((String?) -> Unit)?>(null) }
    val harvestSent = remember(nonce) { AtomicBoolean(false) }
    val webViewDestroyed = remember(nonce) { AtomicBoolean(false) }
    val observedOrigins = remember(nonce) { ConcurrentHashMap.newKeySet<String>() }
    val networkUrlMimes = remember(nonce) { ConcurrentHashMap<String, String>() }
    val sniffedCounter = remember(nonce) { AtomicInteger(0) }
    val fastPathScheduled = remember(nonce) { AtomicBoolean(false) }
    val progressPlayTriggered = remember(nonce) { AtomicBoolean(false) }

    val safeNoOpWebViewClient = remember(nonce) {
        object : WebViewClient() {
            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean = true
        }
    }

    fun cancelPendingRunnable(wv: WebView?) {
        val pending = pendingHarvestRunnable.value
        if (pending != null) {
            runCatching { wv?.removeCallbacks(pending) }
            runCatching { webViewRef?.removeCallbacks(pending) }
            pendingHarvestRunnable.value = null
        }
        val playPending = pendingPlayRunnable.value
        if (playPending != null) {
            runCatching { wv?.removeCallbacks(playPending) }
            runCatching { webViewRef?.removeCallbacks(playPending) }
            pendingPlayRunnable.value = null
        }
    }

    fun triggerDesktopPlay(wv: WebView?) {
        if (wv == null || harvestSent.get() || webViewDestroyed.get() || webViewReleasedFlag.get() || rendererCrashedFlag.get()) {
            return
        }
        runCatching {
            wv.evaluateJavascript(WebViewCookieHarvester.DESKTOP_VIEWPORT_AND_PLAY_SCRIPT, null)
        }
    }

    fun destroyWebViewSafely(wv: WebView?) {
        if (wv == null) return
        if (!webViewDestroyed.compareAndSet(false, true)) return
        webViewReleasedFlag.set(true)
        cancelPendingRunnable(wv)
        if (webViewRef === wv) webViewRef = null
        if (!rendererCrashedFlag.get()) {
            runCatching { wv.stopLoading() }
            runCatching { wv.onPause() }
        }
        runCatching { wv.webChromeClient = null }
        runCatching { wv.webViewClient = safeNoOpWebViewClient }
        runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
        // Defer native WebView destruction to the next main-loop turn so any in-flight
        // Chromium/Compose callback unwinds cleanly without tearing down AwContents mid-call.
        mainHandler.post {
            runCatching { wv.destroy() }
        }
    }

    fun triggerHarvest(wv: WebView?, fallbackUrl: String) {
        if (!harvestSent.compareAndSet(false, true)) return
        cancelPendingRunnable(wv)
        val effectivePageUrl = runCatching { wv?.url }.getOrNull()?.takeIf { it.startsWith("http", true) } ?: fallbackUrl
        val ua = runCatching { wv?.settings?.userAgentString }.getOrNull().orEmpty()
            .ifBlank { YouTubeClientHeaders.CHROME_DESKTOP_UA }

        val harvestFinalized = AtomicBoolean(false)
        val finalizeHarvest: (String?) -> Unit = { rawJs ->
            if (harvestFinalized.compareAndSet(false, true)) {
                activeFinalizeHarvest.value = null
                cancelPendingRunnable(wv)
                // Tear down the temporary WebView as soon as metadata is captured so heavy pages
                // never keep consuming Chromium renderer RAM/CPU while yt-dlp resolves the stream.
                webViewReleasedFlag.set(true)
                webViewReleased = true
                scope.launch {
                    val cookiesMap = WebViewCookieHarvester.collectCookiesForUrlAsync(
                        pageUrl = effectivePageUrl,
                        observedHosts = observedOrigins.toList(),
                    )
                    val netscapeContent = WebViewCookieHarvester.buildNetscapeCookieFileContent(cookiesMap)
                    val cookieHeader = WebViewCookieHarvester.mergeCookieHeaderString(cookiesMap)
                    val scriptResult = WebViewCookieHarvester.parseScriptPayload(
                        rawEvaluateResult = rawJs,
                        fallbackPageUrl = effectivePageUrl,
                        userAgent = ua,
                        cookieHeader = cookieHeader,
                    )
                    val netCandidates = networkUrlMimes.entries.mapNotNull { (u, mime) ->
                        WebViewCookieHarvester.candidateFromNetworkUrl(
                            url = u,
                            refererUrl = effectivePageUrl,
                            userAgent = ua,
                            cookieHeader = cookieHeader,
                            mimeHint = mime.ifBlank { null },
                        )
                    }
                    latestOnHarvestReady(
                        nonce,
                        WebViewHarvestPayload(
                            finalPageUrl = scriptResult.pageUrl.ifBlank { effectivePageUrl },
                            userAgent = ua,
                            cookieHeader = cookieHeader,
                            netscapeCookiesContent = netscapeContent,
                            scriptResult = scriptResult,
                            networkCandidates = netCandidates,
                        ),
                    )
                }
            }
        }
        activeFinalizeHarvest.value = finalizeHarvest

        if (wv == null || isDirectUrl || webViewDestroyed.get() || webViewReleased) {
            finalizeHarvest(null)
            return
        }

        // Guard against hung evaluateJavascript callbacks on frozen/heavy ad scripts
        val evalWatchdog = Runnable { finalizeHarvest(null) }
        pendingHarvestRunnable.value = evalWatchdog
        wv.postDelayed(evalWatchdog, 2_200L)

        runCatching {
            wv.evaluateJavascript(extractorScript) { rawJson ->
                runCatching { wv.removeCallbacks(evalWatchdog) }
                if (pendingHarvestRunnable.value === evalWatchdog) pendingHarvestRunnable.value = null
                finalizeHarvest(rawJson)
            }
        }.onFailure {
            runCatching { wv.removeCallbacks(evalWatchdog) }
            if (pendingHarvestRunnable.value === evalWatchdog) pendingHarvestRunnable.value = null
            finalizeHarvest(null)
        }
    }

    fun scheduleHarvest(wv: WebView?, fallbackUrl: String, delayMs: Long) {
        if (wv == null || harvestSent.get() || webViewDestroyed.get()) return
        cancelPendingRunnable(wv)
        val r = Runnable {
            pendingHarvestRunnable.value = null
            if (!webViewDestroyed.get()) {
                triggerHarvest(wv, fallbackUrl)
            } else {
                triggerHarvest(null, fallbackUrl)
            }
        }
        pendingHarvestRunnable.value = r
        wv.postDelayed(r, delayMs)
    }

    // Track elapsed extraction time and mirror background-thread sniff count into Compose state safely.
    LaunchedEffect(nonce, isCompleted) {
        if (isCompleted) return@LaunchedEffect
        val startMs = System.currentTimeMillis()
        while (!isCompleted) {
            elapsedMs = System.currentTimeMillis() - startMs
            val currentHits = sniffedCounter.get()
            if (currentHits != liveSniffedCount) {
                liveSniffedCount = currentHits
            }
            if (!isDirectUrl &&
                !harvestSent.get() &&
                pageProgress >= 55 &&
                currentHits > 0 &&
                fastPathScheduled.compareAndSet(false, true)
            ) {
                latestOnStageUpdate("Stream detected — capturing cookies & clean URL…")
                scheduleHarvest(webViewRef, targetUrl, 650L)
            }
            delay(100L)
        }
    }

    // Fast-path direct media URLs and enforce an upper wait bound on desktop page loading + play click
    // so slow ad scripts never stall cookie + clean-URL extraction.
    LaunchedEffect(nonce, isDirectUrl, isCompleted) {
        if (isCompleted) return@LaunchedEffect
        if (isDirectUrl) {
            delay(150L)
            triggerHarvest(webViewRef, targetUrl)
            return@LaunchedEffect
        }
        delay(8_500L)
        if (!harvestSent.get()) {
            latestOnStageUpdate("Running extractor script & cookies…")
            triggerHarvest(webViewRef, targetUrl)
        }
    }

    // After extraction completes and shows "Extracted!", show a smooth 2.0s countdown bar before
    // automatically starting playback in the latest chosen mode.
    LaunchedEffect(nonce, isCompleted) {
        if (!isCompleted) return@LaunchedEffect
        val totalMs = 2_000L
        val stepMs = 50L
        val startMs = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - startMs
            autoPlayProgress = (1f - (elapsed.toFloat() / totalMs.toFloat())).coerceIn(0f, 1f)
            if (elapsed >= totalMs) break
            delay(stepMs)
        }
        latestOnPlayInMode(latestActiveStreamMode)
    }

    DisposableEffect(nonce) {
        onDispose {
            cancelPendingRunnable(webViewRef)
            if (!webViewDestroyed.get()) {
                webViewRef?.let { wv ->
                    runCatching { wv.stopLoading() }
                }
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = cs.surfaceContainerHigh,
                tonalElevation = 8.dp,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isCompleted) cs.primary.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.6f),
                ),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("extraction_overlay_dialog"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Header: Extracting vs Extracted!
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (isCompleted) cs.primary else cs.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isCompleted) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Stream extracted",
                                    tint = cs.onPrimary,
                                    modifier = Modifier.size(24.dp),
                                )
                            } else {
                                CircularProgressIndicator(
                                    strokeWidth = 3.dp,
                                    color = cs.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            AnimatedContent(targetState = isCompleted, label = "extractTitleAnim") { done ->
                                Text(
                                    text = if (done) "Extracted!" else "Extracting Stream…",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    modifier = Modifier.testTag(
                                        if (done) "extraction_status_extracted" else "extraction_status_extracting",
                                    ),
                                )
                            }
                            Text(
                                text = stageText.ifBlank {
                                    if (isCompleted) "Stream ready to play" else "Fetching cookies & resolving clean URL…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // URL Badge
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = cs.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = targetUrl,
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }

                    if (!isCompleted) {
                        // Progress + live telemetry chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (pageProgress in 1..99 && !isDirectUrl) {
                                LinearProgressIndicator(
                                    progress = { pageProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape),
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape),
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TelemetryPill(
                                    text = String.format(Locale.US, "%.1fs", elapsedMs / 1000.0),
                                    containerColor = cs.surfaceContainerHighest,
                                    contentColor = cs.onSurfaceVariant,
                                    mono = true,
                                    tag = "extraction_elapsed_pill",
                                )
                                val activeHits = if (hitsCount > 0) hitsCount else liveSniffedCount
                                if (activeHits > 0) {
                                    TelemetryPill(
                                        text = "$activeHits stream hit${if (activeHits == 1) "" else "s"}",
                                        containerColor = cs.primaryContainer,
                                        contentColor = cs.onPrimaryContainer,
                                        tag = "extraction_hits_pill",
                                    )
                                }
                                if (cookieCount > 0) {
                                    TelemetryPill(
                                        text = "$cookieCount cookie${if (cookieCount == 1) "" else "s"}",
                                        containerColor = cs.secondaryContainer,
                                        contentColor = cs.onSecondaryContainer,
                                        tag = "extraction_cookies_pill",
                                    )
                                }
                            }
                        }
                    }

                    // Non-Touchable WebView Container Box (while extracting) OR Extracted Summary Box
                    if (!isCompleted) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = Color.Black,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(MaterialTheme.shapes.large)
                                .testTag("extraction_webview_locked_box"),
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (isDirectUrl || webViewReleased) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_language),
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(32.dp),
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = when {
                                                isDirectUrl -> "Verifying direct media stream…"
                                                rendererCrashed -> "Browser preview closed — finishing with collected data…"
                                                else -> "Page captured — resolving HD stream…"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White,
                                        )
                                    }
                                } else {
                                    key(nonce) {
                                        AndroidView(
                                        factory = { ctx ->
                                            val hostCtx = ctx.findActivityContext() ?: ctx
                                            WebView(hostCtx).apply {
                                                id = View.generateViewId()
                                                setBackgroundColor(android.graphics.Color.BLACK)
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                    // Keep renderer priority IMPORTANT during active extraction so
                                                    // low-memory devices/emulators don't SIGKILL it mid-harvest.
                                                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                                }
                                                webViewRef = this
                                                isClickable = false
                                                isFocusable = false
                                                isFocusableInTouchMode = false
                                                isLongClickable = false
                                                setOnTouchListener { _, event: MotionEvent ->
                                                    // Block every touch interaction so the user cannot tap/scroll inside
                                                    event.actionMasked != -1
                                                }
                                                val webViewInstance = this
                                                CookieManager.getInstance().apply {
                                                    setAcceptCookie(true)
                                                    setAcceptThirdPartyCookies(webViewInstance, true)
                                                }
                                                settings.apply {
                                                    userAgentString = YouTubeClientHeaders.CHROME_DESKTOP_UA
                                                    javaScriptEnabled = true
                                                    domStorageEnabled = true
                                                    databaseEnabled = false
                                                    blockNetworkImage = false
                                                    loadsImagesAutomatically = true
                                                    allowFileAccess = false
                                                    allowContentAccess = false
                                                    javaScriptCanOpenWindowsAutomatically = false
                                                    setSupportMultipleWindows(false)
                                                    setGeolocationEnabled(false)
                                                    mediaPlaybackRequiresUserGesture = false
                                                    useWideViewPort = true
                                                    loadWithOverviewMode = true
                                                    textZoom = 100
                                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                        safeBrowsingEnabled = false
                                                    }
                                                }
                                                webChromeClient = object : WebChromeClient() {
                                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                        if (!webViewDestroyed.get() && !webViewReleasedFlag.get()) {
                                                            pageProgress = newProgress
                                                            if (newProgress >= 65 && progressPlayTriggered.compareAndSet(false, true)) {
                                                                triggerDesktopPlay(view)
                                                            }
                                                        }
                                                    }

                                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                                        // Prevent HTML5 players from opening a fullscreen video surface inside the dialog
                                                        runCatching { callback?.onCustomViewHidden() }
                                                    }
                                                }
                                                webViewClient = object : WebViewClient() {
                                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                        if (webViewDestroyed.get() || webViewReleasedFlag.get()) return
                                                        if (!url.isNullOrBlank()) {
                                                            runCatching {
                                                                val u = URI(url)
                                                                if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) {
                                                                    observedOrigins.add("${u.scheme}://${u.host}/")
                                                                }
                                                            }
                                                        }
                                                        latestOnStageUpdate("Loading desktop page & collecting cookies…")
                                                    }

                                                    override fun shouldInterceptRequest(
                                                        view: WebView?,
                                                        request: WebResourceRequest?,
                                                    ): WebResourceResponse? {
                                                        if (webViewDestroyed.get() || webViewReleasedFlag.get()) return null
                                                        val reqUrl = request?.url?.toString().orEmpty()
                                                        if (reqUrl.startsWith("http", ignoreCase = true)) {
                                                            runCatching {
                                                                val u = URI(reqUrl)
                                                                if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) {
                                                                    observedOrigins.add("${u.scheme}://${u.host}/")
                                                                }
                                                            }
                                                            val accept = request?.requestHeaders?.entries
                                                                ?.firstOrNull { it.key.equals("Accept", true) }?.value
                                                            if (WebViewCookieHarvester.classifyInterceptedMediaUrl(reqUrl, accept)) {
                                                                val cleaned = WebViewCookieHarvester.stripByteRangeParams(reqUrl)
                                                                val previous = networkUrlMimes.putIfAbsent(cleaned, accept.orEmpty())
                                                                if (previous == null) {
                                                                    sniffedCounter.incrementAndGet()
                                                                }
                                                            }
                                                        }
                                                        return super.shouldInterceptRequest(view, request)
                                                    }

                                                    override fun onPageFinished(view: WebView?, url: String?) {
                                                        if (harvestSent.get() || webViewDestroyed.get() || webViewReleasedFlag.get()) return
                                                        triggerDesktopPlay(view)
                                                        latestOnStageUpdate("Desktop mode · pressing play to load stream…")
                                                        val playRetry = Runnable {
                                                            pendingPlayRunnable.value = null
                                                            if (!harvestSent.get() && !webViewDestroyed.get() && !webViewReleasedFlag.get() && sniffedCounter.get() == 0) {
                                                                triggerDesktopPlay(view)
                                                            }
                                                        }
                                                        pendingPlayRunnable.value = playRetry
                                                        view?.postDelayed(playRetry, 800L)
                                                        val settleMs = if (sniffedCounter.get() > 0) 650L else 2_600L
                                                        scheduleHarvest(view, url ?: targetUrl, settleMs)
                                                    }

                                                    override fun onRenderProcessGone(
                                                        view: WebView?,
                                                        detail: RenderProcessGoneDetail?,
                                                    ): Boolean {
                                                        val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                            detail?.didCrash() == true
                                                        } else {
                                                            true
                                                        }
                                                        Log.w(
                                                            "ExtractionOverlay",
                                                            "WebView renderer gone (didCrash=$crashed); falling back to collected cookies & hits",
                                                        )
                                                        rendererCrashedFlag.set(true)
                                                        webViewReleasedFlag.set(true)
                                                        cancelPendingRunnable(view)
                                                        runCatching { view?.webChromeClient = null }
                                                        runCatching { view?.webViewClient = safeNoOpWebViewClient }
                                                        rendererCrashed = true
                                                        // Flip Compose state so AndroidView unmounts cleanly and invokes onRelease
                                                        // instead of mutating ViewGroup synchronously inside the WebView callback.
                                                        webViewReleased = true
                                                        activeFinalizeHarvest.value?.invoke(null)
                                                        if (!harvestSent.get()) {
                                                            latestOnStageUpdate("Finalizing collected stream data…")
                                                            triggerHarvest(null, targetUrl)
                                                        }
                                                        return true
                                                    }
                                                }
                                                tag = targetUrl
                                                loadUrl(targetUrl)
                                            }
                                        },
                                        update = { wv ->
                                            if (!webViewDestroyed.get() && !webViewReleased && wv.tag != targetUrl && !harvestSent.get()) {
                                                wv.tag = targetUrl
                                                wv.loadUrl(targetUrl)
                                            }
                                        },
                                        onRelease = { wv ->
                                            destroyWebViewSafely(wv)
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }

                                // Compose-level pointer swallow overlay so touches/scrolls never reach WebView
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        },
                                )

                                // Clear visual badge indicating locked extracting state
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Touch disabled while extracting",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Desktop · Touch Locked",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    } else if (extractedMedia != null) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = cs.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val topCandidate = extractedMedia.candidates.firstOrNull()
                                Text(
                                    text = extractedMedia.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TelemetryPill(
                                        text = topCandidate?.label ?: extractedMedia.format,
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    )
                                    if (extractedMedia.extractionSource.isNotBlank()) {
                                        TelemetryPill(
                                            text = extractedMedia.extractionSource,
                                            containerColor = cs.secondaryContainer,
                                            contentColor = cs.onSecondaryContainer,
                                            tag = "extraction_source_pill",
                                        )
                                    }
                                    if (cookieCount > 0) {
                                        TelemetryPill(
                                            text = "$cookieCount cookie${if (cookieCount == 1) "" else "s"}",
                                            containerColor = cs.surfaceContainerHighest,
                                            contentColor = cs.onSurfaceVariant,
                                        )
                                    }
                                    if (extractedMedia.backupCount > 0) {
                                        TelemetryPill(
                                            text = "${extractedMedia.backupCount} backup${if (extractedMedia.backupCount == 1) "" else "s"}",
                                            containerColor = cs.surfaceContainerHighest,
                                            contentColor = cs.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = "Auto-starting ${activeStreamMode.label}…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                                LinearProgressIndicator(
                                    progress = { autoPlayProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape)
                                        .testTag("extraction_autoplay_progress"),
                                )
                            }
                        }
                    }

                    // Actions: Cancel while extracting, or Choose Either Playback Mode / Cancel once extracted
                    if (isCompleted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (activeStreamMode == CastStreamMode.PHONE_AND_CAST) {
                                Button(
                                    onClick = { onPlayInMode(CastStreamMode.PHONE_AND_CAST) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("extraction_play_phone_cast_button"),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Phone + Cast", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                FilledTonalButton(
                                    onClick = { onPlayInMode(CastStreamMode.REMOTE_ONLY) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("extraction_play_remote_only_button"),
                                ) {
                                    Icon(painterResource(R.drawable.ic_tv), contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Link + Remote", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { onPlayInMode(CastStreamMode.PHONE_AND_CAST) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("extraction_play_phone_cast_button"),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Phone + Cast", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = { onPlayInMode(CastStreamMode.REMOTE_ONLY) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("extraction_play_remote_only_button"),
                                ) {
                                    Icon(painterResource(R.drawable.ic_tv), contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Link + Remote", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("extraction_close_button"),
                        ) {
                            Text("Keep Without Auto-Play")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("extraction_cancel_button"),
                        ) {
                            Text("Cancel Extraction")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    mono: Boolean = false,
    tag: String? = null,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = if (mono) JetBrainsMono else null,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
