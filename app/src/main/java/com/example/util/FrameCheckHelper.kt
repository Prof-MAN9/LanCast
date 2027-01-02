package com.example.util

import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request

enum class FramingVerdict {
    ALLOWED,
    BLOCKED,
    CHECK_FAILED,
}

data class FrameCheckResult(
    val verdict: FramingVerdict,
    val finalUrl: String,
    val reason: String? = null,
    val isHttpTarget: Boolean = false,
)

/**
 * Pre-flight iframe compatibility checker run from the phone before casting arbitrary web pages.
 * Follows HTTP redirects with an 8s timeout, inspects CSP `frame-ancestors` (which overrides
 * `X-Frame-Options`), `X-Frame-Options`, and mixed-content compatibility.
 */
object FrameCheckHelper {

    private const val PREFLIGHT_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun checkPageFraming(
        targetUrl: String,
        receiverOrigin: String,
        localIp: String,
        serverPort: Int,
        httpClient: OkHttpClient = client,
    ): FrameCheckResult = withContext(Dispatchers.IO) {
        var currentUrl = targetUrl
        val maxRedirects = 8

        try {
            for (hop in 0..maxRedirects) {
                if (!LinkCastHelper.isSafeHttpUrl(currentUrl)) {
                    return@withContext FrameCheckResult(
                        verdict = FramingVerdict.CHECK_FAILED,
                        finalUrl = currentUrl,
                        reason = "Redirect led to an unsupported link scheme.",
                    )
                }
                if (LinkCastHelper.isSelfServerUrl(currentUrl, localIp, serverPort)) {
                    return@withContext FrameCheckResult(
                        verdict = FramingVerdict.BLOCKED,
                        finalUrl = currentUrl,
                        reason = "This link redirects back to LanCast itself.",
                    )
                }

                // Prefer GET with small Range (since many sites reject HEAD with 403/405),
                // closing the response immediately after reading status + headers.
                val request = Request.Builder()
                    .url(currentUrl)
                    .get()
                    .header("User-Agent", PREFLIGHT_UA)
                    .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                    .header("Range", "bytes=0-1023")
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    val code = resp.code
                    if (code in 300..399) {
                        val location = resp.header("Location")?.trim()
                        if (location.isNullOrBlank()) {
                            return@withContext evaluateFramingHeaders(
                                finalUrl = currentUrl,
                                headers = resp.headers,
                                receiverOrigin = receiverOrigin,
                            )
                        }
                        val nextUrl = runCatching { URI(currentUrl).resolve(location).toString() }.getOrNull()
                            ?: return@withContext FrameCheckResult(
                                verdict = FramingVerdict.CHECK_FAILED,
                                finalUrl = currentUrl,
                                reason = "Could not follow redirect from site.",
                            )
                        currentUrl = nextUrl
                        return@use // continue loop
                    }

                    return@withContext evaluateFramingHeaders(
                        finalUrl = resp.request.url.toString(),
                        headers = resp.headers,
                        receiverOrigin = receiverOrigin,
                    )
                }
            }
            FrameCheckResult(
                verdict = FramingVerdict.CHECK_FAILED,
                finalUrl = currentUrl,
                reason = "Too many redirects while checking this page.",
            )
        } catch (e: Exception) {
            FrameCheckResult(
                verdict = FramingVerdict.CHECK_FAILED,
                finalUrl = currentUrl,
                reason = "Could not check whether this page allows embedding (${e.message ?: "network timeout"}).",
                isHttpTarget = currentUrl.lowercase(Locale.US).startsWith("http://"),
            )
        }
    }

    /**
     * Pure header evaluator for iframe embedding rules:
     * - CSP `frame-ancestors` overrides `X-Frame-Options` when present.
     * - `X-Frame-Options`: `DENY` or `SAMEORIGIN` blocks cross-origin embedding.
     * - Mixed content: `http://` target on an `https://` receiver origin is blocked by browsers.
     */
    fun evaluateFramingHeaders(
        finalUrl: String,
        headers: Headers,
        receiverOrigin: String,
    ): FrameCheckResult {
        val targetUri = runCatching { URI(finalUrl) }.getOrNull()
        val rxUri = runCatching { URI(receiverOrigin) }.getOrNull()
        val targetScheme = targetUri?.scheme?.lowercase(Locale.US).orEmpty()
        val rxScheme = rxUri?.scheme?.lowercase(Locale.US).orEmpty()
        val isHttpTarget = targetScheme == "http"

        if (isHttpTarget && rxScheme == "https") {
            return FrameCheckResult(
                verdict = FramingVerdict.BLOCKED,
                finalUrl = finalUrl,
                reason = "This http:// page can't be embedded inside an HTTPS receiver.",
                isHttpTarget = true,
            )
        }

        val cspValues = headers.values("Content-Security-Policy")
        val frameAncestorSources = extractFrameAncestorsSources(cspValues)
        if (frameAncestorSources != null) {
            val allowed = frameAncestorsAllowsOrigin(
                sources = frameAncestorSources,
                targetUri = targetUri,
                receiverUri = rxUri,
            )
            return if (allowed) {
                FrameCheckResult(
                    verdict = FramingVerdict.ALLOWED,
                    finalUrl = finalUrl,
                    isHttpTarget = isHttpTarget,
                )
            } else {
                FrameCheckResult(
                    verdict = FramingVerdict.BLOCKED,
                    finalUrl = finalUrl,
                    reason = "Site sets Content-Security-Policy frame-ancestors restrictions.",
                    isHttpTarget = isHttpTarget,
                )
            }
        }

        val xfoValues = headers.values("X-Frame-Options")
        for (rawXfo in xfoValues) {
            val tokens = rawXfo.split(',').map { it.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() }
            for (token in tokens) {
                when {
                    token == "DENY" -> {
                        return FrameCheckResult(
                            verdict = FramingVerdict.BLOCKED,
                            finalUrl = finalUrl,
                            reason = "Site sends X-Frame-Options: DENY.",
                            isHttpTarget = isHttpTarget,
                        )
                    }
                    token == "SAMEORIGIN" -> {
                        if (!isSameOrigin(targetUri, rxUri)) {
                            return FrameCheckResult(
                                verdict = FramingVerdict.BLOCKED,
                                finalUrl = finalUrl,
                                reason = "Site sends X-Frame-Options: SAMEORIGIN.",
                                isHttpTarget = isHttpTarget,
                            )
                        }
                    }
                    token.startsWith("ALLOW-FROM ") -> {
                        val allowedOrigin = token.removePrefix("ALLOW-FROM ").trim()
                        val allowedUri = runCatching { URI(allowedOrigin) }.getOrNull()
                        if (!isSameOrigin(allowedUri, rxUri)) {
                            return FrameCheckResult(
                                verdict = FramingVerdict.BLOCKED,
                                finalUrl = finalUrl,
                                reason = "Site sends X-Frame-Options: ALLOW-FROM.",
                                isHttpTarget = isHttpTarget,
                            )
                        }
                    }
                }
            }
        }

        return FrameCheckResult(
            verdict = FramingVerdict.ALLOWED,
            finalUrl = finalUrl,
            isHttpTarget = isHttpTarget,
        )
    }

    /**
     * Parses all CSP headers; returns the restrictive source tokens if any `frame-ancestors` directive
     * is present, or `null` if no `frame-ancestors` directive exists.
     */
    internal fun extractFrameAncestorsSources(cspHeaders: List<String>): List<String>? {
        val collected = mutableListOf<List<String>>()
        for (header in cspHeaders) {
            val directives = header.split(';')
            for (directive in directives) {
                val tokens = directive.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (tokens.isNotEmpty() && tokens[0].equals("frame-ancestors", ignoreCase = true)) {
                    collected.add(tokens.drop(1))
                }
            }
        }
        if (collected.isEmpty()) return null
        // Multiple frame-ancestors headers intersect, return the tightest single list if multiple exist
        return if (collected.size == 1) collected[0] else collected.last()
    }

    private fun frameAncestorsAllowsOrigin(
        sources: List<String>,
        targetUri: URI?,
        receiverUri: URI?,
    ): Boolean {
        if (sources.isEmpty()) return false
        for (rawSrc in sources) {
            val src = rawSrc.trim().lowercase(Locale.US)
            when (src) {
                "'none'" -> return false
                "*" -> return true
                "'self'" -> if (isSameOrigin(targetUri, receiverUri)) return true
                "http:" -> if (receiverUri?.scheme.equals("http", ignoreCase = true)) return true
                "https:" -> if (receiverUri?.scheme.equals("https", ignoreCase = true)) return true
                else -> {
                    if (receiverUri != null && matchesCspHostSource(src, receiverUri)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun matchesCspHostSource(pattern: String, origin: URI): Boolean {
        val rxHost = origin.host?.lowercase(Locale.US) ?: return false
        val rxScheme = origin.scheme?.lowercase(Locale.US) ?: return false
        val rxPort = effectivePort(origin)

        val schemeSplit = pattern.indexOf("://")
        val patScheme = if (schemeSplit > 0) pattern.substring(0, schemeSplit) else null
        if (patScheme != null && patScheme != rxScheme) return false
        val rest = if (schemeSplit > 0) pattern.substring(schemeSplit + 3) else pattern
        val hostPort = rest.substringBefore('/')
        val colonIdx = hostPort.lastIndexOf(':')
        val patHost: String
        val patPort: String?
        if (colonIdx > 0 && !hostPort.endsWith(']')) {
            patHost = hostPort.substring(0, colonIdx)
            patPort = hostPort.substring(colonIdx + 1)
        } else {
            patHost = hostPort
            patPort = null
        }

        val hostMatches = when {
            patHost == "*" -> true
            patHost.startsWith("*.") -> {
                val suffix = patHost.removePrefix("*.")
                rxHost == suffix || rxHost.endsWith(".$suffix")
            }
            else -> rxHost == patHost
        }
        if (!hostMatches) return false
        if (patPort == null || patPort == "*") return true
        return patPort.toIntOrNull() == rxPort
    }

    private fun isSameOrigin(a: URI?, b: URI?): Boolean {
        if (a == null || b == null) return false
        val ah = a.host?.lowercase(Locale.US) ?: return false
        val bh = b.host?.lowercase(Locale.US) ?: return false
        val asch = a.scheme?.lowercase(Locale.US) ?: return false
        val bsch = b.scheme?.lowercase(Locale.US) ?: return false
        return ah == bh && asch == bsch && effectivePort(a) == effectivePort(b)
    }

    private fun effectivePort(uri: URI): Int =
        if (uri.port > 0) uri.port else when (uri.scheme?.lowercase(Locale.US)) {
            "http" -> 80
            "https" -> 443
            else -> -1
        }
}
