package com.example.slides

import android.content.Context
import com.example.model.BoardEmbedHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ResolvedSharedLink(
    val normalizedUrl: String,
    val provider: RemoteDeckProvider,
    val title: String,
    val deckKey: String,
    val pdfDownloadUrl: String?,
    val embedUrl: String,
)

sealed class SharedPresentationLoadResult {
    data class RenderedSlides(
        val resolved: ResolvedSharedLink,
        val slides: List<PresentationSlide>,
    ) : SharedPresentationLoadResult()

    data class LiveEmbedFallback(
        val resolved: ResolvedSharedLink,
        val notice: String,
    ) : SharedPresentationLoadResult()
}

/**
 * Loads publicly shared ("Anyone with the link") Google Slides, PowerPoint/OneDrive,
 * and direct PDF presentations with zero Google or Microsoft sign-in required.
 */
class SharedPresentationLinkClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {

    suspend fun loadPresentation(
        context: Context,
        rawUrl: String,
        customTitle: String = "",
        onProgress: (String) -> Unit = {},
    ): Result<SharedPresentationLoadResult> = withContext(Dispatchers.IO) {
        val resolved = resolveSharedLink(rawUrl, customTitle)
            .getOrElse { return@withContext Result.failure(it) }

        val pdfUrl = resolved.pdfDownloadUrl
        if (pdfUrl != null) {
            onProgress("Downloading shared slides…")
            val tempPdf = File(context.cacheDir, "shared_deck_${resolved.deckKey}.pdf")
            try {
                val downloadResult = downloadIfPdf(pdfUrl, tempPdf, resolved.provider)
                if (downloadResult.isSuccess) {
                    val renderResult = SlidePdfRenderer.renderPdfFile(
                        context = context,
                        pdfFile = tempPdf,
                        deckKey = resolved.deckKey,
                        deckTitle = resolved.title,
                        onProgress = { idx, total ->
                            onProgress("Rendering slide $idx of $total…")
                        },
                    )
                    return@withContext renderResult.map { slides ->
                        SharedPresentationLoadResult.RenderedSlides(
                            resolved = resolved,
                            slides = slides,
                        )
                    }
                }

                val err = downloadResult.exceptionOrNull()
                // Google Slides returned a sign-in or blocked page — tell the user exactly how to share it.
                if (resolved.provider == RemoteDeckProvider.GOOGLE_SLIDES && err is NotPublicLinkException) {
                    return@withContext Result.failure(err)
                }
                // Direct PDF URL failed — report the error directly since there is no web embed viewer.
                if (resolved.provider == RemoteDeckProvider.LOCAL_PDF) {
                    return@withContext Result.failure(
                        err ?: IllegalStateException("Could not download PDF from that link."),
                    )
                }
            } finally {
                runCatching { if (tempPdf.exists()) tempPdf.delete() }
            }
        }

        // Fall back to live embed control when a shared PowerPoint / web deck cannot export directly to PDF.
        if (resolved.embedUrl.isNotBlank() && BoardEmbedHelper.isSafeHttpUrl(resolved.embedUrl)) {
            val notice = when (resolved.provider) {
                RemoteDeckProvider.ONEDRIVE_POWERPOINT ->
                    "Opened live PowerPoint embed. Make sure sharing is set to 'Anyone with the link' — or share as PDF for per-slide phone thumbnails."
                else ->
                    "Opened live presentation embed. Make sure sharing is set to 'Anyone with the link'."
            }
            return@withContext Result.success(
                SharedPresentationLoadResult.LiveEmbedFallback(
                    resolved = resolved,
                    notice = notice,
                ),
            )
        }

        Result.failure(
            IllegalStateException(
                "Could not load slides from that link. Set sharing to 'Anyone with the link' and try again.",
            ),
        )
    }

