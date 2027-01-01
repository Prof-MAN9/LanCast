package com.example.castor

import android.content.Context
import com.example.model.ExtractedMedia
import com.example.model.StreamCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves direct video URLs (OkHttp probe), YouTube & social/video webpages (embedded yt-dlp),
 * and generic HTML webpages (OkHttp scraper fallback), routing streams through the local proxy
 * with matching Referer & User-Agent headers.
 */
class VideoExtractor(appContext: Context? = null) {

    private val ytDlpExtractor: YtDlpExtractor? = appContext?.applicationContext?.let { YtDlpExtractor(it) }

    fun getYtDlpVersion(): String = ytDlpExtractor?.readInstalledVersion() ?: "unavailable"

    suspend fun warmUpYtDlp() {
        ytDlpExtractor?.warmUp()
    }

    suspend fun updateYtDlpEngine(isBackground: Boolean = false): YtDlpExtractor.UpdateResult {
        val engine = ytDlpExtractor
            ?: return YtDlpExtractor.UpdateResult(false, false, "unavailable", "yt-dlp is not initialized.")
        return engine.updateEngine(isBackground = isBackground)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val desktopUserAgent = YouTubeClientHeaders.CHROME_DESKTOP_UA

    private val directExtensions = listOf(".m3u8", ".mp4", ".webm", ".mkv", ".mov", ".m4v", ".mpd")

    private val maxHtmlBytes = 1_500_000

    private data class ParsedInput(
        val url: String,
        val explicitReferer: String? = null,
        val explicitUserAgent: String? = null,
    )

    private data class CachedExtraction(
        val media: ExtractedMedia,
        val storedAtMs: Long,
    )

    private val extractionCache = ConcurrentHashMap<String, CachedExtraction>()

    companion object {
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
        private const val MAX_CACHE_ENTRIES = 32
    }

    fun clearCache() {
        extractionCache.clear()
    }

    private fun cacheKey(normalizedUrl: String, ref: String?, ua: String?): String =
        "$normalizedUrl|${ref.orEmpty()}|${ua.orEmpty()}"

    private fun rebindProxyUrls(media: ExtractedMedia, localBaseUrl: String): ExtractedMedia {
        val freshProxy = buildProxyUrl(
            localBaseUrl = localBaseUrl,
            targetUrl = media.streamUrl,
            refererUrl = media.refererUrl,
            userAgent = media.userAgent,
            httpHeaders = media.httpHeaders,
        )
        val freshAudioProxy = media.audioUrl?.takeIf { it.isNotBlank() }?.let { aUrl ->
            buildProxyUrl(
                localBaseUrl = localBaseUrl,
                targetUrl = aUrl,
                refererUrl = ProxyHeaderStore.headerIgnoreCase(media.audioHeaders, "Referer"),
                userAgent = ProxyHeaderStore.headerIgnoreCase(media.audioHeaders, "User-Agent") ?: media.userAgent,
                httpHeaders = media.audioHeaders,
            )
        }
        return media.copy(proxyUrl = freshProxy, audioProxyUrl = freshAudioProxy)
    }

    private fun storeInCache(key: String, media: ExtractedMedia) {
        val now = System.currentTimeMillis()
        extractionCache.entries.removeIf { now - it.value.storedAtMs >= CACHE_TTL_MS }
        if (extractionCache.size >= MAX_CACHE_ENTRIES) {
            val oldestKey = extractionCache.entries.minByOrNull { it.value.storedAtMs }?.key
            if (oldestKey != null) extractionCache.remove(oldestKey)
        }
        extractionCache[key] = CachedExtraction(media = media, storedAtMs = now)
    }

    suspend fun extract(
        rawInput: String,
        localBaseUrl: String,
        forceRefresh: Boolean = false,
        browserContext: BrowserExtractionContext? = null,
    ): Result<ExtractedMedia> =
        withContext(Dispatchers.IO) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a webpage or direct video URL first."))
            }

