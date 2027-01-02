package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.BoardConfig
import com.example.model.BoardPreset
import com.example.model.BroadcastUiState
import com.example.model.CastMediaKind
import com.example.ui.components.BoardStudioCard

@Composable
fun BoardScreen(
    state: BroadcastUiState,
    resolveLocalBoardBgUrl: (String) -> String,
    onUpdateBoardDraft: (BoardConfig) -> Unit,
    onCastBoard: (BoardConfig) -> Unit,
    onToggleBoardInstantSync: () -> Unit,
    onPickBoardBackgroundImage: (Uri) -> Unit,
    onSaveBoardPreset: (String, BoardConfig) -> Unit,
    onDuplicateBoardPreset: (BoardPreset) -> Unit,
    onDeleteBoardPreset: (String) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
    onStopCast: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
        if (extraContent != null) {
            item {
                extraContent()
            }
        }
    }
}
