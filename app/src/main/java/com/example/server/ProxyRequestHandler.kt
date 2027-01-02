package com.example.server

import com.example.castor.ProxyHeaderStore
import com.example.castor.YouTubeClientHeaders
import com.example.util.DiagnosticLogger
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Handles `/api/proxy` requests with HMAC signature verification, destination IP
 * validation on the initial target and every redirect hop, cross-origin credential
 * stripping, and signed HLS/DASH manifest rewriting.
 */
class ProxyRequestHandler(
    private val guard: ProxyAuthAndUrlGuard,
    private val client: OkHttpClient,
    private val isRunning: () -> Boolean,
    private val writeResponse: (
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String>,
    ) -> Unit,
) {
    private val winningProxyProfileByHost = ConcurrentHashMap<String, String>()

    private data class ProxyHeaderProfile(
        val name: String,
        val userAgent: String,
        val referer: String?,
        val origin: String?,
        val extraHeaders: Map<String, String> = emptyMap(),
    )

    fun handle(
        targetUrl: String,
        isHead: Boolean,
        rangeHeader: String?,
        refererHeader: String?,
        userAgentParam: String?,
        headerIdParam: String?,
        sigParam: String?,
        token: String?,
        output: OutputStream,
    ) {
        if (!targetUrl.startsWith("http://", ignoreCase = true) && !targetUrl.startsWith("https://", ignoreCase = true)) {
            DiagnosticLogger.logApp("WARN", "PROXY", "Invalid proxy target URL: ${targetUrl.take(80)}")
            writeResponse(output, 400, "Bad Request", "text/plain", "Invalid URL parameter".toByteArray(), emptyMap())
            return
        }

        if (!guard.verifyProxySignature(targetUrl, refererHeader, userAgentParam, headerIdParam, sigParam)) {
            DiagnosticLogger.logApp("WARN", "PROXY", "Rejected unsigned or tampered /api/proxy request for ${targetUrl.take(80)}")
            writeResponse(output, 403, "Forbidden", "text/plain", "Invalid or missing proxy signature".toByteArray(), emptyMap())
            return
        }

        when (val validation = guard.validateProxyTarget(targetUrl, allowExplicitMatch = true)) {
            is UrlValidationResult.Blocked -> {
                DiagnosticLogger.logApp("WARN", "PROXY", "Blocked proxy target (${validation.reason}): ${targetUrl.take(80)}")
                writeResponse(output, 403, "Forbidden", "text/plain", validation.reason.toByteArray(StandardCharsets.UTF_8), emptyMap())
                return
            }
            UrlValidationResult.Allowed -> Unit
        }

        val chromeDesktopUa = YouTubeClientHeaders.CHROME_DESKTOP_UA
        val androidMobileUa = YouTubeClientHeaders.ANDROID_MOBILE_UA

        val storedHeaders = ProxyHeaderStore.sanitizeHeaders(
            ProxyHeaderStore.get(headerIdParam),
            targetUrl,
        )
        val storedRef = ProxyHeaderStore.headerIgnoreCase(storedHeaders, "Referer")
        val storedUa = ProxyHeaderStore.headerIgnoreCase(storedHeaders, "User-Agent")
        val storedOrigin = ProxyHeaderStore.headerIgnoreCase(storedHeaders, "Origin")
        val extraHeaders = storedHeaders.filterKeys {
            !it.equals("Referer", true) && !it.equals("User-Agent", true) && !it.equals("Origin", true)
        }

        val targetHost = extractHostLower(targetUrl)
        val effRefererInput = refererHeader?.takeIf { it.isNotBlank() } ?: storedRef
        val refererHost = effRefererInput?.let { extractHostLower(it) }
        val safeExternalReferer = effRefererInput?.takeIf {
            it.isNotBlank() && (refererHost == null || targetHost == null || refererHost != targetHost)
        }
        val detectedYtUa = YouTubeClientHeaders.detectClientUserAgent(targetUrl)
        val preferredUa = userAgentParam?.takeIf { it.isNotBlank() } ?: storedUa ?: detectedYtUa ?: chromeDesktopUa
        val isGoogleVideo = YouTubeClientHeaders.isGoogleVideoUrl(targetUrl)
        val isYtWebRef = safeExternalReferer?.contains("youtube.com", ignoreCase = true) == true

        val baseProfiles = buildList {
            if (extraHeaders.isNotEmpty() || !storedOrigin.isNullOrBlank()) {
                val cleanRef = if (isGoogleVideo && isYtWebRef) null else safeExternalReferer
                val cleanOrg = if (isGoogleVideo && storedOrigin?.contains("youtube.com", true) == true) {
                    null
                } else {
                    storedOrigin ?: cleanRef?.let { deriveOrigin(it) }
                }
                add(ProxyHeaderProfile("extracted-headers", preferredUa, cleanRef, cleanOrg, extraHeaders))
            }
            if (!safeExternalReferer.isNullOrBlank() && !(isGoogleVideo && isYtWebRef)) {
                add(ProxyHeaderProfile("ext-ref", preferredUa, safeExternalReferer, deriveOrigin(safeExternalReferer), extraHeaders))
            }
            add(ProxyHeaderProfile("clean-ua", preferredUa, null, null, extraHeaders))
            if (extraHeaders.keys.any { it.equals("Cookie", ignoreCase = true) }) {
                val noCookieExtras = extraHeaders.filterKeys { !it.equals("Cookie", ignoreCase = true) }
                add(ProxyHeaderProfile("clean-ua-no-cookie", preferredUa, null, null, noCookieExtras))
            }
            if (isGoogleVideo) {
                if (!detectedYtUa.isNullOrBlank() && detectedYtUa != preferredUa) {
                    add(ProxyHeaderProfile("yt-client-ua", detectedYtUa, null, null))
                }
                add(
                    ProxyHeaderProfile(
                        name = "yt-origin",
                        userAgent = chromeDesktopUa,
                        referer = "https://www.youtube.com/",
                        origin = "https://www.youtube.com",
                    ),
                )
            }
            if (preferredUa != androidMobileUa) {
                add(ProxyHeaderProfile("mobile-clean", androidMobileUa, null, null))
            }
        }
        val cachedWinner = targetHost?.let { winningProxyProfileByHost[it] }
        val profiles = if (cachedWinner != null) {
            val idxWin = baseProfiles.indexOfFirst { it.name == cachedWinner }
            if (idxWin > 0) listOf(baseProfiles[idxWin]) + baseProfiles.filterIndexed { i, _ -> i != idxWin }
            else baseProfiles
        } else {
            baseProfiles
        }

        var lastError: Exception? = null
        var lastFailedCode = 502
        var lastErrorBody = ""
        var headersSentToClient = false
        var activeRangeHeader = rangeHeader
        var retriedWithoutRange = false

        for ((idx, profile) in profiles.withIndex()) {
            val isLast = idx == profiles.lastIndex
            try {
                val tStartMs = System.currentTimeMillis()
                val hopResult = executeWithValidatedRedirects(
                    initialUrl = targetUrl,
                    profile = profile,
                    rangeHeader = activeRangeHeader,
                    isHead = isHead,
                )
                if (hopResult is RedirectOutcome.Blocked) {
                    DiagnosticLogger.logApp("WARN", "PROXY", "Blocked redirect (${hopResult.reason}) from ${targetUrl.take(80)}")
                    writeResponse(
                        output,
                        403,
                        "Forbidden",
                        "text/plain",
                        hopResult.reason.toByteArray(StandardCharsets.UTF_8),
                        emptyMap(),
                    )
                    return
                }
                val resp = (hopResult as RedirectOutcome.Response).response
                resp.use {
                    val ttfbMs = System.currentTimeMillis() - tStartMs
                    lastFailedCode = resp.code

                    val rawContentType = resp.header("Content-Type") ?: ""
                    val finalUrl = resp.request.url.toString()
                    val contentType = normalizeProxyMimeType(finalUrl, rawContentType)
                    val isHlsPlaylist = !isHead && (
                        finalUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                            contentType.contains("mpegurl", ignoreCase = true)
                        )
                    val isDashManifest = !isHead && (
                        finalUrl.substringBefore('?').endsWith(".mpd", ignoreCase = true) ||
                            contentType.contains("dash+xml", ignoreCase = true)
                        )
                    val looksLikeTextError = !isHlsPlaylist && !isDashManifest && !isHead &&
                        (resp.isSuccessful || resp.code == 206) &&
                        (rawContentType.startsWith("text/", true) || rawContentType.contains("json", true) || rawContentType.contains("xml", true))

                    if (resp.code == 416 && !activeRangeHeader.isNullOrBlank() && !retriedWithoutRange) {
                        DiagnosticLogger.logApp("WARN", "PROXY", "HTTP 416 on range=$activeRangeHeader; retrying without Range")
                        activeRangeHeader = null
                        retriedWithoutRange = true
                        return@use
                    }

                    val shouldRetryProfile = !isLast && (
                        resp.code in listOf(400, 401, 403, 404, 410, 429, 502, 503, 504) || looksLikeTextError
                        )
                    if (shouldRetryProfile) {
                        val snippet = if (!isHead) {
                            runCatching { resp.peekBody(200).string().replace(Regex("\\s+"), " ").trim().take(120) }.getOrDefault("")
                        } else ""
                        lastErrorBody = snippet
                        DiagnosticLogger.logApp(
                            "WARN",
                            "PROXY",
                            "Profile=${profile.name} HTTP ${resp.code} ct=$rawContentType (${ttfbMs}ms) retrying next${if (snippet.isNotEmpty()) " body=$snippet" else ""} · ${targetUrl.take(90)}",
                        )
                        if (resp.code >= 500 || resp.code == 429) Thread.sleep(150L * (idx + 1))
                        return@use
                    }

                    if (!resp.isSuccessful && resp.code != 206 && !isHead) {
                        lastErrorBody = runCatching { resp.peekBody(240).string().replace(Regex("\\s+"), " ").trim().take(160) }.getOrDefault("")
                    } else if ((resp.isSuccessful || resp.code == 206) && targetHost != null) {
                        if (winningProxyProfileByHost.size > 128) winningProxyProfileByHost.clear()
                        winningProxyProfileByHost[targetHost] = profile.name
                    }

                    DiagnosticLogger.logApp(
                        if (resp.isSuccessful || resp.code == 206) "INFO" else "WARN",
                        "PROXY",
                        "${if (isHead) "HEAD" else "GET"} ${resp.code} (${ttfbMs}ms) profile=${profile.name} type=$contentType len=${resp.header("Content-Length") ?: "?"} range=${activeRangeHeader ?: "none"}${if (lastErrorBody.isNotEmpty() && !resp.isSuccessful && resp.code != 206) " body=$lastErrorBody" else ""} ${targetUrl.take(100)}",
                    )

                    if (isHlsPlaylist && resp.isSuccessful) {
                        val playlist = resp.body?.string().orEmpty()
                        val rewritten = guard.rewriteHlsPlaylist(
                            playlist = playlist,
                            baseUrl = finalUrl,
                            referer = safeExternalReferer,
                            userAgent = userAgentParam ?: storedUa,
                            headerId = headerIdParam,
                            token = token,
                        )
                        headersSentToClient = true
                        writeResponse(
                            output,
                            resp.code,
                            resp.message.ifBlank { "OK" },
                            "application/vnd.apple.mpegurl",
                            rewritten.toByteArray(StandardCharsets.UTF_8),
                            mapOf(
                                "Access-Control-Allow-Origin" to "*",
                                "Cross-Origin-Resource-Policy" to "cross-origin",
                            ),
                        )
                        return
                    }

                    if (isDashManifest && resp.isSuccessful) {
                        val manifest = resp.body?.string().orEmpty()
                        val rewritten = guard.rewriteDashManifest(
                            manifest = manifest,
                            baseUrl = finalUrl,
                            referer = safeExternalReferer,
                            userAgent = userAgentParam ?: storedUa,
                            headerId = headerIdParam,
                            token = token,
                        )
                        headersSentToClient = true
                        writeResponse(
                            output,
                            resp.code,
                            resp.message.ifBlank { "OK" },
                            "application/dash+xml",
                            rewritten.toByteArray(StandardCharsets.UTF_8),
                            mapOf(
                                "Access-Control-Allow-Origin" to "*",
                                "Cross-Origin-Resource-Policy" to "cross-origin",
                            ),
                        )
                        return
                    }

                    val statusText = resp.message.ifBlank { if (resp.code == 206) "Partial Content" else "OK" }
                    val contentEncoding = resp.header("Content-Encoding").orEmpty()
                    val acceptRanges = resp.header("Accept-Ranges")
                    val sb = StringBuilder()
                    sb.append("HTTP/1.1 ${resp.code} $statusText\r\n")
                    sb.append("Content-Type: $contentType\r\n")
                    sb.append("Access-Control-Allow-Origin: *\r\n")
                    sb.append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\n")
                    sb.append("Cross-Origin-Resource-Policy: cross-origin\r\n")
                    sb.append("Cache-Control: no-store\r\n")
                    if (!acceptRanges.isNullOrBlank()) {
                        sb.append("Accept-Ranges: $acceptRanges\r\n")
                    } else if (resp.code == 206 || resp.header("Content-Range") != null) {
                        sb.append("Accept-Ranges: bytes\r\n")
                    }
                    resp.header("Content-Range")?.let { sb.append("Content-Range: $it\r\n") }
                    if (contentEncoding.isBlank() || contentEncoding.equals("identity", true)) {
                        resp.header("Content-Length")?.let { sb.append("Content-Length: $it\r\n") }
                    }
                    sb.append("Connection: close\r\n\r\n")
                    output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
                    output.flush()
                    headersSentToClient = true

                    if (!isHead) {
                        val bodyStream = resp.body?.byteStream() ?: return
                        val buf = ByteArray(64 * 1024)
                        var bytesCopied = 0L
                        while (isRunning()) {
                            val read = bodyStream.read(buf)
                            if (read == -1) break
                            try {
                                output.write(buf, 0, read)
                                bytesCopied += read
                                if (bytesCopied <= 262_144L) output.flush()
                            } catch (_: IOException) {
                                if (bytesCopied < 16_384L) {
                                    DiagnosticLogger.logApp("INFO", "PROXY", "Client closed early after ${bytesCopied}B (range=${activeRangeHeader ?: "none"})")
                                }
                                return
                            }
                        }
                    }
                    try {
                        output.flush()
                    } catch (_: IOException) {
                    }
                    return
                }
            } catch (e: IOException) {
                if (headersSentToClient) return
                lastError = e
                DiagnosticLogger.logApp("WARN", "PROXY", "Upstream IO error profile=${profile.name}: ${e.message} ${targetUrl.take(100)}")
                if (!isLast) {
                    try {
                        Thread.sleep(200L * (idx + 1))
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            } catch (e: Exception) {
                if (headersSentToClient) return
                lastError = e
                DiagnosticLogger.logApp("ERROR", "PROXY", "Unexpected error profile=${profile.name}: ${e.javaClass.simpleName}: ${e.message}")
                break
            }
        }

        if (!headersSentToClient) {
            val detail = lastErrorBody.ifBlank { lastError?.message ?: "Upstream rejected request" }
            writeResponse(
                output,
                if (lastFailedCode in 400..599) lastFailedCode else 502,
                if (lastFailedCode == 403) "Forbidden" else "Bad Gateway",
                "text/plain",
                "Proxy error (HTTP $lastFailedCode): $detail".toByteArray(StandardCharsets.UTF_8),
                emptyMap(),
            )
        }
    }

    private sealed class RedirectOutcome {
        data class Response(val response: okhttp3.Response) : RedirectOutcome()
        data class Blocked(val reason: String) : RedirectOutcome()
    }

    private fun executeWithValidatedRedirects(
        initialUrl: String,
        profile: ProxyHeaderProfile,
        rangeHeader: String?,
        isHead: Boolean,
    ): RedirectOutcome {
        var currentUrl = initialUrl
        var stripCredentials = false
        for (hop in 0..ProxyAuthAndUrlGuard.MAX_REDIRECTS) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", profile.userAgent)
                .header("Accept-Encoding", "identity")
                .header("Accept", "*/*")
            profile.extraHeaders.forEach { (k, v) ->
                if (!stripCredentials || (!k.equals("Cookie", true) && !k.equals("Authorization", true))) {
                    reqBuilder.header(k, v)
                }
            }
            if (!profile.referer.isNullOrBlank()) reqBuilder.header("Referer", profile.referer)
            if (!profile.origin.isNullOrBlank()) reqBuilder.header("Origin", profile.origin)
            if (!rangeHeader.isNullOrBlank()) reqBuilder.header("Range", rangeHeader)
            if (isHead) reqBuilder.head()

            val resp = client.newCall(reqBuilder.build()).execute()
            val location = resp.header("Location")
            val isRedirect = resp.code in listOf(301, 302, 303, 307, 308) && !location.isNullOrBlank()
            if (!isRedirect) {
                return RedirectOutcome.Response(resp)
            }
            resp.close()
            if (hop == ProxyAuthAndUrlGuard.MAX_REDIRECTS) {
                return RedirectOutcome.Blocked("Too many redirects")
            }
            val nextUrl = try {
                URI(currentUrl).resolve(location).toString()
            } catch (_: Exception) {
                return RedirectOutcome.Blocked("Malformed redirect URL")
            }
            when (val v = guard.validateProxyTarget(nextUrl, allowExplicitMatch = false)) {
                is UrlValidationResult.Blocked -> return RedirectOutcome.Blocked(v.reason)
                UrlValidationResult.Allowed -> Unit
            }
            if (ProxyAuthAndUrlGuard.isCrossOriginUrl(currentUrl, nextUrl)) {
                stripCredentials = true
            }
            currentUrl = nextUrl
        }
        return RedirectOutcome.Blocked("Too many redirects")
    }

    companion object {
        fun extractHostLower(url: String): String? = try {
            URI(url).host?.lowercase(Locale.US)
        } catch (_: Exception) {
            null
        }

        fun deriveOrigin(url: String): String? = try {
            val uri = URI(url)
            if (uri.scheme != null && uri.host != null) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                "${uri.scheme}://${uri.host}$portPart"
            } else null
        } catch (_: Exception) {
            null
        }

        fun normalizeProxyMimeType(targetUrl: String, upstream: String): String {
            val clean = targetUrl.substringBefore('#').substringBefore('?').lowercase(Locale.US)
            val lower = upstream.lowercase(Locale.US)
            if (lower.isNotBlank() && lower != "application/octet-stream" && lower != "binary/octet-stream") {
                return upstream
            }
            val query = targetUrl.substringAfter('?', "").substringBefore('#')
            if (query.isNotBlank()) {
                val queryMime = query.split('&').firstNotNullOfOrNull { pair ->
                    val eq = pair.indexOf('=')
                    if (eq > 0 && pair.substring(0, eq).equals("mime", ignoreCase = true)) {
                        try {
                            URLDecoder.decode(pair.substring(eq + 1), "UTF-8").lowercase(Locale.US)
                        } catch (_: Exception) {
                            pair.substring(eq + 1).lowercase(Locale.US)
                        }
                    } else null
                }
                if (!queryMime.isNullOrBlank() && (queryMime.startsWith("video/") || queryMime.startsWith("audio/") || queryMime.contains("mpegurl") || queryMime.contains("dash+xml"))) {
                    return queryMime
                }
            }
            return when {
                clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
                clean.endsWith(".mpd") -> "application/dash+xml"
                clean.endsWith(".ts") -> "video/mp2t"
                clean.endsWith(".m4s") -> "video/iso.segment"
                clean.endsWith(".mp4") || clean.endsWith(".m4v") || clean.endsWith("/videoplayback") -> "video/mp4"
                clean.endsWith(".webm") -> "video/webm"
                clean.endsWith(".mov") -> "video/quicktime"
                clean.endsWith(".mkv") -> "video/x-matroska"
                else -> upstream.ifBlank { "application/octet-stream" }
            }
        }
    }
}