            val parsed = parseHeaderPipeInput(trimmed)
            val normalizedUrl = YtDlpExtractor.normalizeInputUrl(parsed.url).getOrElse { err ->
                return@withContext Result.failure(err)
            }

            val hasBrowserContext = browserContext != null && (
                !browserContext.cookieHeader.isNullOrBlank() ||
                    browserContext.scriptCandidates.isNotEmpty() ||
                    browserContext.networkCandidates.isNotEmpty()
                )

            val cKey = cacheKey(normalizedUrl, parsed.explicitReferer, parsed.explicitUserAgent)
            if (!forceRefresh) {
                val cached = extractionCache[cKey]
                if (cached != null) {
                    val ageMs = System.currentTimeMillis() - cached.storedAtMs
                    val cachedBestH = cached.media.candidates.maxOfOrNull { it.height } ?: 0
                    val shouldBypassLowResCache = hasBrowserContext && cachedBestH in 1..480
                    if (ageMs < CACHE_TTL_MS && !shouldBypassLowResCache) {
                        com.example.util.DiagnosticLogger.logApp(
                            "INFO",
                            "EXTRACT",
                            "Cache hit for ${YtDlpExtractor.redactUrlForLog(normalizedUrl)} (age=${ageMs / 1000}s)",
                        )
                        return@withContext Result.success(rebindProxyUrls(cached.media, localBaseUrl))
                    } else {
                        extractionCache.remove(cKey, cached)
                    }
                }
            }

            try {
                val detectedUa = parsed.explicitUserAgent
                    ?: browserContext?.userAgent?.takeIf { it.isNotBlank() }
                    ?: guessUserAgentForUrl(normalizedUrl)
                val effectiveRef = parsed.explicitReferer ?: browserContext?.refererUrl?.takeIf { it.isNotBlank() }
                val cookieHeader = browserContext?.cookieHeader?.takeIf { it.isNotBlank() }

                val cleanedUrl = WebViewCookieHarvester.stripByteRangeParams(normalizedUrl)
                if (looksLikeDirectMediaUrl(cleanedUrl)) {
                    val directMedia = probeDirectStream(
                        url = cleanedUrl,
                        localBaseUrl = localBaseUrl,
                        explicitReferer = effectiveRef,
                        userAgent = detectedUa,
                        cookieHeader = cookieHeader,
                    )
                    storeInCache(cKey, directMedia)
                    return@withContext Result.success(directMedia)
                }

                // Try embedded yt-dlp first (single-pass JSON + cookies + script/network candidate fusion)
                var ytDlpError: Throwable? = null
                if (ytDlpExtractor != null) {
                    val ytResult = ytDlpExtractor.extract(
                        sourceUrl = normalizedUrl,
                        localBaseUrl = localBaseUrl,
                        browserContext = browserContext,
                        buildProxyUrl = ::buildProxyUrl,
                    )
                    if (ytResult.isSuccess) {
                        ytResult.getOrNull()?.let { storeInCache(cKey, it) }
                        return@withContext ytResult
                    }
                    ytDlpError = ytResult.exceptionOrNull()
                    if (ytDlpError is kotlinx.coroutines.CancellationException) {
                        throw ytDlpError
                    }
                    tryBrowserCandidateFallback(normalizedUrl, localBaseUrl, browserContext)?.let { fallbackMedia ->
                        storeInCache(cKey, fallbackMedia)
                        return@withContext Result.success(fallbackMedia)
                    }
                    if (YouTubeClientHeaders.isYouTubeWebPage(normalizedUrl)) {
                        return@withContext Result.failure(
                            ytDlpError ?: IllegalStateException("Could not extract playable stream from YouTube URL."),
                        )
                    }
                    com.example.util.DiagnosticLogger.logApp(
                        "INFO",
                        "EXTRACT",
                        "yt-dlp missed ${YtDlpExtractor.redactUrlForLog(normalizedUrl)} (${ytDlpError?.message ?: "no formats"}); trying HTML scraper fallback",
                    )
                } else {
                    tryBrowserCandidateFallback(normalizedUrl, localBaseUrl, browserContext)?.let { fallbackMedia ->
                        storeInCache(cKey, fallbackMedia)
                        return@withContext Result.success(fallbackMedia)
                    }
                    if (YouTubeClientHeaders.isYouTubeWebPage(normalizedUrl)) {
                        return@withContext Result.failure(
                            IllegalArgumentException("yt-dlp is not initialized in this context."),
                        )
                    }
                }

                val reqBuilder = Request.Builder()
                    .url(normalizedUrl)
                    .header("User-Agent", detectedUa ?: desktopUserAgent)
                    .header("Accept", "text/html,application/xhtml+xml,video/*,application/vnd.apple.mpegurl,*/*;q=0.8")
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=0-1572863")
                if (!effectiveRef.isNullOrBlank()) reqBuilder.header("Referer", effectiveRef)
                if (!cookieHeader.isNullOrBlank()) reqBuilder.header("Cookie", cookieHeader)

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        return@withContext Result.failure(
                            IllegalStateException("Remote server returned HTTP ${resp.code}"),
                        )
                    }
                    val contentType = (resp.header("Content-Type") ?: "").lowercase(Locale.US)
                    val finalUrl = resp.request.url.toString()

