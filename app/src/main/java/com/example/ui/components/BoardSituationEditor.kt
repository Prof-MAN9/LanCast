package com.example.ui.components

import android.app.TimePickerDialog
import android.text.format.DateFormat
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoardAddonKind
import com.example.model.BoardAlignment
import com.example.model.BoardBackgroundType
import com.example.model.BoardConfig
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardEmbedHelper
import com.example.model.BoardFontFamily
import com.example.model.BoardFontWeight
import com.example.model.BoardLayout
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
import com.example.model.BoardPreset
import com.example.model.BoardScheduleHelper
import com.example.model.BoardScheduleRow
import com.example.model.BoardServingHelper
import com.example.model.BoardSituation
import com.example.model.BoardTheme
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.model.BoardWifiQr
import com.example.model.hasPhoto
import com.example.ui.theme.JetBrainsMono
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardSituationPickerSection(
    draft: BoardConfig,
    customPresets: List<BoardPreset>,
    onSelectSituation: (BoardSituation) -> Unit,
    onLoadSavedPreset: (BoardConfig) -> Unit,
    onDuplicatePreset: (BoardPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    BoardSectionCard(title = "SITUATION", accentTitle = true) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BoardSituation.entries.forEach { sit ->
                val selected = draft.layout != BoardLayout.CUSTOM && draft.situation == sit
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSituation(sit) },
                    label = { Text(sit.label, maxLines = 1, fontSize = 13.sp) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("board_situation_${sit.name.lowercase()}"),
                )
            }
        }

        if (customPresets.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "SAVED BOARDS",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                customPresets.forEach { preset ->
                    val accent = parseBoardHex(preset.config.theme.accentHex)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = cs.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onLoadSavedPreset(preset.config) }
                            .testTag("board_saved_preset_${preset.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = if (preset.config.layout == BoardLayout.CUSTOM) "Custom" else preset.config.situation.label
                                Text(
                                    text = "$sub · ${preset.config.theme.label}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { onDuplicatePreset(preset) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_copy),
                                    contentDescription = "Duplicate ${preset.name}",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(onClick = { onDeletePreset(preset.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete ${preset.name}",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardSituationFieldsSection(
    draft: BoardConfig,
    onUpdateDraft: (BoardConfig) -> Unit,
    onPickPhoto: () -> Unit,
    onResetToSituation: () -> Unit,
) {
    val context = LocalContext.current
    val is24h = remember(context) { DateFormat.is24HourFormat(context) }
    val cs = MaterialTheme.colorScheme

    if (draft.layout == BoardLayout.CUSTOM) {
        BoardSectionCard(title = "CUSTOM BOARD", accentTitle = true) {
            Text(
                text = "This board uses custom positioning or styling. Edit layers below in Advanced, or return to the clean situation layout.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.title,
                onValueChange = { txt -> onUpdateDraft(updateHeadline(draft, txt)) },
                label = { Text("Headline") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("board_simple_title_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.body,
                onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt)) },
                label = { Text("Detail (optional)") },
                minLines = 2,
                maxLines = 3,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onResetToSituation,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_reset_situation_button"),
            ) {
                Text("Use clean ${draft.situation.label} layout", maxLines = 1)
            }
        }
        return
    }

    BoardSectionCard(title = draft.situation.label.uppercase(), accentTitle = true) {
        when (draft.situation) {
            BoardSituation.STARTING_SOON -> {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { txt -> onUpdateDraft(updateHeadline(draft, txt.take(48))) },
                    label = { Text("What's starting") },
                    placeholder = { Text("Movie, Keynote, Class") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_title_input"),
                )
                Spacer(Modifier.height(10.dp))
                Text("Countdown minutes", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(6.dp))
                DurationMinutesPicker(
                    durationSec = draft.countdownDurationSec,
                    presets = listOf(60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m", 900 to "15m"),
                    onSelectSec = { sec ->
                        onUpdateDraft(draft.copy(timerMode = BoardTimerMode.COUNTDOWN, countdownDurationSec = sec))
                    },
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(120))) },
                    label = { Text("Optional note") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
            }

            BoardSituation.QA -> {
                val qrEl = draft.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
                Text("Countdown before Q&A opens", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(6.dp))
                DurationMinutesPicker(
                    durationSec = draft.countdownDurationSec,
                    presets = listOf(60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m"),
                    onSelectSec = { sec ->
                        onUpdateDraft(draft.copy(timerMode = BoardTimerMode.COUNTDOWN, countdownDurationSec = sec))
                    },
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = qrEl?.qrPayload.orEmpty(),
                    onValueChange = { link ->
                        onUpdateDraft(upsertBoardQr(draft, link.take(220), qrEl?.text?.ifBlank { "Ask a question" } ?: "Ask a question"))
                    },
                    label = { Text("Question link (shown as QR when Q&A starts)") },
                    placeholder = { Text("https://slido.com/...") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_qa_link_input"),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(120))) },
                    label = { Text("Optional note") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
            }

            BoardSituation.BREAK -> {
                val nowMs = System.currentTimeMillis()
                Text("Back at", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, h, m ->
                                onUpdateDraft(
                                    draft.copy(
                                        timerMode = BoardTimerMode.COUNTDOWN_TO_TIME,
                                        targetTimeHour = h,
                                        targetTimeMinute = m,
                                        use24Hour = is24h,
                                    ),
                                )
                            },
                            draft.targetTimeHour,
                            draft.targetTimeMinute,
                            is24h,
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_break_time_button"),
                ) {
                    Text(
                        text = "Back at ${draft.formattedTargetTime(nowMs, is24h)} · Tap to change",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                QuickTargetTimeChips(
                    onPickHourMinute = { h, m ->
                        onUpdateDraft(
                            draft.copy(
                                timerMode = BoardTimerMode.COUNTDOWN_TO_TIME,
                                targetTimeHour = h,
                                targetTimeMinute = m,
                                use24Hour = is24h,
                            ),
                        )
                    },
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(120))) },
                    label = { Text("Optional note") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
            }

            BoardSituation.ANNOUNCEMENT -> {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { txt -> onUpdateDraft(updateHeadline(draft, txt.take(90))) },
                    label = { Text("Headline") },
                    minLines = 1,
                    maxLines = 3,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_title_input"),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(200))) },
                    label = { Text("Detail (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
            }

            BoardSituation.WELCOME -> {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { txt -> onUpdateDraft(updateHeadline(draft, txt.take(80))) },
                    label = { Text("Greeting") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_title_input"),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(160))) },
                    label = { Text("Subtitle (optional)") },
                    minLines = 1,
                    maxLines = 3,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_welcome_photo_button"),
                    ) {
                        Text(if (draft.hasPhoto()) "Change photo" else "Add photo (optional)", maxLines = 1)
                    }
                    if (draft.hasPhoto()) {
                        OutlinedButton(
                            onClick = {
                                onUpdateDraft(
                                    draft.copy(
                                        background = draft.background.copy(
                                            imageDataUri = "",
                                            imagePath = "",
                                            imageMediaId = null,
                                        ),
                                    ),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_welcome_clear_photo_button"),
                        ) {
                            Text("Remove", maxLines = 1)
                        }
                    }
                }
            }

            BoardSituation.WIFI -> {
                val qrEl = draft.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
                val parsed = remember(qrEl?.qrPayload) { qrEl?.qrPayload?.let { BoardWifiQr.parsePayload(it) } }
                val ssid = parsed?.first ?: draft.title.ifBlank { "Guest Wi-Fi" }
                val pass = parsed?.second.orEmpty()
                val sec = parsed?.third ?: BoardWifiQr.Security.OPEN
                var showPassword by remember { mutableStateOf(true) }

                OutlinedTextField(
                    value = ssid,
                    onValueChange = { nextSsid ->
                        val cleanSsid = nextSsid.take(48)
                        val payload = BoardWifiQr.encodePayload(cleanSsid, pass, sec)
                        val updated = upsertBoardQr(draft, payload, qrEl?.text.orEmpty())
                        onUpdateDraft(updateHeadline(updated, cleanSsid))
                    },
                    label = { Text("Network name") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_wifi_ssid_simple"),
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BoardWifiQr.Security.entries.forEach { option ->
                        FilterChip(
                            selected = sec == option,
                            onClick = {
                                val payload = BoardWifiQr.encodePayload(ssid, pass, option)
                                onUpdateDraft(upsertBoardQr(draft, payload, qrEl?.text.orEmpty()))
                            },
                            label = { Text(option.label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                if (sec != BoardWifiQr.Security.OPEN) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { nextPass ->
                            val cleanPass = nextPass.take(64)
                            val payload = BoardWifiQr.encodePayload(ssid, cleanPass, sec)
                            onUpdateDraft(upsertBoardQr(draft, payload, qrEl?.text.orEmpty()))
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            OutlinedButton(
                                onClick = { showPassword = !showPassword },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(if (showPassword) "Hide" else "Show", fontSize = 11.sp)
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("board_wifi_pass_simple"),
                    )
                }
            }

            BoardSituation.SCHEDULE -> {
                val agendaEl = draft.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.AGENDA }
                val rows = remember(agendaEl?.text) { BoardScheduleHelper.parseRows(agendaEl?.text.orEmpty()) }
                val displayRows = if (rows.isEmpty()) listOf(BoardScheduleRow("09:30", "")) else rows

                Text(
                    text = "TV highlights the current and next item automatically based on the clock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayRows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = row.timeText,
                                onValueChange = { t ->
                                    val updated = displayRows.toMutableList()
                                    updated[idx] = row.copy(timeText = t.take(18))
                                    onUpdateDraft(updateAgendaRows(draft, updated))
                                },
                                label = { Text("Time") },
                                placeholder = { Text("10:00") },
                                singleLine = true,
                                modifier = Modifier.weight(0.38f).testTag("board_schedule_time_$idx"),
                            )
                            OutlinedTextField(
                                value = row.title,
                                onValueChange = { title ->
                                    val updated = displayRows.toMutableList()
                                    updated[idx] = row.copy(title = title.take(64))
                                    onUpdateDraft(updateAgendaRows(draft, updated))
                                },
                                label = { Text("Session") },
                                singleLine = true,
                                modifier = Modifier.weight(0.62f).testTag("board_schedule_title_$idx"),
                            )
                            IconButton(
                                onClick = {
                                    val updated = displayRows.toMutableList().apply { removeAt(idx) }
                                    onUpdateDraft(updateAgendaRows(draft, updated))
                                },
                                enabled = displayRows.size > 1,
                                modifier = Modifier.testTag("board_schedule_delete_$idx"),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove item", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val lastMin = displayRows.lastOrNull()?.startMinutes ?: (9 * 60 + 30)
                        val nextMin = (lastMin + 30) % (24 * 60)
                        val nextTime = String.format("%02d:%02d", nextMin / 60, nextMin % 60)
                        val updated = displayRows + BoardScheduleRow(nextTime, "")
                        onUpdateDraft(updateAgendaRows(draft, updated))
                    },
                    enabled = displayRows.size < 10,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_schedule_add_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add item", maxLines = 1)
                }
            }

            BoardSituation.DND -> {
                val nowMs = System.currentTimeMillis()
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { txt -> onUpdateDraft(updateHeadline(draft, txt.take(64))) },
                    label = { Text("Message") },
                    placeholder = { Text("Recording, In a meeting, Focused work") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_title_input"),
                )
                Spacer(Modifier.height(8.dp))
                BoardToggleRow(
                    title = "Add end time",
                    subtitle = "Shows \"Until ${draft.formattedTargetTime(nowMs, is24h)}\"",
                    checked = draft.dndHasEndTime,
                    onCheckedChange = { checked ->
                        onUpdateDraft(draft.copy(dndHasEndTime = checked, use24Hour = is24h))
                    },
                    testTag = "board_dnd_end_time_switch",
                )
                if (draft.dndHasEndTime) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    onUpdateDraft(draft.copy(targetTimeHour = h, targetTimeMinute = m, use24Hour = is24h))
                                },
                                draft.targetTimeHour,
                                draft.targetTimeMinute,
                                is24h,
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_dnd_time_button"),
                    ) {
                        Text("Until ${draft.formattedTargetTime(nowMs, is24h)} · Tap to change", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(120))) },
                    label = { Text("Optional note") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
            }

            BoardSituation.NOW_SERVING -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { txt -> onUpdateDraft(updateHeadline(draft, txt.take(36))) },
                        label = { Text("Number or name") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).testTag("board_simple_title_input"),
                    )
                    if (BoardServingHelper.canIncrement(draft.title)) {
                        FilledTonalButton(
                            onClick = { onUpdateDraft(draft.withIncrementedServing()) },
                            modifier = Modifier.heightIn(min = 52.dp).testTag("board_serving_draft_inc_button"),
                        ) {
                            Text("+1", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.badge,
                    onValueChange = { txt ->
                        onUpdateDraft(
                            draft.updateRoleText("badge", txt.take(24)) {
                                BoardElement(
                                    id = "badge",
                                    name = "Label",
                                    fontFamily = BoardFontFamily.MONO,
                                    fontWeight = BoardFontWeight.BLACK,
                                    fontSizeSp = 34f,
                                    textColorHex = draft.theme.accentHex,
                                )
                            },
                        )
                    },
                    label = { Text("Label") },
                    placeholder = { Text("NOW SERVING") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_serving_label_input"),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { txt -> onUpdateDraft(updateBody(draft, txt.take(120))) },
                    label = { Text("Optional note") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_simple_body_input"),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardAddonSelectorSection(
    draft: BoardConfig,
    onUpdateDraft: (BoardConfig) -> Unit,
    onPickPhoto: () -> Unit,
) {
    if (draft.layout == BoardLayout.CUSTOM) return
    val context = LocalContext.current
    val is24h = remember(context) { DateFormat.is24HourFormat(context) }
    val cs = MaterialTheme.colorScheme

    BoardSectionCard(title = "ADD-ON (OPTIONAL)") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BoardAddonKind.entries.forEach { kind ->
                FilterChip(
                    selected = draft.addonKind == kind,
                    onClick = { onUpdateDraft(draft.withAddon(kind).copy(use24Hour = is24h)) },
                    label = { Text(kind.label, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("board_addon_${kind.name.lowercase()}"),
                )
            }
        }

        when (draft.addonKind) {
            BoardAddonKind.NONE -> Unit

            BoardAddonKind.QR_CODE -> {
                val qrEl = draft.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = qrEl?.qrPayload.orEmpty(),
                    onValueChange = { next ->
                        onUpdateDraft(upsertBoardQr(draft, next.take(220), qrEl?.text.orEmpty()))
                    },
                    label = { Text("Link or text for QR") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_addon_qr_payload"),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = qrEl?.text.orEmpty(),
                    onValueChange = { cap ->
                        onUpdateDraft(upsertBoardQr(draft, qrEl?.qrPayload.orEmpty(), cap.take(28)))
                    },
                    label = { Text("Short caption (optional)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_addon_qr_caption"),
                )
            }

            BoardAddonKind.WEB_PAGE -> {
                val embedEl = draft.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.EMBED_LINK }
                val qrEl = draft.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
                var urlDraft by remember(embedEl?.id, embedEl?.embedUrl) { mutableStateOf(embedEl?.embedUrl.orEmpty()) }
                var urlError by remember { mutableStateOf<String?>(null) }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Web pages display full-screen on the TV and require the TV to be online.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { next ->
                        urlDraft = next
                        if (next.isBlank()) {
                            urlError = null
                            onUpdateDraft(updateEmbedUrl(draft, ""))
                        } else {
                            val normalized = BoardEmbedHelper.toEmbedUrl(next)
                            if (normalized.isNotBlank()) {
                                urlError = null
                                val updated = updateEmbedUrl(draft, normalized)
                                onUpdateDraft(
                                    if (updated.embedAsQr) upsertBoardQr(updated, normalized, qrEl?.text?.ifBlank { "Scan to open" } ?: "Scan to open")
                                    else updated,
                                )
                            } else {
                                urlError = "Enter a valid http:// or https:// URL"
                            }
                        }
                    },
                    label = { Text("Web page URL") },
                    placeholder = { Text("https://docs.google.com/presentation/d/...") },
                    singleLine = true,
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_addon_webpage_url"),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Show as QR code instead", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                        Text("Lets phones scan the link instead of embedding on TV", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Switch(
                        checked = draft.embedAsQr,
                        onCheckedChange = { asQr ->
                            val rawUrl = embedEl?.embedUrl?.takeIf { it.isNotBlank() } ?: BoardEmbedHelper.toEmbedUrl(urlDraft)
                            val base = draft.copy(embedAsQr = asQr)
                            onUpdateDraft(
                                if (asQr && rawUrl.isNotBlank()) {
                                    upsertBoardQr(base, rawUrl, qrEl?.text?.ifBlank { "Scan to open" } ?: "Scan to open")
                                } else base,
                            )
                        },
                        modifier = Modifier.testTag("board_webpage_as_qr_switch"),
                    )
                }
            }

            BoardAddonKind.PHOTO -> {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("board_addon_pick_photo_button"),
                    ) {
                        Text(if (draft.hasPhoto()) "Change photo" else "Choose photo", maxLines = 1)
                    }
                    if (draft.hasPhoto()) {
                        OutlinedButton(
                            onClick = {
                                onUpdateDraft(
                                    draft.copy(
                                        background = draft.background.copy(
                                            imageDataUri = "",
                                            imagePath = "",
                                            imageMediaId = null,
                                        ),
                                    ),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_addon_clear_photo_button"),
                        ) {
                            Text("Remove", maxLines = 1)
                        }
                    }
                }
            }

            BoardAddonKind.CLOCK -> {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Shows live time (${if (is24h) "24-hour" else "12-hour"}) in the top-right corner of the TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardStyleThemesAndSaveSection(
    draft: BoardConfig,
    onSelectTheme: (BoardTheme) -> Unit,
    onSaveBoard: (String, BoardConfig) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var showSaveInput by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }

    BoardSectionCard(title = "STYLE") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoardTheme.entries.forEach { theme ->
                val sel = draft.theme == theme && !draft.invertedColors
                val bg1 = parseBoardHex(theme.bgStartHex)
                val bg2 = parseBoardHex(theme.bgEndHex)
                val accent = parseBoardHex(theme.accentHex)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(bg1, bg2)))
                        .border(
                            width = if (sel) 2.5.dp else 1.dp,
                            color = if (sel) accent else accent.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelectTheme(theme) }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("board_style_theme_${theme.name.lowercase()}"),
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
                            if (sel) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = bg2, modifier = Modifier.size(10.dp))
                            }
                        }
                        Text(
                            text = theme.label,
                            color = parseBoardHex(theme.textHex),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (!showSaveInput) {
            OutlinedButton(
                onClick = {
                    saveName = draft.title.ifBlank { draft.situation.label }.take(24)
                    showSaveInput = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("board_save_this_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save this board", maxLines = 1)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it.take(28) },
                    label = { Text("Board name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("board_save_name_input"),
                )
                Button(
                    onClick = {
                        onSaveBoard(saveName.trim().ifBlank { draft.situation.label }, draft)
                        saveName = ""
                        showSaveInput = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("board_save_confirm_button"),
                ) {
                    Text("Save", maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardSendAndLiveControlsSection(
    draft: BoardConfig,
    isBoardLive: Boolean,
    liveConfig: BoardConfig?,
    hasUnpushedEdits: Boolean,
    boardInstantSync: Boolean,
    onToggleInstantSync: () -> Unit,
    onCastBoard: (BoardConfig) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
    onClearBoard: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { onCastBoard(draft) },
                enabled = draft.hasDisplayableContent(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("cast_board_send_button"),
            ) {
                Icon(painterResource(R.drawable.ic_cast), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        isBoardLive && hasUnpushedEdits -> "Update TV"
                        isBoardLive -> "Re-Sync TV"
                        else -> "Send to TV"
                    },
                    maxLines = 1,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (boardInstantSync) cs.primaryContainer.copy(alpha = 0.7f) else cs.surfaceContainerHigh,
                modifier = Modifier.heightIn(min = 50.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Live Sync",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (boardInstantSync) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Switch(
                        checked = boardInstantSync,
                        onCheckedChange = { onToggleInstantSync() },
                        modifier = Modifier.testTag("board_instant_sync_switch"),
                    )
                }
            }
        }

        if (isBoardLive) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (liveConfig?.timerMode?.isCountdownLike == true) {
                        FilledTonalButton(
                            onClick = { onAdjustBoardTimer("add60") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_live_add1m"),
                        ) { Text("+1 min", maxLines = 1) }

                        FilledTonalButton(
                            onClick = { onAdjustBoardTimer("add300") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_live_add5m"),
                        ) { Text("+5 min", maxLines = 1) }

                        OutlinedButton(
                            onClick = { onAdjustBoardTimer("start_now") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_live_start_now"),
                        ) { Text("Start now", maxLines = 1) }
                    }

                    if (liveConfig?.isNumericServing() == true) {
                        FilledTonalButton(
                            onClick = { onAdjustBoardTimer("serving_inc") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_live_serving_next"),
                        ) { Text("+1 Next", fontWeight = FontWeight.Bold, maxLines = 1) }
                    }

                    FilledTonalButton(
                        onClick = onClearBoard,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = cs.errorContainer,
                            contentColor = cs.onErrorContainer,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("board_live_clear"),
                    ) {
                        Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DurationMinutesPicker(
    durationSec: Int,
    presets: List<Pair<Int, String>>,
    onSelectSec: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            presets.forEach { (sec, label) ->
                FilterChip(
                    selected = durationSec == sec,
                    onClick = { onSelectSec(sec) },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { onSelectSec((durationSec - 60).coerceAtLeast(60)) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("-1m", maxLines = 1) }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = formatBoardClockShort(durationSec),
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 12.dp),
                )
            }
            OutlinedButton(
                onClick = { onSelectSec((durationSec + 60).coerceAtMost(86400)) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("+1m", maxLines = 1) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickTargetTimeChips(
    onPickHourMinute: (Int, Int) -> Unit,
) {
    fun setRel(addMin: Int) {
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, addMin) }
        onPickHourMinute(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }
    fun setNextMark(minuteMark: Int) {
        val cal = Calendar.getInstance()
        if (cal.get(Calendar.MINUTE) >= minuteMark) cal.add(Calendar.HOUR_OF_DAY, 1)
        cal.set(Calendar.MINUTE, minuteMark)
        onPickHourMinute(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilterChip(selected = false, onClick = { setRel(15) }, label = { Text("+15m", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
        FilterChip(selected = false, onClick = { setRel(30) }, label = { Text("+30m", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
        FilterChip(selected = false, onClick = { setRel(60) }, label = { Text("+1h", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
        FilterChip(selected = false, onClick = { setNextMark(30) }, label = { Text("Next :30", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
        FilterChip(selected = false, onClick = { setNextMark(0) }, label = { Text("Next :00", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
    }
}

private fun updateHeadline(config: BoardConfig, text: String): BoardConfig =
    config.updateRoleText("title", text) {
        BoardElement(
            id = "title",
            name = "Headline",
            fontFamily = BoardFontFamily.DISPLAY,
            fontWeight = BoardFontWeight.BLACK,
            fontSizeSp = 60f,
            yPct = 0.41f,
            textColorHex = config.theme.textHex,
        )
    }

private fun updateBody(config: BoardConfig, text: String): BoardConfig =
    config.updateRoleText("body", text) {
        BoardElement(
            id = "body",
            name = "Message",
            fontFamily = BoardFontFamily.SANS,
            fontWeight = BoardFontWeight.SEMIBOLD,
            fontSizeSp = 28f,
            yPct = 0.61f,
            textColorHex = config.theme.mutedHex,
        )
    }

private fun upsertBoardQr(config: BoardConfig, payload: String, caption: String): BoardConfig {
    val existing = config.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
    return if (existing != null) {
        config.updateElement(existing.id) { el ->
            el.withQrPayload(payload).copy(
                visible = payload.isNotBlank(),
                text = caption,
                loopTextAnimation = BoardLoopTextAnimation.NONE,
            )
        }
    } else {
        val qrEl = BoardElement(
            id = "qr_${UUID.randomUUID().toString().take(5)}",
            kind = BoardElementKind.WIDGET,
            widgetKind = BoardWidgetKind.QR_CODE,
            name = "QR Code",
            visible = payload.isNotBlank(),
            xPct = 0.78f,
            yPct = 0.50f,
            widthPct = 0.28f,
            text = caption,
            textColorHex = config.theme.textHex,
            pillColorHex = "#FFFFFF",
            openAnimation = BoardOpenAnimation.FADE_IN,
            loopTextAnimation = BoardLoopTextAnimation.NONE,
        ).withQrPayload(payload)
        config.copy(elements = config.elements + qrEl)
    }
}

private fun updateEmbedUrl(config: BoardConfig, normalizedUrl: String): BoardConfig {
    val existing = config.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.EMBED_LINK }
    return if (existing != null) {
        config.updateElement(existing.id) { it.copy(visible = true, embedUrl = normalizedUrl) }
    } else {
        val el = BoardElement(
            id = "embed_${UUID.randomUUID().toString().take(5)}",
            kind = BoardElementKind.WIDGET,
            widgetKind = BoardWidgetKind.EMBED_LINK,
            name = "Web Page",
            visible = true,
            xPct = 0.5f,
            yPct = 0.54f,
            widthPct = 0.88f,
            heightPct = 0.74f,
            textColorHex = config.theme.textHex,
            embedUrl = normalizedUrl,
            embedLabel = "Web Page",
            showEmbedChrome = true,
            openAnimation = BoardOpenAnimation.FADE_IN,
            loopTextAnimation = BoardLoopTextAnimation.NONE,
        )
        config.copy(elements = config.elements + el)
    }
}

private fun updateAgendaRows(config: BoardConfig, rows: List<BoardScheduleRow>): BoardConfig {
    val serialized = BoardScheduleHelper.serializeRows(rows)
    val existing = config.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.AGENDA }
    return if (existing != null) {
        config.updateElement(existing.id) { it.copy(visible = true, text = serialized) }
    } else {
        val agendaWidget = BoardElement(
            id = "agenda_main",
            kind = BoardElementKind.WIDGET,
            widgetKind = BoardWidgetKind.AGENDA,
            name = "Schedule",
            visible = true,
            xPct = 0.5f,
            yPct = 0.56f,
            widthPct = 0.84f,
            heightPct = 0.54f,
            text = serialized,
            fontFamily = BoardFontFamily.SANS,
            fontWeight = BoardFontWeight.BOLD,
            fontSizeSp = 40f,
            alignment = BoardAlignment.LEFT,
            textColorHex = config.theme.textHex,
            openAnimation = BoardOpenAnimation.FADE_IN,
            loopTextAnimation = BoardLoopTextAnimation.NONE,
        )
        config.copy(elements = config.elements + agendaWidget)
    }
}
