package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AudienceQuestion
import com.example.model.AudienceQuestionStatus
import com.example.ui.theme.JetBrainsMono

@Composable
fun AudienceQaCard(
    qaUrl: String,
    submissionsOpen: Boolean,
    questions: List<AudienceQuestion>,
    activeQuestion: AudienceQuestion?,
    onToggleOpen: (Boolean) -> Unit,
    onRotateGuestLink: () -> Unit,
    onApprove: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onShowOnTv: (String) -> Unit,
    onClearFromTv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val qrBitmap = remember(qaUrl) { com.example.util.NetworkUtils.generateQrBitmap(qaUrl, 240) }
    val pending = remember(questions) { questions.filter { it.status == AudienceQuestionStatus.PENDING } }
    val approved = remember(questions) { questions.filter { it.status != AudienceQuestionStatus.PENDING } }

    StudioCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "Audience Questions (Wi-Fi Only)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                )
                Text(
                    text = "Guests scan to send questions. You approve before anything appears on the TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Switch(
                checked = submissionsOpen,
                onCheckedChange = onToggleOpen,
                modifier = Modifier.testTag("qa_open_switch"),
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(androidx.compose.ui.graphics.Color.White)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "Scan to ask a question",
                        modifier = Modifier.size(76.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (submissionsOpen) "Accepting questions" else "Submissions closed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (submissionsOpen) cs.primary else cs.error,
                )
                Text(
                    text = qaUrl,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                )
                TextButton(
                    onClick = onRotateGuestLink,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("qa_rotate_link_button"),
                ) {
                    Text("New guest link")
                }
            }
        }

        if (activeQuestion != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SHOWING ON TV", style = MaterialTheme.typography.labelSmall, color = cs.onPrimaryContainer)
                    Text(
                        text = "\"${activeQuestion.text}\" — ${activeQuestion.author}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onPrimaryContainer,
                    )
                    OutlinedButton(
                        onClick = onClearFromTv,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("qa_clear_tv_button"),
                    ) {
                        Text("Clear from TV")
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("WAITING FOR APPROVAL (${pending.size})", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pending.forEach { q ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(q.text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            Text(q.author, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApprove(q.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Approve")
                                }
                                OutlinedButton(
                                    onClick = { onDismiss(q.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (approved.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("APPROVED (${approved.size})", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                approved.forEach { q ->
                    val showing = q.status == AudienceQuestionStatus.SHOWING
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(q.text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            Text(q.author, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { if (showing) onClearFromTv() else onShowOnTv(q.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(if (showing) "Hide" else "Show on TV")
                                }
                                OutlinedButton(
                                    onClick = { onDismiss(q.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Remove")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
