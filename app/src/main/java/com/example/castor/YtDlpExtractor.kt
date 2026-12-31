package com.example.castor

import android.content.Context
import com.example.model.ExtractedMedia
import com.example.model.StreamCandidate
import com.example.util.DiagnosticLogger
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * On-device yt-dlp stream URL resolver powered by the bundled youtubedl-android library.
 * Uses single-pass multi-client JSON inspection, pairs DASH H.264/VP9 video with compatible
 * AAC/Opus audio when muxed HD/HLS is unavailable, preserves full HTTP headers & cookies,
 * verifies top candidates in parallel via lightweight Range probes, and never blocks user
 * extractions behind background updates.
 */
class YtDlpExtractor(private val appContext: Context) {

    data class UpdateResult(
        val success: Boolean,
        val updated: Boolean,
        val version: String,
        val message: String,
    )

    private val initMutex = Mutex()
    private val execMutex = Mutex()
    private val pendingUserExtracts = AtomicInteger(0)
    @Volatile private var initialized = false

    private val probeClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    internal data class AudioTrack(
        val id: String,
        val url: String,
        val ext: String,
        val acodec: String,
        val tbr: Double,
        val headers: Map<String, String>,
    )

    internal data class RawFmt(
        val id: String,
        val url: String,
        val label: String,
        val format: String,
        val isHls: Boolean,
        val height: Int,
        val referer: String?,
        val userAgent: String?,
        val httpHeaders: Map<String, String>,
        val audioUrl: String? = null,
        val audioHeaders: Map<String, String> = emptyMap(),
        val hasAudio: Boolean = true,
        val sizeBytes: Long?,
        val score: Int,
    )

    private data class ProbeResult(
        val ok: Boolean,
        val statusCode: Int,
        val contentType: String,
        val detail: String,
    )

    suspend fun warmUp() {
        ensureInitialized()
    }

    private suspend fun ensureInitialized(): Result<Unit> = initMutex.withLock {
        if (initialized) return@withLock Result.success(Unit)
        withContext(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            val nativeDir = runCatching { java.io.File(appContext.applicationInfo.nativeLibraryDir) }.getOrNull()
            val hasPy = nativeDir?.let { java.io.File(it, "libpython.so").exists() } == true
            val hasPyZip = nativeDir?.let { java.io.File(it, "libpython.zip.so").exists() } == true
            val hasQjs = nativeDir?.let { java.io.File(it, "libqjs.so").exists() } == true
            DiagnosticLogger.logApp(
                "INFO",
                "YTDLP",
                "Initializing (nativeDir=${nativeDir?.absolutePath ?: "?"}, py=$hasPy, pyZip=$hasPyZip, qjs=$hasQjs)",
            )
            runCatching {
                YoutubeDL.getInstance().init(appContext)
                initialized = true
                val ver = readInstalledVersion()
                DiagnosticLogger.logApp(
                    "OK",
                    "YTDLP",
                    "Embedded yt-dlp initialized in ${System.currentTimeMillis() - t0}ms (ver=$ver)",
                )
            }.onFailure { err ->
                val cause = err.cause
                val topFrame = err.stackTrace.firstOrNull()?.let { "${it.className}.${it.methodName}:${it.lineNumber}" } ?: "?"
                val detail = buildString {
                    append("${err.javaClass.name}: ${err.message ?: "(no message)"}")
                    if (cause != null) {
                        append(" | cause=${cause.javaClass.name}: ${cause.message ?: "(no message)"}")
                    }
                    append(" @ $topFrame")
                }
                DiagnosticLogger.logApp("ERROR", "YTDLP", "Init failed: $detail")
                runCatching {
                    val baseDir = java.io.File(appContext.noBackupFilesDir, "youtubedl-android")
                    if (baseDir.exists()) baseDir.deleteRecursively()
                }
            }
        }
    }

    fun readInstalledVersion(): String {
        val vName = runCatching { YoutubeDL.getInstance().versionName(appContext) }.getOrNull()
        val vCode = runCatching { YoutubeDL.getInstance().version(appContext) }.getOrNull()
        return vName?.takeIf { it.isNotBlank() }
            ?: vCode?.takeIf { it.isNotBlank() }
            ?: "bundled"
    }

