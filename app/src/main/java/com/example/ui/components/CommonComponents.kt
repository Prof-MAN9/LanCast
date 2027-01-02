package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.LiveTelemetry
import com.example.model.StreamStatus
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LiveTallyRed
import com.example.ui.theme.SpaceGrotesk
import com.example.util.NetworkUtils
import java.util.Locale

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content,
        )
    }
}

@Composable
fun StatusBadge(
    status: StreamStatus,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg, dotColor) = when (status) {
        StreamStatus.LIVE -> Triple(cs.errorContainer, cs.onErrorContainer, LiveTallyRed)
        StreamStatus.EXTRACTING -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, cs.secondary)
        StreamStatus.CASTING -> Triple(cs.tertiaryContainer, cs.onTertiaryContainer, cs.tertiary)
        StreamStatus.READY -> Triple(cs.primaryContainer, cs.onPrimaryContainer, cs.primary)
        StreamStatus.RECONNECTING -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, cs.primary)
        StreamStatus.IDLE -> Triple(cs.surfaceContainerHighest, cs.onSurfaceVariant, cs.outline)
    }

    val shouldPulse = status == StreamStatus.LIVE ||
        status == StreamStatus.EXTRACTING ||
        status == StreamStatus.CASTING ||
        status == StreamStatus.RECONNECTING
    val infiniteTransition = rememberInfiniteTransition(label = "badgePulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (shouldPulse) 0.35f else 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(pulseAlpha)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            letterSpacing = 0.7.sp,
        )
    }
}

