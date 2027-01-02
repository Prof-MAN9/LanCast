package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

enum class ShowItemKind(val label: String) {
    BOARD("Board"),
    PRESENTATION("Presentation"),
    VIDEO("Video"),
}

data class ShowItem(
    val id: String,
    val title: String,
    val kind: ShowItemKind,
    val targetRef: String,
) {
    companion object {
        const val MAX_ITEMS = 60

        fun serializeList(items: List<ShowItem>): String {
            val arr = JSONArray()
            items.take(MAX_ITEMS).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("kind", item.kind.name)
                        put("ref", item.targetRef)
                    },
                )
            }
            return arr.toString()
        }

        fun deserializeList(raw: String): List<ShowItem> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val title = obj.optString("title").trim()
                        val ref = obj.optString("ref").trim()
                        if (id.isEmpty() || ref.isEmpty()) continue
                        val kindRaw = obj.optString("kind", ShowItemKind.BOARD.name)
                        val kind = ShowItemKind.entries.firstOrNull { it.name == kindRaw } ?: ShowItemKind.BOARD
                        add(ShowItem(id = id, title = title.ifBlank { kind.label }, kind = kind, targetRef = ref))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

data class ScheduledBoardEntry(
    val id: String,
    val boardName: String,
    val boardConfigJson: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val lastTriggeredKey: String = "",
) {
    val formattedTime: String
        get() = String.format(java.util.Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun shouldTriggerNow(nowMs: Long): Pair<Boolean, String> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val y = cal.get(Calendar.YEAR)
        val d = cal.get(Calendar.DAY_OF_YEAR)
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        val key = "$y-$d-${formattedTime}"
        val match = enabled && h == hour && m == minute && lastTriggeredKey != key
        return match to key
    }

    companion object {
        const val MAX_SCHEDULES = 24

        fun serializeList(items: List<ScheduledBoardEntry>): String {
            val arr = JSONArray()
            items.take(MAX_SCHEDULES).forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("name", e.boardName)
                        put("cfg", e.boardConfigJson)
                        put("hour", e.hour.coerceIn(0, 23))
                        put("minute", e.minute.coerceIn(0, 59))
                        put("enabled", e.enabled)
                        put("lastKey", e.lastTriggeredKey)
                    },
                )
            }
            return arr.toString()
        }

        fun deserializeList(raw: String): List<ScheduledBoardEntry> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val cfg = obj.optString("cfg").trim()
                        if (id.isEmpty() || cfg.isEmpty()) continue
                        add(
                            ScheduledBoardEntry(
                                id = id,
                                boardName = obj.optString("name").ifBlank { "Scheduled Board" },
                                boardConfigJson = cfg,
                                hour = obj.optInt("hour", 9).coerceIn(0, 23),
                                minute = obj.optInt("minute", 0).coerceIn(0, 59),
                                enabled = obj.optBoolean("enabled", true),
                                lastTriggeredKey = obj.optString("lastKey"),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

data class LaserPoint(
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val active: Boolean = false,
) {
    fun normalized(): LaserPoint = copy(
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f),
    )
}

enum class AudienceQuestionStatus {
    PENDING,
    APPROVED,
    SHOWING,
}

data class AudienceQuestion(
    val id: String,
    val text: String,
    val author: String = "Guest",
    val submittedAtMs: Long = System.currentTimeMillis(),
    val status: AudienceQuestionStatus = AudienceQuestionStatus.PENDING,
)
