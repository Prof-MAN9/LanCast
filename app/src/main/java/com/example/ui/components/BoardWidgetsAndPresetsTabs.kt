package com.example.ui.components

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoardAlignment
import com.example.model.BoardAnimation
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardEmbedHelper
import com.example.model.BoardFontFamily
import com.example.model.BoardFontWeight
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
import com.example.model.BoardPreset
import com.example.model.BoardShapeType
import com.example.model.BoardTheme
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.model.BoardWifiQr
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SpaceGrotesk
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardWidgetsTab(
    config: BoardConfig,
    watchUrl: String,
    isBoardLive: Boolean,
    liveTimerRunning: Boolean,
    onUpdateConfig: (BoardConfig) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()
    val qrElement = config.elements.firstOrNull {
        it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Unified Stage Timer & Clock (single source of truth!)
        BoardSectionCard(title = "TIMER & CLOCK", accentTitle = true) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BoardTimerMode.entries.forEach { tm ->
                    FilterChip(
                        selected = config.timerMode == tm,
                        onClick = { onUpdateConfig(config.withTimerMode(tm)) },
                        label = { Text(tm.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("board_timer_mode_${tm.name.lowercase()}"),
                    )
                }
            }

            AnimatedVisibility(visible = config.timerMode == BoardTimerMode.COUNTDOWN) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m", 900 to "15m", 1800 to "30m", 3600 to "1h").forEach { (sec, lbl) ->
                            FilterChip(
                                selected = config.countdownDurationSec == sec,
                                onClick = { onUpdateConfig(config.copy(countdownDurationSec = sec)) },
                                label = { Text(lbl, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = formatBoardClockShort(config.countdownDurationSec),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center,
                            color = cs.primary,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onUpdateConfig(config.copy(countdownDurationSec = (config.countdownDurationSec - 60).coerceAtLeast(10))) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("-1m", maxLines = 1) }
                        OutlinedButton(
                            onClick = { onUpdateConfig(config.copy(countdownDurationSec = (config.countdownDurationSec + 60).coerceAtMost(86400))) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("+1m", maxLines = 1) }
                        OutlinedButton(
                            onClick = { onUpdateConfig(config.copy(countdownDurationSec = (config.countdownDurationSec + 300).coerceAtMost(86400))) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("+5m", maxLines = 1) }
                    }
                }
            }

            AnimatedVisibility(visible = config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    val is24h = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onUpdateConfig(config.copy(targetTimeHour = h, targetTimeMinute = m, use24Hour = is24h)) },
                                config.targetTimeHour,
                                config.targetTimeMinute,
                                is24h,
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_pick_target_time_button"),
                    ) {
                        Text("Target: ${config.formattedTargetTime(use24Hour = is24h)} · Change", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        fun setRel(addMin: Int) {
                            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, addMin) }
                            onUpdateConfig(config.copy(targetTimeHour = cal.get(Calendar.HOUR_OF_DAY), targetTimeMinute = cal.get(Calendar.MINUTE)))
                        }
                        fun setNextMark(minuteMark: Int) {
                            val cal = Calendar.getInstance()
                            if (cal.get(Calendar.MINUTE) >= minuteMark) cal.add(Calendar.HOUR_OF_DAY, 1)
                            cal.set(Calendar.MINUTE, minuteMark)
                            onUpdateConfig(config.copy(targetTimeHour = cal.get(Calendar.HOUR_OF_DAY), targetTimeMinute = cal.get(Calendar.MINUTE)))
                        }
                        FilterChip(selected = false, onClick = { setRel(15) }, label = { Text("+15m", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setRel(30) }, label = { Text("+30m", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setRel(60) }, label = { Text("+1h", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setNextMark(30) }, label = { Text("Next :30", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setNextMark(0) }, label = { Text("Next :00", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            }

            AnimatedVisibility(visible = config.timerMode.isCountdownLike) {
                Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = config.timerFinishedText,
                        onValueChange = { onUpdateConfig(config.copy(timerFinishedText = it.take(36))) },
                        label = { Text("When Timer Ends Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("board_finished_text_input"),
                    )
                    BoardToggleRow(
                        title = "Progress bar",
                        subtitle = "Remaining time bar along bottom edge",
                        checked = config.showProgressBar,
                        onCheckedChange = { onUpdateConfig(config.copy(showProgressBar = it)) },
                    )
                    BoardToggleRow(
                        title = "Urgency warnings",
                        subtitle = "Amber under 1 min, red under 15 sec",
                        checked = config.timerWarnings,
                        onCheckedChange = { onUpdateConfig(config.copy(timerWarnings = it)) },
                    )
                    BoardToggleRow(
                        title = "Allow overtime (-MM:SS)",
                        subtitle = "Count past zero in red",
                        checked = config.allowOvertime,
                        onCheckedChange = { onUpdateConfig(config.copy(allowOvertime = it)) },
                    )
                }
            }

            if (isBoardLive && (config.timerMode.isCountdownLike || config.timerMode == BoardTimerMode.STOPWATCH)) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onAdjustBoardTimer("toggle") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(if (liveTimerRunning) "Pause" else "Resume", maxLines = 1) }
                    if (config.timerMode.isCountdownLike) {
                        OutlinedButton(onClick = { onAdjustBoardTimer("sub60") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("-1m", maxLines = 1) }
                        OutlinedButton(onClick = { onAdjustBoardTimer("add60") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+1m", maxLines = 1) }
                    }
                    OutlinedButton(onClick = { onAdjustBoardTimer("reset") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reset", maxLines = 1) }
                }
            }

            Spacer(Modifier.height(8.dp))
            BoardToggleRow(
                title = "Corner clock",
                subtitle = "Pin small live time top-right on TV",
                checked = config.showClockCorner,
                onCheckedChange = { onUpdateConfig(config.copy(showClockCorner = it)) },
                testTag = "board_corner_clock_switch",
            )
        }

        // 2. Smart QR Code & Inline Wi-Fi Builder (auto-split layout, static scannable QR!)
        BoardSectionCard(title = "QR CODE & WI-FI CARD", accentTitle = true) {
            if (qrElement == null) {
                Text(
                    "Adds a crisp, static QR code on the right and shifts your text left automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val payload = BoardWifiQr.encodePayload("GuestWiFi", "", BoardWifiQr.Security.WPA)
                            onUpdateConfig(config.withAddedQrSplit(payload, "Scan for Wi-Fi"))
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_add_wifi_qr_button"),
                    ) { Text("+ Wi-Fi QR", maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            onUpdateConfig(config.withAddedQrSplit(watchUrl, "Scan to Join"))
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_add_qr_button"),
                    ) { Text("+ Link QR", maxLines = 1) }
                }
            } else {
                val parsedWifi = remember(qrElement.qrPayload) { BoardWifiQr.parsePayload(qrElement.qrPayload) }
                var isWifiMode by remember(qrElement.id) { mutableStateOf(parsedWifi != null) }
                var wifiSsid by remember(qrElement.id, parsedWifi?.first) { mutableStateOf(parsedWifi?.first ?: "GuestWiFi") }
                var wifiPass by remember(qrElement.id, parsedWifi?.second) { mutableStateOf(parsedWifi?.second.orEmpty()) }
                var wifiSec by remember(qrElement.id, parsedWifi?.third) { mutableStateOf(parsedWifi?.third ?: BoardWifiQr.Security.WPA) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = isWifiMode,
                        onClick = {
                            isWifiMode = true
                            val next = BoardWifiQr.encodePayload(wifiSsid, wifiPass, wifiSec)
                            onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(next).copy(text = "Scan for Wi-Fi", loopTextAnimation = BoardLoopTextAnimation.NONE) })
                        },
                        label = { Text("Wi-Fi", maxLines = 1) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_qr_mode_wifi"),
                    )
                    FilterChip(
                        selected = !isWifiMode,
                        onClick = {
                            isWifiMode = false
                            if (qrElement.qrPayload.startsWith("WIFI:", ignoreCase = true)) {
                                onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(watchUrl).copy(text = "Scan to Join", loopTextAnimation = BoardLoopTextAnimation.NONE) })
                            }
                        },
                        label = { Text("Link / Text", maxLines = 1) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_qr_mode_link"),
                    )
                }

                Spacer(Modifier.height(8.dp))
                if (isWifiMode) {
                    OutlinedTextField(
                        value = wifiSsid,
                        onValueChange = { nextSsid ->
                            wifiSsid = nextSsid.take(48)
                            val payload = BoardWifiQr.encodePayload(wifiSsid, wifiPass, wifiSec)
                            onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(payload) })
                        },
                        label = { Text("Wi-Fi Network Name (SSID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("board_wifi_ssid_input"),
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        BoardWifiQr.Security.entries.forEach { sec ->
                            FilterChip(
                                selected = wifiSec == sec,
                                onClick = {
                                    wifiSec = sec
                                    val payload = BoardWifiQr.encodePayload(wifiSsid, wifiPass, sec)
                                    onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(payload) })
                                },
                                label = { Text(sec.label, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    if (wifiSec != BoardWifiQr.Security.OPEN) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = wifiPass,
                            onValueChange = { nextPass ->
                                wifiPass = nextPass.take(64)
                                val payload = BoardWifiQr.encodePayload(wifiSsid, wifiPass, wifiSec)
                                onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(payload) })
                            },
                            label = { Text("Wi-Fi Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("board_wifi_password_input"),
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = qrElement.qrPayload,
                        onValueChange = { next ->
                            onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(next.take(220)) })
                        },
                        label = { Text("Link or Text (offline QR)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("board_qr_payload_input"),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            onUpdateConfig(config.updateElement(qrElement.id) { it.withQrPayload(watchUrl).copy(text = "Open Receiver") })
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Use /watch Link", maxLines = 1) }
                }

                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = qrElement.text,
                    onValueChange = { cap ->
                        onUpdateConfig(config.updateElement(qrElement.id) { it.copy(text = cap.take(28)) })
                    },
                    label = { Text("QR Caption") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onUpdateConfig(config.withAddedQrSplit(qrElement.qrPayload, qrElement.text.ifBlank { "Scan" }))
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("Align Split", maxLines = 1) }
                    OutlinedButton(
                        onClick = { onUpdateConfig(config.removeElement(qrElement.id)) },
                        enabled = config.elements.size > 1,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("Remove QR", maxLines = 1) }
                }
            }
        }

        // 3. Embed Link (Google Slides, OneDrive, YouTube, Figma, Web)
        val embedElement = config.elements.firstOrNull {
            it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.EMBED_LINK
        }
        BoardSectionCard(title = "EMBED LINK · SLIDES / VIDEO / WEB", accentTitle = true) {
            if (embedElement == null) {
                var newEmbedUrl by remember { mutableStateOf("") }
                var newEmbedErr by remember { mutableStateOf<String?>(null) }
                Text(
                    "Embed Google Slides, OneDrive decks, YouTube videos, Figma prototypes, or web pages directly on the TV board.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newEmbedUrl,
                    onValueChange = {
                        newEmbedUrl = it
                        newEmbedErr = null
                    },
                    label = { Text("Paste link (Slides, OneDrive, YouTube…)") },
                    singleLine = true,
                    isError = newEmbedErr != null,
                    supportingText = newEmbedErr?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth().testTag("board_embed_url_input"),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (newEmbedUrl.isBlank()) {
                                val id = "embed_${UUID.randomUUID().toString().take(5)}"
                                val el = BoardElement(
                                    id = id,
                                    kind = BoardElementKind.WIDGET,
                                    widgetKind = BoardWidgetKind.EMBED_LINK,
                                    name = "Embed Link",
                                    visible = true,
                                    xPct = 0.5f,
                                    yPct = 0.54f,
                                    widthPct = 0.86f,
                                    heightPct = 0.68f,
                                    textColorHex = config.theme.textHex,
                                    embedUrl = "",
                                    embedLabel = "Live Presentation",
                                    showEmbedChrome = true,
                                    openAnimation = BoardOpenAnimation.ZOOM_IN,
                                    loopTextAnimation = BoardLoopTextAnimation.NONE,
                                )
                                onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
                            } else {
                                val safe = BoardEmbedHelper.toEmbedUrl(newEmbedUrl)
                                if (safe.isBlank()) {
                                    newEmbedErr = "Use a valid http:// or https:// URL"
                                } else {
                                    onUpdateConfig(config.withEmbedPresentation(safe))
                                    newEmbedUrl = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_add_embed_button"),
                    ) { Text("+ Add Embed Frame", maxLines = 1) }
                }
            } else {
                val safe = remember(embedElement.embedUrl) { BoardEmbedHelper.toEmbedUrl(embedElement.embedUrl) }
                val provider = remember(safe) { if (safe.isBlank()) null else BoardEmbedHelper.detectProvider(safe) }
                var draftUrl by remember(embedElement.id, embedElement.embedUrl) { mutableStateOf(embedElement.embedUrl) }
                var embedErr by remember(embedElement.id) { mutableStateOf<String?>(null) }

                OutlinedTextField(
                    value = draftUrl,
                    onValueChange = { next ->
                        draftUrl = next
                        if (next.isBlank()) {
                            embedErr = null
                            onUpdateConfig(config.updateElement(embedElement.id) { it.copy(embedUrl = "") })
                        } else {
                            val normalized = BoardEmbedHelper.toEmbedUrl(next)
                            if (normalized.isNotBlank()) {
                                embedErr = null
                                onUpdateConfig(config.updateElement(embedElement.id) { it.copy(embedUrl = normalized) })
                            } else {
                                embedErr = "Use a valid http:// or https:// link"
                            }
                        }
                    },
                    label = { Text("Embed URL") },
                    placeholder = { Text("https://docs.google.com/presentation/d/…") },
                    singleLine = true,
                    isError = embedErr != null,
                    supportingText = when {
                        embedErr != null -> { { Text(embedErr.orEmpty()) } }
                        provider != null -> { { Text("Active: $provider · auto-converted for TV embed") } }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("board_embed_url_input"),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = embedElement.embedLabel,
                    onValueChange = { lbl ->
                        onUpdateConfig(config.updateElement(embedElement.id) { it.copy(embedLabel = lbl.take(40)) })
                    },
                    label = { Text("Frame Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("board_embed_label_input"),
                )
                Spacer(Modifier.height(6.dp))
                BoardToggleRow(
                    title = "Show header bar",
                    subtitle = "Display title and source domain above frame",
                    checked = embedElement.showEmbedChrome,
                    onCheckedChange = { show ->
                        onUpdateConfig(config.updateElement(embedElement.id) { it.copy(showEmbedChrome = show) })
                    },
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onUpdateConfig(config.removeElement(embedElement.id)) },
                    enabled = config.elements.size > 1,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_remove_embed_button"),
                ) { Text("Remove Embed Frame", maxLines = 1) }
            }
        }

        // 4. Extra Layers & Cards (Text, Shape, Info Card, Agenda, Progress)
        BoardSectionCard(title = "EXTRA WIDGETS & LAYERS") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val id = "txt_${UUID.randomUUID().toString().take(5)}"
                        val el = BoardElement(
                            id = id,
                            kind = BoardElementKind.TEXT,
                            name = "Text ${(config.elements.count { it.kind == BoardElementKind.TEXT } + 1)}",
                            xPct = 0.5f,
                            yPct = 0.72f,
                            widthPct = 0.72f,
                            text = "Extra Note",
                            fontFamily = BoardFontFamily.SANS,
                            fontWeight = BoardFontWeight.BOLD,
                            fontSizeSp = 32f,
                            textColorHex = config.theme.textHex,
                        )
                        onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_add_text_button"),
                ) { Text("+ Text", maxLines = 1) }

                OutlinedButton(
                    onClick = {
                        val id = "shp_${UUID.randomUUID().toString().take(5)}"
                        val el = BoardElement(
                            id = id,
                            kind = BoardElementKind.SHAPE,
                            name = "Card Shape",
                            xPct = 0.5f,
                            yPct = 0.5f,
                            widthPct = 0.76f,
                            heightPct = 0.58f,
                            fillColorHex = config.theme.accentHex,
                            fillOpacity = 0.14f,
                            borderColorHex = config.theme.accentHex,
                            borderWidthPx = 1.6f,
                            animation = BoardAnimation.FADE_IN,
                        )
                        onUpdateConfig(config.copy(elements = listOf(el) + config.elements, selectedElementId = id))
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_add_shape_button"),
                ) { Text("+ Shape", maxLines = 1) }
            }

            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val id = "info_${UUID.randomUUID().toString().take(5)}"
                        val el = BoardElement(
                            id = id,
                            kind = BoardElementKind.WIDGET,
                            widgetKind = BoardWidgetKind.INFO_CARD,
                            name = "Info Card",
                            xPct = 0.5f,
                            yPct = 0.68f,
                            widthPct = 0.66f,
                            text = "LOCATION\nMain Auditorium\nDoors open 15 min early",
                            fontFamily = BoardFontFamily.SANS,
                            fontWeight = BoardFontWeight.BOLD,
                            fontSizeSp = 32f,
                            textColorHex = config.theme.textHex,
                            openAnimation = BoardOpenAnimation.SLIDE_UP,
                            loopTextAnimation = BoardLoopTextAnimation.NONE,
                        )
                        onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_info_card_button"),
                ) { Text("+ Info Card", maxLines = 1) }

                OutlinedButton(
                    onClick = {
                        val id = "agenda_${UUID.randomUUID().toString().take(5)}"
                        val el = BoardElement(
                            id = id,
                            kind = BoardElementKind.WIDGET,
                            widgetKind = BoardWidgetKind.AGENDA,
                            name = "Agenda",
                            xPct = 0.5f,
                            yPct = 0.60f,
                            widthPct = 0.78f,
                            text = "10:00 | Welcome & Coffee\n10:15 | Keynote Demo\n11:00 | Open Q&A",
                            fontFamily = BoardFontFamily.SANS,
                            fontWeight = BoardFontWeight.SEMIBOLD,
                            fontSizeSp = 24f,
                            alignment = BoardAlignment.LEFT,
                            textColorHex = config.theme.textHex,
                            openAnimation = BoardOpenAnimation.SLIDE_UP,
                            loopTextAnimation = BoardLoopTextAnimation.NONE,
                        )
                        onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_agenda_button"),
                ) { Text("+ Agenda", maxLines = 1) }

                OutlinedButton(
                    onClick = {
                        val id = "prog_${UUID.randomUUID().toString().take(5)}"
                        val el = BoardElement(
                            id = id,
                            kind = BoardElementKind.WIDGET,
                            widgetKind = BoardWidgetKind.PROGRESS,
                            name = "Progress",
                            xPct = 0.5f,
                            yPct = 0.76f,
                            widthPct = 0.72f,
                            text = "Event Check-In",
                            progressPct = 65,
                            fontFamily = BoardFontFamily.SANS,
                            fontWeight = BoardFontWeight.BOLD,
                            fontSizeSp = 24f,
                            textColorHex = config.theme.textHex,
                            openAnimation = BoardOpenAnimation.FADE_IN,
                            loopTextAnimation = BoardLoopTextAnimation.NONE,
                        )
                        onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_progress_button"),
                ) { Text("+ Progress", maxLines = 1) }
            }

            if (selected != null && selected.kind == BoardElementKind.SHAPE) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BoardShapeType.entries.forEach { st ->
                        FilterChip(
                            selected = selected.shapeType == st,
                            onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(shapeType = st) }) },
                            label = { Text(st.label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Fill Opacity (${(selected.fillOpacity * 100).toInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = selected.fillOpacity,
                    onValueChange = { op -> onUpdateConfig(config.updateElement(selected.id) { it.copy(fillOpacity = op) }) },
                    valueRange = 0.05f..0.95f,
                )
            } else if (selected != null && selected.kind == BoardElementKind.WIDGET && selected.widgetKind == BoardWidgetKind.INFO_CARD) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = selected.text,
                    onValueChange = { txt -> onUpdateConfig(config.updateElement(selected.id) { it.copy(text = txt.take(180)) }) },
                    label = { Text("Info Card (Line 1: Label, Line 2: Value, Line 3: Note)") },
                    minLines = 3,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("board_info_card_input"),
                )
            } else if (selected != null && selected.kind == BoardElementKind.WIDGET && selected.widgetKind == BoardWidgetKind.AGENDA) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = selected.text,
                    onValueChange = { txt -> onUpdateConfig(config.updateElement(selected.id) { it.copy(text = txt.take(360)) }) },
                    label = { Text("Agenda Rows (one per line: Time | Title)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("board_agenda_input"),
                )
            } else if (selected != null && selected.kind == BoardElementKind.WIDGET && selected.widgetKind == BoardWidgetKind.PROGRESS) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = selected.text,
                    onValueChange = { txt -> onUpdateConfig(config.updateElement(selected.id) { it.copy(text = txt.take(48)) }) },
                    label = { Text("Progress Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("board_progress_label_input"),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Completion (${selected.progressPct}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = selected.progressPct.toFloat(),
                    onValueChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(progressPct = v.toInt().coerceIn(0, 100)) }) },
                    valueRange = 0f..100f,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardPresetsTab(
    config: BoardConfig,
    builtInPresets: List<BoardPreset>,
    customPresets: List<BoardPreset>,
    onLoadConfig: (BoardConfig) -> Unit,
    onSavePreset: (String, BoardConfig) -> Unit,
    onDuplicatePreset: (BoardPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onCastConfig: (BoardConfig) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var presetNameInput by remember { mutableStateOf("") }
    var showSaveRow by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(PresetGalleryCategory.ALL) }

    Text(
        text = "TEMPLATES",
        style = MaterialTheme.typography.labelSmall,
        color = cs.primary,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = "Tap any board to load it instantly",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PresetGalleryCategory.entries.forEach { cat ->
            FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat.label, maxLines = 1, fontSize = 12.sp) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("board_preset_filter_${cat.name.lowercase()}"),
            )
        }
    }
    Spacer(Modifier.height(10.dp))

    val filteredPresets = remember(builtInPresets, selectedCategory) {
        when (selectedCategory) {
            PresetGalleryCategory.ALL -> builtInPresets
            PresetGalleryCategory.LOBBY_QR -> builtInPresets.filter {
                it.id in setOf("builtin_welcome", "builtin_wifi", "builtin_now_serving") ||
                    it.config.elements.any { el -> el.widgetKind == BoardWidgetKind.QR_CODE }
            }
            PresetGalleryCategory.MEETINGS -> builtInPresets.filter {
                it.id in setOf("builtin_schedule", "builtin_qa", "builtin_dnd", "builtin_announcement") ||
                    it.config.elements.any { el ->
                        el.widgetKind == BoardWidgetKind.AGENDA || el.widgetKind == BoardWidgetKind.EMBED_LINK
                    }
            }
            PresetGalleryCategory.TIMERS -> builtInPresets.filter {
                it.config.timerMode != BoardTimerMode.NONE
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        filteredPresets.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { preset ->
                    PresetShowcaseCard(
                        preset = preset,
                        selected = config.matchesPreset(preset),
                        onClick = { onLoadConfig(preset.config) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    if (!showSaveRow) {
        OutlinedButton(
            onClick = {
                presetNameInput = config.title.ifBlank { "My Board" }.take(24)
                showSaveRow = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("board_open_save_preset_button"),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save Current as Preset", maxLines = 1)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = presetNameInput,
                onValueChange = { presetNameInput = it.take(28) },
                label = { Text("Preset name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("board_preset_name_input"),
            )
            Button(
                onClick = {
                    onSavePreset(presetNameInput.trim().ifBlank { "Custom Board" }, config)
                    presetNameInput = ""
                    showSaveRow = false
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("board_save_preset_confirm"),
            ) { Text("Save", maxLines = 1) }
        }
    }

    if (customPresets.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Text("SAVED PRESETS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            customPresets.forEach { preset ->
                val accent = parseBoardHex(preset.config.theme.accentHex)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onLoadConfig(preset.config) }
                        .testTag("board_custom_preset_${preset.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${preset.config.theme.label} · ${preset.config.elements.size} layers",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = { onDuplicatePreset(preset) }) {
                            Icon(painterResource(R.drawable.ic_copy), contentDescription = "Duplicate ${preset.name}", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = {
                            onLoadConfig(preset.config)
                            onCastConfig(preset.config)
                        }) {
                            Icon(painterResource(R.drawable.ic_cast), contentDescription = "Cast ${preset.name}", tint = cs.primary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeletePreset(preset.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${preset.name}", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private enum class PresetGalleryCategory(val label: String) {
    ALL("All"),
    LOBBY_QR("Lobby & QR"),
    MEETINGS("Meetings"),
    TIMERS("Timers"),
}

@Composable
private fun PresetShowcaseCard(
    preset: BoardPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val cfg = preset.config
    val bg1 = parseBoardHex(cfg.theme.bgStartHex)
    val bg2 = parseBoardHex(cfg.theme.bgEndHex)
    val accent = parseBoardHex(cfg.theme.accentHex)
    val secondaryAccent = parseBoardHex(cfg.theme.secondaryAccentHex, accent)
    val textCol = parseBoardHex(cfg.theme.textHex)
    val mutedCol = parseBoardHex(cfg.theme.mutedHex)
    val titleEl = cfg.elementById("title")
    val hasQr = cfg.elements.any { it.widgetKind == BoardWidgetKind.QR_CODE }
    val hasAgenda = cfg.elements.any { it.widgetKind == BoardWidgetKind.AGENDA }
    val hasEmbed = cfg.elements.any { it.widgetKind == BoardWidgetKind.EMBED_LINK }
    val hasTimer = cfg.timerMode != BoardTimerMode.NONE
    val hasGlassCard = cfg.background.glassEnabled && cfg.elements.any { it.id == "glass_backdrop" }
    val hasJiggle = cfg.elements.any { it.loopTextAnimation == BoardLoopTextAnimation.JIGGLE }
    val isLight = cfg.theme == BoardTheme.MINIMAL_LIGHT

    val previewHeadline = when {
        cfg.timerMode == BoardTimerMode.CLOCK -> "12:45"
        cfg.timerMode == BoardTimerMode.COUNTDOWN -> formatBoardClockShort(cfg.countdownDurationSec)
        cfg.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME -> "00:35:00"
        cfg.timerMode == BoardTimerMode.STOPWATCH -> "00:12"
        cfg.title.isNotBlank() -> cfg.title
        else -> preset.name
    }
    val headlineFont = when {
        hasTimer -> JetBrainsMono
        titleEl != null -> resolveBoardFontFamily(titleEl.fontFamily)
        else -> SpaceGrotesk
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("board_builtin_${preset.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Layout-accurate miniature TV frame
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.radialGradient(listOf(bg1, bg2)))
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) cs.primary else if (cfg.background.glassEnabled && !isLight) Color.White.copy(alpha = 0.34f) else accent.copy(alpha = 0.40f),
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (cfg.background.loopAnimation != BoardBgAnimation.NONE) {
                    BoardBgAnimationCanvas(
                        animation = cfg.background.loopAnimation,
                        phase = 0.22f,
                        accent = accent,
                        secondaryAccent = secondaryAccent,
                        muted = mutedCol,
                        isLightTheme = isLight,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (cfg.background.ledGridEnabled || cfg.background.loopAnimation == BoardBgAnimation.GRID_DRIFT) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 12.dp.toPx()
                        val lineCol = accent.copy(alpha = if (isLight) 0.22f else 0.18f)
                        var gx = 6.dp.toPx()
                        while (gx < size.width) {
                            drawLine(lineCol, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 0.5.dp.toPx())
                            gx += step
                        }
                        var gy = 6.dp.toPx()
                        while (gy < size.height) {
                            drawLine(lineCol, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 0.5.dp.toPx())
                            gy += step
                        }
                    }
                }
                if (hasGlassCard) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 9.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = if (isLight) 0.58f else 0.16f),
                                        Color.White.copy(alpha = if (isLight) 0.32f else 0.06f),
                                    ),
                                ),
                            )
                            .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                    )
                }

                when {
                    hasQr -> {
                        val qrEl = cfg.elements.firstOrNull { it.widgetKind == BoardWidgetKind.QR_CODE }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (cfg.badge.isNotBlank()) {
                                    Text(
                                        text = cfg.badge,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 6.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLight) Color(0xFF043730) else accent,
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = previewHeadline,
                                    fontFamily = headlineFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    lineHeight = 13.sp,
                                    color = textCol,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = Color.White,
                                shadowElevation = 2.dp,
                                modifier = Modifier.size(38.dp),
                            ) {
                                if (qrEl != null && qrEl.qrSize > 0 && qrEl.qrMatrix.isNotBlank()) {
                                    Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                                        val cell = size.width / qrEl.qrSize
                                        val dark = Color(0xFF042720)
                                        for (y in 0 until qrEl.qrSize) {
                                            for (x in 0 until qrEl.qrSize) {
                                                if (qrEl.qrMatrix.getOrNull(y * qrEl.qrSize + x) == '1') {
                                                    drawRect(
                                                        color = dark,
                                                        topLeft = Offset(x * cell, y * cell),
                                                        size = Size(cell + 0.4f, cell + 0.4f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    hasTimer -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = previewHeadline,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = if (isLight) Color(0xFF043730) else accent,
                                maxLines = 1,
                            )
                            if (cfg.title.isNotBlank()) {
                                Text(
                                    text = cfg.title,
                                    fontFamily = resolveBoardFontFamily(titleEl?.fontFamily ?: BoardFontFamily.SANS),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = textCol,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    hasAgenda -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                        ) {
                            Text(
                                text = cfg.title.ifBlank { preset.name },
                                fontFamily = headlineFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = textCol,
                                maxLines = 1,
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    listOf("10:00  Welcome", "10:15  Demo", "11:00  Q&A").forEach { item ->
                                        Text(
                                            text = item,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 7.sp,
                                            color = textCol.copy(alpha = 0.9f),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    hasEmbed -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = cfg.title.ifBlank { "Live Deck" },
                                fontFamily = headlineFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                color = textCol,
                                maxLines = 1,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color.White.copy(alpha = 0.11f))
                                    .border(0.8.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "SLIDES · WEB EMBED",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 6.8.sp,
                                    color = accent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .then(if (hasJiggle) Modifier.graphicsLayer { rotationZ = -2f } else Modifier),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (cfg.badge.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = if (isLight) 0.16f else 0.24f),
                                ) {
                                    Text(
                                        text = cfg.badge,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 6.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLight) Color(0xFF043730) else accent,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                            }
                            Text(
                                text = previewHeadline,
                                fontFamily = headlineFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                lineHeight = 14.5.sp,
                                color = textCol,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Clean label below thumbnail
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) cs.primary else cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
fun BoardToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}
