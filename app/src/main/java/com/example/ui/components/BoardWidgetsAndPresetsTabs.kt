package com.example.ui.components

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoardAnimation
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardFontFamily
import com.example.model.BoardFontWeight
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardPreset
import com.example.model.BoardShapeType
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SpaceGrotesk
import java.util.Calendar
import java.util.UUID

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

    Text("ADD ELEMENT / WIDGET", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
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
                    yPct = 0.5f,
                    widthPct = 0.72f,
                    text = "New Text",
                    fontFamily = BoardFontFamily.SANS,
                    fontWeight = BoardFontWeight.BOLD,
                    fontSizeSp = 36f,
                    textColorHex = config.theme.textHex,
                )
                onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_text_button"),
        ) { Text("+ Text", maxLines = 1) }

        OutlinedButton(
            onClick = {
                val id = "shp_${UUID.randomUUID().toString().take(5)}"
                val el = BoardElement(
                    id = id,
                    kind = BoardElementKind.SHAPE,
                    name = "Shape",
                    xPct = 0.5f,
                    yPct = 0.5f,
                    widthPct = 0.68f,
                    heightPct = 0.22f,
                    fillColorHex = config.theme.accentHex,
                    fillOpacity = 0.16f,
                    borderColorHex = config.theme.accentHex,
                    borderWidthPx = 2f,
                    animation = BoardAnimation.FADE_IN,
                )
                onUpdateConfig(config.copy(elements = listOf(el) + config.elements, selectedElementId = id))
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_shape_button"),
        ) { Text("+ Shape", maxLines = 1) }

        OutlinedButton(
            onClick = {
                val id = "clk_${UUID.randomUUID().toString().take(5)}"
                val el = BoardElement(
                    id = id,
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.CLOCK,
                    name = "Clock",
                    xPct = 0.5f,
                    yPct = 0.26f,
                    widthPct = 0.62f,
                    fontFamily = BoardFontFamily.MONO,
                    fontWeight = BoardFontWeight.BLACK,
                    fontSizeSp = 74f,
                    textColorHex = config.theme.textHex,
                    showDate = true,
                )
                onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_clock_button"),
        ) { Text("+ Clock", maxLines = 1) }

        OutlinedButton(
            onClick = {
                val id = "qr_${UUID.randomUUID().toString().take(5)}"
                val el = BoardElement(
                    id = id,
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.QR_CODE,
                    name = "QR Code",
                    xPct = 0.80f,
                    yPct = 0.62f,
                    widthPct = 0.22f,
                    text = "Scan to Join",
                    textColorHex = config.theme.textHex,
                ).withQrPayload(watchUrl)
                onUpdateConfig(config.copy(elements = config.elements + el, selectedElementId = id))
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("board_add_qr_button"),
        ) { Text("+ QR", maxLines = 1) }
    }

    if (selected != null && selected.kind == BoardElementKind.WIDGET && selected.widgetKind == BoardWidgetKind.QR_CODE) {
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = selected.qrPayload,
            onValueChange = { next ->
                onUpdateConfig(config.updateElement(selected.id) { it.withQrPayload(next.take(220)) })
            },
            label = { Text("QR Code Link or Text (offline)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("board_qr_payload_input"),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    onUpdateConfig(config.updateElement(selected.id) { it.withQrPayload(watchUrl).copy(text = "Open Receiver") })
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Use /watch Link", maxLines = 1) }
            OutlinedButton(
                onClick = {
                    onUpdateConfig(
                        config.updateElement(selected.id) {
                            it.withQrPayload("WIFI:T:WPA;S:GuestWiFi;P:password123;;").copy(text = "Join Wi-Fi")
                        },
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Wi-Fi QR", maxLines = 1) }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = selected.text,
            onValueChange = { cap ->
                onUpdateConfig(config.updateElement(selected.id) { it.copy(text = cap.take(28)) })
            },
            label = { Text("QR Caption") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (selected != null && selected.kind == BoardElementKind.WIDGET && selected.widgetKind == BoardWidgetKind.CLOCK) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selected.use24Hour,
                onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(use24Hour = !it.use24Hour) }) },
                label = { Text("24-Hour", maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = selected.showSeconds,
                onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(showSeconds = !it.showSeconds) }) },
                label = { Text("Seconds", maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = selected.showDate,
                onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(showDate = !it.showDate) }) },
                label = { Text("Show Date", maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    if (selected != null && selected.kind == BoardElementKind.SHAPE) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
        Text("Fill Opacity (${(selected.fillOpacity * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = selected.fillOpacity,
            onValueChange = { op -> onUpdateConfig(config.updateElement(selected.id) { it.copy(fillOpacity = op) }) },
            valueRange = 0.05f..0.95f,
        )
    }

    Spacer(Modifier.height(12.dp))
    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
    Spacer(Modifier.height(10.dp))
    Text("STAGE TIMER & CLOCK", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            // Spacious timer readout + full-width scrollable steppers so nothing truncates
            Surface(shape = RoundedCornerShape(10.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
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
            OutlinedButton(
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, h, m -> onUpdateConfig(config.copy(targetTimeHour = h, targetTimeMinute = m)) },
                        config.targetTimeHour,
                        config.targetTimeMinute,
                        false,
                    ).show()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_pick_target_time_button"),
            ) {
                Text("Target: ${config.formattedTargetTime()} · Change", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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

    Spacer(Modifier.height(6.dp))
    BoardToggleRow(
        title = "Corner clock",
        subtitle = "Pin live time top-right on TV",
        checked = config.showClockCorner,
        onCheckedChange = { onUpdateConfig(config.copy(showClockCorner = it)) },
        testTag = "board_corner_clock_switch",
    )
}

@Composable
fun BoardPresetsAndQueueTab(
    config: BoardConfig,
    builtInPresets: List<BoardPreset>,
    customPresets: List<BoardPreset>,
    slideQueue: List<BoardPreset>,
    activeSlideIndex: Int,
    onLoadConfig: (BoardConfig) -> Unit,
    onSavePreset: (String, BoardConfig) -> Unit,
    onDuplicatePreset: (BoardPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onCastConfig: (BoardConfig) -> Unit,
    onAddSlide: (String, BoardConfig) -> Unit,
    onRemoveSlide: (String) -> Unit,
    onMoveSlide: (Int, Int) -> Unit,
    onPlaySlideAt: (Int) -> Unit,
    onExportPng: () -> Unit,
    onExportHtml: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var presetNameInput by remember { mutableStateOf("") }
    var showSaveRow by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(PresetGalleryCategory.ALL) }

    Text(
        text = "SHOWCASE PRESETS",
        style = MaterialTheme.typography.labelSmall,
        color = cs.primary,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = "Tap any card to preview timers, QR codes, glass blurs, M3 shapes & playful animations",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    Spacer(Modifier.height(8.dp))

    val filteredPresets = remember(builtInPresets, selectedCategory) {
        when (selectedCategory) {
            PresetGalleryCategory.ALL -> builtInPresets
            PresetGalleryCategory.GLASS_M3 -> builtInPresets.filter {
                it.config.background.loopAnimation in setOf(
                    BoardBgAnimation.MOVING_BLURS,
                    BoardBgAnimation.M3_SHAPES,
                    BoardBgAnimation.BOKEH_GLOW,
                ) || it.config.background.glassEnabled
            }
            PresetGalleryCategory.TIMERS -> builtInPresets.filter {
                it.config.timerMode != BoardTimerMode.NONE
            }
            PresetGalleryCategory.FUN -> builtInPresets.filter {
                it.config.elements.any { el ->
                    el.loopTextAnimation in setOf(
                        BoardLoopTextAnimation.JIGGLE,
                        BoardLoopTextAnimation.RAINBOW,
                        BoardLoopTextAnimation.MARQUEE,
                    )
                } || it.id == "builtin_party" || it.id == "builtin_qa"
            }
            PresetGalleryCategory.QR_INFO -> builtInPresets.filter {
                it.config.elements.any { el -> el.widgetKind == BoardWidgetKind.QR_CODE } ||
                    it.id == "builtin_welcome" || it.id == "builtin_paper"
            }
        }
    }

    // Rich 2-column showcase gallery of mini visual board cards
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        filteredPresets.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { preset ->
                    val isSelected = config.title == preset.config.title &&
                        config.theme == preset.config.theme &&
                        config.timerMode == preset.config.timerMode &&
                        config.background.loopAnimation == preset.config.background.loopAnimation &&
                        config.animation == preset.config.animation
                    PresetShowcaseCard(
                        preset = preset,
                        selected = isSelected,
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    presetNameInput = config.title.ifBlank { "My Board" }.take(24)
                    showSaveRow = true
                },
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_open_save_preset_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Preset", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    onAddSlide(config.title.ifBlank { "Slide ${slideQueue.size + 1}" }, config)
                },
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_add_slide_button"),
            ) {
                Icon(painterResource(R.drawable.ic_queue_list), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Queue Slide", maxLines = 1)
            }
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

    Spacer(Modifier.height(14.dp))
    Text("SLIDE QUEUE (${slideQueue.size})", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
    if (slideQueue.isEmpty()) {
        Text(
            "Cue slides with \"Queue Slide\" to tap through screens live during an event.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slideQueue.forEachIndexed { idx, slide ->
                val isCurrent = idx == activeSlideIndex
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isCurrent) cs.primaryContainer.copy(alpha = 0.7f) else cs.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onPlaySlideAt(idx) }
                        .testTag("board_slide_item_$idx"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = cs.primary,
                            modifier = Modifier.width(24.dp),
                        )
                        Text(
                            text = slide.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onMoveSlide(idx, -1) }, enabled = idx > 0) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onMoveSlide(idx, 1) }, enabled = idx < slideQueue.lastIndex) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onRemoveSlide(slide.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove slide", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
    Spacer(Modifier.height(10.dp))
    Text("EXPORT SNAPSHOT (100% OFFLINE)", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onExportPng,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_export_png_button"),
        ) {
            Icon(painterResource(R.drawable.ic_photo), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save .PNG", maxLines = 1)
        }
        OutlinedButton(
            onClick = onExportHtml,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_export_html_button"),
        ) {
            Icon(painterResource(R.drawable.ic_description), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save .HTML", maxLines = 1)
        }
    }
}

private enum class PresetGalleryCategory(val label: String) {
    ALL("All"),
    GLASS_M3("Glass & M3"),
    TIMERS("Timers"),
    FUN("Playful"),
    QR_INFO("QR & Welcome"),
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
    val hasJiggle = cfg.elements.any { it.loopTextAnimation == BoardLoopTextAnimation.JIGGLE }
    val isLight = cfg.theme == com.example.model.BoardTheme.MINIMAL_LIGHT

    val featureTag = remember(cfg) {
        when {
            hasQr -> "QR + WI-FI"
            hasJiggle -> "JIGGLE"
            cfg.elements.any { it.loopTextAnimation == BoardLoopTextAnimation.MARQUEE } -> "TICKER"
            cfg.timerMode == BoardTimerMode.CLOCK -> "LIVE CLOCK"
            cfg.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME -> "UNTIL TIME"
            cfg.timerMode == BoardTimerMode.COUNTDOWN -> "TIMER"
            cfg.background.loopAnimation == BoardBgAnimation.GRID_DRIFT -> "GRID"
            cfg.background.loopAnimation == BoardBgAnimation.M3_SHAPES -> "M3 SHAPES"
            cfg.background.loopAnimation == BoardBgAnimation.MOVING_BLURS -> "GLASS"
            cfg.background.loopAnimation == BoardBgAnimation.BOKEH_GLOW -> "BOKEH"
            cfg.background.loopAnimation == BoardBgAnimation.PULSE_WAVE -> "PULSE"
            else -> "CLASSIC"
        }
    }

    val previewHeadline = when {
        cfg.timerMode == BoardTimerMode.CLOCK -> "12:45"
        cfg.timerMode == BoardTimerMode.COUNTDOWN -> formatBoardClockShort(cfg.countdownDurationSec)
        cfg.title.isNotBlank() -> cfg.title
        else -> preset.name
    }
    val headlineFont = when {
        cfg.timerMode == BoardTimerMode.CLOCK || cfg.timerMode == BoardTimerMode.COUNTDOWN -> JetBrainsMono
        titleEl != null -> resolveBoardFontFamily(titleEl.fontFamily)
        else -> SpaceGrotesk
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = modifier
            .heightIn(min = 118.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.radialGradient(listOf(bg1, bg2)))
            .border(
                width = if (selected) 2.5.dp else 1.2.dp,
                color = if (selected) cs.primary else if (cfg.background.glassEnabled && !isLight) Color.White.copy(alpha = 0.36f) else accent.copy(alpha = 0.48f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .testTag("board_builtin_${preset.id}"),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(118.dp)) {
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
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 12.dp.toPx()
                    val lineCol = accent.copy(alpha = if (isLight) 0.24f else 0.22f)
                    val dotCol = accent.copy(alpha = if (isLight) 0.54f else 0.50f)
                    var gx = 6.dp.toPx()
                    while (gx < size.width) {
                        drawLine(lineCol, androidx.compose.ui.geometry.Offset(gx, 0f), androidx.compose.ui.geometry.Offset(gx, size.height), strokeWidth = 0.6.dp.toPx())
                        gx += step
                    }
                    var gy = 6.dp.toPx()
                    while (gy < size.height) {
                        drawLine(lineCol, androidx.compose.ui.geometry.Offset(0f, gy), androidx.compose.ui.geometry.Offset(size.width, gy), strokeWidth = 0.6.dp.toPx())
                        var ix = 6.dp.toPx()
                        while (ix < size.width) {
                            drawCircle(dotCol, radius = 1.dp.toPx(), center = androidx.compose.ui.geometry.Offset(ix, gy))
                            ix += step
                        }
                        gy += step
                    }
                }
            }
            if (cfg.background.glassEnabled && cfg.elements.any { it.id == "glass_backdrop" }) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (isLight) 0.55f else 0.16f),
                                    Color.White.copy(alpha = if (isLight) 0.30f else 0.06f),
                                ),
                            ),
                        )
                        .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                )
            }
            if (hasQr) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.White,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(9.dp)
                        .size(34.dp),
                ) {
                    val qrEl = cfg.elements.firstOrNull { it.widgetKind == BoardWidgetKind.QR_CODE }
                    if (qrEl != null && qrEl.qrSize > 0 && qrEl.qrMatrix.isNotBlank()) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                            val cell = size.width / qrEl.qrSize
                            val dark = Color(0xFF042720)
                            for (y in 0 until qrEl.qrSize) {
                                for (x in 0 until qrEl.qrSize) {
                                    if (qrEl.qrMatrix.getOrNull(y * qrEl.qrSize + x) == '1') {
                                        drawRect(
                                            color = dark,
                                            topLeft = androidx.compose.ui.geometry.Offset(x * cell, y * cell),
                                            size = androidx.compose.ui.geometry.Size(cell + 0.4f, cell + 0.4f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(11.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isLight) accent.copy(alpha = 0.16f) else accent.copy(alpha = 0.24f),
                ) {
                    Text(
                        text = featureTag,
                        fontFamily = JetBrainsMono,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLight) Color(0xFF043730) else accent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                Column(
                    modifier = if (hasJiggle) Modifier.graphicsLayer { rotationZ = -2.2f } else Modifier,
                ) {
                    Text(
                        text = previewHeadline,
                        fontFamily = headlineFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = textCol,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${preset.name} · ${titleEl?.fontFamily?.label ?: cfg.theme.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedCol,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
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
