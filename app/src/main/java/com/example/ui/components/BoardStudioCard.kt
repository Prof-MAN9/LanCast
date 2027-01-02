package com.example.ui.components

import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.model.BoardLayout
import com.example.model.BoardOverflowHelper
import com.example.model.BoardPreset
import com.example.model.BoardSituation
import com.example.model.ConnectedClientInfo
import com.example.ui.theme.JetBrainsMono
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardStudioCard(
    localIp: String,
    serverPort: Int,
    syncCode: String,
    connectedClients: List<ConnectedClientInfo>,
    draft: BoardConfig,
    customPresets: List<BoardPreset>,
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
    onStopCast: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val is24h = remember(context) { DateFormat.is24HourFormat(context) }

    var selectedTab by remember { mutableStateOf(BoardEditorTab.TEXT) }
    var replayTrigger by remember { mutableIntStateOf(0) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var layersExpanded by remember { mutableStateOf(false) }

    val builtIns = remember(localIp, serverPort, syncCode, is24h) {
        BoardPreset.builtInPresets(localIp, serverPort, syncCode, use24Hour = is24h)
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
        if (draft.background.imagePath.isNotBlank() &&
            (draft.background.type == BoardBackgroundType.IMAGE || draft.layout != BoardLayout.CUSTOM)
        ) {
            resolveLocalBgUrl(draft.background.imagePath)
        } else null
    }

    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickBackgroundImage(uri)
    }

    val overflowWarning = remember(draft) { BoardOverflowHelper.check(draft) }

    StudioCard(modifier = modifier) {
        // Header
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
                text = "Board",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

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
                onClick = { onUpdateDraft(BoardPreset.forSituation(BoardSituation.WELCOME, use24Hour = is24h)) },
                modifier = Modifier.testTag("board_reset_designer"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Reset board",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        val receiverSummary = if (connectedClients.isEmpty()) {
            "No TV connected · Open /watch on your TV or browser"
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(10.dp))

        // 1. Live Preview
        BoardCanvasPreview(
            config = draft,
            bgImageUrl = bgImageFullUrl,
            onSelectElement = { elId -> onUpdateDraft(draft.copy(selectedElementId = elId)) },
            onUpdateConfig = onUpdateDraft,
            replayTrigger = replayTrigger,
        )

        if (overflowWarning.isOverflowing) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("board_overflow_warning"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Text overflow warning",
                        tint = cs.onErrorContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = overflowWarning.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 2. Situation Picker (+ saved custom boards)
        BoardSituationPickerSection(
            draft = draft,
            customPresets = customPresets,
            onSelectSituation = { sit ->
                onUpdateDraft(BoardPreset.forSituation(sit, theme = draft.theme, use24Hour = is24h))
            },
            onLoadSavedPreset = { saved ->
                onUpdateDraft(saved.copy(use24Hour = is24h))
            },
            onDuplicatePreset = onDuplicatePreset,
            onDeletePreset = onDeletePreset,
        )

        Spacer(Modifier.height(12.dp))

        // 3. Situation Fields
        BoardSituationFieldsSection(
            draft = draft,
            onUpdateDraft = onUpdateDraft,
            onPickPhoto = {
                bgImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onResetToSituation = {
                onUpdateDraft(BoardPreset.forSituation(draft.situation, theme = draft.theme, use24Hour = is24h))
            },
        )

        Spacer(Modifier.height(12.dp))

        // 4. Single Add-on Selector
        BoardAddonSelectorSection(
            draft = draft,
            onUpdateDraft = onUpdateDraft,
            onPickPhoto = {
                bgImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )

        if (draft.layout != BoardLayout.CUSTOM) {
            Spacer(Modifier.height(12.dp))
        }

        // 5. Style (6 themes + Save this board)
        BoardStyleThemesAndSaveSection(
            draft = draft,
            onSelectTheme = { theme -> onUpdateDraft(draft.applyTheme(theme)) },
            onSaveBoard = onSavePreset,
        )

        Spacer(Modifier.height(12.dp))

        // 6. Send & Live Controls
        BoardSendAndLiveControlsSection(
            draft = draft,
            isBoardLive = isBoardLive,
            liveConfig = liveConfig,
            hasUnpushedEdits = hasUnpushedEdits,
            boardInstantSync = boardInstantSync,
            onToggleInstantSync = onToggleInstantSync,
            onCastBoard = onCastBoard,
            onAdjustBoardTimer = onAdjustBoardTimer,
            onClearBoard = onStopCast,
        )

        Spacer(Modifier.height(12.dp))

        // 7. Advanced (collapsed by default; editing here switches layout to CUSTOM)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { advancedExpanded = !advancedExpanded }
                .testTag("board_advanced_toggle"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Advanced",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    Text(
                        text = "Layers, fonts, animations, shapes & custom positioning",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (advancedExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (advancedExpanded) "Collapse advanced tools" else "Expand advanced tools",
                    tint = cs.onSurfaceVariant,
                )
            }
        }

        AnimatedVisibility(
            visible = advancedExpanded,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                val editAsCustom: (BoardConfig) -> Unit = { next ->
                    val switched = if (selectedTab == BoardEditorTab.PRESETS) {
                        next
                    } else {
                        next.copy(layout = BoardLayout.CUSTOM)
                    }
                    onUpdateDraft(switched)
                }

                // Replay | Screen Zoom | Layers
                val zoomSteps = remember { listOf(0.50f, 0.65f, 0.75f, 0.85f, 1.0f, 1.15f, 1.25f, 1.40f, 1.50f, 1.75f, 2.0f, 2.25f, 2.5f) }
                val currentZoom = draft.zoomScale.coerceIn(0.5f, 2.5f)
                val currentZoomPct = (currentZoom * 100f).toInt()
                val isZoomed = abs(currentZoom - 1f) > 0.01f
                fun stepZoom(dir: Int) {
                    val nearestIdx = zoomSteps.indices.minByOrNull { abs(zoomSteps[it] - currentZoom) } ?: 4
                    val next = zoomSteps[(nearestIdx + dir).coerceIn(0, zoomSteps.lastIndex)]
                    editAsCustom(draft.copy(zoomScale = next))
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable { replayTrigger++ }
                            .testTag("board_replay_open_anim_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Replay intro animation",
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text("Replay", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = cs.onSurface, maxLines = 1)
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isZoomed) cs.primaryContainer else cs.surfaceContainerHigh,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { stepZoom(-1) },
                                enabled = currentZoom > zoomSteps.first() + 0.005f,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .testTag("board_zoom_out_button"),
                            ) {
                                Text("−", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { editAsCustom(draft.copy(zoomScale = 1f)) },
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("board_zoom_reset_button"),
                            ) {
                                Text(
                                    text = "$currentZoomPct%",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isZoomed) cs.onPrimaryContainer else cs.onSurface,
                                    maxLines = 1,
                                )
                            }
                            TextButton(
                                onClick = { stepZoom(1) },
                                enabled = currentZoom < zoomSteps.last() - 0.005f,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .testTag("board_zoom_in_button"),
                            ) {
                                Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (layersExpanded) cs.secondaryContainer else cs.surfaceContainerHigh,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable { layersExpanded = !layersExpanded }
                            .testTag("board_layers_toggle_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Layers (${draft.elements.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (layersExpanded) cs.onSecondaryContainer else cs.onSurface,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = if (layersExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (layersExpanded) "Hide layers" else "Show layers",
                                tint = if (layersExpanded) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = layersExpanded,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = selectedEl.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { editAsCustom(draft.moveLayer(selectedEl.id, -1)) },
                                            enabled = selIdx > 0,
                                            modifier = Modifier.testTag("board_layer_down"),
                                        ) {
                                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Send backward", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(
                                            onClick = { editAsCustom(draft.moveLayer(selectedEl.id, 1)) },
                                            enabled = selIdx in 0 until draft.elements.lastIndex,
                                            modifier = Modifier.testTag("board_layer_up"),
                                        ) {
                                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Bring forward", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(
                                            onClick = { editAsCustom(draft.duplicateElement(selectedEl.id)) },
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
                                                editAsCustom(draft.updateElement(selectedEl.id) { it.copy(visible = !it.visible) })
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("board_layer_visibility"),
                                        ) {
                                            Text(if (selectedEl.visible) "Hide" else "Show", fontSize = 12.sp, maxLines = 1)
                                        }
                                        IconButton(
                                            onClick = { editAsCustom(draft.removeElement(selectedEl.id)) },
                                            enabled = draft.elements.size > 1,
                                            modifier = Modifier.testTag("board_layer_delete"),
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete layer", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                BoardEditorDrawer(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    config = draft,
                    watchUrl = "http://$localIp:$serverPort/watch",
                    builtInPresets = builtIns,
                    customPresets = customPresets,
                    isBoardLive = isBoardLive,
                    liveTimerRunning = liveTimerRunning,
                    onUpdateConfig = editAsCustom,
                    onReplayIntro = { replayTrigger++ },
                    onCastConfig = onCastBoard,
                    onPickBackgroundImage = {
                        bgImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onSavePreset = onSavePreset,
                    onDuplicatePreset = onDuplicatePreset,
                    onDeletePreset = onDeletePreset,
                    onAdjustBoardTimer = onAdjustBoardTimer,
                )
            }
        }
    }
}
