package com.example.castor

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/**
 * Shared YouTube/GoogleVideo client User-Agent, host classification, and MIME helpers
 * so YtDlpExtractor, VideoExtractor, LanStreamServer, and LanCastViewModel stay aligned.
 */
object YouTubeClientHeaders {

    const val CHROME_DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val ANDROID_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun isYouTubeUrl(url: String): Boolean {
        return try {
            val host = (URI(url).host ?: "").lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
            host == "youtube.com" || host == "youtu.be" || host == "music.youtube.com"
        } catch (_: Exception) {
            false
        }
    }

    fun isYouTubeWebPage(url: String): Boolean {
        return try {
            val uri = URI(url)
            val host = (uri.host ?: "").lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
            val path = (uri.path ?: "").lowercase(Locale.US)
            if (host == "youtu.be") return true
            if (host == "youtube.com" || host == "music.youtube.com") {
                path.startsWith("/watch") ||
                    path.startsWith("/shorts/") ||
                    path.startsWith("/live/") ||
                    path.startsWith("/embed/") ||
                    path.startsWith("/v/")
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isGoogleVideoUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("googlevideo.com") || lower.contains("/videoplayback")
    }

    fun detectClientUserAgent(url: String): String? {
        if (!isGoogleVideoUrl(url)) return null
        val clientType = extractQueryParam(url, "c")?.uppercase(Locale.US) ?: return null
        return when {
            clientType.startsWith("ANDROID_VR") ->
                "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            clientType.startsWith("ANDROID") ->
                "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
            clientType.startsWith("IOS") ->
                "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            clientType.startsWith("TVHTML5") ->
                "Mozilla/5.0 (SMART-TV; LINUX; Tizen 8.0) AppleWebKit/537.36 (KHTML, like Gecko) Version/8.0 TV Safari/537.36"
            clientType.startsWith("MWEB") ->
                ANDROID_MOBILE_UA
            else -> null
        }
    }

    fun mimeTypeForFormat(format: String, isHls: Boolean): String = when {
        isHls || format.equals("HLS", ignoreCase = true) -> "application/vnd.apple.mpegurl"
        format.equals("WEBM", ignoreCase = true) -> "video/webm"
        format.equals("MOV", ignoreCase = true) -> "video/quicktime"
        format.equals("MKV", ignoreCase = true) -> "video/x-matroska"
        format.equals("DASH", ignoreCase = true) -> "application/dash+xml"
        else -> "video/mp4"
    }

    fun extractQueryParam(url: String, key: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return null
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            if (pair.substring(0, idx).equals(key, ignoreCase = true)) {
                return try {
                    URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                } catch (_: Exception) {
                    pair.substring(idx + 1)
                }
            }
        }
        return null
    }
}
