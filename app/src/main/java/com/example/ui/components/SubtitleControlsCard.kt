package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CastMediaKind
import com.example.model.CastPlaybackState
import com.example.model.SubtitlePreferences
import com.example.model.SubtitleSize
import com.example.model.SubtitleTrack
import java.util.Locale

@Composable
fun SubtitleControlsCard(
    playback: CastPlaybackState,
    subtitlePrefs: SubtitlePreferences,
    isDlnaTarget: Boolean,
    onLoadSubtitleUri: (Uri) -> Unit,
    onSelectTrack: (SubtitleTrack) -> Unit,
    onToggleEnabled: () -> Unit,
    onSelectSize: (SubtitleSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val showForKind = playback.activeMediaKind == CastMediaKind.VIDEO || playback.activeMediaKind == CastMediaKind.YOUTUBE
    if (!showForKind) return

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onLoadSubtitleUri(uri)
    }

    StudioCard(containerColor = cs.surfaceContainerHigh, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Subtitles & Captions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                )
                Text(
                    text = when {
                        isDlnaTarget -> "DLNA TVs cannot load external subtitle files. Switch to Browser TV for subtitles."
                        playback.activeMediaKind == CastMediaKind.YOUTUBE -> "Requests YouTube's built-in captions on the TV."
                        playback.subtitleLabel.isNotBlank() -> playback.subtitleLabel
                        else -> "Load an .srt or .vtt file or pick a track from the video."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDlnaTarget) cs.error else cs.onSurfaceVariant,
                )
            }
            Switch(
                checked = subtitlePrefs.enabled,
                enabled = !isDlnaTarget,
                onCheckedChange = { onToggleEnabled() },
                modifier = Modifier.testTag("subtitles_enabled_switch"),
            )
        }

        if (!isDlnaTarget && playback.activeMediaKind == CastMediaKind.VIDEO) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("subtitles_load_file_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_description),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Load .srt / .vtt Subtitle File", maxLines = 1)
            }

            if (playback.availableSubtitles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("TRACKS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    playback.availableSubtitles.forEach { track ->
                        FilterChip(
                            selected = playback.subtitleUrl == track.url && subtitlePrefs.enabled,
                            onClick = { onSelectTrack(track) },
                            label = { Text(track.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("TEXT SIZE", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubtitleSize.entries.forEach { size ->
                    FilterChip(
                        selected = subtitlePrefs.size == size,
                        onClick = { onSelectSize(size) },
                        label = { Text(size.label, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("subtitles_size_${size.name.lowercase(Locale.US)}"),
                    )
                }
            }
        }
    }
}
