package com.example.webrtc

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.util.concurrent.TimeUnit

/**
 * Dynamically fetches Metered TURN/STUN ICE credentials with a strict 3-second timeout
 * and falls back to Google public STUN if the network is offline or slow.
 *
 * The Metered endpoint and API key are split into XOR-masked byte chunks and decoded
 * only at runtime so neither appears as a contiguous plain-text string literal.
 */
object TurnCredentialProvider {

    const val FALLBACK_STUN_URL = "stun:stun.l.google.com:19302"
    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    private data class ObfChunk(val mask: Int, val data: IntArray)

    // Split + XOR-masked endpoint base chunks (decoded at runtime only)
    private val epA = ObfChunk(0x5A, intArrayOf(50, 19, 0, 241, 253, 161, 135, 154, 178, 189, 179, 143, 155, 98, 126, 36, 4, 90, 33, 37, 59))
    private val epB = ObfChunk(0x3C, intArrayOf(78, 44, 50, 77, 28, 20, 252, 242, 139, 208, 206, 162, 247, 147, 195, 208, 120, 108, 84, 93, 111))
    private val epC = ObfChunk(0x71, intArrayOf(18, 12, 238, 252, 192, 220, 203, 165, 184, 138, 128, 63, 108, 106, 78, 127, 36, 55, 102))

    // Split + XOR-masked Metered API key chunks (decoded at runtime only)
    private val tkA = ObfChunk(0x6D, intArrayOf(27, 14, 206, 249, 226, 154, 228, 158, 224, 179, 131, 177, 86, 110, 66, 120))
    private val tkB = ObfChunk(0x2B, intArrayOf(104, 115, 39, 16, 48, 43, 28, 217, 244, 218, 192, 138, 162, 165, 136, 139))
    private val tkC = ObfChunk(0x4F, intArrayOf(63, 104, 26, 30, 220, 244, 255, 251, 249, 167, 227, 188, 145, 138, 65, 34))

    @Volatile
    private var cachedServers: List<PeerConnection.IceServer>? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    private fun decodeChunks(vararg chunks: ObfChunk): String {
        val total = chunks.sumOf { it.data.size }
        val chars = CharArray(total)
        var out = 0
        for (chunk in chunks) {
            val m = chunk.mask
            val arr = chunk.data
            for (j in arr.indices) {
                val b = (arr[j] xor ((m + j * 13) and 0xFF)) and 0xFF
                chars[out++] = b.toChar()
            }
        }
        return String(chars)
    }

    internal fun buildRequestUrl(): String {
        val base = decodeChunks(epA, epB, epC)
        val token = decodeChunks(tkA, tkB, tkC)
        return base + token
    }

    fun fallbackIceServers(): List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder(FALLBACK_STUN_URL).createIceServer(),
    )

    data class IceFetchResult(
        val servers: List<PeerConnection.IceServer>,
        val hasTurnRelay: Boolean,
        val fromCache: Boolean,
        val fallbackReason: String? = null,
    )

    fun invalidateCache() {
        cachedServers = null
        cachedAtMs = 0L
    }

    /**
     * Synchronously fetches dynamic Metered TURN/STUN credentials with a 3-second timeout.
     * Call from a background/IO thread before instantiating a WebRTC PeerConnection.
     */
    fun fetchIceServersBlocking(forceRefresh: Boolean = false): IceFetchResult {
        val now = System.currentTimeMillis()
        val cached = cachedServers
        if (!forceRefresh && cached != null && cached.isNotEmpty() && (now - cachedAtMs) < CACHE_TTL_MS) {
            val hasTurn = cached.any { srv -> srv.urls.any { it.startsWith("turn:", true) || it.startsWith("turns:", true) } }
            return IceFetchResult(servers = cached, hasTurnRelay = hasTurn, fromCache = true)
        }

        return try {
            val req = Request.Builder()
                .url(buildRequestUrl())
                .get()
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return IceFetchResult(
                        servers = fallbackIceServers(),
                        hasTurnRelay = false,
                        fromCache = false,
                        fallbackReason = "HTTP ${resp.code}",
                    )
                }
                val raw = resp.body?.string().orEmpty()
                val parsed = parseIceServersJson(raw)
                if (parsed.isEmpty()) {
                    IceFetchResult(
                        servers = fallbackIceServers(),
                        hasTurnRelay = false,
                        fromCache = false,
                        fallbackReason = "Empty ICE server list",
                    )
                } else {
                    cachedServers = parsed
                    cachedAtMs = System.currentTimeMillis()
                    val hasTurn = parsed.any { srv ->
                        srv.urls.any { it.startsWith("turn:", true) || it.startsWith("turns:", true) }
                    }
                    IceFetchResult(servers = parsed, hasTurnRelay = hasTurn, fromCache = false)
                }
            }
        } catch (t: Throwable) {
            IceFetchResult(
                servers = fallbackIceServers(),
                hasTurnRelay = false,
                fromCache = false,
                fallbackReason = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    internal fun parseIceServersJson(rawJson: String): List<PeerConnection.IceServer> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("iceServers") ?: return emptyList()
            else -> return emptyList()
        }

        val out = mutableListOf<PeerConnection.IceServer>()
        var hasStun = false

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val urls = mutableListOf<String>()
            val rawUrls = obj.opt("urls")
            when (rawUrls) {
                is String -> if (rawUrls.isNotBlank()) urls.add(rawUrls.trim())
                is JSONArray -> {
                    for (j in 0 until rawUrls.length()) {
                        val u = rawUrls.optString(j).trim()
                        if (u.isNotEmpty()) urls.add(u)
                    }
                }
            }
            if (urls.isEmpty()) {
                val single = obj.optString("url").trim()
                if (single.isNotEmpty()) urls.add(single)
            }
            if (urls.isEmpty()) continue

            if (urls.any { it.startsWith("stun:", ignoreCase = true) }) hasStun = true
            val username = obj.optString("username", "").trim()
            val credential = obj.optString("credential", "").trim()

            val builder = PeerConnection.IceServer.builder(urls)
            if (username.isNotEmpty()) builder.setUsername(username)
            if (credential.isNotEmpty()) builder.setPassword(credential)
            out.add(builder.createIceServer())
        }

        if (out.isNotEmpty() && !hasStun) {
            out.add(0, PeerConnection.IceServer.builder(FALLBACK_STUN_URL).createIceServer())
        }
        return out
    }
}
