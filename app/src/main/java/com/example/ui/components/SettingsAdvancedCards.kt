package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BitrateSample
import com.example.model.ConnectedClientInfo
import com.example.model.DeviceClass
import com.example.model.ResilienceTelemetry
import com.example.model.ServerEvent
import com.example.ui.theme.JetBrainsMono
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConnectedDevicesCard(
    clients: List<ConnectedClientInfo>,
    onKickClient: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    StudioCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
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
                    text = "Connected Devices",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
            }
            Text(
                text = "${clients.size} online",
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = if (clients.isNotEmpty()) cs.primary else cs.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(10.dp))

        if (clients.isEmpty()) {
            Text(
                text = "No viewers connected yet. Open /watch or enter your Sync Code on a receiver.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        } else {
            clients.forEachIndexed { idx, client ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = cs.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                val (badgeBg, badgeFg) = when (client.deviceClass) {
                    DeviceClass.PC -> cs.primaryContainer to cs.onPrimaryContainer
                    DeviceClass.TV -> cs.tertiaryContainer to cs.onTertiaryContainer
                    DeviceClass.MOBILE -> cs.secondaryContainer to cs.onSecondaryContainer
                    DeviceClass.UNKNOWN -> cs.surfaceContainerHighest to cs.onSurfaceVariant
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = client.deviceClass.label.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeFg,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(badgeBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Text(
                                text = client.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        val details = buildList {
                            add(client.ip)
                            add(client.transport)
                            client.rttMs?.let { add("${it}ms") }
                            if (client.offloadActive) add("PC Offload")
                        }
                        Text(
                            text = details.joinToString(" · "),
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { onKickClient(client.id) },
                        modifier = Modifier.testTag("kick_client_${client.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Disconnect ${client.name}",
                            tint = cs.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NetlifyFallbackCard(
    syncCode: String,
    manualOfferCode: String,
    isGeneratingOffer: Boolean,
    onGenerateOffer: () -> Unit,
    onAcceptAnswer: (String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var answerInput by remember { mutableStateOf("") }

    val saveHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html"),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val htmlBytes = context.assets.open("netlify_receiver.html").use { it.readBytes() }
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(htmlBytes)
                }
                onMessage("Saved netlify_receiver.html — drag it onto Netlify Drop!")
            }.onFailure {
                onMessage("Could not save HTML file.")
            }
        }
    }

    StudioCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_language),
                contentDescription = null,
                tint = cs.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Netlify Fallback & Sync",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Single-file receiver you can host on Netlify Drop when the local IP is unreachable. Sync using the short code or serverless WebRTC room tokens.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))

        if (syncCode.isNotBlank()) {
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
                    Column {
                        Text(
                            text = "LOCAL SYNC CODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                        Text(
                            text = syncCode,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            letterSpacing = 1.2.sp,
                            color = cs.primary,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            copyToClipboard(context, syncCode)
                            onMessage("Copied Sync Code $syncCode")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_copy_sync_code"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = { saveHtmlLauncher.launch("index.html") },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("export_netlify_html_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_open_in_new),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Save HTML", maxLines = 1)
            }
            OutlinedButton(
                onClick = { shareNetlifyHtmlText(context, onMessage) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("share_netlify_html_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Share HTML", maxLines = 1)
            }
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
        Spacer(Modifier.height(12.dp))

        Text(
            text = "SERVERLESS WEBRTC ROOM PAIRING",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "For strict networks where HTTP/IP is blocked, exchange Offer & Answer codes with the Netlify page.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onGenerateOffer,
                enabled = !isGeneratingOffer,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("generate_offer_code_button"),
            ) {
                Text(if (isGeneratingOffer) "Generating…" else "Generate Offer Code", maxLines = 1)
            }
            if (manualOfferCode.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        copyToClipboard(context, manualOfferCode)
                        onMessage("Copied WebRTC Offer Code")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("copy_offer_code_button"),
                ) {
                    Text("Copy")
                }
            }
        }

        if (manualOfferCode.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${manualOfferCode.take(56)}… (${manualOfferCode.length} chars)",
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                color = cs.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = answerInput,
            onValueChange = { answerInput = it },
            label = { Text("Paste Answer Code (LC1:...)") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manual_answer_input"),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                val trimmed = answerInput.trim()
                if (trimmed.isNotEmpty()) {
                    onAcceptAnswer(trimmed)
                    answerInput = ""
                }
            },
            enabled = answerInput.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("accept_answer_button"),
        ) {
            Text("Pair Answer Code")
        }
    }
}

private fun shareNetlifyHtmlText(context: Context, onMessage: (String) -> Unit) {
    runCatching {
        val html = context.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "LanCast Netlify Receiver (index.html)")
            putExtra(Intent.EXTRA_TEXT, html)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share netlify_receiver.html"))
    }.onFailure {
        onMessage("Failed to share receiver HTML.")
    }
}

@Composable
fun BackendDiagnosticsCard(
    telemetry: ResilienceTelemetry,
    bitrateHistory: List<BitrateSample>,
    events: List<ServerEvent>,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    StudioCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_radar),
                    contentDescription = null,
                    tint = cs.tertiary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Backend Diagnostics",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
            }
            Text(
                text = "Heap ${telemetry.heapUsedMb}/${telemetry.heapMaxMb} MB",
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = cs.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(10.dp))

        // Bitrate & FPS sparkline
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "BITRATE / FPS TRACE",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                    val last = bitrateHistory.lastOrNull()
                    Text(
                        text = if (last != null) {
                            String.format(Locale.US, "%.1f Mbps · %d fps", last.mbps, last.fps)
                        } else {
                            "Idle"
                        },
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = cs.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val primaryColor = cs.primary
                val tertiaryColor = cs.tertiary
                val gridColor = cs.outlineVariant.copy(alpha = 0.35f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                ) {
                    // Baseline grid lines
                    drawLine(gridColor, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())

                    if (bitrateHistory.size < 2) return@Canvas
                    val maxMbps = maxOf(2f, bitrateHistory.maxOf { it.mbps })
                    val maxFps = maxOf(30f, bitrateHistory.maxOf { it.fps.toFloat() })
                    val stepX = size.width / (bitrateHistory.size - 1).coerceAtLeast(1)

                    val mbpsPath = Path()
                    val fpsPath = Path()
                    bitrateHistory.forEachIndexed { idx, s ->
                        val x = idx * stepX
                        val yMbps = size.height - (s.mbps / maxMbps).coerceIn(0f, 1f) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
                        val yFps = size.height - (s.fps / maxFps).coerceIn(0f, 1f) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
                        if (idx == 0) {
                            mbpsPath.moveTo(x, yMbps)
                            fpsPath.moveTo(x, yFps)
                        } else {
                            mbpsPath.lineTo(x, yMbps)
                            fpsPath.lineTo(x, yFps)
                        }
                    }
                    drawPath(fpsPath, tertiaryColor.copy(alpha = 0.65f), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(mbpsPath, primaryColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Audio ${telemetry.audioHealthState} · ${telemetry.audioPacketsSent} pkts · Seq #${telemetry.lastFrameSeq} · Failovers ${telemetry.failoversTriggered}",
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
        Spacer(Modifier.height(10.dp))

        Text(
            text = "RECENT SERVER EVENTS",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))

        val recent = events.take(10)
        if (recent.isEmpty()) {
            Text(
                text = "No events logged yet.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                recent.forEach { ev ->
                    val dotColor = when (ev.level.uppercase(Locale.US)) {
                        "OK" -> cs.primary
                        "WARN" -> cs.secondary
                        "ERROR", "ERR" -> cs.error
                        else -> cs.outline
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Text(
                            text = "${timeFmt.format(Date(ev.timestampMs))} [${ev.category}] ${ev.message}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
