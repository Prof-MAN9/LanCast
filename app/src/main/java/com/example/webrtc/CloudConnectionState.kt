package com.example.webrtc

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The 7 named cloud connection steps shared between the Android app and the web receiver.
 */
enum class CloudConnectionStep(
    val number: Int,
    val title: String,
    val failureMessage: String,
) {
    SIGNALING_SERVER(
        number = 1,
        title = "Reaching the signaling server",
        failureMessage = "Can't reach the connection server. Check your internet.",
    ),
    FINDING_DEVICE(
        number = 2,
        title = "Finding the other device",
        failureMessage = "No phone found with that code. Is LanCast open?",
    ),
    WAITING_APPROVAL(
        number = 3,
        title = "Waiting for approval",
        failureMessage = "Not allowed on the phone.",
    ),
    RELAY_DETAILS(
        number = 4,
        title = "Getting relay details",
        failureMessage = "Relay unavailable. This may not work across different networks.",
    ),
    CONNECTING(
        number = 5,
        title = "Connecting",
        failureMessage = "Couldn't connect. Try the same Wi-Fi or another network.",
    ),
    WAITING_VIDEO(
        number = 6,
        title = "Waiting for video",
        failureMessage = "Connected. Start Mirroring on your phone.",
    ),
    LIVE(
        number = 7,
        title = "Live",
        failureMessage = "",
    ),
}

/**
 * Retry and backoff policy for PeerJS signaling reconnects and ID-TAKEN recovery.
 */
object CloudReconnectPolicy {
    const val INITIAL_BACKOFF_MS: Long = 1_500L
    const val MAX_BACKOFF_MS: Long = 30_000L
    const val ID_TAKEN_RETRY_WINDOW_MS: Long = 120_000L
    const val ID_TAKEN_INITIAL_BACKOFF_MS: Long = 2_000L
    const val ID_TAKEN_MAX_BACKOFF_MS: Long = 15_000L

    fun nextBackoffMs(attempt: Int): Long {
        val safeAttempt = attempt.coerceAtLeast(0).coerceAtMost(10)
        val raw = INITIAL_BACKOFF_MS shl safeAttempt.coerceAtMost(5)
        return raw.coerceIn(INITIAL_BACKOFF_MS, MAX_BACKOFF_MS)
    }

    fun nextIdTakenBackoffMs(attempt: Int): Long {
        val safeAttempt = attempt.coerceAtLeast(0).coerceAtMost(10)
        val raw = ID_TAKEN_INITIAL_BACKOFF_MS shl safeAttempt.coerceAtMost(4)
        return raw.coerceIn(ID_TAKEN_INITIAL_BACKOFF_MS, ID_TAKEN_MAX_BACKOFF_MS)
    }

    /**
     * Returns true while we should keep retrying the SAME pairing code after ID-TAKEN.
     * Only after [ID_TAKEN_RETRY_WINDOW_MS] (2 minutes) has elapsed should we rotate codes.
     */
    fun shouldRetrySameCodeOnIdTaken(firstSeenMs: Long, nowMs: Long): Boolean {
        if (firstSeenMs <= 0L) return true
        val elapsed = (nowMs - firstSeenMs).coerceAtLeast(0L)
        return elapsed < ID_TAKEN_RETRY_WINDOW_MS
    }
}

/**
 * Represents an incoming cloud connection waiting for user approval.
 */
data class PendingDeviceApprovalUi(
    val requestId: String,
    val remotePeerId: String,
    val deviceId: String?,
    val deviceLabel: String,
    val requestedAtMs: Long,
    val expiresAtMs: Long,
)

/**
 * Bounded, redacted diagnostics log for cloud connections.
 * Always strips TURN credentials, signaling tokens, full IP addresses, and raw SDP.
 */
