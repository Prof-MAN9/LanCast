package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class BoardTheme(
    val label: String,
    val bgStartHex: String,
    val bgEndHex: String,
    val accentHex: String,
    val textHex: String,
    val mutedHex: String,
) {
    EMERALD("Emerald", "#074237", "#031410", "#01E1A4", "#ECFFF9", "#84D5BF"),
    MIDNIGHT("Midnight", "#0E2A5C", "#040B1A", "#38BDF8", "#F0F9FF", "#93C5FD"),
    SUNSET("Sunset", "#5C1B12", "#140608", "#FF8A4C", "#FFF7ED", "#FDBA74"),
    NEON_ROSE("Rose", "#521036", "#12040D", "#FF2D55", "#FFF1F5", "#FDA4AF"),
    AMBER_GOLD("Amber", "#3D2D06", "#0F0B02", "#FACC15", "#FEFCE8", "#FDE047"),
    MINIMAL_LIGHT("Paper", "#F8FAFC", "#E2E8F0", "#019D75", "#043730", "#475569"),
    ;

    companion object {
        fun fromName(raw: String?): BoardTheme =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EMERALD
    }
}

enum class BoardAnimation(val label: String) {
    NONE("Static"),
    FADE_IN("Fade"),
    SLIDE_UP("Slide"),
    PULSE_GLOW("Pulse"),
    TYPEWRITER("Type"),
    MARQUEE("Ticker"),
    ;

    companion object {
        fun fromName(raw: String?): BoardAnimation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FADE_IN
    }
}

enum class BoardAlignment(val label: String) {
    CENTER("Center"),
    LEFT("Left"),
    ;

    companion object {
        fun fromName(raw: String?): BoardAlignment =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CENTER
    }
}

enum class BoardFontSize(val label: String) {
    COMPACT("Small"),
    STANDARD("Medium"),
    LARGE("Large"),
    JUMBO("Jumbo"),
    ;