@Composable
fun TopBrandHeader(
    status: StreamStatus,
    telemetry: LiveTelemetry,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenQr: () -> Unit,
    selectedDeviceName: String = "Browser TV",
    onOpenTvPicker: (() -> Unit)? = null,
    onOpenHelp: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemedLanCastLogo(
                contentDescription = "LanCast logo",
                modifier = Modifier
                    .size(30.dp)
                    .testTag("header_brand_logo"),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Lan",
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = cs.onSurface,
                    )
                    Text(
                        text = "Cast",
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = cs.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusBadge(status = status)
                }
                if (telemetry.syncCode.isNotBlank() || telemetry.serverRunning) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = if (telemetry.serverRunning) {
                            val codePart = if (telemetry.syncCode.isNotBlank()) "Code ${telemetry.syncCode}" else "${telemetry.localIp}:${telemetry.serverPort}"
                            val lockLabel = if (telemetry.pinRequired) " · PIN" else ""
                            "$codePart$lockLabel"
                        } else {
                            "Connect to Wi-Fi"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (onOpenTvPicker != null) {
                Surface(
                    shape = CircleShape,
                    color = cs.secondaryContainer,
                    onClick = onOpenTvPicker,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tv_target_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tv),
                            contentDescription = "Choose TV",
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = selectedDeviceName.ifBlank { "TV" }.take(12),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (onOpenHelp != null) {
                IconButton(
                    onClick = onOpenHelp,
                    modifier = Modifier.testTag("header_help_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Help",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun TelemetryStrip(
    telemetry: LiveTelemetry,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TelemetryTile(
            label = "VIEWERS",
            value = telemetry.viewerCount.toString(),
            accent = if (telemetry.viewerCount > 0) cs.primary else cs.onSurface,
            modifier = Modifier.weight(1f),
        )
        TelemetryTile(
            label = "FPS",
            value = telemetry.actualFps.toString(),
            accent = if (telemetry.actualFps > 0) cs.tertiary else cs.onSurface,
            modifier = Modifier.weight(1f),
        )
        TelemetryTile(
            label = "MBPS",
            value = String.format(Locale.US, "%.1f", telemetry.bitrateMbps),
            accent = cs.onSurface,
            modifier = Modifier.weight(1f),
        )
        TelemetryTile(
            label = "UPTIME",
            value = NetworkUtils.formatDuration(telemetry.uptimeSeconds),
            accent = cs.onSurfaceVariant,
            modifier = Modifier.weight(1.2f),
        )
    }
}

@Composable
internal fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(cs.surfaceContainerHigh)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = accent,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun AudioVuBar(
    level: Float,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val clamped = level.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(cs.surfaceContainerHighest),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(6.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(activeColor, if (clamped > 0.82f) cs.error else activeColor),
                    ),
                ),
        )
    }
}

@Composable
fun QrPairingModal(
    telemetry: LiveTelemetry,
    onDismiss: () -> Unit,
    onCopied: (String) -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val qrBitmap = remember(telemetry.watchUrl) {
        NetworkUtils.generateQrBitmap(telemetry.watchUrl, 520)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(vertical = 24.dp),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(
                containerColor = cs.surfaceContainerHigh,
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Connect Any Screen",
                            style = MaterialTheme.typography.headlineMedium,
                            color = cs.onSurface,
                        )
                        Text(
                            text = if (telemetry.pinRequired) {
                                "Scan QR or enter the 6-digit code · PIN active"
                            } else {
                                "Scan QR or enter the 6-digit code on your TV or browser"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("qr_modal_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close QR dialog",
                            tint = cs.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFF8FAFC),
                    modifier = Modifier.size(216.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "QR code for ${telemetry.watchUrl}",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (telemetry.pinRequired) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(cs.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Protected by your custom PIN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Text(
                    text = telemetry.watchUrl,
                    fontFamily = JetBrainsMono,
                    fontSize = 13.sp,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (telemetry.syncCode.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerHighest,
                        onClick = {
                            copyToClipboard(context, telemetry.syncCode)
                            onCopied("Copied Pairing Code ${telemetry.syncCode}")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("qr_copy_sync_code"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "PAIRING CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                            Text(
                                text = telemetry.syncCode,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = cs.primary,
                                letterSpacing = 1.sp,
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = "Copy pairing code",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            copyToClipboard(context, telemetry.watchUrl)
                            onCopied("Copied ${telemetry.watchUrl}")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("qr_copy_url_button"),
                    ) {
                        Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy URL")
                    }
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Watch my LanCast stream: ${telemetry.watchUrl}")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share LanCast URL"))
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("qr_share_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share URL", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ManualTvDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, ip: String, port: Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("") }
    var portStr by remember { mutableStateOf("8080") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        ElevatedCard(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(
                containerColor = cs.surfaceContainerHigh,
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Add TV / Receiver IP",
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Register a Smart TV or LAN receiver manually if multicast discovery is blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device Name") },
                    placeholder = { Text("Living Room TV") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_tv_name_input"),
                )
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = ip,
                        onValueChange = {
                            ip = it
                            errorText = null
                        },
                        label = { Text("IP Address") },
                        placeholder = { Text("192.168.1.45") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_tv_ip_input"),
                    )
                    OutlinedTextField(
                        value = portStr,
                        onValueChange = { portStr = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("manual_tv_port_input"),
                    )
                }

                if (errorText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = cs.error)
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanIp = ip.trim()
                            val port = portStr.toIntOrNull()?.coerceIn(1, 65535) ?: 8080
                            if (!NetworkUtils.isValidIpOrHost(cleanIp)) {
                                errorText = "Enter a valid local IPv4 address."
                            } else {
                                onAdd(name.trim().ifBlank { "Smart TV ($cleanIp)" }, cleanIp, port)
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("manual_tv_save_button"),
                    ) {
                        Text("Save TV")
                    }
                }
            }
        }
    }
}

@Composable
fun QuickHelpModal(
    syncCode: String,
    watchUrl: String,
    onDismiss: () -> Unit,
    onOpenQr: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 24.dp),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(
                containerColor = cs.surfaceContainerHigh,
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Welcome to LanCast",
                            style = MaterialTheme.typography.headlineMedium,
                            color = cs.onSurface,
                        )
                        Text(
                            text = "Everything stays on your local Wi-Fi — no accounts or cables needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("help_modal_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close quick guide",
                            tint = cs.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                HelpFeatureRow(
                    step = "1",
                    title = "Pair Your Screen",
                    description = if (syncCode.isNotBlank()) {
                        "Open the receiver on any TV, laptop, or browser and enter code $syncCode (or open $watchUrl on the same Wi-Fi)."
                    } else {
                        "Connect to Wi-Fi or open the web receiver and enter your 6-digit pairing code."
                    },
                )
                Spacer(Modifier.height(10.dp))
                HelpFeatureRow(
                    step = "2",
                    title = "Mirror or Cast Anything",
                    description = "Use Mirror for live screen + audio, or switch to Cast to send video links, photos, music, and PDFs.",
                )
                Spacer(Modifier.height(10.dp))
                HelpFeatureRow(
                    step = "3",
                    title = "Design Live Boards",
                    description = "In Cast → Board, create welcome signs, countdown timers, and Wi-Fi QR displays that update in real time.",
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("help_modal_done_button"),
                    ) {
                        Text("Got It", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenQr()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("help_modal_qr_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Show QR", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpFeatureRow(
    step: String,
    title: String,
    description: String,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(cs.surfaceContainerHighest)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(cs.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = cs.onPrimary,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("LanCast URL", text))
}
