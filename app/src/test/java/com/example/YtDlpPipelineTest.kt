package com.example

import com.example.castor.ProxyHeaderStore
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
}
