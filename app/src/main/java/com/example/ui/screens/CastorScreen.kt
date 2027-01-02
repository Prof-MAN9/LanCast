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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import com.example.model.BoardConfig
import com.example.model.BoardPreset
import com.example.model.BroadcastUiState
import com.example.model.CastMediaKind
import com.example.model.CastSourceTab
import com.example.model.CastStreamMode
import com.example.model.LinkCastPhase
import com.example.model.ReceiverDevice
import com.example.model.ReceiverType
import com.example.model.SlideshowIntervalPreset
import com.example.model.StreamCandidate
import com.example.ui.components.ActiveNonVideoCastCard
import com.example.ui.components.BoardStudioCard
import com.example.ui.components.CastQueueCard
import com.example.ui.components.CastRemoteControlCard
import com.example.ui.components.CastStreamModeSelector
import com.example.ui.components.CloudPresentationsCard
import com.example.ui.components.EmbeddedCastPlayerCard
import com.example.ui.components.LocalFilesPickerCard
import com.example.ui.components.PlaybackExtrasStrip
import com.example.slides.CloudSlidesUiState
import com.example.slides.PresentationControlMode
import com.example.ui.components.CloudSlidesProvidersCard
import com.example.ui.components.PresenterRemoteCard
import com.example.ui.components.StudioCard
import com.example.ui.components.WebPageCastRemoteCard
import com.example.ui.components.YouTubeCastRemoteCard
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
    onScanDevices: () -> Unit,
    onOpenManualTvDialog: () -> Unit,
    onSelectDevice: (String) -> Unit,
    onRemoveManualDevice: (ReceiverDevice) -> Unit,
    onCastCurrent: () -> Unit,
    onRouteToWatch: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSelectCastStreamMode: (CastStreamMode) -> Unit,
    onLocalPlayerLog: (String, String) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onStopCast: () -> Unit,
    onToggleAutoFailover: () -> Unit,
    onSelectSourceTab: (CastSourceTab) -> Unit,
    onToggleAddPickedToQueue: () -> Unit,
    onSelectSlideshowInterval: (SlideshowIntervalPreset) -> Unit,
    onCastLocalUris: (List<Uri>, CastMediaKind?) -> Unit,
    onUpdateBoardDraft: (BoardConfig) -> Unit,
    onCastBoard: (BoardConfig) -> Unit,
    onToggleBoardInstantSync: () -> Unit,
    onPickBoardBackgroundImage: (Uri) -> Unit,
    onSaveBoardPreset: (String, BoardConfig) -> Unit,
    onDuplicateBoardPreset: (BoardPreset) -> Unit,
    onDeleteBoardPreset: (String) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
    resolveLocalBoardBgUrl: (String) -> String,
    onMessage: (String) -> Unit,
    onEnqueueExtracted: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onSkipQueueBy: (Int) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    onClearQueue: () -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onToggleLoop: () -> Unit,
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
    onReloadWebPage: () -> Unit = {},
    onSwitchToWatchForLink: () -> Unit = {},
    onScreenMirrorLink: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    // Zero-permission Android system pickers (Photo Picker + SAF)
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

    val selectedDevice = remember(state.devices, state.selectedDeviceId) {
        state.devices.firstOrNull { it.isSelected } ?: state.devices.firstOrNull()
    }
    var showCompatibilityOptions by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 0. Source Switcher: Web URL | Files | Board
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CastSourceTab.entries.forEachIndexed { index, tab ->
                        val iconRes = when (tab) {
                            CastSourceTab.URL -> R.drawable.ic_link
                            CastSourceTab.FILES -> R.drawable.ic_description
                            CastSourceTab.TEXT_BOARD -> R.drawable.ic_tv
                        }
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = CastSourceTab.entries.size,
                            ),
                            selected = state.castSourceTab == tab,
                            onClick = { onSelectSourceTab(tab) },
                            icon = {
                                Icon(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cast_source_tab_${tab.name.lowercase()}"),
                        ) {
                            Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Clear Target Screen Indicator so users always know where casts will play
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cast_connected),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Sending to: ${selectedDevice?.name ?: "Browser /watch"}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (state.telemetry.viewerCount > 0) {
                                "${state.telemetry.viewerCount} watching"
                            } else {
                                "Code ${state.telemetry.syncCode}"
                            },
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = if (state.telemetry.viewerCount > 0) cs.primary else cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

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

        if (state.castSourceTab == CastSourceTab.FILES) {
            item {
                CloudSlidesProvidersCard(
                    state = cloudSlidesState,
                    onLoadSharedLink = onLoadSharedLink,
                    onClearError = onClearSharedLinkError,
                    onPresentLocalPdf = { presentPdfPicker.launch(arrayOf("application/pdf")) },
                    onMessage = onMessage,
                )
            }
            item {
                LocalFilesPickerCard(
                    addPickedToQueue = state.addPickedToQueue,
                    slideshowInterval = state.slideshowInterval,
                    onToggleAddToQueue = onToggleAddPickedToQueue,
                    onSelectSlideshowInterval = onSelectSlideshowInterval,
                    onPickVideo = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    onPickPhotos = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onPickAudio = {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    onPickDocument = {
                        docPicker.launch(cloudPresentationMimeTypes)
                    },
                )
            }
            item {
                CloudPresentationsCard(
                    onOpenGoogleDrive = { docPicker.launch(cloudPresentationMimeTypes) },
                    onOpenOneDrive = { docPicker.launch(cloudPresentationMimeTypes) },
                    onEmbedPresentationLink = { embedUrl, label ->
                        onUpdateBoardDraft(state.boardDraft.withEmbedPresentation(embedUrl, label))
                        onSelectSourceTab(CastSourceTab.TEXT_BOARD)
                    },
                )
            }
        } else if (state.castSourceTab == CastSourceTab.TEXT_BOARD) {
            item {
                BoardStudioCard(
                    localIp = state.telemetry.localIp,
                    serverPort = state.telemetry.serverPort,
                    syncCode = state.telemetry.syncCode,
                    connectedClients = state.connectedClients,
                    draft = state.boardDraft,
                    customPresets = state.customBoardPresets,
                    isBoardLive = state.castPlayback.isActive && state.castPlayback.activeMediaKind == CastMediaKind.TEXT,
                    liveBoardConfigJson = state.castPlayback.boardConfigJson,
                    boardInstantSync = state.boardInstantSync,
                    resolveLocalBgUrl = resolveLocalBoardBgUrl,
                    onToggleInstantSync = onToggleBoardInstantSync,
                    onUpdateDraft = onUpdateBoardDraft,
                    onCastBoard = onCastBoard,
                    onPickBackgroundImage = onPickBoardBackgroundImage,
                    onSavePreset = onSaveBoardPreset,
                    onDuplicatePreset = onDuplicateBoardPreset,
                    onDeletePreset = onDeleteBoardPreset,
                    onAdjustBoardTimer = onAdjustBoardTimer,
                    onStopCast = onStopCast,
                )
            }
        } else {
        // 1. Unified "Paste a link" Card + explicit "Find video on this page" extraction
        item {
            val isCheckingLink = state.linkCast.phase == LinkCastPhase.CHECKING
            StudioCard {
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
                        text = "Paste a link",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "YouTube uses the official player, direct video/audio/image links play natively, and web pages open right on your TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = state.urlInput,
                    onValueChange = onUrlChange,
                    placeholder = { Text("https://youtu.be/..., .mp4, or any website") },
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
                                Icon(Icons.Filled.Clear, contentDescription = "Clear URL")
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
                                    contentDescription = "Paste URL",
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
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_error_outline),
                                contentDescription = null,
                                tint = cs.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = state.extractionError,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.error,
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
                                    text = state.linkCast.message ?: "YouTube and web pages need the browser receiver (/watch).",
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
                                    Text("Switch to /watch", maxLines = 1)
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
                                    text = state.linkCast.message ?: "This site can't be shown inside LanCast. Use Screen Mirroring instead.",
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
                                    Text("Start mirroring", maxLines = 1)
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
                                    text = state.linkCast.message ?: "Could not check whether this page allows embedding.",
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
                                        Text("Screen mirror", maxLines = 1)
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
                        Text("Cast Link")
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { onExtract(null) },
                    enabled = !state.isExtracting && !isCheckingLink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("castor_extract_button"),
                ) {
                    if (state.isExtracting) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Finding video…")
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_language),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Find video on this page")
                    }
                }

                if (state.recentUrls.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.recentUrls.take(5).forEach { recent ->
                            val short = recent.removePrefix("https://").removePrefix("http://").take(26)
                            FilterChip(
                                selected = state.urlInput == recent,
                                onClick = { onCastLink(recent) },
                                label = { Text(short, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
        }

        // 2. Extracted Media Card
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
                            Surface(
                                shape = CircleShape,
                                color = cs.primaryContainer,
                            ) {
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
                                Surface(
                                    shape = CircleShape,
                                    color = cs.secondaryContainer,
                                ) {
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
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Re-extract fresh stream link",
                                )
                            }
                            IconButton(
                                onClick = onClearExtracted,
                                modifier = Modifier.testTag("castor_clear_extracted_button"),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Remove extracted video")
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
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = media.effectiveUrl,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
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
                                Text(
                                    text = "Compatibility Options",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cs.onSurface,
                                )
                                Text(
                                    text = buildString {
                                        append(if (media.useProxy) "Relay On" else "Direct Link")
                                        append(" · ")
                                        append(if (state.resilienceConfig.autoFailoverCast) "Auto-Backup On" else "Backup Off")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (showCompatibilityOptions) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (showCompatibilityOptions) "Hide compatibility options" else "Show compatibility options",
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
                                    Text("Improves Smart TV compatibility when direct links are blocked", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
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
                                    Text("Automatically tries the next source if playback stalls", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                                Switch(
                                    checked = state.resilienceConfig.autoFailoverCast,
                                    onCheckedChange = { onToggleAutoFailover() },
                                    modifier = Modifier.testTag("castor_autofailover_switch"),
                                )
                            }
                        }
                    }

                    if (!state.castPlayback.isActive) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                        Spacer(Modifier.height(12.dp))

                        CastStreamModeSelector(
                            selectedMode = state.castStreamMode,
                            onSelectMode = onSelectCastStreamMode,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onCastCurrent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("castor_cast_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cast),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Cast to TV", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onRouteToWatch,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("castor_route_watch_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tv),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("To /watch", maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, media.effectiveUrl)
                                onLocalPlayerLog("INFO", "Copied stream URL to clipboard")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("castor_copy_stream_url_button"),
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
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(media.effectiveUrl)))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("castor_open_stream_browser_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_open_in_new),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Test Link", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onEnqueueExtracted,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("castor_enqueue_url_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_queue_list),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Queue", maxLines = 1)
                        }
                    }
                }
            }
        }
        } // end URL tab block

        // 3. Active Playback (Tailored controls for Video, YouTube, Web Page, Audio, Photos, PDF, or TV Board)
        if (state.castPlayback.isActive) {
            when (state.castPlayback.activeMediaKind) {
                CastMediaKind.YOUTUBE -> {
                    item {
                        YouTubeCastRemoteCard(
                            playback = state.castPlayback,
                            youtubeErrorMessage = state.linkCast.youtubeErrorMessage,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeek = onSeek,
                            onSkipBy = onSkipBy,
                            onVolumeChange = onVolumeChange,
                            onToggleMute = onToggleMute,
                            onStopCast = onStopCast,
                            onScreenMirrorInstead = {
                                onScreenMirrorLink(
                                    state.castPlayback.activeStreamUrl.ifBlank { state.urlInput },
                                )
                            },
                        )
                    }
                }
                CastMediaKind.WEBPAGE -> {
                    item {
                        WebPageCastRemoteCard(
                            playback = state.castPlayback,
                            isHttpTarget = state.linkCast.isHttpTarget ||
                                state.castPlayback.activeStreamUrl.startsWith("http://", ignoreCase = true),
                            onReload = onReloadWebPage,
                            onStopCast = onStopCast,
                            onScreenMirrorInstead = {
                                onScreenMirrorLink(
                                    state.castPlayback.activeStreamUrl.ifBlank { state.urlInput },
                                )
                            },
                        )
                    }
                }
                CastMediaKind.VIDEO -> {
                    item {
                        CastStreamModeSelector(
                            selectedMode = state.castStreamMode,
                            onSelectMode = onSelectCastStreamMode,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    item {
                        if (state.castStreamMode == CastStreamMode.PHONE_AND_CAST) {
                            EmbeddedCastPlayerCard(
                                playback = state.castPlayback,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeek = onSeek,
                                onVolumeChange = onVolumeChange,
                                onToggleMute = onToggleMute,
                                onStopCast = onStopCast,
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
                                onStopCast = onStopCast,
                            )
                        }
                    }
                    item {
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
                }
                else -> {
                    item {
                        ActiveNonVideoCastCard(
                            playback = state.castPlayback,
                            hasQueue = state.castQueue.size > 1,
                            slideshowLabel = state.slideshowInterval.label,
                            onTogglePlayPause = onTogglePlayPause,
                            onPrev = { onSkipQueueBy(-1) },
                            onNext = { onSkipQueueBy(1) },
                            onToggleLoop = onToggleLoop,
                            onStopCast = onStopCast,
                            onAdjustBoardTimer = onAdjustBoardTimer,
                        )
                    }
                }
            }
        }

        // 3b. Up Next Cast Queue
        if (state.castQueue.isNotEmpty()) {
            item {
                CastQueueCard(
                    queue = state.castQueue,
                    currentIndex = state.currentQueueIndex,
                    onPlayIndex = onPlayQueueIndex,
                    onRemove = onRemoveQueueItem,
                    onClearAll = onClearQueue,
                )
            }
        }

        // 4. Receivers & TVs Card Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Receivers & TVs",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onScanDevices,
                            enabled = !state.isScanningDevices,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("castor_scan_button"),
                        ) {
                            if (state.isScanningDevices) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(painterResource(R.drawable.ic_radar), contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Scan")
                        }
                        FilledTonalIconButton(
                            onClick = onOpenManualTvDialog,
                            modifier = Modifier.testTag("castor_add_tv_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add manual TV IP")
                        }
                    }
                }
                if (state.devices.size <= 1) {
                    Text(
                        text = "No Smart TV app needed — open /watch or enter your 6-digit code in any TV, laptop, or tablet browser.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        items(state.devices, key = { it.id }) { device ->
            ReceiverRowCard(
                device = device,
                onSelect = { onSelectDevice(device.id) },
                onRemove = { onRemoveManualDevice(device) },
            )
        }
    }
}

@Composable
private fun ReceiverRowCard(
    device: ReceiverDevice,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (device.isSelected) cs.primaryContainer.copy(alpha = 0.65f) else cs.surfaceContainerLow,
        tonalElevation = if (device.isSelected) 2.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onSelect)
            .testTag("receiver_device_${device.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (device.isSelected) cs.primary else cs.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        when (device.type) {
                            ReceiverType.BROWSER_WATCH -> R.drawable.ic_language
                            ReceiverType.DLNA_UPNP -> R.drawable.ic_tv
                            ReceiverType.MANUAL_IP -> R.drawable.ic_cast
                        },
                    ),
                    contentDescription = null,
                    tint = if (device.isSelected) cs.onPrimary else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${device.type.label} · ${device.displayAddress}",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (device.type == ReceiverType.MANUAL_IP) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("remove_tv_${device.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Remove ${device.name}",
                        tint = cs.onSurfaceVariant,
                    )
                }
            }
            if (device.isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected receiver",
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp),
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
