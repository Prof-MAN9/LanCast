package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.castor.YtDlpExtractor
import com.example.data.LanCastPreferences
import com.example.model.SecurityConfig
import com.example.server.LanStreamServer
import com.example.server.ProxyAuthAndUrlGuard
import com.example.server.ProxyRequestHandler
import com.example.server.ServerAuthManager
import com.example.server.UrlValidationResult
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class SecurityHardeningTest {

    private fun testGuard(resolver: (String) -> Array<InetAddress>): ProxyAuthAndUrlGuard =
        ProxyAuthAndUrlGuard(
            secretKeyBytes = ByteArray(32) { (it + 7).toByte() },
            hostResolver = resolver,
        )

    private fun makeNoRedirectClient(): OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private fun runLocalHttpServer(handler: (requestLine: String, out: OutputStream) -> Unit): Pair<Int, () -> Unit> {
        val ss = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val port = ss.localPort
        val t = thread(isDaemon = true) {
            while (!ss.isClosed) {
                val sock = try {
                    ss.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    sock.use {
                        val reader = BufferedReader(InputStreamReader(it.getInputStream(), StandardCharsets.US_ASCII))
                        val line = reader.readLine() ?: return@use
                        while (true) {
                            val h = reader.readLine() ?: break
                            if (h.isEmpty()) break
                        }
                        handler(line, it.getOutputStream())
                    }
                }
            }
        }
        return port to {
            runCatching { ss.close() }
            t.interrupt()
        }
    }

    @Test
    fun `unsigned and tampered proxy requests are rejected with 403`() {
        val guard = testGuard { arrayOf(InetAddress.getByAddress(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))) }
        val responses = mutableListOf<Int>()
        val handler = ProxyRequestHandler(
            guard = guard,
            client = makeNoRedirectClient(),
            isRunning = { true },
            writeResponse = { out, code, reason, ct, body, _ ->
                responses.add(code)
                out.write("HTTP/1.1 $code $reason\r\nContent-Type: $ct\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray())
                out.write(body)
            },
        )
        val out1 = ByteArrayOutputStream()
        handler.handle(
            targetUrl = "https://example.com/video.mp4",
            isHead = false,
            rangeHeader = null,
            refererHeader = null,
            userAgentParam = null,
            headerIdParam = null,
            sigParam = null,
            token = null,
            output = out1,
        )
        assertEquals(403, responses.last())

        val validSig = guard.signProxyTarget("https://example.com/video.mp4")
        val out2 = ByteArrayOutputStream()
        handler.handle(
            targetUrl = "https://example.com/other.mp4",
            isHead = false,
            rangeHeader = null,
            refererHeader = null,
            userAgentParam = null,
            headerIdParam = null,
            sigParam = validSig,
            token = null,
            output = out2,
        )
        assertEquals(403, responses.last())
    }

    @Test
    fun `signed proxy request to explicitly cast local server succeeds`() {
        val (upstreamPort, stop) = runLocalHttpServer { _, out ->
            val payload = "OK_STREAM_BYTES".toByteArray(StandardCharsets.UTF_8)
            out.write(
                (
                    "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: video/mp4\r\n" +
                        "Content-Length: ${payload.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(StandardCharsets.US_ASCII),
            )
            out.write(payload)
            out.flush()
        }
        try {
            val targetUrl = "http://127.0.0.1:$upstreamPort/movie.mp4"
            val guard = testGuard { arrayOf(InetAddress.getByName("127.0.0.1")) }

            // Without explicit allowlist, loopback is refused even with a valid signature.
            val sig = guard.signProxyTarget(targetUrl)
            val blockedCodes = mutableListOf<Int>()
            val handler = ProxyRequestHandler(
                guard = guard,
                client = makeNoRedirectClient(),
                isRunning = { true },
                writeResponse = { _, code, _, _, _, _ -> blockedCodes.add(code) },
            )
            handler.handle(targetUrl, false, null, null, null, null, sig, null, ByteArrayOutputStream())
            assertEquals(listOf(403), blockedCodes)

            // With explicit cast allowlist for that exact URL, it succeeds.
            guard.allowExplicitCastUrl(targetUrl)
            val out = ByteArrayOutputStream()
            handler.handle(targetUrl, false, null, null, null, null, sig, null, out)
            val raw = out.toString("UTF-8")
            assertTrue("Expected 200 OK response, got: ${raw.take(200)}", raw.startsWith("HTTP/1.1 200 OK"))
            assertTrue(raw.endsWith("OK_STREAM_BYTES"))
        } finally {
            stop()
        }
    }

    @Test
    fun `redirect to loopback or private address is refused with 403`() {
        val (redirectPort, stop) = runLocalHttpServer { _, out ->
            out.write(
                (
                    "HTTP/1.1 302 Found\r\n" +
                        "Location: http://169.254.169.254/latest/meta-data/\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(StandardCharsets.US_ASCII),
            )
            out.flush()
        }
        try {
            val targetUrl = "http://127.0.0.1:$redirectPort/start.mp4"
            val guard = testGuard { host ->
                when (host) {
                    "127.0.0.1" -> arrayOf(InetAddress.getByName("127.0.0.1"))
                    "169.254.169.254" -> arrayOf(InetAddress.getByAddress(byteArrayOf(169.toByte(), 254.toByte(), 169.toByte(), 254.toByte())))
                    else -> arrayOf(InetAddress.getByAddress(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34)))
                }
            }
            guard.allowExplicitCastUrl(targetUrl)
            val sig = guard.signProxyTarget(targetUrl)
            val codes = mutableListOf<Int>()
            val handler = ProxyRequestHandler(
                guard = guard,
                client = makeNoRedirectClient(),
                isRunning = { true },
                writeResponse = { out, code, reason, _, body, _ ->
                    codes.add(code)
                    out.write("HTTP/1.1 $code $reason\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray())
                    out.write(body)
                },
            )
            handler.handle(targetUrl, false, null, null, null, null, sig, null, ByteArrayOutputStream())
            assertEquals(listOf(403), codes)
        } finally {
            stop()
        }
    }

    @Test
    fun `isBlockedAddress rejects loopback private link-local unspecified and ipv6 ula`() {
        val blocked = listOf(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.5.10",
            "192.168.1.42",
            "169.254.169.254",
            "0.0.0.0",
            "::1",
            "fe80::1",
            "fd12:3456:789a::1",
            "::ffff:127.0.0.1",
        )
        blocked.forEach { ip ->
            assertTrue("Expected $ip to be blocked", ProxyAuthAndUrlGuard.isBlockedAddress(InetAddress.getByName(ip)))
        }
        assertFalse(ProxyAuthAndUrlGuard.isBlockedAddress(InetAddress.getByName("93.184.216.34")))
        val guard = testGuard { arrayOf(InetAddress.getByName("192.168.1.10")) }
        assertTrue(guard.validateProxyTarget("http://internal.local/secret") is UrlValidationResult.Blocked)
    }

    @Test
    fun `rewritten HLS and DASH URLs carry valid HMAC signatures`() {
        val guard = testGuard { arrayOf(InetAddress.getByName("93.184.216.34")) }
        val hls = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="key.bin"
            seg0.ts
        """.trimIndent()
        val rewrittenHls = guard.rewriteHlsPlaylist(
            playlist = hls,
            baseUrl = "https://cdn.example.com/live/master.m3u8",
            referer = "https://site.example.com/",
            userAgent = "TestUA/1",
            headerId = null,
            token = "tok123",
        )
        val lines = rewrittenHls.lines()
        val keyUri = Regex("""URI="([^"]+)"""").find(lines[1])?.groupValues?.get(1)
        assertNotNull(keyUri)
        val segUri = lines[2]
        listOf(keyUri!!, segUri).forEach { wrapped ->
            assertTrue(wrapped.startsWith("/api/proxy?"))
            assertTrue(wrapped.contains("&sig="))
            val urlParam = Regex("""[?&]url=([^&]+)""").find(wrapped)!!.groupValues[1]
            val sigParam = Regex("""[?&]sig=([^&]+)""").find(wrapped)!!.groupValues[1]
            val refParam = Regex("""[?&]ref=([^&]+)""").find(wrapped)?.groupValues?.get(1)
            val uaParam = Regex("""[?&]ua=([^&]+)""").find(wrapped)?.groupValues?.get(1)
            assertTrue(
                guard.verifyProxySignature(
                    targetUrl = URLDecoder.decode(urlParam, "UTF-8"),
                    referer = refParam?.let { URLDecoder.decode(it, "UTF-8") },
                    userAgent = uaParam?.let { URLDecoder.decode(it, "UTF-8") },
                    headerId = null,
                    submittedSig = sigParam,
                ),
            )
        }

        val mpd = """
            <MPD>
              <BaseURL>video.mp4</BaseURL>
              <SegmentTemplate media="seg_${'$'}Number${'$'}.m4s" initialization="init.mp4"/>
            </MPD>
        """.trimIndent()
        val rewrittenMpd = guard.rewriteDashManifest(
            manifest = mpd,
            baseUrl = "https://cdn.example.com/dash/manifest.mpd",
            referer = null,
            userAgent = null,
            headerId = null,
            token = null,
        )
        assertTrue(rewrittenMpd.contains("/api/proxy?url="))
        assertTrue(rewrittenMpd.contains("&amp;sig="))
        assertTrue(rewrittenMpd.contains("""media="seg_${'$'}Number${'$'}.m4s""""))
    }

    @Test
    fun `unauthenticated streams and APIs are rejected when PIN is enabled and DLNA sig is scoped`() {
        val guard = testGuard { arrayOf(InetAddress.getByName("93.184.216.34")) }
        val auth = ServerAuthManager(guard)
        auth.updateConfig(SecurityConfig(pinEnabled = true, accessPin = "482910"))

        val freePort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val server = LanStreamServer(
            appContext = ApplicationProvider.getApplicationContext(),
            defaultPort = freePort,
            proxyGuard = guard,
        )
        server.updateSecurityConfig(SecurityConfig(pinEnabled = true, accessPin = "482910"))
        val port = server.start("127.0.0.1").getOrThrow()
        assertTrue(port > 0)
        try {
            fun rawGet(pathAndQuery: String): String {
                Socket("127.0.0.1", port).use { sock ->
                    sock.soTimeout = 3000
                    sock.getOutputStream().write(
                        "GET $pathAndQuery HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nConnection: close\r\n\r\n"
                            .toByteArray(StandardCharsets.US_ASCII),
                    )
                    sock.getOutputStream().flush()
                    return sock.getInputStream().readBytes().toString(StandardCharsets.UTF_8)
                }
            }

            listOf("/stream.mjpg", "/audio.pcm", "/api/frame.jpg", "/api/metrics", "/api/local/abc", "/api/slides/d/1.png").forEach { path ->
                val resp = rawGet(path)
                assertTrue("Expected 401 for $path, got: ${resp.take(120)}", resp.startsWith("HTTP/1.1 401"))
                assertFalse("Unexpected wildcard CORS on $path", resp.contains("Access-Control-Allow-Origin: *", ignoreCase = true))
            }

            // A DLNA-signed media URL is authorized for that exact media item (returns 404 because mediaId doesn't exist, NOT 401),
            // and is rejected on non-media endpoints like /api/metrics.
            val signedLocal = guard.signDlnaMediaUrl("/api/local/abc")
            val dlnaLocalResp = rawGet(signedLocal)
            assertTrue("Expected DLNA-signed /api/local/abc to pass auth (404 missing), got: ${dlnaLocalResp.take(120)}", dlnaLocalResp.startsWith("HTTP/1.1 404"))

            val dlnaSig = Regex("""dlna_sig=([a-f0-9]+)""").find(signedLocal)!!.groupValues[1]
            val metricsWithDlnaSig = rawGet("/api/metrics?dlna_sig=$dlnaSig")
            assertTrue("Expected /api/metrics to reject DLNA sig with 401, got: ${metricsWithDlnaSig.take(120)}", metricsWithDlnaSig.startsWith("HTTP/1.1 401"))

            // Tampered /api/proxy without sig returns 403 even with valid session token.
            val tok = server.getOrCreateInternalToken()
            val unsignedProxy = rawGet("/api/proxy?url=https%3A%2F%2Fexample.com%2Fv.mp4&token=$tok")
            assertTrue("Expected unsigned /api/proxy to return 403, got: ${unsignedProxy.take(120)}", unsignedProxy.startsWith("HTTP/1.1 403"))
        } finally {
            server.stop(keepState = false)
        }
    }

    @Test
    fun `first run enables random 6 digit PIN and respects explicit opt out`() = runTest {
        val prefs = LanCastPreferences(ApplicationProvider.getApplicationContext())
        val firstRun = prefs.ensureDefaultPinIfUnset()
        assertTrue(firstRun.pinEnabled)
        assertTrue(firstRun.isPinValid)
        assertEquals(6, firstRun.accessPin.length)
        assertTrue(firstRun.accessPin.all { it.isDigit() })

        // User explicitly turns PIN off — subsequent call must respect that choice.
        prefs.saveSecurityConfig(SecurityConfig(pinEnabled = false, accessPin = firstRun.accessPin))
        val afterDisable = prefs.ensureDefaultPinIfUnset()
        assertFalse(afterDisable.pinEnabled)
        assertFalse(afterDisable.isLockActive)
    }

    @Test
    fun `yt-dlp request keeps TLS certificate verification enabled`() {
        val req = YtDlpExtractor.buildYtDlpRequest(
            sourceUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            extractorArgs = null,
            browserContext = null,
            verbose = false,
            includeCookies = false,
        )
        assertFalse(req.buildCommand().contains("--no-check-certificates"))
    }
}
