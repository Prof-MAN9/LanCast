package com.example.ui.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.slides.CloudDeckItem
import com.example.slides.CloudSlidesUiState
import com.example.slides.RemoteDeckProvider
import com.example.slides.SharedPresentationLinkClient
import com.example.ui.theme.JetBrainsMono

@Composable
fun CloudSlidesProvidersCard(
    state: CloudSlidesUiState,
    onLoadSharedLink: (url: String, title: String) -> Unit,
    onClearError: () -> Unit,
    onPresentLocalPdf: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    var shareUrl by remember { mutableStateOf("") }
    var deckTitle by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val detectedHint = remember(shareUrl) {
        if (shareUrl.isBlank()) null else SharedPresentationLinkClient.detectHintLabel(shareUrl)
    }
    val displayError = localError ?: state.sharedLinkError

    StudioCard(modifier = modifier.testTag("shared_slides_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.shared_slides_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.shared_slides_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Concise sharing instruction banner (no Google or Microsoft login required)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "NO SIGN-IN NEEDED",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                )
                Text(
                    text = "1. In Google Slides or PowerPoint, tap Share → set access to \"Anyone with the link\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Text(
                    text = "2. Copy the link, paste it below, and control every slide right from your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = shareUrl,
            onValueChange = {
                shareUrl = it
                localError = null
                if (state.sharedLinkError != null) onClearError()
            },
            label = { Text("Share link (Google Slides, PowerPoint, or PDF)") },
            placeholder = { Text("https://docs.google.com/presentation/d/…") },
            singleLine = true,
            isError = !displayError.isNullOrBlank(),
            supportingText = when {
                !displayError.isNullOrBlank() -> {
                    { Text(displayError) }
                }
                detectedHint != null -> {
                    { Text("Detected: $detectedHint") }
                }
                else -> null
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shared_slides_url_input"),
        )

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = deckTitle,
            onValueChange = { deckTitle = it.take(80) },
            label = { Text("Title (optional)") },
            placeholder = { Text("Team Presentation") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shared_slides_title_input"),
        )

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = {
                val cleaned = shareUrl.trim()
                if (cleaned.isEmpty()) {
                    localError = "Paste a presentation link shared as 'Anyone with the link'."
                } else {
                    localError = null
                    onLoadSharedLink(cleaned, deckTitle.trim())
                }
            },
            enabled = !state.isLoadingSharedLink,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("shared_slides_load_button"),
        ) {
            if (state.isLoadingSharedLink) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = cs.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Loading slides…", maxLines = 1)
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.shared_slides_load_button), maxLines = 1)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Immediate local PDF remote control option
        FilledTonalButton(
            onClick = onPresentLocalPdf,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("present_local_pdf_button"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_description),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.presenter_local_pdf_button), maxLines = 1)
        }

        if (state.recentSharedDecks.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(10.dp))
            Text(
                text = "RECENT SHARED DECKS",
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.recentSharedDecks.forEach { deck ->
                    SharedDeckRow(
                        deck = deck,
                        enabled = !state.isLoadingSharedLink,
                        onPresent = { onLoadSharedLink(deck.webUrl, deck.title) },
                        onOpenWeb = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(deck.webUrl)))
                            }.onFailure { onMessage("Could not open link.") }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedDeckRow(
    deck: CloudDeckItem,
    enabled: Boolean,
    onPresent: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shared_deck_row_${deck.safeCacheKey}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(
                            when (deck.provider) {
                                RemoteDeckProvider.ONEDRIVE_POWERPOINT -> "PowerPoint"
                                RemoteDeckProvider.GOOGLE_SLIDES -> "Google Slides"
                                RemoteDeckProvider.LOCAL_PDF -> "PDF"
                            },
                        )
                        if (deck.slideCountHint > 0) {
                            append(" · ${deck.slideCountHint} slides")
                        }
                    },
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (deck.webUrl.isNotBlank()) {
                IconButton(
                    onClick = onOpenWeb,
                    modifier = Modifier.testTag("shared_deck_open_${deck.safeCacheKey}"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_open_in_new),
                        contentDescription = "Open ${deck.title}",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            FilledTonalButton(
                onClick = onPresent,
                enabled = enabled,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("shared_deck_present_${deck.safeCacheKey}"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Present", maxLines = 1)
            }
        }
    }
}
