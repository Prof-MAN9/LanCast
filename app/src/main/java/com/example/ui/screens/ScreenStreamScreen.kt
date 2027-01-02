package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.model.CloudCastPhase
import com.example.model.MirrorQualityPreset
import com.example.ui.components.AudioVuBar
import com.example.ui.components.CastStatusGraphic
import com.example.ui.components.StudioCard
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.JetBrainsMono
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenStreamScreen(
    state: BroadcastUiState,
    onStartMirrorClick: () -> Unit,
    onStopMirrorClick: () -> Unit,
    onSelectQualityPreset: (MirrorQualityPreset) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenQr: () -> Unit,
    onToggleSystemAudio: () -> Unit,
    onToggleMicAudio: () -> Unit,
    onSystemGainChange: (Float) -> Unit,
    onMicGainChange: (Float) -> Unit,
    onToggleSystemMute: () -> Unit,
    onToggleMicMute: () -> Unit,
    onDisconnectCloudCast: () -> Unit,
    onReconnectCloudHost: () -> Unit,
    onAllowPendingDevice: (String) -> Unit = {},
    onDenyPendingDevice: (String) -> Unit = {},
    onForgetAllowedDevices: () -> Unit = {},
    onCopyCloudDiagnostics: () -> Unit = {},
    extraMirrorControls: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val cfg = state.mirrorConfig
    val selectedPreset = MirrorQualityPreset.fromConfig(cfg)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hero Mirror Card: one large Start/Stop button + Smooth/Balanced/Sharp
        item {
            ElevatedCard(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val transportLabel = if (state.resilienceConfig.transportMode.name.startsWith("WEBRTC")) "WebRTC" else "MJPEG"
                CastStatusGraphic(
                    status = state.status,
                    isMirroring = state.isMirroring,
                    viewerCount = state.telemetry.viewerCount,
                    offloadEnabled = cfg.receiverOffloadEnabled,
                    transportLabel = transportLabel,
                    activeMediaLabel = state.castPlayback.activeMediaKind.label,
                )

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.isMirroring) {
                        Button(
                            onClick = onStopMirrorClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("stop_mirror_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_stop),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Stop Mirroring",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    } else {
                        Button(
                            onClick = onStartMirrorClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("start_mirror_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Start Mirroring",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }

                    extraMirrorControls?.invoke()

                    // Quality Selector: Smooth | Balanced | Sharp
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "QUALITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                            Text(
                                text = selectedPreset?.subtitle
                                    ?: "Custom (${cfg.resolution.label} · ${cfg.frameRate.label})",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = cs.primary,
                            )
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            MirrorQualityPreset.entries.forEachIndexed { index, preset ->
                                SegmentedButton(
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = MirrorQualityPreset.entries.size,
                                    ),
                                    selected = selectedPreset == preset,
                                    onClick = { onSelectQualityPreset(preset) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mirror_quality_${preset.name.lowercase(Locale.US)}"),
                                ) {
                                    Text(preset.label, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Pending Device Approval (shown immediately when needed)
        val pending = state.cloudCast.pendingApproval
        if (pending != null) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = cs.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_approval_card"),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Allow this TV?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (pending.deviceId == null) {
                                "${pending.deviceLabel} wants to connect. No device ID was shared, so you'll be asked each time."
                            } else {
                                "${pending.deviceLabel} wants to connect to your stream."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onPrimaryContainer.copy(alpha = 0.9f),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onDenyPendingDevice(pending.requestId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cloud_deny_device_button"),
                            ) {
                                Text("Deny", maxLines = 1)
                            }
                            Button(
                                onClick = { onAllowPendingDevice(pending.requestId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cloud_allow_device_button"),
                            ) {
                                Text("Allow", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // 3. Pairing Code, PIN & Quick Share Card
        item {
            val cloud = state.cloudCast
            val isLive = cloud.phase == CloudCastPhase.LIVE
            val isCloudOffline = cloud.phase == CloudCastPhase.DISCONNECTED || cloud.phase == CloudCastPhase.ERROR
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Pair a TV",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.telemetry.pinRequired) {
                            Row(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .background(cs.primaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("mirror_active_pin_badge"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "PIN protected",
                                    tint = cs.onPrimaryContainer,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (state.securityConfig.isPinValid) "PIN ${state.securityConfig.accessPin}" else "PIN On",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onPrimaryContainer,
                                )
                            }
                        }
                        if (isCloudOffline) {
                            IconButton(
                                onClick = onReconnectCloudHost,
                                modifier = Modifier.testTag("cloud_refresh_code_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Reconnect pairing service",
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (state.telemetry.syncCode.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.surfaceContainerHighest,
                        onClick = {
                            copyToClipboard(context, state.telemetry.syncCode)
                            onCopyUrl("Copied Pairing Code ${state.telemetry.syncCode}")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("copy_sync_code_pill"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("PAIRING CODE", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                Text(
                                    text = state.telemetry.syncCode,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    letterSpacing = 1.6.sp,
                                    color = cs.primary,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = "Copy pairing code",
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                val noticeText = cloud.codeRotatedNotice
                    ?: cloud.idTakenNotice
                    ?: cloud.stepFailureMessage
                    ?: cloud.relayWarning
                if (!noticeText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    val isWarningOnly = cloud.codeRotatedNotice == null &&
                        cloud.idTakenNotice == null &&
                        cloud.stepFailureMessage == null &&
                        cloud.relayWarning != null
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isWarningOnly) cs.tertiaryContainer else cs.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_step_notice"),
                    ) {
                        Text(
                            text = noticeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isWarningOnly) cs.onTertiaryContainer else cs.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenQr,
                        enabled = state.telemetry.serverRunning,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_qr_modal_button"),
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_qr_code), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("QR Code", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val msg = if (state.telemetry.syncCode.isNotBlank()) {
                                "Watch my LanCast stream:\n${state.telemetry.watchUrl}\nPairing code: ${state.telemetry.syncCode}"
                            } else {
                                "Watch my LanCast stream: ${state.telemetry.watchUrl}"
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, msg)
                            }
                            context.startActivity(Intent.createChooser(intent, "Send Watch Link"))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("share_watch_url_button"),
                    ) {
                        Icon(imageVector = Icons.Filled.Share, contentDescription = "Share link", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(state.telemetry.watchUrl))
                            runCatching { context.startActivity(intent) }
                        },
                        enabled = state.telemetry.serverRunning,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_watch_browser_button"),
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_open_in_new), contentDescription = "Preview in browser", modifier = Modifier.size(16.dp))
                    }
                }

                if (isLive || cloud.phase == CloudCastPhase.WAITING_VIDEO || cloud.activeRemotePeerId != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isLive) "Live · ${cloud.routeLabel}" else "Connected · ${cloud.routeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onDisconnectCloudCast,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cloud_disconnect_button"),
                        ) {
                            Text("Disconnect", maxLines = 1)
                        }
                    }
                }
            }
        }

        // 4. Audio Mixer (clean, focused)
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Audio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    Text(
                        text = if (state.isMirroring) state.telemetry.audioSourceLabel else "Ready",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = if (state.telemetry.audioPacketsSent > 0) cs.tertiary else cs.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(10.dp))

                AudioChannelRow(
                    title = "App & Media Sound",
                    subtitle = "Videos, games & music on your phone",
                    iconRes = if (cfg.systemMuted || !cfg.systemAudioEnabled) R.drawable.ic_volume_off else R.drawable.ic_volume_up,
                    enabled = cfg.systemAudioEnabled,
                    muted = cfg.systemMuted,
                    gain = cfg.systemGain,
                    peak = state.telemetry.audioPeakSystem,
                    accentColor = cs.primary,
                    toggleTag = "system_audio_toggle",
                    muteTag = "system_audio_mute",
                    sliderTag = "system_audio_gain_slider",
                    onToggleEnabled = onToggleSystemAudio,
                    onToggleMute = onToggleSystemMute,
                    onGainChange = onSystemGainChange,
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                Spacer(Modifier.height(12.dp))

                AudioChannelRow(
                    title = "Microphone",
                    subtitle = "Speak over your screen",
                    iconRes = if (cfg.micMuted || !cfg.micEnabled) R.drawable.ic_mic_off else R.drawable.ic_mic,
                    enabled = cfg.micEnabled,
                    muted = cfg.micMuted,
                    gain = cfg.micGain,
                    peak = state.telemetry.audioPeakMic,
                    accentColor = cs.tertiary,
                    toggleTag = "mic_audio_toggle",
                    muteTag = "mic_audio_mute",
                    sliderTag = "mic_audio_gain_slider",
                    onToggleEnabled = onToggleMicAudio,
                    onToggleMute = onToggleMicMute,
                    onGainChange = onMicGainChange,
                )
            }
        }
    }
}

@Composable
private fun AudioChannelRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    enabled: Boolean,
    muted: Boolean,
    gain: Float,
    peak: Float,
    accentColor: androidx.compose.ui.graphics.Color,
    toggleTag: String,
    muteTag: String,
    sliderTag: String,
    onToggleEnabled: () -> Unit,
    onToggleMute: () -> Unit,
    onGainChange: (Float) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                IconButton(
                    onClick = onToggleMute,
                    enabled = enabled,
                    modifier = Modifier.testTag(muteTag),
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = if (muted) "Unmute $title" else "Mute $title",
                        tint = if (enabled && !muted) accentColor else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (enabled) cs.onSurface else cs.onSurfaceVariant,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (!enabled || muted) "Muted" else "${(gain * 100).toInt()}%",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { onToggleEnabled() },
                    modifier = Modifier.testTag(toggleTag),
                )
            }
        }

        AnimatedVisibility(visible = enabled) {
            Column {
                Spacer(Modifier.height(4.dp))
                AudioVuBar(level = if (muted) 0f else peak, activeColor = accentColor)
                Slider(
                    value = gain,
                    onValueChange = onGainChange,
                    valueRange = 0f..1.5f,
                    modifier = Modifier.testTag(sliderTag),
                )
            }
        }
    }
}