                    // Direct binary/video/HLS response (including extension-less CDNs returning octet-stream with video URL cues)
                    val isVideoResponse = contentType.startsWith("video/") ||
                        contentType.startsWith("audio/") ||
                        contentType.contains("mpegurl") ||
                        contentType.contains("dash+xml") ||
                        contentType.contains("octet-stream")

                    if (isVideoResponse) {
                        val contentRangeTotal = resp.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                        val size = contentRangeTotal ?: resp.header("Content-Length")?.toLongOrNull()
                        val mimeFromQuery = extractQueryParam(finalUrl, "mime")
                        val fmt = detectFormat(finalUrl, contentType.ifBlank { mimeFromQuery.orEmpty() })
                        val isHls = fmt == "HLS"
                        val normalizedCt = normalizeMimeType(finalUrl, contentType, isHls)
                        val headers = WebViewCookieHarvester.buildHeadersMap(finalUrl, effectiveRef, detectedUa, cookieHeader)
                        val directMedia = ExtractedMedia(
                            sourceUrl = normalizedUrl,
                            streamUrl = finalUrl,
                            proxyUrl = buildProxyUrl(localBaseUrl, finalUrl, effectiveRef, detectedUa, headers),
                            title = browserContext?.capturedTitle?.takeIf { it.isNotBlank() } ?: guessTitleFromUrl(finalUrl),
                            format = fmt,
                            contentType = normalizedCt,
                            isHls = isHls,
                            useProxy = true,
                            refererUrl = effectiveRef,
                            userAgent = detectedUa,
                            httpHeaders = headers,
                            sizeBytes = size,
                            thumbnailUrl = browserContext?.capturedThumbnail,
                            candidates = listOf(
                                StreamCandidate(
                                    url = finalUrl,
                                    label = "Direct $fmt",
                                    format = fmt,
                                    isHls = isHls,
                                    refererUrl = effectiveRef,
                                    userAgent = detectedUa,
                                    httpHeaders = headers,
                                ),
                            ),
                            extractionSource = "Direct URL",
                        )
                        storeInCache(cKey, directMedia)
                        return@withContext Result.success(directMedia)
                    }

                    // Strictly cap HTML reads to prevent OOM on large non-HTML payloads
                    val isTextLike = contentType.isBlank() ||
                        contentType.contains("html") ||
                        contentType.contains("text/") ||
                        contentType.contains("json") ||
                        contentType.contains("xml")
                    if (!isTextLike) {
                        return@withContext Result.failure(
                            IllegalStateException("Unsupported content type ($contentType). Paste a direct .mp4, .webm, or .m3u8 link."),
                        )
                    }

