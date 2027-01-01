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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.slides.CloudAccountInfo
import com.example.slides.CloudDeckItem
import com.example.slides.CloudSlidesUiState
import com.example.slides.RemoteDeckProvider
import com.example.ui.theme.JetBrainsMono

@Composable
fun CloudSlidesProvidersCard(
    state: CloudSlidesUiState,
    onConnectOneDrive: () -> Unit,
    onRefreshOneDrive: () -> Unit,
    onDisconnectOneDrive: () -> Unit,
    onConnectGoogleSlides: () -> Unit,
    onRefreshGoogleSlides: () -> Unit,
    onDisconnectGoogleSlides: () -> Unit,
    onPresentDeck: (CloudDeckItem) -> Unit,
    onPresentLocalPdf: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    StudioCard(modifier = modifier.testTag("cloud_slides_providers_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Live Slide Sync & Remote",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
                Text(
                    text = "Sync OneDrive PowerPoint and Google Slides decks for phone-controlled presenting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Immediate Zero-OAuth Local PDF Remote Control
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

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
        Spacer(Modifier.height(12.dp))

        // Microsoft OneDrive / PowerPoint Section
        ProviderSectionBlock(
            title = "Microsoft OneDrive (PowerPoint)",
            badge = "PPTX · PDF",
            isConfigured = state.oneDriveConfigured,
            missingConfigMessage = stringResource(R.string.oauth_setup_onedrive_missing),
            account = state.oneDriveAccount,
            isAuthenticating = state.isAuthenticatingOneDrive,
            isSyncing = state.isSyncingOneDrive,
            errorText = state.oneDriveError,
            decks = state.oneDriveDecks,
            connectTestTag = "connect_onedrive_oauth_button",
            syncTestTag = "sync_onedrive_decks_button",
            disconnectTestTag = "disconnect_onedrive_oauth_button",
            onConnect = onConnectOneDrive,
            onRefresh = onRefreshOneDrive,
            onDisconnect = onDisconnectOneDrive,
            onPresent = onPresentDeck,
            onOpenWeb = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure { onMessage("Could not open link.") }
            },
        )

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
        Spacer(Modifier.height(12.dp))

        // Google Slides Section
        ProviderSectionBlock(
            title = "Google Slides",
            badge = "SLIDES · NOTES",
            isConfigured = state.googleSlidesConfigured,
            missingConfigMessage = stringResource(R.string.oauth_setup_google_missing),
            account = state.googleAccount,
            isAuthenticating = state.isAuthenticatingGoogle,
            isSyncing = state.isSyncingGoogle,
            errorText = state.googleError,
            decks = state.googleDecks,
            connectTestTag = "connect_google_slides_oauth_button",
            syncTestTag = "sync_google_slides_decks_button",
            disconnectTestTag = "disconnect_google_slides_oauth_button",
            onConnect = onConnectGoogleSlides,
            onRefresh = onRefreshGoogleSlides,
            onDisconnect = onDisconnectGoogleSlides,
            onPresent = onPresentDeck,
            onOpenWeb = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure { onMessage("Could not open link.") }
            },
        )
    }
}

@Composable
private fun ProviderSectionBlock(
    title: String,
    badge: String,
    isConfigured: Boolean,
    missingConfigMessage: String,
    account: CloudAccountInfo?,
    isAuthenticating: Boolean,
    isSyncing: Boolean,
    errorText: String?,
    decks: List<CloudDeckItem>,
    connectTestTag: String,
    syncTestTag: String,
    disconnectTestTag: String,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onPresent: (CloudDeckItem) -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            Surface(shape = CircleShape, color = cs.secondaryContainer) {
                Text(
                    text = badge,
                    fontFamily = JetBrainsMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        if (!isConfigured) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = missingConfigMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp),
                )
            }
        } else if (account == null) {
            Button(
                onClick = onConnect,
                enabled = !isAuthenticating,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(connectTestTag),
            ) {
                if (isAuthenticating) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = cs.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Waiting for sign-in…", maxLines = 1)
                } else {
                    Text("Connect $title", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Connected",
                            tint = cs.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (account.email.isNotBlank()) {
                                Text(
                                    text = account.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isSyncing,
                            modifier = Modifier.testTag(syncTestTag),
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = "Sync $title decks", modifier = Modifier.size(18.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(disconnectTestTag),
                        ) {
                            Text("Unlink", maxLines = 1)
                        }
                    }
                }
            }

            if (decks.isEmpty() && !isSyncing && errorText == null) {
                Text(
                    text = "No presentations found yet. Tap refresh to sync your decks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            } else {
                decks.take(12).forEach { deck ->
                    CloudDeckRow(
                        deck = deck,
                        onPresent = { onPresent(deck) },
                        onOpenWeb = { if (deck.webUrl.isNotBlank()) onOpenWeb(deck.webUrl) },
                    )
                }
            }
        }

        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.error,
            )
        }
    }
}

@Composable
private fun CloudDeckRow(
    deck: CloudDeckItem,
    onPresent: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cloud_deck_row_${deck.safeCacheKey}"),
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
                                RemoteDeckProvider.ONEDRIVE_POWERPOINT -> if (deck.isPdfFile()) "OneDrive PDF" else "PowerPoint"
                                RemoteDeckProvider.GOOGLE_SLIDES -> "Google Slides"
                                RemoteDeckProvider.LOCAL_PDF -> "Local PDF"
                            },
                        )
                        if (deck.modifiedTime.length >= 10) {
                            append(" · ")
                            append(deck.modifiedTime.take(10))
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
                    modifier = Modifier.testTag("cloud_deck_open_${deck.safeCacheKey}"),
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cloud_deck_present_${deck.safeCacheKey}"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Present", maxLines = 1)
            }
        }
    }
}
