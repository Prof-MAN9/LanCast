package com.example.slides

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale

/**
 * Microsoft OneDrive + PowerPoint integration using Microsoft Entra ID OAuth 2.0 (PKCE S256)
 * and Microsoft Graph API v1.0.
 */
class OneDrivePowerPointClient(
    private val context: Context,
    private val oauthManager: OAuthPkceManager,
    private val httpClient: OkHttpClient = OAuthPkceManager.defaultOAuthHttpClient(),
) {
    private val appContext = context.applicationContext

    val isConfigured: Boolean
        get() = BuildConfig.ONEDRIVE_CLIENT_ID.isNotBlank()

    fun config(): OAuthProviderConfig = OAuthProviderConfig(
        provider = RemoteDeckProvider.ONEDRIVE_POWERPOINT,
        clientId = BuildConfig.ONEDRIVE_CLIENT_ID,
        authorizeEndpoint = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize",
        tokenEndpoint = "https://login.microsoftonline.com/common/oauth2/v2.0/token",
        redirectUri = REDIRECT_URI,
        scopes = "offline_access Files.Read User.Read",
        expectedPath = "/onedrive",
        extraAuthParams = mapOf("prompt" to "select_account"),
    )

    fun startSignInIntent(): Result<Intent> {
        if (!isConfigured) {
            return Result.failure(
                IllegalStateException("Add ONEDRIVE_CLIENT_ID in AI Studio's Secrets panel to sign in with Microsoft."),
            )
        }
        return oauthManager.startAuthorization(config())
    }

    fun savedAccount(): CloudAccountInfo? {
        val tok = oauthManager.loadTokens(RemoteDeckProvider.ONEDRIVE_POWERPOINT) ?: return null
        return CloudAccountInfo(
            provider = RemoteDeckProvider.ONEDRIVE_POWERPOINT,
            displayName = tok.accountName.ifBlank { "Microsoft Account" },
            email = tok.accountEmail,
            isConnected = true,
        )
    }

    suspend fun handleRedirect(uri: Uri): Result<CloudAccountInfo> {
        val tokenResult = oauthManager.handleRedirectCallback(config(), uri)
        if (tokenResult.isFailure) return Result.failure(tokenResult.exceptionOrNull()!!)
        return fetchAccountProfile()
    }

    fun disconnect() {
        oauthManager.clearTokens(RemoteDeckProvider.ONEDRIVE_POWERPOINT)
    }

    suspend fun fetchAccountProfile(): Result<CloudAccountInfo> = withContext(Dispatchers.IO) {
        val token = oauthManager.getValidAccessToken(config()).getOrElse { return@withContext Result.failure(it) }
        val req = Request.Builder()
            .url("https://graph.microsoft.com/v1.0/me?\$select=displayName,mail,userPrincipalName")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("OneDrive profile error (HTTP ${resp.code}).")
                val json = JSONObject(raw)
                val name = json.optString("displayName").ifBlank { "Microsoft Account" }
                val email = json.optString("mail").ifBlank { json.optString("userPrincipalName") }
                oauthManager.updateAccountProfile(RemoteDeckProvider.ONEDRIVE_POWERPOINT, name, email)
                CloudAccountInfo(
                    provider = RemoteDeckProvider.ONEDRIVE_POWERPOINT,
                    displayName = name,
                    email = email,
                    isConnected = true,
                )
            }
        }
    }

    suspend fun listPresentations(): Result<List<CloudDeckItem>> = withContext(Dispatchers.IO) {
        val token = oauthManager.getValidAccessToken(config()).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val byId = LinkedHashMap<String, CloudDeckItem>()
            val queries = listOf(
                "https://graph.microsoft.com/v1.0/me/drive/root/search(q='.pptx')?\$top=40&\$select=id,name,size,lastModifiedDateTime,webUrl,file",
                "https://graph.microsoft.com/v1.0/me/drive/root/search(q='.ppt')?\$top=20&\$select=id,name,size,lastModifiedDateTime,webUrl,file",
                "https://graph.microsoft.com/v1.0/me/drive/root/search(q='.pdf')?\$top=25&\$select=id,name,size,lastModifiedDateTime,webUrl,file",
            )
            var successfulQueries = 0
            var lastError: String? = null
            for (url in queries) {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .build()
                runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            lastError = "Microsoft Graph returned HTTP ${resp.code}"
                            return@use
                        }
                        successfulQueries++
                        val arr = JSONObject(raw).optJSONArray("value") ?: JSONArray()
                        parseDriveItems(arr, byId)
                    }
                }.onFailure { lastError = it.localizedMessage }
            }
            if (successfulQueries == 0 && byId.isEmpty()) {
                error(lastError ?: "Could not list OneDrive presentations.")
            }
            byId.values.sortedByDescending { it.modifiedTime }
        }
    }

    private fun parseDriveItems(arr: JSONArray, out: MutableMap<String, CloudDeckItem>) {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (!SAFE_ITEM_ID.matches(id)) continue
            val name = item.optString("name")
            val lower = name.lowercase(Locale.US)
            if (!lower.endsWith(".pptx") && !lower.endsWith(".ppt") && !lower.endsWith(".pdf")) continue
            val mime = item.optJSONObject("file")?.optString("mimeType").orEmpty()
            val webUrl = item.optString("webUrl")
            if (webUrl.isNotBlank() && !webUrl.startsWith("https://", ignoreCase = true)) continue
            val title = name.substringBeforeLast('.').ifBlank { name }
            out[id] = CloudDeckItem(
                id = id,
                provider = RemoteDeckProvider.ONEDRIVE_POWERPOINT,
                title = title,
                fileName = name,
                webUrl = webUrl,
                embedUrl = "",
                mimeType = mime,
                modifiedTime = item.optString("lastModifiedDateTime"),
                sizeBytes = item.optLong("size", 0L),
            )
        }
    }

    /**
     * Downloads a OneDrive PowerPoint (converted server-side to PDF by Microsoft Graph)
     * or PDF deck, and renders every slide to a crisp cached PNG for instant remote control.
     * Falls back cleanly to a high-res OneDrive thumbnail if server PDF conversion is unavailable.
     */
    suspend fun syncDeckSlides(
        deck: CloudDeckItem,
        onProgress: (String) -> Unit = {},
    ): Result<List<PresentationSlide>> = withContext(Dispatchers.IO) {
        if (!SAFE_ITEM_ID.matches(deck.id)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid OneDrive item ID."))
        }
        val token = oauthManager.getValidAccessToken(config()).getOrElse { return@withContext Result.failure(it) }
        val encodedId = URLEncoder.encode(deck.id, "UTF-8")
        val contentUrl = if (deck.isPdfFile()) {
            "https://graph.microsoft.com/v1.0/me/drive/items/$encodedId/content"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/items/$encodedId/content?format=pdf"
        }

        val tempPdf = File(appContext.cacheDir, "tmp_${deck.safeCacheKey}.pdf")
        try {
            onProgress("Downloading slides from OneDrive…")
            val pdfDownloadResult = downloadToFile(contentUrl, token, tempPdf)
            if (pdfDownloadResult.isSuccess && tempPdf.length() > 128L) {
                val rendered = SlidePdfRenderer.renderPdfFile(
                    context = appContext,
                    pdfFile = tempPdf,
                    deckKey = deck.safeCacheKey,
                    deckTitle = deck.title,
                    onProgress = { idx, total -> onProgress("Rendering slide $idx of $total…") },
                )
                if (rendered.isSuccess) return@withContext rendered
            }

            // Fallback: fetch OneDrive large preview thumbnail if PDF conversion is blocked by tenant policy
            onProgress("PDF conversion unavailable, loading preview…")
            val thumbResult = fetchSingleThumbnailFallback(encodedId, token, deck)
            if (thumbResult.isSuccess) return@withContext thumbResult

            val reason = pdfDownloadResult.exceptionOrNull()?.localizedMessage
                ?: "Could not convert PowerPoint deck to slides."
            Result.failure(IllegalStateException(reason))
        } finally {
            runCatching { if (tempPdf.exists()) tempPdf.delete() }
        }
    }

    private fun downloadToFile(url: String, token: String, dest: File): Result<Unit> {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("OneDrive download failed (HTTP ${resp.code}).")
                val body = resp.body ?: error("Empty response from OneDrive.")
                FileOutputStream(dest).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_PDF_BYTES) error("Presentation file exceeds 80 MB limit.")
                            out.write(buf, 0, read)
                        }
                    }
                }
            }
        }
    }

    private fun fetchSingleThumbnailFallback(
        encodedId: String,
        token: String,
        deck: CloudDeckItem,
    ): Result<List<PresentationSlide>> = runCatching {
        val metaReq = Request.Builder()
            .url("https://graph.microsoft.com/v1.0/me/drive/items/$encodedId/thumbnails/0/large")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        val thumbUrl = httpClient.newCall(metaReq).execute().use { resp ->
            if (!resp.isSuccessful) error("OneDrive thumbnail unavailable (HTTP ${resp.code}).")
            JSONObject(resp.body?.string().orEmpty()).optString("url")
        }
        require(thumbUrl.startsWith("https://", ignoreCase = true)) { "Invalid thumbnail URL." }

        val outDir = SlidePdfRenderer.deckDir(appContext, deck.safeCacheKey)
        outDir.listFiles()?.forEach { it.delete() }
        val outFile = File(outDir, "slide_0.png")

        val imgReq = Request.Builder().url(thumbUrl).build()
        httpClient.newCall(imgReq).execute().use { resp ->
            if (!resp.isSuccessful) error("Thumbnail download failed (HTTP ${resp.code}).")
            FileOutputStream(outFile).use { out ->
                resp.body?.byteStream()?.copyTo(out) ?: error("Empty thumbnail body.")
            }
        }
        listOf(
            PresentationSlide(
                index = 0,
                title = "${deck.title} · Preview",
                imageFileName = "slide_0.png",
                absoluteImagePath = outFile.absolutePath,
                speakerNotes = "OneDrive server PDF conversion was unavailable; open the web view for full animations.",
            ),
        )
    }

    companion object {
        const val REDIRECT_URI = "lancast://oauth/onedrive"
        private const val MAX_PDF_BYTES = 80L * 1024L * 1024L
        private val SAFE_ITEM_ID = Regex("^[a-zA-Z0-9!._-]{1,128}$")
    }
}
