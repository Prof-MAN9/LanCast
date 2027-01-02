package com.example.model

import org.json.JSONArray
import org.json.JSONObject

data class SubtitleTrack(
    val id: String,
    val label: String,
    val language: String = "en",
    val url: String,
    val isLocal: Boolean = false,
    val isVtt: Boolean = true,
)

enum class SubtitleSize(val label: String, val scale: Float) {
    SMALL("Small", 0.85f),
    NORMAL("Normal", 1.0f),
    LARGE("Large", 1.3f),
    EXTRA_LARGE("XL", 1.6f),
}

data class SubtitlePreferences(
    val enabled: Boolean = false,
    val size: SubtitleSize = SubtitleSize.NORMAL,
)

data class HistoryItem(
    val id: String,
    val title: String,
    val urlOrMediaId: String,
    val kind: CastMediaKind = CastMediaKind.VIDEO,
    val thumbnailUrl: String = "",
    val lastPlayedMs: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val positionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val isLocal: Boolean = false,
) {
    val canResume: Boolean
        get() = kind == CastMediaKind.VIDEO &&
            positionSeconds >= 10L &&
            (durationSeconds <= 0L || positionSeconds < durationSeconds - 15L)

    companion object {
        const val MAX_HISTORY_ITEMS = 40

        fun fromLegacyRecentUrls(
            urls: List<String>,
            nowMs: Long = System.currentTimeMillis(),
        ): List<HistoryItem> {
            return urls.mapIndexedNotNull { idx, raw ->
                val clean = raw.trim()
                if (clean.isEmpty()) return@mapIndexedNotNull null
                val kind = when {
                    clean.contains("youtube.com", ignoreCase = true) ||
                        clean.contains("youtu.be", ignoreCase = true) -> CastMediaKind.YOUTUBE
                    clean.endsWith(".mp3", ignoreCase = true) ||
                        clean.endsWith(".m4a", ignoreCase = true) ||
                        clean.endsWith(".wav", ignoreCase = true) -> CastMediaKind.AUDIO
                    clean.endsWith(".jpg", ignoreCase = true) ||
                        clean.endsWith(".jpeg", ignoreCase = true) ||
                        clean.endsWith(".png", ignoreCase = true) ||
                        clean.endsWith(".webp", ignoreCase = true) -> CastMediaKind.IMAGE
                    clean.endsWith(".pdf", ignoreCase = true) -> CastMediaKind.PDF
                    else -> CastMediaKind.VIDEO
                }
                val title = clean.removePrefix("https://").removePrefix("http://").take(48)
                HistoryItem(
                    id = "legacy_${clean.hashCode().toUInt()}",
                    title = title,
                    urlOrMediaId = clean,
                    kind = kind,
                    lastPlayedMs = nowMs - (idx * 1000L),
                    isFavorite = false,
                    isLocal = false,
                )
            }
        }

        fun serializeList(items: List<HistoryItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("url", item.urlOrMediaId)
                        put("kind", item.kind.name)
                        put("thumb", item.thumbnailUrl)
                        put("lastPlayedMs", item.lastPlayedMs)
                        put("fav", item.isFavorite)
                        put("pos", item.positionSeconds)
                        put("dur", item.durationSeconds)
                        put("local", item.isLocal)
                    },
                )
            }
            return arr.toString()
        }

        fun deserializeList(raw: String): List<HistoryItem> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val url = obj.optString("url").trim()
                        if (url.isEmpty()) continue
                        val kindRaw = obj.optString("kind", CastMediaKind.VIDEO.name)
                        val kind = CastMediaKind.entries.firstOrNull { it.name == kindRaw } ?: CastMediaKind.VIDEO
                        add(
                            HistoryItem(
                                id = obj.optString("id").ifBlank { "hist_${url.hashCode().toUInt()}" },
                                title = obj.optString("title").ifBlank { url.take(48) },
                                urlOrMediaId = url,
                                kind = kind,
                                thumbnailUrl = obj.optString("thumb"),
                                lastPlayedMs = obj.optLong("lastPlayedMs", 0L),
                                isFavorite = obj.optBoolean("fav", false),
                                positionSeconds = obj.optLong("pos", 0L).coerceAtLeast(0L),
                                durationSeconds = obj.optLong("dur", 0L).coerceAtLeast(0L),
                                isLocal = obj.optBoolean("local", false),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
