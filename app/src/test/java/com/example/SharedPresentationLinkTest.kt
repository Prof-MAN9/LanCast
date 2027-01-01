package com.example

import com.example.slides.RemoteDeckProvider
import com.example.slides.SharedPresentationLinkClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedPresentationLinkTest {

    @Test
    fun resolveGoogleSlidesLinkBuildsPdfExportAndEmbed() {
        val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789"
        val res = SharedPresentationLinkClient.resolveSharedLink(
            "https://docs.google.com/presentation/d/$id/edit?usp=sharing",
            customTitle = "Q4 Pitch",
        )
        assertTrue(res.isSuccess)
        val resolved = res.getOrThrow()
        assertEquals(RemoteDeckProvider.GOOGLE_SLIDES, resolved.provider)
        assertEquals("Q4 Pitch", resolved.title)
        assertEquals("https://docs.google.com/presentation/d/$id/export/pdf", resolved.pdfDownloadUrl)
        assertTrue(resolved.embedUrl.contains("/presentation/d/$id/embed"))
    }

    @Test
    fun resolveGoogleDriveFileLinkBuildsDownloadAndPreview() {
        val id = "1DriveFileIdExample_123456"
        val res = SharedPresentationLinkClient.resolveSharedLink(
            "https://drive.google.com/file/d/$id/view?usp=sharing",
        )
        assertTrue(res.isSuccess)
        val resolved = res.getOrThrow()
        assertEquals(RemoteDeckProvider.GOOGLE_SLIDES, resolved.provider)
        assertEquals("https://drive.google.com/uc?export=download&id=$id", resolved.pdfDownloadUrl)
        assertEquals("https://drive.google.com/file/d/$id/preview", resolved.embedUrl)
    }

    @Test
    fun resolveMicrosoftLinksRecognizeOneDriveSharePointAndShortUrls() {
        val oneDrive = SharedPresentationLinkClient.resolveSharedLink(
            "https://onedrive.live.com/view.aspx?resid=12345&authkey=!abc",
        ).getOrThrow()
        assertEquals(RemoteDeckProvider.ONEDRIVE_POWERPOINT, oneDrive.provider)
        assertTrue(oneDrive.pdfDownloadUrl!!.endsWith("&download=1"))

        val shortUrl = SharedPresentationLinkClient.resolveSharedLink(
            "https://1drv.ms/p/s!AqExamplePowerPoint",
        ).getOrThrow()
        assertEquals(RemoteDeckProvider.ONEDRIVE_POWERPOINT, shortUrl.provider)
        assertTrue(shortUrl.pdfDownloadUrl!!.endsWith("?download=1"))

        val sharePoint = SharedPresentationLinkClient.resolveSharedLink(
            "https://contoso.sharepoint.com/:p:/g/personal/deck123?e=xyz",
        ).getOrThrow()
        assertEquals(RemoteDeckProvider.ONEDRIVE_POWERPOINT, sharePoint.provider)
        assertTrue(sharePoint.pdfDownloadUrl!!.contains("download=1"))

        val alreadyDownload = SharedPresentationLinkClient.resolveSharedLink(
            "https://contoso.sharepoint.com/:p:/g/deck?download=1#slide2",
        ).getOrThrow()
        assertEquals("https://contoso.sharepoint.com/:p:/g/deck?download=1", alreadyDownload.pdfDownloadUrl)
    }

    @Test
    fun resolveDirectPdfBareHostnameAndQuotedUrl() {
        val pdf = SharedPresentationLinkClient.resolveSharedLink(
            "\"example.com/decks/product-launch.pdf\"",
        ).getOrThrow()
        assertEquals(RemoteDeckProvider.LOCAL_PDF, pdf.provider)
        assertEquals("https://example.com/decks/product-launch.pdf", pdf.normalizedUrl)
        assertEquals("https://example.com/decks/product-launch.pdf", pdf.pdfDownloadUrl)
        assertEquals("Product launch", pdf.title)
    }

    @Test
    fun resolveRejectsEmptyAndUnsupportedSchemes() {
        assertTrue(SharedPresentationLinkClient.resolveSharedLink("   ").isFailure)
        assertTrue(SharedPresentationLinkClient.resolveSharedLink("ftp://example.com/deck.pdf").isFailure)
        assertTrue(SharedPresentationLinkClient.resolveSharedLink("javascript:alert(1)").isFailure)
    }

    @Test
    fun detectHintLabelMatchesExpectedProviders() {
        assertTrue(
            SharedPresentationLinkClient.detectHintLabel(
                "https://docs.google.com/presentation/d/1AbCdEfGhIjKlMnOpQr/edit",
            )?.contains("Google Slides") == true,
        )
        assertTrue(
            SharedPresentationLinkClient.detectHintLabel(
                "https://1drv.ms/p/s!AqExamplePowerPoint",
            )?.contains("PowerPoint") == true,
        )
        assertTrue(
            SharedPresentationLinkClient.detectHintLabel(
                "https://example.com/deck.pdf",
            )?.contains("Direct PDF") == true,
        )
        assertNull(SharedPresentationLinkClient.detectHintLabel("javascript:void(0)"))
        assertNull(SharedPresentationLinkClient.detectHintLabel(""))
    }
}
