package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppMode
import com.example.model.BroadcastUiState
import com.example.ui.components.ExtractionOverlayDialog
import com.example.ui.components.ManualTvDialog
import com.example.ui.components.QrPairingModal
import com.example.ui.components.QuickHelpModal
import com.example.ui.components.TopBrandHeader
import com.example.ui.screens.CastorScreen
import com.example.ui.screens.ScreenStreamScreen
import com.example.ui.screens.SettingsScreen
import com.example.slides.ActivePresentationState
import com.example.slides.PresentationControlMode
import com.example.slides.PresentationScreenState
import com.example.ui.theme.LanCastTheme
import com.example.viewmodel.CloudSlidesViewModel
import com.example.viewmodel.LanCastViewModel
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.Locale

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_REQUEST_START_MIRROR = "extra_request_start_mirror"
    }

    private val viewModel: LanCastViewModel by viewModels()
    private val cloudSlidesViewModel: CloudSlidesViewModel by viewModels()
    private val pendingStartMirrorFromTile = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }
        setContent {
            val systemDark = isSystemInDarkTheme()
            var isDarkTheme by rememberSaveable { mutableStateOf(systemDark) }
            val startMirrorTrigger by pendingStartMirrorFromTile
            LanCastTheme(darkTheme = isDarkTheme, dynamicColor = true) {
                LanCastApp(
                    viewModel = viewModel,
                    cloudSlidesViewModel = cloudSlidesViewModel,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { isDarkTheme = !isDarkTheme },
                    startMirrorFromTile = startMirrorTrigger,
                    onConsumedTileStartMirror = { pendingStartMirrorFromTile.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming == null) return
        if (incoming.getBooleanExtra(EXTRA_REQUEST_START_MIRROR, false)) {
            incoming.removeExtra(EXTRA_REQUEST_START_MIRROR)
            viewModel.setMode(AppMode.MIRROR)
            pendingStartMirrorFromTile.value = true
            return
        }
        when (val payload = com.example.util.ShareIntentParser.parse(incoming)) {
            is com.example.util.ParsedSharePayload.SharedText -> {
                incoming.removeExtra(Intent.EXTRA_TEXT)
                viewModel.handleSharedText(payload.text)
            }
            is com.example.util.ParsedSharePayload.SharedMedia -> {
                incoming.removeExtra(Intent.EXTRA_STREAM)
                viewModel.setMode(AppMode.CAST)
                viewModel.castLocalUris(payload.uris, payload.kind)
            }
            com.example.util.ParsedSharePayload.Empty -> Unit
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshNetworkIp()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val isCasting = viewModel.uiState.value.castPlayback.isActive
        if (isCasting && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            val delta = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 0.05f else -0.05f
            viewModel.nudgeCastVolume(delta)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun LanCastApp(
    viewModel: LanCastViewModel,
    cloudSlidesViewModel: CloudSlidesViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    startMirrorFromTile: Boolean = false,
    onConsumedTileStartMirror: () -> Unit = {},
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val incomingVideoTrack by viewModel.incomingRemoteVideoTrack.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val cloudSlidesState by cloudSlidesViewModel.uiState.collectAsStateWithLifecycle()
    var showHelpModal by rememberSaveable { mutableStateOf(false) }
    var showTvPickerSheet by rememberSaveable { mutableStateOf(false) }
    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }
    var showQrScannerDialog by rememberSaveable { mutableStateOf(false) }
    var manualOpenFirstRunGuide by rememberSaveable { mutableStateOf(false) }

    val selectedDeviceName = remember(state.devices, state.selectedDeviceId) {
        (state.devices.firstOrNull { it.isSelected } ?: state.devices.firstOrNull())?.name
            ?.replace("Browser /watch", "Browser TV")
            ?: "Browser TV"
    }

    LaunchedEffect(cs, isDarkTheme) {
        viewModel.updateThemePalette(
            com.example.ui.theme.LanCastThemePalette.fromColorScheme(cs, isDarkTheme),
        )
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    BackHandler(enabled = state.activeMode != AppMode.CAST) {
        viewModel.setMode(AppMode.CAST)
    }

    LaunchedEffect(Unit) {
        viewModel.openExternalUrlEvents.collect { url ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startMirrorService(result.resultCode, result.data!!)
        } else {
            viewModel.cancelPendingMirrorLaunch()
        }
    }

    val launchNotificationThenProjection: () -> Unit = {
        val projMgr = context.getSystemService(MediaProjectionManager::class.java)
        if (projMgr != null) {
            mediaProjectionLauncher.launch(projMgr.createScreenCaptureIntent())
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        launchNotificationThenProjection()
    }

    val audioForMirrorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setMicPermissionResult(granted)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchNotificationThenProjection()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setMicPermissionResult(granted)
    }

    val requestStartMirror: () -> Unit = {
        val wantsAudio = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && state.mirrorConfig.systemAudioEnabled) ||
            state.mirrorConfig.micEnabled
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (wantsAudio && !hasAudioPerm) {
            audioForMirrorLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchNotificationThenProjection()
        }
    }

    LaunchedEffect(startMirrorFromTile) {
        if (startMirrorFromTile) {
            onConsumedTileStartMirror()
            if (!state.isMirroring) requestStartMirror()
        }
    }

    val requestToggleMic: () -> Unit = {
        if (!state.mirrorConfig.micEnabled && !state.hasMicPermission) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.toggleMicAudio()
        }
    }

    val stopActiveNowPlaying: () -> Unit = {
        when {
            state.isMirroring -> viewModel.stopMirrorService()
            cloudSlidesState.presentation.isActive -> cloudSlidesViewModel.endPresentation { viewModel.stopCast() }
            else -> viewModel.stopCast()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        Scaffold(
            containerColor = cs.surface,
            contentColor = cs.onSurface,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isWide) {
                    Column {
                        com.example.ui.components.NowPlayingBar(
                            state = state,
                            presentation = cloudSlidesState.presentation,
                            onExpand = { showNowPlayingSheet = true },
                            onTogglePlayPause = { viewModel.toggleCastPlayPause() },
                            onStop = stopActiveNowPlaying,
                        )
                        NavigationBar(
                            containerColor = cs.surfaceContainer,
                            tonalElevation = 2.dp,
                        ) {
                            AppMode.entries.forEach { mode ->
                                val selected = state.activeMode == mode
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.setMode(mode) },
                                    icon = { ModeNavIcon(mode = mode, selected = selected) },
                                    label = { Text(text = mode.label, maxLines = 1) },
                                    modifier = Modifier.testTag("mode_tab_${mode.name.lowercase(Locale.US)}"),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    NavigationRail(
                        containerColor = cs.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                        header = {
                            FilledTonalIconButton(
                                onClick = { viewModel.setShowQrModal(true) },
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_qr_code),
                                    contentDescription = "QR Code",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    ) {
                        AppMode.entries.forEach { mode ->
                            val selected = state.activeMode == mode
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.setMode(mode) },
                                icon = { ModeNavIcon(mode = mode, selected = selected) },
                                label = { Text(mode.label, maxLines = 1) },
                                modifier = Modifier.testTag("mode_tab_${mode.name.lowercase(Locale.US)}"),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 760.dp),
                        ) {
                            TopBrandHeader(
                                status = state.status,
                                telemetry = state.telemetry,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = onToggleTheme,
                                onOpenQr = { viewModel.setShowQrModal(true) },
                                selectedDeviceName = selectedDeviceName,
                                onOpenTvPicker = { showTvPickerSheet = true },
                                onOpenHelp = { showHelpModal = true },
                            )
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                            ActiveModeContent(
                                state = state,
                                viewModel = viewModel,
                                cloudSlidesViewModel = cloudSlidesViewModel,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = onToggleTheme,
                                onStartMirror = requestStartMirror,
                                onToggleMic = requestToggleMic,
                                onOpenTvPicker = { showTvPickerSheet = true },
                                onOpenFirstRunGuide = { manualOpenFirstRunGuide = true },
                                modifier = Modifier.weight(1f),
                            )
                            com.example.ui.components.NowPlayingBar(
                                state = state,
                                presentation = cloudSlidesState.presentation,
                                onExpand = { showNowPlayingSheet = true },
                                onTogglePlayPause = { viewModel.toggleCastPlayPause() },
                                onStop = stopActiveNowPlaying,
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    TopBrandHeader(
                        status = state.status,
                        telemetry = state.telemetry,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        onOpenQr = { viewModel.setShowQrModal(true) },
                        selectedDeviceName = selectedDeviceName,
                        onOpenTvPicker = { showTvPickerSheet = true },
                        onOpenHelp = { showHelpModal = true },
                    )
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                    ActiveModeContent(
                        state = state,
                        viewModel = viewModel,
                        cloudSlidesViewModel = cloudSlidesViewModel,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        onStartMirror = requestStartMirror,
                        onToggleMic = requestToggleMic,
                        onOpenTvPicker = { showTvPickerSheet = true },
                        onOpenFirstRunGuide = { manualOpenFirstRunGuide = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showTvPickerSheet) {
        val currentTv = state.devices.firstOrNull { it.id == state.selectedDeviceId }
        com.example.ui.components.TvPickerSheet(
            state = state,
            onDismiss = { showTvPickerSheet = false },
            onSelectDevice = { viewModel.selectDevice(it) },
            onScanDevices = { viewModel.scanLanDevices() },
            onOpenManualTvDialog = { viewModel.setShowManualTvDialog(true) },
            onRemoveManualDevice = { viewModel.removeManualTv(it) },
            onOpenQr = { viewModel.setShowQrModal(true) },
            onCopyMessage = { viewModel.showMessage(it) },
            extraHeaderContent = {
                com.example.ui.components.SavedScreensHeaderSection(
                    savedScreens = state.savedScreens,
                    canSaveCurrentTv = currentTv != null,
                    defaultSaveName = currentTv?.name?.replace("Browser /watch", "Browser TV").orEmpty().ifBlank { "My TV" },
                    onScanQrClick = {
                        showTvPickerSheet = false
                        showQrScannerDialog = true
                    },
                    onSaveCurrentTv = { viewModel.saveScreenForCurrentTv(it) },
                    onReconnectScreen = {
                        showTvPickerSheet = false
                        viewModel.reconnectSavedScreen(it)
                    },
                    onForgetScreen = { viewModel.forgetSavedScreen(it) },
                )
            },
        )
    }

    if (showQrScannerDialog) {
        com.example.ui.components.QrScannerDialog(
            onPairingCodeAccepted = { code, hostUrl ->
                showQrScannerDialog = false
                viewModel.handleScannedPairingCode(code, hostUrl)
            },
            onDismiss = { showQrScannerDialog = false },
        )
    }

    if (!state.hasCompletedOnboarding || manualOpenFirstRunGuide) {
        com.example.ui.components.FirstRunGuideDialog(
            syncCode = state.telemetry.syncCode,
            watchUrl = state.telemetry.watchUrl,
            onFinish = { goal ->
                manualOpenFirstRunGuide = false
                viewModel.completeOnboarding(goal?.targetTab)
            },
            onOpenQr = { viewModel.setShowQrModal(true) },
            onOpenScanner = { showQrScannerDialog = true },
            onDismiss = {
                manualOpenFirstRunGuide = false
                viewModel.completeOnboarding(null)
            },
        )
    }

    if (showNowPlayingSheet) {
        val isDlnaTarget = state.devices.firstOrNull { it.id == state.castPlayback.targetDeviceId }?.type == com.example.model.ReceiverType.DLNA_UPNP
        com.example.ui.components.NowPlayingSheet(
            state = state,
            onDismiss = { showNowPlayingSheet = false },
            onStopMirror = { viewModel.stopMirrorService() },
            onStopCast = stopActiveNowPlaying,
            onTogglePlayPause = { viewModel.toggleCastPlayPause() },
            onSeek = { viewModel.seekCast(it) },
            onSkipBy = { viewModel.skipCastBy(it) },
            onSelectCastStreamMode = { viewModel.setCastStreamMode(it) },
            onLocalPlayerLog = { lvl, msg -> viewModel.onLocalPlayerLog(lvl, msg) },
            onVolumeChange = { viewModel.setCastVolume(it) },
            onToggleMute = { viewModel.toggleCastMute() },
            onSelectPlaybackSpeed = { viewModel.setCastPlaybackSpeed(it) },
            onToggleLoop = { viewModel.toggleCastLoop() },
            onSkipQueueBy = { viewModel.skipQueueBy(it) },
            onPlayQueueIndex = { viewModel.playQueueItemAt(it) },
            onRemoveQueueItem = { viewModel.removeQueueItem(it) },
            onClearQueue = { viewModel.clearCastQueue() },
            onSelectSleepTimer = { viewModel.setSleepTimer(it) },
            onAdjustBoardTimer = { viewModel.adjustActiveBoardTimer(it) },
            onReloadWebPage = { viewModel.reloadWebPage() },
            onScreenMirrorInstead = { url ->
                if (!viewModel.prepareMirrorWithLink(url)) {
                    requestStartMirror()
                }
            },
            extraControls = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.isMirroring) {
                        PrivacyPauseToggleButton(
                            paused = state.privacyPaused,
                            onToggle = { viewModel.togglePrivacyPause() },
                        )
                    }
                    if (state.isMirroring ||
                        state.castPlayback.activeMediaKind == com.example.model.CastMediaKind.IMAGE ||
                        state.castPlayback.activeMediaKind == com.example.model.CastMediaKind.PDF ||
                        cloudSlidesState.presentation.isActive
                    ) {
                        com.example.ui.components.LaserPointerPad(
                            onLaserUpdate = { x, y, active -> viewModel.sendLaserPoint(x, y, active) },
                        )
                    }
                    if (state.runOfShow.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { viewModel.stepShowBy(-1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("Show Back", maxLines = 1)
                            }
                            androidx.compose.material3.Button(
                                onClick = { viewModel.stepShowBy(1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("Show Next", maxLines = 1)
                            }
                        }
                    }
                    com.example.ui.components.SubtitleControlsCard(
                        playback = state.castPlayback,
                        subtitlePrefs = state.subtitlePrefs,
                        isDlnaTarget = isDlnaTarget,
                        onLoadSubtitleUri = { viewModel.loadLocalSubtitleUri(it) },
                        onSelectTrack = { viewModel.selectSubtitleTrack(it) },
                        onToggleEnabled = { viewModel.toggleSubtitlesEnabled() },
                        onSelectSize = { viewModel.selectSubtitleSize(it) },
                    )
                }
            },
        )
    }

    state.pendingResumePrompt?.let { resumeItem ->
        com.example.ui.components.ResumePlaybackDialog(
            item = resumeItem,
            onResume = { viewModel.castHistoryItemNow(resumeItem, resumeItem.positionSeconds) },
            onStartOver = { viewModel.castHistoryItemNow(resumeItem, 0L) },
            onDismiss = { viewModel.dismissResumePrompt() },
        )
    }

    if (state.showQrModal) {
        QrPairingModal(
            telemetry = state.telemetry,
            onDismiss = { viewModel.setShowQrModal(false) },
            onCopied = { msg ->
                viewModel.showMessage(msg)
                viewModel.setShowQrModal(false)
            },
        )
    }

    if (state.showManualTvDialog) {
        ManualTvDialog(
            onDismiss = { viewModel.setShowManualTvDialog(false) },
            onAdd = { name, ip, port -> viewModel.addManualTv(name, ip, port) },
        )
    }

    if (showHelpModal) {
        QuickHelpModal(
            syncCode = state.telemetry.syncCode,
            watchUrl = state.telemetry.watchUrl,
            onDismiss = { showHelpModal = false },
            onOpenQr = { viewModel.setShowQrModal(true) },
        )
    }

    if (state.extractionOverlayVisible) {
        ExtractionOverlayDialog(
            nonce = state.extractionNonce,
            targetUrl = state.extractionTargetUrl,
            stageText = state.extractionStageText,
            isDirectUrl = state.extractionIsDirectUrl,
            isCompleted = state.extractionCompleted,
            extractedMedia = state.extractedMedia,
            activeStreamMode = state.castStreamMode,
            cookieCount = state.extractionCookieCount,
            hitsCount = state.extractionHitsCount,
            onHarvestReady = { nonce, payload -> viewModel.submitWebViewHarvest(nonce, payload) },
            onStageUpdate = { text -> viewModel.updateExtractionStage(text) },
            onPlayInMode = { mode -> viewModel.playExtractedInMode(mode) },
            onCancel = { viewModel.cancelExtraction() },
        )
    }

    val activeTrack = incomingVideoTrack
    if (activeTrack != null) {
        val eglContext = remember(activeTrack) {
            viewModel.server.webRtcEngine.getEglContext()
        }
        CloudIncomingVideoModal(
            videoTrack = activeTrack,
            eglContext = eglContext,
            remotePeerLabel = state.cloudCast.activeRemotePeerId ?: "Remote Peer",
            routeLabel = state.cloudCast.routeLabel,
            onDisconnect = { viewModel.disconnectCloudCast() },
        )
    }

    val pendingApproval = state.cloudCast.pendingApproval
    if (pendingApproval != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.denyPendingDevice(pendingApproval.requestId) },
            title = {
                Text(
                    text = "Allow this TV?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                val detail = if (pendingApproval.deviceId == null) {
                    "${pendingApproval.deviceLabel} wants to connect using your pairing code. It didn't share a device ID, so you'll be asked every time."
                } else {
                    "${pendingApproval.deviceLabel} wants to connect using your pairing code. Allowed TVs won't be asked again when reconnecting."
                }
                Text(text = detail)
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = { viewModel.allowPendingDevice(pendingApproval.requestId) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dialog_allow_device_button"),
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                androidx.compose.material3.OutlinedButton(
                    onClick = { viewModel.denyPendingDevice(pendingApproval.requestId) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dialog_deny_device_button"),
                ) {
                    Text("Deny")
                }
            },
        )
    }
}

@Composable
private fun ModeNavIcon(mode: AppMode, selected: Boolean) {
    when (mode) {
        AppMode.CAST -> Icon(
            painter = painterResource(if (selected) R.drawable.ic_cast_connected else R.drawable.ic_cast),
            contentDescription = mode.label,
            modifier = Modifier.size(22.dp),
        )
        AppMode.MIRROR -> Icon(
            painter = painterResource(R.drawable.ic_screen_share),
            contentDescription = mode.label,
            modifier = Modifier.size(22.dp),
        )
        AppMode.BOARD -> Icon(
            painter = painterResource(R.drawable.ic_tv),
            contentDescription = mode.label,
            modifier = Modifier.size(22.dp),
        )
        AppMode.SETTINGS -> Icon(
            imageVector = if (selected) Icons.Filled.Settings else Icons.Outlined.Settings,
            contentDescription = mode.label,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ActiveModeContent(
    state: BroadcastUiState,
    viewModel: LanCastViewModel,
    cloudSlidesViewModel: CloudSlidesViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onStartMirror: () -> Unit,
    onToggleMic: () -> Unit,
    onOpenTvPicker: () -> Unit,
    onOpenFirstRunGuide: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cloudSlidesState by cloudSlidesViewModel.uiState.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val broadcastPresentation: (ActivePresentationState) -> Unit = { pres ->
        when (pres.screenState) {
            PresentationScreenState.BLACKOUT -> viewModel.broadcastPresentationBlankScreen(
                isWhite = false,
                title = "${pres.title} (Blackout)",
            )
            PresentationScreenState.WHITE_SCREEN -> viewModel.broadcastPresentationBlankScreen(
                isWhite = true,
                title = "${pres.title} (White Screen)",
            )
            PresentationScreenState.SLIDE -> {
                if (pres.controlMode == PresentationControlMode.LIVE_EMBED && pres.canUseEmbedMode) {
                    viewModel.broadcastPresentationEmbed(pres.activeEmbedUrl(), pres.title)
                } else {
                    pres.currentSlide?.let { slide ->
                        viewModel.broadcastPresentationSlide(
                            deckKey = pres.deckKey,
                            slideFileName = slide.imageFileName,
                            title = slide.title,
                            revision = pres.revision,
                        )
                    }
                }
            }
        }
    }
    val view = androidx.compose.ui.platform.LocalView.current
    val keepAwakeActive = state.keepScreenAwake && (state.isMirroring || state.castPlayback.isActive)
    androidx.compose.runtime.DisposableEffect(view, keepAwakeActive) {
        val prev = view.keepScreenOn
        if (keepAwakeActive) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }

    Crossfade(
        targetState = state.activeMode,
        animationSpec = tween(durationMillis = 180),
        modifier = modifier,
        label = "modeCrossfade",
    ) { mode ->
        when (mode) {
            AppMode.CAST -> CastorScreen(
                state = state,
                onUrlChange = { viewModel.updateUrlInput(it) },
                onCastLink = { viewModel.castPastedLink(it) },
                onTryPageAnyway = { viewModel.tryCastWebPageAnyway() },
                onSwitchToWatchForLink = { viewModel.switchToWatchAndCastLink() },
                onScreenMirrorLink = { url ->
                    if (!viewModel.prepareMirrorWithLink(url)) {
                        onStartMirror()
                    }
                },
                onExtract = { viewModel.extractStream(it) },
                onRetryCookieless = { viewModel.extractStream(overrideUrl = it, skipBrowserCookies = true) },
                onSelectCandidate = { viewModel.selectCandidate(it) },
                onToggleProxy = { viewModel.toggleProxyMode() },
                onClearExtracted = { viewModel.clearExtractedMedia() },
                onCastCurrent = { viewModel.castCurrentMedia() },
                onRouteToWatch = { viewModel.routeToWatchReceiver() },
                onSelectCastStreamMode = { viewModel.setCastStreamMode(it) },
                onLocalPlayerLog = { lvl, msg -> viewModel.onLocalPlayerLog(lvl, msg) },
                onToggleAutoFailover = { viewModel.toggleAutoFailoverCast() },
                onToggleAddPickedToQueue = { viewModel.toggleAddPickedToQueue() },
                onSelectSlideshowInterval = { viewModel.setSlideshowInterval(it) },
                onCastLocalUris = { uris, kind -> viewModel.castLocalUris(uris, kind) },
                onEmbedPresentationLink = { embedUrl, label ->
                    viewModel.updateBoardDraft(state.boardDraft.withEmbedPresentation(embedUrl, label))
                    viewModel.setMode(AppMode.BOARD)
                },
                onMessage = { viewModel.showMessage(it) },
                onEnqueueExtracted = { viewModel.enqueueCurrentExtractedMedia() },
                onPlayNextLink = { viewModel.playNextLink(it) },
                extraRecentSection = {
                    com.example.ui.components.RecentAndFavoritesSection(
                        items = state.playbackHistory,
                        onCastItem = { viewModel.requestCastHistoryItem(it) },
                        onPlayNext = { viewModel.playNextLink(it.urlOrMediaId, it.title, it.kind) },
                        onToggleFavorite = { viewModel.toggleHistoryFavorite(it) },
                        onClearHistory = { keepFavs -> viewModel.clearPlaybackHistory(keepFavs) },
                    )
                },
                cloudSlidesState = cloudSlidesState,
                onLoadSharedLink = { url, title ->
                    cloudSlidesViewModel.startSharedLinkPresentation(
                        rawUrl = url,
                        customTitle = title,
                        onNotice = { viewModel.showMessage(it) },
                        onError = { viewModel.showMessage(it) },
                        onBroadcastReady = broadcastPresentation,
                    )
                },
                onClearSharedLinkError = { cloudSlidesViewModel.clearSharedLinkError() },
                onPresentLocalPdf = { uri ->
                    cloudSlidesViewModel.startLocalPdfPresentation(
                        uri = uri,
                        onError = { viewModel.showMessage(it) },
                        onBroadcastReady = broadcastPresentation,
                    )
                },
                onPresenterPrev = { cloudSlidesViewModel.previousSlide(broadcastPresentation) },
                onPresenterNext = { cloudSlidesViewModel.nextSlide(broadcastPresentation) },
                onPresenterJump = { idx -> cloudSlidesViewModel.goToSlide(idx, broadcastPresentation) },
                onPresenterToggleBlackout = {
                    cloudSlidesViewModel.toggleScreenState(PresentationScreenState.BLACKOUT, broadcastPresentation)
                },
                onPresenterToggleWhite = {
                    cloudSlidesViewModel.toggleScreenState(PresentationScreenState.WHITE_SCREEN, broadcastPresentation)
                },
                onPresenterToggleTimer = { cloudSlidesViewModel.toggleTimer() },
                onPresenterResetTimer = { cloudSlidesViewModel.resetTimer() },
                onPresenterToggleAutoAdvance = { cloudSlidesViewModel.toggleAutoAdvance(broadcastPresentation) },
                onPresenterCycleAutoSec = { cloudSlidesViewModel.cycleAutoAdvanceSeconds() },
                onPresenterSelectMode = { mode -> cloudSlidesViewModel.setControlMode(mode, broadcastPresentation) },
                onPresenterEndShow = {
                    cloudSlidesViewModel.endPresentation { viewModel.stopCast() }
                },
            )
            AppMode.MIRROR -> ScreenStreamScreen(
                state = state,
                onStartMirrorClick = onStartMirror,
                onStopMirrorClick = { viewModel.stopMirrorService() },
                onSelectQualityPreset = { viewModel.applyMirrorQualityPreset(it) },
                onCopyUrl = { viewModel.showMessage(it) },
                onOpenQr = { viewModel.setShowQrModal(true) },
                onToggleSystemAudio = { viewModel.toggleSystemAudio() },
                onToggleMicAudio = onToggleMic,
                onSystemGainChange = { viewModel.setSystemGain(it) },
                onMicGainChange = { viewModel.setMicGain(it) },
                onToggleSystemMute = { viewModel.toggleSystemMute() },
                onToggleMicMute = { viewModel.toggleMicMute() },
                onDisconnectCloudCast = { viewModel.disconnectCloudCast() },
                onReconnectCloudHost = { viewModel.reconnectCloudHost() },
                onAllowPendingDevice = { viewModel.allowPendingDevice(it) },
                onDenyPendingDevice = { viewModel.denyPendingDevice(it) },
                onForgetAllowedDevices = { viewModel.forgetAllowedDevices() },
                onCopyCloudDiagnostics = {
                    val report = viewModel.buildCloudDiagnosticsReport()
                    com.example.ui.components.copyToClipboard(ctx, report)
                    viewModel.showMessage("Copied diagnostics (secrets & full IPs removed).")
                },
                extraMirrorControls = if (state.isMirroring) {
                    {
                        PrivacyPauseToggleButton(
                            paused = state.privacyPaused,
                            onToggle = { viewModel.togglePrivacyPause() },
                        )
                    }
                } else null,
            )
            AppMode.BOARD -> com.example.ui.screens.BoardScreen(
                state = state,
                resolveLocalBoardBgUrl = { viewModel.resolveLocalBoardImageUrl(it) },
                onUpdateBoardDraft = { viewModel.updateBoardDraft(it) },
                onCastBoard = { viewModel.pushBoardLive(it) },
                onToggleBoardInstantSync = { viewModel.toggleBoardInstantSync() },
                onPickBoardBackgroundImage = { viewModel.setBoardBackgroundImage(it) },
                onSaveBoardPreset = { name, cfg -> viewModel.saveBoardPreset(name, cfg) },
                onDuplicateBoardPreset = { viewModel.duplicateBoardPreset(it) },
                onDeleteBoardPreset = { viewModel.deleteBoardPreset(it) },
                onAdjustBoardTimer = { viewModel.adjustActiveBoardTimer(it) },
                onStopCast = { viewModel.stopCast() },
                extraContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        com.example.ui.components.RunOfShowCard(
                            items = state.runOfShow,
                            activeIndex = state.activeShowIndex,
                            onAddCurrentBoard = { viewModel.addCurrentBoardToShow() },
                            onAddCurrentVideo = { viewModel.addCurrentVideoToShow() },
                            canAddCurrentVideo = state.castPlayback.isActive &&
                                (state.castPlayback.activeMediaKind == com.example.model.CastMediaKind.VIDEO ||
                                    state.castPlayback.activeMediaKind == com.example.model.CastMediaKind.YOUTUBE),
                            onStepNext = { viewModel.stepShowBy(1) },
                            onStepBack = { viewModel.stepShowBy(-1) },
                            onJumpToIndex = { viewModel.jumpShowTo(it) },
                            onMoveItem = { from, to -> viewModel.moveShowItem(from, to) },
                            onRemoveItem = { viewModel.removeShowItem(it) },
                        )
                        com.example.ui.components.ScheduledBoardsCard(
                            schedules = state.scheduledBoards,
                            onAddScheduleForCurrentBoard = { h, m -> viewModel.scheduleCurrentBoard(h, m) },
                            onToggleSchedule = { viewModel.toggleScheduledBoard(it) },
                            onRemoveSchedule = { viewModel.removeScheduledBoard(it) },
                        )
                        val qaBase = state.telemetry.baseUrl.ifBlank { "http://${state.telemetry.localIp}:${state.telemetry.serverPort}" }
                        val qaUrl = "$qaBase/qa?g=${state.qaGuestToken}"
                        com.example.ui.components.AudienceQaCard(
                            qaUrl = qaUrl,
                            submissionsOpen = state.qaSubmissionsOpen,
                            questions = state.qaQuestions,
                            activeQuestion = state.activeQaQuestion,
                            onToggleOpen = { viewModel.toggleQaSubmissionsOpen(it) },
                            onRotateGuestLink = { viewModel.rotateQaGuestLink() },
                            onApprove = { viewModel.approveQaQuestion(it) },
                            onDismiss = { viewModel.dismissQaQuestion(it) },
                            onShowOnTv = { viewModel.showQaOnTv(it) },
                            onClearFromTv = { viewModel.clearQaFromTv() },
                        )
                    }
                },
            )
            AppMode.SETTINGS -> SettingsScreen(
                state = state,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onOpenTvPicker = onOpenTvPicker,
                onOpenFirstRunGuide = onOpenFirstRunGuide,
                onForgetAllowedDevices = { viewModel.forgetAllowedDevices() },
                onCopyCloudDiagnostics = {
                    val report = viewModel.buildCloudDiagnosticsReport()
                    com.example.ui.components.copyToClipboard(ctx, report)
                    viewModel.showMessage("Copied diagnostics (secrets & full IPs removed).")
                },
                onSavePin = { enabled, pin -> viewModel.saveAccessPin(enabled, pin) },
                onClearPin = { viewModel.clearAccessPin() },
                onSelectAudioQuality = { viewModel.setAudioQuality(it) },
                onToggleSoftLimiter = { viewModel.toggleSoftLimiter() },
                onToggleReceiverOffload = { viewModel.toggleReceiverOffload() },
                onSelectResolution = { viewModel.setResolution(it) },
                onSelectFrameRate = { viewModel.setFrameRate(it) },
                onChangeBitrate = { viewModel.setBitrate(it) },
                onToggleRedundantStreaming = { viewModel.toggleRedundantStreaming() },
                onSelectTransportMode = { viewModel.setTransportMode(it) },
                onToggleMultiDeviceOptimizer = { viewModel.toggleMultiDeviceOptimizer() },
                onToggleStunFallback = { viewModel.toggleStunFallback() },
                onToggleAutoReconnect = { viewModel.toggleAutoReconnect() },
                onSelectGraceWindow = { viewModel.setGraceWindow(it) },
                onToggleKeepWifiAwake = { viewModel.toggleKeepWifiAwake() },
                onForceRestartServer = { viewModel.forceRestartServer() },
                onKickClient = { viewModel.kickConnectedClient(it) },
                onToggleDiagnostics = { viewModel.toggleDiagnostics() },
                onClearLogs = { viewModel.clearDiagnosticLogs() },
                onResetDefaults = { viewModel.resetToRecommendedDefaults() },
                onSelectSlideshowInterval = { viewModel.setSlideshowInterval(it) },
                onSelectSleepTimer = { viewModel.setSleepTimer(it) },
                onToggleKeepScreenAwake = { viewModel.toggleKeepScreenAwake() },
                onToggleDefaultLoop = { viewModel.toggleCastLoop() },
                onSelectDefaultSpeed = { viewModel.setCastPlaybackSpeed(it) },
                onToggleYtDlpAutoUpdate = { viewModel.toggleYtDlpAutoUpdate() },
                onUpdateYtDlpNow = { viewModel.checkYtDlpUpdateNow() },
                onMessage = { viewModel.showMessage(it) },
            )
        }
    }
}

@Composable
private fun CloudIncomingVideoModal(
    videoTrack: VideoTrack,
    eglContext: EglBase.Context?,
    remotePeerLabel: String,
    routeLabel: String,
    onDisconnect: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDisconnect,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = cs.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Receiving Cloud Stream",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onBackground,
                        )
                        Text(
                            text = "$remotePeerLabel · $routeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                        )
                    }
                    FilledTonalButton(
                        onClick = onDisconnect,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = cs.errorContainer,
                            contentColor = cs.onErrorContainer,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("close_incoming_cloud_stream"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close incoming stream",
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Close", modifier = Modifier.padding(start = 6.dp))
                    }
                }

                androidx.compose.runtime.key(videoTrack, eglContext) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.surfaceContainerLowest),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceViewRenderer(ctx).apply {
                                    id = View.generateViewId()
                                    if (eglContext != null) {
                                        runCatching { init(eglContext, null) }
                                    }
                                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                                    setEnableHardwareScaler(true)
                                    runCatching { videoTrack.addSink(this) }
                                }
                            },
                            onRelease = { renderer ->
                                runCatching { videoTrack.removeSink(renderer) }
                                runCatching { renderer.release() }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyPauseToggleButton(
    paused: Boolean,
    onToggle: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick = onToggle,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (paused) cs.errorContainer else cs.secondaryContainer,
            contentColor = if (paused) cs.onErrorContainer else cs.onSecondaryContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("privacy_pause_toggle_button"),
    ) {
        Icon(
            painter = painterResource(if (paused) R.drawable.ic_screen_share else R.drawable.ic_pause),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (paused) "Resume Live Screen & Audio" else "Privacy Pause (Blank TV & Mute)",
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
