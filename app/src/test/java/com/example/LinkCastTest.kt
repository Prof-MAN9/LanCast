package com.example

import com.example.model.BoardEmbedHelper
import com.example.server.WatchWebAssets
import com.example.util.FrameCheckHelper
import com.example.util.FramingVerdict
import com.example.util.LinkCastHelper
import com.example.util.LinkRouteKind
import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkCastTest {

    // --- URL normalization & validation ---

    @Test
    fun normalizeHttpUrl_prependsHttpsForBareHostAndRejectsUnsafeSchemes() {
        assertEquals(
            "https://example.com/article",
            LinkCastHelper.normalizeHttpUrl("example.com/article").getOrNull(),
        )
        assertEquals(
            "http://example.com/page",
            LinkCastHelper.normalizeHttpUrl("  http://example.com/page  ").getOrNull(),
        )
        assertTrue(LinkCastHelper.normalizeHttpUrl("javascript:alert(1)").isFailure)
        assertTrue(LinkCastHelper.normalizeHttpUrl("data:text/html,<h1>hi</h1>").isFailure)
        assertTrue(LinkCastHelper.normalizeHttpUrl("file:///etc/passwd").isFailure)
        assertTrue(LinkCastHelper.normalizeHttpUrl("ftp://example.com/file.mp4").isFailure)
        assertTrue(LinkCastHelper.normalizeHttpUrl("https://example.com/with space").isFailure)
        assertTrue(LinkCastHelper.normalizeHttpUrl("   ").isFailure)
    }

    @Test
    fun classifyLink_rejectsSelfServerUrls() {
        val localIp = "192.168.1.50"
        val port = 8080

        assertEquals(
            LinkRouteKind.INVALID,
            LinkCastHelper.classifyLink("http://127.0.0.1:$port/watch", localIp, port).kind,
        )
        assertEquals(
            LinkRouteKind.INVALID,
            LinkCastHelper.classifyLink("http://localhost:$port/", localIp, port).kind,
        )
        assertEquals(
            LinkRouteKind.INVALID,
            LinkCastHelper.classifyLink("http://$localIp:$port/watch", localIp, port).kind,
        )
        assertEquals(
            LinkRouteKind.INVALID,
            LinkCastHelper.classifyLink("http://$localIp:9090/api/status", localIp, port).kind,
        )
        // Unrelated LAN host/port is still allowed as a normal webpage
        assertEquals(
            LinkRouteKind.WEB_PAGE,
            LinkCastHelper.classifyLink("http://192.168.1.77:3000/dashboard", localIp, port).kind,
        )
    }

    // --- YouTube link parsing ---

    @Test
    fun parseYouTubeLink_handlesAllSupportedFormatsAndStartTimes() {
        val watch = LinkCastHelper.parseYouTubeLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s")
        assertNotNull(watch)
        assertEquals("dQw4w9WgXcQ", watch!!.videoId)
        assertNull(watch.playlistId)
        assertEquals(90L, watch.startSeconds)
        assertTrue(watch.embedUrl.contains("start=90"))

        val shortUrl = LinkCastHelper.parseYouTubeLink("https://youtu.be/dQw4w9WgXcQ")
        assertNotNull(shortUrl)
        assertEquals("dQw4w9WgXcQ", shortUrl!!.videoId)
        assertEquals("https://www.youtube.com/embed/dQw4w9WgXcQ?rel=0&modestbranding=1", shortUrl.embedUrl)
        assertEquals(shortUrl.embedUrl, BoardEmbedHelper.toEmbedUrl("https://youtu.be/dQw4w9WgXcQ"))

        val shorts = LinkCastHelper.parseYouTubeLink("https://youtube.com/shorts/abc123XYZ00?start=12")
        assertNotNull(shorts)
        assertEquals("abc123XYZ00", shorts!!.videoId)
        assertEquals(12L, shorts.startSeconds)

        val live = LinkCastHelper.parseYouTubeLink("https://m.youtube.com/live/liveId_98765")
        assertNotNull(live)
        assertEquals("liveId_98765", live!!.videoId)

        val embed = LinkCastHelper.parseYouTubeLink("https://www.youtube.com/embed/dQw4w9WgXcQ?t=1h2m3s")
        assertNotNull(embed)
        assertEquals("dQw4w9WgXcQ", embed!!.videoId)
        assertEquals(3723L, embed.startSeconds)

        val videoPlusPlaylist = LinkCastHelper.parseYouTubeLink(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcdef&t=45",
        )
        assertNotNull(videoPlusPlaylist)
        assertEquals("dQw4w9WgXcQ", videoPlusPlaylist!!.videoId)
        assertEquals("PL1234567890abcdef", videoPlusPlaylist.playlistId)
        assertEquals(45L, videoPlusPlaylist.startSeconds)

        val playlistOnly = LinkCastHelper.parseYouTubeLink(
            "https://www.youtube.com/playlist?list=PL1234567890abcdef",
        )
        assertNotNull(playlistOnly)
        assertNull(playlistOnly!!.videoId)
        assertEquals("PL1234567890abcdef", playlistOnly.playlistId)
        assertTrue(playlistOnly.embedUrl.startsWith("https://www.youtube.com/embed/videoseries?"))
        assertTrue(playlistOnly.embedUrl.contains("list=PL1234567890abcdef"))
    }

    // --- Direct media classification ---

    @Test
    fun classifyLink_routesDirectMediaAndWebPages() {
        assertEquals(
            LinkRouteKind.YOUTUBE,
            LinkCastHelper.classifyLink("https://youtu.be/dQw4w9WgXcQ").kind,
        )
        assertEquals(
            LinkRouteKind.DIRECT_VIDEO,
            LinkCastHelper.classifyLink("https://cdn.example.com/movie.mp4?token=abc").kind,
        )
        assertEquals(
            LinkRouteKind.DIRECT_VIDEO,
            LinkCastHelper.classifyLink("https://stream.example.com/live/master.m3u8").kind,
        )
        assertEquals(
            LinkRouteKind.DIRECT_AUDIO,
            LinkCastHelper.classifyLink("https://cdn.example.com/track.mp3").kind,
        )
        assertEquals(
            LinkRouteKind.DIRECT_IMAGE,
            LinkCastHelper.classifyLink("https://cdn.example.com/photo.jpg?w=1200").kind,
        )
        assertEquals(
            LinkRouteKind.DIRECT_VIDEO,
            LinkCastHelper.classifyLink("https://rr1.googlevideo.com/videoplayback?mime=video/mp4").kind,
        )
        assertEquals(
            LinkRouteKind.WEB_PAGE,
            LinkCastHelper.classifyLink("https://en.wikipedia.org/wiki/Cast").kind,
        )
    }

    // --- Framing header evaluation ---

    @Test
    fun evaluateFramingHeaders_respectsXfoCspPrecedenceAndMixedContent() {
        val rxHttp = "http://192.168.1.50:8080"
        val rxHttps = "https://lancast.netlify.app"

        // No headers -> allowed
        assertEquals(
            FramingVerdict.ALLOWED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf(),
                rxHttp,
            ).verdict,
        )

        // X-Frame-Options: DENY / SAMEORIGIN -> blocked
        assertEquals(
            FramingVerdict.BLOCKED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf("X-Frame-Options", "DENY"),
                rxHttp,
            ).verdict,
        )
        assertEquals(
            FramingVerdict.BLOCKED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf("X-Frame-Options", "SAMEORIGIN"),
                rxHttp,
            ).verdict,
        )

        // CSP frame-ancestors overrides X-Frame-Options (permissive * overrides DENY)
        assertEquals(
            FramingVerdict.ALLOWED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf(
                    "X-Frame-Options", "DENY",
                    "Content-Security-Policy", "default-src 'self'; frame-ancestors *",
                ),
                rxHttp,
            ).verdict,
        )

        // CSP frame-ancestors 'none' or mismatched origin blocks even when XFO is missing
        assertEquals(
            FramingVerdict.BLOCKED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf("Content-Security-Policy", "frame-ancestors 'none'"),
                rxHttp,
            ).verdict,
        )
        assertEquals(
            FramingVerdict.BLOCKED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf("Content-Security-Policy", "frame-ancestors 'self' https://trusted.example"),
                rxHttps,
            ).verdict,
        )
        assertEquals(
            FramingVerdict.ALLOWED,
            FrameCheckHelper.evaluateFramingHeaders(
                "https://docs.example.com/page",
                Headers.headersOf("Content-Security-Policy", "frame-ancestors https://*.netlify.app"),
                rxHttps,
            ).verdict,
        )

        // Mixed content: http:// page inside https:// receiver -> blocked
        assertEquals(
            FramingVerdict.BLOCKED,
            FrameCheckHelper.evaluateFramingHeaders(
                "http://legacy.example.com/info",
                Headers.headersOf(),
                rxHttps,
            ).verdict,
        )
    }

    @Test
    fun checkPageFraming_followsRedirectsAndBlocksSelfServerRedirect() = runBlocking {
        val redirectClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    url == "https://short.example/blocked" -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(302)
                        .message("Found")
                        .header("Location", "https://final.example/restricted")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                    url == "https://final.example/restricted" -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("X-Frame-Options", "DENY")
                        .body("<html></html>".toResponseBody("text/html".toMediaType()))
                        .build()
                    url == "https://short.example/loop" -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(302)
                        .message("Found")
                        .header("Location", "http://127.0.0.1:8080/watch")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                    else -> Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("<html></html>".toResponseBody("text/html".toMediaType()))
                        .build()
                }
            }
            .build()

        val blockedRes = FrameCheckHelper.checkPageFraming(
            targetUrl = "https://short.example/blocked",
            receiverOrigin = "http://192.168.1.50:8080",
            localIp = "192.168.1.50",
            serverPort = 8080,
            httpClient = redirectClient,
        )
        assertEquals(FramingVerdict.BLOCKED, blockedRes.verdict)
        assertEquals("https://final.example/restricted", blockedRes.finalUrl)

        val selfRes = FrameCheckHelper.checkPageFraming(
            targetUrl = "https://short.example/loop",
            receiverOrigin = "http://192.168.1.50:8080",
            localIp = "192.168.1.50",
            serverPort = 8080,
            httpClient = redirectClient,
        )
        assertEquals(FramingVerdict.BLOCKED, selfRes.verdict)
    }

    // --- Receiver HTML contract assertions ---

    @Test
    fun receiverHtml_localAndNetlifyContainYouTubeAndSandboxedWebPageSupport() {
        val localHtml = WatchWebAssets.buildWatchReceiverHtml(pinRequired = false)
        val netlifyFile = listOf(
            File("../netlify-receiver/index.html"),
            File("netlify-receiver/index.html"),
            File("src/main/assets/netlify_receiver.html"),
            File("app/src/main/assets/netlify_receiver.html"),
        ).firstOrNull { it.exists() }
        assertNotNull("Expected netlify-receiver/index.html source to exist", netlifyFile)
        val netlifyHtml = netlifyFile!!.readText()

        listOf("local /watch" to localHtml, "netlify receiver" to netlifyHtml).forEach { (label, html) ->
            assertTrue("$label should load YouTube IFrame API", html.contains("https://www.youtube.com/iframe_api"))
            assertTrue(
                "$label should set strict-origin-when-cross-origin",
                html.contains("referrerpolicy=\"strict-origin-when-cross-origin\""),
            )
            assertTrue(
                "$label should sandbox castWebFrame safely",
                html.contains("sandbox=\"allow-scripts allow-same-origin allow-forms allow-popups\""),
            )
            assertFalse(
                "$label must NOT grant allow-top-navigation",
                html.contains("allow-top-navigation"),
            )
            assertTrue(
                "$label should include muted autoplay prompt",
                html.contains("Click to enable sound"),
            )
            assertTrue("$label should forward yt_error", html.contains("yt_error"))
            assertTrue("$label should handle webpage reload", html.contains("msg.action === 'reload'"))
        }
    }
}
