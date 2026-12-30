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
import org.json.JSONObject
import java.net.URI
import java.util.Locale

/**
 * On-device yt-dlp stream URL resolver powered by the bundled youtubedl-android library.
 * Resolves direct playable video/audio/HLS URLs + matching HTTP headers without downloading
 * full videos to disk and without fetching runtime code updates (zero DCL).
 */
class YtDlpExtractor(private val appContext: Context) {

    private val initMutex = Mutex()
    @Volatile private var initialized = false

    private data class RawFmt(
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
                DiagnosticLogger.logApp("OK", "YTDLP", "Embedded yt-dlp initialized (ver=${runCatching { YoutubeDL.getInstance().version(appContext) }.getOrNull() ?: "?"})")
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
                // Clear potentially partial/corrupted extraction directory so a subsequent try starts clean
                runCatching {
                    val baseDir = java.io.File(appContext.noBackupFilesDir, "youtubedl-android")
                    if (baseDir.exists()) baseDir.deleteRecursively()
                }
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

        val isYt = isYouTubeUrl(sourceUrl)
        // For YouTube, avoid passing `-f` during `--dump-single-json` so yt-dlp never aborts before
        // returning formats, and cascade across player clients that return pre-merged HLS/MP4 without ffmpeg.
        val attempts: List<Pair<String, String?>> = if (isYt) {
            listOf(
                "yt:web_safari+android_vr" to "youtube:player_client=web_safari,android_vr",
                "yt:ios+tv_simply+mweb" to "youtube:player_client=ios,tv_simply,mweb",
                "yt:default" to null,
            )
        } else {
            listOf("default" to null)
        }

        DiagnosticLogger.logApp("INFO", "YTDLP", "Resolving URL: $sourceUrl (isYouTube=$isYt)")

        var lastErrorMsg = ""
        var bestTitle = "Cast Video"
        var bestThumbnail: String? = null
        val collected = mutableListOf<RawFmt>()
        val seenUrls = linkedSetOf<String>()

        for ((label, extractorArgs) in attempts) {
            val attemptResult = runSingleAttempt(
                sourceUrl = sourceUrl,
                attemptLabel = label,
                extractorArgs = extractorArgs,
                seenUrls = seenUrls,
            )
            if (attemptResult.title.isNotBlank()) bestTitle = attemptResult.title
            if (bestThumbnail == null && attemptResult.thumbnail != null) bestThumbnail = attemptResult.thumbnail
            if (attemptResult.formats.isNotEmpty()) {
                collected.addAll(attemptResult.formats)
                // Stop early once we have a high-confidence muxed MP4 or HLS playable stream
                val hasStrongCandidate = collected.any { it.score >= 600 }
                if (hasStrongCandidate) break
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

        val sorted = collected.sortedByDescending { it.score }.take(10)
        val best = sorted.first()
        val candidates = sorted.map { rf ->
            StreamCandidate(
                url = rf.url,
                label = rf.label,
                format = rf.format,
                isHls = rf.isHls,
            )
        }
        val mimeType = when (best.format) {
            "HLS" -> "application/vnd.apple.mpegurl"
            "WEBM" -> "video/webm"
            "MOV" -> "video/quicktime"
            "MKV" -> "video/x-matroska"
            else -> "video/mp4"
        }

        DiagnosticLogger.logApp(
            "OK",
            "YTDLP",
            "Resolved \"$bestTitle\" -> ${best.label} [id=${best.id}] (${candidates.size} source${if (candidates.size == 1) "" else "s"})",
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

            val jsonLine = rawJson.lineSequence().lastOrNull { it.trimStart().startsWith("{") } ?: rawJson
            val rootInfo = JSONObject(jsonLine)
            val info = unwrapEntry(rootInfo)

            val title = info.optString("title").takeIf { it.isNotBlank() }.orEmpty()
            val thumbnail = info.optString("thumbnail").takeIf { it.startsWith("http", true) }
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
                // Ignore storyboard / MHTML image tiles
                if (cleanExt == "mhtml" || protocol.equals("mhtml", true)) return

                val isHls = protocol.contains("m3u8", true) ||
                    cleanExt == "m3u8" ||
                    url.substringBefore('?').endsWith(".m3u8", true)
                val isDash = protocol.contains("dash", true) || cleanExt == "mpd"
                val hasVideo = vcodec.isNotBlank() && !vcodec.equals("none", true)
                val hasAudio = acodec.isNotBlank() && !acodec.equals("none", true)

                // Skip pure audio-only or unreadable DASH XML unless explicitly HLS/video
                if (!hasVideo && !isHls && (vcodec.equals("none", true) || isDash)) return
                if (!seenUrls.add(url)) return

                val fmt = when {
                    isHls -> "HLS"
                    cleanExt == "webm" -> "WEBM"
                    cleanExt == "mov" -> "MOV"
                    cleanExt == "mkv" -> "MKV"
                    else -> "MP4"
                }

                // When URL is an HLS master/variant manifest, Safari/web_safari merges A+V or includes audio group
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
                val safeRef = if (url.contains("googlevideo.com", ignoreCase = true) &&
                    rawRef?.contains("youtube.com", ignoreCase = true) == true
                ) {
                    null
                } else {
                    rawRef
                }

                found.add(
                    RawFmt(
                        id = id,
                        url = url,
                        label = label,
                        format = fmt,
                        isHls = isHls,
                        height = height,
                        referer = safeRef,
                        userAgent = headerOpt(headersObj, "User-Agent") ?: topUa,
                        sizeBytes = sizeBytes?.takeIf { it > 0L },
                        score = score,
                    ),
                )
            }

            // Inspect top-level direct URL if present
            val topUrl = info.optString("url").takeIf { it.isNotBlank() }
            if (topUrl != null) {
                addCandidate(
                    id = info.optString("format_id", "top"),
                    url = topUrl,
                    ext = info.optString("ext", "mp4"),
                    protocol = info.optString("protocol", ""),
                    height = info.optInt("height", 0),
                    vcodec = info.optString("vcodec", ""),
                    acodec = info.optString("acodec", ""),
                    headersObj = topHeaders,
                    sizeBytes = info.optLong("filesize", -1L).takeIf { it > 0 }
                        ?: info.optLong("filesize_approx", -1L).takeIf { it > 0 },
                    note = "Direct",
                )
            }

            // Inspect all formats in `formats` array (never drop HLS or MP4 prematurely)
            val formatsArr = info.optJSONArray("formats")
            if (formatsArr != null) {
                for (i in 0 until formatsArr.length()) {
                    val f = formatsArr.optJSONObject(i) ?: continue
                    val fid = f.optString("format_id", "#$i")
                    val ext = f.optString("ext", "mp4")
                    val proto = f.optString("protocol", "")
                    val vc = f.optString("vcodec", "")
                    val ac = f.optString("acodec", "")
                    val h = f.optInt("height", 0)
                    rawFormatSummaries.add("$fid:$ext:$proto:${vc.take(8)}:${ac.take(8)}:${h}p")
                    addCandidate(
                        id = fid,
                        url = f.optString("url"),
                        ext = ext,
                        protocol = proto,
                        height = h,
                        vcodec = vc,
                        acodec = ac,
                        headersObj = f.optJSONObject("http_headers"),
                        sizeBytes = f.optLong("filesize", -1L).takeIf { it > 0 }
                            ?: f.optLong("filesize_approx", -1L).takeIf { it > 0 },
                        note = f.optString("format_note", ""),
                    )
                }
            }

            DiagnosticLogger.logApp(
                if (found.isNotEmpty()) "INFO" else "WARN",
                "YTDLP",
                "[$attemptLabel] totalFormats=${formatsArr?.length() ?: 0}, usable=${found.size}, sample=[${rawFormatSummaries.take(10).joinToString(", ")}]",
            )

            AttemptResult(
                title = title,
                thumbnail = thumbnail,
                formats = found,
                errorSummary = if (found.isEmpty()) extractInterestingStderr(response.err) else null,
            )
        } catch (e: Exception) {
            val detail = e.message.orEmpty()
            DiagnosticLogger.logApp("WARN", "YTDLP", "[$attemptLabel] threw ${e.javaClass.simpleName}: ${detail.take(400)}")
            AttemptResult(errorSummary = detail)
        }
    }

    private fun unwrapEntry(root: JSONObject): JSONObject {
        val entries = root.optJSONArray("entries")
        if (entries != null && entries.length() > 0) {
            entries.optJSONObject(0)?.let { return it }
        }
        return root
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

    private fun isYouTubeUrl(url: String): Boolean {
        return try {
            val host = (URI(url).host ?: "").lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
            host == "youtube.com" || host == "youtu.be" || host == "music.youtube.com"
        } catch (_: Exception) {
            false
        }
    }

    private fun headerOpt(headers: JSONObject?, key: String): String? {
        if (headers == null) return null
        headers.keys().forEach { k ->
            if (k.equals(key, ignoreCase = true)) {
                return headers.optString(k).takeIf { it.isNotBlank() }
            }
        }
        return null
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
