package com.example.util

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Zero-cloud 6-digit numeric pairing code encoder/decoder shared bit-for-bit with
 * netlify-receiver/index.html.
 *
 * Covers:
 * - All 256 192.168.<0..255>.<0..255> LAN subnets (indices 0..255)
 * - 8 common private hotspot/corporate subnets (indices 256..263):
 *   10.0.0, 10.0.1, 10.0.2, 10.0.4, 10.1.0, 172.20.10, 172.16.0, 172.17.0
 * - 14 local server ports: 8080..8093 (default LanCast port 8080 is index 0)
 *
 * Total range: 264 * 256 * 14 = 946,176 (< 1,000,000 -> always 6 digits: "XXX XXX").
 */
object SyncCodeUtils {
    private const val PORT_BASE = 8080
    private const val PORT_SLOTS = 14

    private val EXTRA_PREFIXES = listOf(
        "10.0.0",
        "10.0.1",
        "10.0.2",
        "10.0.4",
        "10.1.0",
        "172.20.10",
        "172.16.0",
        "172.17.0",
    )

    private const val MAX_CODE_EXCLUSIVE = (256 + 8) * 256 * PORT_SLOTS

    data class DecodedEndpoint(
        val ip: String,
        val port: Int,
    )

    fun encodeEndpoint(ip: String, port: Int): String {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return "000 000"
        val a = parts[0].toIntOrNull()?.coerceIn(0, 255) ?: return "000 000"
        val b = parts[1].toIntOrNull()?.coerceIn(0, 255) ?: return "000 000"
        val c = parts[2].toIntOrNull()?.coerceIn(0, 255) ?: return "000 000"
        val d = parts[3].toIntOrNull()?.coerceIn(0, 255) ?: return "000 000"
        val portIdx = (port - PORT_BASE).coerceIn(0, PORT_SLOTS - 1)

        val subnetIdx = if (a == 192 && b == 168) {
            c
        } else {
            val prefix = "$a.$b.$c"
            val extraIdx = EXTRA_PREFIXES.indexOf(prefix)
            if (extraIdx >= 0) 256 + extraIdx else 0
        }

        val value = (subnetIdx * 256 + d) * PORT_SLOTS + portIdx
        val six = String.format(Locale.US, "%06d", value)
        return "${six.substring(0, 3)} ${six.substring(3, 6)}"
    }

    fun decodeEndpoint(rawCode: String): DecodedEndpoint? {
        val digits = rawCode.filter { it.isDigit() }
        if (digits.length != 6) return null
        val value = digits.toIntOrNull() ?: return null
        if (value !in 0 until MAX_CODE_EXCLUSIVE) return null

        val portIdx = value % PORT_SLOTS
        val hostVal = value / PORT_SLOTS
        val d = hostVal % 256
        val subnetIdx = hostVal / 256
        val port = PORT_BASE + portIdx

        val prefix = if (subnetIdx < 256) {
            "192.168.$subnetIdx"
        } else {
            val extra = EXTRA_PREFIXES.getOrNull(subnetIdx - 256) ?: return null
            extra
        }
        return DecodedEndpoint("$prefix.$d", port)
    }

    /** Compresses a WebRTC SDP JSON payload into a copyable token (kept for API compatibility). */
    fun compressSignalPayload(json: String): String {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(json.toByteArray(Charsets.UTF_8)) }
        return "LC1:" + Base64.encodeToString(baos.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun decompressSignalPayload(token: String): String? = runCatching {
        val clean = token.trim().removePrefix("LC1:").removePrefix("lc1:").trim()
        val raw = Base64.decode(clean, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        GZIPInputStream(ByteArrayInputStream(raw)).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()
}
