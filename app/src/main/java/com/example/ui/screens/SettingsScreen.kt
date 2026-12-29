package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AudioQualityPreset
import com.example.model.BroadcastUiState
import com.example.model.FrameRatePreset
import com.example.model.GraceWindowPreset
import com.example.model.ResolutionPreset
import com.example.model.SleepTimerPreset
import com.example.model.SlideshowIntervalPreset
import com.example.model.TransportMode
import com.example.ui.components.BackendDiagnosticsCard
import com.example.ui.components.ConnectedDevicesCard
import com.example.ui.components.DiagnosticLogsCard
import com.example.ui.components.NetlifyFallbackCard
import com.example.ui.components.ResilienceCard
import com.example.ui.components.StudioCard
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.JetBrainsMono
import com.example.util.NetworkUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: BroadcastUiState,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSavePin: (Boolean, String) -> Unit,
    onClearPin: () -> Unit,
    onSelectAudioQuality: (AudioQualityPreset) -> Unit,
    onToggleSoftLimiter: () -> Unit,
    onToggleReceiverOffload: () -> Unit,
    onSelectResolution: (ResolutionPreset) -> Unit,
    onSelectFrameRate: (FrameRatePreset) -> Unit,
    onChangeBitrate: (Float) -> Unit,
    onToggleRedundantStreaming: () -> Unit,
    onSelectTransportMode: (TransportMode) -> Unit,
    onToggleMultiDeviceOptimizer: () -> Unit,
    onToggleStunFallback: () -> Unit,
    onToggleAutoReconnect: () -> Unit,
    onSelectGraceWindow: (GraceWindowPreset) -> Unit,
    onToggleKeepWifiAwake: () -> Unit,
    onForceRestartServer: () -> Unit,
    onKickClient: (String) -> Unit,
    onGenerateManualOffer: () -> Unit,
    onAcceptManualAnswer: (String) -> Unit,
    onToggleDiagnostics: () -> Unit,
    onClearLogs: () -> Unit,
    onResetDefaults: () -> Unit,
    onSelectSlideshowInterval: (SlideshowIntervalPreset) -> Unit,
    onSelectSleepTimer: (SleepTimerPreset) -> Unit,
    onToggleKeepScreenAwake: () -> Unit,
    onToggleDefaultLoop: () -> Unit,
    onSelectDefaultSpeed: (Float) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val cfg = state.mirrorConfig
    val sec = state.securityConfig

    var pinDraft by remember { mutableStateOf(sec.accessPin) }
    var pinError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sec.accessPin, sec.pinEnabled) {
        if (pinDraft.isEmpty() && sec.accessPin.isNotEmpty()) {
            pinDraft = sec.accessPin
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Optional Custom Access PIN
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
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Access PIN",
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sec.isLockActive) cs.primaryContainer else cs.surfaceContainerHighest)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (sec.isLockActive) "PIN On" else "Off",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (sec.isLockActive) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        )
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
                            text = "Require PIN on /watch",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                        )
                        Text(
                            text = if (sec.isLockActive) {
                                "Viewers on Wi-Fi must enter your 4–6 digit PIN to watch."
                            } else {
                                "Off by default. Anyone on your Wi-Fi can open /watch."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = sec.pinEnabled,
                        onCheckedChange = { enable ->
                            pinError = null
                            if (!enable) {
                                onSavePin(false, pinDraft)
                            } else if (pinDraft.length in 4..6) {
                                onSavePin(true, pinDraft)
                            } else if (sec.isPinValid) {
                                pinDraft = sec.accessPin
                                onSavePin(true, sec.accessPin)
                            } else {
                                pinError = "Enter a 4–6 digit PIN below and tap Save."
                            }
                        },
                        modifier = Modifier.testTag("settings_pin_toggle"),
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { raw ->
                        pinDraft = raw.filter { it.isDigit() }.take(6)
                        pinError = null
                    },
                    label = { Text("4–6 digit PIN") },
                    placeholder = { Text("e.g. 2468") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = MaterialTheme.shapes.medium,
                    isError = pinError != null,
                    supportingText = pinError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_pin_input"),
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            if (pinDraft.length in 4..6) {
                                pinError = null
                                onSavePin(true, pinDraft)
                            } else {
                                pinError = "PIN must be 4 to 6 digits."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_pin_save_button"),
                    ) {
                        Text(if (sec.isLockActive) "Update PIN" else "Save & Enable", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            pinDraft = ""
                            pinError = null
                            onClearPin()
                        },
                        enabled = sec.pinEnabled || sec.accessPin.isNotEmpty() || pinDraft.isNotEmpty(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_pin_clear_button"),
                    ) {
                        Text("Clear", maxLines = 1)
                    }
                }
            }
        }

        // 2. Audio Quality Presets & Soft Limiter
        item {
            StudioCard {
                SectionHeader(
                    iconRes = R.drawable.ic_graphic_eq,
                    title = "Audio Quality",
                    tint = cs.tertiary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Higher sample rate and stereo capture eliminate boxed sound. Lower preset helps on congested Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AudioQualityPreset.entries.forEachIndexed { index, preset ->
                        val shortLabel = when (preset) {
                            AudioQualityPreset.HIFI_48K_STEREO -> "48k Stereo"
                            AudioQualityPreset.BALANCED_44K_STEREO -> "44.1k"
                            AudioQualityPreset.VOICE_24K_MONO -> "24k Mono"
                        }
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = AudioQualityPreset.entries.size,
                            ),
                            selected = cfg.audioQuality == preset,
                            onClick = { onSelectAudioQuality(preset) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_audio_${preset.name.lowercase(Locale.US)}"),
                        ) {
                            Text(shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = cfg.audioQuality.detail,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.primary,
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                Spacer(Modifier.height(12.dp))

                SwitchSettingRow(
                    title = "Soft Limiter",
                    subtitle = "Prevents harsh clipping on loud peaks",
                    checked = cfg.softLimiterEnabled,
                    onToggle = onToggleSoftLimiter,
                    testTag = "settings_soft_limiter_switch",
                )
            }
        }

        // 3. Battery & PC-Only Graphics Offload
        item {
            StudioCard {
                SectionHeader(
                    iconRes = R.drawable.ic_battery_saver,
                    title = "PC-Only Graphics Offload",
                    tint = cs.secondary,
                )
                Spacer(Modifier.height(12.dp))

                SwitchSettingRow(
                    title = "PC-Only Upscaling & Smoothing",
                    subtitle = "Off by default. When enabled, runs receiver-side canvas upscaling ONLY on desktop/PC browsers; Smart TVs and phones always use lightweight native playback.",
                    checked = cfg.receiverOffloadEnabled,
                    onToggle = onToggleReceiverOffload,
                    testTag = "settings_receiver_offload_switch",
                )

                Spacer(Modifier.height(10.dp))
                val hasTv = state.resilienceTelemetry.tvViewers > 0
                val effectiveRes = cfg.effectiveCaptureResolution(hasTvViewer = hasTv)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(cs.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (hasTv) "TV detected (native safe)" else "Active capture",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                    )
                    Text(
                        text = when {
                            cfg.receiverOffloadEnabled && hasTv -> "${effectiveRes.label} · TV safe"
                            cfg.receiverOffloadEnabled -> "${effectiveRes.label} → PC upscale"
                            else -> effectiveRes.label
                        },
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = if (cfg.receiverOffloadEnabled && !hasTv) cs.secondary else cs.onSurface,
                    )
                }
            }
        }

        // 4. Video Defaults
        item {
            StudioCard {
                SectionHeader(
                    iconRes = R.drawable.ic_tune,
                    title = "Video Defaults",
                    tint = cs.primary,
                )
                Spacer(Modifier.height(12.dp))

                Text("RESOLUTION", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ResolutionPreset.entries.forEachIndexed { index, preset ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ResolutionPreset.entries.size,
                            ),
                            selected = cfg.resolution == preset,
                            enabled = !cfg.receiverOffloadEnabled,
                            onClick = { onSelectResolution(preset) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_res_${preset.name.lowercase(Locale.US)}"),
                        ) {
                            Text(preset.label, maxLines = 1)
                        }
                    }
                }
                if (cfg.receiverOffloadEnabled) {
                    Spacer(Modifier.height(6.dp))
                    val hasTv = state.resilienceTelemetry.tvViewers > 0
                    Text(
                        text = if (hasTv) {
                            "Serving a TV right now — capturing at ${cfg.resolution.label} for crisp native playback."
                        } else {
                            "Drops to 480p when serving PCs/browsers without a TV connected."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.secondary,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text("FRAME RATE", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    FrameRatePreset.entries.forEachIndexed { index, preset ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = FrameRatePreset.entries.size,
                            ),
                            selected = cfg.frameRate == preset,
                            onClick = { onSelectFrameRate(preset) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_fps_${preset.fps}"),
                        ) {
                            Text(preset.label, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("TARGET BITRATE", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text(
                        text = String.format(Locale.US, "%.1f Mbps · Q%d", cfg.bitrateMbps, cfg.jpegQuality),
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = cs.primary,
                    )
                }
                Slider(
                    value = cfg.bitrateMbps,
                    onValueChange = onChangeBitrate,
                    valueRange = 1f..12f,
                    modifier = Modifier.testTag("settings_bitrate_slider"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onResetDefaults,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_reset_defaults_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_restart),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Reset to Recommended Defaults", maxLines = 1)
                }
            }
        }

        // 5. Connected Devices (multi-device control)
        item {
            ConnectedDevicesCard(
                clients = state.connectedClients,
                onKickClient = onKickClient,
            )
        }

        // 6. Netlify Fallback & Serverless WebRTC Room Sync
        item {
            NetlifyFallbackCard(
                syncCode = state.telemetry.syncCode,
                manualOfferCode = state.manualOfferCode,
                isGeneratingOffer = state.isGeneratingOffer,
                onGenerateOffer = onGenerateManualOffer,
                onAcceptAnswer = onAcceptManualAnswer,
                onMessage = onMessage,
            )
        }

        // 7. Transport, Multi-Device Optimizer & Resilience
        item {
            ResilienceCard(
                config = state.resilienceConfig,
                telemetry = state.resilienceTelemetry,
                onToggleRedundantStreaming = onToggleRedundantStreaming,
                onSelectTransportMode = onSelectTransportMode,
                onToggleMultiDeviceOptimizer = onToggleMultiDeviceOptimizer,
                onToggleStunFallback = onToggleStunFallback,
                onToggleAutoReconnect = onToggleAutoReconnect,
                onSelectGraceWindow = onSelectGraceWindow,
                onToggleKeepWifiAwake = onToggleKeepWifiAwake,
                onForceRestartServer = onForceRestartServer,
            )
        }

        // 8. Backend Diagnostics (sparkline + heap + event log)
        item {
            BackendDiagnosticsCard(
                telemetry = state.resilienceTelemetry,
                bitrateHistory = state.bitrateHistory,
                events = state.serverEvents,
            )
        }

        // 9. Opt-in Diagnostic Logs (App + Receiver)
        item {
            DiagnosticLogsCard(
                state = state,
                onToggleDiagnostics = onToggleDiagnostics,
                onClearLogs = onClearLogs,
                onMessage = onMessage,
            )
        }

        // 10. Playback & Session Extras
        item {
            StudioCard {
                SectionHeader(
                    iconRes = R.drawable.ic_tune,
                    title = "Playback & Session Extras",
                    tint = cs.secondary,
                )
                Spacer(Modifier.height(12.dp))

                SwitchSettingRow(
                    title = "Keep Phone Screen Awake",
                    subtitle = "Prevents display sleep while mirroring or casting",
                    checked = state.keepScreenAwake,
                    onToggle = onToggleKeepScreenAwake,
                    testTag = "settings_keep_awake_switch",
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                Spacer(Modifier.height(12.dp))

                SwitchSettingRow(
                    title = "Default Loop / Repeat",
                    subtitle = "Automatically repeat videos, audio tracks, and photo slideshows",
                    checked = state.defaultLoopEnabled,
                    onToggle = onToggleDefaultLoop,
                    testTag = "settings_default_loop_switch",
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("SLEEP TIMER", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    if (state.sleepTimer != SleepTimerPreset.OFF && state.sleepRemainingSeconds > 0L) {
                        Text(
                            text = "Stops in ${NetworkUtils.formatDuration(state.sleepRemainingSeconds)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = cs.primary,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SleepTimerPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.sleepTimer == preset,
                            onClick = { onSelectSleepTimer(preset) },
                            label = { Text(preset.label, maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_sleep_${preset.name.lowercase(Locale.US)}"),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("PHOTO SLIDESHOW INTERVAL", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SlideshowIntervalPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.slideshowInterval == preset,
                            onClick = { onSelectSlideshowInterval(preset) },
                            label = { Text(preset.label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("DEFAULT PLAYBACK SPEED", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val lbl = if (spd == 1.0f) "1×" else if (spd == 2.0f) "2×" else "${spd}×"
                        FilterChip(
                            selected = kotlin.math.abs(state.defaultPlaybackSpeed - spd) < 0.05f,
                            onClick = { onSelectDefaultSpeed(spd) },
                            label = { Text(lbl, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }

        // 11. Appearance
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isDarkTheme) R.drawable.ic_dark_mode else R.drawable.ic_light_mode,
                            ),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "Dark Theme",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                            )
                            Text(
                                text = if (isDarkTheme) "Using dark Material 3 palette" else "Using light Material 3 palette",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = { onToggleTheme() },
                        modifier = Modifier.testTag("settings_theme_switch"),
                    )
                }
            }
        }

        // 12. App Version & About
        item {
            StudioCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_lancast_logo),
                        contentDescription = "LanCast logo",
                        modifier = Modifier
                            .size(28.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                    )
                    Text(
                        text = "About LanCast",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                    )
                }
                Spacer(Modifier.height(10.dp))
                val versionLabel = if (state.appVersionName.isNotBlank()) {
                    "v${state.appVersionName} (Build ${state.appVersionCode})"
                } else {
                    "Version info unavailable"
                }
                val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("App Version", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Text(
                        text = versionLabel,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = cs.primary,
                        modifier = Modifier.testTag("settings_app_version_text"),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Server Port", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Text(
                        text = ":${state.telemetry.serverPort}",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = cs.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = deviceLabel,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        val info = "LanCast $versionLabel\n$deviceLabel\nLAN: ${state.telemetry.watchUrl}\nTransport: ${state.resilienceConfig.transportMode.name}"
                        copyToClipboard(context, info)
                        onMessage("Copied version info.")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_copy_version_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_copy),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Version Info", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    iconRes: Int,
    title: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SwitchSettingRow(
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
