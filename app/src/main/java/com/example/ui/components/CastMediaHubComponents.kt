package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoardConfig
import com.example.model.BoardEmbedHelper
import com.example.model.BoardTimerMode
import com.example.model.CastMediaKind
import com.example.model.CastPlaybackState
import com.example.model.CastQueueItem
import com.example.model.SlideshowIntervalPreset
import com.example.ui.theme.JetBrainsMono
import com.example.util.NetworkUtils

@Composable
fun LocalFilesPickerCard(
    addPickedToQueue: Boolean,
    slideshowInterval: SlideshowIntervalPreset,
    onToggleAddToQueue: () -> Unit,
    onSelectSlideshowInterval: (SlideshowIntervalPreset) -> Unit,
    onPickVideo: () -> Unit,
    onPickPhotos: () -> Unit,
    onPickAudio: () -> Unit,
    onPickDocument: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    StudioCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_description),
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Cast Local Files",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Stream videos, photo slideshows, music, or PDF documents straight from your phone over Wi-Fi.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MediaTileButton(
                title = "Video",
                subtitle = "MP4 · MKV · MOV",
                iconRes = R.drawable.ic_tv,
                onClick = onPickVideo,
                testTag = "cast_pick_video_button",
                modifier = Modifier.weight(1f),
            )
            MediaTileButton(
                title = "Photos",
                subtitle = "Single or slideshow",
                iconRes = R.drawable.ic_photo,
                onClick = onPickPhotos,
                testTag = "cast_pick_photos_button",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MediaTileButton(
                title = "Audio",
                subtitle = "MP3 · M4A · WAV",
                iconRes = R.drawable.ic_audio_file,
                onClick = onPickAudio,
                testTag = "cast_pick_audio_button",
                modifier = Modifier.weight(1f),
            )
            MediaTileButton(
                title = "PDF / File",
                subtitle = "Docs · Notes · HTML",
                iconRes = R.drawable.ic_description,
                onClick = onPickDocument,
                testTag = "cast_pick_doc_button",
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Queue instead of interrupting", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                Text("Append newly picked items to Up Next while casting", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Switch(
                checked = addPickedToQueue,
                onCheckedChange = { onToggleAddToQueue() },
                modifier = Modifier.testTag("cast_queue_mode_switch"),
            )
        }

        Spacer(Modifier.height(10.dp))
        Text("SLIDESHOW INTERVAL", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SlideshowIntervalPreset.entries.forEach { preset ->
                FilterChip(
                    selected = slideshowInterval == preset,
                    onClick = { onSelectSlideshowInterval(preset) },
                    label = { Text(preset.label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@Composable
fun CloudPresentationsCard(
    onOpenGoogleDrive: () -> Unit,
    onOpenOneDrive: () -> Unit,
    onEmbedPresentationLink: (url: String, label: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var shareUrl by remember { mutableStateOf("") }
    var deckLabel by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }

    val normalizedPreview = remember(shareUrl) {
        if (shareUrl.isBlank()) "" else BoardEmbedHelper.toEmbedUrl(shareUrl)
    }
    val detectedProvider = remember(normalizedPreview) {
        if (normalizedPreview.isBlank()) null else BoardEmbedHelper.detectProvider(normalizedPreview)
    }

    StudioCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_link),
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Cloud Presentations",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Open slides and PDFs from Google Drive or Microsoft OneDrive using Android's file picker — or paste a share link to embed directly on the Board.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MediaTileButton(
                title = "Google Drive",
                subtitle = "PDF · Slides · PPTX",
                iconRes = R.drawable.ic_description,
                onClick = onOpenGoogleDrive,
                testTag = "cast_connect_gdrive_button",
                modifier = Modifier.weight(1f),
            )
            MediaTileButton(
                title = "OneDrive",
                subtitle = "PowerPoint · PDF",
                iconRes = R.drawable.ic_description,
                onClick = onOpenOneDrive,
                testTag = "cast_connect_onedrive_button",
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
        Spacer(Modifier.height(12.dp))

        Text(
            text = "EMBED SHARE LINK ON BOARD",
            style = MaterialTheme.typography.labelSmall,
            color = cs.primary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = shareUrl,
            onValueChange = {
                shareUrl = it
                urlError = null
            },
            label = { Text("Google Slides, OneDrive, or web link") },
            placeholder = { Text("https://docs.google.com/presentation/d/…") },
            singleLine = true,
            isError = urlError != null,
            supportingText = when {
                urlError != null -> {
                    { Text(urlError.orEmpty()) }
                }
                detectedProvider != null -> {
                    { Text("Detected: $detectedProvider · auto-formatted for TV embed") }
                }
                else -> null
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cast_cloud_embed_url_input"),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = deckLabel,
            onValueChange = { deckLabel = it.take(40) },
            label = { Text("Deck Title (optional)") },
            placeholder = { Text("Q4 Product Review") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cast_cloud_embed_label_input"),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val safe = BoardEmbedHelper.toEmbedUrl(shareUrl)
                if (safe.isBlank()) {
                    urlError = "Enter a valid http:// or https:// share link"
                } else {
                    urlError = null
                    onEmbedPresentationLink(safe, deckLabel.trim())
                    shareUrl = ""
                    deckLabel = ""
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("cast_cloud_embed_open_button"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tv),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Embed on Board", maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Set Google Slides or PowerPoint sharing to 'Anyone with the link' — no Google or Microsoft account login required.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.85f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun MediaTileButton(
    title: String,
    subtitle: String,
    iconRes: Int,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = cs.surfaceContainerHigh,
        tonalElevation = 1.dp,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveNonVideoCastCard(
    playback: CastPlaybackState,
    hasQueue: Boolean,
    slideshowLabel: String,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleLoop: () -> Unit,
    onStopCast: () -> Unit,
    onAdjustBoardTimer: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val iconRes = when (playback.activeMediaKind) {
        CastMediaKind.AUDIO -> R.drawable.ic_audio_file
        CastMediaKind.IMAGE -> R.drawable.ic_photo
        CastMediaKind.PDF -> R.drawable.ic_description
        CastMediaKind.TEXT -> R.drawable.ic_tv
        CastMediaKind.VIDEO -> R.drawable.ic_cast_connected
        CastMediaKind.YOUTUBE -> R.drawable.ic_cast_connected
        CastMediaKind.WEBPAGE -> R.drawable.ic_language
    }
    StudioCard(
        modifier = modifier,
        containerColor = cs.secondaryContainer.copy(alpha = 0.45f),
        borderColor = cs.secondary.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(cs.secondary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = playback.activeMediaKind.label,
                    tint = cs.onSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.activeTitle.ifBlank { playback.activeMediaKind.label },
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    append(playback.activeMediaKind.label)
                    if (playback.activeMediaKind == CastMediaKind.IMAGE) {
                        append(" · Slideshow $slideshowLabel")
                    }
                    append(" · ${playback.targetDeviceName}")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (playback.activeMediaKind == CastMediaKind.TEXT) {
            if (playback.boardBody.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = playback.boardBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val boardCfg = remember(playback.boardConfigJson) {
                BoardConfig.fromJsonString(playback.boardConfigJson)
            }
            if (boardCfg != null && (boardCfg.timerMode.isCountdownLike || boardCfg.timerMode == BoardTimerMode.STOPWATCH)) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (boardCfg.timerMode.isCountdownLike) {
                        FilledTonalButton(
                            onClick = { onAdjustBoardTimer("add60") },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("board_timer_add60_button"),
                        ) {
                            Text("+1m", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { onAdjustBoardTimer("add300") },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("board_timer_add300_button"),
                        ) {
                            Text("+5m", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onAdjustBoardTimer("start_now") },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("board_timer_start_now_button"),
                        ) {
                            Text("Start now", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { onAdjustBoardTimer("toggle") },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("board_timer_toggle_button"),
                    ) {
                        Text(if (boardCfg.timerRunning) "Pause" else "Resume", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onAdjustBoardTimer("reset") },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("board_timer_reset_button"),
                    ) {
                        Text("Reset", maxLines = 1)
                    }
                }
            }
            if (boardCfg != null && boardCfg.isNumericServing()) {
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { onAdjustBoardTimer("serving_inc") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("board_serving_inc_button"),
                ) {
                    Text("+1 Next (${boardCfg.title.trim()})", maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasQueue) {
                OutlinedButton(
                    onClick = onPrev,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cast_queue_prev_button"),
                ) {
                    Text("Prev", maxLines = 1)
                }
            }
            if (playback.activeMediaKind == CastMediaKind.AUDIO || playback.activeMediaKind == CastMediaKind.IMAGE) {
                Button(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("cast_nonvideo_playpause_button"),
                ) {
                    if (playback.isPlaying) {
                        Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pause", maxLines = 1)
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play", maxLines = 1)
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (hasQueue) {
                OutlinedButton(
                    onClick = onNext,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cast_queue_next_button"),
                ) {
                    Text("Next", maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = playback.loopEnabled,
                onClick = onToggleLoop,
                label = { Text(if (playback.loopEnabled) "Loop: On" else "Loop: Off") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            Spacer(Modifier.weight(1f))
            FilledTonalButton(
                onClick = onStopCast,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cast_nonvideo_stop_button"),
            ) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", maxLines = 1)
            }
        }
    }
}

@Composable
fun YouTubeCastRemoteCard(
    playback: CastPlaybackState,
    youtubeErrorMessage: String?,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onStopCast: () -> Unit,
    onScreenMirrorInstead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    StudioCard(
        modifier = modifier,
        containerColor = cs.secondaryContainer.copy(alpha = 0.55f),
        borderColor = cs.secondary.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(cs.secondary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_cast_connected),
                    contentDescription = "YouTube",
                    tint = cs.onSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.activeTitle.ifBlank { "YouTube" },
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Official YouTube Player · ${playback.targetDeviceName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = cs.primaryContainer,
            ) {
                Text(
                    text = "YOUTUBE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (!youtubeErrorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.errorContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("youtube_error_banner"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_error_outline),
                            contentDescription = null,
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = youtubeErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer,
                        )
                    }
                    OutlinedButton(
                        onClick = onScreenMirrorInstead,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("youtube_error_mirror_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_screen_share),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Screen mirror instead", maxLines = 1)
                    }
                    Text(
                        text = "Protected video (like Netflix) may appear black when mirrored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                    )
                }
            }
        }

        if (playback.durationSeconds > 0L) {
            Spacer(Modifier.height(12.dp))
            Slider(
                value = playback.positionSeconds.toFloat().coerceIn(0f, playback.durationSeconds.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..playback.durationSeconds.toFloat().coerceAtLeast(1f),
                modifier = Modifier.testTag("youtube_seek_slider"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    NetworkUtils.formatDuration(playback.positionSeconds),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                )
                Text(
                    NetworkUtils.formatDuration(playback.durationSeconds),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { onSkipBy(-10L) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("youtube_rewind_10_button"),
            ) {
                Text("-10s", fontWeight = FontWeight.SemiBold)
            }
            FilledTonalIconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(60.dp)
                    .testTag("youtube_play_pause_button"),
            ) {
                if (playback.isPlaying) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = "Pause", modifier = Modifier.size(28.dp))
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play", modifier = Modifier.size(30.dp))
                }
            }
            FilledTonalButton(
                onClick = { onSkipBy(10L) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("youtube_forward_10_button"),
            ) {
                Text("+10s", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("youtube_mute_button"),
            ) {
                Icon(
                    painter = painterResource(if (playback.isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                    contentDescription = if (playback.isMuted) "Unmute YouTube" else "Mute YouTube",
                    modifier = Modifier.size(20.dp),
                )
            }
            Slider(
                value = if (playback.isMuted) 0f else playback.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("youtube_volume_slider"),
            )
            FilledTonalButton(
                onClick = onStopCast,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("youtube_stop_button"),
            ) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop", maxLines = 1)
            }
        }
    }
}

@Composable
fun WebPageCastRemoteCard(
    playback: CastPlaybackState,
    isHttpTarget: Boolean,
    onReload: () -> Unit,
    onStopCast: () -> Unit,
    onScreenMirrorInstead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    StudioCard(
        modifier = modifier,
        containerColor = cs.secondaryContainer.copy(alpha = 0.45f),
        borderColor = cs.secondary.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(cs.secondary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_language),
                    contentDescription = "Web page",
                    tint = cs.onSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.activeTitle.ifBlank { "Web Page" },
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = playback.activeStreamUrl,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = cs.primaryContainer,
            ) {
                Text(
                    text = "WEB PAGE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Clicking inside the page happens on the TV.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        if (isHttpTarget) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Note: Plain http:// sites cannot load inside an HTTPS hosted receiver — use the local http://.../watch URL on TV or Screen Mirroring.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onReload,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("webpage_reload_button"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reload", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onStopCast,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("webpage_stop_button"),
            ) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop", maxLines = 1)
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onScreenMirrorInstead,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("webpage_mirror_instead_button"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_screen_share),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Screen mirror instead", maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Protected video (like Netflix) may appear black when mirrored.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = 11.sp,
        )
    }
}

@Composable
fun PlaybackExtrasStrip(
    speed: Float,
    loopEnabled: Boolean,
    hasQueue: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasQueue) {
            OutlinedButton(onClick = onPrev, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Prev", maxLines = 1)
            }
            OutlinedButton(onClick = onNext, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Next", maxLines = 1)
            }
        }
        FilterChip(
            selected = loopEnabled,
            onClick = onToggleLoop,
            label = { Text("Loop") },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        speeds.forEach { spd ->
            val label = if (spd == 1.0f) "1×" else if (spd == 2.0f) "2×" else "${spd}×"
            FilterChip(
                selected = kotlin.math.abs(speed - spd) < 0.05f,
                onClick = { onSelectSpeed(spd) },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
fun CastQueueCard(
    queue: List<CastQueueItem>,
    currentIndex: Int,
    onPlayIndex: (Int) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    StudioCard(modifier = modifier) {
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
                    painter = painterResource(R.drawable.ic_queue_list),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Up Next (${queue.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                )
            }
            OutlinedButton(
                onClick = onClearAll,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cast_queue_clear_button"),
            ) {
                Text("Clear")
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            queue.forEachIndexed { idx, item ->
                val isCurrent = idx == currentIndex
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isCurrent) cs.primaryContainer.copy(alpha = 0.65f) else cs.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onPlayIndex(idx) }
                        .testTag("cast_queue_item_$idx"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = item.kind.label.uppercase(),
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) cs.onPrimaryContainer else cs.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.sizeBytes > 0L) {
                                Text(
                                    text = NetworkUtils.formatFileSize(item.sizeBytes),
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { onRemove(item.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove ${item.title}",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
