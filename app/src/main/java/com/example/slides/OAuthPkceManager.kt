package com.example.slides

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * In-process callback bus routed from MainActivity's browsable VIEW intent filter
 * for `lancast://oauth/onedrive` and `lancast://oauth/google`.
 */
object OAuthCallbackBus {
    private val _callbacks = MutableSharedFlow<Uri>(extraBufferCapacity = 4)
    val callbacks: SharedFlow<Uri> = _callbacks.asSharedFlow()

    fun isValidOAuthRedirect(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals("lancast", ignoreCase = true) &&
            uri.host.equals("oauth", ignoreCase = true) &&
            (uri.path == "/onedrive" || uri.path == "/google")
    }

    fun deliver(uri: Uri): Boolean {
        if (!isValidOAuthRedirect(uri)) return false
        return _callbacks.tryEmit(uri)
    }
}

data class OAuthProviderConfig(
    val provider: RemoteDeckProvider,
    val clientId: String,
    val authorizeEndpoint: String,
    val tokenEndpoint: String,
    val redirectUri: String,
    val scopes: String,
    val expectedPath: String,
    val extraAuthParams: Map<String, String> = emptyMap(),
)

data class StoredOAuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
    val accountName: String,
    val accountEmail: String,
) {
    fun isExpired(skewMs: Long = 60_000L): Boolean =
        System.currentTimeMillis() + skewMs >= expiresAtEpochMs
}

private data class PendingPkceSession(
    val provider: RemoteDeckProvider,
    val state: String,
    val codeVerifier: String,
    val createdAtMs: Long,
)

/**
 * Handles OAuth 2.0 Authorization Code flow with PKCE (S256), CSRF state verification,
 * refresh-token rotation, and Android Keystore AES-256-GCM encrypted token storage.
 * Raw tokens are never logged, never written to Firestore, and never exposed to receivers.
 */
