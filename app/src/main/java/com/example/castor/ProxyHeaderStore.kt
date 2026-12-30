package com.example.castor

import java.security.MessageDigest
import java.util.Locale

/**
 * Bounded in-memory registry of sanitized HTTP header bundles extracted by yt-dlp
 * (Cookie, Origin, Referer, User-Agent, Authorization, custom headers) so /api/proxy
 * and rewritten HLS manifests can forward full upstream session context without
 * cramming sensitive cookies or long headers into every URL query parameter.
 */
object ProxyHeaderStore {

    private const val MAX_ENTRIES = 256
    private val lock = Any()
    private val store = object : LinkedHashMap<String, Map<String, String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, String>>?): Boolean =
            size > MAX_ENTRIES
    }

    private val blockedHeaderNames = setOf(
        "host",
        "connection",
        "content-length",
        "range",
        "accept-encoding",
        "transfer-encoding",
        "te",
        "upgrade",
        "keep-alive",
        "proxy-connection",
    )

    fun sanitizeHeaders(raw: Map<String, String>, targetUrl: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val isGoogleVideo = YouTubeClientHeaders.isGoogleVideoUrl(targetUrl)
        val out = linkedMapOf<String, String>()
        for ((kRaw, vRaw) in raw) {
            val k = kRaw.trim()
            val v = vRaw.trim()
            if (k.isEmpty() || v.isEmpty()) continue
            if (k.lowercase(Locale.US) in blockedHeaderNames) continue
            // Clean line breaks to guarantee valid HTTP/1.1 framing
            val cleanV = v.replace("\r", "").replace("\n", " ")
            if (cleanV.isEmpty()) continue
            // Do not leak youtube.com webpage Referer/Origin onto googlevideo.com CDN requests (causes 403s)
            if (isGoogleVideo &&
                (k.equals("Referer", ignoreCase = true) || k.equals("Origin", ignoreCase = true)) &&
                cleanV.contains("youtube.com", ignoreCase = true)
            ) {
                continue
            }
            out[canonicalHeaderName(k)] = cleanV
        }
        return out
    }

    fun hasExtraHeadersBeyondRefAndUa(headers: Map<String, String>): Boolean =
        headers.keys.any { !it.equals("Referer", ignoreCase = true) && !it.equals("User-Agent", ignoreCase = true) }

    fun register(headers: Map<String, String>): String? {
        if (headers.isEmpty()) return null
        val normalized = linkedMapOf<String, String>()
        headers.entries
            .sortedBy { it.key.lowercase(Locale.US) }
            .forEach { (k, v) ->
                val ck = canonicalHeaderName(k.trim())
                val cv = v.trim()
                if (ck.isNotEmpty() && cv.isNotEmpty() && ck.lowercase(Locale.US) !in blockedHeaderNames) {
                    normalized[ck] = cv
                }
            }
        if (normalized.isEmpty()) return null

        val digestInput = normalized.entries.joinToString("\n") { "${it.key}=${it.value}" }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(digestInput.toByteArray(Charsets.UTF_8))
            .take(6)
            .joinToString("") { "%02x".format(it) }
        val id = "h$hash"
        synchronized(lock) {
            store[id] = normalized.toMap()
        }
        return id
    }

    fun get(id: String?): Map<String, String> {
        if (id.isNullOrBlank()) return emptyMap()
        synchronized(lock) {
            return store[id] ?: emptyMap()
        }
    }

    fun headerIgnoreCase(headers: Map<String, String>, key: String): String? =
        headers.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value

    private fun canonicalHeaderName(name: String): String = when {
        name.equals("referer", ignoreCase = true) || name.equals("referrer", ignoreCase = true) -> "Referer"
        name.equals("user-agent", ignoreCase = true) -> "User-Agent"
        name.equals("cookie", ignoreCase = true) -> "Cookie"
        name.equals("origin", ignoreCase = true) -> "Origin"
        name.equals("authorization", ignoreCase = true) -> "Authorization"
        name.equals("accept", ignoreCase = true) -> "Accept"
        name.equals("accept-language", ignoreCase = true) -> "Accept-Language"
        else -> name
    }
}
