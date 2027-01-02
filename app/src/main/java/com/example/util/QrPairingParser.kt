package com.example.util

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URI

sealed class QrPairingResult {
    data class Valid(val code: String, val hostUrl: String? = null) : QrPairingResult()
    data class Invalid(val reason: String) : QrPairingResult()
}

object QrPairingParser {

    private val SIX_DIGIT_CODE = Regex("""^\d{6}$""")

    /**
     * Accepts only genuine LanCast pairing QR payloads:
     * - `lancast://pair?code=123456` (optionally `&url=http://...`)
     * - `http(s)://...` URLs containing a `code=123456` query parameter or `#pair=123456` / `#code=123456`
     * Rejects plain text, random URLs, javascript: URIs, or malformed codes.
     */
    fun parse(raw: String): QrPairingResult {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > 512) {
            return QrPairingResult.Invalid("Not a LanCast pairing code.")
        }
        if (clean.startsWith("javascript:", ignoreCase = true) ||
            clean.startsWith("data:", ignoreCase = true) ||
            clean.startsWith("file:", ignoreCase = true)
        ) {
            return QrPairingResult.Invalid("Unsupported QR link type.")
        }

        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return QrPairingResult.Invalid("That QR code isn't a valid LanCast link.")

        val scheme = uri.scheme?.lowercase()
        return when (scheme) {
            "lancast" -> {
                val host = uri.host?.lowercase()
                if (host != "pair") {
                    return QrPairingResult.Invalid("This QR code is not a LanCast pairing code.")
                }
                val params = parseQueryParams(uri.rawQuery)
                val code = params["code"]?.trim().orEmpty()
                if (!SIX_DIGIT_CODE.matches(code)) {
                    return QrPairingResult.Invalid("Pairing code must be 6 digits.")
                }
                val optUrl = params["url"]?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                QrPairingResult.Valid(code = code, hostUrl = optUrl)
            }
            "http", "https" -> {
                val params = parseQueryParams(uri.rawQuery)
                val fragParams = parseQueryParams(uri.rawFragment)
                val code = (params["code"] ?: fragParams["code"] ?: fragParams["pair"]).orEmpty().trim()
                if (!SIX_DIGIT_CODE.matches(code)) {
                    return QrPairingResult.Invalid("That link doesn't contain a 6-digit LanCast pairing code.")
                }
                val base = "${uri.scheme}://${uri.authority}"
                QrPairingResult.Valid(code = code, hostUrl = base)
            }
            else -> QrPairingResult.Invalid("Only LanCast pairing QR codes are supported.")
        }
    }

    fun buildPairingUri(syncCode: String, hostBaseUrl: String? = null): String {
        val code = syncCode.filter { it.isDigit() }.take(6)
        return if (!hostBaseUrl.isNullOrBlank()) {
            val encoded = java.net.URLEncoder.encode(hostBaseUrl, "UTF-8")
            "lancast://pair?code=$code&url=$encoded"
        } else {
            "lancast://pair?code=$code"
        }
    }

    fun generateQrSvg(content: String, sizePx: Int = 220): String {
        val safeContent = content.trim().ifEmpty { "lancast://pair" }
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
        )
        val matrix = QRCodeWriter().encode(safeContent, BarcodeFormat.QR_CODE, 1, 1, hints)
        val w = matrix.width
        val h = matrix.height
        val sb = StringBuilder()
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $w $h" width="$sizePx" height="$sizePx" shape-rendering="crispEdges">""")
        sb.append("""<rect width="$w" height="$h" fill="#FFFFFF"/>""")
        sb.append("""<path fill="#111111" d="""")
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (matrix.get(x, y)) {
                    sb.append("M$x,${y}h1v1h-1z")
                }
            }
        }
        sb.append(""""/></svg>""")
        return sb.toString()
    }

    private fun parseQueryParams(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        raw.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { java.net.URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault(pair.substring(0, eq))
                val v = runCatching { java.net.URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault(pair.substring(eq + 1))
                out[k.lowercase()] = v
            }
        }
        return out
    }
}