    suspend fun updateEngine(isBackground: Boolean = false): UpdateResult = withContext(Dispatchers.IO) {
        if (isBackground && (pendingUserExtracts.get() > 0 || execMutex.isLocked)) {
            return@withContext UpdateResult(
                success = true,
                updated = false,
                version = readInstalledVersion(),
                message = "Deferred yt-dlp auto-update while extraction is active.",
            )
        }
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            val msg = initRes.exceptionOrNull()?.message ?: "Init failed"
            return@withContext UpdateResult(false, false, readInstalledVersion(), "yt-dlp init failed: $msg")
        }
        if (isBackground && (pendingUserExtracts.get() > 0 || execMutex.isLocked)) {
            return@withContext UpdateResult(true, false, readInstalledVersion(), "Deferred yt-dlp auto-update.")
        }
        execMutex.withLock {
            if (isBackground && pendingUserExtracts.get() > 0) {
                return@withLock UpdateResult(true, false, readInstalledVersion(), "Deferred yt-dlp auto-update.")
            }
            val beforeVer = readInstalledVersion()
            DiagnosticLogger.logApp("INFO", "YTDLP", "Checking for yt-dlp update (current=$beforeVer)…")
            return@withLock try {
                val status = YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel._STABLE)
                val afterVer = readInstalledVersion()
                when (status) {
                    YoutubeDL.UpdateStatus.DONE -> {
                        DiagnosticLogger.logApp("OK", "YTDLP", "Updated yt-dlp $beforeVer -> $afterVer")
                        UpdateResult(true, true, afterVer, "Updated yt-dlp to $afterVer")
                    }
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> {
                        DiagnosticLogger.logApp("OK", "YTDLP", "yt-dlp is up to date ($afterVer)")
                        UpdateResult(true, false, afterVer, "yt-dlp is up to date ($afterVer)")
                    }
                    else -> {
                        DiagnosticLogger.logApp("INFO", "YTDLP", "Update check finished ($status, ver=$afterVer)")
                        UpdateResult(true, false, afterVer, "yt-dlp version: $afterVer")
                    }
                }
            } catch (e: Exception) {
                val errMsg = e.message?.take(200) ?: e.javaClass.simpleName
                DiagnosticLogger.logApp("WARN", "YTDLP", "Update check failed: $errMsg")
                UpdateResult(false, false, beforeVer, "yt-dlp update check failed: $errMsg")
            }
        }
    }

    suspend fun extract(
        sourceUrl: String,
        localBaseUrl: String,
        browserContext: BrowserExtractionContext? = null,
        buildProxyUrl: (
            localBase: String,
            target: String,
            ref: String?,
            ua: String?,
            headers: Map<String, String>,
        ) -> String,
    ): Result<ExtractedMedia> = withContext(Dispatchers.IO) {
        pendingUserExtracts.incrementAndGet()
        try {
            val totalStart = System.currentTimeMillis()
            val initRes = ensureInitialized()
            if (initRes.isFailure) {
                val err = initRes.exceptionOrNull()
                val readable = err?.let { "${it.javaClass.simpleName}: ${it.message ?: "init error"}" }
                    ?: "yt-dlp failed to initialize."
                return@withContext Result.failure(IllegalStateException(readable, err))
            }

            val isYt = YouTubeClientHeaders.isYouTubeUrl(sourceUrl)
            val cookieFile = browserContext?.cookiesFilePath?.takeIf { it.isNotBlank() && File(it).isFile && File(it).length() > 0L }
            val hasCookies = cookieFile != null

            data class AttemptPlan(
                val label: String,
                val extractorArgs: String?,
                val includeCookies: Boolean,
                val sourceLabel: String,
            )

            // Single-pass consolidated client queries (never split `-g` video/audio calls).
            // IMPORTANT: yt-dlp skips `android_vr`/`ios` when --cookies is passed, so when browser cookies
            // are available on YouTube we query cookie-respecting web clients first and fall back to a
            // clean cookieless `ios,android_vr` pass if pass 1 fails or only yields <= 480p.
            val attempts: List<AttemptPlan> = when {
                isYt && hasCookies -> listOf(
                    AttemptPlan(
                        label = "yt:cookies+safari+mweb+web",
                        extractorArgs = "youtube:player_client=web_safari,mweb,web",
                        includeCookies = true,
                        sourceLabel = "yt-dlp + cookies",
                    ),
                    AttemptPlan(
                        label = "yt:cookieless+ios+vr",
                        extractorArgs = "youtube:player_client=ios,android_vr",
                        includeCookies = false,
                        sourceLabel = "yt-dlp (cookieless)",
                    ),
                )
                isYt -> listOf(
                    AttemptPlan(
                        label = "yt:ios+vr+safari",
                        extractorArgs = "youtube:player_client=ios,android_vr,web_safari",
                        includeCookies = false,
                        sourceLabel = "yt-dlp",
                    ),
                    AttemptPlan(
                        label = "yt:tv+android+mweb",
                        extractorArgs = "youtube:player_client=tv,android,mweb",
                        includeCookies = false,
                        sourceLabel = "yt-dlp",
                    ),
                )
                else -> listOf(
                    AttemptPlan(
                        label = "default",
                        extractorArgs = null,
                        includeCookies = hasCookies,
                        sourceLabel = if (hasCookies) "yt-dlp + cookies" else "yt-dlp",
                    ),
                )
            }

            DiagnosticLogger.logApp(
                "INFO",
                "YTDLP",
                "Resolving URL: $sourceUrl (isYouTube=$isYt, cookies=$hasCookies, scriptCands=${browserContext?.scriptCandidates?.size ?: 0}, netCands=${browserContext?.networkCandidates?.size ?: 0}, ver=${readInstalledVersion()})",
            )

            var lastErrorMsg = ""
            var bestTitle = browserContext?.capturedTitle?.takeIf { it.isNotBlank() } ?: "Cast Video"
            var bestThumbnail: String? = browserContext?.capturedThumbnail?.takeIf { it.startsWith("http", true) }
            val collected = mutableListOf<RawFmt>()
            val verifiedPlayable = mutableListOf<RawFmt>()
            val probedKeys = mutableSetOf<String>()
            val ytSeenUrls = linkedSetOf<String>()
            val sourceByUrl = hashMapOf<String, String>()

            // Keep browser candidates separate so they never shadow richer yt-dlp metadata via seenUrls.
            val browserSeeded = seedBrowserCandidates(browserContext, linkedSetOf())
            browserSeeded.forEach { sourceByUrl.putIfAbsent(it.url, "Browser script") }

            for ((attemptIdx, plan) in attempts.withIndex()) {
                currentCoroutineContext().ensureActive()
                val attemptResult = execMutex.withLock {
                    currentCoroutineContext().ensureActive()
                    runSingleAttempt(
                        sourceUrl = sourceUrl,
                        attemptLabel = plan.label,
                        extractorArgs = plan.extractorArgs,
                        browserContext = browserContext,
                        includeCookies = plan.includeCookies,
                        seenUrls = ytSeenUrls,
                    )
                }
                if (attemptResult.title.isNotBlank()) bestTitle = attemptResult.title
                if (bestThumbnail == null && attemptResult.thumbnail != null) bestThumbnail = attemptResult.thumbnail
                attemptResult.formats.forEach { sourceByUrl[it.url] = plan.sourceLabel }

                val ytUrlsThisPass = attemptResult.formats.mapTo(hashSetOf()) { it.url }
                val missingBrowserCands = if (attemptIdx == 0 && browserSeeded.isNotEmpty()) {
                    browserSeeded.filterNot { it.url in ytUrlsThisPass || it.url in ytSeenUrls }
                } else {
                    emptyList()
                }
                val mergedBatch = attemptResult.formats + missingBrowserCands

                if (mergedBatch.isNotEmpty()) {
                    val enriched = enrichWithBrowserContext(mergedBatch, browserContext)
                    collected.addAll(enriched)
                    // Probe top distinct candidates in parallel (max 4 per pass, tight timeouts)
                    val toProbe = enriched
                        .sortedByDescending { it.score }
                        .filter { probedKeys.add("${it.url}|${it.audioUrl.orEmpty()}") }
                        .take(4)

                    if (toProbe.isNotEmpty()) {
                        currentCoroutineContext().ensureActive()
                        val probeResults = coroutineScope {
                            toProbe.map { rf ->
                                async(Dispatchers.IO) { rf to probeCandidate(rf) }
                            }.awaitAll()
                        }
                        for ((rf, probe) in probeResults) {
                            DiagnosticLogger.logApp(
                                if (probe.ok) "OK" else "WARN",
                                "YTDLP",
                                "[PROBE] id=${rf.id} ${rf.label} -> ${probe.detail}",
                            )
                            if (probe.ok) {
                                verifiedPlayable.add(rf)
                            }
                        }
                    }

                    val hasVerifiedHdWithAudio = verifiedPlayable.any { rf ->
                        rf.hasAudio && rf.height >= 720 && (!isYt || !rf.id.startsWith("web-"))
                    }
                    // On YouTube, never stop early at <= 480p or on a browser-only guess: let the fallback pass try for real HD!
                    val nonYtCleanComplete = !isYt &&
                        attemptIdx == 0 &&
                        verifiedPlayable.any { it.hasAudio } &&
                        attemptResult.errorSummary == null
                    if (hasVerifiedHdWithAudio || nonYtCleanComplete) {
                        break
                    }
                }
                if (!attemptResult.errorSummary.isNullOrBlank()) {
                    lastErrorMsg = attemptResult.errorSummary
                }
            }

            // If yt-dlp passes yielded nothing usable, still try any unprobed browser-captured candidates
            if (collected.isEmpty() && browserSeeded.isNotEmpty()) {
                val enrichedSeeded = enrichWithBrowserContext(browserSeeded, browserContext)
                collected.addAll(enrichedSeeded)
                val probeResults = coroutineScope {
                    enrichedSeeded.take(4).map { rf ->
                        async(Dispatchers.IO) { rf to probeCandidate(rf) }
                    }.awaitAll()
                }
                probeResults.forEach { (rf, probe) ->
                    if (probe.ok) verifiedPlayable.add(rf)
                }
            }

            if (collected.isEmpty()) {
                val finalErr = cleanErrorMessage(
                    lastErrorMsg.ifBlank {
                        "yt-dlp found this page but no direct playable stream URLs were available."
                    },
                )
                DiagnosticLogger.logApp("ERROR", "YTDLP", "No playable formats resolved for $sourceUrl: $finalErr")
                return@withContext Result.failure(IllegalStateException(finalErr))
            }

            val verifiedKeys = verifiedPlayable.mapTo(mutableSetOf()) { "${it.url}|${it.audioUrl.orEmpty()}" }
            val sorted = (
                verifiedPlayable.sortedByDescending { it.score } +
                    collected.filterNot { "${it.url}|${it.audioUrl.orEmpty()}" in verifiedKeys }
                        .sortedByDescending { it.score }
                ).take(12)
            val best = sorted.first()
            val anyVerified = verifiedPlayable.isNotEmpty()
            if (!anyVerified) {
                DiagnosticLogger.logApp(
                    "WARN",
                    "YTDLP",
                    "All probed candidates failed HTTP check; falling back to top resolved URL id=${best.id} (${best.label})",
                )
            }

            val candidates = sorted.map { rf ->
                StreamCandidate(
                    url = rf.url,
                    label = rf.label,
                    format = rf.format,
                    isHls = rf.isHls,
                    refererUrl = rf.referer,
                    userAgent = rf.userAgent,
                    httpHeaders = rf.httpHeaders,
                    audioUrl = rf.audioUrl,
                    audioHeaders = rf.audioHeaders,
                    height = rf.height,
                    hasAudio = rf.hasAudio,
                )
            }
            val mimeType = YouTubeClientHeaders.mimeTypeForFormat(best.format, best.isHls)
            val totalElapsed = System.currentTimeMillis() - totalStart

            val winningSource = sourceByUrl[best.url] ?: if (hasCookies) "yt-dlp + cookies" else "yt-dlp"
            DiagnosticLogger.logApp(
                if (anyVerified) "OK" else "WARN",
                "YTDLP",
                "Resolved \"$bestTitle\" via $winningSource -> ${best.label} [id=${best.id}, verified=$anyVerified, paired=${best.audioUrl != null}] in ${totalElapsed}ms (${candidates.size} source${if (candidates.size == 1) "" else "s"})",
            )

            return@withContext Result.success(
                ExtractedMedia(
                    sourceUrl = sourceUrl,
                    streamUrl = best.url,
                    proxyUrl = buildProxyUrl(localBaseUrl, best.url, best.referer, best.userAgent, best.httpHeaders),
                    title = bestTitle,
                    format = best.format,
                    contentType = mimeType,
                    isHls = best.isHls,
                    useProxy = true,
                    refererUrl = best.referer,
                    userAgent = best.userAgent,
                    httpHeaders = best.httpHeaders,
                    audioUrl = best.audioUrl,
                    audioProxyUrl = best.audioUrl?.let { aUrl ->
                        buildProxyUrl(
                            localBaseUrl,
                            aUrl,
                            ProxyHeaderStore.headerIgnoreCase(best.audioHeaders, "Referer"),
                            ProxyHeaderStore.headerIgnoreCase(best.audioHeaders, "User-Agent") ?: best.userAgent,
                            best.audioHeaders,
                        )
                    },
                    audioHeaders = best.audioHeaders,
                    sizeBytes = best.sizeBytes,
                    thumbnailUrl = bestThumbnail,
                    candidates = candidates,
                    extractionSource = winningSource,
                ),
            )
        } finally {
            pendingUserExtracts.decrementAndGet()
        }
    }

    private fun seedBrowserCandidates(
        ctx: BrowserExtractionContext?,
        seenUrls: MutableSet<String>,
    ): List<RawFmt> {
        if (ctx == null) return emptyList()
        val combined = ctx.scriptCandidates + ctx.networkCandidates
        if (combined.isEmpty()) return emptyList()
        val seeded = mutableListOf<RawFmt>()
        combined.forEachIndexed { idx, c ->
            if (!seenUrls.add(c.url)) return@forEachIndexed
            val h = if (c.height > 0) c.height else if (c.isHls) 720 else 360
            val baseScore = when {
                c.hasAudio && !c.isHls && c.audioUrl == null && h >= 720 -> 290_000 + h * 100
                c.isHls && h >= 720 -> 270_000 + h * 100
                c.hasAudio && c.audioUrl != null && h >= 720 -> 230_000 + h * 100
                c.hasAudio && !c.isHls -> 150_000 + h * 100
                c.isHls -> 135_000 + h * 100
                c.hasAudio -> 95_000 + h * 100
                else -> 8_000 + h * 10
            }
            seeded.add(
                RawFmt(
                    id = "web-${idx + 1}",
                    url = c.url,
                    label = c.label,
                    format = c.format,
                    isHls = c.isHls,
                    height = c.height,
                    referer = c.refererUrl ?: ctx.refererUrl,
                    userAgent = c.userAgent ?: ctx.userAgent,
                    httpHeaders = c.httpHeaders,
                    audioUrl = c.audioUrl,
                    audioHeaders = c.audioHeaders,
                    hasAudio = c.hasAudio,
                    sizeBytes = null,
                    score = baseScore,
                ),
            )
        }
        return seeded
    }

    private fun enrichWithBrowserContext(
        formats: List<RawFmt>,
        ctx: BrowserExtractionContext?,
    ): List<RawFmt> {
        if (ctx == null) return formats
        val cookieHeader = ctx.cookieHeader?.takeIf { it.isNotBlank() }
        val uaFallback = ctx.userAgent?.takeIf { it.isNotBlank() }
        val refFallback = ctx.refererUrl?.takeIf { it.isNotBlank() }
        return formats.map { rf ->
            val merged = linkedMapOf<String, String>()
            merged.putAll(rf.httpHeaders)
            if (cookieHeader != null &&
                !YouTubeClientHeaders.isGoogleVideoUrl(rf.url) &&
                ProxyHeaderStore.headerIgnoreCase(merged, "Cookie") == null
            ) {
                merged["Cookie"] = cookieHeader
            }
            if (uaFallback != null && ProxyHeaderStore.headerIgnoreCase(merged, "User-Agent") == null) {
                merged["User-Agent"] = YouTubeClientHeaders.detectClientUserAgent(rf.url) ?: uaFallback
            }
            if (refFallback != null &&
                !YouTubeClientHeaders.isGoogleVideoUrl(rf.url) &&
                ProxyHeaderStore.headerIgnoreCase(merged, "Referer") == null
            ) {
                merged["Referer"] = refFallback
            }
            val clean = ProxyHeaderStore.sanitizeHeaders(merged, rf.url)
            val cleanAudio = if (!rf.audioUrl.isNullOrBlank()) {
                val aMerged = linkedMapOf<String, String>()
                aMerged.putAll(rf.audioHeaders)
                if (cookieHeader != null &&
                    !YouTubeClientHeaders.isGoogleVideoUrl(rf.audioUrl) &&
                    ProxyHeaderStore.headerIgnoreCase(aMerged, "Cookie") == null
                ) {
                    aMerged["Cookie"] = cookieHeader
                }
                ProxyHeaderStore.sanitizeHeaders(aMerged, rf.audioUrl)
            } else {
                rf.audioHeaders
            }
            rf.copy(
                referer = ProxyHeaderStore.headerIgnoreCase(clean, "Referer") ?: rf.referer,
                userAgent = ProxyHeaderStore.headerIgnoreCase(clean, "User-Agent") ?: rf.userAgent,
                httpHeaders = clean,
                audioHeaders = cleanAudio,
            )
        }
    }

    private suspend fun probeCandidate(rf: RawFmt): ProbeResult = coroutineScope {
        val videoDeferred = async(Dispatchers.IO) {
            probeUrl(rf.url, rf.isHls, rf.httpHeaders, rf.referer, rf.userAgent)
        }
        val audioDeferred = rf.audioUrl?.let { aUrl ->
            async(Dispatchers.IO) {
                probeUrl(
                    url = aUrl,
                    isHls = false,
                    headers = rf.audioHeaders,
                    fallbackReferer = ProxyHeaderStore.headerIgnoreCase(rf.audioHeaders, "Referer"),
                    fallbackUa = ProxyHeaderStore.headerIgnoreCase(rf.audioHeaders, "User-Agent") ?: rf.userAgent,
                )
            }
        }
        val vRes = videoDeferred.await()
        if (!vRes.ok || audioDeferred == null) return@coroutineScope vRes
        val aRes = audioDeferred.await()
        if (!aRes.ok) {
            return@coroutineScope ProbeResult(
                ok = false,
                statusCode = aRes.statusCode,
                contentType = aRes.contentType,
                detail = "video OK + audio FAIL (${aRes.detail})",
            )
        }
        ProbeResult(true, vRes.statusCode, vRes.contentType, "${vRes.detail} + audio OK")
    }

    private fun probeUrl(
        url: String,
        isHls: Boolean,
        headers: Map<String, String>,
        fallbackReferer: String?,
        fallbackUa: String?,
    ): ProbeResult {
        val ua = ProxyHeaderStore.headerIgnoreCase(headers, "User-Agent")
            ?: fallbackUa?.takeIf { it.isNotBlank() }
            ?: YouTubeClientHeaders.detectClientUserAgent(url)
            ?: YouTubeClientHeaders.CHROME_DESKTOP_UA
        val maxSampleBytes = if (isHls) 1024 else 16
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("Range", if (isHls) "bytes=0-1023" else "bytes=0-15")
            for ((k, v) in headers) {
                if (k.equals("User-Agent", true)) continue
                reqBuilder.header(k, v)
            }
            if (!fallbackReferer.isNullOrBlank() && ProxyHeaderStore.headerIgnoreCase(headers, "Referer") == null) {
                reqBuilder.header("Referer", fallbackReferer)
            }
            val t0 = System.currentTimeMillis()
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                val ms = System.currentTimeMillis() - t0
                val ct = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                val code = resp.code
                val okStatus = code == 200 || code == 206
                val bodySample = readCappedBytes(resp.body?.byteStream(), if (okStatus) maxSampleBytes else 256)
                if (!okStatus) {
                    val snippet = String(bodySample, Charsets.UTF_8).replace(Regex("\\s+"), " ").trim().take(80)
                    return ProbeResult(false, code, ct, "HTTP $code (${ms}ms) ct=$ct ${if (snippet.isNotEmpty()) "body=$snippet" else ""}")
                }
                if (isHls) {
                    val txt = String(bodySample, Charsets.UTF_8).trimStart()
                    val isM3u = txt.startsWith("#EXTM3U") || ct.contains("mpegurl")
                    return ProbeResult(isM3u, code, ct, "HTTP $code (${ms}ms) ct=$ct m3u=$isM3u")
                }
                val isTextError = ct.startsWith("text/") || ct.contains("json") || ct.contains("xml")
                if (isTextError || bodySample.isEmpty()) {
                    return ProbeResult(false, code, ct, "HTTP $code (${ms}ms) unexpected ct=$ct bytes=${bodySample.size}")
                }
                val hexHead = bodySample.take(8).joinToString("") { "%02x".format(it) }
                ProbeResult(true, code, ct, "HTTP $code (${ms}ms) ct=$ct magic=$hexHead")
            }
        } catch (e: Exception) {
            ProbeResult(false, 0, "", "IO ${e.javaClass.simpleName}: ${e.message?.take(80)}")
        }
    }

    private data class AttemptResult(
        val title: String = "",
        val thumbnail: String? = null,
        val formats: List<RawFmt> = emptyList(),
        val errorSummary: String? = null,
    )

    private fun runSingleAttempt(
        sourceUrl: String,
        attemptLabel: String,
        extractorArgs: String?,
        browserContext: BrowserExtractionContext?,
        includeCookies: Boolean,
        seenUrls: MutableSet<String>,
    ): AttemptResult {
        val t0 = System.currentTimeMillis()
        return try {
            val req = buildYtDlpRequest(
                sourceUrl = sourceUrl,
                extractorArgs = extractorArgs,
                browserContext = browserContext,
                verbose = DiagnosticLogger.isEnabled,
                includeCookies = includeCookies,
            )
            val response = YoutubeDL.getInstance().execute(req)
            val execMs = System.currentTimeMillis() - t0
            logStderrHighlights(attemptLabel, response.err, response.exitCode, execMs)

            val rawJson = response.out.trim()
            if (rawJson.isEmpty()) {
                val hint = extractInterestingStderr(response.err)
                    ?: "No stream metadata returned (exit=${response.exitCode})."
                return AttemptResult(errorSummary = hint)
            }

            val parsed = parseInfoJson(rawJson, seenUrls)
            val maxH = parsed.formats.maxOfOrNull { it.height } ?: 0
            DiagnosticLogger.logApp(
                if (parsed.formats.isNotEmpty()) "INFO" else "WARN",
                "YTDLP",
                "[$attemptLabel] (${execMs}ms) totalFormats=${parsed.totalFormats}, usable=${parsed.formats.size}, maxH=${maxH}p, sample=[${parsed.sampleSummaries.take(12).joinToString(", ")}]",
            )

            AttemptResult(
                title = parsed.title,
                thumbnail = parsed.thumbnail,
                formats = parsed.formats,
                errorSummary = if (parsed.formats.isEmpty() || maxH <= 360) extractInterestingStderr(response.err) else null,
            )
        } catch (e: Exception) {
            val execMs = System.currentTimeMillis() - t0
            val detail = e.message.orEmpty()
            DiagnosticLogger.logApp("WARN", "YTDLP", "[$attemptLabel] (${execMs}ms) threw ${e.javaClass.simpleName}: ${detail.take(400)}")
            AttemptResult(errorSummary = detail)
        }
    }

    internal data class ParsedInfo(
        val title: String,
        val thumbnail: String?,
        val totalFormats: Int,
        val formats: List<RawFmt>,
        val sampleSummaries: List<String>,
    )

    internal companion object {
        internal fun buildYtDlpRequest(
            sourceUrl: String,
            extractorArgs: String?,
            browserContext: BrowserExtractionContext?,
            verbose: Boolean,
            includeCookies: Boolean = true,
        ): YoutubeDLRequest = YoutubeDLRequest(sourceUrl).apply {
            addOption("--no-playlist")
            addOption("--dump-single-json")
            addOption("--skip-download")
            addOption("--ignore-no-formats-error")
            addOption("--no-check-certificates")
            addOption("--socket-timeout", "8")
            addOption("--extractor-retries", "1")
            val cookiePath = if (includeCookies) {
                browserContext?.cookiesFilePath?.takeIf {
                    it.isNotBlank() && File(it).isFile && File(it).length() > 0L
                }
            } else null
            if (cookiePath != null) {
                addOption("--cookies", cookiePath)
            }
            val ua = browserContext?.userAgent?.takeIf { it.isNotBlank() }
            if (ua != null) {
                addOption("--user-agent", ua)
            }
            val ref = browserContext?.refererUrl?.takeIf { it.isNotBlank() }
            if (ref != null && !YouTubeClientHeaders.isYouTubeUrl(sourceUrl)) {
                addOption("--referer", ref)
            }
            if (verbose) {
                addOption("--verbose")
            }
            if (!extractorArgs.isNullOrBlank()) {
                addOption("--extractor-args", extractorArgs)
            }
        }
        internal fun readCappedBytes(stream: InputStream?, maxBytes: Int): ByteArray {
            if (stream == null || maxBytes <= 0) return ByteArray(0)
            val buf = ByteArray(maxBytes)
            var total = 0
            while (total < maxBytes) {
                val r = stream.read(buf, total, maxBytes - total)
                if (r == -1) break
                total += r
            }
            return if (total == buf.size) buf else buf.copyOf(total)
        }

        internal fun JSONObject.optNonNullString(key: String, fallback: String = ""): String {
            if (!has(key) || isNull(key)) return fallback
            return optString(key, fallback).takeUnless { it == "null" } ?: fallback
        }

        private data class PendingVideo(
            val id: String,
            val url: String,
            val cleanExt: String,
            val fmt: String,
            val isHls: Boolean,
            val height: Int,
            val vcodec: String,
            val acodec: String,
            val fps: Double,
            val tbr: Double,
            val hasVideo: Boolean,
            val hasAudio: Boolean,
            val headers: Map<String, String>,
            val sizeBytes: Long?,
            val note: String,
        )

        internal fun parseInfoJson(rawJson: String, seenUrls: MutableSet<String>): ParsedInfo {
            val trimmed = rawJson.trim()
            val jsonPayload = if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                trimmed
            } else {
                trimmed.lineSequence().lastOrNull { it.trimStart().startsWith("{") } ?: trimmed
            }
            val rootInfo = JSONObject(jsonPayload)
            val info = unwrapEntry(rootInfo)

            val title = info.optNonNullString("title").trim()
            val thumbnail = info.optNonNullString("thumbnail").takeIf { it.startsWith("http", true) }
            val topHeadersObj = info.optJSONObject("http_headers")
            val topCookies = info.optNonNullString("cookies").takeIf { it.isNotBlank() }

            val pendingVideos = mutableListOf<PendingVideo>()
            val audioTracks = mutableListOf<AudioTrack>()
            val rawFormatSummaries = mutableListOf<String>()

            fun inspectFormat(
                id: String,
                url: String?,
                ext: String,
                protocol: String,
                height: Int,
                vcodec: String,
                acodec: String,
                fps: Double,
                tbr: Double,
                headersObj: JSONObject?,
                cookiesStr: String?,
                sizeBytes: Long?,
                note: String = "",
            ) {
                if (url.isNullOrBlank() || !url.startsWith("http", true)) return
                val cleanExt = ext.lowercase(Locale.US)
                if (cleanExt == "mhtml" || protocol.equals("mhtml", true)) return

                val isHls = protocol.contains("m3u8", true) ||
                    cleanExt == "m3u8" ||
                    url.substringBefore('?').endsWith(".m3u8", true)
                val isDash = protocol.contains("dash", true) || cleanExt == "mpd"
                val hasVideo = vcodec.isNotBlank() && !vcodec.equals("none", true)
                val hasAudio = acodec.isNotBlank() && !acodec.equals("none", true)

                val mergedHeaders = collectMergedHeaders(
                    topHeaders = topHeadersObj,
                    fmtHeaders = headersObj,
                    topCookies = topCookies,
                    fmtCookies = cookiesStr,
                    url = url,
                )

                // Separate audio-only track: keep it so we can pair HD DASH video (e.g. 1080p avc1 + m4a)
                if (!hasVideo && !isHls && (vcodec.equals("none", true) || hasAudio)) {
                    if (hasAudio && !isDash) {
                        audioTracks.add(
                            AudioTrack(
                                id = id,
                                url = url,
                                ext = cleanExt,
                                acodec = acodec,
                                tbr = tbr,
                                headers = mergedHeaders,
                            ),
                        )
                    }
                    return
                }
                if (isDash && !hasVideo && !isHls) return
                if (!seenUrls.add(url)) return

                val fmt = when {
                    isHls -> "HLS"
                    cleanExt == "webm" -> "WEBM"
                    cleanExt == "mov" -> "MOV"
                    cleanExt == "mkv" -> "MKV"
                    else -> "MP4"
                }

                pendingVideos.add(
                    PendingVideo(
                        id = id,
                        url = url,
                        cleanExt = cleanExt,
                        fmt = fmt,
                        isHls = isHls,
                        height = height,
                        vcodec = vcodec,
                        acodec = acodec,
                        fps = fps,
                        tbr = tbr,
                        hasVideo = hasVideo,
                        hasAudio = hasAudio,
                        headers = mergedHeaders,
                        sizeBytes = sizeBytes?.takeIf { it > 0L },
                        note = note,
                    ),
                )
            }

            val topUrl = info.optNonNullString("url").takeIf { it.isNotBlank() }
            if (topUrl != null) {
                inspectFormat(
                    id = info.optNonNullString("format_id", "top"),
                    url = topUrl,
                    ext = info.optNonNullString("ext", "mp4"),
                    protocol = info.optNonNullString("protocol", ""),
                    height = info.optInt("height", 0),
                    vcodec = info.optNonNullString("vcodec", ""),
                    acodec = info.optNonNullString("acodec", ""),
                    fps = info.optDouble("fps", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                    tbr = info.optDouble("tbr", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                    headersObj = topHeadersObj,
                    cookiesStr = topCookies,
                    sizeBytes = info.optLong("filesize", -1L).takeIf { it > 0 }
                        ?: info.optLong("filesize_approx", -1L).takeIf { it > 0 },
                    note = "Direct",
                )
            }

            val hlsManifestUrl = info.optNonNullString("hls_manifest_url").ifBlank {
                info.optNonNullString("manifest_url").takeIf { it.contains("m3u8", true) }.orEmpty()
            }
            if (hlsManifestUrl.isNotBlank()) {
                inspectFormat(
                    id = "hls-master",
                    url = hlsManifestUrl,
                    ext = "m3u8",
                    protocol = "m3u8_native",
                    height = info.optInt("height", 720).coerceAtLeast(720),
                    vcodec = "avc1",
                    acodec = "mp4a",
                    fps = 30.0,
                    tbr = 0.0,
                    headersObj = topHeadersObj,
                    cookiesStr = topCookies,
                    sizeBytes = null,
                    note = "Master",
                )
            }

            val formatsArr = info.optJSONArray("formats")
            if (formatsArr != null) {
                for (i in 0 until formatsArr.length()) {
                    val f = formatsArr.optJSONObject(i) ?: continue
                    val fid = f.optNonNullString("format_id", "#$i")
                    val ext = f.optNonNullString("ext", "mp4")
                    val proto = f.optNonNullString("protocol", "")
                    val vc = f.optNonNullString("vcodec", "")
                    val ac = f.optNonNullString("acodec", "")
                    val h = f.optInt("height", 0)
                    val fps = f.optDouble("fps", 0.0).takeUnless { it.isNaN() } ?: 0.0
                    val tbr = f.optDouble("tbr", 0.0).takeUnless { it.isNaN() } ?: 0.0
                    rawFormatSummaries.add("$fid:$ext:$proto:${vc.take(8)}:${ac.take(8)}:${h}p")
                    inspectFormat(
                        id = fid,
                        url = f.optNonNullString("url"),
                        ext = ext,
                        protocol = proto,
                        height = h,
                        vcodec = vc,
                        acodec = ac,
                        fps = fps,
                        tbr = tbr,
                        headersObj = f.optJSONObject("http_headers"),
                        cookiesStr = f.optNonNullString("cookies").takeIf { it.isNotBlank() },
                        sizeBytes = f.optLong("filesize", -1L).takeIf { it > 0 }
                            ?: f.optLong("filesize_approx", -1L).takeIf { it > 0 },
                        note = f.optNonNullString("format_note", ""),
                    )
                }
            }

            val found = pendingVideos.map { pv ->
                val isSelfMuxed = (pv.hasVideo && pv.hasAudio) ||
                    (pv.vcodec.isBlank() && pv.acodec.isBlank()) ||
                    (pv.isHls && (pv.hasAudio || pv.acodec.isBlank()))

                val pairedAudio = if (!isSelfMuxed && !pv.isHls && pv.hasVideo && !pv.hasAudio) {
                    pickBestAudioFor(pv.fmt, audioTracks)
                } else {
                    null
                }
                val hasEffectiveAudio = isSelfMuxed || pairedAudio != null

                val ref = ProxyHeaderStore.headerIgnoreCase(pv.headers, "Referer")
                val ua = ProxyHeaderStore.headerIgnoreCase(pv.headers, "User-Agent")
                    ?: YouTubeClientHeaders.detectClientUserAgent(pv.url)
                val finalHeaders = if (ua != null && ProxyHeaderStore.headerIgnoreCase(pv.headers, "User-Agent") == null) {
                    pv.headers + ("User-Agent" to ua)
                } else {
                    pv.headers
                }

                val effectiveHeight = when {
                    pv.height > 0 -> pv.height
                    pv.isHls -> 720
                    else -> 360
                }
                val codecLower = pv.vcodec.lowercase(Locale.US)
                val codecBonus = when {
                    codecLower.contains("avc") || codecLower.contains("h264") -> 45
                    codecLower.contains("hvc") || codecLower.contains("hev") || codecLower.contains("hevc") -> 25
                    codecLower.contains("vp9") || codecLower.contains("vp09") -> 15
                    codecLower.contains("av01") || codecLower.contains("av1") -> 0
                    else -> 20
                }
                val fpsBonus = if (pv.fps >= 50.0) 5 else 0
                val brBonus = (pv.tbr / 1000.0).toInt().coerceIn(0, 4)
                // Cap >1080p VP9/AV1 base score at 1080 so 1080p H.264 wins default playback for smooth HW decoding on phones/TVs.
                val autoHeightScore = if (effectiveHeight > 1080 && (codecLower.contains("av01") || codecLower.contains("av1"))) {
                    1080
                } else {
                    effectiveHeight
                }

                val score = when {
                    isSelfMuxed && !pv.isHls && pv.fmt == "MP4" && effectiveHeight >= 720 ->
                        320_000 + autoHeightScore * 100 + codecBonus + fpsBonus + brBonus
                    pv.isHls && effectiveHeight >= 720 ->
                        280_000 + autoHeightScore * 100 + codecBonus + fpsBonus + brBonus
                    pairedAudio != null && pv.fmt == "MP4" && effectiveHeight >= 720 ->
                        240_000 + autoHeightScore * 100 + codecBonus + fpsBonus + brBonus
                    pairedAudio != null && pv.fmt == "WEBM" && effectiveHeight >= 720 ->
                        220_000 + autoHeightScore * 100 + codecBonus + fpsBonus + brBonus
                    isSelfMuxed && !pv.isHls && pv.fmt == "MP4" ->
                        160_000 + autoHeightScore * 100 + codecBonus
                    pv.isHls ->
                        140_000 + autoHeightScore * 100 + codecBonus
                    pairedAudio != null ->
                        100_000 + autoHeightScore * 100 + codecBonus
                    isSelfMuxed && pv.fmt == "WEBM" ->
                        80_000 + autoHeightScore * 100 + codecBonus
                    else ->
                        10_000 + autoHeightScore * 10 + codecBonus
                }

                val resTag = if (pv.height > 0) "${pv.height}p" else pv.note.ifBlank { "Auto" }
                val label = when {
                    pv.isHls -> "$resTag · HLS"
                    pairedAudio != null -> {
                        val aTag = if (pairedAudio.ext == "m4a" || pairedAudio.acodec.contains("mp4a", true)) "AAC" else "Audio"
                        "$resTag · ${pv.fmt}+$aTag"
                    }
                    pv.hasVideo && !pv.hasAudio -> "$resTag · ${pv.fmt} (video only)"
                    else -> "$resTag · ${pv.fmt}"
                }

                RawFmt(
                    id = if (pairedAudio != null) "${pv.id}+${pairedAudio.id}" else pv.id,
                    url = pv.url,
                    label = label,
                    format = pv.fmt,
                    isHls = pv.isHls,
                    height = pv.height,
                    referer = ref,
                    userAgent = ua,
                    httpHeaders = finalHeaders,
                    audioUrl = pairedAudio?.url,
                    audioHeaders = pairedAudio?.headers.orEmpty(),
                    hasAudio = hasEffectiveAudio,
                    sizeBytes = pv.sizeBytes,
                    score = score,
                )
            }

            return ParsedInfo(
                title = title,
                thumbnail = thumbnail,
                totalFormats = formatsArr?.length() ?: 0,
                formats = found,
                sampleSummaries = rawFormatSummaries,
            )
        }

        private fun pickBestAudioFor(videoFmt: String, tracks: List<AudioTrack>): AudioTrack? {
            if (tracks.isEmpty()) return null
            val preferM4a = videoFmt.equals("MP4", true) || videoFmt.equals("MOV", true)
            return tracks.maxByOrNull { tr ->
                val isM4a = tr.ext == "m4a" || tr.acodec.contains("mp4a", true) || tr.acodec.contains("aac", true)
                val isOpus = tr.ext == "webm" || tr.acodec.contains("opus", true)
                val containerMatch = when {
                    preferM4a && isM4a -> 10_000
                    !preferM4a && isOpus -> 10_000
                    isM4a -> 5_000
                    else -> 1_000
                }
                // Prefer standard 96-192kbps AAC/Opus cleanly
                containerMatch + tr.tbr.toInt().coerceIn(0, 320)
            }
        }

        private fun collectMergedHeaders(
            topHeaders: JSONObject?,
            fmtHeaders: JSONObject?,
            topCookies: String?,
            fmtCookies: String?,
            url: String,
        ): Map<String, String> {
            val raw = linkedMapOf<String, String>()
            fun absorb(obj: JSONObject?) {
                if (obj == null) return
                obj.keys().forEach { k ->
                    val v = obj.optNonNullString(k)
                    if (v.isNotBlank()) raw[k] = v
                }
            }
            absorb(topHeaders)
            absorb(fmtHeaders)
            val cookieVal = fmtCookies ?: topCookies
            if (!cookieVal.isNullOrBlank() && raw.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                raw["Cookie"] = cookieVal
            }
            return ProxyHeaderStore.sanitizeHeaders(raw, url)
        }

        private fun unwrapEntry(root: JSONObject): JSONObject {
            val entries = root.optJSONArray("entries")
            if (entries != null && entries.length() > 0) {
                entries.optJSONObject(0)?.let { return it }
            }
            return root
        }
    }

    private fun logStderrHighlights(attemptLabel: String, err: String, exitCode: Int, execMs: Long) {
        if (err.isBlank()) {
            DiagnosticLogger.logApp("INFO", "YTDLP", "[$attemptLabel] exit=$exitCode (${execMs}ms, empty stderr)")
            return
        }
        val interesting = err.lineSequence()
            .map { it.trim() }
            .filter {
                it.contains("ERROR:", true) ||
                    it.contains("WARNING:", true) ||
                    it.contains("quickjs", true) ||
                    it.contains("ejs", true) ||
                    it.contains("challenge", true) ||
                    it.contains("Extracting", true) ||
                    it.contains("Downloading", true) ||
                    it.contains("player", true)
            }
            .take(8)
            .toList()
        if (interesting.isNotEmpty()) {
            DiagnosticLogger.logApp(
                "INFO",
                "YTDLP",
                "[$attemptLabel] exit=$exitCode (${execMs}ms) stderr: ${interesting.joinToString(" | ").take(750)}",
            )
        } else {
            DiagnosticLogger.logApp(
                "INFO",
                "YTDLP",
                "[$attemptLabel] exit=$exitCode (${execMs}ms) stderrTail=${err.trim().takeLast(300)}",
            )
        }
    }

    private fun extractInterestingStderr(err: String): String? {
        return err.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.contains("ERROR:", true) || it.contains("WARNING:", true) }
            ?: err.lineSequence().lastOrNull { it.isNotBlank() }?.trim()
    }

    private fun cleanErrorMessage(raw: String): String {
        val cleaned = raw
            .replace("ERROR:", "", ignoreCase = true)
            .replace(Regex("\\s+"), " ")
            .trim()
        return when {
            cleaned.lowercase(Locale.US).contains("sign in to confirm") ->
                "This site requested sign-in verification for this video. Try a different video link."
            cleaned.length > 260 -> cleaned.take(257) + "…"
            cleaned.isBlank() -> "Unable to extract a playable video stream from this URL."
            else -> cleaned
        }
    }
}