    private fun downloadIfPdf(
        url: String,
        destFile: File,
        provider: RemoteDeckProvider,
    ): Result<Unit> {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/pdf,*/*;q=0.8")
            .header("User-Agent", "LanCast/1.0 (Android)")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403 || resp.code == 404) {
                    throw NotPublicLinkException(notPublicMessage(provider))
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Server returned HTTP ${resp.code} while downloading slides.")
                }
                val body = resp.body ?: throw IllegalStateException("Empty response from presentation link.")
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                val finalUrl = resp.request.url.toString().lowercase(Locale.US)
                if (finalUrl.contains("accounts.google.com") || finalUrl.contains("login.microsoftonline.com")) {
                    throw NotPublicLinkException(notPublicMessage(provider))
                }
                if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                    throw NotPublicLinkException(notPublicMessage(provider))
                }

                body.byteStream().use { input ->
                    val header = ByteArray(5)
                    var headerRead = 0
                    while (headerRead < header.size) {
                        val n = input.read(header, headerRead, header.size - headerRead)
                        if (n == -1) break
                        headerRead += n
                    }
                    val magic = String(header, 0, headerRead, Charsets.US_ASCII)
                    if (!magic.startsWith("%PDF")) {
                        throw NotPublicLinkException(notPublicMessage(provider))
                    }

                    var totalWritten = headerRead.toLong()
                    FileOutputStream(destFile).use { fos ->
                        fos.write(header, 0, headerRead)
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n == -1) break
                            totalWritten += n
                            if (totalWritten > MAX_PDF_BYTES) {
                                throw IllegalStateException("This shared deck is larger than 60 MB. Export a smaller PDF to present.")
                            }
                            fos.write(buf, 0, n)
                        }
                    }
                }
            }
        }
    }

    private fun notPublicMessage(provider: RemoteDeckProvider): String = when (provider) {
        RemoteDeckProvider.GOOGLE_SLIDES ->
            "This Google Slides link isn't public yet. Tap Share → General access → 'Anyone with the link', then paste it again."
        RemoteDeckProvider.ONEDRIVE_POWERPOINT ->
            "This OneDrive/PowerPoint link isn't public yet. Tap Share → 'Anyone with the link', then paste it again."
        RemoteDeckProvider.LOCAL_PDF ->
            "That link didn't return a public PDF file. Make sure sharing is set to 'Anyone with the link'."
    }

    private class NotPublicLinkException(message: String) : IllegalStateException(message)

    companion object {
        private const val MAX_PDF_BYTES = 60L * 1024L * 1024L
        private val GOOGLE_SLIDES_ID_REGEX = Regex("docs\\.google\\.com/presentation/d/([A-Za-z0-9_-]{10,})")
        private val GOOGLE_DRIVE_FILE_ID_REGEX = Regex("drive\\.google\\.com/(?:file/d/|open\\?id=|uc\\?.*?id=)([A-Za-z0-9_-]{10,})")

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        internal fun resolveSharedLink(rawInput: String, customTitle: String = ""): Result<ResolvedSharedLink> {
            val trimmed = rawInput.trim().trim('"', '\'')
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Paste a shared Google Slides, PowerPoint, or PDF link first."))
            }
            val withScheme = when {
                trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
                Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(trimmed) ->
                    return Result.failure(IllegalArgumentException("Only http:// and https:// share links are supported."))
                else -> "https://$trimmed"
            }
            val uri = try {
                URI(withScheme)
            } catch (_: Exception) {
                return Result.failure(IllegalArgumentException("That doesn't look like a valid URL."))
            }
            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            if (scheme !in setOf("http", "https") || host.isBlank()) {
                return Result.failure(IllegalArgumentException("Paste a valid http:// or https:// share link."))
            }

            val lower = withScheme.lowercase(Locale.US)
            val slidesId = GOOGLE_SLIDES_ID_REGEX.find(withScheme)?.groupValues?.getOrNull(1)
            if (slidesId != null) {
                val deckKey = "gs_${slidesId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)}"
                return Result.success(
                    ResolvedSharedLink(
                        normalizedUrl = withScheme,
                        provider = RemoteDeckProvider.GOOGLE_SLIDES,
                        title = customTitle.trim().ifBlank { "Google Slides Deck" },
                        deckKey = deckKey,
                        pdfDownloadUrl = "https://docs.google.com/presentation/d/$slidesId/export/pdf",
                        embedUrl = "https://docs.google.com/presentation/d/$slidesId/embed?start=false&loop=false&delayms=5000",
                    ),
                )
            }

            val driveId = GOOGLE_DRIVE_FILE_ID_REGEX.find(withScheme)?.groupValues?.getOrNull(1)
            if (driveId != null) {
                val deckKey = "gd_${driveId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)}"
                return Result.success(
                    ResolvedSharedLink(
                        normalizedUrl = withScheme,
                        provider = RemoteDeckProvider.GOOGLE_SLIDES,
                        title = customTitle.trim().ifBlank { "Shared Slides PDF" },
                        deckKey = deckKey,
                        pdfDownloadUrl = "https://drive.google.com/uc?export=download&id=$driveId",
                        embedUrl = "https://drive.google.com/file/d/$driveId/preview",
                    ),
                )
            }

            val isMicrosoft = isHostMatch(host, "onedrive.live.com") ||
                isHostMatch(host, "1drv.ms") ||
                isHostMatch(host, "sharepoint.com") ||
                isHostMatch(host, "office.com") ||
                isHostMatch(host, "office.live.com") ||
                isHostMatch(host, "powerpoint.office.com") ||
                isHostMatch(host, "powerpoint.cloud.microsoft")
            if (isMicrosoft) {
                val hashKey = UUID.nameUUIDFromBytes(withScheme.toByteArray(Charsets.UTF_8))
                    .toString().replace("-", "").take(12)
                val downloadUrl = appendDownloadParam(withScheme)
                val embedUrl = BoardEmbedHelper.toEmbedUrl(withScheme).ifBlank { withScheme }
                return Result.success(
                    ResolvedSharedLink(
                        normalizedUrl = withScheme,
                        provider = RemoteDeckProvider.ONEDRIVE_POWERPOINT,
                        title = customTitle.trim().ifBlank { "PowerPoint Deck" },
                        deckKey = "ppt_$hashKey",
                        pdfDownloadUrl = downloadUrl,
                        embedUrl = embedUrl,
                    ),
                )
            }

            val hashKey = UUID.nameUUIDFromBytes(withScheme.toByteArray(Charsets.UTF_8))
                .toString().replace("-", "").take(12)
            val pathLower = uri.rawPath.orEmpty().lowercase(Locale.US)
            val isDirectPdf = pathLower.endsWith(".pdf") || lower.contains("format=pdf")
            val fallbackTitle = uri.path.orEmpty()
                .substringAfterLast('/')
                .substringBeforeLast('.')
                .replace(Regex("[._-]+"), " ")
                .trim()
                .replaceFirstChar { it.uppercase() }
                .ifBlank { host.removePrefix("www.") }

            return Result.success(
                ResolvedSharedLink(
                    normalizedUrl = withScheme,
                    provider = RemoteDeckProvider.LOCAL_PDF,
                    title = customTitle.trim().ifBlank { fallbackTitle },
                    deckKey = "lnk_$hashKey",
                    pdfDownloadUrl = if (isDirectPdf) withScheme else null,
                    embedUrl = BoardEmbedHelper.toEmbedUrl(withScheme).ifBlank { withScheme },
                ),
            )
        }

        private fun isHostMatch(host: String, domain: String): Boolean =
            host == domain || host.endsWith(".$domain")

        private fun appendDownloadParam(url: String): String {
            val base = url.substringBefore('#')
            val lower = base.lowercase(Locale.US)
            if (lower.contains("download=1")) return base
            val sep = if (base.contains('?')) "&" else "?"
            return "${base}${sep}download=1"
        }

        fun detectHintLabel(rawInput: String): String? {
            val resolved = resolveSharedLink(rawInput).getOrNull() ?: return null
            return when (resolved.provider) {
                RemoteDeckProvider.GOOGLE_SLIDES -> "Google Slides · PDF + Remote Control"
                RemoteDeckProvider.ONEDRIVE_POWERPOINT -> "PowerPoint / OneDrive · Share Link"
                RemoteDeckProvider.LOCAL_PDF ->
                    if (resolved.pdfDownloadUrl != null) "Direct PDF · Slide-by-Slide Remote" else "Web Presentation Link"
            }
        }
    }
}
