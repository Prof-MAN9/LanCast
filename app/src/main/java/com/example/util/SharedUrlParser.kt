package com.example.util

/**
 * Extracts a clean HTTP(S) media or webpage URL from arbitrary shared text
 * (e.g., YouTube/Reddit/TikTok/browser share sheets that prepend video titles or captions).
 */
object SharedUrlParser {

    private val urlRegex = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)
    private val trailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')

    fun extractFirstHttpUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = urlRegex.find(rawText.trim()) ?: return null
        var candidate = match.value.trim()
        while (candidate.isNotEmpty() && candidate.last() in trailingPunctuation) {
            // Preserve balanced closing parenthesis when the URL itself contains '(' (e.g., Wikipedia links)
            if (candidate.last() == ')' && candidate.count { it == '(' } >= candidate.count { it == ')' }) {
                break
            }
            candidate = candidate.dropLast(1)
        }
        return candidate.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }?.takeIf { it.length > 10 }
    }
}
