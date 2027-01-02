package com.example.server

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

sealed class UrlValidationResult {
    data object Allowed : UrlValidationResult()
    data class Blocked(val reason: String) : UrlValidationResult()
}

/**
 * Cryptographic URL signing, destination address validation, and playlist
 * rewriting safeguards for LanCast's local HTTP proxy and DLNA playback links.
 */
class ProxyAuthAndUrlGuard(
    secretKeyBytes: ByteArray = generateSecretKey(),
    private val hostResolver: (String) -> Array<InetAddress> = { host -> InetAddress.getAllByName(host) },
) {
    private val secretKey = SecretKeySpec(secretKeyBytes.copyOf(), HMAC_ALGORITHM)

    /**
     * Exact normalized URLs (`scheme://host:port/path`) explicitly cast by the user.
     * Local/private/link-local addresses are refused unless explicitly entered here.
     */
    private val allowlistedCastUrls: MutableSet<String> = Collections.synchronizedSet(
        LinkedHashSet<String>(),
    )

    fun allowExplicitCastUrl(rawUrl: String) {
        val key = normalizeAllowlistKey(rawUrl) ?: return
        synchronized(allowlistedCastUrls) {
            if (allowlistedCastUrls.size >= MAX_ALLOWLIST_ENTRIES) {
                val oldest = allowlistedCastUrls.iterator()
                if (oldest.hasNext()) {
                    oldest.next()
                    oldest.remove()
                }
            }
            allowlistedCastUrls.add(key)
        }
    }

    fun clearAllowlist() {
        allowlistedCastUrls.clear()
    }

    fun isExplicitlyAllowlisted(rawUrl: String): Boolean {
        val key = normalizeAllowlistKey(rawUrl) ?: return false
        return synchronized(allowlistedCastUrls) { allowlistedCastUrls.contains(key) }
    }

    fun signProxyTarget(
        targetUrl: String,
        referer: String? = null,
        userAgent: String? = null,
        headerId: String? = null,
    ): String {
        val payload = buildString {
            append("proxy:v1\n")
            append(targetUrl)
            append('\n')
            append(referer.orEmpty())
            append('\n')
            append(userAgent.orEmpty())
            append('\n')
            append(headerId.orEmpty())
        }
        return hmacHex(payload)
    }

    fun verifyProxySignature(
        targetUrl: String,
        referer: String? = null,
        userAgent: String? = null,
        headerId: String? = null,
        submittedSig: String?,
    ): Boolean {
        if (submittedSig.isNullOrBlank()) return false
        val expected = signProxyTarget(targetUrl, referer, userAgent, headerId)
        return constantTimeEquals(expected, submittedSig.lowercase(Locale.US))
    }

    fun buildSignedProxyUrl(
        basePrefix: String,
        targetUrl: String,
        referer: String? = null,
        userAgent: String? = null,
        headerId: String? = null,
        token: String? = null,
    ): String {
        val encodedUrl = URLEncoder.encode(targetUrl, "UTF-8")
        val refPart = if (!referer.isNullOrBlank()) "&ref=${URLEncoder.encode(referer, "UTF-8")}" else ""
        val uaPart = if (!userAgent.isNullOrBlank()) "&ua=${URLEncoder.encode(userAgent, "UTF-8")}" else ""
        val hidPart = if (!headerId.isNullOrBlank()) "&hid=${URLEncoder.encode(headerId, "UTF-8")}" else ""
        val tokPart = if (!token.isNullOrBlank()) "&token=${URLEncoder.encode(token, "UTF-8")}" else ""
        val sig = signProxyTarget(targetUrl, referer, userAgent, headerId)
        return "$basePrefix/api/proxy?url=$encodedUrl$refPart$uaPart$hidPart&sig=$sig$tokPart"
    }

    /**
     * Generates a scoped signature for a single DLNA media URL (`/api/local/...`,
     * `/api/proxy?...`, or `/api/slides/...`) so TVs can fetch the cast media without
     * typing a PIN or receiving a full session token.
     */
    fun signDlnaMediaUrl(rawUrl: String): String {
        val canonical = canonicalizePathAndQuery(rawUrl, excludeParam = DLNA_SIG_PARAM) ?: return rawUrl
        val sig = hmacHex("dlna:v1\n$canonical")
        val withoutFrag = rawUrl.substringBefore('#')
        val frag = if ('#' in rawUrl) "#" + rawUrl.substringAfter('#') else ""
        val stripped = stripQueryParam(withoutFrag, DLNA_SIG_PARAM)
        val sep = if ('?' in stripped) "&" else "?"
        return "$stripped$sep$DLNA_SIG_PARAM=$sig$frag"
    }

    fun verifyDlnaMediaSignature(path: String, query: String, submittedSig: String?): Boolean {
        if (submittedSig.isNullOrBlank()) return false
        if (!isDlnaSignablePath(path)) return false
        val fullTarget = if (query.isBlank()) path else "$path?$query"
        val canonical = canonicalizePathAndQuery(fullTarget, excludeParam = DLNA_SIG_PARAM) ?: return false
        val expected = hmacHex("dlna:v1\n$canonical")
        return constantTimeEquals(expected, submittedSig.lowercase(Locale.US))
    }

    fun validateProxyTarget(url: String, allowExplicitMatch: Boolean = true): UrlValidationResult {
        val trimmed = url.trim()
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult.Blocked("Malformed target URL")
        }
        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") {
            return UrlValidationResult.Blocked("Only http and https URLs are allowed")
        }
        if (uri.userInfo != null) {
            return UrlValidationResult.Blocked("Embedded URL credentials are not allowed")
        }
        val rawHost = uri.host?.trim()?.trimStart('[')?.trimEnd(']')
        if (rawHost.isNullOrBlank()) {
            return UrlValidationResult.Blocked("Missing target host")
        }

        val resolved = try {
            hostResolver(rawHost)
        } catch (_: Exception) {
            return UrlValidationResult.Blocked("Could not resolve host")
        }
        if (resolved.isEmpty()) {
            return UrlValidationResult.Blocked("Host resolved to no addresses")
        }

        val anyBlocked = resolved.any { isBlockedAddress(it) }
        if (anyBlocked) {
            if (allowExplicitMatch && isExplicitlyAllowlisted(trimmed)) {
                return UrlValidationResult.Allowed
            }
            return UrlValidationResult.Blocked("Refused private, loopback, or link-local address")
        }
        return UrlValidationResult.Allowed
    }

    fun rewriteHlsPlaylist(
        playlist: String,
        baseUrl: String,
        referer: String?,
        userAgent: String?,
        headerId: String?,
        token: String?,
    ): String {
        val base = try {
            URI(baseUrl)
        } catch (_: Exception) {
            return playlist
        }
        val uriAttrRegex = Regex("""URI="([^"]+)"""")

        fun proxyWrap(raw: String): String = try {
            val resolved = base.resolve(raw).toString()
            buildSignedProxyUrl(
                basePrefix = "",
                targetUrl = resolved,
                referer = referer,
                userAgent = userAgent,
                headerId = headerId,
                token = token,
            )
        } catch (_: Exception) {
            raw
        }

        return playlist.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> line
                trimmed.startsWith("#") -> uriAttrRegex.replace(line) { m ->
                    """URI="${proxyWrap(m.groupValues[1])}""""
                }
                else -> proxyWrap(trimmed)
            }
        }
    }

    /**
     * Rewrites `<BaseURL>` elements and non-template `media`/`initialization`/`sourceURL`
     * attributes in DASH (`.mpd`) manifests into signed `/api/proxy` URLs.
     * Template URLs containing `$...$` placeholders are preserved because segment names
     * are substituted by the player at runtime.
     */
    fun rewriteDashManifest(
        manifest: String,
        baseUrl: String,
        referer: String?,
        userAgent: String?,
        headerId: String?,
        token: String?,
    ): String {
        val base = try {
            URI(baseUrl)
        } catch (_: Exception) {
            return manifest
        }

        fun wrapIfConcrete(raw: String): String {
            val clean = raw.trim()
            if (clean.isEmpty() || clean.contains('$') || clean.startsWith("/api/proxy?")) {
                return raw
            }
            return try {
                val resolved = base.resolve(clean).toString()
                if (!resolved.startsWith("http://", true) && !resolved.startsWith("https://", true)) {
                    return raw
                }
                buildSignedProxyUrl(
                    basePrefix = "",
                    targetUrl = resolved,
                    referer = referer,
                    userAgent = userAgent,
                    headerId = headerId,
                    token = token,
                ).replace("&", "&amp;")
            } catch (_: Exception) {
                raw
            }
        }

        val baseUrlTagRegex = Regex("""(<BaseURL[^>]*>)([^<]+)(</BaseURL>)""", RegexOption.IGNORE_CASE)
        val attrRegex = Regex("""(\b(?:media|initialization|sourceURL)=")([^"]+)(")""", RegexOption.IGNORE_CASE)

        val withBase = baseUrlTagRegex.replace(manifest) { m ->
            val unescaped = m.groupValues[2].replace("&amp;", "&")
            "${m.groupValues[1]}${wrapIfConcrete(unescaped)}${m.groupValues[3]}"
        }
        return attrRegex.replace(withBase) { m ->
            val unescaped = m.groupValues[2].replace("&amp;", "&")
            "${m.groupValues[1]}${wrapIfConcrete(unescaped)}${m.groupValues[3]}"
        }
    }

    private fun hmacHex(message: String): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(secretKey)
        val bytes = mac.doFinal(message.toByteArray(StandardCharsets.UTF_8))
        val hex = CharArray(bytes.size * 2)
        val alphabet = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = alphabet[v ushr 4]
            hex[i * 2 + 1] = alphabet[v and 0x0F]
        }
        return String(hex)
    }

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val MAX_ALLOWLIST_ENTRIES = 64
        const val PROXY_SIG_PARAM = "sig"
        const val DLNA_SIG_PARAM = "dlna_sig"
        const val MAX_REDIRECTS = 5

        val shared: ProxyAuthAndUrlGuard by lazy { ProxyAuthAndUrlGuard() }

        fun generateSecretKey(): ByteArray {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return bytes
        }

        fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(
                a.toByteArray(StandardCharsets.UTF_8),
                b.toByteArray(StandardCharsets.UTF_8),
            )

        fun isDlnaSignablePath(path: String): Boolean =
            path == "/api/proxy" ||
                path == "/api/local" ||
                path.startsWith("/api/local/") ||
                path.startsWith("/api/slides/")

        fun isCrossOriginMediaPath(path: String): Boolean =
            path == "/api/proxy" ||
                path == "/api/local" ||
                path.startsWith("/api/local/") ||
                path.startsWith("/api/slides/") ||
                path == "/stream.mjpg" ||
                path == "/audio.pcm" ||
                path == "/js/hls.min.js" ||
                path.startsWith("/fonts/")

        fun isBlockedAddress(addr: InetAddress): Boolean {
            if (addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress
            ) {
                return true
            }
            val bytes = addr.address
            if (addr is Inet4Address && bytes.size == 4) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                // 0.0.0.0/8, 10.0.0.0/8, 127.0.0.0/8, 169.254.0.0/16, 172.16.0.0/12, 192.168.0.0/16
                return b0 == 0 ||
                    b0 == 10 ||
                    b0 == 127 ||
                    (b0 == 169 && b1 == 254) ||
                    (b0 == 172 && b1 in 16..31) ||
                    (b0 == 192 && b1 == 168)
            }
            if (addr is Inet6Address && bytes.size == 16) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                // IPv6 Unique Local Address (fc00::/7)
                if ((b0 and 0xFE) == 0xFC) return true
                // IPv6 link-local (fe80::/10)
                if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
                // IPv4-mapped IPv6 (::ffff:x.x.x.x)
                val isV4Mapped = (0..9).all { bytes[it].toInt() == 0 } &&
                    (bytes[10].toInt() and 0xFF) == 0xFF &&
                    (bytes[11].toInt() and 0xFF) == 0xFF
                if (isV4Mapped) {
                    val v4 = InetAddress.getByAddress(bytes.copyOfRange(12, 16))
                    return isBlockedAddress(v4)
                }
            }
            return false
        }

        fun normalizeAllowlistKey(rawUrl: String): String? {
            return try {
                val uri = URI(rawUrl.trim())
                val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
                if (scheme != "http" && scheme != "https") return null
                val host = uri.host?.lowercase(Locale.US) ?: return null
                val port = when {
                    uri.port != -1 -> uri.port
                    scheme == "https" -> 443
                    else -> 80
                }
                val path = uri.rawPath.orEmpty().ifBlank { "/" }
                "$scheme://$host:$port$path"
            } catch (_: Exception) {
                null
            }
        }

        fun canonicalizePathAndQuery(rawUrl: String, excludeParam: String): String? {
            return try {
                val withoutFrag = rawUrl.substringBefore('#')
                val afterScheme = if (withoutFrag.contains("://")) {
                    val uri = URI(withoutFrag)
                    val path = uri.rawPath.orEmpty().ifBlank { "/" }
                    val query = uri.rawQuery.orEmpty()
                    if (query.isEmpty()) path else "$path?$query"
                } else {
                    withoutFrag
                }
                val path = afterScheme.substringBefore('?').ifBlank { "/" }
                val query = afterScheme.substringAfter('?', "")
                if (query.isBlank()) return path
                val pairs = query.split('&').mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) return@mapNotNull null
                    val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                    if (key == excludeParam) return@mapNotNull null
                    val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                    key to value
                }.sortedWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })
                if (pairs.isEmpty()) {
                    path
                } else {
                    val encodedQuery = pairs.joinToString("&") { (k, v) ->
                        "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
                    }
                    "$path?$encodedQuery"
                }
            } catch (_: Exception) {
                null
            }
        }

        fun stripQueryParam(url: String, paramName: String): String {
            val path = url.substringBefore('?')
            val query = url.substringAfter('?', "")
            if (query.isBlank()) return path
            val kept = query.split('&').filter { pair ->
                val idx = pair.indexOf('=')
                val key = if (idx > 0) {
                    runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault(pair.substring(0, idx))
                } else pair
                key != paramName
            }
            return if (kept.isEmpty()) path else "$path?${kept.joinToString("&")}"
        }

        fun isCrossOriginUrl(a: String, b: String): Boolean {
            return try {
                val ua = URI(a)
                val ub = URI(b)
                val sa = ua.scheme?.lowercase(Locale.US)
                val sb = ub.scheme?.lowercase(Locale.US)
                val ha = ua.host?.lowercase(Locale.US)
                val hb = ub.host?.lowercase(Locale.US)
                val pa = if (ua.port != -1) ua.port else if (sa == "https") 443 else 80
                val pb = if (ub.port != -1) ub.port else if (sb == "https") 443 else 80
                sa != sb || ha != hb || pa != pb
            } catch (_: Exception) {
                true
            }
        }
    }
}
