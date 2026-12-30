package com.example

import com.example.castor.VideoExtractor
import com.example.castor.YouTubeClientHeaders
import com.example.castor.YtDlpExtractor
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
    }
}
