package com.example.server

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.model.CastMediaKind
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class LocalMediaEntry(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val kind: CastMediaKind,
    val sizeBytes: Long,
)

/**
 * In-memory registry of user-selected content:// URIs from the zero-permission
 * Android Photo Picker / Storage Access Framework so LanStreamServer can serve
 * local videos, photos, audio files, and PDFs over Wi-Fi with Range seeking.
 */
class LocalMediaStore(private val context: Context) {

    private val entries = ConcurrentHashMap<String, LocalMediaEntry>()

    fun register(uri: Uri, hintKind: CastMediaKind? = null): LocalMediaEntry {
        val resolver = context.contentResolver
        var displayName = ""
        var sizeBytes = -1L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx).orEmpty()
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
        }

        if (displayName.isBlank()) {
            displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Shared File" } ?: "Shared File"
        }

        val resolvedMime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: guessMimeFromName(displayName, hintKind)

        val kind = hintKind ?: classifyMime(resolvedMime, displayName)
        val id = UUID.randomUUID().toString().replace("-", "").take(12)

        val entry = LocalMediaEntry(
            id = id,
            uri = uri,
            displayName = displayName,
            mimeType = resolvedMime,
            kind = kind,
            sizeBytes = sizeBytes,
        )
        entries[id] = entry
        return entry
    }

    fun get(id: String): LocalMediaEntry? = entries[id]

    fun remove(id: String) {
        entries.remove(id)
    }

    fun clear() {
        entries.clear()
    }

    fun openStream(entry: LocalMediaEntry): InputStream? =
        runCatching { context.contentResolver.openInputStream(entry.uri) }.getOrNull()

    fun openFileDescriptor(entry: LocalMediaEntry): ParcelFileDescriptor? =
        runCatching { context.contentResolver.openFileDescriptor(entry.uri, "r") }.getOrNull()

    fun queryExactSize(entry: LocalMediaEntry): Long {
        if (entry.sizeBytes > 0L) return entry.sizeBytes
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(entry.uri, "r")?.use { afd ->
                if (afd.length >= 0L) afd.length else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun guessMimeFromName(name: String, hintKind: CastMediaKind?): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            when (ext) {
                "mp4", "m4v" -> return "video/mp4"
                "mkv" -> return "video/x-matroska"
                "webm" -> return "video/webm"
                "mov" -> return "video/quicktime"
                "mp3" -> return "audio/mpeg"
                "m4a", "aac" -> return "audio/mp4"
                "wav" -> return "audio/wav"
                "flac" -> return "audio/flac"
                "ogg", "opus" -> return "audio/ogg"
                "jpg", "jpeg" -> return "image/jpeg"
                "png" -> return "image/png"
                "webp" -> return "image/webp"
                "gif" -> return "image/gif"
                "pdf" -> return "application/pdf"
                "ppt" -> return "application/vnd.ms-powerpoint"
                "pptx" -> return "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                "txt", "md" -> return "text/plain; charset=utf-8"
                "html", "htm" -> return "text/html; charset=utf-8"
            }
        }
        return when (hintKind) {
            CastMediaKind.VIDEO -> "video/mp4"
            CastMediaKind.AUDIO -> "audio/mpeg"
            CastMediaKind.IMAGE -> "image/jpeg"
            CastMediaKind.PDF -> "application/pdf"
            CastMediaKind.TEXT -> "text/plain; charset=utf-8"
            CastMediaKind.YOUTUBE,
            CastMediaKind.WEBPAGE -> "text/html; charset=utf-8"
            null -> "application/octet-stream"
        }
    }

    private fun classifyMime(mime: String, name: String): CastMediaKind {
        val lower = mime.lowercase(Locale.US)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            lower.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> CastMediaKind.IMAGE
            lower.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus") -> CastMediaKind.AUDIO
            lower == "application/pdf" || ext == "pdf" -> CastMediaKind.PDF
            lower.contains("powerpoint") || lower.contains("presentation") || ext in setOf("ppt", "pptx") -> CastMediaKind.PDF
            lower.startsWith("text/") || ext in setOf("txt", "md", "html", "htm") -> CastMediaKind.PDF
            else -> CastMediaKind.VIDEO
        }
    }
}