class CloudDiagnosticsLog(
    private val maxEntries: Int = 80,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val entries = CopyOnWriteArrayList<String>()

    fun record(
        step: CloudConnectionStep?,
        category: String,
        detail: String,
    ) {
        val ts = formatTimestamp(clockMs())
        val stepTag = step?.let { "S${it.number}:${it.title}" } ?: "INFO"
        val cleanDetail = sanitize(detail)
        val line = "[$ts] [$stepTag] [$category] $cleanDetail"
        entries.add(line)
        while (entries.size > maxEntries) {
            entries.removeAt(0)
        }
    }

    fun recordIceCandidateType(side: String, rawCandidate: String) {
        val type = extractCandidateType(rawCandidate)
        val proto = extractCandidateProtocol(rawCandidate)
        record(
            step = CloudConnectionStep.CONNECTING,
            category = "ICE_CAND",
            detail = "$side type=$type proto=$proto",
        )
    }

    fun snapshot(): List<String> = entries.toList()

    fun clear() {
        entries.clear()
    }

    fun formatReport(
        currentStep: CloudConnectionStep,
        routeLabel: String,
        relayWarning: String?,
        errorCode: String?,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("LanCast Cloud Diagnostics")
        sb.appendLine("Generated: ${formatTimestamp(clockMs())}")
        sb.appendLine("Step: ${currentStep.number}/7 - ${currentStep.title}")
        sb.appendLine("Route: ${sanitize(routeLabel)}")
        if (!relayWarning.isNullOrBlank()) {
            sb.appendLine("Relay: ${sanitize(relayWarning)}")
        }
        if (!errorCode.isNullOrBlank()) {
            sb.appendLine("Error: ${sanitize(errorCode)}")
        }
        sb.appendLine("---")
        entries.forEach { sb.appendLine(it) }
        return sanitize(sb.toString()).trimEnd()
    }

    companion object {
        private val CANDIDATE_TYPE_REGEX = Regex("""\btyp\s+([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)
        private val CANDIDATE_PROTO_REGEX = Regex("""candidate:\S+\s+\d+\s+(udp|tcp)\b""", RegexOption.IGNORE_CASE)
        private val SECRET_PARAM_REGEX = Regex(
            """(?i)\b(apikey|api_key|token|credential|password|username|secret|auth)\s*([=:])\s*([^\s&,;"'\}]+)""",
        )
        private val SDP_LINE_REGEX = Regex("""(?im)^[voscmta]=[^\r\n]*$""")
        private val IPV4_REGEX = Regex("""\b(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})\b""")
        private val IPV6_REGEX = Regex("""\b([0-9a-fA-F]{1,4}:){2,7}[0-9a-fA-F]{0,4}\b""")
        private val FULL_TURN_URL_REGEX = Regex("""(?i)\b(turns?:[^\s"'<>]+)""")

        fun extractCandidateType(candidate: String): String =
            CANDIDATE_TYPE_REGEX.find(candidate)?.groupValues?.getOrNull(1)?.lowercase(Locale.US) ?: "unknown"

        fun extractCandidateProtocol(candidate: String): String =
            CANDIDATE_PROTO_REGEX.find(candidate)?.groupValues?.getOrNull(1)?.lowercase(Locale.US) ?: "unknown"

        fun sanitize(raw: String): String {
            if (raw.isEmpty()) return ""
            var out = raw
            out = SDP_LINE_REGEX.replace(out, "[sdp-redacted]")
            out = FULL_TURN_URL_REGEX.replace(out) { m ->
                val scheme = m.groupValues[1].substringBefore(':').lowercase(Locale.US)
                "$scheme:[redacted]"
            }
            out = SECRET_PARAM_REGEX.replace(out) { m ->
                "${m.groupValues[1]}${m.groupValues[2]}[redacted]"
            }
            out = IPV4_REGEX.replace(out) { m ->
                val a = m.groupValues[1].toIntOrNull()
                val b = m.groupValues[2].toIntOrNull()
                if (a != null && b != null && a in 0..255 && b in 0..255) {
                    "$a.$b.x.x"
                } else {
                    m.value
                }
            }
            out = IPV6_REGEX.replace(out, "[ipv6-redacted]")
            return out
        }

        private fun formatTimestamp(ms: Long): String =
            SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(ms))
    }
}
