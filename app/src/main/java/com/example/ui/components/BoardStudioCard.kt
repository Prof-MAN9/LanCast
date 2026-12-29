package com.example.ui.components

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoardAlignment
import com.example.model.BoardAnimation
import com.example.model.BoardConfig
import com.example.model.BoardFontSize
import com.example.model.BoardPreset
import com.example.model.BoardTheme
import com.example.model.BoardTimerMode
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun parseHexColor(hex: String, fallback: Color = Color(0xFF01E1A4)): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

private fun formatClockShort(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

@Composable
fun BoardStudioCard(
    localIp: String,
    serverPort: Int,
    syncCode: String,
    draft: BoardConfig,
    customPresets: List<BoardPreset>,
    onUpdateDraft: (BoardConfig) -> Unit,
    onCastBoard: (BoardConfig) -> Unit,
    onSavePreset: (String, BoardConfig) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var designerMode by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var showSavePresetRow by remember { mutableStateOf(false) }

    val builtIns = remember(localIp, serverPort, syncCode) {
        BoardPreset.builtInPresets(localIp, serverPort, syncCode)
    }

    StudioCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tv),
                contentDescription = null,
                tint = cs.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "TV Board Studio",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (designerMode) {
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
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Stage timers, target-time countdowns, themes, animations, and reusable presets.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !designerMode,
                onClick = { designerMode = false },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { SegmentedButtonDefaults.Icon(active = !designerMode) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("board_mode_broadcast"),
            ) {
                Text("Quick", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = designerMode,
                onClick = { designerMode = true },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = {
                    SegmentedButtonDefaults.Icon(
                        active = designerMode,
                        inactiveContent = {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
                            )
                        },
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("board_mode_designer"),
            ) {
                Text("Designer", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Live 16:9 mini TV preview shared across both modes
        BoardMiniPreview(config = draft)

        Spacer(Modifier.height(14.dp))

        if (!designerMode) {
            Text("STARTER PRESETS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                builtIns.forEach { preset ->
                    val accent = parseHexColor(preset.config.theme.accentHex)
                    FilterChip(
                        selected = draft.title == preset.config.title && draft.theme == preset.config.theme && draft.timerMode == preset.config.timerMode,
                        onClick = { onUpdateDraft(preset.config) },
                        label = { Text(preset.name, maxLines = 1) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("board_builtin_${preset.id}"),
                    )
                }
            }

            if (customPresets.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("SAVED PRESETS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    customPresets.forEach { preset ->
                        val accent = parseHexColor(preset.config.theme.accentHex)
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onUpdateDraft(preset.config) }
                                .testTag("board_custom_preset_${preset.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildString {
                                        append(preset.config.theme.label)
                                        append(" · ${preset.config.animation.label}")
                                        if (preset.config.timerMode != BoardTimerMode.NONE) {
                                            append(" · ${preset.config.timerMode.label}")
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onUpdateDraft(preset.config)
                                        onCastBoard(preset.config)
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_cast),
                                        contentDescription = "Cast ${preset.name}",
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePreset(preset.id) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete ${preset.name}",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = draft.title,
                onValueChange = { onUpdateDraft(draft.copy(title = it)) },
                label = { Text("Headline") },
                placeholder = { Text("Welcome!") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cast_board_title_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.body,
                onValueChange = { onUpdateDraft(draft.copy(body = it)) },
                label = { Text("Message") },
                placeholder = { Text("Type what you want displayed on the TV…") },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cast_board_body_input"),
            )
        } else {
            // DESIGNER MODE
            OutlinedTextField(
                value = draft.badge,
                onValueChange = { onUpdateDraft(draft.copy(badge = it.take(18))) },
                label = { Text("Top Badge (optional)") },
                placeholder = { Text("LIVE · BRB · ON STAGE") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("board_badge_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.title,
                onValueChange = { onUpdateDraft(draft.copy(title = it)) },
                label = { Text("Headline") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("board_designer_title_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.body,
                onValueChange = { onUpdateDraft(draft.copy(body = it)) },
                label = { Text("Body Message") },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("board_designer_body_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.footer,
                onValueChange = { onUpdateDraft(draft.copy(footer = it.take(80))) },
                label = { Text("Footer / Subnote (optional)") },
                placeholder = { Text("wifi: Guest · pass: 1234") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("board_footer_input"),
            )

            Spacer(Modifier.height(14.dp))
            Text("THEME", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardTheme.entries.forEach { theme ->
                    val selected = draft.theme == theme
                    val bg1 = parseHexColor(theme.bgStartHex)
                    val bg2 = parseHexColor(theme.bgEndHex)
                    val accent = parseHexColor(theme.accentHex)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(bg1, bg2)))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) accent else accent.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { onUpdateDraft(draft.copy(theme = theme)) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("board_theme_${theme.name.lowercase()}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = bg2,
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                            }
                            Text(
                                text = theme.label,
                                color = parseHexColor(theme.textHex),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("ANIMATION", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardAnimation.entries.forEach { anim ->
                    FilterChip(
                        selected = draft.animation == anim,
                        onClick = { onUpdateDraft(draft.copy(animation = anim)) },
                        label = { Text(anim.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("TEXT SIZE & ALIGNMENT", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardFontSize.entries.forEach { sz ->
                    FilterChip(
                        selected = draft.fontSize == sz,
                        onClick = { onUpdateDraft(draft.copy(fontSize = sz)) },
                        label = { Text(sz.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                BoardAlignment.entries.forEach { align ->
                    FilterChip(
                        selected = draft.alignment == align,
                        onClick = { onUpdateDraft(draft.copy(alignment = align)) },
                        label = { Text(align.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("TIMER / CLOCK", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardTimerMode.entries.forEach { tm ->
                    FilterChip(
                        selected = draft.timerMode == tm,
                        onClick = { onUpdateDraft(draft.copy(timerMode = tm)) },
                        label = { Text(tm.label, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("board_timer_mode_${tm.name.lowercase()}"),
                    )
                }
            }

            // Duration Countdown Controls
            AnimatedVisibility(visible = draft.timerMode == BoardTimerMode.COUNTDOWN) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text("COUNTDOWN DURATION", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val durations = listOf(60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m", 900 to "15m", 1800 to "30m", 3600 to "1h")
                        durations.forEach { (sec, label) ->
                            FilterChip(
                                selected = draft.countdownDurationSec == sec,
                                onClick = { onUpdateDraft(draft.copy(countdownDurationSec = sec)) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onUpdateDraft(draft.copy(countdownDurationSec = (draft.countdownDurationSec - 60).coerceAtLeast(10))) },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("-1m") }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = formatClockShort(draft.countdownDurationSec),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center,
                                color = cs.primary,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = { onUpdateDraft(draft.copy(countdownDurationSec = (draft.countdownDurationSec + 60).coerceAtMost(86400))) },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("+1m") }
                        OutlinedButton(
                            onClick = { onUpdateDraft(draft.copy(countdownDurationSec = (draft.countdownDurationSec + 300).coerceAtMost(86400))) },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("+5m") }
                    }
                }
            }

            // Specific Target Time Countdown Controls (inspired by ProPresenter / Stagetimer.io)
            AnimatedVisibility(visible = draft.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text("COUNTDOWN TO SPECIFIC TIME", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onUpdateDraft(draft.copy(targetTimeHour = h, targetTimeMinute = m)) },
                                draft.targetTimeHour,
                                draft.targetTimeMinute,
                                false,
                            ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("board_pick_target_time_button"),
                    ) {
                        Text("Target: ${draft.formattedTargetTime()}  ·  Change Time…", maxLines = 1)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        fun setRelativeMinutes(addMin: Int) {
                            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, addMin) }
                            onUpdateDraft(draft.copy(targetTimeHour = cal.get(Calendar.HOUR_OF_DAY), targetTimeMinute = cal.get(Calendar.MINUTE)))
                        }
                        fun setNextMark(minuteMark: Int) {
                            val cal = Calendar.getInstance()
                            if (cal.get(Calendar.MINUTE) >= minuteMark) cal.add(Calendar.HOUR_OF_DAY, 1)
                            cal.set(Calendar.MINUTE, minuteMark)
                            onUpdateDraft(draft.copy(targetTimeHour = cal.get(Calendar.HOUR_OF_DAY), targetTimeMinute = cal.get(Calendar.MINUTE)))
                        }
                        FilterChip(selected = false, onClick = { setRelativeMinutes(15) }, label = { Text("+15m") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setRelativeMinutes(30) }, label = { Text("+30m") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setRelativeMinutes(60) }, label = { Text("+1h") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setNextMark(30) }, label = { Text("Next :30") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = false, onClick = { setNextMark(0) }, label = { Text("Next :00") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            }

            // Stage-timer pro options for countdown modes
            AnimatedVisibility(visible = draft.timerMode.isCountdownLike) {
                Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draft.timerFinishedText,
                        onValueChange = { onUpdateDraft(draft.copy(timerFinishedText = it.take(36))) },
                        label = { Text("When Timer Ends Label") },
                        placeholder = { Text("Time's Up!") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("board_finished_text_input"),
                    )
                    BoardToggleRow(
                        title = "Progress bar",
                        subtitle = "Show visual remaining-time bar across the board",
                        checked = draft.showProgressBar,
                        onCheckedChange = { onUpdateDraft(draft.copy(showProgressBar = it)) },
                    )
                    BoardToggleRow(
                        title = "Urgency warning colors",
                        subtitle = "Shift to amber under 1 min and red under 15 sec",
                        checked = draft.timerWarnings,
                        onCheckedChange = { onUpdateDraft(draft.copy(timerWarnings = it)) },
                    )
                    BoardToggleRow(
                        title = "Allow overtime (-MM:SS)",
                        subtitle = "Keep counting past zero in red like a stage timer",
                        checked = draft.allowOvertime,
                        onCheckedChange = { onUpdateDraft(draft.copy(allowOvertime = it)) },
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            BoardToggleRow(
                title = "Corner clock",
                subtitle = "Keep live time pinned top-right on the TV",
                checked = draft.showClockCorner,
                onCheckedChange = { onUpdateDraft(draft.copy(showClockCorner = it)) },
                testTag = "board_corner_clock_switch",
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(10.dp))

            if (!showSavePresetRow) {
                OutlinedButton(
                    onClick = {
                        presetNameInput = draft.title.ifBlank { "My Board" }.take(24)
                        showSavePresetRow = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("board_open_save_preset_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Design as Preset")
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
                        modifier = Modifier
                            .weight(1f)
                            .testTag("board_preset_name_input"),
                    )
                    Button(
                        onClick = {
                            onSavePreset(presetNameInput.trim().ifBlank { "Custom Board" }, draft)
                            presetNameInput = ""
                            showSavePresetRow = false
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("board_save_preset_confirm"),
                    ) {
                        Text("Save")
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        val canDisplay = draft.title.isNotBlank() || draft.body.isNotBlank() || draft.timerMode != BoardTimerMode.NONE
        Button(
            onClick = { onCastBoard(draft) },
            enabled = canDisplay,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("cast_board_send_button"),
        ) {
            Icon(painterResource(R.drawable.ic_cast), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Display on Screen", maxLines = 1)
        }
    }
}

@Composable
private fun BoardToggleRow(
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

@Composable
private fun BoardMiniPreview(config: BoardConfig) {
    val bg1 = parseHexColor(config.theme.bgStartHex)
    val bg2 = parseHexColor(config.theme.bgEndHex)
    val accent = parseHexColor(config.theme.accentHex)
    val textColor = parseHexColor(config.theme.textHex)
    val muted = parseHexColor(config.theme.mutedHex)

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(config.timerMode, config.showClockCorner) {
        if (config.timerMode == BoardTimerMode.CLOCK || config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME || config.showClockCorner) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    val clockStr = remember(nowMs / 1000L) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
    }

    val align = if (config.alignment == BoardAlignment.CENTER) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (config.alignment == BoardAlignment.CENTER) TextAlign.Center else TextAlign.Start
    val titleSize = when (config.fontSize) {
        BoardFontSize.COMPACT -> 15.sp
        BoardFontSize.STANDARD -> 19.sp
        BoardFontSize.LARGE -> 22.sp
        BoardFontSize.JUMBO -> 26.sp
    }

    val countdownRemainingSec = remember(config.timerMode, config.countdownDurationSec, config.targetTimeHour, config.targetTimeMinute, nowMs / 1000L) {
        when (config.timerMode) {
            BoardTimerMode.COUNTDOWN -> config.countdownDurationSec
            BoardTimerMode.COUNTDOWN_TO_TIME -> ((config.computeNextTargetEpochMs(nowMs) - nowMs) / 1000L).toInt().coerceAtLeast(0)
            else -> 0
        }
    }

    val timerAccent = if (config.timerWarnings && config.timerMode.isCountdownLike) {
        when {
            countdownRemainingSec <= 15 -> Color(0xFFFF3B30)
            countdownRemainingSec <= 60 -> Color(0xFFFACC15)
            else -> accent
        }
    } else accent

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.radialGradient(colors = listOf(bg1, bg2)))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            if (config.showClockCorner && config.timerMode != BoardTimerMode.CLOCK) {
                Text(
                    text = clockStr,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = muted,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Text(
                    text = config.animation.label.uppercase(),
                    fontFamily = JetBrainsMono,
                    fontSize = 9.sp,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalAlignment = align,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (config.badge.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = config.badge.uppercase(),
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }

                if (config.timerMode != BoardTimerMode.NONE) {
                    val timerText = when (config.timerMode) {
                        BoardTimerMode.COUNTDOWN, BoardTimerMode.COUNTDOWN_TO_TIME -> formatClockShort(countdownRemainingSec)
                        BoardTimerMode.STOPWATCH -> "00:00"
                        BoardTimerMode.CLOCK -> clockStr
                        BoardTimerMode.NONE -> ""
                    }
                    Text(
                        text = timerText,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (config.timerMode == BoardTimerMode.CLOCK) 34.sp else 26.sp,
                        color = timerAccent,
                        textAlign = textAlign,
                    )
                    if (config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME) {
                        Text(
                            text = "UNTIL ${config.formattedTargetTime(nowMs).uppercase(Locale.US)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = muted,
                        )
                    }
                }

                if (config.title.isNotBlank()) {
                    Text(
                        text = config.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = titleSize,
                        color = textColor,
                        textAlign = textAlign,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (config.body.isNotBlank()) {
                    Text(
                        text = config.body,
                        fontSize = 11.sp,
                        color = muted,
                        textAlign = textAlign,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (config.footer.isNotBlank()) {
                    Text(
                        text = config.footer,
                        fontFamily = JetBrainsMono,
                        fontSize = 9.sp,
                        color = muted.copy(alpha = 0.85f),
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Sleek stage-timer bottom progress bar on countdown boards
        if (config.showProgressBar && config.timerMode.isCountdownLike) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .fillMaxHeight()
                        .background(timerAccent),
                )
            }
        }
    }
}
