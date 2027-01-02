package com.example.util

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

object SubtitleParser {

    private val TIME_LINE_REGEX = Regex(
        """^\s*(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})""",
    )

    fun isWebVtt(raw: String): Boolean {
        val trimmed = raw.removePrefix("\uFEFF").trimStart()
        return trimmed.startsWith("WEBVTT", ignoreCase = false)
    }

    /**
     * Converts either SRT or WebVTT content into normalized WebVTT text safe for browser `<track>`.
     */
    fun toWebVtt(raw: String): String {
        val clean = raw.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (clean.isEmpty()) return "WEBVTT\n"
        if (isWebVtt(clean)) return clean + "\n"
        return srtToWebVtt(clean)
    }

    fun srtToWebVtt(rawSrt: String): String {
        val cues = parse(rawSrt)
        if (cues.isEmpty()) {
            val normalized = rawSrt.removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .lines()
                .joinToString("\n") { line ->
                    if (TIME_LINE_REGEX.containsMatchIn(line)) line.replace(',', '.') else line
                }
            return "WEBVTT\n\n$normalized\n"
        }
        val sb = StringBuilder("WEBVTT\n\n")
        cues.forEach { cue ->
            sb.append(formatVttTimestamp(cue.startMs))
            sb.append(" --> ")
            sb.append(formatVttTimestamp(cue.endMs))
            sb.append('\n')
            sb.append(cue.text)
            sb.append("\n\n")
        }
        return sb.toString()
    }

    fun parse(raw: String): List<SubtitleCue> {
        val normalized = raw.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines()
            val timeIdx = lines.indexOfFirst { TIME_LINE_REGEX.containsMatchIn(it) }
            if (timeIdx < 0) continue
            val match = TIME_LINE_REGEX.find(lines[timeIdx]) ?: continue
            val startMs = parseTimeMs(
                hoursRaw = match.groupValues[1],
                minutesRaw = match.groupValues[2],
                secondsRaw = match.groupValues[3],
                millisRaw = match.groupValues[4],
            )
            val endMs = parseTimeMs(
                hoursRaw = match.groupValues[5],
                minutesRaw = match.groupValues[6],
                secondsRaw = match.groupValues[7],
                millisRaw = match.groupValues[8],
            )
            if (endMs <= startMs) continue
            val text = lines.drop(timeIdx + 1).joinToString("\n").trim()
            if (text.isEmpty()) continue
            cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = text))
        }
        return cues.sortedBy { it.startMs }
    }

    fun formatVttTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(java.util.Locale.US, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    }

    private fun parseTimeMs(hoursRaw: String, minutesRaw: String, secondsRaw: String, millisRaw: String): Long {
        val h = hoursRaw.removeSuffix(":").toLongOrNull() ?: 0L
        val m = minutesRaw.toLongOrNull() ?: 0L
        val s = secondsRaw.toLongOrNull() ?: 0L
        val ms = millisRaw.toLongOrNull() ?: 0L
        return h * 3_600_000L + m * 60_000L + s * 1_000L + ms
    }
}
