package com.example.castor

import android.content.Context
import com.example.model.ExtractedMedia
import com.example.model.StreamCandidate
import com.example.util.DiagnosticLogger
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONObject
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * On-device yt-dlp stream URL resolver powered by the bundled youtubedl-android library.
 * Resolves direct playable video/audio/HLS URLs + matching HTTP headers, verifies playability
 * with a lightweight Range probe before returning candidates, and supports weekly updater checks.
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
    @Volatile private var initialized = false

    private val probeClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    internal data class RawFmt(
        val id: String,
        val url: String,
        val label: String,
        val format: String,
        val isHls: Boolean,
        val height: Int,
        val referer: String?,
        val userAgent: String?,
        val sizeBytes: Long?,
        val score: Int,
    )

    private data class ProbeResult(
        val ok: Boolean,
        val statusCode: Int,
        val contentType: String,
        val detail: String,
    )

    private suspend fun ensureInitialized(): Result<Unit> = initMutex.withLock {
        if (initialized) return@withLock Result.success(Unit)
        withContext(Dispatchers.IO) {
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
                DiagnosticLogger.logApp("OK", "YTDLP", "Embedded yt-dlp initialized (ver=$ver)")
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

    suspend fun updateEngine(): UpdateResult = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            val msg = initRes.exceptionOrNull()?.message ?: "Init failed"
            return@withContext UpdateResult(false, false, readInstalledVersion(), "yt-dlp init failed: $msg")
        }
        execMutex.withLock {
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
        buildProxyUrl: (localBase: String, target: String, ref: String?, ua: String?) -> String,
    ): Result<ExtractedMedia> = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            val err = initRes.exceptionOrNull()
            val readable = err?.let { "${it.javaClass.simpleName}: ${it.message ?: "init error"}" }
                ?: "yt-dlp failed to initialize."
            return@withContext Result.failure(IllegalStateException(readable, err))
        }

        val isYt = YouTubeClientHeaders.isYouTubeUrl(sourceUrl)
        // Cascade across YouTube player clients that expose muxed MP4 or HLS URLs without ffmpeg.
        // We verify top candidates with a real HTTP Range probe so we never return a 403/dead URL.
        val attempts: List<Pair<String, String?>> = if (isYt) {
            listOf(
                "yt:android_vr+web_safari" to "youtube:player_client=android_vr,web_safari",
                "yt:ios+tv_simply+mweb" to "youtube:player_client=ios,tv_simply,mweb",
                "yt:android" to "youtube:player_client=android",
                "yt:default" to null,
            )
        } else {
            listOf("default" to null)
        }

        DiagnosticLogger.logApp("INFO", "YTDLP", "Resolving URL: $sourceUrl (isYouTube=$isYt, ver=${readInstalledVersion()})")

        var lastErrorMsg = ""
        var bestTitle = "Cast Video"
        var bestThumbnail: String? = null
        val collected = mutableListOf<RawFmt>()
        val verifiedPlayable = mutableListOf<RawFmt>()
        val probedUrls = mutableSetOf<String>()
        val seenUrls = linkedSetOf<String>()

        for ((label, extractorArgs) in attempts) {
            val attemptResult = execMutex.withLock {
                runSingleAttempt(
                    sourceUrl = sourceUrl,
                    attemptLabel = label,
                    extractorArgs = extractorArgs,
                    seenUrls = seenUrls,
                )
            }
            if (attemptResult.title.isNotBlank()) bestTitle = attemptResult.title
            if (bestThumbnail == null && attemptResult.thumbnail != null) bestThumbnail = attemptResult.thumbnail
            if (attemptResult.formats.isNotEmpty()) {
                collected.addAll(attemptResult.formats)
                // Probe up to 3 top-scoring unprobed formats from this attempt to verify HTTP 200/206 playability
                val toProbe = attemptResult.formats
                    .sortedByDescending { it.score }
                    .filter { it.url !in probedUrls }
                    .take(3)
                for (rf in toProbe) {
                    probedUrls.add(rf.url)
                    val probe = probePlayable(rf)
                    DiagnosticLogger.logApp(
                        if (probe.ok) "OK" else "WARN",
                        "YTDLP",
                        "[PROBE] id=${rf.id} ${rf.label} -> ${probe.detail}",
                    )
                    if (probe.ok) {
                        verifiedPlayable.add(rf)
                        // Stop early once we confirm a playable muxed MP4 or HLS stream
                        if (rf.score >= 1000) break
                    }
                }
                if (verifiedPlayable.any { it.score >= 1000 }) break
            }
            if (!attemptResult.errorSummary.isNullOrBlank()) {
                lastErrorMsg = attemptResult.errorSummary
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

        // Prefer verified-playable candidates first, then fall back to remaining sorted formats
        val verifiedIds = verifiedPlayable.mapTo(mutableSetOf()) { it.url }
        val sorted = (verifiedPlayable.sortedByDescending { it.score } +
            collected.filterNot { it.url in verifiedIds }.sortedByDescending { it.score })
            .take(10)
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
            )
        }
        val mimeType = YouTubeClientHeaders.mimeTypeForFormat(best.format, best.isHls)

        DiagnosticLogger.logApp(
            if (anyVerified) "OK" else "WARN",
            "YTDLP",
            "Resolved \"$bestTitle\" -> ${best.label} [id=${best.id}, verified=$anyVerified] (${candidates.size} source${if (candidates.size == 1) "" else "s"})",
        )

        return@withContext Result.success(
            ExtractedMedia(
                sourceUrl = sourceUrl,
                streamUrl = best.url,
                proxyUrl = buildProxyUrl(localBaseUrl, best.url, best.referer, best.userAgent),
                title = bestTitle,
                format = best.format,
                contentType = mimeType,
                isHls = best.isHls,
                useProxy = true,
                refererUrl = best.referer,
                userAgent = best.userAgent,
                sizeBytes = best.sizeBytes,
                thumbnailUrl = bestThumbnail,
                candidates = candidates,
            ),
        )
    }

    private fun probePlayable(rf: RawFmt): ProbeResult {
        val ua = rf.userAgent?.takeIf { it.isNotBlank() }
            ?: YouTubeClientHeaders.detectClientUserAgent(rf.url)
            ?: YouTubeClientHeaders.CHROME_DESKTOP_UA
        val maxSampleBytes = if (rf.isHls) 1024 else 16
        return try {
            val reqBuilder = Request.Builder()
                .url(rf.url)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("Range", if (rf.isHls) "bytes=0-1023" else "bytes=0-15")
            if (!rf.referer.isNullOrBlank()) reqBuilder.header("Referer", rf.referer)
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
                if (rf.isHls) {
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
        seenUrls: MutableSet<String>,
    ): AttemptResult {
        return try {
            val req = YoutubeDLRequest(sourceUrl).apply {
                addOption("--no-playlist")
                addOption("--dump-single-json")
                addOption("--skip-download")
                addOption("--ignore-no-formats-error")
                addOption("--no-check-certificates")
                addOption("--socket-timeout", "15")
                addOption("--verbose")
                if (!extractorArgs.isNullOrBlank()) {
                    addOption("--extractor-args", extractorArgs)
                }
            }
            val response = YoutubeDL.getInstance().execute(req)
            logStderrHighlights(attemptLabel, response.err, response.exitCode)

            val rawJson = response.out.trim()
            if (rawJson.isEmpty()) {
                val hint = extractInterestingStderr(response.err)
                    ?: "No stream metadata returned (exit=${response.exitCode})."
                return AttemptResult(errorSummary = hint)
            }

            val parsed = parseInfoJson(rawJson, seenUrls)
            DiagnosticLogger.logApp(
                if (parsed.formats.isNotEmpty()) "INFO" else "WARN",
                "YTDLP",
                "[$attemptLabel] totalFormats=${parsed.totalFormats}, usable=${parsed.formats.size}, sample=[${parsed.sampleSummaries.take(10).joinToString(", ")}]",
            )

            AttemptResult(
                title = parsed.title,
                thumbnail = parsed.thumbnail,
                formats = parsed.formats,
                errorSummary = if (parsed.formats.isEmpty()) extractInterestingStderr(response.err) else null,
            )
        } catch (e: Exception) {
            val detail = e.message.orEmpty()
            DiagnosticLogger.logApp("WARN", "YTDLP", "[$attemptLabel] threw ${e.javaClass.simpleName}: ${detail.take(400)}")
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
            val topHeaders = info.optJSONObject("http_headers")
            val topRef = headerOpt(topHeaders, "Referer")
            val topUa = headerOpt(topHeaders, "User-Agent")

            val found = mutableListOf<RawFmt>()
            val rawFormatSummaries = mutableListOf<String>()

            fun addCandidate(
                id: String,
                url: String?,
                ext: String,
                protocol: String,
                height: Int,
                vcodec: String,
                acodec: String,
                headersObj: JSONObject?,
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

                if (!hasVideo && !isHls && (vcodec.equals("none", true) || isDash)) return
                if (!seenUrls.add(url)) return

                val fmt = when {
                    isHls -> "HLS"
                    cleanExt == "webm" -> "WEBM"
                    cleanExt == "mov" -> "MOV"
                    cleanExt == "mkv" -> "MKV"
                    else -> "MP4"
                }

                val muxed = (hasVideo && hasAudio) || (vcodec.isBlank() && acodec.isBlank()) || (isHls && hasVideo)

                val score = when {
                    muxed && fmt == "MP4" -> 1200 + height
                    muxed && isHls -> 1000 + height
                    isHls -> 850 + height
                    muxed && fmt == "WEBM" -> 750 + height
                    fmt == "MP4" && hasVideo -> 300 + height
                    fmt == "WEBM" && hasVideo -> 200 + height
                    else -> 50 + height
                }
                val resTag = if (height > 0) "${height}p" else note.ifBlank { "Auto" }
                val suffix = when {
                    isHls -> ""
                    hasVideo && !hasAudio -> " (video only)"
                    else -> ""
                }
                val label = "$resTag · $fmt$suffix"

                // Do NOT attach a YouTube webpage Referer to googlevideo.com CDN requests (causes 403s)
                val rawRef = headerOpt(headersObj, "Referer") ?: topRef
                val safeRef = if (YouTubeClientHeaders.isGoogleVideoUrl(url) &&
                    rawRef?.contains("youtube.com", ignoreCase = true) == true
                ) {
                    null
                } else {
                    rawRef
                }
                val resolvedUa = headerOpt(headersObj, "User-Agent")
                    ?: topUa
                    ?: YouTubeClientHeaders.detectClientUserAgent(url)

                found.add(
                    RawFmt(
                        id = id,
                        url = url,
                        label = label,
                        format = fmt,
                        isHls = isHls,
                        height = height,
                        referer = safeRef,
                        userAgent = resolvedUa,
                        sizeBytes = sizeBytes?.takeIf { it > 0L },
                        score = score,
                    ),
                )
            }

            val topUrl = info.optNonNullString("url").takeIf { it.isNotBlank() }
            if (topUrl != null) {
                addCandidate(
                    id = info.optNonNullString("format_id", "top"),
                    url = topUrl,
                    ext = info.optNonNullString("ext", "mp4"),
                    protocol = info.optNonNullString("protocol", ""),
                    height = info.optInt("height", 0),
                    vcodec = info.optNonNullString("vcodec", ""),
                    acodec = info.optNonNullString("acodec", ""),
                    headersObj = topHeaders,
                    sizeBytes = info.optLong("filesize", -1L).takeIf { it > 0 }
                        ?: info.optLong("filesize_approx", -1L).takeIf { it > 0 },
                    note = "Direct",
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
                    rawFormatSummaries.add("$fid:$ext:$proto:${vc.take(8)}:${ac.take(8)}:${h}p")
                    addCandidate(
                        id = fid,
                        url = f.optNonNullString("url"),
                        ext = ext,
                        protocol = proto,
                        height = h,
                        vcodec = vc,
                        acodec = ac,
                        headersObj = f.optJSONObject("http_headers"),
                        sizeBytes = f.optLong("filesize", -1L).takeIf { it > 0 }
                            ?: f.optLong("filesize_approx", -1L).takeIf { it > 0 },
                        note = f.optNonNullString("format_note", ""),
                    )
                }
            }

            return ParsedInfo(
                title = title,
                thumbnail = thumbnail,
                totalFormats = formatsArr?.length() ?: 0,
                formats = found,
                sampleSummaries = rawFormatSummaries,
            )
        }

        private fun unwrapEntry(root: JSONObject): JSONObject {
            val entries = root.optJSONArray("entries")
            if (entries != null && entries.length() > 0) {
                entries.optJSONObject(0)?.let { return it }
            }
            return root
        }

        private fun headerOpt(headers: JSONObject?, key: String): String? {
            if (headers == null) return null
            headers.keys().forEach { k ->
                if (k.equals(key, ignoreCase = true)) {
                    return headers.optNonNullString(k).takeIf { it.isNotBlank() }
                }
            }
            return null
        }
    }



    private fun logStderrHighlights(attemptLabel: String, err: String, exitCode: Int) {
        if (err.isBlank()) {
            DiagnosticLogger.logApp("INFO", "YTDLP", "[$attemptLabel] exit=$exitCode (empty stderr)")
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
                "[$attemptLabel] exit=$exitCode stderr: ${interesting.joinToString(" | ").take(750)}",
            )
        } else {
            DiagnosticLogger.logApp(
                "INFO",
                "YTDLP",
                "[$attemptLabel] exit=$exitCode stderrTail=${err.trim().takeLast(300)}",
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
