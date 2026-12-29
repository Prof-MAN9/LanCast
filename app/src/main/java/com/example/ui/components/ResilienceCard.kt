package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.GraceWindowPreset
import com.example.model.ResilienceConfig
import com.example.model.ResilienceTelemetry
import com.example.model.ServerHealthState
import com.example.model.TransportMode
import com.example.ui.theme.JetBrainsMono
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResilienceCard(
    config: ResilienceConfig,
    telemetry: ResilienceTelemetry,
    onToggleRedundantStreaming: () -> Unit,
    onSelectTransportMode: (TransportMode) -> Unit,
    onToggleMultiDeviceOptimizer: () -> Unit,
    onToggleStunFallback: () -> Unit,
    onToggleAutoReconnect: () -> Unit,
    onSelectGraceWindow: (GraceWindowPreset) -> Unit,
    onToggleKeepWifiAwake: () -> Unit,
    onForceRestartServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val (healthBg, healthFg, healthDot) = when (telemetry.healthState) {
        ServerHealthState.HEALTHY -> Triple(cs.primaryContainer, cs.onPrimaryContainer, cs.primary)
        ServerHealthState.RECOVERING -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, cs.secondary)
        ServerHealthState.NO_WIFI -> Triple(cs.tertiaryContainer, cs.onTertiaryContainer, cs.tertiary)
        ServerHealthState.OFFLINE -> Triple(cs.errorContainer, cs.onErrorContainer, cs.error)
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
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Transport & Resilience",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(healthBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(healthDot),
                )
                Text(
                    text = telemetry.healthState.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = healthFg,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TelemetryTile(
                label = "WEBRTC",
                value = telemetry.webRtcViewers.toString(),
                accent = if (telemetry.webRtcViewers > 0) cs.primary else cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            TelemetryTile(
                label = "MJPEG",
                value = telemetry.mjpegViewers.toString(),
                accent = if (telemetry.mjpegViewers > 0) cs.tertiary else cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            TelemetryTile(
                label = "AUDIO",
                value = telemetry.audioStreamClients.toString(),
                accent = if (telemetry.audioStreamClients > 0) cs.secondary else cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            TelemetryTile(
                label = "RECONN",
                value = telemetry.reconnectEvents.toString(),
                accent = if (telemetry.reconnectEvents > 0) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Clients: ${telemetry.pcViewers} PC · ${telemetry.tvViewers} TV · ${telemetry.mobileViewers} Mobile · Buffer ${telemetry.bufferedFrames}",
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
        Spacer(Modifier.height(12.dp))

        ResilienceSwitchRow(
            title = "Redundant Streaming",
            subtitle = "MJPEG primary with optional WebRTC & HTTP audio backup",
            checked = config.redundantStreamingEnabled,
            onToggle = onToggleRedundantStreaming,
            testTag = "redundant_streaming_switch",
        )

        Spacer(Modifier.height(10.dp))
        Text("VIDEO TRANSPORT", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TransportMode.entries.forEachIndexed { index, mode ->
                val shortLabel = when (mode) {
                    TransportMode.MJPEG_LEGACY -> "MJPEG"
                    TransportMode.WEBRTC_AUTO -> "WebRTC+"
                    TransportMode.WEBRTC_ONLY -> "WebRTC"
                }
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = TransportMode.entries.size,
                    ),
                    selected = config.transportMode == mode,
                    onClick = { onSelectTransportMode(mode) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("transport_${mode.name.lowercase(Locale.US)}"),
                ) {
                    Text(shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "MJPEG is default for best quality & stability. WebSockets carry signaling & audio only.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        Spacer(Modifier.height(14.dp))
        ResilienceSwitchRow(
            title = "Multi-Device Optimizer",
            subtitle = "Shared single encode + adaptive FPS/quality for up to ${config.maxConcurrentClients} viewers",
            checked = config.multiDeviceOptimizerEnabled,
            onToggle = onToggleMultiDeviceOptimizer,
            testTag = "multi_device_optimizer_switch",
        )

        Spacer(Modifier.height(14.dp))
        ResilienceSwitchRow(
            title = "STUN Cross-Subnet Fallback",
            subtitle = "Enables public STUN candidates for Netlify or router-isolated networks",
            checked = config.stunFallbackEnabled,
            onToggle = onToggleStunFallback,
            testTag = "stun_fallback_switch",
        )

        Spacer(Modifier.height(14.dp))
        ResilienceSwitchRow(
            title = "Auto-Reconnect & Watchdog",
            subtitle = "Self-heals server & recovers dropped TV sockets",
            checked = config.autoReconnectEnabled,
            onToggle = onToggleAutoReconnect,
            testTag = "auto_reconnect_switch",
        )

        Spacer(Modifier.height(10.dp))
        Text("DISCONNECT GRACE WINDOW", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            GraceWindowPreset.entries.forEachIndexed { index, preset ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = GraceWindowPreset.entries.size,
                    ),
                    selected = config.graceWindow == preset,
                    onClick = { onSelectGraceWindow(preset) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("grace_${preset.seconds}s"),
                ) {
                    Text(preset.label, maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        ResilienceSwitchRow(
            title = "Keep Wi-Fi Awake",
            subtitle = "Holds partial wake & Wi-Fi lock while mirroring",
            checked = config.keepWifiAwake,
            onToggle = onToggleKeepWifiAwake,
            testTag = "keep_wifi_awake_switch",
        )

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Evictions ${telemetry.staleEvictions} · Restarts ${telemetry.serverRestarts} · Drops ${telemetry.droppedFrames}",
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            )
            FilledTonalButton(
                onClick = onForceRestartServer,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("restart_server_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_restart),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Restart", maxLines = 1)
            }
        }
    }
}

@Composable
private fun ResilienceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    val cs = MaterialTheme.colorScheme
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
            Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            modifier = Modifier.testTag(testTag),
        )
    }
}
