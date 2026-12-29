package com.example.util

import android.os.Build
import com.example.model.DiagnosticLogEntry
import com.example.model.LogSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Zero-overhead opt-in diagnostic ring buffer capturing BOTH Android host (APP)
 * and receiver browser (RX) events so streaming/casting issues can be exported and analyzed.
 * Disabled by default.
 */
object DiagnosticLogger {
    private const val MAX_ENTRIES = 400
    private val enabledFlag = AtomicBoolean(false)
    private val seq = AtomicLong(0L)
    private val lock = Any()
    private val ring = ArrayDeque<DiagnosticLogEntry>(MAX_ENTRIES)

    private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

    val isEnabled: Boolean
        get() = enabledFlag.get()

    fun setEnabled(enabled: Boolean) {
        val was = enabledFlag.getAndSet(enabled)
        if (enabled && !was) {
            logApp(
                level = "INFO",
                category = "DIAG",
                message = "Diagnostic logging enabled (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL})",
            )
        }
    }

    fun logApp(level: String, category: String, message: String) {
        if (!enabledFlag.get()) return
        append(LogSource.APP, level, category, "", message)
    }

    fun logReceiver(clientId: String, level: String, category: String, message: String) {
        if (!enabledFlag.get()) return
        append(LogSource.RECEIVER, level, category, clientId.take(20), message.take(500))
    }

    private fun append(
        source: LogSource,
        level: String,
        category: String,
        clientId: String,
        message: String,
    ) {
        val entry = DiagnosticLogEntry(
            id = seq.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            source = source,
            level = level.uppercase(Locale.US).take(6),
            category = category.uppercase(Locale.US).take(12),
            clientId = clientId,
            message = message.replace('\n', ' ').trim(),
        )
        val snapshot = synchronized(lock) {
            while (ring.size >= MAX_ENTRIES) ring.pollFirst()
            ring.addLast(entry)
            ring.toList().asReversed()
        }
        _entries.value = snapshot
    }

    fun clear() {
        synchronized(lock) { ring.clear() }
        _entries.value = emptyList()
    }

    fun formatExport(headerSummary: String, list: List<DiagnosticLogEntry> = _entries.value): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder(list.size * 120 + 400)
        sb.appendLine("=== LanCast Diagnostic Log ===")
        sb.appendLine("Generated: ${fmt.format(Date())}")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        if (headerSummary.isNotBlank()) sb.appendLine(headerSummary)
        sb.appendLine("Entries: ${list.size}")
        sb.appendLine("==============================")
        list.asReversed().forEach { e ->
            val src = if (e.source == LogSource.APP) "APP" else "RX:${e.clientId.ifBlank { "?" }}"
            sb.appendLine("${fmt.format(Date(e.timestampMs))} [${e.level}] [$src] [${e.category}] ${e.message}")
        }
        return sb.toString()
    }
}