                    val html = readCappedUtf8(resp.body?.byteStream())
                    if (html.isBlank()) {
                        return@withContext Result.failure(IllegalStateException("Page returned empty content."))
                    }

                    val title = browserContext?.capturedTitle?.takeIf { it.isNotBlank() }
                        ?: extractMetaOrTitle(html)
                        ?: guessTitleFromUrl(finalUrl)
                    val thumb = browserContext?.capturedThumbnail?.takeIf { it.startsWith("http", true) }
                        ?: extractMetaContent(html, "og:image")?.let { resolveSafe(finalUrl, it) }

                    val foundUrls = linkedSetOf<String>()
                    // 1) Open Graph / Twitter / Schema.org video meta tags
                    listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream").forEach { prop ->
                        extractMetaContent(html, prop)?.let { resolveSafe(finalUrl, it) }?.let { foundUrls.add(it) }
                    }
                    Regex("""<meta[^>]+itemprop=["']contentUrl["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .findAll(html).forEach { m ->
                            resolveSafe(finalUrl, decodeHtml(m.groupValues[1]))?.let { foundUrls.add(it) }
                        }
                    // 2) HTML <video src>, <source src>, and common data-* stream attributes
                    Regex("""<(?:video|source)[^>]+(?:src|data-src|data-hls|data-mp4|data-video|data-stream)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .findAll(html).forEach { m ->
                            resolveSafe(finalUrl, decodeHtml(m.groupValues[1]))?.let { foundUrls.add(it) }
                        }
                    Regex("""(?:data-hls|data-mp4|data-video-url)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .findAll(html).forEach { m ->
                            resolveSafe(finalUrl, decodeHtml(m.groupValues[1]))?.let { foundUrls.add(it) }
                        }
                    // 3) JSON-LD contentUrl
                    Regex(""""contentUrl"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                        .findAll(html).forEach { m ->
                            resolveSafe(finalUrl, unescapeJson(m.groupValues[1]))?.let { foundUrls.add(it) }
                        }
                    // 4) Inline script/JSON URLs ending in .mp4 / .webm / .m3u8 / .mov
                    val unescaped = html.replace("\\/", "/").replace("\\u0026", "&").replace("\\u003d", "=")
                    Regex("""https?://[^\s"'<>\\]+?\.(?:mp4|webm|m3u8|m4v|mov)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
                        .findAll(unescaped).forEach { m ->
                            foundUrls.add(m.value.trimEnd(',', ')', ';'))
                        }

                    val deduped = linkedMapOf<String, String>()
                    foundUrls
                        .map { WebViewCookieHarvester.stripByteRangeParams(it) }
                        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
                        .filterNot {
                            val lower = it.lowercase(Locale.US)
                            lower.contains("blank.mp4") || lower.contains("poster") || lower.contains("pixel.")
                        }
                        .forEach { raw ->
                            val key = raw.substringBefore('#').trimEnd('/')
                            deduped.putIfAbsent(key, raw.substringBefore('#'))
                        }

                    if (deduped.isEmpty()) {
                        return@withContext Result.failure(
                            IllegalStateException("No raw video streams found on this page. Try pasting a direct .mp4, .webm, or .m3u8 link."),
                        )
                    }

                    // Prefer browser-native MP4/WebM first so /watch decodes frames cleanly on every browser,
                    // keeping HLS (.m3u8) right after for Safari / Smart TVs / hls.js fallback.
                    val pageRef = effectiveRef ?: finalUrl
                    val candidates = deduped.values.take(8).mapIndexed { index, url ->
                        val fmt = detectFormat(url, "")
                        val hls = fmt == "HLS"
                        val candUa = parsed.explicitUserAgent
                            ?: browserContext?.userAgent?.takeIf { it.isNotBlank() }
                            ?: guessUserAgentForUrl(url)
                        val hdrs = WebViewCookieHarvester.buildHeadersMap(url, pageRef, candUa, cookieHeader)
                        StreamCandidate(
                            url = url,
                            label = "Stream ${index + 1} · $fmt",
                            format = fmt,
                            isHls = hls,
                            refererUrl = ProxyHeaderStore.headerIgnoreCase(hdrs, "Referer") ?: pageRef,
                            userAgent = candUa,
                            httpHeaders = hdrs,
                        )
                    }.sortedBy { cand ->
                        when (cand.format) {
                            "MP4" -> 0
                            "WEBM" -> 1
                            "MOV" -> 2
                            "HLS" -> 3
                            "DASH" -> 4
                            else -> 5
                        }
                    }

                    val best = candidates.first()
                    val bestUa = best.userAgent
                    val extracted = ExtractedMedia(
                        sourceUrl = normalizedUrl,
                        streamUrl = best.url,
                        proxyUrl = buildProxyUrl(localBaseUrl, best.url, best.refererUrl, bestUa, best.httpHeaders),
                        title = title,
                        format = best.format,
                        contentType = normalizeMimeType(best.url, "", best.isHls),
                        isHls = best.isHls,
                        useProxy = true,
                        refererUrl = best.refererUrl,
                        userAgent = bestUa,
                        httpHeaders = best.httpHeaders,
                        thumbnailUrl = thumb,
                        candidates = candidates,
                        extractionSource = if (!cookieHeader.isNullOrBlank()) "HTML scraper + cookies" else "HTML scraper",
                    )
                    storeInCache(cKey, extracted)
                    Result.success(extracted)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun tryBrowserCandidateFallback(
        sourceUrl: String,
        localBaseUrl: String,
        browserContext: BrowserExtractionContext?,
    ): ExtractedMedia? {
        if (browserContext == null) return null
        val fallbackCands = (browserContext.scriptCandidates + browserContext.networkCandidates)
            .distinctBy { it.url }
        if (fallbackCands.isEmpty()) return null
        return buildMediaFromBrowserCandidates(
            sourceUrl = sourceUrl,
            localBaseUrl = localBaseUrl,
            browserContext = browserContext,
            candidates = fallbackCands,
        )
    }

    private fun buildMediaFromBrowserCandidates(
        sourceUrl: String,
        localBaseUrl: String,
        browserContext: BrowserExtractionContext,
        candidates: List<StreamCandidate>,
    ): ExtractedMedia {
        val sorted = candidates.sortedByDescending { cand ->
            val h = if (cand.height > 0) cand.height else if (cand.isHls) 720 else 360
            when {
                cand.hasAudio && cand.audioUrl == null && !cand.isHls && h >= 720 -> 320_000 + h * 100
                cand.isHls && h >= 720 -> 280_000 + h * 100
                cand.hasAudio && h >= 720 -> 240_000 + h * 100
                cand.hasAudio && cand.audioUrl == null && !cand.isHls -> 160_000 + h * 100
                cand.isHls -> 140_000 + h * 100
                cand.hasAudio -> 100_000 + h * 100
                else -> 10_000 + h * 10
            }
        }
        val best = sorted.first()
        val bestHeaders = best.httpHeaders.ifEmpty {
            WebViewCookieHarvester.buildHeadersMap(
                best.url,
                best.refererUrl ?: browserContext.refererUrl,
                best.userAgent ?: browserContext.userAgent,
                browserContext.cookieHeader,
            )
        }
        val bestRef = ProxyHeaderStore.headerIgnoreCase(bestHeaders, "Referer") ?: best.refererUrl
        val bestUa = ProxyHeaderStore.headerIgnoreCase(bestHeaders, "User-Agent") ?: best.userAgent ?: browserContext.userAgent
        val audioProxy = best.audioUrl?.let { aUrl ->
            buildProxyUrl(
                localBaseUrl,
                aUrl,
                ProxyHeaderStore.headerIgnoreCase(best.audioHeaders, "Referer") ?: bestRef,
                ProxyHeaderStore.headerIgnoreCase(best.audioHeaders, "User-Agent") ?: bestUa,
                best.audioHeaders.ifEmpty { bestHeaders },
            )
        }
        return ExtractedMedia(
            sourceUrl = sourceUrl,
            streamUrl = best.url,
            proxyUrl = buildProxyUrl(localBaseUrl, best.url, bestRef, bestUa, bestHeaders),
            title = browserContext.capturedTitle?.takeIf { it.isNotBlank() } ?: guessTitleFromUrl(sourceUrl),
            format = best.format,
            contentType = YouTubeClientHeaders.mimeTypeForFormat(best.format, best.isHls),
            isHls = best.isHls,
            useProxy = true,
            refererUrl = bestRef,
            userAgent = bestUa,
            httpHeaders = bestHeaders,
            audioUrl = best.audioUrl,
            audioProxyUrl = audioProxy,
            audioHeaders = best.audioHeaders,
            thumbnailUrl = browserContext.capturedThumbnail,
            candidates = sorted,
            extractionSource = "Browser script",
        )
    }

    private fun probeDirectStream(
        url: String,
        localBaseUrl: String,
        explicitReferer: String?,
        userAgent: String?,
        cookieHeader: String? = null,
    ): ExtractedMedia {
        var contentType = ""
        var size: Long? = null
        var headSucceeded = false
        val ua = userAgent ?: desktopUserAgent

        // Do NOT send a fake self-referencing CDN Referer/Origin! Many CDNs (googlevideo, S3, CloudFront, R2) return 403.
        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", ua)
            if (!explicitReferer.isNullOrBlank()) reqBuilder.header("Referer", explicitReferer)
            if (!cookieHeader.isNullOrBlank() && !YouTubeClientHeaders.isGoogleVideoUrl(url)) {
                reqBuilder.header("Cookie", cookieHeader)
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    headSucceeded = true
                    contentType = resp.header("Content-Type").orEmpty()
                    size = resp.header("Content-Length")?.toLongOrNull()
                }
            }
        } catch (_: Exception) {
        }

        if (!headSucceeded) {
            try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", ua)
                    .header("Range", "bytes=0-0")
                    .header("Accept-Encoding", "identity")
                if (!explicitReferer.isNullOrBlank()) reqBuilder.header("Referer", explicitReferer)
                if (!cookieHeader.isNullOrBlank() && !YouTubeClientHeaders.isGoogleVideoUrl(url)) {
                    reqBuilder.header("Cookie", cookieHeader)
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 206) {
                        contentType = resp.header("Content-Type").orEmpty()
                        val cr = resp.header("Content-Range")
                        size = cr?.substringAfter('/', "")?.toLongOrNull()
                            ?: resp.header("Content-Length")?.toLongOrNull()
                    }
                }
            } catch (_: Exception) {
            }
        }

        val fmt = detectFormat(url, contentType)
        val isHls = fmt == "HLS"
        val headers = WebViewCookieHarvester.buildHeadersMap(url, explicitReferer, userAgent, cookieHeader)
        return ExtractedMedia(
            sourceUrl = url,
            streamUrl = url,
            proxyUrl = buildProxyUrl(localBaseUrl, url, explicitReferer, userAgent, headers),
            title = guessTitleFromUrl(url),
            format = fmt,
            contentType = normalizeMimeType(url, contentType, isHls),
            isHls = isHls,
            useProxy = true,
            refererUrl = explicitReferer,
            userAgent = userAgent,
            httpHeaders = headers,
            sizeBytes = size,
            candidates = listOf(
                StreamCandidate(
                    url = url,
                    label = "Direct $fmt",
                    format = fmt,
                    isHls = isHls,
                    refererUrl = explicitReferer,
                    userAgent = userAgent,
                    httpHeaders = headers,
                ),
            ),
            extractionSource = "Direct URL",
        )
    }

    fun buildProxyUrl(
        localBaseUrl: String,
        targetUrl: String,
        refererUrl: String? = null,
        userAgent: String? = null,
        httpHeaders: Map<String, String> = emptyMap(),
    ): String {
        val sanitized = ProxyHeaderStore.sanitizeHeaders(httpHeaders, targetUrl)
        val effRef = refererUrl?.takeIf { it.isNotBlank() }
            ?: ProxyHeaderStore.headerIgnoreCase(sanitized, "Referer")
        val effUa = userAgent?.takeIf { it.isNotBlank() }
            ?: ProxyHeaderStore.headerIgnoreCase(sanitized, "User-Agent")
        val hid = if (ProxyHeaderStore.hasExtraHeadersBeyondRefAndUa(sanitized)) {
            ProxyHeaderStore.register(sanitized)
        } else null

        val encoded = URLEncoder.encode(targetUrl, "UTF-8")
        val refPart = if (!effRef.isNullOrBlank()) {
            "&ref=${URLEncoder.encode(effRef, "UTF-8")}"
        } else ""
        val uaPart = if (!effUa.isNullOrBlank()) {
            "&ua=${URLEncoder.encode(effUa, "UTF-8")}"
        } else ""
        val hidPart = if (!hid.isNullOrBlank()) {
            "&hid=${URLEncoder.encode(hid, "UTF-8")}"
        } else ""
        return "$localBaseUrl/api/proxy?url=$encoded$refPart$uaPart$hidPart"
    }

    fun normalizeInputUrl(rawInput: String): String {
        val parsed = parseHeaderPipeInput(rawInput.trim())
        return YtDlpExtractor.normalizeInputUrl(parsed.url).getOrElse { parsed.url.trim().trim('"', '\'') }
    }

    fun isDirectMediaInput(rawInput: String): Boolean {
        val parsed = parseHeaderPipeInput(rawInput.trim())
        val normalized = YtDlpExtractor.normalizeInputUrl(parsed.url).getOrNull() ?: return false
        return looksLikeDirectMediaUrl(normalized)
    }

    private fun parseHeaderPipeInput(raw: String): ParsedInput {
        if (!raw.contains('|')) return ParsedInput(url = raw)
        val parts = raw.split('|')
        val url = parts.first().trim()
        var referer: String? = null
        var userAgent: String? = null
        for (part in parts.drop(1)) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val key = part.substring(0, eq).trim().lowercase(Locale.US)
            val value = part.substring(eq + 1).trim()
            if (value.isBlank()) continue
            when (key) {
                "referer", "referrer" -> referer = value
                "user-agent", "ua" -> userAgent = value
            }
        }
        return ParsedInput(url = url, explicitReferer = referer, explicitUserAgent = userAgent)
    }

    private fun looksLikeDirectMediaUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        val lowerNoQuery = lower.substringBefore('#').substringBefore('?')
        if (directExtensions.any { lowerNoQuery.endsWith(it) }) return true
        // Extension-less signed CDN / yt-dlp videoplayback URLs
        return lower.contains("/videoplayback") ||
            lower.contains("googlevideo.com") ||
            lower.contains("mime=video") ||
            lower.contains("mime%3dvideo") ||
            lower.contains("mime=audio") ||
            lower.contains("mime%3daudio") ||
            lower.contains("v.redd.it/") ||
            lower.contains("video.twimg.com/") ||
            lower.contains("fbcdn.net/") ||
            lower.contains("tiktokcdn") ||
            lower.contains("akamaized.net/")
    }

    private fun guessUserAgentForUrl(url: String): String? =
        YouTubeClientHeaders.detectClientUserAgent(url)

    private fun extractQueryParam(url: String, key: String): String? =
        YouTubeClientHeaders.extractQueryParam(url, key)

    private fun readCappedUtf8(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total < maxHtmlBytes) {
            val toRead = minOf(buf.size, maxHtmlBytes - total)
            val r = stream.read(buf, 0, toRead)
            if (r == -1) break
            out.write(buf, 0, r)
            total += r
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun normalizeMimeType(url: String, upstream: String, isHls: Boolean): String {
        val lowerCt = upstream.lowercase(Locale.US)
        if (lowerCt.startsWith("video/") || lowerCt.startsWith("audio/") || lowerCt.contains("mpegurl")) {
            return upstream
        }
        val queryMime = extractQueryParam(url, "mime")?.lowercase(Locale.US)
        if (!queryMime.isNullOrBlank() && (queryMime.startsWith("video/") || queryMime.startsWith("audio/") || queryMime.contains("mpegurl"))) {
            return queryMime
        }
        val clean = url.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        return when {
            isHls || clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            clean.endsWith(".webm") -> "video/webm"
            clean.endsWith(".mov") -> "video/quicktime"
            clean.endsWith(".mkv") -> "video/x-matroska"
            else -> "video/mp4"
        }
    }

    private fun extractMetaOrTitle(html: String): String? {
        extractMetaContent(html, "og:title")?.takeIf { it.isNotBlank() }?.let { return decodeHtml(it) }
        val match = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
        return match?.groupValues?.get(1)?.replace(Regex("\\s+"), " ")?.trim()?.let { decodeHtml(it) }?.takeIf { it.isNotBlank() }
    }

    private fun extractMetaContent(html: String, key: String): String? {
        val escaped = Regex.escape(key)
        val p1 = Regex("""<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val p2 = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$escaped["']""", RegexOption.IGNORE_CASE)
        return (p1.find(html) ?: p2.find(html))?.groupValues?.get(1)?.trim()
    }

    private fun detectFormat(url: String, contentType: String): String {
        val clean = url.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        val queryMime = extractQueryParam(url, "mime")?.lowercase(Locale.US).orEmpty()
        val ct = "$contentType $queryMime".lowercase(Locale.US)
        return when {
            clean.endsWith(".m3u8") || ct.contains("mpegurl") -> "HLS"
            clean.endsWith(".mpd") || ct.contains("dash") -> "DASH"
            clean.endsWith(".webm") || ct.contains("webm") -> "WEBM"
            clean.endsWith(".mkv") || ct.contains("matroska") -> "MKV"
            clean.endsWith(".mov") || ct.contains("quicktime") -> "MOV"
            else -> "MP4"
        }
    }

    private fun guessTitleFromUrl(url: String): String {
        return try {
            val path = URI(url).path.orEmpty().trimEnd('/')
            val last = path.substringAfterLast('/')
            val decoded = try {
                URLDecoder.decode(last, "UTF-8")
            } catch (_: Exception) {
                last
            }
            if (decoded.isBlank() || decoded.equals("videoplayback", ignoreCase = true)) {
                val host = URI(url).host ?: "Video Stream"
                if (host.contains("googlevideo.com", ignoreCase = true)) "Direct Video (yt-dlp)" else host
            } else {
                decoded.replace(Regex("[._-]+"), " ").trim().replaceFirstChar { it.uppercase() }
            }
        } catch (_: Exception) {
            "Video Stream"
        }
    }

    private fun resolveSafe(baseUrl: String, ref: String): String? {
        return try {
            if (ref.isBlank()) null else URI(baseUrl).resolve(ref.trim()).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun unescapeJson(s: String): String =
        s.replace("\\/", "/").replace("\\u0026", "&").replace("\\u003d", "=")

    private fun decodeHtml(s: String): String =
        s.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
}
