package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.castor.VideoExtractor
import com.example.model.ResolutionPreset
import com.example.server.LanStreamServer
import com.example.service.ScreenCaptureService
import com.example.util.NetworkUtils
import com.example.util.SyncCodeUtils
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpgradeMaintenanceTest {

    @Test
    fun `computeDimensionsForDisplay flips orientation and keeps even dimensions`() {
        val (pW, pH, pD) = ScreenCaptureService.computeDimensionsForDisplay(
            nativeWidthPx = 1081,
            nativeHeightPx = 2401,
            densityDpi = 420,
            preset = ResolutionPreset.HD_720,
        )
        assertTrue("Expected portrait width < height ($pW x $pH)", pW < pH)
        assertEquals(0, pW % 2)
        assertEquals(0, pH % 2)
        assertEquals(420, pD)

        val (lW, lH, _) = ScreenCaptureService.computeDimensionsForDisplay(
            nativeWidthPx = 2401,
            nativeHeightPx = 1081,
            densityDpi = 420,
            preset = ResolutionPreset.HD_720,
        )
        assertTrue("Expected landscape width > height ($lW x $lH)", lW > lH)
        assertEquals(pH, lW)
        assertEquals(pW, lH)
        assertEquals(0, lW % 2)
        assertEquals(0, lH % 2)

        val (natW, natH, _) = ScreenCaptureService.computeDimensionsForDisplay(
            nativeWidthPx = 3120,
            nativeHeightPx = 1440,
            densityDpi = 560,
            preset = ResolutionPreset.NATIVE,
        )
        assertEquals(1600, natW)
        assertTrue(natH in 736..740)
        assertEquals(0, natH % 2)
    }

    @Test
    fun `copyChannelRange seeks cleanly to mid-file offset and copies exact byte length`() {
        val tempFile = File.createTempFile("lancast_seek_test", ".bin")
        try {
            val payload = ByteArray(256 * 1024) { (it % 251).toByte() }
            tempFile.writeBytes(payload)

            val startOffset = 100_000L
            val length = 12_345L
            val out = ByteArrayOutputStream()

            FileInputStream(tempFile).use { fis ->
                val ch = fis.channel
                ch.position(startOffset)
                LanStreamServer.copyChannelRange(
                    channel = ch,
                    contentLength = length,
                    isRunning = { true },
                    output = out,
                )
            }

            val actual = out.toByteArray()
            val expected = payload.copyOfRange(startOffset.toInt(), (startOffset + length).toInt())
            assertEquals(length.toInt(), actual.size)
            assertArrayEquals(expected, actual)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `VideoExtractor caches extraction, rebinds new localBaseUrl, and honors forceRefresh`() = runTest {
        val hits = AtomicInteger(0)
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val acceptThread = Thread {
            while (!server.isClosed) {
                try {
                    val sock = server.accept()
                    hits.incrementAndGet()
                    sock.use { s ->
                        val reader = s.getInputStream().bufferedReader()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val resp = (
                            "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: video/mp4\r\n" +
                                "Content-Length: 1024000\r\n" +
                                "Connection: close\r\n\r\n"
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
            val mediaUrl = "http://127.0.0.1:$port/sample_clip.mp4"
            val extractor = VideoExtractor(appContext = null)

            val r1 = extractor.extract(mediaUrl, "http://192.168.1.10:8080")
            assertTrue(r1.isSuccess)
            val hitsAfterFirst = hits.get()
            assertTrue(hitsAfterFirst >= 1)
            assertTrue(r1.getOrThrow().proxyUrl.startsWith("http://192.168.1.10:8080/api/proxy?"))

            // Second call with a changed local LAN IP must use cache (zero network hits) AND rebind proxyUrl
            val r2 = extractor.extract(mediaUrl, "http://192.168.1.55:8081")
            assertTrue(r2.isSuccess)
            assertEquals(hitsAfterFirst, hits.get())
            assertTrue(r2.getOrThrow().proxyUrl.startsWith("http://192.168.1.55:8081/api/proxy?"))

            // Explicit forceRefresh = true must bypass cache and hit server again
            val r3 = extractor.extract(mediaUrl, "http://192.168.1.55:8081", forceRefresh = true)
            assertTrue(r3.isSuccess)
            assertTrue(hits.get() > hitsAfterFirst)

            val hitsBeforeClear = hits.get()
            extractor.clearCache()
            val r4 = extractor.extract(mediaUrl, "http://192.168.1.55:8081")
            assertTrue(r4.isSuccess)
            assertTrue(hits.get() > hitsBeforeClear)
        } finally {
            server.close()
            acceptThread.interrupt()
        }
    }

    @Test
    fun `SyncCodeUtils round-trips LAN endpoints and NetworkUtils handles context safely`() {
        val code1 = SyncCodeUtils.encodeEndpoint("192.168.1.42", 8080)
        val dec1 = SyncCodeUtils.decodeEndpoint(code1)
        assertEquals("192.168.1.42", dec1?.ip)
        assertEquals(8080, dec1?.port)

        val code2 = SyncCodeUtils.encodeEndpoint("10.0.0.18", 8083)
        val dec2 = SyncCodeUtils.decodeEndpoint(code2)
        assertEquals("10.0.0.18", dec2?.ip)
        assertEquals(8083, dec2?.port)

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val ip = NetworkUtils.getLocalIpv4Address(ctx)
        assertTrue(NetworkUtils.isValidIpOrHost(ip))
    }
}
