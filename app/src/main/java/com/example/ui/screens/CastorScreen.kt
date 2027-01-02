package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.model.LinkCastPhase
import com.example.model.SlideshowIntervalPreset
import com.example.model.StreamCandidate
import com.example.slides.CloudSlidesUiState
import com.example.slides.PresentationControlMode
import com.example.ui.components.CastStreamModeSelector
import com.example.ui.components.CloudPresentationsCard
import com.example.ui.components.CloudSlidesProvidersCard
import com.example.ui.components.PresenterRemoteCard
import com.example.ui.components.StudioCard
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.JetBrainsMono
import com.example.util.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private val thumbnailHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CastorScreen(
    state: BroadcastUiState,
    onUrlChange: (String) -> Unit,
    onExtract: (String?) -> Unit,
    onSelectCandidate: (StreamCandidate) -> Unit,
    onToggleProxy: () -> Unit,
    onClearExtracted: () -> Unit,
    onCastCurrent: () -> Unit,
    onRouteToWatch: () -> Unit,
    onSelectCastStreamMode: (CastStreamMode) -> Unit,
    onLocalPlayerLog: (String, String) -> Unit,
    onToggleAutoFailover: () -> Unit,
    onToggleAddPickedToQueue: () -> Unit,
    onSelectSlideshowInterval: (SlideshowIntervalPreset) -> Unit,
    onCastLocalUris: (List<Uri>, CastMediaKind?) -> Unit,
    onEmbedPresentationLink: (url: String, label: String) -> Unit,
    onMessage: (String) -> Unit,
    onEnqueueExtracted: () -> Unit,
    onRetryCookieless: (String) -> Unit = {},
    cloudSlidesState: CloudSlidesUiState = CloudSlidesUiState(),
    onLoadSharedLink: (url: String, title: String) -> Unit = { _, _ -> },
    onClearSharedLinkError: () -> Unit = {},
    onPresentLocalPdf: (Uri) -> Unit = {},
    onPresenterPrev: () -> Unit = {},
    onPresenterNext: () -> Unit = {},
    onPresenterJump: (Int) -> Unit = {},
    onPresenterToggleBlackout: () -> Unit = {},
    onPresenterToggleWhite: () -> Unit = {},
    onPresenterToggleTimer: () -> Unit = {},
    onPresenterResetTimer: () -> Unit = {},
    onPresenterToggleAutoAdvance: () -> Unit = {},
    onPresenterCycleAutoSec: () -> Unit = {},
    onPresenterSelectMode: (PresentationControlMode) -> Unit = {},
    onPresenterEndShow: () -> Unit = {},
    onCastLink: (String?) -> Unit = {},
    onTryPageAnyway: () -> Unit = {},
    onSwitchToWatchForLink: () -> Unit = {},
    onScreenMirrorLink: (String?) -> Unit = {},
    onPlayNextLink: (String) -> Unit = {},
    extraRecentSection: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onCastLocalUris(listOf(uri), CastMediaKind.VIDEO)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) onCastLocalUris(uris, CastMediaKind.IMAGE)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onCastLocalUris(uris, CastMediaKind.AUDIO)
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onCastLocalUris(listOf(uri), CastMediaKind.PDF)
    }
    val presentPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPresentLocalPdf(uri)
    }
    val cloudPresentationMimeTypes = remember {
        arrayOf(
            "application/pdf",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "text/html",
            "text/plain",
        )
    }

    var showCompatibilityOptions by remember { mutableStateOf(false) }
    var showDocumentsSheet by remember { mutableStateOf(false) }
    var showPickerOptions by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Active Presenter Remote appears at top whenever a presentation is live
        if (cloudSlidesState.presentation.isActive) {
            item {
                PresenterRemoteCard(
                    presentation = cloudSlidesState.presentation,
                    onPrevious = onPresenterPrev,
                    onNext = onPresenterNext,
                    onJumpToSlide = onPresenterJump,
                    onToggleBlackout = onPresenterToggleBlackout,
                    onToggleWhiteScreen = onPresenterToggleWhite,
                    onToggleTimer = onPresenterToggleTimer,
                    onResetTimer = onPresenterResetTimer,
                    onToggleAutoAdvance = onPresenterToggleAutoAdvance,
                    onCycleAutoAdvanceSec = onPresenterCycleAutoSec,
                    onSelectControlMode = onPresenterSelectMode,
                    onEndShow = onPresenterEndShow,
                )
            }
        }

        // 1. One Link Box
        item {
            val isCheckingLink = state.linkCast.phase == LinkCastPhase.CHECKING
            StudioCard {
                Text(
                    text = "Cast a link",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paste a YouTube video, direct media link, or website to play on your TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = state.urlInput,
                    onValueChange = onUrlChange,
                    placeholder = { Text("https://youtu.be/..., .mp4, or any link") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_link),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (state.urlInput.isNotEmpty()) {
                            IconButton(
                                onClick = { onUrlChange("") },
                                modifier = Modifier.testTag("castor_clear_url_button"),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear link")
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                    if (text.isNotEmpty()) onUrlChange(text)
                                },
                                modifier = Modifier.testTag("castor_paste_url_button"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_paste),
                                    contentDescription = "Paste link",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("castor_url_input"),
                )

                if (state.extractionError != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.errorContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_error_outline),
                                    contentDescription = null,
                                    tint = cs.onErrorContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = state.extractionError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer,
                                )
                            }
                            if (state.urlInput.isNotBlank() && !state.isExtracting) {
                                OutlinedButton(
                                    onClick = { onRetryCookieless(state.urlInput.trim()) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("castor_retry_cookieless_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry Without Cookies", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                when (state.linkCast.phase) {
                    LinkCastPhase.CHECKING -> {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("link_checking_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = state.linkCast.message ?: "Checking link…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface,
                                )
                            }
                        }
                    }
                    LinkCastPhase.DLNA_UNSUPPORTED -> {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = cs.tertiaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("link_dlna_banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = state.linkCast.message ?: "YouTube and web pages need a browser TV (/watch) to play.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onTertiaryContainer,
                                )
                                Button(
                                    onClick = onSwitchToWatchForLink,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("link_switch_watch_button"),
                                ) {
                                    Text("Switch to Browser TV", maxLines = 1)
                                }
                            }
                        }
                    }
                    LinkCastPhase.FRAMING_BLOCKED -> {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = cs.errorContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("link_framing_blocked_banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = state.linkCast.message ?: "This website doesn't allow embedding inside a TV window. Mirror your screen instead.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer,
                                )
                                Button(
                                    onClick = { onScreenMirrorLink(state.linkCast.targetUrl.ifBlank { state.urlInput }) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("link_start_mirroring_button"),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_screen_share),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Start Mirroring", maxLines = 1)
                                }
                                Text(
                                    text = "Protected streaming apps may appear black when mirrored.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    LinkCastPhase.CHECK_FAILED -> {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = cs.secondaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("link_check_failed_banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = state.linkCast.message ?: "Couldn't check if this site allows embedding.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSecondaryContainer,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onTryPageAnyway,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("link_try_anyway_button"),
                                    ) {
                                        Text("Try anyway", maxLines = 1)
                                    }
                                    Button(
                                        onClick = { onScreenMirrorLink(state.linkCast.targetUrl.ifBlank { state.urlInput }) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("link_check_failed_mirror_button"),
                                    ) {
                                        Text("Mirror", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    LinkCastPhase.IDLE -> Unit
                }

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = { onCastLink(state.urlInput) },
                    enabled = !isCheckingLink && !state.isExtracting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("link_cast_button"),
                ) {
                    if (isCheckingLink) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = cs.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Checking link…")
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_cast),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Cast to TV")
                    }
                }

                AnimatedVisibility(visible = state.urlInput.isNotBlank() || state.isExtracting) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onExtract(null) },
                                enabled = !state.isExtracting && !isCheckingLink,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("castor_extract_button"),
                            ) {
                                if (state.isExtracting) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Finding…", maxLines = 1)
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_language),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Find video", maxLines = 1)
                                }
                            }
                            if (state.urlInput.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onPlayNextLink(state.urlInput) },
                                    enabled = !isCheckingLink,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("link_play_next_button"),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_queue_list),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play next", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Extracted Media Card (shown only when a page video was extracted)
        state.extractedMedia?.let { media ->
            item {
                StudioCard(borderColor = cs.primary.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(shape = CircleShape, color = cs.primaryContainer) {
                                Text(
                                    text = media.format.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            if (media.sizeBytes != null && media.sizeBytes > 0) {
                                Text(
                                    text = NetworkUtils.formatFileSize(media.sizeBytes),
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            if (media.extractionSource.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = cs.tertiaryContainer,
                                    modifier = Modifier.testTag("castor_extraction_source_badge"),
                                ) {
                                    Text(
                                        text = media.extractionSource,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (media.backupCount > 0) {
                                Surface(shape = CircleShape, color = cs.secondaryContainer) {
                                    Text(
                                        text = "${media.backupCount} backup${if (media.backupCount == 1) "" else "s"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onExtract(media.sourceUrl) },
                                enabled = !state.isExtracting,
                                modifier = Modifier.testTag("castor_reextract_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh stream link")
                            }
                            IconButton(
                                onClick = onClearExtracted,
                                modifier = Modifier.testTag("castor_clear_extracted_button"),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Dismiss extracted video")
                            }
                        }
                    }

                    if (!media.thumbnailUrl.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        LightweightThumbnail(
                            url = media.thumbnailUrl,
                            referer = media.refererUrl,
                            contentDescription = media.title,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (media.candidates.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Text("STREAM SOURCES", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            media.candidates.forEach { cand ->
                                FilterChip(
                                    selected = cand.url == media.streamUrl,
                                    onClick = { onSelectCandidate(cand) },
                                    label = { Text(cand.label, maxLines = 1) },
                                    leadingIcon = if (cand.failed) {
                                        {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_error_outline),
                                                contentDescription = "Failed source",
                                                tint = cs.error,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else null,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { showCompatibilityOptions = !showCompatibilityOptions }
                            .testTag("castor_compatibility_toggle"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Compatibility Options", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                                Text(
                                    text = "${if (media.useProxy) "Relay On" else "Direct"} · ${if (state.resilienceConfig.autoFailoverCast) "Auto-Backup On" else "Backup Off"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (showCompatibilityOptions) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (showCompatibilityOptions) "Hide options" else "Show options",
                                tint = cs.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(visible = showCompatibilityOptions) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Relay Stream Through Phone", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                    Text("Helps Smart TVs play links that block direct access", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                                Switch(
                                    checked = media.useProxy,
                                    onCheckedChange = { onToggleProxy() },
                                    modifier = Modifier.testTag("castor_proxy_switch"),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Auto-Switch Backup Stream", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                    Text("Tries the next source automatically if playback stalls", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                                Switch(
                                    checked = state.resilienceConfig.autoFailoverCast,
                                    onCheckedChange = { onToggleAutoFailover() },
                                    modifier = Modifier.testTag("castor_autofailover_switch"),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            CastStreamModeSelector(
                                selectedMode = state.castStreamMode,
                                onSelectMode = onSelectCastStreamMode,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onCastCurrent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("castor_cast_button"),
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_cast), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Cast to TV", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onRouteToWatch,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("castor_route_watch_button"),
                        ) {
                            Text("Browser TV", maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, media.effectiveUrl)
                                onLocalPlayerLog("INFO", "Copied stream URL to clipboard")
                                onMessage("Copied stream link")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("castor_copy_stream_url_button"),
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(media.effectiveUrl))) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("castor_open_stream_browser_button"),
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onEnqueueExtracted,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("castor_enqueue_url_button"),
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_queue_list), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play Next", maxLines = 1)
                        }
                    }
                }
            }
        }

        // 3. Four Clean Quick Picker Buttons: Photos | Videos | Music | Documents
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "From this phone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    OutlinedButton(
                        onClick = { showPickerOptions = !showPickerOptions },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cast_picker_options_toggle"),
                    ) {
                        Text(if (showPickerOptions) "Hide options" else "Options", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickPickTile(
                        title = "Photos",
                        subtitle = "Single or slideshow",
                        iconRes = R.drawable.ic_photo,
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        testTag = "cast_pick_photos_button",
                        modifier = Modifier.weight(1f),
                    )
                    QuickPickTile(
                        title = "Videos",
                        subtitle = "MP4 · MKV · MOV",
                        iconRes = R.drawable.ic_tv,
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        testTag = "cast_pick_video_button",
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickPickTile(
                        title = "Music",
                        subtitle = "MP3 · M4A · WAV",
                        iconRes = R.drawable.ic_audio_file,
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        testTag = "cast_pick_audio_button",
                        modifier = Modifier.weight(1f),
                    )
                    QuickPickTile(
                        title = "Documents",
                        subtitle = "PDFs & Slides",
                        iconRes = R.drawable.ic_description,
                        onClick = { showDocumentsSheet = true },
                        testTag = "cast_pick_doc_button",
                        modifier = Modifier.weight(1f),
                    )
                }

                AnimatedVisibility(visible = showPickerOptions) {
                    StudioCard(containerColor = cs.surfaceContainerLow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Add picked files to queue", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                Text("Queue instead of interrupting what's playing", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            Switch(
                                checked = state.addPickedToQueue,
                                onCheckedChange = { onToggleAddPickedToQueue() },
                                modifier = Modifier.testTag("cast_queue_mode_switch"),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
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
                    }
                }
            }
        }

        // 4. Recent (Stage 2 upgrades this slot with full Recent & Favourites + Resume)
        if (extraRecentSection != null) {
            item { extraRecentSection() }
        } else if (state.recentUrls.isNotEmpty()) {
            item {
                StudioCard {
                    Text(
                        text = "Recent",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.recentUrls.take(8).forEach { recent ->
                            val short = recent.removePrefix("https://").removePrefix("http://")
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = cs.surfaceContainerHigh,
                                onClick = { onCastLink(recent) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_link),
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = short,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDocumentsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDocumentsSheet = false },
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
                Text(
                    text = "Documents & Slides",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickPickTile(
                        title = "Local PDF / File",
                        subtitle = "Cast directly",
                        iconRes = R.drawable.ic_description,
                        onClick = {
                            showDocumentsSheet = false
                            docPicker.launch(cloudPresentationMimeTypes)
                        },
                        testTag = "docs_sheet_local_file_button",
                        modifier = Modifier.weight(1f),
                    )
                    QuickPickTile(
                        title = "Present PDF",
                        subtitle = "With remote control",
                        iconRes = R.drawable.ic_tv,
                        onClick = {
                            showDocumentsSheet = false
                            presentPdfPicker.launch(arrayOf("application/pdf"))
                        },
                        testTag = "docs_sheet_present_pdf_button",
                        modifier = Modifier.weight(1f),
                    )
                }
                CloudSlidesProvidersCard(
                    state = cloudSlidesState,
                    onLoadSharedLink = { url, title ->
                        showDocumentsSheet = false
                        onLoadSharedLink(url, title)
                    },
                    onClearError = onClearSharedLinkError,
                    onPresentLocalPdf = {
                        showDocumentsSheet = false
                        presentPdfPicker.launch(arrayOf("application/pdf"))
                    },
                    onMessage = onMessage,
                )
                CloudPresentationsCard(
                    onOpenGoogleDrive = {
                        showDocumentsSheet = false
                        docPicker.launch(cloudPresentationMimeTypes)
                    },
                    onOpenOneDrive = {
                        showDocumentsSheet = false
                        docPicker.launch(cloudPresentationMimeTypes)
                    },
                    onEmbedPresentationLink = { embedUrl, label ->
                        showDocumentsSheet = false
                        onEmbedPresentationLink(embedUrl, label)
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickPickTile(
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
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp,
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 84.dp)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LightweightThumbnail(
    url: String,
    referer: String?,
    contentDescription: String,
) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(url, referer) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val builder = Request.Builder().url(url).header("Accept", "image/*")
                if (!referer.isNullOrBlank()) builder.header("Referer", referer)
                thumbnailHttpClient.newCall(builder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    if (bytes.size > 4 * 1024 * 1024) return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }.getOrNull()
        }
    }

    bitmap?.let { bmp ->
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium),
        )
    }
}
