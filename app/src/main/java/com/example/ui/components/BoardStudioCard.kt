package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoardBackgroundType
import com.example.model.BoardConfig
import com.example.model.BoardElementKind
import com.example.model.BoardPreset
import com.example.model.ConnectedClientInfo
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun BoardStudioCard(
    localIp: String,
    serverPort: Int,
    syncCode: String,
    connectedClients: List<ConnectedClientInfo>,
    draft: BoardConfig,
    customPresets: List<BoardPreset>,
    slideQueue: List<BoardPreset>,
    activeSlideIndex: Int,
    isBoardLive: Boolean,
    liveBoardConfigJson: String,
    boardInstantSync: Boolean,
    resolveLocalBgUrl: (String) -> String,
    onToggleInstantSync: () -> Unit,
    onUpdateDraft: (BoardConfig) -> Unit,
    onCastBoard: (BoardConfig) -> Unit,
    onPickBackgroundImage: (Uri) -> Unit,
    onSavePreset: (String, BoardConfig) -> Unit,
    onDuplicatePreset: (BoardPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
    onAddSlide: (String, BoardConfig) -> Unit,
    onRemoveSlide: (String) -> Unit,
    onMoveSlide: (Int, Int) -> Unit,
    onPlaySlideAt: (Int) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    // Open directly to the visual Showcase Presets Gallery so users immediately see full potential!
    var selectedTab by remember { mutableStateOf(BoardEditorTab.PRESETS) }
    var replayTrigger by remember { mutableStateOf(0) }

    val builtIns = remember(localIp, serverPort, syncCode) {
        BoardPreset.builtInPresets(localIp, serverPort, syncCode)
    }

    val liveConfig = remember(liveBoardConfigJson) {
        BoardConfig.fromJsonString(liveBoardConfigJson)
    }
    val liveTimerRunning = isBoardLive && liveConfig?.timerRunning == true
    val hasUnpushedEdits = remember(isBoardLive, draft, liveConfig) {
        if (!isBoardLive || liveConfig == null) false
        else {
            val normDraft = draft.copy(
                timerEndEpochMs = 0L,
                timerStartEpochMs = 0L,
                timerRunning = false,
                timerPausedRemainingSec = 0,
                selectedElementId = "",
            )
            val normLive = liveConfig.copy(
                timerEndEpochMs = 0L,
                timerStartEpochMs = 0L,
                timerRunning = false,
                timerPausedRemainingSec = 0,
                selectedElementId = "",
            )
            normDraft != normLive
        }
    }

    val bgImageFullUrl = remember(draft.background.type, draft.background.imagePath, serverPort) {
        if (draft.background.type == BoardBackgroundType.IMAGE && draft.background.imagePath.isNotBlank()) {
            resolveLocalBgUrl(draft.background.imagePath)
        } else null
    }

    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickBackgroundImage(uri)
    }

    val pngExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = BoardExporter.exportPng(context, draft, uri, bgImageFullUrl)
                onMessage(
                    if (res.isSuccess) "Exported PNG snapshot (1920px)."
                    else "PNG export failed: ${res.exceptionOrNull()?.message ?: "unknown"}",
                )
            }
        }
    }

    val htmlExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = BoardExporter.exportHtml(context, draft, uri, bgImageFullUrl)
                onMessage(
                    if (res.isSuccess) "Exported offline HTML board snapshot."
                    else "HTML export failed: ${res.exceptionOrNull()?.message ?: "unknown"}",
                )
            }
        }
    }

    StudioCard(modifier = modifier) {
        // 1. Live Controller Header — clean two-line layout so nothing truncates on phones
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tv),
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Board Studio",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            // Material You themed LIVE vs DRAFT pill
            val badgeBg = when {
                isBoardLive && hasUnpushedEdits -> cs.tertiaryContainer
                isBoardLive -> cs.primaryContainer
                else -> cs.surfaceContainerHigh
            }
            val badgeFg = when {
                isBoardLive && hasUnpushedEdits -> cs.onTertiaryContainer
                isBoardLive -> cs.onPrimaryContainer
                else -> cs.onSurfaceVariant
            }
            val badgeDot = when {
                isBoardLive && hasUnpushedEdits -> cs.tertiary
                isBoardLive -> cs.primary
                else -> cs.outline
            }
            val badgeText = when {
                isBoardLive && hasUnpushedEdits -> "EDITED"
                isBoardLive -> "LIVE"
                else -> "DRAFT"
            }
            Surface(
                shape = CircleShape,
                color = badgeBg,
                modifier = Modifier.testTag("board_live_state_badge"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeDot),
                    )
                    Text(
                        text = badgeText,
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = { onUpdateDraft(BoardConfig()) },
                modifier = Modifier.testTag("board_reset_designer"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Reset board design",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        val receiverSummary = if (connectedClients.isEmpty()) {
            "No receiver paired yet · Open /watch on your TV or browser"
        } else {
            val primary = connectedClients.first()
            val extra = connectedClients.size - 1
            "Connected: ${primary.name} (${primary.ip})${if (extra > 0) " +$extra more" else ""}"
        }
        Text(
            text = receiverSummary,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )

        Spacer(Modifier.height(10.dp))

        // 2. Interactive Virtual Canvas (16:9 / 21:9 / 4:3 with true center-aligned layers)
        BoardCanvasPreview(
            config = draft,
            bgImageUrl = bgImageFullUrl,
            onSelectElement = { elId -> onUpdateDraft(draft.copy(selectedElementId = elId)) },
            onUpdateConfig = onUpdateDraft,
            replayTrigger = replayTrigger,
        )

        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Tap · Drag · Pinch to resize",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { replayTrigger++ },
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("board_replay_open_anim_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Replay Intro", fontSize = 12.sp, maxLines = 1)
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3. Multi-Element Layer Switcher & Phone-Friendly Z-Order Bar
        Text("ON SCREEN", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            draft.elements.forEach { el ->
                val isSel = el.id == draft.selectedElementId
                val label = when {
                    el.name.isNotBlank() -> el.name
                    el.kind == BoardElementKind.TEXT -> el.text.take(12).ifBlank { "Text" }
                    else -> el.kind.name.lowercase().replaceFirstChar { it.uppercase() }
                }
                FilterChip(
                    selected = isSel,
                    onClick = { onUpdateDraft(draft.copy(selectedElementId = el.id)) },
                    label = {
                        Text(
                            text = if (el.visible) label else "$label (hidden)",
                            maxLines = 1,
                            fontSize = 12.sp,
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("board_layer_chip_${el.id}"),
                )
            }
        }

        val selectedEl = draft.selectedElement()
        if (selectedEl != null) {
            val selIdx = draft.elements.indexOfFirst { it.id == selectedEl.id }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Selected: ${selectedEl.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = { onUpdateDraft(draft.moveLayer(selectedEl.id, -1)) },
                        enabled = selIdx > 0,
                        modifier = Modifier.testTag("board_layer_down"),
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Send backward", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { onUpdateDraft(draft.moveLayer(selectedEl.id, 1)) },
                        enabled = selIdx in 0 until draft.elements.lastIndex,
                        modifier = Modifier.testTag("board_layer_up"),
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Bring forward", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { onUpdateDraft(draft.duplicateElement(selectedEl.id)) },
                        modifier = Modifier.testTag("board_layer_duplicate"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = "Duplicate layer",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    TextButton(
                        onClick = {
                            onUpdateDraft(draft.updateElement(selectedEl.id) { it.copy(visible = !it.visible) })
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("board_layer_visibility"),
                    ) {
                        Text(
                            text = if (selectedEl.visible) "Hide" else "Show",
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = { onUpdateDraft(draft.removeElement(selectedEl.id)) },
                        enabled = draft.elements.size > 1,
                        modifier = Modifier.testTag("board_layer_delete"),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete layer", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 4. Stacked Live Controls — spacious on narrow phone screens
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Instant Sync", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Text(
                        text = if (boardInstantSync) "Every edit pushes live to the screen automatically" else "Edit privately, then tap Push Live when ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = boardInstantSync,
                    onCheckedChange = { onToggleInstantSync() },
                    modifier = Modifier.testTag("board_instant_sync_switch"),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = { onCastBoard(draft) },
            enabled = draft.hasDisplayableContent(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("cast_board_send_button"),
        ) {
            Icon(painterResource(R.drawable.ic_cast), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    isBoardLive && hasUnpushedEdits -> "Push Updates Live"
                    isBoardLive -> "Re-Sync Live Screen"
                    else -> "Go Live on Screen"
                },
                maxLines = 1,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(Modifier.height(14.dp))

        // 5. Phone-Friendly Scrollable Studio Drawer (opens on Presets Gallery!)
        BoardEditorDrawer(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            config = draft,
            watchUrl = "http://$localIp:$serverPort/watch",
            builtInPresets = builtIns,
            customPresets = customPresets,
            slideQueue = slideQueue,
            activeSlideIndex = activeSlideIndex,
            isBoardLive = isBoardLive,
            liveTimerRunning = liveTimerRunning,
            onUpdateConfig = onUpdateDraft,
            onReplayIntro = { replayTrigger++ },
            onCastConfig = onCastBoard,
            onPickBackgroundImage = {
                bgImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSavePreset = onSavePreset,
            onDuplicatePreset = onDuplicatePreset,
            onDeletePreset = onDeletePreset,
            onAdjustBoardTimer = onAdjustBoardTimer,
            onAddSlide = onAddSlide,
            onRemoveSlide = onRemoveSlide,
            onMoveSlide = onMoveSlide,
            onPlaySlideAt = onPlaySlideAt,
            onExportPng = {
                val slug = draft.title.ifBlank { "lancast-board" }
                    .lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .ifBlank { "lancast-board" }
                pngExportLauncher.launch("$slug.png")
            },
            onExportHtml = {
                val slug = draft.title.ifBlank { "lancast-board" }
                    .lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .ifBlank { "lancast-board" }
                htmlExportLauncher.launch("$slug.html")
            },
        )
    }
}
