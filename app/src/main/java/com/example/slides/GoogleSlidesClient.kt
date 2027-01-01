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

/**
 * Google Slides & Google Drive integration using Google OAuth 2.0 (PKCE S256),
 * Drive API v3 for listing presentations, and Slides API v1 for speaker notes,
 * slide object IDs, and high-res slide thumbnails.
 */
class GoogleSlidesClient(
    private val context: Context,
    private val oauthManager: OAuthPkceManager,
    private val httpClient: OkHttpClient = OAuthPkceManager.defaultOAuthHttpClient(),
) {
    private val appContext = context.applicationContext

    val isConfigured: Boolean
        get() = BuildConfig.GOOGLE_SLIDES_CLIENT_ID.isNotBlank()

    fun config(): OAuthProviderConfig = OAuthProviderConfig(
        provider = RemoteDeckProvider.GOOGLE_SLIDES,
        clientId = BuildConfig.GOOGLE_SLIDES_CLIENT_ID,
        authorizeEndpoint = "https://accounts.google.com/o/oauth2/v2/auth",
        tokenEndpoint = "https://oauth2.googleapis.com/token",
        redirectUri = REDIRECT_URI,
        scopes = "openid email profile https://www.googleapis.com/auth/drive.readonly https://www.googleapis.com/auth/presentations.readonly",
        expectedPath = "/google",
        extraAuthParams = mapOf(
            "access_type" to "offline",
            "prompt" to "consent select_account",
        ),
    )

    fun startSignInIntent(): Result<Intent> {
        if (!isConfigured) {
            return Result.failure(
                IllegalStateException("Add GOOGLE_SLIDES_CLIENT_ID in AI Studio's Secrets panel to connect Google Slides."),
            )
        }
        return oauthManager.startAuthorization(config())
    }

    fun savedAccount(): CloudAccountInfo? {
        val tok = oauthManager.loadTokens(RemoteDeckProvider.GOOGLE_SLIDES) ?: return null
        return CloudAccountInfo(
            provider = RemoteDeckProvider.GOOGLE_SLIDES,
            displayName = tok.accountName.ifBlank { "Google Account" },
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
        oauthManager.clearTokens(RemoteDeckProvider.GOOGLE_SLIDES)
    }

    suspend fun fetchAccountProfile(): Result<CloudAccountInfo> = withContext(Dispatchers.IO) {
        val token = oauthManager.getValidAccessToken(config()).getOrElse { return@withContext Result.failure(it) }
        val req = Request.Builder()
            .url("https://www.googleapis.com/oauth2/v3/userinfo")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Google profile error (HTTP ${resp.code}).")
                val json = JSONObject(raw)
                val name = json.optString("name").ifBlank { "Google Account" }
                val email = json.optString("email")
                oauthManager.updateAccountProfile(RemoteDeckProvider.GOOGLE_SLIDES, name, email)
                CloudAccountInfo(
                    provider = RemoteDeckProvider.GOOGLE_SLIDES,
                    displayName = name,
                    email = email,
                    isConnected = true,
                )
            }
        }
    }

    suspend fun listPresentations(): Result<List<CloudDeckItem>> = withContext(Dispatchers.IO) {
        val token = oauthManager.getValidAccessToken(config()).getOrElse { return@withContext Result.failure(it) }
        val query = URLEncoder.encode(
            "mimeType='application/vnd.google-apps.presentation' and trashed=false",
            "UTF-8",
        )
        val fields = URLEncoder.encode("files(id,name,modifiedTime,webViewLink)", "UTF-8")
        val orderBy = URLEncoder.encode("modifiedTime desc", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$query&fields=$fields&orderBy=$orderBy&pageSize=50"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Google Drive error (HTTP ${resp.code}).")
                val arr = JSONObject(raw).optJSONArray("files") ?: JSONArray()
                val items = mutableListOf<CloudDeckItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (!SAFE_PRES_ID.matches(id)) continue
                    val title = obj.optString("name").ifBlank { "Untitled Presentation" }
                    val webView = obj.optString("webViewLink")
                        .ifBlank { "https://docs.google.com/presentation/d/$id/edit" }
                    val embed = "https://docs.google.com/presentation/d/$id/embed?start=false&loop=false&delayms=3000"
                    items.add(
                        CloudDeckItem(
                            id = id,
                            provider = RemoteDeckProvider.GOOGLE_SLIDES,
                            title = title,
                            webUrl = webView,
                            embedUrl = embed,
                            mimeType = "application/vnd.google-apps.presentation",
                            modifiedTime = obj.optString("modifiedTime"),
                            fileName = title,
                        ),
                    )
                }
                items
            }
        }
    }

    /**
     * Fetches slide object IDs + real speaker notes via Slides API v1, then downloads
     * each slide's high-resolution thumbnail PNG into `cacheDir/slides/{deckKey}/`.
     */
    suspend fun syncDeckSlides(
        deck: CloudDeckItem,
        onProgress: (String) -> Unit = {},
    ): Result<List<PresentationSlide>> = withContext(Dispatchers.IO) {
        if (!SAFE_PRES_ID.matches(deck.id)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid Google Slides presentation ID."))
        }
        val token = oauthManager.getValidAccessToken(config()).getOrElse { return@withContext Result.failure(it) }
        val encodedId = URLEncoder.encode(deck.id, "UTF-8")

        runCatching {
            onProgress("Fetching slide list & speaker notes…")
            val metaReq = Request.Builder()
                .url("https://slides.googleapis.com/v1/presentations/$encodedId")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()
            val presJson = httpClient.newCall(metaReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Google Slides API error (HTTP ${resp.code}).")
                JSONObject(raw)
            }

            val slidesArray = presJson.optJSONArray("slides") ?: JSONArray()
            val total = slidesArray.length().coerceAtMost(MAX_SLIDES)
            require(total > 0) { "This Google Slides presentation has no slides." }

            val outDir = SlidePdfRenderer.deckDir(appContext, deck.safeCacheKey)
            outDir.listFiles()?.forEach { it.delete() }

            val resultSlides = mutableListOf<PresentationSlide>()
            for (i in 0 until total) {
                val slideObj = slidesArray.optJSONObject(i) ?: continue
                val objectId = slideObj.optString("objectId")
                if (!SAFE_OBJECT_ID.matches(objectId)) continue
                val notes = extractSpeakerNotes(slideObj)
                onProgress("Syncing slide ${i + 1} of $total…")

                val encodedObjId = URLEncoder.encode(objectId, "UTF-8")
                val thumbMetaReq = Request.Builder()
                    .url(
                        "https://slides.googleapis.com/v1/presentations/$encodedId/pages/$encodedObjId/thumbnail" +
                            "?thumbnailProperties.thumbnailSize=LARGE&thumbnailProperties.mimeType=PNG",
                    )
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .build()

                val contentUrl = httpClient.newCall(thumbMetaReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Slide ${i + 1} thumbnail error (HTTP ${resp.code}).")
                    JSONObject(raw).optString("contentUrl")
                }
                require(contentUrl.startsWith("https://", ignoreCase = true)) {
                    "Unexpected thumbnail URL scheme."
                }

                val fileName = "slide_$i.png"
                val outFile = File(outDir, fileName)
                val imgReq = Request.Builder().url(contentUrl).build()
                httpClient.newCall(imgReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("Failed to download slide ${i + 1} image.")
                    FileOutputStream(outFile).use { out ->
                        resp.body?.byteStream()?.use { input ->
                            val buf = ByteArray(16 * 1024)
                            var bytesRead = 0L
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                bytesRead += r
                                if (bytesRead > MAX_SLIDE_IMAGE_BYTES) error("Slide image exceeds size limit.")
                                out.write(buf, 0, r)
                            }
                        } ?: error("Empty image stream for slide ${i + 1}.")
                    }
                }

                resultSlides.add(
                    PresentationSlide(
                        index = i,
                        title = "${deck.title} · Slide ${i + 1}",
                        imageFileName = fileName,
                        absoluteImagePath = outFile.absolutePath,
                        speakerNotes = notes,
                        remoteObjectId = objectId,
                    ),
                )
            }
            require(resultSlides.isNotEmpty()) { "Could not load any slides from Google Slides." }
            resultSlides
        }
    }

    private fun extractSpeakerNotes(slideObj: JSONObject): String {
        val notesPage = slideObj.optJSONObject("slideProperties")
            ?.optJSONObject("notesPage") ?: return ""
        val notesObjId = notesPage.optJSONObject("notesProperties")
            ?.optString("speakerNotesObjectId").orEmpty()
        if (notesObjId.isBlank()) return ""
        val elements = notesPage.optJSONArray("pageElements") ?: return ""
        for (j in 0 until elements.length()) {
            val el = elements.optJSONObject(j) ?: continue
            if (el.optString("objectId") != notesObjId) continue
            val textEls = el.optJSONObject("shape")
                ?.optJSONObject("text")
                ?.optJSONArray("textElements") ?: return ""
            val sb = StringBuilder()
            for (k in 0 until textEls.length()) {
                val run = textEls.optJSONObject(k)?.optJSONObject("textRun") ?: continue
                sb.append(run.optString("content"))
            }
            return sb.toString().trim().take(2000)
        }
        return ""
    }

    companion object {
        const val REDIRECT_URI = "lancast://oauth/google"
        private const val MAX_SLIDES = 120
        private const val MAX_SLIDE_IMAGE_BYTES = 15L * 1024L * 1024L
        private val SAFE_PRES_ID = Regex("^[a-zA-Z0-9_-]{8,128}$")
        private val SAFE_OBJECT_ID = Regex("^[a-zA-Z0-9_.:-]{1,128}$")
    }
}
