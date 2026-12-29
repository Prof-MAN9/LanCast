package com.example.util

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Zero-cloud pairing code encoder/decoder shared bit-for-bit with netlify-receiver/index.html.
 *
 * Format: 50 bits encoded as 10 Crockford Base32 characters (`XXXXX-XXXXX`):
 *  - Bits 49..18 (32 bits): IPv4 address (big-endian octets)
 *  - Bits 17..2  (16 bits): TCP port (0..65535)
 *  - Bits  1..0  ( 2 bits): lightweight checksum ((a + b + c + d + (port & 0xFF) + (port shr 8)) and 0x03)
 */
object SyncCodeUtils {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    data class DecodedEndpoint(
        val ip: String,
        val port: Int,
    )

    fun encodeEndpoint(ip: String, port: Int): String {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return "00000-00000"
        val a = parts[0].toIntOrNull()?.coerceIn(0, 255) ?: return "00000-00000"
        val b = parts[1].toIntOrNull()?.coerceIn(0, 255) ?: return "00000-00000"
        val c = parts[2].toIntOrNull()?.coerceIn(0, 255) ?: return "00000-00000"
        val d = parts[3].toIntOrNull()?.coerceIn(0, 255) ?: return "00000-00000"
        val p = port.coerceIn(1, 65535)

        val ipBits = ((a.toLong() shl 24) or (b.toLong() shl 16) or (c.toLong() shl 8) or d.toLong()) and 0xFFFFFFFFL
        val checksum = (a + b + c + d + (p and 0xFF) + ((p shr 8) and 0xFF)) and 0x03
        val packed = (ipBits shl 18) or (p.toLong() shl 2) or checksum.toLong()

        val chars = CharArray(10)
        var v = packed
        for (i in 9 downTo 0) {
            chars[i] = ALPHABET[(v and 0x1FL).toInt()]
            v = v ushr 5
        }
        return "${String(chars, 0, 5)}-${String(chars, 5, 5)}"
    }

    fun decodeEndpoint(rawCode: String): DecodedEndpoint? {
        val clean = rawCode.uppercase()
            .replace("-", "")
            .replace(" ", "")
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1')
        if (clean.length != 10) return null

        var packed = 0L
        for (ch in clean) {
            val idx = ALPHABET.indexOf(ch)
            if (idx < 0) return null
            packed = (packed shl 5) or idx.toLong()
        }
        val checksum = (packed and 0x03L).toInt()
        val port = ((packed ushr 2) and 0xFFFFL).toInt()
        val ipBits = (packed ushr 18) and 0xFFFFFFFFL

        val a = ((ipBits ushr 24) and 0xFFL).toInt()
        val b = ((ipBits ushr 16) and 0xFFL).toInt()
        val c = ((ipBits ushr 8) and 0xFFL).toInt()
        val d = (ipBits and 0xFFL).toInt()

        val expected = (a + b + c + d + (port and 0xFF) + ((port shr 8) and 0xFF)) and 0x03
        if (checksum != expected || port !in 1..65535) return null
        return DecodedEndpoint("$a.$b.$c.$d", port)
    }

    /** Compresses a WebRTC SDP JSON payload into a copyable token for Netlify offline pairing. */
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
