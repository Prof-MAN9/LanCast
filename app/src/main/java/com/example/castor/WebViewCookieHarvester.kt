package com.example.castor

import android.content.Context
import android.webkit.CookieManager
import com.example.model.StreamCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.URI
import java.util.Locale

data class BrowserExtractionContext(
    val cookiesFilePath: String? = null,
    val cookieHeader: String? = null,
    val userAgent: String? = null,
    val refererUrl: String? = null,
    val capturedTitle: String? = null,
    val capturedThumbnail: String? = null,
    val scriptCandidates: List<StreamCandidate> = emptyList(),
    val networkCandidates: List<StreamCandidate> = emptyList(),
)

data class ScriptHarvestResult(
    val pageUrl: String = "",
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val hlsUrl: String? = null,
    val durationSeconds: Long = 0L,
    val candidates: List<StreamCandidate> = emptyList(),
)

object WebViewCookieHarvester {

    private const val SCRIPT_ASSET_NAME = "extract_media.js"
    private const val COOKIE_FILE_PREFIX = "lancast_cookies_"

    private val multiPartTlds = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk",
        "com.au", "net.au", "org.au", "edu.au",
        "co.jp", "ne.jp", "or.jp", "ac.jp",
        "co.nz", "net.nz", "org.nz",
        "com.br", "com.mx", "com.ar", "com.tr", "com.sg", "com.hk", "com.tw",
        "co.in", "net.in", "org.in", "co.kr", "co.za", "co.il", "co.id",
    )

    private val invalidCookieNames = setOf(
        "path", "domain", "expires", "max-age", "samesite", "secure", "httponly", "priority", "partitioned",
    )

    private val byteRangeQueryKeys = setOf("range", "rn", "rbuf")

    private const val FALLBACK_SCRIPT = """
        (() => {
          try {
            const out = { pageUrl: String(location.href || ""), title: String(document.title || ""), thumbnail: "", hlsUrl: "", durationSeconds: 0, streams: [] };
            document.querySelectorAll("video, video source").forEach((el) => {
              if (el.muted !== undefined) el.muted = true;
              if (typeof el.pause === "function" && !el.paused) el.pause();
              const u = el.currentSrc || el.src;
              if (u && u.startsWith("http")) out.streams.push({ url: u, mimeType: el.type || "", height: el.videoHeight || 0, isHls: u.includes(".m3u8"), hasVideo: true, hasAudio: true, source: "fallback_dom" });
            });
            return JSON.stringify(out);
          } catch (_) {
            return JSON.stringify({ pageUrl: "", title: "", thumbnail: "", hlsUrl: "", durationSeconds: 0, streams: [] });
          }
        })();
    """

    /**
     * Injected into the extraction WebView once the DOM is interactive/finished:
     * enforces a 1280px desktop layout viewport, mutes all media elements, and presses
     * visible video player Play controls (plus `video.play()`) so lazy-loaded streams
     * actually request their manifest/video URLs and playback cookies.
     */
    const val DESKTOP_VIEWPORT_AND_PLAY_SCRIPT = """
        (() => {
          try {
            const res = { viewportApplied: false, clickedPlay: false, playedVideo: false, videoCount: 0, hasPlayingSource: false };
            const applyDesktopViewport = (doc) => {
              if (!doc) return;
              const head = doc.head || doc.documentElement;
              if (!head) return;
              let vp = doc.querySelector('meta[name="viewport"]');
              if (!vp) {
                vp = doc.createElement('meta');
                vp.setAttribute('name', 'viewport');
                head.appendChild(vp);
              }
              const desired = 'width=1280, initial-scale=0.35';
              if (vp.getAttribute('content') !== desired) {
                vp.setAttribute('content', desired);
              }
              res.viewportApplied = true;
            };
            applyDesktopViewport(document);

            const isBlockedLabel = (el) => {
              const label = [
                el.getAttribute && el.getAttribute('aria-label'),
                el.getAttribute && el.getAttribute('title'),
                el.id,
                typeof el.className === 'string' ? el.className : '',
                (el.textContent || '').trim().slice(0, 48)
              ].filter(Boolean).join(' ').toLowerCase();
              if (!label) return false;
              return /\b(pause|stop|replay|playlist|autoplay|google play|download|install|mute|unmute|volume|fullscreen|next|prev|previous|share|subscribe|like|dislike|settings|captions|theater|miniplayer)\b/.test(label);
            };

            const isNavAnchor = (el) => {
              if (!el || !el.tagName || el.tagName.toLowerCase() !== 'a') return false;
              const href = (el.getAttribute('href') || '').trim().toLowerCase();
              return Boolean(href && !href.startsWith('#') && !href.startsWith('javascript:'));
            };

            const triggerClick = (el) => {
              if (!el || el.dataset && el.dataset.lancastClicked === '1') return false;
              try {
                const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                if (rect && (rect.width < 12 || rect.height < 12)) return false;
                if (el.dataset) el.dataset.lancastClicked = '1';
                const opts = { bubbles: true, cancelable: true, view: window };
                ['pointerdown', 'mousedown', 'pointerup', 'mouseup'].forEach((evt) => {
                  try { el.dispatchEvent(new MouseEvent(evt, opts)); } catch (_) {}
                });
                if (typeof el.click === 'function') {
                  el.click();
                } else {
                  el.dispatchEvent(new MouseEvent('click', opts));
                }
                return true;
              } catch (_) {
                return false;
              }
            };

            const triggerInDoc = (doc, depth) => {
              if (!doc || depth > 1) return;
              const videos = doc.querySelectorAll('video');
              res.videoCount += videos.length;
              videos.forEach((v) => {
                try {
                  v.muted = true;
                  v.volume = 0;
                  v.playsInline = true;
                  v.setAttribute('playsinline', '');
                  v.setAttribute('webkit-playsinline', '');
                  const hasSrc = Boolean(v.currentSrc || v.src);
                  if (!v.paused && !v.ended && v.readyState >= 2 && hasSrc) {
                    res.hasPlayingSource = true;
                    return;
                  }
                  if (typeof v.play === 'function') {
                    const p = v.play();
                    if (p && typeof p.catch === 'function') p.catch(() => {});
                    res.playedVideo = true;
                  }
                } catch (_) {}
              });
              doc.querySelectorAll('audio').forEach((a) => {
                try { a.muted = true; a.volume = 0; } catch (_) {}
              });

              if (res.hasPlayingSource) return;

              const selectors = [
                '.ytp-large-play-button',
                '.ytp-play-button[aria-label*="Play" i]',
                '.vjs-big-play-button',
                '.vjs-play-control.vjs-paused',
                '.plyr__control--overlaid',
                'button[data-plyr="play"]',
                '.jw-display-icon-container',
                '.jw-icon-display',
                '.jw-icon-playback',
                '.fp-play',
                '.mejs__overlay-play',
                '.dplayer-play-icon',
                '.art-icon-play',
                'button[aria-label="Play" i]',
                'button[aria-label*="Play video" i]',
                '[role="button"][aria-label="Play" i]',
                '[role="button"][aria-label*="Play video" i]',
                '[data-testid*="play" i]',
                '.player .play-btn',
                '.player .play-button',
                '#player .play-btn',
                '#player .play-button',
                '[class*="video-player" i] button[class*="play" i]',
                '[id*="player" i] button[class*="play" i]'
              ];

              for (const sel of selectors) {
                if (res.clickedPlay) break;
                let nodes = [];
                try { nodes = doc.querySelectorAll(sel); } catch (_) { continue; }
                for (const el of nodes) {
                  if (isNavAnchor(el) || isBlockedLabel(el)) continue;
                  const style = doc.defaultView && doc.defaultView.getComputedStyle ? doc.defaultView.getComputedStyle(el) : null;
                  if (style && (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0')) continue;
                  if (triggerClick(el)) {
                    res.clickedPlay = true;
                    break;
                  }
                }
              }

              if (!res.clickedPlay) {
                for (const v of videos) {
                  if (!(v.currentSrc || v.src) && triggerClick(v)) {
                    res.clickedPlay = true;
                    break;
                  }
                }
              }

              doc.querySelectorAll('iframe').forEach((frame) => {
                try {
                  if (frame.contentDocument) triggerInDoc(frame.contentDocument, depth + 1);
                } catch (_) {}
              });
            };

            triggerInDoc(document, 0);
            return JSON.stringify(res);
          } catch (_) {
            return JSON.stringify({ viewportApplied: false, clickedPlay: false, playedVideo: false, videoCount: 0, hasPlayingSource: false });
          }
        })();
    """

    fun loadExtractorScript(context: Context): String {
        return runCatching {
            context.assets.open(SCRIPT_ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { FALLBACK_SCRIPT }
    }

    /**
     * Resolves the registrable apex domain while respecting common multi-part public suffixes
     * (e.g. `video.bbc.co.uk` -> `bbc.co.uk` instead of `co.uk`).
     */
    internal fun resolveApexDomain(host: String): String {
        val clean = host.lowercase(Locale.US).trim().trimEnd('.')
        val parts = clean.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return clean
        val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (lastTwo in multiPartTlds && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    /**
     * Drops transient byte-range chunk parameters (`range`, `rn`, `rbuf`) from sniffed
     * googlevideo `/videoplayback` URLs without mangling signatures or other encoded params.
     */
    fun stripByteRangeParams(url: String): String {
        val lower = url.lowercase(Locale.US)
        if (!lower.contains("/videoplayback") && !lower.contains("googlevideo.com")) return url
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return url
        val hashIdx = url.indexOf('#', startIndex = qIdx)
        val base = url.substring(0, qIdx)
        val query = if (hashIdx >= 0) url.substring(qIdx + 1, hashIdx) else url.substring(qIdx + 1)
        val fragment = if (hashIdx >= 0) url.substring(hashIdx) else ""
        val kept = query.split('&').filter { pair ->
            if (pair.isBlank()) return@filter false
            val key = pair.substringBefore('=').lowercase(Locale.US)
            key !in byteRangeQueryKeys
        }
        return if (kept.isEmpty()) "$base$fragment" else "$base?${kept.joinToString("&")}$fragment"
    }

    /**
     * Collects cookies asynchronously off the main thread so CookieManager disk flushes never cause UI jank.
     */
    suspend fun collectCookiesForUrlAsync(
        pageUrl: String,
        observedHosts: Collection<String> = emptyList(),
    ): Map<String, String> = withContext(Dispatchers.IO) {
        collectCookiesForUrl(pageUrl, observedHosts)
    }

    /**
     * Collects live Cookie strings from Android's Chromium CookieManager across the target URL,
     * its origin, apex domain, and related domains (e.g., `.youtube.com` / `.google.com`)
     * without hitting external browser SQLite database locks.
     */
    fun collectCookiesForUrl(
        pageUrl: String,
        observedHosts: Collection<String> = emptyList(),
    ): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return result
        runCatching { cm.flush() }

        val urlsToQuery = linkedSetOf<String>()
        if (pageUrl.startsWith("http", ignoreCase = true)) {
            urlsToQuery.add(pageUrl)
        }
        runCatching {
            val uri = URI(pageUrl)
            val scheme = uri.scheme?.ifBlank { "https" } ?: "https"
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            if (host.isNotBlank()) {
                urlsToQuery.add("$scheme://$host/")
                val apex = resolveApexDomain(host)
                if (apex.contains('.')) {
                    urlsToQuery.add("$scheme://$apex/")
                    urlsToQuery.add("$scheme://www.$apex/")
                }
            }
        }
        if (YouTubeClientHeaders.isYouTubeUrl(pageUrl)) {
            urlsToQuery.add("https://www.youtube.com/")
            urlsToQuery.add("https://m.youtube.com/")
            urlsToQuery.add("https://youtube.com/")
            urlsToQuery.add("https://accounts.google.com/")
            urlsToQuery.add("https://www.google.com/")
        }
        observedHosts.forEach { origin ->
            if (origin.startsWith("http", ignoreCase = true)) urlsToQuery.add(origin)
        }

        for (queryUrl in urlsToQuery) {
            val rawCookie = runCatching { cm.getCookie(queryUrl) }.getOrNull()?.trim()
            if (!rawCookie.isNullOrBlank()) {
                result[queryUrl] = rawCookie
            }
        }
        return result
    }

    /**
     * Converts `(originUrl -> "k1=v1; k2=v2")` map into a valid 7-column Netscape HTTP Cookie File
     * readable by yt-dlp `--cookies <file>`. Pure function (JVM unit-testable).
     */
    fun buildNetscapeCookieFileContent(
        cookiesByUrl: Map<String, String>,
        expiryEpochSec: Long = (System.currentTimeMillis() / 1000L) + 30L * 24L * 3600L,
    ): String {
        if (cookiesByUrl.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("# Netscape HTTP Cookie File\n")
        sb.append("# Generated by LanCast in-app WebView harvester\n\n")

        val emittedKeys = hashSetOf<String>()
        var count = 0

        for ((rawOrigin, cookieHeader) in cookiesByUrl) {
            val uri = runCatching { URI(rawOrigin) }.getOrNull() ?: continue
            val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
            if (host.isBlank()) continue
            val isSecure = rawOrigin.startsWith("https://", ignoreCase = true)

            val candidateDomains = linkedSetOf<String>()
            val bareHost = host.removePrefix("www.").removePrefix("m.")
            if (bareHost.contains('.')) {
                candidateDomains.add(".$bareHost")
            }
            if (host != bareHost) {
                candidateDomains.add(host)
            } else if (!candidateDomains.contains(host)) {
                candidateDomains.add(host)
            }

            for (pair in cookieHeader.split(';')) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val name = sanitizeCookieField(pair.substring(0, eq))
                val value = sanitizeCookieField(pair.substring(eq + 1))
                if (name.isEmpty() || name.lowercase(Locale.US) in invalidCookieNames) continue

                for (domain in candidateDomains) {
                    val key = "$domain|/|$name"
                    if (!emittedKeys.add(key)) continue
                    val includeSubdomains = if (domain.startsWith(".")) "TRUE" else "FALSE"
                    val secureFlag = if (isSecure) "TRUE" else "FALSE"
                    sb.append(domain)
                        .append('\t')
                        .append(includeSubdomains)
                        .append('\t')
                        .append("/")
                        .append('\t')
                        .append(secureFlag)
                        .append('\t')
                        .append(expiryEpochSec)
                        .append('\t')
                        .append(name)
                        .append('\t')
                        .append(value)
                        .append('\n')
                    count++
                }
            }
        }
        return if (count > 0) sb.toString() else ""
    }

    /**
     * Merges cookies from multiple queried URLs into a single deduplicated `Cookie` HTTP header string.
     */
    fun mergeCookieHeaderString(cookiesByUrl: Map<String, String>): String? {
        if (cookiesByUrl.isEmpty()) return null
        val pairs = linkedMapOf<String, String>()
        for (header in cookiesByUrl.values) {
            for (part in header.split(';')) {
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val name = sanitizeCookieField(part.substring(0, eq))
                val value = sanitizeCookieField(part.substring(eq + 1))
                if (name.isNotEmpty() && name.lowercase(Locale.US) !in invalidCookieNames) {
                    pairs[name] = value
                }
            }
        }
        if (pairs.isEmpty()) return null
        return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun countCookies(cookieHeader: String?): Int {
        if (cookieHeader.isNullOrBlank()) return 0
        return cookieHeader.split(';').count { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) return@count false
            val name = sanitizeCookieField(part.substring(0, eq))
            name.isNotEmpty() && name.lowercase(Locale.US) !in invalidCookieNames
        }
    }

    fun writeTempNetscapeCookieFile(cacheDir: File, netscapeContent: String, nonce: Long): File? {
        if (netscapeContent.isBlank()) return null
        return runCatching {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val file = File(cacheDir, "$COOKIE_FILE_PREFIX$nonce.txt")
            file.writeText(netscapeContent, Charsets.UTF_8)
            // Keep session cookies private to this app UID
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
            file
        }.getOrNull()
    }

    fun cleanupStaleCookieFiles(cacheDir: File) {
        runCatching {
            if (!cacheDir.isDirectory) return@runCatching
            cacheDir.listFiles { file ->
                file.isFile && file.name.startsWith(COOKIE_FILE_PREFIX) && file.name.endsWith(".txt")
            }?.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    fun classifyInterceptedMediaUrl(url: String, mimeHint: String? = null): Boolean {
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (lower.contains("blank.mp4") ||
            lower.contains("/pixel.") ||
            lower.contains("doubleclick.net") ||
            lower.contains("googlesyndication.com") ||
            lower.contains("/adserver")
        ) {
            return false
        }
        val cleanPath = lower.substringBefore('#').substringBefore('?')
        val mime = mimeHint.orEmpty().lowercase(Locale.US)
        return cleanPath.endsWith(".m3u8") ||
            cleanPath.endsWith(".mp4") ||
            cleanPath.endsWith(".webm") ||
            cleanPath.endsWith(".mov") ||
            cleanPath.endsWith(".m4v") ||
            mime.contains("mpegurl") ||
            mime.startsWith("video/") ||
            (lower.contains("/videoplayback") && (lower.contains("mime=video") || lower.contains("mime%3dvideo")))
    }

    fun candidateFromNetworkUrl(
        url: String,
        refererUrl: String?,
        userAgent: String?,
        cookieHeader: String?,
        mimeHint: String? = null,
    ): StreamCandidate? {
        val cleanedUrl = stripByteRangeParams(url)
        if (!classifyInterceptedMediaUrl(cleanedUrl, mimeHint)) return null
        val cleanPath = cleanedUrl.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        val mime = mimeHint.orEmpty().lowercase(Locale.US)
        val isHls = cleanPath.endsWith(".m3u8") || mime.contains("mpegurl")
        val format = when {
            isHls -> "HLS"
            cleanPath.endsWith(".webm") || mime.contains("webm") -> "WEBM"
            cleanPath.endsWith(".mov") || mime.contains("quicktime") -> "MOV"
            else -> "MP4"
        }
        val headers = buildHeadersMap(
            targetUrl = cleanedUrl,
            refererUrl = refererUrl,
            userAgent = userAgent,
            cookieHeader = cookieHeader,
        )
        return StreamCandidate(
            url = cleanedUrl,
            label = if (isHls) "Live HLS (Browser)" else "Browser · $format",
            format = format,
            isHls = isHls,
            refererUrl = ProxyHeaderStore.headerIgnoreCase(headers, "Referer"),
            userAgent = ProxyHeaderStore.headerIgnoreCase(headers, "User-Agent") ?: userAgent,
            httpHeaders = headers,
            height = if (isHls) 720 else 0,
            hasAudio = true,
        )
    }

    /**
     * Parses the JSON string returned by `assets/extract_media.js` inside WebView.evaluateJavascript.
     */
    fun parseScriptPayload(
        rawEvaluateResult: String?,
        fallbackPageUrl: String,
        userAgent: String?,
        cookieHeader: String?,
    ): ScriptHarvestResult {
        if (rawEvaluateResult.isNullOrBlank() || rawEvaluateResult == "null") {
            return ScriptHarvestResult(pageUrl = fallbackPageUrl)
        }
        val rootObj = decodeJsonObject(rawEvaluateResult)
            ?: return ScriptHarvestResult(pageUrl = fallbackPageUrl)

        val pageUrl = rootObj.optString("pageUrl", "").trim().ifBlank { fallbackPageUrl }
        val title = rootObj.optString("title", "").trim().takeIf { it.isNotBlank() && it != "null" }
        val thumb = rootObj.optString("thumbnail", "").trim().takeIf { it.startsWith("http", ignoreCase = true) }
        val hlsUrl = rootObj.optString("hlsUrl", "").trim().takeIf { it.startsWith("http", ignoreCase = true) }
        val durationSec = rootObj.optLong("durationSeconds", 0L).coerceAtLeast(0L)

        data class RawScriptStream(
            val url: String,
            val mimeType: String,
            val height: Int,
            val bitrate: Int,
            val isHls: Boolean,
            val hasVideo: Boolean,
            val hasAudio: Boolean,
            val qualityLabel: String,
            val source: String,
        )

        val rawList = mutableListOf<RawScriptStream>()
        val streamsArr = rootObj.optJSONArray("streams")
        if (streamsArr != null) {
            for (i in 0 until streamsArr.length()) {
                val item = streamsArr.optJSONObject(i) ?: continue
                val rawUrl = item.optString("url", "").trim()
                if (!rawUrl.startsWith("http://", true) && !rawUrl.startsWith("https://", true)) continue
                val url = stripByteRangeParams(rawUrl)
                val cleanPath = url.substringBefore('#').substringBefore('?').lowercase(Locale.US)
                val mime = item.optString("mimeType", "").trim().lowercase(Locale.US)
                val isHls = item.optBoolean("isHls", false) || cleanPath.endsWith(".m3u8") || mime.contains("mpegurl")
                if (cleanPath.endsWith(".mpd") || mime.contains("dash+xml")) continue
                val qualityLabel = item.optString("qualityLabel", "").trim()
                val explicitH = item.optInt("height", 0).coerceAtLeast(0)
                val parsedH = if (explicitH > 0) explicitH else parseHeightFromLabel(qualityLabel)
                rawList.add(
                    RawScriptStream(
                        url = url,
                        mimeType = mime,
                        height = parsedH,
                        bitrate = item.optInt("bitrate", 0).coerceAtLeast(0),
                        isHls = isHls,
                        hasVideo = item.optBoolean("hasVideo", !mime.startsWith("audio/")),
                        hasAudio = item.optBoolean("hasAudio", true),
                        qualityLabel = qualityLabel,
                        source = item.optString("source", "dom").trim(),
                    ),
                )
            }
        }

        val audioTracks = rawList.filter { !it.hasVideo && it.hasAudio }
        val bestAudio = audioTracks.maxByOrNull { tr ->
            val aacScore = if (tr.mimeType.contains("mp4") || tr.mimeType.contains("aac")) 10_000 else 1_000
            aacScore + (tr.bitrate / 1000).coerceIn(0, 320)
        }

        val candidates = mutableListOf<StreamCandidate>()
        val seenUrls = linkedSetOf<String>()

        rawList.filter { it.hasVideo || it.isHls }.forEach { item ->
            if (!seenUrls.add(item.url)) return@forEach
            val format = when {
                item.isHls -> "HLS"
                item.mimeType.contains("webm") || item.url.substringBefore('?').endsWith(".webm", true) -> "WEBM"
                item.mimeType.contains("quicktime") || item.url.substringBefore('?').endsWith(".mov", true) -> "MOV"
                else -> "MP4"
            }
            val needsAudioPairing = !item.isHls && !item.hasAudio && bestAudio != null
            val pairedAudio = if (needsAudioPairing) bestAudio else null

            val headers = buildHeadersMap(item.url, pageUrl, userAgent, cookieHeader)
            val audioHeaders = pairedAudio?.let { buildHeadersMap(it.url, pageUrl, userAgent, cookieHeader) }.orEmpty()
            val effHeight = when {
                item.height > 0 -> item.height
                item.isHls -> 720
                else -> 0
            }
            val displayHeight = item.height
            val resPrefix = if (displayHeight > 0) "${displayHeight}p" else item.qualityLabel.ifBlank { if (item.isHls) "Auto" else "Browser" }
            val label = when {
                item.isHls -> "$resPrefix · HLS"
                pairedAudio != null -> "$resPrefix · $format+AAC"
                !item.hasAudio -> "$resPrefix · $format (video only)"
                else -> "$resPrefix · $format"
            }
            candidates.add(
                StreamCandidate(
                    url = item.url,
                    label = label,
                    format = format,
                    isHls = item.isHls,
                    refererUrl = ProxyHeaderStore.headerIgnoreCase(headers, "Referer"),
                    userAgent = ProxyHeaderStore.headerIgnoreCase(headers, "User-Agent") ?: userAgent,
                    httpHeaders = headers,
                    audioUrl = pairedAudio?.url,
                    audioHeaders = audioHeaders,
                    height = effHeight,
                    hasAudio = item.hasAudio || pairedAudio != null,
                ),
            )
        }

        if (!hlsUrl.isNullOrBlank() && seenUrls.add(hlsUrl)) {
            val headers = buildHeadersMap(hlsUrl, pageUrl, userAgent, cookieHeader)
            candidates.add(
                StreamCandidate(
                    url = hlsUrl,
                    label = "Browser HLS",
                    format = "HLS",
                    isHls = true,
                    refererUrl = ProxyHeaderStore.headerIgnoreCase(headers, "Referer"),
                    userAgent = ProxyHeaderStore.headerIgnoreCase(headers, "User-Agent") ?: userAgent,
                    httpHeaders = headers,
                    height = 720,
                    hasAudio = true,
                ),
            )
        }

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

        return ScriptHarvestResult(
            pageUrl = pageUrl,
            title = title,
            thumbnailUrl = thumb,
            hlsUrl = hlsUrl,
            durationSeconds = durationSec,
            candidates = sorted,
        )
    }

    internal fun buildHeadersMap(
        targetUrl: String,
        refererUrl: String?,
        userAgent: String?,
        cookieHeader: String?,
    ): Map<String, String> {
        val raw = linkedMapOf<String, String>()
        val clientUa = YouTubeClientHeaders.detectClientUserAgent(targetUrl) ?: userAgent
        if (!clientUa.isNullOrBlank()) raw["User-Agent"] = clientUa
        if (!refererUrl.isNullOrBlank() && !YouTubeClientHeaders.isGoogleVideoUrl(targetUrl)) {
            raw["Referer"] = refererUrl
            runCatching {
                val u = URI(refererUrl)
                if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) {
                    val portPart = if (u.port > 0) ":${u.port}" else ""
                    raw["Origin"] = "${u.scheme}://${u.host}$portPart"
                }
            }
        }
        if (!cookieHeader.isNullOrBlank() && !YouTubeClientHeaders.isGoogleVideoUrl(targetUrl)) {
            raw["Cookie"] = cookieHeader
        }
        return ProxyHeaderStore.sanitizeHeaders(raw, targetUrl)
    }

    private fun parseHeightFromLabel(label: String): Int {
        if (label.isBlank()) return 0
        val match = Regex("""(\d{3,4})\s*p""", RegexOption.IGNORE_CASE).find(label)
        return match?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(144, 4320) ?: 0
    }

    private fun decodeJsonObject(raw: String): JSONObject? {
        val trimmed = raw.trim()
        return runCatching {
            val tok = JSONTokener(trimmed).nextValue()
            when (tok) {
                is JSONObject -> tok
                is String -> JSONObject(tok)
                else -> null
            }
        }.getOrNull()
    }

    private fun sanitizeCookieField(raw: String): String =
        raw.trim().replace("\r", "").replace("\n", "").replace("\t", " ")
}