    companion object {
        fun fromName(raw: String?): BoardFontSize =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class BoardTimerMode(val label: String) {
    NONE("Off"),
    COUNTDOWN("Duration"),
    COUNTDOWN_TO_TIME("Until Time"),
    STOPWATCH("Stopwatch"),
    CLOCK("Live Clock"),
    ;

    val isCountdownLike: Boolean
        get() = this == COUNTDOWN || this == COUNTDOWN_TO_TIME

    companion object {
        fun fromName(raw: String?): BoardTimerMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

data class BoardConfig(
    val title: String = "Welcome!",
    val body: String = "Make yourself at home.",
    val badge: String = "",
    val footer: String = "",
    val theme: BoardTheme = BoardTheme.EMERALD,
    val animation: BoardAnimation = BoardAnimation.FADE_IN,
    val alignment: BoardAlignment = BoardAlignment.CENTER,
    val fontSize: BoardFontSize = BoardFontSize.STANDARD,
    val timerMode: BoardTimerMode = BoardTimerMode.NONE,
    val countdownDurationSec: Int = 300,
    val targetTimeHour: Int = 18,
    val targetTimeMinute: Int = 0,
    val showProgressBar: Boolean = true,
    val timerWarnings: Boolean = true,
    val allowOvertime: Boolean = false,
    val timerFinishedText: String = "Time's Up!",
    val timerEndEpochMs: Long = 0L,
    val timerStartEpochMs: Long = 0L,
    val timerRunning: Boolean = false,
    val timerPausedRemainingSec: Int = 0,
    val showClockCorner: Boolean = false,
) {
    /** Computes the next epoch timestamp matching [targetTimeHour]:[targetTimeMinute]:00 (rolls over to tomorrow if passed). */
    fun computeNextTargetEpochMs(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, targetTimeHour.coerceIn(0, 23))
            set(Calendar.MINUTE, targetTimeMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun formattedTargetTime(nowMs: Long = System.currentTimeMillis()): String {
        val h24 = targetTimeHour.coerceIn(0, 23)
        val m = targetTimeMinute.coerceIn(0, 59)
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        val targetMs = computeNextTargetEpochMs(nowMs)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val tgtCal = Calendar.getInstance().apply { timeInMillis = targetMs }
        val tomorrow = tgtCal.get(Calendar.DAY_OF_YEAR) != nowCal.get(Calendar.DAY_OF_YEAR) ||
            tgtCal.get(Calendar.YEAR) != nowCal.get(Calendar.YEAR)
        val timeStr = String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
        return if (tomorrow) "Tomorrow $timeStr" else timeStr
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("body", body)
        put("badge", badge)
        put("footer", footer)
        put("theme", theme.name)
        put("bgStart", theme.bgStartHex)
        put("bgEnd", theme.bgEndHex)
        put("accent", theme.accentHex)
        put("textColor", theme.textHex)
        put("mutedColor", theme.mutedHex)
        put("animation", animation.name)
        put("alignment", alignment.name)
        put("fontSize", fontSize.name)
        put("timerMode", timerMode.name)
        put("countdownDurationSec", countdownDurationSec)
        put("targetTimeHour", targetTimeHour)
        put("targetTimeMinute", targetTimeMinute)
        put("targetTimeLabel", formattedTargetTime())
        put("showProgressBar", showProgressBar)
        put("timerWarnings", timerWarnings)
        put("allowOvertime", allowOvertime)
        put("timerFinishedText", timerFinishedText)
        put("timerEndEpochMs", timerEndEpochMs)
        put("timerStartEpochMs", timerStartEpochMs)
        put("timerRunning", timerRunning)
        put("timerPausedRemainingSec", timerPausedRemainingSec)
        put("showClockCorner", showClockCorner)
    }

    fun toJsonString(): String = toJson().toString()

    /** Stamps fresh timer timestamps when going live on screen. */
    fun activateTimers(nowMs: Long = System.currentTimeMillis()): BoardConfig = when (timerMode) {
        BoardTimerMode.COUNTDOWN -> {
            val durSec = countdownDurationSec.coerceAtLeast(10)
            copy(
                timerEndEpochMs = nowMs + durSec * 1000L,
                timerStartEpochMs = nowMs,
                timerRunning = true,
                timerPausedRemainingSec = durSec,
            )
        }
        BoardTimerMode.COUNTDOWN_TO_TIME -> {
            val targetMs = computeNextTargetEpochMs(nowMs)
            val totalSec = ((targetMs - nowMs) / 1000L).toInt().coerceAtLeast(1)
            copy(
                countdownDurationSec = totalSec,
                timerEndEpochMs = targetMs,
                timerStartEpochMs = nowMs,
                timerRunning = true,
                timerPausedRemainingSec = totalSec,
            )
        }
        BoardTimerMode.STOPWATCH -> copy(
            timerStartEpochMs = nowMs,
            timerEndEpochMs = 0L,
            timerRunning = true,
            timerPausedRemainingSec = 0,
        )
        else -> copy(
            timerEndEpochMs = 0L,
            timerStartEpochMs = 0L,
            timerRunning = false,
            timerPausedRemainingSec = 0,
        )
    }

    companion object {
        fun fromJson(obj: JSONObject?): BoardConfig {
            if (obj == null) return BoardConfig()
            return BoardConfig(
                title = obj.optString("title", "Welcome!"),
                body = obj.optString("body", ""),
                badge = obj.optString("badge", ""),
                footer = obj.optString("footer", ""),
                theme = BoardTheme.fromName(obj.optString("theme")),
                animation = BoardAnimation.fromName(obj.optString("animation")),
                alignment = BoardAlignment.fromName(obj.optString("alignment")),
                fontSize = BoardFontSize.fromName(obj.optString("fontSize")),
                timerMode = BoardTimerMode.fromName(obj.optString("timerMode")),
                countdownDurationSec = obj.optInt("countdownDurationSec", 300).coerceIn(10, 86400 * 2),
                targetTimeHour = obj.optInt("targetTimeHour", 18).coerceIn(0, 23),
                targetTimeMinute = obj.optInt("targetTimeMinute", 0).coerceIn(0, 59),
                showProgressBar = obj.optBoolean("showProgressBar", true),
                timerWarnings = obj.optBoolean("timerWarnings", true),
                allowOvertime = obj.optBoolean("allowOvertime", false),
                timerFinishedText = obj.optString("timerFinishedText", "Time's Up!"),
                timerEndEpochMs = obj.optLong("timerEndEpochMs", 0L),
                timerStartEpochMs = obj.optLong("timerStartEpochMs", 0L),
                timerRunning = obj.optBoolean("timerRunning", false),
                timerPausedRemainingSec = obj.optInt("timerPausedRemainingSec", 0).coerceAtLeast(0),
                showClockCorner = obj.optBoolean("showClockCorner", false),
            )
        }

        fun fromJsonString(raw: String): BoardConfig? = runCatching {
            if (raw.isBlank()) null else fromJson(JSONObject(raw))
        }.getOrNull()
    }
}

data class BoardPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val config: BoardConfig,
    val isBuiltIn: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("config", config.toJson())
    }

    companion object {
        fun builtInPresets(localIp: String, serverPort: Int, syncCode: String): List<BoardPreset> {
            val nextHour = (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1) % 24
            return listOf(
                BoardPreset(
                    id = "builtin_welcome",
                    name = "Welcome",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "Welcome!",
                        body = "Make yourself at home.",
                        badge = "WELCOME",
                        footer = "LanCast Screen",
                        theme = BoardTheme.EMERALD,
                        animation = BoardAnimation.FADE_IN,
                        fontSize = BoardFontSize.LARGE,
                        showClockCorner = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_until",
                    name = "Until Next Hour",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "Session Ends Soon",
                        body = "Wrap up your final notes and questions.",
                        badge = "TARGET TIME",
                        theme = BoardTheme.MIDNIGHT,
                        animation = BoardAnimation.FADE_IN,
                        fontSize = BoardFontSize.LARGE,
                        timerMode = BoardTimerMode.COUNTDOWN_TO_TIME,
                        targetTimeHour = nextHour,
                        targetTimeMinute = 0,
                        showProgressBar = true,
                        timerWarnings = true,
                        timerFinishedText = "Session Complete",
                        showClockCorner = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_stage",
                    name = "Stage Timer",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "On Stage",
                        body = "Watch the bar for time remaining.",
                        badge = "PRESENTING",
                        theme = BoardTheme.EMERALD,
                        animation = BoardAnimation.NONE,
                        fontSize = BoardFontSize.JUMBO,
                        timerMode = BoardTimerMode.COUNTDOWN,
                        countdownDurationSec = 600,
                        showProgressBar = true,
                        timerWarnings = true,
                        allowOvertime = true,
                        timerFinishedText = "Overtime",
                        showClockCorner = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_break",
                    name = "5-Min Break",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "Short Break",
                        body = "Grab a coffee — we'll be right back.",
                        badge = "BRB",
                        theme = BoardTheme.SUNSET,
                        animation = BoardAnimation.PULSE_GLOW,
                        fontSize = BoardFontSize.LARGE,
                        timerMode = BoardTimerMode.COUNTDOWN,
                        countdownDurationSec = 300,
                        showProgressBar = true,
                        timerWarnings = true,
                        timerFinishedText = "We're Back!",
                    ),
                ),
                BoardPreset(
                    id = "builtin_wifi",
                    name = "Join Screen",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "Join This Display",
                        body = "Code: $syncCode\nor http://$localIp:$serverPort/watch",
                        badge = "WI-FI",
                        footer = "Open on any TV, tablet, or laptop browser",
                        theme = BoardTheme.EMERALD,
                        animation = BoardAnimation.FADE_IN,
                        fontSize = BoardFontSize.STANDARD,
                    ),
                ),
                BoardPreset(
                    id = "builtin_qa",
                    name = "Live Ticker",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "Open Q&A Session",
                        body = "Raise your hand or drop a question — live updates scrolling here!",
                        badge = "LIVE",
                        theme = BoardTheme.NEON_ROSE,
                        animation = BoardAnimation.MARQUEE,
                        fontSize = BoardFontSize.LARGE,
                        timerMode = BoardTimerMode.STOPWATCH,
                    ),
                ),
                BoardPreset(
                    id = "builtin_clock",
                    name = "Big Clock",
                    isBuiltIn = true,
                    config = BoardConfig(
                        title = "",
                        body = "",
                        badge = "NOW",
                        footer = "Ambient display mode",
                        theme = BoardTheme.AMBER_GOLD,
                        animation = BoardAnimation.PULSE_GLOW,
                        fontSize = BoardFontSize.JUMBO,
                        timerMode = BoardTimerMode.CLOCK,
                    ),
                ),
            )
        }

        fun serializeList(presets: List<BoardPreset>): String {
            val arr = JSONArray()
            presets.filterNot { it.isBuiltIn }.take(20).forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun deserializeList(raw: String): List<BoardPreset> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
                        val name = o.optString("name").ifBlank { "Custom Board" }
                        val cfg = BoardConfig.fromJson(o.optJSONObject("config"))
                        add(BoardPreset(id = id, name = name, config = cfg, isBuiltIn = false))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
