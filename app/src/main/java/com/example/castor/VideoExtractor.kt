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
import java.util.concurrent.TimeUnit

/**
 * Resolves direct video URLs (OkHttp probe), YouTube & social/video webpages (embedded yt-dlp),
 * and generic HTML webpages (OkHttp scraper fallback), routing streams through the local proxy
 * with matching Referer & User-Agent headers.
 */
class VideoExtractor(appContext: Context? = null) {

    private val ytDlpExtractor: YtDlpExtractor? = appContext?.applicationContext?.let { YtDlpExtractor(it) }

    fun getYtDlpVersion(): String = ytDlpExtractor?.readInstalledVersion() ?: "unavailable"

    suspend fun updateYtDlpEngine(): YtDlpExtractor.UpdateResult {
        val engine = ytDlpExtractor
            ?: return YtDlpExtractor.UpdateResult(false, false, "unavailable", "yt-dlp is not initialized.")
        return engine.updateEngine()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val directExtensions = listOf(".m3u8", ".mp4", ".webm", ".mkv", ".mov", ".m4v", ".mpd")

    private val maxHtmlBytes = 1_500_000

    private data class ParsedInput(
        val url: String,
        val explicitReferer: String? = null,
        val explicitUserAgent: String? = null,
    )

    suspend fun extract(rawInput: String, localBaseUrl: String): Result<ExtractedMedia> =
        withContext(Dispatchers.IO) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a webpage or direct video URL first."))
            }

            val parsed = parseHeaderPipeInput(trimmed)
            val normalizedUrl = if (!parsed.url.startsWith("http://", true) && !parsed.url.startsWith("https://", true)) {
                "https://${parsed.url}"
            } else {
                parsed.url
            }

