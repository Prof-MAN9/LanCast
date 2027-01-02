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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.CastMediaKind
import com.example.model.HistoryItem
import com.example.ui.theme.JetBrainsMono
import com.example.util.NetworkUtils

@Composable
fun RecentAndFavoritesSection(
    items: List<HistoryItem>,
    onCastItem: (HistoryItem) -> Unit,
    onPlayNext: (HistoryItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onClearHistory: (keepFavorites: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val favorites = remember(items) { items.filter { it.isFavorite } }
    val visibleItems = remember(items, showFavoritesOnly) {
        val base = if (showFavoritesOnly) items.filter { it.isFavorite } else items
        base.sortedWith(compareByDescending<HistoryItem> { it.isFavorite }.thenByDescending { it.lastPlayedMs }).take(15)
    }

    StudioCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Recent & Favourites",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (favorites.isNotEmpty()) {
                    TextButton(
                        onClick = { showFavoritesOnly = !showFavoritesOnly },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("history_filter_favorites_button"),
                    ) {
                        Text(if (showFavoritesOnly) "All" else "★ (${favorites.size})", maxLines = 1)
                    }
                }
                IconButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier.testTag("history_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Clear history",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            visibleItems.forEach { item ->
                HistoryItemRow(
                    item = item,
                    onClick = { onCastItem(item) },
                    onPlayNext = { onPlayNext(item) },
                    onToggleFavorite = { onToggleFavorite(item.id) },
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear history?") },
            text = {
                Text(
                    if (favorites.isNotEmpty()) {
                        "Remove recent items while keeping your ${favorites.size} starred favourite${if (favorites.size == 1) "" else "s"}?"
                    } else {
                        "Remove all recent items from this phone?"
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearHistory(favorites.isNotEmpty())
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (favorites.isNotEmpty()) "Clear Recent" else "Clear All")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HistoryItemRow(
    item: HistoryItem,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val iconRes = when (item.kind) {
        CastMediaKind.VIDEO, CastMediaKind.YOUTUBE -> R.drawable.ic_tv
        CastMediaKind.AUDIO -> R.drawable.ic_audio_file
        CastMediaKind.IMAGE -> R.drawable.ic_photo
        CastMediaKind.PDF -> R.drawable.ic_description
        CastMediaKind.TEXT -> R.drawable.ic_tv
        CastMediaKind.WEBPAGE -> R.drawable.ic_language
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainerHigh,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("history_item_${item.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(cs.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = item.kind.label,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                        append(item.kind.label)
                        if (item.canResume) {
                            append(" · Resume at ${NetworkUtils.formatDuration(item.positionSeconds)}")
                        }
                    }
                    Text(
                        text = subtitle,
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        color = if (item.canResume) cs.primary else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!item.isLocal) {
                    IconButton(
                        onClick = onPlayNext,
                        modifier = Modifier.testTag("history_play_next_${item.id}"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_queue_list),
                            contentDescription = "Play next",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("history_fav_${item.id}"),
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                        contentDescription = if (item.isFavorite) "Remove from favourites" else "Add to favourites",
                        tint = if (item.isFavorite) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (item.canResume && item.durationSeconds > 0L) {
                val progress = (item.positionSeconds.toFloat() / item.durationSeconds.toFloat()).coerceIn(0.02f, 0.99f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
        }
    }
}

@Composable
fun ResumePlaybackDialog(
    item: HistoryItem,
    onResume: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Continue watching?") },
        text = {
            Text("You stopped \"${item.title}\" at ${NetworkUtils.formatDuration(item.positionSeconds)}.")
        },
        confirmButton = {
            Button(
                onClick = onResume,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("resume_playback_button"),
            ) {
                Text("Resume")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onStartOver,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("start_over_playback_button"),
            ) {
                Text("Start over")
            }
        },
    )
}
