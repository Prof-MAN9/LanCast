package com.example.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.CastPlaybackState
import com.example.model.CastStreamMode
import com.example.ui.theme.JetBrainsMono
import com.example.util.NetworkUtils
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastStreamModeSelector(
    selectedMode: CastStreamMode,
    onSelectMode: (CastStreamMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "STREAMING MODE",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            CastStreamMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = CastStreamMode.entries.size,
                    ),
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cast_mode_${mode.name.lowercase()}"),
                ) {
                    Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = when (selectedMode) {
                CastStreamMode.PHONE_AND_CAST -> "Plays video right here in LanCast synced with the receiver."
                CastStreamMode.REMOTE_ONLY -> "Sends link only to receiver and turns phone into a lightweight remote."
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
fun EmbeddedCastPlayerCard(
    playback: CastPlaybackState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onStopCast: () -> Unit,
    onLocalPlayerLog: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    var isFullscreen by remember { mutableStateOf(false) }
    var isBuffering by remember(playback.activeStreamUrl) { mutableStateOf(true) }
    var localError by remember(playback.activeStreamUrl) { mutableStateOf<String?>(null) }
    var retryToken by remember(playback.activeStreamUrl) { mutableLongStateOf(0L) }
    var localDurationSec by remember(playback.activeStreamUrl) { mutableLongStateOf(0L) }
    var localPositionSec by remember(playback.activeStreamUrl) { mutableLongStateOf(playback.positionSeconds) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var pairedAudioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var pairedAudioPrepared by remember { mutableStateOf(false) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }

    var useDirectFallback by remember(playback.activeStreamUrl) { mutableStateOf(false) }
    val playerUrl = if (useDirectFallback && playback.directStreamUrl.isNotBlank()) {
        playback.directStreamUrl
    } else {
        playback.localPlayerUrl.ifBlank { playback.activeStreamUrl }
    }
    val audioPlayerUrl = if (useDirectFallback && playback.directAudioUrl.isNotBlank()) {
        playback.directAudioUrl
    } else {
        playback.localAudioUrl.ifBlank { playback.activeAudioUrl }
    }
    val hasPairedAudio = audioPlayerUrl.isNotBlank()
    val effectiveDuration = maxOf(localDurationSec, playback.durationSeconds)
    val effectivePosition = if (localDurationSec > 0L) localPositionSec else playback.positionSeconds

    // Manage companion MediaPlayer for split HD DASH video + audio (e.g. 1080p MP4+AAC)
    DisposableEffect(audioPlayerUrl, retryToken) {
        if (audioPlayerUrl.isBlank()) {
            pairedAudioPlayer = null
            pairedAudioPrepared = false
            onDispose { }
        } else {
            val amp = MediaPlayer()
            pairedAudioPlayer = amp
            pairedAudioPrepared = false
            runCatching {
                amp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                )
                amp.setDataSource(context, Uri.parse(audioPlayerUrl))
                amp.setOnPreparedListener { readyMp ->
                    pairedAudioPrepared = true
                    val v = if (playback.isMuted) 0f else playback.volume.coerceIn(0f, 1f)
                    runCatching { readyMp.setVolume(v, v) }
                    runCatching { readyMp.isLooping = playback.loopEnabled }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && playback.playbackSpeed != 1.0f) {
                        runCatching {
                            readyMp.playbackParams = readyMp.playbackParams.setSpeed(playback.playbackSpeed.coerceIn(0.5f, 2.5f))
                        }
                    }
                    val vPos = runCatching { videoViewRef?.currentPosition ?: 0 }.getOrDefault(0)
                    if (vPos > 300) runCatching { readyMp.seekTo(vPos) }
                    if (playback.isPlaying && !isBuffering && localError == null) {
                        runCatching { readyMp.start() }
                    }
                }
                amp.setOnErrorListener { _, what, extra ->
                    onLocalPlayerLog("WARN", "Phone paired audio error ($what/$extra)")
                    true
                }
                amp.prepareAsync()
            }.onFailure { err ->
                onLocalPlayerLog("WARN", "Phone paired audio setup failed: ${err.message}")
            }
            onDispose {
                pairedAudioPrepared = false
                pairedAudioPlayer = null
                runCatching {
                    if (amp.isPlaying) amp.stop()
                    amp.release()
                }
            }
        }
    }

    // Keep phone VideoView / companion audio volume synchronized with cast volume/mute
    LaunchedEffect(playback.volume, playback.isMuted, mediaPlayerRef, pairedAudioPlayer, pairedAudioPrepared, hasPairedAudio) {
        val v = if (playback.isMuted) 0f else playback.volume.coerceIn(0f, 1f)
        mediaPlayerRef?.let { mp ->
            val videoVol = if (hasPairedAudio) 0f else v
            runCatching { mp.setVolume(videoVol, videoVol) }
        }
        if (hasPairedAudio && pairedAudioPrepared) {
            pairedAudioPlayer?.let { amp ->
                runCatching { amp.setVolume(v, v) }
            }
        }
    }

    // Keep phone VideoView / companion audio loop & playback speed synchronized with cast extras
    LaunchedEffect(playback.loopEnabled, playback.playbackSpeed, mediaPlayerRef, pairedAudioPlayer, pairedAudioPrepared) {
        val safeSpeed = playback.playbackSpeed.coerceIn(0.5f, 2.5f)
        mediaPlayerRef?.let { mp ->
            runCatching { mp.isLooping = playback.loopEnabled }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(safeSpeed) }
            }
        }
        if (pairedAudioPrepared) {
            pairedAudioPlayer?.let { amp ->
                runCatching { amp.isLooping = playback.loopEnabled }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching { amp.playbackParams = amp.playbackParams.setSpeed(safeSpeed) }
                }
            }
        }
    }

    // Keep phone VideoView & paired audio play/pause synced with playback state
    LaunchedEffect(playback.isPlaying, isBuffering, videoViewRef, pairedAudioPlayer, pairedAudioPrepared, localError) {
        val vv = videoViewRef ?: return@LaunchedEffect
        if (localError != null) return@LaunchedEffect
        runCatching {
            if (playback.isPlaying && !vv.isPlaying) vv.start()
            else if (!playback.isPlaying && vv.isPlaying) vv.pause()
        }
        if (hasPairedAudio && pairedAudioPrepared) {
            val amp = pairedAudioPlayer
            if (amp != null) {
                runCatching {
                    if (playback.isPlaying && !isBuffering) {
                        val vPos = vv.currentPosition
                        if (kotlin.math.abs(vPos - amp.currentPosition) > 350) {
                            amp.seekTo(vPos)
                        }
                        if (!amp.isPlaying) amp.start()
                    } else if (amp.isPlaying) {
                        amp.pause()
                    }
                }
            }
        }
    }

    // Update position bar & keep paired A/V drift within ±300ms every 500ms while playing
    LaunchedEffect(playback.activeStreamUrl, audioPlayerUrl, playback.isPlaying, videoViewRef) {
        while (true) {
            val vv = videoViewRef
            if (vv != null && !isDraggingSlider && localError == null) {
                runCatching {
                    val dur = vv.duration
                    if (dur > 0) localDurationSec = dur / 1000L
                    val pos = vv.currentPosition
                    if (pos >= 0) {
                        localPositionSec = pos / 1000L
                        val amp = pairedAudioPlayer
                        if (hasPairedAudio && pairedAudioPrepared && amp != null && playback.isPlaying && vv.isPlaying && !isBuffering) {
                            if (kotlin.math.abs(pos - amp.currentPosition) > 320) {
                                amp.seekTo(pos)
                            }
                        }
                    }
                }
            }
            delay(500L)
        }
    }

    DisposableEffect(playback.activeStreamUrl) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            mediaPlayerRef = null
            videoViewRef = null
        }
    }

    val seekEverywhere: (Long) -> Unit = { targetSec ->
        val clamped = if (effectiveDuration > 0L) targetSec.coerceIn(0L, effectiveDuration) else targetSec.coerceAtLeast(0L)
        localPositionSec = clamped
        val targetMs = (clamped * 1000L).toInt()
        runCatching { videoViewRef?.seekTo(targetMs) }
        if (hasPairedAudio && pairedAudioPrepared) {
            runCatching { pairedAudioPlayer?.seekTo(targetMs) }
        }
        onSeek(clamped)
    }

    val skipEverywhere: (Long) -> Unit = { delta ->
        seekEverywhere(effectivePosition + delta)
    }

    StudioCard(
        modifier = modifier,
        containerColor = cs.secondaryContainer.copy(alpha = 0.45f),
        borderColor = cs.secondary.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_cast_connected),
                contentDescription = null,
                tint = cs.secondary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.activeTitle.ifBlank { "Active Cast" },
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Phone + ${playback.targetDeviceName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = { isFullscreen = true },
                modifier = Modifier.testTag("cast_player_fullscreen_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_open_in_new),
                    contentDescription = "Expand video player",
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (!isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                EmbeddedVideoSurface(
                    streamUrl = playerUrl,
                    retryToken = retryToken,
                    initialPositionSec = effectivePosition,
                    shouldPlay = playback.isPlaying,
                    volume = if (hasPairedAudio || playback.isMuted) 0f else playback.volume,
                    loopEnabled = playback.loopEnabled,
                    playbackSpeed = playback.playbackSpeed,
                    onViewReady = { vv, mp ->
                        videoViewRef = vv
                        mediaPlayerRef = mp
                    },
                    onViewReleased = { vv ->
                        if (videoViewRef === vv) {
                            videoViewRef = null
                            mediaPlayerRef = null
                        }
                    },
                    onBufferingChange = { isBuffering = it },
                    onError = { err -> localError = err },
                    onDuration = { durSec -> if (durSec > 0L) localDurationSec = durSec },
                    onLog = onLocalPlayerLog,
                )

                if (isBuffering && localError == null) {
                    CircularProgressIndicator(
                        color = cs.primary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp),
                    )
                }

                localError?.let { errText ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.8f))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_error_outline),
                            contentDescription = null,
                            tint = cs.error,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    localError = null
                                    isBuffering = true
                                    retryToken++
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_restart), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                            if (playback.directStreamUrl.isNotBlank() && !useDirectFallback) {
                                OutlinedButton(
                                    onClick = {
                                        localError = null
                                        isBuffering = true
                                        useDirectFallback = true
                                        retryToken++
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("cast_try_direct_url_button"),
                                ) {
                                    Text("Try Direct URL", color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Playing in fullscreen…",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }

        if (effectiveDuration > 0L) {
            Spacer(Modifier.height(8.dp))
            Slider(
                value = if (isDraggingSlider) dragValue else effectivePosition.toFloat().coerceIn(0f, effectiveDuration.toFloat()),
                onValueChange = {
                    isDraggingSlider = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    isDraggingSlider = false
                    seekEverywhere(dragValue.toLong())
                },
                valueRange = 0f..effectiveDuration.toFloat().coerceAtLeast(1f),
                modifier = Modifier.testTag("cast_seek_slider"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(NetworkUtils.formatDuration(effectivePosition), fontFamily = JetBrainsMono, fontSize = 11.sp, color = cs.onSurfaceVariant)
                Text(NetworkUtils.formatDuration(effectiveDuration), fontFamily = JetBrainsMono, fontSize = 11.sp, color = cs.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { skipEverywhere(-10L) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cast_rewind_10_button"),
            ) {
                Text("-10s", maxLines = 1)
            }
            Button(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("cast_play_pause_button"),
            ) {
                if (playback.isPlaying) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pause", maxLines = 1)
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play", maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = { skipEverywhere(10L) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cast_forward_10_button"),
            ) {
                Text("+10s", maxLines = 1)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("cast_mute_button"),
            ) {
                Icon(
                    painter = painterResource(if (playback.isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                    contentDescription = if (playback.isMuted) "Unmute cast" else "Mute cast",
                    modifier = Modifier.size(20.dp),
                )
            }
            Slider(
                value = if (playback.isMuted) 0f else playback.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cast_volume_slider"),
            )
            FilledTonalButton(
                onClick = onStopCast,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cast_stop_button"),
            ) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", maxLines = 1)
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BackHandler { isFullscreen = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                EmbeddedVideoSurface(
                    streamUrl = playerUrl,
                    retryToken = retryToken,
                    initialPositionSec = effectivePosition,
                    shouldPlay = playback.isPlaying,
                    volume = if (hasPairedAudio || playback.isMuted) 0f else playback.volume,
                    loopEnabled = playback.loopEnabled,
                    playbackSpeed = playback.playbackSpeed,
                    onViewReady = { vv, mp ->
                        videoViewRef = vv
                        mediaPlayerRef = mp
                    },
                    onViewReleased = { vv ->
                        if (videoViewRef === vv) {
                            videoViewRef = null
                            mediaPlayerRef = null
                        }
                    },
                    onBufferingChange = { isBuffering = it },
                    onError = { err -> localError = err },
                    onDuration = { durSec -> if (durSec > 0L) localDurationSec = durSec },
                    onLog = onLocalPlayerLog,
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Exit fullscreen",
                        tint = Color.White,
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (effectiveDuration > 0L) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(NetworkUtils.formatDuration(effectivePosition), fontFamily = JetBrainsMono, fontSize = 11.sp, color = Color.White)
                            Text(NetworkUtils.formatDuration(effectiveDuration), fontFamily = JetBrainsMono, fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onToggleMute) {
                            Icon(
                                painter = painterResource(if (playback.isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                                contentDescription = if (playback.isMuted) "Unmute" else "Mute",
                                tint = Color.White,
                            )
                        }
                        OutlinedButton(onClick = { skipEverywhere(-10L) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("-10s", color = Color.White)
                        }
                        Button(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(if (playback.isPlaying) "Pause" else "Play")
                        }
                        OutlinedButton(onClick = { skipEverywhere(10L) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("+10s", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmbeddedVideoSurface(
    streamUrl: String,
    retryToken: Long,
    initialPositionSec: Long,
    shouldPlay: Boolean,
    volume: Float,
    loopEnabled: Boolean,
    playbackSpeed: Float,
    onViewReady: (VideoView, MediaPlayer) -> Unit,
    onViewReleased: (VideoView) -> Unit = {},
    onBufferingChange: (Boolean) -> Unit,
    onError: (String?) -> Unit,
    onDuration: (Long) -> Unit,
    onLog: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                id = View.generateViewId()
                setOnPreparedListener { mp ->
                    onBufferingChange(false)
                    onError(null)
                    val durSec = if (mp.duration > 0) mp.duration / 1000L else 0L
                    onDuration(durSec)
                    runCatching { mp.setVolume(volume, volume) }
                    runCatching { mp.isLooping = loopEnabled }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && playbackSpeed != 1.0f) {
                        runCatching {
                            mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed.coerceIn(0.5f, 2.5f))
                        }
                    }
                    if (initialPositionSec > 1L) {
                        runCatching { mp.seekTo((initialPositionSec * 1000L).toInt()) }
                    }
                    onViewReady(this, mp)
                    if (shouldPlay) start()
                    onLog("INFO", "VideoView prepared (${mp.videoWidth}x${mp.videoHeight}, dur=${durSec}s)")
                }
                setOnInfoListener { _, what, extra ->
                    when (what) {
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> onBufferingChange(true)
                        MediaPlayer.MEDIA_INFO_BUFFERING_END,
                        MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> onBufferingChange(false)
                    }
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                        onLog("INFO", "VideoView first frame rendered (extra=$extra)")
                    }
                    false
                }
                setOnCompletionListener {
                    onLog("INFO", "VideoView playback completed")
                }
                setOnErrorListener { _, what, extra ->
                    val whatLabel = when (what) {
                        MediaPlayer.MEDIA_ERROR_SERVER_DIED -> "SERVER_DIED"
                        MediaPlayer.MEDIA_ERROR_UNKNOWN -> "UNKNOWN"
                        else -> "CODE_$what"
                    }
                    val extraLabel = when (extra) {
                        MediaPlayer.MEDIA_ERROR_IO -> "IO"
                        MediaPlayer.MEDIA_ERROR_MALFORMED -> "MALFORMED"
                        MediaPlayer.MEDIA_ERROR_UNSUPPORTED -> "UNSUPPORTED"
                        MediaPlayer.MEDIA_ERROR_TIMED_OUT -> "TIMED_OUT"
                        else -> "EXTRA_$extra"
                    }
                    val msg = "Phone player error: $whatLabel / $extraLabel"
                    onBufferingChange(false)
                    onError("$msg (TV receiver may still play)")
                    onLog("ERROR", "$msg url=${streamUrl.take(120)}")
                    true
                }
            }
        },
        update = { vv ->
            val key = "$streamUrl#$retryToken"
            if (vv.tag != key && streamUrl.isNotBlank()) {
                vv.tag = key
                onBufferingChange(true)
                onError(null)
                onLog("INFO", "VideoView loading url=${streamUrl.take(120)}")
                runCatching {
                    val parsedUri = Uri.parse(streamUrl)
                    val isLocal = streamUrl.contains("127.0.0.1") ||
                        streamUrl.contains("/api/proxy") ||
                        streamUrl.contains("/api/local/")
                    if (isLocal) {
                        vv.setVideoURI(parsedUri)
                    } else {
                        val headers = mapOf(
                            "User-Agent" to com.example.castor.YouTubeClientHeaders.ANDROID_MOBILE_UA,
                            "Accept" to "*/*",
                        )
                        vv.setVideoURI(parsedUri, headers)
                    }
                }.onFailure { err ->
                    onBufferingChange(false)
                    onError("Invalid URL: ${err.message}")
                    onLog("ERROR", "VideoView setVideoURI failed: ${err.message}")
                }
            }
        },
        onRelease = { vv ->
            runCatching { vv.stopPlayback() }
            onViewReleased(vv)
        },
        modifier = modifier.fillMaxSize(),
    )
}

@Composable
fun CastRemoteControlCard(
    playback: CastPlaybackState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onStopCast: () -> Unit,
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
                    painter = painterResource(R.drawable.ic_tv),
                    contentDescription = null,
                    tint = cs.onSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.activeTitle.ifBlank { "Remote Control" },
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Link sent to ${playback.targetDeviceName}",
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
                    text = "REMOTE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (playback.durationSeconds > 0L) {
            Spacer(Modifier.height(14.dp))
            Slider(
                value = playback.positionSeconds.toFloat().coerceIn(0f, playback.durationSeconds.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..playback.durationSeconds.toFloat().coerceAtLeast(1f),
                modifier = Modifier.testTag("cast_seek_slider"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(NetworkUtils.formatDuration(playback.positionSeconds), fontFamily = JetBrainsMono, fontSize = 11.sp, color = cs.onSurfaceVariant)
                Text(NetworkUtils.formatDuration(playback.durationSeconds), fontFamily = JetBrainsMono, fontSize = 11.sp, color = cs.onSurfaceVariant)
            }
        } else {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Video is decoding on the receiver to save phone battery & bandwidth.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { onSkipBy(-10L) },
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("cast_rewind_10_button"),
            ) {
                Text("-10s", fontWeight = FontWeight.SemiBold)
            }
            FilledTonalIconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(64.dp)
                    .testTag("cast_play_pause_button"),
            ) {
                if (playback.isPlaying) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = "Pause", modifier = Modifier.size(30.dp))
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play", modifier = Modifier.size(32.dp))
                }
            }
            FilledTonalButton(
                onClick = { onSkipBy(10L) },
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("cast_forward_10_button"),
            ) {
                Text("+10s", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("cast_mute_button"),
            ) {
                Icon(
                    painter = painterResource(if (playback.isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                    contentDescription = if (playback.isMuted) "Unmute cast" else "Mute cast",
                    modifier = Modifier.size(20.dp),
                )
            }
            Slider(
                value = if (playback.isMuted) 0f else playback.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cast_volume_slider"),
            )
            FilledTonalButton(
                onClick = onStopCast,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cast_stop_button"),
            ) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop", maxLines = 1)
            }
        }
    }
}