            try {
                val detectedUa = parsed.explicitUserAgent ?: guessUserAgentForUrl(normalizedUrl)
                val effectiveRef = parsed.explicitReferer

                if (looksLikeDirectMediaUrl(normalizedUrl)) {
                    return@withContext Result.success(
                        probeDirectStream(
                            url = normalizedUrl,
                            localBaseUrl = localBaseUrl,
                            explicitReferer = effectiveRef,
                            userAgent = detectedUa,
                        ),
                    )
                }

                // Try embedded yt-dlp first for YouTube, Shorts, Vimeo, TikTok, Reddit, Twitch, X, etc.
                var ytDlpError: Throwable? = null
                if (ytDlpExtractor != null) {
                    val ytResult = ytDlpExtractor.extract(
                        sourceUrl = normalizedUrl,
                        localBaseUrl = localBaseUrl,
                        buildProxyUrl = ::buildProxyUrl,
                    )
                    if (ytResult.isSuccess) {
                        return@withContext ytResult
                    }
                    ytDlpError = ytResult.exceptionOrNull()
                    if (isYouTubeWebPage(normalizedUrl)) {
                        return@withContext Result.failure(
                            ytDlpError ?: IllegalStateException("Could not extract playable stream from YouTube URL."),
                        )
                    }
                    com.example.util.DiagnosticLogger.logApp(
                        "INFO",
                        "EXTRACT",
                        "yt-dlp missed $normalizedUrl (${ytDlpError?.message ?: "no formats"}); trying HTML scraper fallback",
                    )
                } else if (isYouTubeWebPage(normalizedUrl)) {
                    return@withContext Result.failure(
                        IllegalArgumentException("yt-dlp is not initialized in this context."),
                    )
                }

                val reqBuilder = Request.Builder()
                    .url(normalizedUrl)
                    .header("User-Agent", detectedUa ?: desktopUserAgent)
                    .header("Accept", "text/html,application/xhtml+xml,video/*,application/vnd.apple.mpegurl,*/*;q=0.8")
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=0-1572863")
                if (!effectiveRef.isNullOrBlank()) reqBuilder.header("Referer", effectiveRef)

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
                        return@withContext Result.success(
                            ExtractedMedia(
                                sourceUrl = normalizedUrl,
                                streamUrl = finalUrl,
                                proxyUrl = buildProxyUrl(localBaseUrl, finalUrl, effectiveRef, detectedUa),
                                title = guessTitleFromUrl(finalUrl),
                                format = fmt,
                                contentType = normalizedCt,
                                isHls = isHls,
                                useProxy = true,
                                refererUrl = effectiveRef,
                                userAgent = detectedUa,
                                sizeBytes = size,
                                candidates = listOf(StreamCandidate(finalUrl, "Direct $fmt", fmt, isHls)),
                            ),
                        )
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

                    val title = extractMetaOrTitle(html) ?: guessTitleFromUrl(finalUrl)
                    val thumb = extractMetaContent(html, "og:image")
                        ?.let { resolveSafe(finalUrl, it) }

                    val foundUrls = linkedSetOf<String>()
                    // 1) Open Graph / Twitter video meta tags
                    listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream").forEach { prop ->
                        extractMetaContent(html, prop)?.let { resolveSafe(finalUrl, it) }?.let { foundUrls.add(it) }
                    }
                    // 2) HTML <video src> and <source src>
                    Regex("""<(?:video|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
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
                    val candidates = deduped.values.take(8).mapIndexed { index, url ->
                        val fmt = detectFormat(url, "")
                        val hls = fmt == "HLS"
                        StreamCandidate(
                            url = url,
                            label = "Stream ${index + 1} · $fmt",
                            format = fmt,
                            isHls = hls,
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
                    val bestUa = parsed.explicitUserAgent ?: guessUserAgentForUrl(best.url)
                    // For streams extracted from an HTML page, pass the page URL as referer ONLY if not same CDN host
                    val pageRef = effectiveRef ?: finalUrl
                    Result.success(
                        ExtractedMedia(
                            sourceUrl = normalizedUrl,
                            streamUrl = best.url,
                            proxyUrl = buildProxyUrl(localBaseUrl, best.url, pageRef, bestUa),
                            title = title,
                            format = best.format,
                            contentType = normalizeMimeType(best.url, "", best.isHls),
                            isHls = best.isHls,
                            useProxy = true,
                            refererUrl = pageRef,
                            userAgent = bestUa,
                            thumbnailUrl = thumb,
                            candidates = candidates,
                        ),
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun probeDirectStream(
        url: String,
        localBaseUrl: String,
        explicitReferer: String?,
        userAgent: String?,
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
        return ExtractedMedia(
            sourceUrl = url,
            streamUrl = url,
            proxyUrl = buildProxyUrl(localBaseUrl, url, explicitReferer, userAgent),
            title = guessTitleFromUrl(url),
            format = fmt,
            contentType = normalizeMimeType(url, contentType, isHls),
            isHls = isHls,
            useProxy = true,
            refererUrl = explicitReferer,
            userAgent = userAgent,
            sizeBytes = size,
            candidates = listOf(StreamCandidate(url, "Direct $fmt", fmt, isHls)),
        )
    }

    fun buildProxyUrl(
        localBaseUrl: String,
        targetUrl: String,
        refererUrl: String? = null,
        userAgent: String? = null,
    ): String {
        val encoded = URLEncoder.encode(targetUrl, "UTF-8")
        val refPart = if (!refererUrl.isNullOrBlank()) {
            "&ref=${URLEncoder.encode(refererUrl, "UTF-8")}"
        } else ""
        val uaPart = if (!userAgent.isNullOrBlank()) {
            "&ua=${URLEncoder.encode(userAgent, "UTF-8")}"
        } else ""
        return "$localBaseUrl/api/proxy?url=$encoded$refPart$uaPart"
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

    private fun isYouTubeWebPage(url: String): Boolean {
        return try {
            val uri = URI(url)
            val host = (uri.host ?: "").lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
            val path = (uri.path ?: "").lowercase(Locale.US)
            (host == "youtube.com" && (path.startsWith("/watch") || path.startsWith("/shorts/") || path.startsWith("/live/"))) ||
                host == "youtu.be"
        } catch (_: Exception) {
            false
        }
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

    private fun guessUserAgentForUrl(url: String): String? {
        val lower = url.lowercase(Locale.US)
        if (!lower.contains("googlevideo.com") && !lower.contains("/videoplayback")) return null
        val clientType = extractQueryParam(url, "c")?.uppercase(Locale.US) ?: return null
        return when {
            clientType.startsWith("ANDROID_VR") ->
                "com.google.android.apps.youtube.vr.oculus/1.56.21 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            clientType.startsWith("ANDROID") ->
                "com.google.android.youtube/19.29.37 (Linux; U; Android 11) gzip"
            clientType.startsWith("IOS") ->
                "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)"
            clientType.startsWith("TVHTML5") ->
                "Mozilla/5.0 (SMART-TV; LINUX; Tizen 7.0) AppleWebKit/537.36 (KHTML, like Gecko) Version/7.0 TV Safari/537.36"
            clientType.startsWith("MWEB") ->
                "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            else -> desktopUserAgent
        }
    }

    private fun extractQueryParam(url: String, key: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return null
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val k = pair.substring(0, idx)
            if (k.equals(key, ignoreCase = true)) {
                return try {
                    URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                } catch (_: Exception) {
                    pair.substring(idx + 1)
                }
            }
        }
        return null
    }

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
