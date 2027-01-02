package com.example.model

import org.json.JSONArray
import org.json.JSONObject

data class SavedScreen(
    val id: String,
    val name: String,
    val targetAddress: String,
    val port: Int = 8080,
    val type: ReceiverType = ReceiverType.MANUAL_IP,
    val pairingCode: String = "",
    val lastConnectedMs: Long = System.currentTimeMillis(),
) {
    val displayMeta: String
        get() = when {
            pairingCode.isNotBlank() && targetAddress.isBlank() -> "Pairing code $pairingCode"
            targetAddress.isNotBlank() && port > 0 -> "$targetAddress:$port"
            targetAddress.isNotBlank() -> targetAddress
            else -> type.label
        }

    companion object {
        const val MAX_SAVED_SCREENS = 20

        fun serializeList(items: List<SavedScreen>): String {
            val arr = JSONArray()
            items.take(MAX_SAVED_SCREENS).forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name.trim())
                        put("addr", s.targetAddress.trim())
                        put("port", s.port)
                        put("type", s.type.name)
                        put("code", s.pairingCode.trim())
                        put("lastMs", s.lastConnectedMs)
                    },
                )
            }
            return arr.toString()
        }

        fun deserializeList(raw: String): List<SavedScreen> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val name = obj.optString("name").trim()
                        if (id.isEmpty() || name.isEmpty()) continue
                        val typeRaw = obj.optString("type", ReceiverType.MANUAL_IP.name)
                        val type = ReceiverType.entries.firstOrNull { it.name == typeRaw } ?: ReceiverType.MANUAL_IP
                        add(
                            SavedScreen(
                                id = id,
                                name = name,
                                targetAddress = obj.optString("addr").trim(),
                                port = obj.optInt("port", 8080).coerceIn(1, 65535),
                                type = type,
                                pairingCode = obj.optString("code").trim(),
                                lastConnectedMs = obj.optLong("lastMs", 0L),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
