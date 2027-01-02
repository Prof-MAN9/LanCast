package com.example.util

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

enum class LinkRouteKind {
    YOUTUBE,
    DIRECT_VIDEO,
    DIRECT_AUDIO,
    DIRECT_IMAGE,
    WEB_PAGE,
    INVALID,
}

data class YouTubeLinkInfo(
    val videoId: String?,
    val playlistId: String?,
    val startSeconds: Long,
    val canonicalUrl: String,
    val embedUrl: String,
)

data class ClassifiedLink(
    val kind: LinkRouteKind,
    val normalizedUrl: String,
    val displayTitle: String,
    val youtube: YouTubeLinkInfo? = null,
    val errorReason: String? = null,
)

/**
 * Shared link validation, YouTube URL parser/embed builder, self-server guard,
 * and direct-media classification helper used across Castor link casting and Board embeds.
 */
object LinkCastHelper {

    private val BARE_HOST_REGEX = Regex("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(?::\\d{1,5})?(?:[/?#].*)?$")
    private val BARE_LOCALHOST_REGEX = Regex("^(?:localhost|127\\.0\\.0\\.1|0\\.0\\.0\\.0|\\[::1])(?::\\d{1,5})?(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")
    private val YOUTUBE_PLAYLIST_REGEX = Regex("^[A-Za-z0-9_-]{8,80}$")

