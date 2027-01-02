package com.example.util

import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.model.CastMediaKind

sealed class ParsedSharePayload {
    data class SharedText(val text: String) : ParsedSharePayload()
    data class SharedMedia(val uris: List<Uri>, val kind: CastMediaKind?) : ParsedSharePayload()
    data object Empty : ParsedSharePayload()
}

object ShareIntentParser {

    fun classifyMimeType(mimeType: String?): CastMediaKind? {
        val m = mimeType?.trim()?.lowercase().orEmpty()
        return when {
            m.startsWith("image/") -> CastMediaKind.IMAGE
            m.startsWith("video/") -> CastMediaKind.VIDEO
            m.startsWith("audio/") -> CastMediaKind.AUDIO
            m == "application/pdf" -> CastMediaKind.PDF
            else -> null
        }
    }

    fun parse(intent: Intent?): ParsedSharePayload {
        if (intent == null) return ParsedSharePayload.Empty
        val action = intent.action ?: return ParsedSharePayload.Empty
        val mime = intent.type?.trim()?.lowercase().orEmpty()

        return when (action) {
            Intent.ACTION_SEND -> {
                if (mime.startsWith("text/")) {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                    if (text.isNotEmpty()) ParsedSharePayload.SharedText(text) else ParsedSharePayload.Empty
                } else {
                    val streamUri = readSingleStreamUri(intent)
                    if (streamUri != null) {
                        ParsedSharePayload.SharedMedia(
                            uris = listOf(streamUri),
                            kind = classifyMimeType(mime),
                        )
                    } else {
                        val fallbackText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                        if (fallbackText.isNotEmpty()) ParsedSharePayload.SharedText(fallbackText) else ParsedSharePayload.Empty
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = readMultipleStreamUris(intent)
                if (uris.isNotEmpty()) {
                    ParsedSharePayload.SharedMedia(
                        uris = uris,
                        kind = classifyMimeType(mime),
                    )
                } else {
                    ParsedSharePayload.Empty
                }
            }
            else -> ParsedSharePayload.Empty
        }
    }

    @Suppress("DEPRECATION")
    private fun readSingleStreamUri(intent: Intent): Uri? {
        val direct = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (direct != null) return direct
        val clip = intent.clipData
        if (clip != null && clip.itemCount > 0) {
            return clip.getItemAt(0)?.uri
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun readMultipleStreamUris(intent: Intent): List<Uri> {
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
        if (!list.isNullOrEmpty()) return list.filterNotNull()
        val clip = intent.clipData ?: return emptyList()
        return buildList {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { add(it) }
            }
        }
    }
}
