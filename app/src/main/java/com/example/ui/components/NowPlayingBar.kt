package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.model.BroadcastUiState
import com.example.model.CastMediaKind
import com.example.model.CastStreamMode
import com.example.model.SleepTimerPreset
import com.example.slides.ActivePresentationState
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LiveTallyRed
import com.example.util.NetworkUtils
import java.util.Locale

@Composable
fun NowPlayingBar(
    state: BroadcastUiState,
    presentation: ActivePresentationState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isLive = state.isMirroring || state.castPlayback.isActive || presentation.isActive
    if (!isLive) return

    val title: String
    val subtitle: String
    val iconRes: Int
    val showPlayPause: Boolean
    val isPlaying: Boolean
    val accentColor = when {
        state.isMirroring -> LiveTallyRed
        else -> cs.primary
    }

    when {
        state.isMirroring -> {
            title = "Screen Mirroring"
            subtitle = if (state.telemetry.viewerCount > 0) {
                "${state.telemetry.viewerCount} watching · Live"
            } else {
                "Waiting for a TV to join"
            }
            iconRes = R.drawable.ic_screen_share
            showPlayPause = false
            isPlaying = true
        }
        presentation.isActive -> {
            title = presentation.title.ifBlank { "Slides" }
            subtitle = "Slide ${presentation.currentIndex + 1} of ${presentation.slides.size.coerceAtLeast(1)}"
            iconRes = R.drawable.ic_description
            showPlayPause = false
            isPlaying = true
        }
        else -> {
            val pb = state.castPlayback
            title = pb.activeTitle.ifBlank { pb.activeMediaKind.label }
            val statusWord = if (pb.isPlaying) "Playing" else "Paused"
            val target = pb.targetDeviceName.ifBlank { "Browser TV" }
            subtitle = "$statusWord · $target"
            iconRes = when (pb.activeMediaKind) {
                CastMediaKind.VIDEO, CastMediaKind.YOUTUBE -> R.drawable.ic_tv
                CastMediaKind.AUDIO -> R.drawable.ic_audio_file
                CastMediaKind.IMAGE -> R.drawable.ic_photo
                CastMediaKind.PDF -> R.drawable.ic_description
                CastMediaKind.TEXT -> R.drawable.ic_tv
                CastMediaKind.WEBPAGE -> R.drawable.ic_language
            }
            showPlayPause = pb.activeMediaKind == CastMediaKind.VIDEO ||
                pb.activeMediaKind == CastMediaKind.YOUTUBE ||
                pb.activeMediaKind == CastMediaKind.AUDIO ||
                (pb.activeMediaKind == CastMediaKind.IMAGE && state.castQueue.size > 1)
            isPlaying = pb.isPlaying
        }
    }

    Surface(
        color = cs.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .testTag("now_playing_bar"),
    ) {
        Column {
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.sleepTimer != SleepTimerPreset.OFF && state.sleepRemainingSeconds > 0L) {
                            Text(
                                text = "· ${NetworkUtils.formatDuration(state.sleepRemainingSeconds)}",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = cs.primary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (showPlayPause) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("now_playing_play_pause_button"),
                    ) {
                        if (isPlaying) {
                            Icon(
                                painter = painterResource(R.drawable.ic_pause),
                                contentDescription = "Pause",
                                tint = cs.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play",
                                tint = cs.onSurface,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("now_playing_stop_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stop),
                        contentDescription = "Stop",
                        tint = cs.error,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: BroadcastUiState,
    onDismiss: () -> Unit,
    onStopMirror: () -> Unit,
    onStopCast: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSelectCastStreamMode: (CastStreamMode) -> Unit,
    onLocalPlayerLog: (String, String) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    onSkipQueueBy: (Int) -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    onClearQueue: () -> Unit,
    onSelectSleepTimer: (SleepTimerPreset) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
    onReloadWebPage: () -> Unit,
    onScreenMirrorInstead: (String) -> Unit,
    extraControls: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                )
                Button(
                    onClick = {
                        if (state.isMirroring) onStopMirror() else onStopCast()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("now_playing_sheet_stop_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stop),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Stop", maxLines = 1)
                }
            }

            if (state.isMirroring) {
                StudioCard(containerColor = cs.surfaceContainerHigh) {
                    Text(
                        text = "Screen Mirroring is live",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${state.telemetry.viewerCount} watching · ${state.telemetry.actualFps} fps · ${String.format(Locale.US, "%.1f Mbps", state.telemetry.bitrateMbps)}",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            if (state.castPlayback.isActive) {
                when (state.castPlayback.activeMediaKind) {
                    CastMediaKind.YOUTUBE -> {
                        YouTubeCastRemoteCard(
                            playback = state.castPlayback,
                            youtubeErrorMessage = state.linkCast.youtubeErrorMessage,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeek = onSeek,
                            onSkipBy = onSkipBy,
                            onVolumeChange = onVolumeChange,
                            onToggleMute = onToggleMute,
                            onStopCast = {
                                onStopCast()
                                onDismiss()
                            },
                            onScreenMirrorInstead = {
                                onDismiss()
                                onScreenMirrorInstead(state.castPlayback.activeStreamUrl.ifBlank { state.urlInput })
                            },
                        )
                    }
                    CastMediaKind.WEBPAGE -> {
                        WebPageCastRemoteCard(
                            playback = state.castPlayback,
                            isHttpTarget = state.linkCast.isHttpTarget ||
                                state.castPlayback.activeStreamUrl.startsWith("http://", ignoreCase = true),
                            onReload = onReloadWebPage,
                            onStopCast = {
                                onStopCast()
                                onDismiss()
                            },
                            onScreenMirrorInstead = {
                                onDismiss()
                                onScreenMirrorInstead(state.castPlayback.activeStreamUrl.ifBlank { state.urlInput })
                            },
                        )
                    }
                    CastMediaKind.VIDEO -> {
                        CastStreamModeSelector(
                            selectedMode = state.castStreamMode,
                            onSelectMode = onSelectCastStreamMode,
                        )
                        if (state.castStreamMode == CastStreamMode.PHONE_AND_CAST) {
                            EmbeddedCastPlayerCard(
                                playback = state.castPlayback,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeek = onSeek,
                                onVolumeChange = onVolumeChange,
                                onToggleMute = onToggleMute,
                                onStopCast = {
                                    onStopCast()
                                    onDismiss()
                                },
                                onLocalPlayerLog = onLocalPlayerLog,
                            )
                        } else {
                            CastRemoteControlCard(
                                playback = state.castPlayback,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeek = onSeek,
                                onSkipBy = onSkipBy,
                                onVolumeChange = onVolumeChange,
                                onToggleMute = onToggleMute,
                                onStopCast = {
                                    onStopCast()
                                    onDismiss()
                                },
                            )
                        }
                        PlaybackExtrasStrip(
                            speed = state.castPlayback.playbackSpeed,
                            loopEnabled = state.castPlayback.loopEnabled,
                            hasQueue = state.castQueue.size > 1,
                            onSelectSpeed = onSelectPlaybackSpeed,
                            onToggleLoop = onToggleLoop,
                            onPrev = { onSkipQueueBy(-1) },
                            onNext = { onSkipQueueBy(1) },
                        )
                    }
                    else -> {
                        ActiveNonVideoCastCard(
                            playback = state.castPlayback,
                            hasQueue = state.castQueue.size > 1,
                            slideshowLabel = state.slideshowInterval.label,
                            onTogglePlayPause = onTogglePlayPause,
                            onPrev = { onSkipQueueBy(-1) },
                            onNext = { onSkipQueueBy(1) },
                            onToggleLoop = onToggleLoop,
                            onStopCast = {
                                onStopCast()
                                onDismiss()
                            },
                            onAdjustBoardTimer = onAdjustBoardTimer,
                        )
                    }
                }
            }

            extraControls?.invoke()

            // Sleep Timer (prominent inside Now Playing)
            StudioCard(containerColor = cs.surfaceContainerHigh) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Sleep Timer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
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
                                .testTag("now_playing_sleep_${preset.name.lowercase(Locale.US)}"),
                        )
                    }
                }
            }

            // Queue
            if (state.castQueue.isNotEmpty()) {
                CastQueueCard(
                    queue = state.castQueue,
                    currentIndex = state.currentQueueIndex,
                    onPlayIndex = onPlayQueueIndex,
                    onRemove = onRemoveQueueItem,
                    onClearAll = onClearQueue,
                )
            }
        }
    }
}
