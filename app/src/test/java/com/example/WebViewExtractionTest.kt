package com.example

import com.example.castor.BrowserExtractionContext
import com.example.castor.ProxyHeaderStore
import com.example.castor.VideoExtractor
import com.example.castor.WebViewCookieHarvester
import com.example.castor.YtDlpExtractor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebViewExtractionTest {

    @Test
    fun `buildNetscapeCookieFileContent generates valid 7-column entries and mergeCookieHeaderString deduplicates`() {
        val cookiesByUrl = linkedMapOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ" to "PREF=tz=UTC; VISITOR_INFO1_LIVE=abc123; SID=xyz\n",
            "https://m.youtube.com/" to "SID=xyz_updated; HSID=h999",
        )
        val content = WebViewCookieHarvester.buildNetscapeCookieFileContent(
            cookiesByUrl = cookiesByUrl,
            expiryEpochSec = 1999999999L,
        )
        assertTrue(content.startsWith("# Netscape HTTP Cookie File"))
        val dataLines = content.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .toList()
        assertTrue(dataLines.isNotEmpty())
        dataLines.forEach { line ->
            val cols = line.split('\t')
            assertEquals("Expected 7 Netscape columns per cookie line: $line", 7, cols.size)
            assertEquals("/", cols[2])
            assertEquals("TRUE", cols[3])
            assertEquals("1999999999", cols[4])
        }
        assertTrue(dataLines.any { it.startsWith(".youtube.com\tTRUE\t/\tTRUE\t") && it.endsWith("\tVISITOR_INFO1_LIVE\tabc123") })
        assertTrue(dataLines.any { it.startsWith("www.youtube.com\tFALSE\t/\tTRUE\t") && it.endsWith("\tPREF\ttz=UTC") })

        val merged = WebViewCookieHarvester.mergeCookieHeaderString(cookiesByUrl)!!
        assertTrue(merged.contains("VISITOR_INFO1_LIVE=abc123"))
        assertTrue(merged.contains("SID=xyz_updated"))
        assertTrue(merged.contains("HSID=h999"))
        assertFalse(merged.contains("SID=xyz;"))
    }

    @Test
    fun `parseScriptPayload decodes WebView evaluateJavascript output and pairs adaptive DASH formats`() {
        val innerJson = """
            {
              "pageUrl": "https://www.youtube.com/watch?v=test123",
              "title": "Sample 1080p Clip",
              "thumbnail": "https://i.ytimg.com/vi/test123/maxresdefault.jpg",
              "hlsUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8",
              "streams": [
                {
                  "url": "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8",
                  "mimeType": "application/vnd.apple.mpegurl",
                  "height": 1080,
                  "isHls": true,
                  "hasVideo": true,
                  "hasAudio": true
                },
                {
                  "url": "https://rr3---sn-test.googlevideo.com/videoplayback?itag=137&c=WEB",
                  "mimeType": "video/mp4",
                  "height": 1080,
                  "bitrate": 2400000,
                  "isHls": false,
                  "hasVideo": true,
                  "hasAudio": false,
                  "qualityLabel": "1080p"
                },
                {
                  "url": "https://rr3---sn-test.googlevideo.com/videoplayback?itag=140&c=WEB",
                  "mimeType": "audio/mp4",
                  "height": 0,
                  "bitrate": 128000,
                  "isHls": false,
                  "hasVideo": false,
                  "hasAudio": true
                },
                {
                  "url": "https://rr3---sn-test.googlevideo.com/videoplayback?itag=18&c=WEB",
                  "mimeType": "video/mp4",
                  "height": 360,
                  "bitrate": 500000,
                  "isHls": false,
                  "hasVideo": true,
                  "hasAudio": true,
                  "qualityLabel": "360p"
                }
              ]
            }
        """.trimIndent()
        // WebView evaluateJavascript wraps returned JS strings in an outer JSON string literal
        val evaluateJavascriptEncoded = org.json.JSONObject.quote(innerJson)

        val result = WebViewCookieHarvester.parseScriptPayload(
            rawEvaluateResult = evaluateJavascriptEncoded,
            fallbackPageUrl = "https://www.youtube.com/watch?v=test123",
            userAgent = "WebViewUA/1.0",
            cookieHeader = "SID=abc",
        )

        assertEquals("Sample 1080p Clip", result.title)
        assertEquals("https://i.ytimg.com/vi/test123/maxresdefault.jpg", result.thumbnailUrl)
        assertEquals(3, result.candidates.size)

        val top = result.candidates.first()
        assertTrue(top.isHls)
        assertTrue(top.height >= 720)

        val paired1080 = result.candidates.firstOrNull { it.height == 1080 && !it.isHls }
        assertNotNull(paired1080)
        assertEquals("1080p · MP4+AAC", paired1080!!.label)
        assertEquals(
            "https://rr3---sn-test.googlevideo.com/videoplayback?itag=140&c=WEB",
            paired1080.audioUrl,
        )
        // googlevideo URLs must NOT leak youtube.com Cookie/Referer headers
        assertFalse(paired1080.httpHeaders.containsKey("Cookie"))
        assertFalse(paired1080.httpHeaders.containsKey("Referer"))
    }

    @Test
    fun `classifyInterceptedMediaUrl detects clean stream URLs and ignores tracking pixels`() {
        assertTrue(WebViewCookieHarvester.classifyInterceptedMediaUrl("https://cdn.example.com/live/playlist.m3u8?token=abc"))
        assertTrue(WebViewCookieHarvester.classifyInterceptedMediaUrl("https://cdn.example.com/video/1080p.mp4"))
        assertTrue(
            WebViewCookieHarvester.classifyInterceptedMediaUrl(
                "https://rr1---sn.googlevideo.com/videoplayback?itag=137&mime=video%2Fmp4",
            ),
        )
        assertFalse(WebViewCookieHarvester.classifyInterceptedMediaUrl("https://ads.example.com/pixel.gif?v=1"))
        assertFalse(WebViewCookieHarvester.classifyInterceptedMediaUrl("https://example.com/blank.mp4"))
        assertFalse(WebViewCookieHarvester.classifyInterceptedMediaUrl("blob:https://www.youtube.com/1234-5678"))
    }

    @Test
    fun `buildYtDlpRequest passes --cookies, --user-agent, and --dump-single-json without split -g`() {
        val tempCookieFile = File.createTempFile("lancast_test_cookies", ".txt")
        try {
            tempCookieFile.writeText("# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t1999999999\tSID\tabc\n")
            val req = YtDlpExtractor.buildYtDlpRequest(
                sourceUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                extractorArgs = "youtube:player_client=web_safari,mweb,android_vr",
                browserContext = BrowserExtractionContext(
                    cookiesFilePath = tempCookieFile.absolutePath,
                    cookieHeader = "SID=abc",
                    userAgent = "Mozilla/5.0 WebViewTest",
                    refererUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                ),
                verbose = true,
            )
            val cmdArgs = req.buildCommand()
            assertTrue(cmdArgs.contains("--dump-single-json"))
            assertFalse("Split -g extraction must never be used", cmdArgs.contains("-g"))
            assertFalse("Split --get-url must never be used", cmdArgs.contains("--get-url"))
            val cookieFlagIdx = cmdArgs.indexOf("--cookies")
            assertTrue(cookieFlagIdx >= 0)
            assertEquals(tempCookieFile.absolutePath, cmdArgs[cookieFlagIdx + 1])
            val uaFlagIdx = cmdArgs.indexOf("--user-agent")
            assertTrue(uaFlagIdx >= 0)
            assertEquals("Mozilla/5.0 WebViewTest", cmdArgs[uaFlagIdx + 1])
            assertFalse("YouTube page must not force custom --referer", cmdArgs.contains("--referer"))
        } finally {
            tempCookieFile.delete()
        }
    }

    @Test
    fun `VideoExtractor forwards harvested Cookie and User-Agent into HTML fallback and ProxyHeaderStore`() = runTest {
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            while (!server.isClosed) {
                try {
                    val sock = server.accept()
                    sock.use { s ->
                        val reader = s.getInputStream().bufferedReader()
                        var seenCookie = ""
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Cookie:", ignoreCase = true)) {
                                seenCookie = line.substringAfter(':').trim()
                            }
                        }
                        val body = if (seenCookie.contains("auth_sess=ok42")) {
                            """<html><title>Auth Clip</title><video src="/streams/hd_1080.mp4"></video></html>"""
                        } else {
                            """<html><title>Login Required</title></html>"""
                        }
                        val resp = (
                            "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${body.toByteArray().size}\r\n" +
                                "Connection: close\r\n\r\n" +
                                body
                            ).toByteArray()
                        s.getOutputStream().write(resp)
                        s.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }.apply { isDaemon = true; start() }

        try {
            val port = server.localPort
            val pageUrl = "http://127.0.0.1:$port/watch/video"
            val extractor = VideoExtractor(appContext = null)

            // Without harvested cookie -> fails cleanly
            val withoutCookie = extractor.extract(pageUrl, "http://192.168.1.2:8080")
            assertTrue(withoutCookie.isFailure)

            // With harvested WebView cookie -> succeeds and stores Cookie header in ProxyHeaderStore
            val withCookie = extractor.extract(
                rawInput = pageUrl,
                localBaseUrl = "http://192.168.1.2:8080",
                forceRefresh = true,
                browserContext = BrowserExtractionContext(
                    cookieHeader = "auth_sess=ok42",
                    userAgent = "WebViewHarvest/1.0",
                    refererUrl = pageUrl,
                ),
            )
            assertTrue(withCookie.isSuccess)
            val media = withCookie.getOrThrow()
            assertEquals("Auth Clip", media.title)
            assertEquals("http://127.0.0.1:$port/streams/hd_1080.mp4", media.streamUrl)
            assertEquals("auth_sess=ok42", media.httpHeaders["Cookie"])
            val hid = Regex("[?&]hid=([^&]+)").find(media.proxyUrl)?.groupValues?.get(1)
            assertNotNull(hid)
            assertEquals("auth_sess=ok42", ProxyHeaderStore.get(hid)["Cookie"])
        } finally {
            server.close()
            t.interrupt()
        }
    }

    @Test
    fun `stripByteRangeParams removes transient range params only on googlevideo URLs`() {
        val gvUrl = "https://rr2---sn-abc.googlevideo.com/videoplayback?expire=1999&itag=137&range=0-65535&rn=4&rbuf=0&sig=xyz%3D"
        val cleaned = WebViewCookieHarvester.stripByteRangeParams(gvUrl)
        assertEquals("https://rr2---sn-abc.googlevideo.com/videoplayback?expire=1999&itag=137&sig=xyz%3D", cleaned)

        val otherUrl = "https://cdn.example.com/clip.mp4?range=0-100&rn=2&token=abc"
        assertEquals(otherUrl, WebViewCookieHarvester.stripByteRangeParams(otherUrl))
    }

    @Test
    fun `resolveApexDomain respects multi-part public suffixes`() {
        assertEquals("bbc.co.uk", WebViewCookieHarvester.resolveApexDomain("video.bbc.co.uk"))
        assertEquals("site.com.au", WebViewCookieHarvester.resolveApexDomain("cdn.media.site.com.au"))
        assertEquals("youtube.com", WebViewCookieHarvester.resolveApexDomain("www.youtube.com"))
        assertEquals("example.org", WebViewCookieHarvester.resolveApexDomain("example.org"))
    }

    @Test
    fun `cookie helpers filter invalid attribute names and count accurately`() {
        val cookiesByUrl = linkedMapOf(
            "https://www.example.com/" to "session=abc; Path=/; HttpOnly=true; SameSite=Lax; Secure=1; pref=hd",
        )
        val merged = WebViewCookieHarvester.mergeCookieHeaderString(cookiesByUrl)!!
        assertEquals("session=abc; pref=hd", merged)
        assertEquals(2, WebViewCookieHarvester.countCookies(merged))
        assertEquals(0, WebViewCookieHarvester.countCookies(null))

        val netscape = WebViewCookieHarvester.buildNetscapeCookieFileContent(cookiesByUrl, expiryEpochSec = 1999999999L)
        assertTrue(netscape.contains("\tsession\tabc"))
        assertTrue(netscape.contains("\tpref\thd"))
        assertFalse(netscape.contains("\tHttpOnly\t"))
        assertFalse(netscape.contains("\tSameSite\t"))
        assertFalse(netscape.contains("\tPath\t"))
    }

    @Test
    fun `buildYtDlpRequest omits cookies in cookieless fallback while preserving extractor retries`() {
        val tempCookieFile = File.createTempFile("lancast_test_cookieless", ".txt")
        try {
            tempCookieFile.writeText("# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t1999999999\tSID\tabc\n")
            val req = YtDlpExtractor.buildYtDlpRequest(
                sourceUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                extractorArgs = "youtube:player_client=ios,android_vr",
                browserContext = BrowserExtractionContext(
                    cookiesFilePath = tempCookieFile.absolutePath,
                    cookieHeader = "SID=abc",
                    userAgent = "Mozilla/5.0 WebViewTest",
                ),
                verbose = false,
                includeCookies = false,
            )
            val cmdArgs = req.buildCommand()
            assertTrue(cmdArgs.contains("--dump-single-json"))
            assertTrue(cmdArgs.contains("--extractor-retries"))
            assertFalse("Cookieless fallback must omit --cookies", cmdArgs.contains("--cookies"))
        } finally {
            tempCookieFile.delete()
        }
    }

    @Test
    fun `parseScriptPayload reads qualityLabel height, durationSeconds, and strips byte ranges`() {
        val innerJson = """
            {
              "pageUrl": "https://www.youtube.com/watch?v=labeltest",
              "title": "60fps Test",
              "durationSeconds": 245,
              "streams": [
                {
                  "url": "https://rr5---sn.googlevideo.com/videoplayback?itag=299&range=0-1000&rn=1&rbuf=0&sig=ok",
                  "mimeType": "video/mp4",
                  "height": 0,
                  "qualityLabel": "1080p60",
                  "isHls": false,
                  "hasVideo": true,
                  "hasAudio": true
                }
              ]
            }
        """.trimIndent()
        val result = WebViewCookieHarvester.parseScriptPayload(
            rawEvaluateResult = org.json.JSONObject.quote(innerJson),
            fallbackPageUrl = "https://www.youtube.com/watch?v=labeltest",
            userAgent = "WebViewUA/1.0",
            cookieHeader = null,
        )
        assertEquals(245L, result.durationSeconds)
        assertEquals(1, result.candidates.size)
        val c = result.candidates.first()
        assertEquals(1080, c.height)
        assertFalse(c.url.contains("range="))
        assertFalse(c.url.contains("rn="))
        assertFalse(c.url.contains("rbuf="))
        assertTrue(c.url.contains("sig=ok"))
    }

    @Test
    fun `countCookies ignores invalid cookie attribute names`() {
        val raw = "SID=abc; Path=/; HttpOnly=true; SameSite=Lax; Domain=.youtube.com; PREF=tz=UTC"
        assertEquals(2, WebViewCookieHarvester.countCookies(raw))
    }

    @Test
    fun `parseScriptPayload labels unmeasured HLS as Auto HLS while keeping HD ranking height`() {
        val innerJson = """
            {
              "pageUrl": "https://example.com/live",
              "title": "Live Stream",
              "streams": [
                {
                  "url": "https://cdn.example.com/live/master.m3u8",
                  "mimeType": "application/vnd.apple.mpegurl",
                  "height": 0,
                  "isHls": true,
                  "hasVideo": true,
                  "hasAudio": true
                }
              ]
            }
        """.trimIndent()
        val result = WebViewCookieHarvester.parseScriptPayload(
            rawEvaluateResult = org.json.JSONObject.quote(innerJson),
            fallbackPageUrl = "https://example.com/live",
            userAgent = "WebViewUA/1.0",
            cookieHeader = null,
        )
        assertEquals(1, result.candidates.size)
        assertEquals("Auto · HLS", result.candidates.first().label)
        assertEquals(720, result.candidates.first().height)
    }

    @Test
    fun `SharedUrlParser extracts clean HTTP URLs from share sheet text`() {
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            com.example.util.SharedUrlParser.extractFirstHttpUrl("Check this out! https://youtu.be/dQw4w9WgXcQ?si=abc."),
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Video_(format)",
            com.example.util.SharedUrlParser.extractFirstHttpUrl("See https://en.wikipedia.org/wiki/Video_(format)!"),
        )
        assertEquals(
            "http://example.com/watch?id=12",
            com.example.util.SharedUrlParser.extractFirstHttpUrl("(http://example.com/watch?id=12)"),
        )
        assertEquals(null, com.example.util.SharedUrlParser.extractFirstHttpUrl("Just plain text without links"))
        assertEquals(null, com.example.util.SharedUrlParser.extractFirstHttpUrl("javascript:alert(1)"))
        assertEquals(null, com.example.util.SharedUrlParser.extractFirstHttpUrl("   "))
    }

    @Test
    fun `VideoExtractor HTML fallback extracts data-hls attributes cleanly`() = runTest {
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            while (!server.isClosed) {
                try {
                    val sock = server.accept()
                    sock.use { s ->
                        val reader = s.getInputStream().bufferedReader()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val body = """<html><title>Data HLS Test</title><div data-hls="/hls/master.m3u8"></div></html>"""
                        val resp = (
                            "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${body.toByteArray().size}\r\n" +
                                "Connection: close\r\n\r\n" +
                                body
                            ).toByteArray()
                        s.getOutputStream().write(resp)
                        s.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }.apply { isDaemon = true; start() }

        try {
            val port = server.localPort
            val pageUrl = "http://127.0.0.1:$port/embed/live"
            val extractor = VideoExtractor(appContext = null)
            val result = extractor.extract(pageUrl, "http://192.168.1.2:8080")
            assertTrue(result.isSuccess)
            val media = result.getOrThrow()
            assertEquals("Data HLS Test", media.title)
            assertEquals("http://127.0.0.1:$port/hls/master.m3u8", media.streamUrl)
            assertTrue(media.isHls)
        } finally {
            server.close()
            t.interrupt()
        }
    }

    @Test
    fun `desktop viewport and play script enforces desktop layout, muted video, and safe play selectors`() {
        val script = WebViewCookieHarvester.DESKTOP_VIEWPORT_AND_PLAY_SCRIPT
        assertTrue(script.contains("width=1280"))
        assertTrue(script.contains("v.muted = true"))
        assertTrue(script.contains("v.play()"))
        assertTrue(script.contains(".ytp-large-play-button"))
        assertTrue(script.contains(".vjs-big-play-button"))
        assertTrue(script.contains("lancastClicked"))
        assertTrue(script.contains("google play"))
        assertFalse(
            "Desktop User-Agent must not contain Mobile token",
            com.example.castor.YouTubeClientHeaders.CHROME_DESKTOP_UA.contains("Mobile"),
        )
    }
}
