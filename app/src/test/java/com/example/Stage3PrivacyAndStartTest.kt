package com.example

import android.content.Intent
import android.net.Uri
import com.example.model.CastMediaKind
import com.example.model.ReceiverType
import com.example.model.SavedScreen
import com.example.service.ScreenCaptureService
import com.example.util.ParsedSharePayload
import com.example.util.QrPairingParser
import com.example.util.QrPairingResult
import com.example.util.ShareIntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage3PrivacyAndStartTest {

    @Test
    fun qrPairingParser_acceptsValidLanCastUrisAndHttpWithCode() {
        val r1 = QrPairingParser.parse("lancast://pair?code=482910&url=http%3A%2F%2F192.168.1.5%3A8080")
        assertTrue(r1 is QrPairingResult.Valid)
        val v1 = r1 as QrPairingResult.Valid
        assertEquals("482910", v1.code)
        assertEquals("http://192.168.1.5:8080", v1.hostUrl)

        val r2 = QrPairingParser.parse("https://lancast.example.com/watch?code=123456")
        assertTrue(r2 is QrPairingResult.Valid)
        assertEquals("123456", (r2 as QrPairingResult.Valid).code)

        val r3 = QrPairingParser.parse("https://lancast.example.com/#pair=654321")
        assertTrue(r3 is QrPairingResult.Valid)
        assertEquals("654321", (r3 as QrPairingResult.Valid).code)
    }

    @Test
    fun qrPairingParser_rejectsNonLanCastAndDangerousInputs() {
        val badInputs = listOf(
            "",
            "hello world",
            "123456",
            "https://evil.example.com/phish",
            "https://example.com/?code=abc123",
            "https://example.com/?code=12345",
            "lancast://other?code=123456",
            "javascript:alert(1)",
            "data:text/html,<h1>hi</h1>",
            "file:///etc/passwd",
        )
        badInputs.forEach { raw ->
            assertTrue("Expected Invalid for '$raw'", QrPairingParser.parse(raw) is QrPairingResult.Invalid)
        }
    }

    @Test
    fun qrSvgGenerator_outputsValidSvgMarkup() {
        val uri = QrPairingParser.buildPairingUri("123456", "http://192.168.1.10:8080")
        assertTrue(uri.startsWith("lancast://pair?code=123456"))
        val svg = QrPairingParser.generateQrSvg(uri, 180)
        assertTrue(svg.startsWith("<svg"))
        assertTrue(svg.contains("width=\"180\""))
        assertTrue(svg.endsWith("</svg>"))
    }

    @Test
    fun savedScreenSerialization_roundTripsAndHandlesBadJson() {
        val screens = listOf(
            SavedScreen(
                id = "s1",
                name = "Living Room TV",
                targetAddress = "192.168.1.44",
                port = 8080,
                type = ReceiverType.MANUAL_IP,
                pairingCode = "987654",
                lastConnectedMs = 555_000L,
            ),
            SavedScreen(
                id = "s2",
                name = "Conference Room",
                targetAddress = "",
                port = 8080,
                type = ReceiverType.BROWSER_WATCH,
                pairingCode = "112233",
                lastConnectedMs = 554_000L,
            ),
        )
        val raw = SavedScreen.serializeList(screens)
        val restored = SavedScreen.deserializeList(raw)
        assertEquals(screens, restored)
        assertEquals("Pairing code 112233", restored[1].displayMeta)
        assertEquals(emptyList<SavedScreen>(), SavedScreen.deserializeList("{invalid"))
    }

    @Test
    fun shareIntentParser_classifiesTextSingleAndMultipleMedia() {
        val textIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://example.com/video.mp4")
        }
        val parsedText = ShareIntentParser.parse(textIntent)
        assertTrue(parsedText is ParsedSharePayload.SharedText)
        assertEquals("https://example.com/video.mp4", (parsedText as ParsedSharePayload.SharedText).text)

        val photoUri = Uri.parse("content://media/external/images/media/1")
        val photoIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, photoUri)
        }
        val parsedPhoto = ShareIntentParser.parse(photoIntent)
        assertTrue(parsedPhoto is ParsedSharePayload.SharedMedia)
        assertEquals(CastMediaKind.IMAGE, (parsedPhoto as ParsedSharePayload.SharedMedia).kind)
        assertEquals(listOf(photoUri), parsedPhoto.uris)

        val pdfUris = arrayListOf(
            Uri.parse("content://docs/1.pdf"),
            Uri.parse("content://docs/2.pdf"),
        )
        val multiIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "application/pdf"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, pdfUris)
        }
        val parsedMulti = ShareIntentParser.parse(multiIntent)
        assertTrue(parsedMulti is ParsedSharePayload.SharedMedia)
        assertEquals(CastMediaKind.PDF, (parsedMulti as ParsedSharePayload.SharedMedia).kind)
        assertEquals(2, parsedMulti.uris.size)
    }

    @Test
    fun privacyPause_persistsExplicitStateUntilResumed() {
        ScreenCaptureService.setPrivacyPaused(false)
        assertFalse(ScreenCaptureService.privacyPaused)
        assertFalse(ScreenCaptureService.privacyPausedFlow.value)

        ScreenCaptureService.setPrivacyPaused(true)
        assertTrue(ScreenCaptureService.privacyPaused)
        assertTrue(ScreenCaptureService.privacyPausedFlow.value)

        // Calling true again (e.g. across a reconnect check) never accidentally clears privacy pause.
        ScreenCaptureService.setPrivacyPaused(true)
        assertTrue(ScreenCaptureService.privacyPaused)

        ScreenCaptureService.setPrivacyPaused(false)
        assertFalse(ScreenCaptureService.privacyPaused)
        assertFalse(ScreenCaptureService.privacyPausedFlow.value)
    }
}
