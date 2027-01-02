package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ScheduledBoardEntry
import com.example.model.ShowItem
import com.example.ui.theme.JetBrainsMono

@Composable
fun RunOfShowCard(
    items: List<ShowItem>,
    activeIndex: Int,
    onAddCurrentBoard: () -> Unit,
    onAddCurrentVideo: () -> Unit,
    canAddCurrentVideo: Boolean,
    onStepNext: () -> Unit,
    onStepBack: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (from: Int, to: Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    StudioCard(modifier = modifier) {
        Text(
            text = "Run of Show",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
        )
        Text(
            text = "Line up Boards, presentations, and videos and step through them live.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onAddCurrentBoard,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("run_of_show_add_board_button"),
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Board", maxLines = 1)
            }
            if (canAddCurrentVideo) {
                OutlinedButton(
                    onClick = onAddCurrentVideo,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("run_of_show_add_video_button"),
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Video", maxLines = 1)
                }
            }
        }

        if (items.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onStepBack,
                    enabled = items.size > 1 || activeIndex > 0,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("run_of_show_back_button"),
                ) {
                    Text("Back", maxLines = 1)
                }
                Button(
                    onClick = onStepNext,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("run_of_show_next_button"),
                ) {
                    Text("Next", maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEachIndexed { idx, item ->
                    val isCurrent = idx == activeIndex
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) cs.primaryContainer else cs.surfaceContainerHigh,
                        onClick = { onJumpToIndex(idx) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("run_of_show_item_${item.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                color = if (isCurrent) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) cs.onPrimaryContainer else cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.kind.label,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = if (isCurrent) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant,
                                )
                            }
                            if (idx > 0) {
                                IconButton(onClick = { onMoveItem(idx, idx - 1) }) {
                                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < items.lastIndex) {
                                IconButton(onClick = { onMoveItem(idx, idx + 1) }) {
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onRemoveItem(item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove item", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduledBoardsCard(
    schedules: List<ScheduledBoardEntry>,
    onAddScheduleForCurrentBoard: (hour: Int, minute: Int) -> Unit,
    onToggleSchedule: (String) -> Unit,
    onRemoveSchedule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var selectedHour by remember { mutableIntStateOf(9) }
    var selectedMinute by remember { mutableIntStateOf(0) }

    StudioCard(modifier = modifier) {
        Text(
            text = "Scheduled Boards",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
        )
        Text(
            text = "Automatically switch to a Board at a set time. LanCast must stay open while casting for scheduled switches to run.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TimeStepperPill(
                label = "Hr",
                value = String.format(java.util.Locale.US, "%02d", selectedHour),
                onMinus = { selectedHour = (selectedHour + 23) % 24 },
                onPlus = { selectedHour = (selectedHour + 1) % 24 },
                modifier = Modifier.weight(1f),
            )
            TimeStepperPill(
                label = "Min",
                value = String.format(java.util.Locale.US, "%02d", selectedMinute),
                onMinus = { selectedMinute = (selectedMinute + 55) % 60 },
                onPlus = { selectedMinute = (selectedMinute + 5) % 60 },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { onAddScheduleForCurrentBoard(selectedHour, selectedMinute) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("schedule_board_add_button"),
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Schedule Current Board for ${String.format(java.util.Locale.US, "%02d:%02d", selectedHour, selectedMinute)}",
                maxLines = 1,
            )
        }

        if (schedules.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                schedules.forEach { entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.formattedTime,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Text(
                                text = entry.boardName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = entry.enabled,
                                onCheckedChange = { onToggleSchedule(entry.id) },
                            )
                            IconButton(onClick = { onRemoveSchedule(entry.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete schedule", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeStepperPill(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onMinus) {
                Text("−", fontWeight = FontWeight.Bold, color = cs.onSurface)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Text(value, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = cs.onSurface)
            }
            IconButton(onClick = onPlus) {
                Text("+", fontWeight = FontWeight.Bold, color = cs.onSurface)
            }
        }
    }
}
