package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BroadcastUiState
import com.example.model.DiagnosticLogEntry
import com.example.model.LogSource
import com.example.ui.theme.JetBrainsMono
import com.example.util.DiagnosticLogger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LogFilter(val label: String) {
    ALL("All"),
    APP("App"),
    RECEIVER("Receiver"),
    ERRORS("Errors"),
}

@Composable
fun DiagnosticLogsCard(
    state: BroadcastUiState,
    onToggleDiagnostics: () -> Unit,
    onClearLogs: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var selectedFilter by remember { mutableStateOf(LogFilter.ALL) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    val filteredLogs = remember(state.diagnosticLogs, selectedFilter) {
        when (selectedFilter) {
            LogFilter.ALL -> state.diagnosticLogs
            LogFilter.APP -> state.diagnosticLogs.filter { it.source == LogSource.APP }
            LogFilter.RECEIVER -> state.diagnosticLogs.filter { it.source == LogSource.RECEIVER }
            LogFilter.ERRORS -> state.diagnosticLogs.filter { it.level == "ERROR" || it.level == "WARN" }
        }
    }

    val headerSummary = remember(state.resilienceConfig, state.mirrorConfig, state.telemetry) {
        "Transport: ${state.resilienceConfig.transportMode.name} | " +
            "Res: ${state.mirrorConfig.resolution.label} @ ${state.mirrorConfig.frameRate.fps}fps | " +
            "Offload: ${state.mirrorConfig.receiverOffloadEnabled} | " +
            "Server: ${state.telemetry.watchUrl} | " +
            "Viewers: ${state.telemetry.viewerCount}"
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exportText = DiagnosticLogger.formatExport(
            headerSummary = headerSummary,
            list = if (selectedFilter == LogFilter.ALL) state.diagnosticLogs else filteredLogs,
        )
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(exportText.toByteArray(Charsets.UTF_8))
            }
        }.onSuccess {
            onMessage("Saved diagnostic log file.")
        }.onFailure { err ->
            onMessage("Could not save log: ${err.message ?: "unknown error"}")
        }
    }

    StudioCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_error_outline),
                    contentDescription = null,
                    tint = if (state.diagnosticsEnabled) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Diagnostic Logs",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.diagnosticsEnabled) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(cs.primary),
                    )
                    Text(
                        text = "LOGGING ON",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimaryContainer,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = "Capture Diagnostic Logs",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                )
                Text(
                    text = "Off by default. Records phone app + receiver browser events to diagnose casting issues.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.diagnosticsEnabled,
                onCheckedChange = { onToggleDiagnostics() },
                modifier = Modifier.testTag("settings_diagnostics_switch"),
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LogFilter.entries.forEach { filter ->
                val count = when (filter) {
                    LogFilter.ALL -> state.diagnosticLogs.size
                    LogFilter.APP -> state.diagnosticLogs.count { it.source == LogSource.APP }
                    LogFilter.RECEIVER -> state.diagnosticLogs.count { it.source == LogSource.RECEIVER }
                    LogFilter.ERRORS -> state.diagnosticLogs.count { it.level == "ERROR" || it.level == "WARN" }
                }
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text("${filter.label} ($count)", maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("diag_filter_${filter.name.lowercase(Locale.US)}"),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(cs.surfaceContainerLowest)
                .padding(10.dp),
        ) {
            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (!state.diagnosticsEnabled) {
                            "Logging is off. Turn it on before reproducing a casting or mirroring issue."
                        } else {
                            "Waiting for ${selectedFilter.label.lowercase(Locale.US)} events… Try casting a video or opening /watch."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    filteredLogs.forEach { entry ->
                        DiagnosticLogLine(entry = entry, timeFmt = timeFmt)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val exportText = DiagnosticLogger.formatExport(
                        headerSummary = headerSummary,
                        list = if (selectedFilter == LogFilter.ALL) state.diagnosticLogs else filteredLogs,
                    )
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("LanCast Logs", exportText))
                    onMessage("Copied ${filteredLogs.size} log entries.")
                },
                enabled = filteredLogs.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("diag_copy_button"),
            ) {
                Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val exportText = DiagnosticLogger.formatExport(
                        headerSummary = headerSummary,
                        list = if (selectedFilter == LogFilter.ALL) state.diagnosticLogs else filteredLogs,
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "LanCast Diagnostic Logs")
                        putExtra(Intent.EXTRA_TEXT, exportText)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Diagnostic Logs"))
                },
                enabled = filteredLogs.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("diag_share_button"),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    saveFileLauncher.launch("lancast_diag_$ts.log")
                },
                enabled = filteredLogs.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("diag_save_button"),
            ) {
                Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save .log", maxLines = 1)
            }
            OutlinedButton(
                onClick = onClearLogs,
                enabled = state.diagnosticLogs.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("diag_clear_button"),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear", maxLines = 1)
            }
        }
    }
}

@Composable
private fun DiagnosticLogLine(
    entry: DiagnosticLogEntry,
    timeFmt: SimpleDateFormat,
) {
    val cs = MaterialTheme.colorScheme
    val levelColor = when (entry.level) {
        "ERROR" -> cs.error
        "WARN" -> cs.tertiary
        else -> if (entry.source == LogSource.RECEIVER) cs.secondary else cs.primary
    }
    val tag = if (entry.source == LogSource.APP) "APP" else "RX:${entry.clientId.take(8).ifBlank { "web" }}"
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${timeFmt.format(Date(entry.timestampMs))} [${entry.level}] [$tag] [${entry.category}]",
            fontFamily = JetBrainsMono,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = levelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = entry.message,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = cs.onSurface,
        )
    }
}
