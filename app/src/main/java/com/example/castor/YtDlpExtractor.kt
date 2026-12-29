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
import java.util.Locale

/**
 * On-device yt-dlp stream URL resolver powered by the bundled youtubedl-android library.
 * Resolves direct playable video/audio/HLS URLs + matching HTTP headers without downloading
 * full videos to disk and without fetching runtime code updates (zero DCL).
 */
class YtDlpExtractor(private val appContext: Context) {

    private val initMutex = Mutex()
    @Volatile private var initialized = false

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
                DiagnosticLogger.logApp("OK", "YTDLP", "Embedded yt-dlp initialized")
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

        try {
            DiagnosticLogger.logApp("INFO", "YTDLP", "Resolving URL: $sourceUrl")
            val primaryFormat = "best[ext=mp4][vcodec!=none][acodec!=none]/best[ext=mp4]/best[vcodec!=none][acodec!=none]/best"
            fun runQuery(formatExpr: String) = YoutubeDL.getInstance().execute(
                YoutubeDLRequest(sourceUrl).apply {
                    addOption("--no-playlist")
                    addOption("--dump-single-json")
                    addOption("--no-warnings")
                    addOption("--no-check-certificates")
                    addOption("--socket-timeout", "15")
                    addOption("-f", formatExpr)
                },
            )

            val response = try {
                runQuery(primaryFormat)
            } catch (firstErr: Exception) {
                val msg = firstErr.message.orEmpty()
                if (msg.contains("format", ignoreCase = true) || msg.contains("Requested", ignoreCase = true)) {
                    DiagnosticLogger.logApp("WARN", "YTDLP", "Retrying with fallback format selector: $msg")
                    runQuery("best")
                } else {
                    throw firstErr
                }
            }
            val rawJson = response.out.trim()
            if (rawJson.isEmpty()) {
                val errHint = response.err.lineSequence().lastOrNull { it.isNotBlank() }
                    ?: "No stream metadata returned."
                return@withContext Result.failure(IllegalStateException(cleanErrorMessage(errHint)))
            }

            val jsonLine = rawJson.lineSequence().lastOrNull { it.trimStart().startsWith("{") } ?: rawJson
            val info = JSONObject(jsonLine)

            val title = info.optString("title").takeIf { it.isNotBlank() } ?: "Cast Video"
            val thumbnail = info.optString("thumbnail").takeIf { it.startsWith("http", true) }
            val topHeaders = info.optJSONObject("http_headers")
            val topRef = headerOpt(topHeaders, "Referer")
            val topUa = headerOpt(topHeaders, "User-Agent")

            data class RawFmt(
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

            val parsedFormats = mutableListOf<RawFmt>()
            val seenUrls = linkedSetOf<String>()

            fun addCandidate(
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
                if (!seenUrls.add(url)) return

                val isHls = protocol.contains("m3u8", true) ||
                    ext.equals("m3u8", true) ||
                    url.substringBefore('?').endsWith(".m3u8", true)
                val fmt = when {
                    isHls -> "HLS"
                    ext.equals("webm", true) -> "WEBM"
                    ext.equals("mov", true) -> "MOV"
                    ext.equals("mkv", true) -> "MKV"
                    else -> "MP4"
                }
                val hasVideo = vcodec.isNotBlank() && !vcodec.equals("none", true)
                val hasAudio = acodec.isNotBlank() && !acodec.equals("none", true)
                val muxed = hasVideo && hasAudio || (vcodec.isBlank() && acodec.isBlank())

                // Strongly prefer browser-native muxed MP4 streams (with both audio & video) over split tracks
                val score = when {
                    muxed && fmt == "MP4" -> 1000 + height
                    muxed && fmt == "WEBM" -> 800 + height
                    muxed && isHls -> 600 + height
                    isHls -> 500 + height
                    fmt == "MP4" && hasVideo -> 200 + height
                    else -> 50 + height
                }
                val resTag = if (height > 0) "${height}p" else note.ifBlank { "Best" }
                val label = "$resTag · $fmt" + if (hasVideo && !hasAudio) " (video only)" else ""
                parsedFormats.add(
                    RawFmt(
                        url = url,
                        label = label,
                        format = fmt,
                        isHls = isHls,
                        height = height,
                        referer = headerOpt(headersObj, "Referer") ?: topRef,
                        userAgent = headerOpt(headersObj, "User-Agent") ?: topUa,
                        sizeBytes = sizeBytes?.takeIf { it > 0L },
                        score = score,
                    ),
                )
            }

            // 1. Primary resolved URL selected by yt-dlp's -f expression
            addCandidate(
                url = info.optString("url").takeIf { it.isNotBlank() },
                ext = info.optString("ext", "mp4"),
                protocol = info.optString("protocol", ""),
                height = info.optInt("height", 0),
                vcodec = info.optString("vcodec", ""),
                acodec = info.optString("acodec", ""),
                headersObj = topHeaders,
                sizeBytes = info.optLong("filesize", -1L).takeIf { it > 0 }
                    ?: info.optLong("filesize_approx", -1L).takeIf { it > 0 },
                note = "Selected",
            )

            // 2. Additional muxed & HLS backup candidates from formats array
            val formatsArr = info.optJSONArray("formats")
            if (formatsArr != null) {
                for (i in 0 until formatsArr.length()) {
                    val f = formatsArr.optJSONObject(i) ?: continue
                    val vcodec = f.optString("vcodec", "")
                    val acodec = f.optString("acodec", "")
                    val protocol = f.optString("protocol", "")
                    val isHls = protocol.contains("m3u8", true)
                    val isMuxed = !vcodec.equals("none", true) && !acodec.equals("none", true)
                    if (!isMuxed && !isHls) continue
                    val fUrl = f.optString("url")
                    if (fUrl.isBlank()) continue
                    addCandidate(
                        url = fUrl,
                        ext = f.optString("ext", "mp4"),
                        protocol = protocol,
                        height = f.optInt("height", 0),
                        vcodec = vcodec,
                        acodec = acodec,
                        headersObj = f.optJSONObject("http_headers"),
                        sizeBytes = f.optLong("filesize", -1L).takeIf { it > 0 }
                            ?: f.optLong("filesize_approx", -1L).takeIf { it > 0 },
                        note = f.optString("format_note", ""),
                    )
                }
            }

            if (parsedFormats.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("yt-dlp found this page but no direct playable stream URLs were available."),
                )
            }

            val sorted = parsedFormats.sortedByDescending { it.score }.take(8)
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
                "Resolved \"$title\" (${best.format}, ${candidates.size} source${if (candidates.size == 1) "" else "s"})",
            )

            Result.success(
                ExtractedMedia(
                    sourceUrl = sourceUrl,
                    streamUrl = best.url,
                    proxyUrl = buildProxyUrl(localBaseUrl, best.url, best.referer, best.userAgent),
                    title = title,
                    format = best.format,
                    contentType = mimeType,
                    isHls = best.isHls,
                    useProxy = true,
                    refererUrl = best.referer,
                    userAgent = best.userAgent,
                    sizeBytes = best.sizeBytes,
                    thumbnailUrl = thumbnail,
                    candidates = candidates,
                ),
            )
        } catch (e: Exception) {
            val msg = cleanErrorMessage(e.message ?: "yt-dlp extraction failed.")
            DiagnosticLogger.logApp("WARN", "YTDLP", "Failed for $sourceUrl: $msg")
            Result.failure(IllegalStateException(msg, e))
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
            cleaned.length > 220 -> cleaned.take(217) + "…"
            cleaned.isBlank() -> "Unable to extract a playable video stream from this URL."
            else -> cleaned
        }
    }
}
