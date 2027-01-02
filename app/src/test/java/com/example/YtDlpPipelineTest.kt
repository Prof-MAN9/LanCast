package com.example

import com.example.castor.BrowserExtractionContext
import com.example.castor.ProxyHeaderStore
import com.example.castor.VideoExtractor
import com.example.castor.YouTubeClientHeaders
import com.example.castor.YtDlpExtractor
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YtDlpPipelineTest {

    @Test
    fun `YouTube host and webpage detection covers standard, shorts, music, embed, and short links`() {
        assertTrue(YouTubeClientHeaders.isYouTubeUrl("https://youtu.be/-uViJVpsvv0?is=abc"))
        assertTrue(YouTubeClientHeaders.isYouTubeUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeClientHeaders.isYouTubeWebPage("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeClientHeaders.isYouTubeWebPage("https://youtube.com/shorts/abc123"))
        assertTrue(YouTubeClientHeaders.isYouTubeWebPage("https://www.youtube.com/embed/abc123"))
        assertTrue(YouTubeClientHeaders.isYouTubeWebPage("https://music.youtube.com/watch?v=abc123"))
        assertFalse(YouTubeClientHeaders.isYouTubeWebPage("https://example.com/watch?v=123"))
        assertFalse(YouTubeClientHeaders.isYouTubeUrl("https://vimeo.com/123456"))
    }

    @Test
    fun `detectClientUserAgent returns matching client UA for googlevideo URLs`() {
        val vrUrl = "https://rr2---sn-abc.googlevideo.com/videoplayback?c=ANDROID_VR&itag=18"
        val iosUrl = "https://rr2---sn-abc.googlevideo.com/videoplayback?c=IOS&itag=18"
        val webUrl = "https://rr2---sn-abc.googlevideo.com/videoplayback?c=WEB&itag=18"
        val nonYt = "https://cdn.example.com/video.mp4?c=ANDROID_VR"

        assertTrue(YouTubeClientHeaders.detectClientUserAgent(vrUrl)!!.contains("vr.oculus"))
        assertTrue(YouTubeClientHeaders.detectClientUserAgent(iosUrl)!!.contains("ios.youtube"))
        assertNull(YouTubeClientHeaders.detectClientUserAgent(webUrl))
        assertNull(YouTubeClientHeaders.detectClientUserAgent(nonYt))
    }

    @Test
    fun `parseInfoJson handles JSON null fields safely and strips youtube Referer from googlevideo`() {
        val json = """
            {
              "title": "Sample Video",
              "thumbnail": null,
              "http_headers": {
                "Referer": "https://www.youtube.com/",
                "User-Agent": null
              },
              "formats": [
                {
                  "format_id": "140",
                  "url": "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140",
                  "ext": "m4a",
                  "protocol": "https",
                  "vcodec": "none",
                  "acodec": "mp4a.40.2",
                  "height": 0
                },
                {
                  "format_id": "null-vcodec",
                  "url": "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=18",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": null,
                  "acodec": null,
                  "height": 360,
                  "format_note": null
                },
                {
                  "format_id": "hls-1",
                  "url": "https://example.com/live/master.m3u8",
                  "ext": "mp4",
                  "protocol": "m3u8_native",
                  "vcodec": "avc1.4d401f",
                  "acodec": "mp4a.40.2",
                  "height": 720,
                  "http_headers": {
                    "Referer": "https://example.com/watch",
                    "User-Agent": "CustomUA/1.0"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        assertEquals("Sample Video", parsed.title)
        assertNull(parsed.thumbnail)
        assertEquals(3, parsed.totalFormats)
        // Audio-only format 140 must be excluded
        assertEquals(2, parsed.formats.size)

        val mp4 = parsed.formats.first { it.id == "null-vcodec" }
        assertNull("youtube.com Referer must be stripped for googlevideo.com", mp4.referer)
        assertNotNull("Expected detected client UA when JSON User-Agent is null", mp4.userAgent)
        assertTrue(mp4.userAgent!!.contains("vr.oculus"))
        assertFalse("format_note null must not leak into label", mp4.label.contains("null"))
        assertTrue("muxed mp4 should score above 1200", mp4.score > 1200)

        val hls = parsed.formats.first { it.id == "hls-1" }
        assertTrue(hls.isHls)
        assertEquals("HLS", hls.format)
        assertEquals("https://example.com/watch", hls.referer)
        assertEquals("CustomUA/1.0", hls.userAgent)
    }

    @Test
    fun `parseInfoJson handles multi-line JSON and playlist wrapper entries`() {
        val json = """
            {
              "entries": [
                {
                  "title": "Wrapped Entry",
                  "url": "https://cdn.example.com/clip.webm",
                  "ext": "webm",
                  "protocol": "https",
                  "vcodec": "vp9",
                  "acodec": "opus",
                  "height": 1080
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        assertEquals("Wrapped Entry", parsed.title)
        assertEquals(1, parsed.formats.size)
        assertEquals("WEBM", parsed.formats.first().format)
        assertEquals("video/webm", YouTubeClientHeaders.mimeTypeForFormat("WEBM", false))
    }

    @Test
    fun `parseInfoJson pairs 1080p DASH video with matching m4a audio and outranks 360p muxed MP4`() {
        val json = """
            {
              "title": "HD Tech Talk",
              "formats": [
                {
                  "format_id": "18",
                  "url": "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=18",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": "avc1.42001E",
                  "acodec": "mp4a.40.2",
                  "height": 360
                },
                {
                  "format_id": "137",
                  "url": "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=137",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": "avc1.640028",
                  "acodec": "none",
                  "height": 1080,
                  "tbr": 2800
                },
                {
                  "format_id": "140",
                  "url": "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140",
                  "ext": "m4a",
                  "protocol": "https",
                  "vcodec": "none",
                  "acodec": "mp4a.40.2",
                  "tbr": 128
                },
                {
                  "format_id": "251",
                  "url": "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=251",
                  "ext": "webm",
                  "protocol": "https",
                  "vcodec": "none",
                  "acodec": "opus",
                  "tbr": 160
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        val sorted = parsed.formats.sortedByDescending { it.score }
        assertEquals(2, sorted.size)

        val top = sorted[0]
        assertEquals("137+140", top.id)
        assertEquals(1080, top.height)
        assertEquals("1080p · MP4+AAC", top.label)
        assertTrue(top.hasAudio)
        assertEquals(
            "https://rr1---sn-test.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140",
            top.audioUrl,
        )

        val backup = sorted[1]
        assertEquals("18", backup.id)
        assertEquals("360p · MP4", backup.label)
        assertNull(backup.audioUrl)
        assertTrue("1080p paired DASH must beat 360p muxed", top.score > backup.score)
    }

    @Test
    fun `parseInfoJson extracts hls_manifest_url and demotes silent unpaired video below muxed 360p`() {
        val json = """
            {
              "title": "HLS Plus VideoOnly",
              "hls_manifest_url": "https://cdn.example.com/stream/master.m3u8",
              "height": 1080,
              "formats": [
                {
                  "format_id": "18",
                  "url": "https://cdn.example.com/low_360.mp4",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": "avc1.42001E",
                  "acodec": "mp4a.40.2",
                  "height": 360
                },
                {
                  "format_id": "137",
                  "url": "https://cdn.example.com/silent_1080.mp4",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": "avc1.640028",
                  "acodec": "none",
                  "height": 1080
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        val sorted = parsed.formats.sortedByDescending { it.score }
        assertEquals(3, sorted.size)
        assertEquals("hls-master", sorted[0].id)
        assertTrue(sorted[0].isHls)
        assertEquals("18", sorted[1].id)
        assertEquals("137", sorted[2].id)
        assertFalse(sorted[2].hasAudio)
        assertTrue("Silent video-only must rank below audio-bearing 360p", sorted[1].score > sorted[2].score)
    }

    @Test
    fun `parseInfoJson captures Cookie and Origin headers and buildProxyUrl registers hid token`() {
        val json = """
            {
              "title": "Protected Stream",
              "cookies": "session=xyz123; path=/",
              "http_headers": {
                "Referer": "https://player.example.com/embed/1",
                "Origin": "https://player.example.com",
                "User-Agent": "Mozilla/5.0 Test"
              },
              "formats": [
                {
                  "format_id": "hd",
                  "url": "https://media.example.com/video.m3u8",
                  "ext": "m3u8",
                  "protocol": "m3u8_native",
                  "vcodec": "avc1.4d401f",
                  "acodec": "mp4a.40.2",
                  "height": 1080,
                  "http_headers": {
                    "Authorization": "Bearer secret-tok"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        assertEquals(1, parsed.formats.size)
        val fmt = parsed.formats.first()
        assertEquals("session=xyz123; path=/", fmt.httpHeaders["Cookie"])
        assertEquals("https://player.example.com", fmt.httpHeaders["Origin"])
        assertEquals("Bearer secret-tok", fmt.httpHeaders["Authorization"])
        assertEquals("https://player.example.com/embed/1", fmt.referer)
        assertEquals("Mozilla/5.0 Test", fmt.userAgent)

        val extractor = VideoExtractor(appContext = null)
        val proxyUrl = extractor.buildProxyUrl(
            localBaseUrl = "http://192.168.1.5:8080",
            targetUrl = fmt.url,
            refererUrl = fmt.referer,
            userAgent = fmt.userAgent,
            httpHeaders = fmt.httpHeaders,
        )
        assertTrue(proxyUrl.contains("&hid=h"))
        val hid = Regex("[?&]hid=([^&]+)").find(proxyUrl)?.groupValues?.get(1)
        assertNotNull(hid)
        val resolved = ProxyHeaderStore.get(hid)
        assertEquals("session=xyz123; path=/", resolved["Cookie"])
        assertEquals("Bearer secret-tok", resolved["Authorization"])
    }

    @Test
    fun `readCappedBytes stops reading at maxBytes even on huge HTTP 200 streams`() {
        val bigPayload = ByteArray(100_000) { (it % 256).toByte() }
        val sample = YtDlpExtractor.readCappedBytes(ByteArrayInputStream(bigPayload), 16)
        assertEquals(16, sample.size)
        assertEquals(0.toByte(), sample[0])
        assertEquals(15.toByte(), sample[15])
    }

    @Test
    fun `buildProxyUrl encodes target URL, referer, and user-agent cleanly`() {
        val extractor = VideoExtractor(appContext = null)
        val built = extractor.buildProxyUrl(
            localBaseUrl = "http://192.168.1.5:8080",
            targetUrl = "https://rr2---sn.googlevideo.com/videoplayback?itag=18&c=ANDROID_VR",
            refererUrl = null,
            userAgent = "CustomAgent/2.0",
        )
        assertTrue(built.startsWith("http://192.168.1.5:8080/api/proxy?url="))
        assertFalse(built.contains("&ref="))
        assertTrue(built.contains("&ua=CustomAgent%2F2.0"))
        assertFalse(built.contains("&hid="))
    }

    @Test
    fun `parseInfoJson retains all StreamToVLC format fields, raw protocol, and defaults blank format_id`() {
        val json = """
            {
              "title": "StreamToVLC Payload",
              "thumbnail": "https://img.example.com/thumb.jpg",
              "formats": [
                {
                  "url": "http://cdn.example.com/legacy.mp4",
                  "format_id": "",
                  "ext": "mp4",
                  "protocol": "http",
                  "height": 720,
                  "vcodec": "avc1.4d401f",
                  "acodec": "mp4a.40.2",
                  "fps": 29.97,
                  "tbr": 1450.5,
                  "filesize": 12345678,
                  "http_headers": {
                    "User-Agent": "ExtractorUA/9.0",
                    "Referer": "https://origin.example.com/watch/42",
                    "X-Custom-Token": "abc"
                  }
                },
                {
                  "url": "https://cdn.example.com/live/stream.m3u8",
                  "format_id": "hls-720",
                  "ext": "",
                  "protocol": "m3u8",
                  "height": 720,
                  "vcodec": "avc1.4d401f",
                  "acodec": "mp4a.40.2",
                  "fps": 60,
                  "tbr": 3200.0,
                  "filesize_approx": 987654,
                  "http_headers": {
                    "Origin": "https://origin.example.com"
                  }
                },
                {
                  "url": "ftp://invalid.example.com/video.mp4",
                  "format_id": "bad-scheme",
                  "ext": "mp4",
                  "protocol": "ftp",
                  "height": 1080,
                  "vcodec": "avc1",
                  "acodec": "mp4a"
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        assertEquals("StreamToVLC Payload", parsed.title)
        assertEquals("https://img.example.com/thumb.jpg", parsed.thumbnail)
        assertEquals(2, parsed.formats.size)

        val legacy = parsed.formats.first { it.id == "format-1" }
        assertEquals("mp4", legacy.ext)
        assertEquals("http", legacy.protocol)
        assertEquals(720, legacy.height)
        assertEquals("avc1.4d401f", legacy.vcodec)
        assertEquals("mp4a.40.2", legacy.acodec)
        assertEquals(29.97, legacy.fps!!, 0.01)
        assertEquals(1450.5, legacy.tbr!!, 0.01)
        assertEquals(12345678L, legacy.sizeBytes)
        assertEquals("ExtractorUA/9.0", legacy.userAgent)
        assertEquals("https://origin.example.com/watch/42", legacy.referer)
        assertEquals("abc", legacy.httpHeaders["X-Custom-Token"])

        val hls = parsed.formats.first { it.id == "hls-720" }
        assertEquals("m3u8", hls.ext)
        assertEquals("m3u8", hls.protocol)
        assertEquals(60.0, hls.fps!!, 0.01)
        assertEquals(3200.0, hls.tbr!!, 0.01)
        assertEquals(987654L, hls.sizeBytes)
        assertEquals("https://origin.example.com", hls.httpHeaders["Origin"])
    }

    @Test
    fun `parseInfoJson handles missing formats cleanly without crashing`() {
        val json = """
            {
              "id": "fallback-id",
              "title": "",
              "thumbnail": "javascript:alert(1)",
              "formats": []
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        assertEquals("fallback-id", parsed.title)
        assertNull(parsed.thumbnail)
        assertTrue(parsed.formats.isEmpty())
    }

    @Test
    fun `selectBestHttpsThumbnail prefers HTTPS and highest resolution and upgrades HTTP`() {
        val httpsPreferred = JSONObject(
            """
            {
              "thumbnail": "http://img.example.com/huge.jpg",
              "thumbnails": [
                {"url": "http://img.example.com/4k.jpg", "width": 3840, "height": 2160},
                {"url": "https://img.example.com/sd.jpg", "width": 640, "height": 360},
                {"url": "https://img.example.com/hd.jpg", "width": 1280, "height": 720},
                {"url": "data:image/png;base64,abc", "width": 9999, "height": 9999}
              ]
            }
            """.trimIndent(),
        )
        assertEquals("https://img.example.com/hd.jpg", YtDlpExtractor.selectBestHttpsThumbnail(httpsPreferred))

        val httpOnly = JSONObject(
            """
            {
              "thumbnails": [
                {"url": "http://img.example.com/small.jpg", "width": 320, "height": 180},
                {"url": "http://img.example.com/large.jpg", "width": 1920, "height": 1080}
              ]
            }
            """.trimIndent(),
        )
        assertEquals("https://img.example.com/large.jpg", YtDlpExtractor.selectBestHttpsThumbnail(httpOnly))
        assertNull(YtDlpExtractor.selectBestHttpsThumbnail(JSONObject("""{"thumbnail": "ftp://bad/a.jpg"}""")))
    }

    @Test
    fun `buildYtDlpRequest stays metadata-only and passes cookies, UA, referer, and extractor args`() {
        val cookieFile = File.createTempFile("lancast_test_cookies", ".txt").apply {
            writeText("# Netscape HTTP Cookie File\n.example.com\tTRUE\t/\tTRUE\t0\tsid\tval\n")
            deleteOnExit()
        }
        val ctx = BrowserExtractionContext(
            cookiesFilePath = cookieFile.absolutePath,
            userAgent = "BrowserUA/1.0",
            refererUrl = "https://example.com/page",
        )

        val nonYtArgs = YtDlpExtractor.buildYtDlpRequest(
            sourceUrl = "https://example.com/video",
            extractorArgs = "generic:impersonate",
            browserContext = ctx,
            verbose = false,
            includeCookies = true,
        ).buildCommand()

        assertTrue(nonYtArgs.contains("--skip-download"))
        assertTrue(nonYtArgs.contains("--dump-single-json"))
        assertTrue(nonYtArgs.contains("--no-playlist"))
        assertTrue(nonYtArgs.contains("--ignore-no-formats-error"))
        assertFalse(nonYtArgs.contains("-o"))
        assertFalse(nonYtArgs.contains("--output"))
        assertFalse(nonYtArgs.contains("--format"))
        assertEquals("8", nonYtArgs[nonYtArgs.indexOf("--socket-timeout") + 1])
        assertEquals("1", nonYtArgs[nonYtArgs.indexOf("--extractor-retries") + 1])
        assertEquals(cookieFile.absolutePath, nonYtArgs[nonYtArgs.indexOf("--cookies") + 1])
        assertEquals("BrowserUA/1.0", nonYtArgs[nonYtArgs.indexOf("--user-agent") + 1])
        assertEquals("https://example.com/page", nonYtArgs[nonYtArgs.indexOf("--referer") + 1])
        assertEquals("generic:impersonate", nonYtArgs[nonYtArgs.indexOf("--extractor-args") + 1])

        // Cookieless YouTube passes must omit browser UA, --cookies, and --referer so native client UA stays intact
        val ytCookieless = YtDlpExtractor.buildYtDlpRequest(
            sourceUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            extractorArgs = "youtube:player_client=ios,android_vr",
            browserContext = ctx,
            verbose = false,
            includeCookies = false,
        ).buildCommand()
        assertFalse(ytCookieless.contains("--cookies"))
        assertFalse(ytCookieless.contains("--user-agent"))
        assertFalse(ytCookieless.contains("--referer"))
        assertTrue(ytCookieless.contains("--skip-download"))
    }

    @Test
    fun `normalizeInputUrl unwraps vlcs, fixes malformed slashes, and rejects unsafe schemes`() {
        assertEquals(
            "https://example.com/watch?v=1",
            YtDlpExtractor.normalizeInputUrl("vlcs:https%3A%2F%2Fexample.com%2Fwatch%3Fv%3D1").getOrThrow(),
        )
        assertEquals(
            "https://example.com/clip.mp4",
            YtDlpExtractor.normalizeInputUrl("\"https:/example.com/clip.mp4\"").getOrThrow(),
        )
        assertEquals(
            "https://vimeo.com/123456",
            YtDlpExtractor.normalizeInputUrl("vimeo.com/123456").getOrThrow(),
        )
        assertTrue(YtDlpExtractor.normalizeInputUrl("").isFailure)
        assertTrue(YtDlpExtractor.normalizeInputUrl("ftp://example.com/file.mp4").isFailure)
        assertTrue(YtDlpExtractor.normalizeInputUrl("javascript:alert(1)").isFailure)
    }

    @Test
    fun `dropYoutubeExtractorArgs strips youtube args while preserving other extractors`() {
        assertNull(YtDlpExtractor.dropYoutubeExtractorArgs("youtube:player_client=web_safari,mweb"))
        assertEquals(
            "vimeo:client=ios",
            YtDlpExtractor.dropYoutubeExtractorArgs("youtube:player_client=ios;vimeo:client=ios"),
        )
        assertEquals(
            "generic:impersonate",
            YtDlpExtractor.dropYoutubeExtractorArgs("generic:impersonate"),
        )
        assertNull(YtDlpExtractor.dropYoutubeExtractorArgs(null))
    }

    @Test
    fun `redactSensitiveForLog and redactUrlForLog scrub cookies, auth tokens, and signed URL queries`() {
        val raw = "Cookie: session=supersecret\nAuthorization: Bearer topsecret\nGET https://rr1.googlevideo.com/videoplayback?sig=abcdef&expire=999"
        val redacted = YtDlpExtractor.redactSensitiveForLog(raw)
        assertFalse(redacted.contains("supersecret"))
        assertFalse(redacted.contains("topsecret"))
        assertFalse(redacted.contains("sig=abcdef"))
        assertTrue(redacted.contains("Cookie=[REDACTED]"))
        assertTrue(redacted.contains("Authorization=[REDACTED]"))
        assertTrue(redacted.contains("https://rr1.googlevideo.com/videoplayback?…"))
    }

    @Test
    fun `VideoExtractor normalizes vlcs, quoted, and malformed-slash URLs and detects direct streams`() {
        val extractor = VideoExtractor(appContext = null)
        assertEquals(
            "https://cdn.example.com/movie.mp4",
            extractor.normalizeInputUrl("vlcs:https%3A%2F%2Fcdn.example.com%2Fmovie.mp4"),
        )
        assertTrue(extractor.isDirectMediaInput("vlcs:https%3A%2F%2Fcdn.example.com%2Fmovie.mp4"))
        assertEquals(
            "https://example.com/watch",
            extractor.normalizeInputUrl("\"https:/example.com/watch\""),
        )
        assertFalse(extractor.isDirectMediaInput("ftp://example.com/file.mp4"))
        assertFalse(extractor.isDirectMediaInput("javascript:alert(1)"))

        val reqArgs = YtDlpExtractor.buildYtDlpRequest(
            sourceUrl = "https://example.com/video",
            extractorArgs = null,
            browserContext = null,
            verbose = false,
        ).buildCommand()
        assertFalse(reqArgs.contains("--no-check-certificates"))
    }

    @Test
    fun `video-only 720p+ HLS ranks below video format paired with audio`() {
        val json = """
            {
              "title": "Silent HLS vs Paired DASH",
              "formats": [
                {
                  "format_id": "hls-silent-1080",
                  "url": "https://cdn.example.com/video_only_1080.m3u8",
                  "ext": "mp4",
                  "protocol": "m3u8_native",
                  "vcodec": "avc1.640028",
                  "acodec": "none",
                  "height": 1080
                },
                {
                  "format_id": "hls-silent-480",
                  "url": "https://cdn.example.com/video_only_480.m3u8",
                  "ext": "mp4",
                  "protocol": "m3u8_native",
                  "vcodec": "avc1.4d401e",
                  "acodec": "none",
                  "height": 480
                },
                {
                  "format_id": "136",
                  "url": "https://cdn.example.com/video_720.mp4",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": "avc1.4d401f",
                  "acodec": "none",
                  "height": 720
                },
                {
                  "format_id": "140",
                  "url": "https://cdn.example.com/audio_140.m4a",
                  "ext": "m4a",
                  "protocol": "https",
                  "vcodec": "none",
                  "acodec": "mp4a.40.2",
                  "tbr": 128
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpExtractor.parseInfoJson(json, linkedSetOf())
        val sorted = parsed.formats.sortedByDescending { it.score }
        assertEquals(3, sorted.size)

        val paired = sorted.first { it.id == "136+140" }
        val silent1080 = sorted.first { it.id == "hls-silent-1080" }
        val silent480 = sorted.first { it.id == "hls-silent-480" }

        assertTrue(paired.hasAudio)
        assertFalse(silent1080.hasAudio)
        assertFalse(silent480.hasAudio)
        assertEquals("136+140", sorted[0].id)
        assertTrue("Paired audio video must outrank silent 1080p HLS", paired.score > silent1080.score)
        assertTrue("Paired audio video must outrank silent 480p HLS", paired.score > silent480.score)
    }

    @Test
    fun `buildAttemptPlans passes no player_client and tries cookieless before cookies on YouTube`() {
        val ytWithCookies = YtDlpExtractor.buildAttemptPlans(isYouTube = true, hasCookies = true)
        assertEquals(2, ytWithCookies.size)
        assertEquals("default", ytWithCookies[0].label)
        assertNull(ytWithCookies[0].extractorArgs)
        assertFalse(ytWithCookies[0].includeCookies)
        assertEquals("default+cookies", ytWithCookies[1].label)
        assertNull(ytWithCookies[1].extractorArgs)
        assertTrue(ytWithCookies[1].includeCookies)

        val ytNoCookies = YtDlpExtractor.buildAttemptPlans(isYouTube = true, hasCookies = false)
        assertEquals(1, ytNoCookies.size)
        assertNull(ytNoCookies[0].extractorArgs)
        assertFalse(ytNoCookies[0].includeCookies)

        val nonYtWithCookies = YtDlpExtractor.buildAttemptPlans(isYouTube = false, hasCookies = true)
        assertEquals(1, nonYtWithCookies.size)
        assertNull(nonYtWithCookies[0].extractorArgs)
        assertTrue(nonYtWithCookies[0].includeCookies)
    }
}