    private val DIRECT_VIDEO_EXTENSIONS = setOf(
        ".mp4", ".m3u8", ".webm", ".mkv", ".mov", ".m4v", ".mpd", ".ts", ".3gp",
    )
    private val DIRECT_AUDIO_EXTENSIONS = setOf(
        ".mp3", ".m4a", ".wav", ".flac", ".ogg", ".aac", ".opus", ".weba",
    )
    private val DIRECT_IMAGE_EXTENSIONS = setOf(
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".avif",
    )

    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com",
        "youtu.be",
        "www.youtu.be",
    )

    fun isSafeHttpUrl(url: String): Boolean {
        val s = url.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return false
        val lower = s.lowercase(Locale.US)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        return runCatching {
            val u = URI(s)
            val scheme = u.scheme?.lowercase(Locale.US)
            (scheme == "https" || scheme == "http") && !u.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    /**
     * Normalizes user-typed or pasted input strictly into an `http://` or `https://` URL.
     * Prepends `https://` when no scheme is provided for a valid host/path.
     * Rejects unsafe schemes (`javascript:`, `data:`, `file:`, `vbscript:`, `blob:`, `ftp:`, etc.).
     */
    fun normalizeHttpUrl(rawInput: String): Result<String> {
        val trimmed = rawInput.trim().trim('"', '\'', '<', '>')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Paste a link first."))
        }
        val cleanInput = trimmed.substringBefore('|').trim()
        if (cleanInput.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("That doesn't look like a valid http or https link."))
        }
        val lower = cleanInput.lowercase(Locale.US)
        val hasScheme = cleanInput.contains("://")
        val schemePrefix = lower.substringBefore(':', "")
        if (!hasScheme && schemePrefix in setOf("javascript", "data", "file", "vbscript", "blob", "about", "mailto", "tel", "ftp", "content")) {
            return Result.failure(IllegalArgumentException("Only http and https links are supported."))
        }
        val candidate = when {
            lower.startsWith("http://") || lower.startsWith("https://") -> cleanInput
            hasScheme -> return Result.failure(IllegalArgumentException("Only http and https links are supported."))
            BARE_HOST_REGEX.matches(cleanInput) || BARE_LOCALHOST_REGEX.matches(cleanInput) -> "https://$cleanInput"
            else -> return Result.failure(IllegalArgumentException("Enter a valid http or https web link."))
        }
        if (!isSafeHttpUrl(candidate)) {
            return Result.failure(IllegalArgumentException("Enter a valid http or https web link."))
        }
        return Result.success(candidate)
    }

    fun isSelfServerUrl(url: String, localIp: String, serverPort: Int): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US)?.trim('[', ']') ?: return false
        val cleanLocalIp = localIp.trim().lowercase(Locale.US)
        val effectivePort = if (uri.port > 0) uri.port else when (uri.scheme?.lowercase(Locale.US)) {
            "http" -> 80
            "https" -> 443
            else -> -1
        }
        val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "0.0.0.0" || host == "::1"
        val isPhoneLanIp = cleanLocalIp.isNotBlank() && cleanLocalIp != "0.0.0.0" && host == cleanLocalIp
        if (!isLoopback && !isPhoneLanIp) return false
        if (effectivePort == serverPort) return true
        // Reject loopback / self-IP targeting known LanCast receiver/API routes on any port as well
        val path = (uri.path ?: "").lowercase(Locale.US)
        if (isLoopback) return true
        return path == "/watch" || path.startsWith("/api/") || path == "/stream.mjpg" || path == "/audio.pcm"
    }

    fun parseYouTubeLink(rawUrl: String): YouTubeLinkInfo? {
        val normalized = normalizeHttpUrl(rawUrl).getOrNull() ?: return null
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US)?.trim('.') ?: return null
        if (host !in YOUTUBE_HOSTS) return null

        val path = uri.rawPath.orEmpty()
        val pathSegments = path.split('/').filter { it.isNotBlank() }
        val queryParams = parseQueryParams(uri.rawQuery)
        val fragParams = parseQueryParams(uri.rawFragment)

        var videoId: String? = null
        when {
            host == "youtu.be" || host == "www.youtu.be" -> {
                videoId = pathSegments.firstOrNull()?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            }
            pathSegments.isEmpty() -> {
                videoId = queryParams["v"]?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            }
            pathSegments[0].equals("watch", ignoreCase = true) -> {
                videoId = queryParams["v"]?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
                    ?: pathSegments.getOrNull(1)?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            }
            pathSegments[0].lowercase(Locale.US) in setOf("shorts", "live", "embed", "v", "e") -> {
                val seg = pathSegments.getOrNull(1)
                if (seg != null && !seg.equals("videoseries", ignoreCase = true) && YOUTUBE_ID_REGEX.matches(seg)) {
                    videoId = seg
                }
            }
            else -> {
                videoId = queryParams["v"]?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            }
        }

        val playlistId = (queryParams["list"] ?: fragParams["list"])
            ?.takeIf { YOUTUBE_PLAYLIST_REGEX.matches(it) }

        if (videoId == null && playlistId == null) return null

        val startRaw = queryParams["t"]
            ?: queryParams["start"]
            ?: queryParams["time_continue"]
            ?: fragParams["t"]
            ?: fragParams["start"]
        val startSeconds = parseYouTubeTimeSeconds(startRaw)

        val embedBase = if (videoId != null) {
            "https://www.youtube.com/embed/$videoId"
        } else {
            "https://www.youtube.com/embed/videoseries"
        }
        val embedParams = buildList {
            add("rel=0")
            add("modestbranding=1")
            if (playlistId != null) add("list=$playlistId")
            if (startSeconds > 0L) add("start=$startSeconds")
        }.joinToString("&")

        val canonical = when {
            videoId != null && playlistId != null ->
                "https://www.youtube.com/watch?v=$videoId&list=$playlistId" + if (startSeconds > 0L) "&t=$startSeconds" else ""
            videoId != null ->
                "https://www.youtube.com/watch?v=$videoId" + if (startSeconds > 0L) "&t=$startSeconds" else ""
            else ->
                "https://www.youtube.com/playlist?list=$playlistId"
        }

        return YouTubeLinkInfo(
            videoId = videoId,
            playlistId = playlistId,
            startSeconds = startSeconds,
            canonicalUrl = canonical,
            embedUrl = "$embedBase?$embedParams",
        )
    }

    fun parseYouTubeTimeSeconds(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim().lowercase(Locale.US)
        clean.toLongOrNull()?.let { return it.coerceAtLeast(0L) }
        val match = Regex("""^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s?)?$""").matchEntire(clean) ?: return 0L
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        return (h * 3600L + m * 60L + s).coerceAtLeast(0L)
    }

    fun classifyLink(
        rawInput: String,
        localIp: String = "",
        serverPort: Int = 8080,
    ): ClassifiedLink {
        val normRes = normalizeHttpUrl(rawInput)
        val normalized = normRes.getOrElse { err ->
            return ClassifiedLink(
                kind = LinkRouteKind.INVALID,
                normalizedUrl = rawInput.trim(),
                displayTitle = rawInput.trim(),
                errorReason = err.message ?: "Enter a valid http or https link.",
            )
        }
        if (isSelfServerUrl(normalized, localIp, serverPort)) {
            return ClassifiedLink(
                kind = LinkRouteKind.INVALID,
                normalizedUrl = normalized,
                displayTitle = normalized,
                errorReason = "That link points to LanCast itself and cannot be cast inside the receiver.",
            )
        }
        val yt = parseYouTubeLink(normalized)
        if (yt != null) {
            val ytTitle = when {
                yt.videoId != null && yt.playlistId != null -> "YouTube Video + Playlist"
                yt.playlistId != null -> "YouTube Playlist"
                else -> "YouTube Video"
            }
            return ClassifiedLink(
                kind = LinkRouteKind.YOUTUBE,
                normalizedUrl = normalized,
                displayTitle = ytTitle,
                youtube = yt,
            )
        }
        val noQueryLower = normalized.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        val lower = normalized.lowercase(Locale.US)
        val host = runCatching { URI(normalized).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
        val guessName = guessFilenameTitle(normalized).ifBlank { host.ifBlank { "Cast Link" } }

        if (DIRECT_AUDIO_EXTENSIONS.any { noQueryLower.endsWith(it) } ||
            lower.contains("mime=audio") ||
            lower.contains("mime%3daudio")
        ) {
            return ClassifiedLink(
                kind = LinkRouteKind.DIRECT_AUDIO,
                normalizedUrl = normalized,
                displayTitle = guessName,
            )
        }
        if (DIRECT_IMAGE_EXTENSIONS.any { noQueryLower.endsWith(it) }) {
            return ClassifiedLink(
                kind = LinkRouteKind.DIRECT_IMAGE,
                normalizedUrl = normalized,
                displayTitle = guessName,
            )
        }
        if (isDirectVideoUrl(normalized)) {
            return ClassifiedLink(
                kind = LinkRouteKind.DIRECT_VIDEO,
                normalizedUrl = normalized,
                displayTitle = guessName,
            )
        }
        return ClassifiedLink(
            kind = LinkRouteKind.WEB_PAGE,
            normalizedUrl = normalized,
            displayTitle = host.ifBlank { normalized },
        )
    }

    fun isDirectVideoUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        val lowerNoQuery = lower.substringBefore('#').substringBefore('?')
        if (DIRECT_VIDEO_EXTENSIONS.any { lowerNoQuery.endsWith(it) }) return true
        return lower.contains("/videoplayback") ||
            lower.contains("googlevideo.com") ||
            lower.contains("mime=video") ||
            lower.contains("mime%3dvideo") ||
            lower.contains("v.redd.it/") ||
            lower.contains("video.twimg.com/") ||
            lower.contains("fbcdn.net/") ||
            lower.contains("tiktokcdn") ||
            lower.contains("akamaized.net/")
    }

    fun guessMimeTypeForDirectUrl(url: String, kind: LinkRouteKind): String {
        val clean = url.substringBefore('#').substringBefore('?').lowercase(Locale.US)
        return when (kind) {
            LinkRouteKind.DIRECT_AUDIO -> when {
                clean.endsWith(".m4a") || clean.endsWith(".aac") -> "audio/mp4"
                clean.endsWith(".wav") -> "audio/wav"
                clean.endsWith(".flac") -> "audio/flac"
                clean.endsWith(".ogg") || clean.endsWith(".opus") -> "audio/ogg"
                else -> "audio/mpeg"
            }
            LinkRouteKind.DIRECT_IMAGE -> when {
                clean.endsWith(".png") -> "image/png"
                clean.endsWith(".webp") -> "image/webp"
                clean.endsWith(".gif") -> "image/gif"
                clean.endsWith(".bmp") -> "image/bmp"
                else -> "image/jpeg"
            }
            LinkRouteKind.DIRECT_VIDEO -> when {
                clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
                clean.endsWith(".webm") -> "video/webm"
                clean.endsWith(".mkv") -> "video/x-matroska"
                clean.endsWith(".mov") -> "video/quicktime"
                else -> "video/mp4"
            }
            else -> "text/html"
        }
    }

    private fun guessFilenameTitle(url: String): String {
        val path = runCatching { URI(url).path.orEmpty().trimEnd('/') }.getOrDefault("")
        val last = path.substringAfterLast('/')
        if (last.isBlank() || last.equals("videoplayback", ignoreCase = true)) return ""
        val decoded = runCatching { URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
        return decoded.replace(Regex("[._-]+"), " ").trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val rawK = if (idx >= 0) pair.substring(0, idx) else pair
            val rawV = if (idx >= 0) pair.substring(idx + 1) else ""
            val k = runCatching { URLDecoder.decode(rawK, "UTF-8") }.getOrDefault(rawK).lowercase(Locale.US)
            val v = runCatching { URLDecoder.decode(rawV, "UTF-8") }.getOrDefault(rawV)
            if (k.isNotBlank() && v.isNotBlank()) {
                out[k] = v
            }
        }
        return out
    }
}