class OAuthPkceManager(
    context: Context,
    private val httpClient: OkHttpClient = defaultOAuthHttpClient(),
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val pendingSessions = ConcurrentHashMap<RemoteDeckProvider, PendingPkceSession>()
    private val secureRandom = SecureRandom()

    fun startAuthorization(config: OAuthProviderConfig): Result<Intent> {
        val cleanClientId = config.clientId.trim()
        if (cleanClientId.isEmpty()) {
            return Result.failure(IllegalStateException("OAuth client ID is not configured."))
        }
        val verifierBytes = ByteArray(48).also { secureRandom.nextBytes(it) }
        val codeVerifier = base64UrlNoPad(verifierBytes)
        val challengeBytes = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val codeChallenge = base64UrlNoPad(challengeBytes)
        val stateBytes = ByteArray(24).also { secureRandom.nextBytes(it) }
        val state = base64UrlNoPad(stateBytes)

        pendingSessions[config.provider] = PendingPkceSession(
            provider = config.provider,
            state = state,
            codeVerifier = codeVerifier,
            createdAtMs = System.currentTimeMillis(),
        )

        val uriBuilder = Uri.parse(config.authorizeEndpoint).buildUpon()
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", config.redirectUri)
            .appendQueryParameter("scope", config.scopes)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
        config.extraAuthParams.forEach { (k, v) -> uriBuilder.appendQueryParameter(k, v) }

        val intent = Intent(Intent.ACTION_VIEW, uriBuilder.build()).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Result.success(intent)
    }

    suspend fun handleRedirectCallback(
        config: OAuthProviderConfig,
        uri: Uri,
    ): Result<StoredOAuthTokens> = withContext(Dispatchers.IO) {
        if (!uri.scheme.equals("lancast", ignoreCase = true) ||
            !uri.host.equals("oauth", ignoreCase = true) ||
            uri.path != config.expectedPath
        ) {
            return@withContext Result.failure(IllegalArgumentException("Unexpected OAuth redirect URI."))
        }

        val session = pendingSessions.remove(config.provider)
            ?: return@withContext Result.failure(IllegalStateException("No active sign-in session. Please try again."))

        if (System.currentTimeMillis() - session.createdAtMs > MAX_SESSION_AGE_MS) {
            return@withContext Result.failure(IllegalStateException("Sign-in session expired. Please try again."))
        }

        val returnedState = uri.getQueryParameter("state").orEmpty()
        val stateMatches = returnedState.isNotEmpty() && MessageDigest.isEqual(
            session.state.toByteArray(Charsets.UTF_8),
            returnedState.toByteArray(Charsets.UTF_8),
        )
        if (!stateMatches) {
            return@withContext Result.failure(SecurityException("OAuth state validation failed."))
        }

        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            val desc = uri.getQueryParameter("error_description").orEmpty().take(180)
            return@withContext Result.failure(
                IllegalStateException(if (desc.isNotBlank()) desc else "Sign-in cancelled or denied ($error)."),
            )
        }

        val code = uri.getQueryParameter("code").orEmpty()
        if (code.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Authorization code was missing."))
        }

        val body = FormBody.Builder()
            .add("client_id", config.clientId.trim())
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", config.redirectUri)
            .add("code_verifier", session.codeVerifier)
            .build()

        exchangeToken(config, body, previousRefreshToken = "")
    }

    suspend fun getValidAccessToken(config: OAuthProviderConfig): Result<String> = withContext(Dispatchers.IO) {
        val current = loadTokens(config.provider)
            ?: return@withContext Result.failure(IllegalStateException("Not connected to ${config.provider.label}."))
        if (!current.isExpired() && current.accessToken.isNotBlank()) {
            return@withContext Result.success(current.accessToken)
        }
        if (current.refreshToken.isBlank() || config.clientId.isBlank()) {
            clearTokens(config.provider)
            return@withContext Result.failure(IllegalStateException("${config.provider.label} session expired. Please reconnect."))
        }
        val body = FormBody.Builder()
            .add("client_id", config.clientId.trim())
            .add("grant_type", "refresh_token")
            .add("refresh_token", current.refreshToken)
            .add("scope", config.scopes)
            .build()

        exchangeToken(config, body, previousRefreshToken = current.refreshToken)
            .map { refreshed ->
                saveTokens(
                    config.provider,
                    refreshed.copy(
                        accountName = refreshed.accountName.ifBlank { current.accountName },
                        accountEmail = refreshed.accountEmail.ifBlank { current.accountEmail },
                    ),
                )
                refreshed.accessToken
            }
            .onFailure {
                clearTokens(config.provider)
            }
    }

    private fun exchangeToken(
        config: OAuthProviderConfig,
        body: FormBody,
        previousRefreshToken: String,
    ): Result<StoredOAuthTokens> {
        val request = Request.Builder()
            .url(config.tokenEndpoint)
            .post(body)
            .header("Accept", "application/json")
            .build()
        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (!response.isSuccessful) {
                    val errDesc = json.optString("error_description")
                        .ifBlank { json.optString("error") }
                        .ifBlank { "HTTP ${response.code}" }
                        .take(180)
                    error("Token exchange failed: $errDesc")
                }
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) {
                    error("Provider did not return an access token.")
                }
                val refreshToken = json.optString("refresh_token").ifBlank { previousRefreshToken }
                val expiresInSec = json.optLong("expires_in", 3600L).coerceIn(60L, 86_400L * 30L)
                val tokens = StoredOAuthTokens(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochMs = System.currentTimeMillis() + expiresInSec * 1000L,
                    accountName = "",
                    accountEmail = "",
                )
                saveTokens(config.provider, tokens)
                tokens
            }
        }
    }

    fun updateAccountProfile(provider: RemoteDeckProvider, displayName: String, email: String) {
        val existing = loadTokens(provider) ?: return
        saveTokens(
            provider,
            existing.copy(
                accountName = displayName.trim().take(100),
                accountEmail = email.trim().take(254),
            ),
        )
    }

    fun loadTokens(provider: RemoteDeckProvider): StoredOAuthTokens? {
        val encrypted = prefs.getString(prefKey(provider), null) ?: return null
        return runCatching {
            val plaintext = decrypt(encrypted)
            val json = JSONObject(plaintext)
            val access = json.optString("a")
            if (access.isBlank()) return@runCatching null
            StoredOAuthTokens(
                accessToken = access,
                refreshToken = json.optString("r"),
                expiresAtEpochMs = json.optLong("e", 0L),
                accountName = json.optString("n"),
                accountEmail = json.optString("m"),
            )
        }.getOrNull()
    }

    fun saveTokens(provider: RemoteDeckProvider, tokens: StoredOAuthTokens) {
        runCatching {
            val json = JSONObject()
                .put("a", tokens.accessToken)
                .put("r", tokens.refreshToken)
                .put("e", tokens.expiresAtEpochMs)
                .put("n", tokens.accountName)
                .put("m", tokens.accountEmail)
                .toString()
            val encrypted = encrypt(json)
            prefs.edit().putString(prefKey(provider), encrypted).apply()
        }
    }

    fun clearTokens(provider: RemoteDeckProvider) {
        pendingSessions.remove(provider)
        prefs.edit().remove(prefKey(provider)).apply()
    }

    private fun prefKey(provider: RemoteDeckProvider): String = "tok_${provider.name}"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_LEN) { "Invalid ciphertext" }
        val iv = combined.copyOfRange(0, GCM_IV_LEN)
        val ciphertext = combined.copyOfRange(GCM_IV_LEN, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun base64UrlNoPad(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    companion object {
        private const val PREFS_NAME = "lancast_oauth_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "lancast_oauth_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LEN = 12
        private const val GCM_TAG_BITS = 128
        private const val MAX_SESSION_AGE_MS = 10 * 60 * 1000L

        fun defaultOAuthHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
