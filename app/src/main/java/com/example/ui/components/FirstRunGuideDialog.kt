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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppMode
import com.example.ui.theme.JetBrainsMono

enum class FirstRunGoal(
    val title: String,
    val subtitle: String,
    val targetTab: AppMode,
    val iconRes: Int,
) {
    MIRROR("Mirror my screen", "Show your phone live on a TV", AppMode.MIRROR, R.drawable.ic_screen_share),
    CAST_MEDIA("Cast photos & videos", "Share links, movies, or albums", AppMode.CAST, R.drawable.ic_photo),
    RUN_BOARD("Run a TV board", "Display signs, schedules, or timers", AppMode.BOARD, R.drawable.ic_tv),
    PRESENT_SLIDES("Present slides", "Control PDFs or shared decks", AppMode.CAST, R.drawable.ic_description),
}

@Composable
fun FirstRunGuideDialog(
    syncCode: String,
    watchUrl: String,
    onFinish: (selectedGoal: FirstRunGoal?) -> Unit,
    onOpenQr: () -> Unit,
    onOpenScanner: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var step by remember { mutableIntStateOf(0) }
    var chosenGoal by remember { mutableStateOf<FirstRunGoal?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (step == 0) "What would you like to do?" else "Connect your TV",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            if (step == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pick a starting point. You can switch anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    FirstRunGoal.entries.forEach { goal ->
                        val selected = chosenGoal == goal
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) cs.primaryContainer else cs.surfaceContainerHigh,
                            onClick = {
                                chosenGoal = goal
                                step = 1
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("first_run_goal_${goal.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(goal.iconRes),
                                    contentDescription = null,
                                    tint = if (selected) cs.onPrimaryContainer else cs.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = goal.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                                    )
                                    Text(
                                        text = goal.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Open any browser on your TV and go to $watchUrl, or enter pairing code:",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    if (syncCode.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("PAIRING CODE", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                Text(
                                    text = syncCode,
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary,
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            onFinish(chosenGoal)
                            onOpenQr()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("first_run_show_qr_button"),
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_qr_code), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Show QR Code")
                    }
                    OutlinedButton(
                        onClick = {
                            onFinish(chosenGoal)
                            onOpenScanner()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("first_run_scan_qr_button"),
                    ) {
                        Text("Scan TV QR Code")
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "You can reopen this guide anytime in Settings.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (step == 1) {
                Button(
                    onClick = { onFinish(chosenGoal) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("first_run_done_button"),
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            Row {
                if (step == 1) {
                    TextButton(
                        onClick = { step = 0 },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Back")
                    }
                }
                TextButton(
                    onClick = { onFinish(chosenGoal) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("first_run_skip_button"),
                ) {
                    Text("Skip")
                }
            }
        },
    )
}
