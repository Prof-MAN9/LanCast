package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import com.example.R
import com.example.model.BroadcastUiState
import com.example.model.CloudCastPhase
import com.example.ui.components.AudioVuBar
import com.example.ui.components.CastStatusGraphic
import com.example.ui.components.StudioCard
import com.example.ui.components.TelemetryStrip
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.JetBrainsMono
import com.example.webrtc.PeerJsSignalingClient
import java.util.Locale

@Composable
fun ScreenStreamScreen(
    state: BroadcastUiState,
    onStartMirrorClick: () -> Unit,
    onStopMirrorClick: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenQr: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSystemAudio: () -> Unit,
    onToggleMicAudio: () -> Unit,
    onSystemGainChange: (Float) -> Unit,
    onMicGainChange: (Float) -> Unit,
    onToggleSystemMute: () -> Unit,
    onToggleMicMute: () -> Unit,
    onCloudTargetCodeChange: (String) -> Unit,
    onCastToCloudCode: (String) -> Unit,
    onDisconnectCloudCast: () -> Unit,
    onRegenerateCloudCode: () -> Unit,
    onReconnectCloudHost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val cfg = state.mirrorConfig
    var quickGuideDismissed by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 0. Friendly 3-Step Quick Guide (auto-hides once viewers join or dismissed)
        item {
            AnimatedVisibility(
                visible = !quickGuideDismissed && !state.isMirroring && state.telemetry.viewerCount == 0,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = cs.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick Start",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "1. Same Wi-Fi  ·  2. Open link, QR, or 6-digit code on TV/PC  ·  3. Tap Start Mirroring",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onPrimaryContainer.copy(alpha = 0.88f),
                            )
                        }
                        IconButton(
                            onClick = { quickGuideDismissed = true },
                            modifier = Modifier.testTag("dismiss_quick_guide_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss quick start tip",
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        // 1. Minimal Casting Status Graphic (replaces live screen mirror preview)
        item {
            ElevatedCard(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = cs.surfaceContainerLow,
                ),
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.isMirroring) {
                        Button(
                            onClick = onStopMirrorClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("stop_mirror_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_stop),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Stop Broadcast", maxLines = 1)
                        }
                    } else {
                        Button(
                            onClick = onStartMirrorClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("start_mirror_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Start Mirroring", maxLines = 1)
                        }
                    }

                    FilledTonalButton(
                        onClick = onOpenQr,
                        enabled = state.telemetry.serverRunning,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hero_pair_screen_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Pair Screen", maxLines = 1)
                    }
                }
            }
        }

        // 2. Connect a Screen & Live Session Stats Card
        item {
            StudioCard {
                AnimatedVisibility(
                    visible = state.isMirroring || state.telemetry.viewerCount > 0 || state.castPlayback.isActive,
                ) {
                    Column {
                        TelemetryStrip(telemetry = state.telemetry)
                        Spacer(Modifier.height(14.dp))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(cs.surfaceContainerHigh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LOCAL WATCH URL",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = state.telemetry.watchUrl,
                            fontFamily = JetBrainsMono,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (state.telemetry.pinRequired) {
                        Row(
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(cs.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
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
                                text = "PIN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onPrimaryContainer,
                            )
                        }
                    }
                }

                if (state.telemetry.syncCode.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(cs.surfaceContainerHighest)
                            .clickable {
                                copyToClipboard(context, state.telemetry.syncCode)
                                onCopyUrl("Copied Pairing Code ${state.telemetry.syncCode}")
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("copy_sync_code_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "PAIRING CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                            Text(
                                text = state.telemetry.syncCode,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.sp,
                                color = cs.primary,
                            )
                        }
                        val rtcCount = state.telemetry.webRtcViewers
                        val pcCount = state.resilienceTelemetry.pcViewers
                        val tvCount = state.resilienceTelemetry.tvViewers
                        Text(
                            text = if (state.telemetry.viewerCount > 0) {
                                "RTC $rtcCount · PC $pcCount · TV $tvCount"
                            } else {
                                "Tap to copy"
                            },
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            copyToClipboard(context, state.telemetry.watchUrl)
                            onCopyUrl("Copied ${state.telemetry.watchUrl}")
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_watch_url_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Link", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val msg = if (state.telemetry.syncCode.isNotBlank()) {
                                "Watch my LanCast stream on the same Wi-Fi:\n${state.telemetry.watchUrl}\nPairing code: ${state.telemetry.syncCode}"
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
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share link",
                            modifier = Modifier.size(16.dp),
                        )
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
                        Icon(
                            painter = painterResource(R.drawable.ic_open_in_new),
                            contentDescription = "Preview in browser",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenQr,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_qr_modal_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code),
                            contentDescription = "Open QR code",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // 2b. Cross-Network Cloud Cast (PeerJS + Metered TURN Two-Way Pairing)
        item {
            val cloud = state.cloudCast
            val isLive = cloud.phase == CloudCastPhase.LIVE
            val isConnecting = cloud.phase == CloudCastPhase.CONNECTING ||
                cloud.phase == CloudCastPhase.FETCHING_TURN ||
                cloud.phase == CloudCastPhase.REGISTERING
            val badgeBg = when (cloud.phase) {
                CloudCastPhase.LIVE -> cs.primaryContainer
                CloudCastPhase.WAITING -> cs.secondaryContainer
                CloudCastPhase.CONNECTING, CloudCastPhase.FETCHING_TURN, CloudCastPhase.REGISTERING -> cs.tertiaryContainer
                CloudCastPhase.ERROR -> cs.errorContainer
                CloudCastPhase.DISCONNECTED -> cs.surfaceContainerHighest
            }
            val badgeFg = when (cloud.phase) {
                CloudCastPhase.LIVE -> cs.onPrimaryContainer
                CloudCastPhase.WAITING -> cs.onSecondaryContainer
                CloudCastPhase.CONNECTING, CloudCastPhase.FETCHING_TURN, CloudCastPhase.REGISTERING -> cs.onTertiaryContainer
                CloudCastPhase.ERROR -> cs.onErrorContainer
                CloudCastPhase.DISCONNECTED -> cs.onSurfaceVariant
            }

            StudioCard {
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
                            painter = painterResource(R.drawable.ic_language),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "Cross-Network Cast",
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface,
                            )
                            Text(
                                text = "PeerJS Cloud + Metered TURN",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        color = badgeBg,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = if (isLive) "Live · ${cloud.routeLabel}" else cloud.statusText,
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Android's own 6-digit PeerJS Receiver ID for two-way inbound connections
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YOUR 6-DIGIT CLOUD CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = PeerJsSignalingClient.formatDisplayCode(cloud.pairingCode.ifBlank { "------" }),
                                fontFamily = JetBrainsMono,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp,
                                color = cs.primary,
                            )
                            Text(
                                text = cloud.hostPeerId.ifBlank { "${PeerJsSignalingClient.PEER_PREFIX}..." },
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (cloud.pairingCode.isNotBlank()) {
                                        copyToClipboard(context, cloud.pairingCode)
                                        onCopyUrl("Copied Cloud Code ${cloud.pairingCode}")
                                    }
                                },
                                modifier = Modifier.testTag("cloud_copy_code_button"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_copy),
                                    contentDescription = "Copy 6-digit cloud code",
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (cloud.phase == CloudCastPhase.DISCONNECTED || cloud.phase == CloudCastPhase.ERROR) {
                                        onReconnectCloudHost()
                                    } else {
                                        onRegenerateCloudCode()
                                    }
                                },
                                modifier = Modifier.testTag("cloud_refresh_code_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh cloud pairing code",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Outbound cast TO another receiver's 6-digit code
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = cloud.targetCodeInput,
                        onValueChange = onCloudTargetCodeChange,
                        label = { Text("Receiver 6-digit code") },
                        placeholder = { Text("849201") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_target_code_input"),
                    )
                    if (isLive || isConnecting || cloud.activeRemotePeerId != null) {
                        Button(
                            onClick = onDisconnectCloudCast,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError,
                            ),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("cloud_disconnect_button"),
                        ) {
                            Text("Stop", maxLines = 1)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { onCastToCloudCode(cloud.targetCodeInput) },
                            enabled = cloud.targetCodeInput.length == 6,
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("cloud_cast_button"),
                        ) {
                            Text("Cast", maxLines = 1)
                        }
                    }
                }

                if (!cloud.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = cloud.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error,
                    )
                }
            }
        }

        // 3. Audio Mixer Card
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_graphic_eq),
                            contentDescription = null,
                            tint = cs.tertiary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Audio Mixer",
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = cfg.audioQuality.label,
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                        )
                        Text(
                            text = if (state.isMirroring) {
                                "${state.telemetry.audioSourceLabel} · Live"
                            } else {
                                "Synced live with your screen"
                            },
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = if (state.telemetry.audioPacketsSent > 0) cs.tertiary else cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // App & Media Sound
                AudioChannelRow(
                    title = "App & Media Sound",
                    subtitle = "Games, videos & music from your phone",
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

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                Spacer(Modifier.height(14.dp))

                // Microphone Audio
                AudioChannelRow(
                    title = "Microphone Voice",
                    subtitle = "Talk or narrate over your broadcast",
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

        // 4. Compact Settings Summary Footer
        item {
            val transportLabel = when (state.resilienceConfig.transportMode) {
                com.example.model.TransportMode.MJPEG_LEGACY -> "MJPEG"
                com.example.model.TransportMode.WEBRTC_AUTO -> "WebRTC+"
                com.example.model.TransportMode.WEBRTC_ONLY -> "WebRTC"
            }
            val hasTv = state.resilienceTelemetry.tvViewers > 0
            val parts = buildList {
                add(transportLabel)
                add(cfg.audioQuality.label)
                add(cfg.effectiveCaptureResolution(hasTvViewer = hasTv).label)
                add(cfg.frameRate.label)
                if (cfg.receiverOffloadEnabled) add("PC Offload")
                if (state.telemetry.pinRequired) add("PIN On")
            }
            Surface(
                shape = MaterialTheme.shapes.large,
                color = cs.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenSettings)
                    .testTag("mirror_open_settings_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "Stream & PIN Settings",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                            )
                            Text(
                                text = parts.joinToString(" · "),
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = "Configure",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                    )
                }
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
                        style = MaterialTheme.typography.titleMedium,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (!enabled || muted) "Muted" else "${(gain * 100).toInt()}%",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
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
