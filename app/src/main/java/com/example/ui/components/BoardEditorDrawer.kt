package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BoardAlignment
import com.example.model.BoardAspectRatio
import com.example.model.BoardBackgroundType
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardDisplayMode
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardFontFamily
import com.example.model.BoardFontWeight
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
import com.example.model.BoardPreset
import com.example.model.BoardScreenTransition
import com.example.model.BoardTheme
import com.example.model.BoardWidgetKind
import com.example.model.MarqueeDirection
import java.util.Locale
import kotlin.math.roundToInt

enum class BoardEditorTab(val label: String) {
    PRESETS("Presets"),
    TEXT("Text"),
    STYLE("Style"),
    MOTION("Motion"),
    WIDGETS("Widgets"),
}

@Composable
fun BoardEditorDrawer(
    selectedTab: BoardEditorTab,
    onSelectTab: (BoardEditorTab) -> Unit,
    config: BoardConfig,
    watchUrl: String,
    builtInPresets: List<BoardPreset>,
    customPresets: List<BoardPreset>,
    isBoardLive: Boolean,
    liveTimerRunning: Boolean,
    onUpdateConfig: (BoardConfig) -> Unit,
    onCastConfig: (BoardConfig) -> Unit,
    onReplayIntro: () -> Unit = {},
    onPickBackgroundImage: () -> Unit,
    onSavePreset: (String, BoardConfig) -> Unit,
    onDuplicatePreset: (BoardPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onAdjustBoardTimer: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedTab.ordinal,
        edgePadding = 4.dp,
        containerColor = cs.surfaceContainerHigh,
        divider = {},
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)),
    ) {
        BoardEditorTab.entries.forEach { tab ->
            Tab(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                text = {
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        fontSize = 13.sp,
                        fontWeight = if (selectedTab == tab) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("board_editor_tab_${tab.name.lowercase()}"),
            )
        }
    }

    Spacer(Modifier.height(14.dp))

    when (selectedTab) {
        BoardEditorTab.PRESETS -> BoardPresetsTab(
            config = config,
            builtInPresets = builtInPresets,
            customPresets = customPresets,
            onLoadConfig = {
                onUpdateConfig(it)
                onReplayIntro()
            },
            onSavePreset = onSavePreset,
            onDuplicatePreset = onDuplicatePreset,
            onDeletePreset = onDeletePreset,
            onCastConfig = onCastConfig,
        )
        BoardEditorTab.TEXT -> BoardTextTab(config = config, onUpdateConfig = onUpdateConfig)
        BoardEditorTab.STYLE -> BoardStyleTab(
            config = config,
            onUpdateConfig = onUpdateConfig,
            onPickBackgroundImage = onPickBackgroundImage,
        )
        BoardEditorTab.MOTION -> BoardMotionTab(
            config = config,
            onUpdateConfig = onUpdateConfig,
            onReplayIntro = onReplayIntro,
        )
        BoardEditorTab.WIDGETS -> BoardWidgetsTab(
            config = config,
            watchUrl = watchUrl,
            isBoardLive = isBoardLive,
            liveTimerRunning = liveTimerRunning,
            onUpdateConfig = onUpdateConfig,
            onAdjustBoardTimer = onAdjustBoardTimer,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoardTextTab(
    config: BoardConfig,
    onUpdateConfig: (BoardConfig) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()
    var showFineTune by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Custom selected text layer appears cleanly above core fields without hiding them
        if (selected != null && selected.kind == BoardElementKind.TEXT && selected.id !in setOf("title", "body", "badge", "footer")) {
            BoardSectionCard(title = "SELECTED LAYER · ${selected.name.uppercase(Locale.US)}", accentTitle = true) {
                OutlinedTextField(
                    value = selected.text,
                    onValueChange = { txt -> onUpdateConfig(config.updateElement(selected.id) { it.copy(text = txt) }) },
                    label = { Text(selected.name) },
                    minLines = 2,
                    maxLines = 4,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("board_selected_text_input"),
                )
            }
        }

        // Core Sign Copy — always reachable
        BoardSectionCard(title = "SIGN COPY") {
            OutlinedTextField(
                value = config.title,
                onValueChange = { txt ->
                    onUpdateConfig(
                        config.updateRoleText("title", txt) {
                            BoardElement(
                                id = "title",
                                name = "Headline",
                                fontFamily = BoardFontFamily.CLASSIC,
                                fontWeight = BoardFontWeight.BLACK,
                                fontSizeSp = 60f,
                                yPct = 0.41f,
                                textColorHex = config.theme.textHex,
                            )
                        },
                    )
                },
                label = { Text("Headline") },
                placeholder = { Text("Welcome!") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("cast_board_title_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = config.body,
                onValueChange = { txt ->
                    onUpdateConfig(
                        config.updateRoleText("body", txt) {
                            BoardElement(
                                id = "body",
                                name = "Message",
                                fontFamily = BoardFontFamily.SANS,
                                fontWeight = BoardFontWeight.SEMIBOLD,
                                fontSizeSp = 28f,
                                yPct = 0.61f,
                                textColorHex = config.theme.mutedHex,
                            )
                        },
                    )
                },
                label = { Text("Message") },
                placeholder = { Text("Type what you want displayed on the screen…") },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("cast_board_body_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = config.badge,
                onValueChange = { txt ->
                    onUpdateConfig(
                        config.updateRoleText("badge", txt.take(24)) {
                            BoardElement(
                                id = "badge",
                                name = "Badge",
                                fontFamily = BoardFontFamily.MONO,
                                fontWeight = BoardFontWeight.BLACK,
                                fontSizeSp = 17f,
                                yPct = 0.21f,
                                textColorHex = config.theme.accentHex,
                                pillEnabled = true,
                                pillColorHex = config.theme.accentHex,
                            )
                        },
                    )
                },
                label = { Text("Top Badge Pill (optional)") },
                placeholder = { Text("e.g. WELCOME, LIVE, BRB") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("board_badge_input"),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = config.footer,
                onValueChange = { txt ->
                    onUpdateConfig(
                        config.updateRoleText("footer", txt.take(80)) {
                            BoardElement(
                                id = "footer",
                                name = "Footer",
                                fontFamily = BoardFontFamily.MONO,
                                fontWeight = BoardFontWeight.MEDIUM,
                                fontSizeSp = 18f,
                                yPct = 0.87f,
                                textColorHex = config.theme.mutedHex,
                            )
                        },
                    )
                },
                label = { Text("Bottom Footer Note (optional)") },
                placeholder = { Text("e.g. Conference Room A") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("board_footer_input"),
            )
        }

        // Context-aware Typography (hidden on Shapes & QR Codes where font controls do nothing)
        val supportsTypography = selected != null && (
            selected.kind == BoardElementKind.TEXT ||
                (selected.kind == BoardElementKind.WIDGET && selected.widgetKind in setOf(BoardWidgetKind.CLOCK, BoardWidgetKind.TIMER))
            )
        if (supportsTypography) {
            BoardSectionCard(title = "TYPOGRAPHY · ${selected.name.uppercase(Locale.US)}") {
                Text("Font", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BoardFontFamily.entries.forEach { fam ->
                        FilterChip(
                            selected = selected.fontFamily == fam,
                            onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(fontFamily = fam) }) },
                            label = {
                                Text(
                                    text = fam.label,
                                    fontFamily = resolveBoardFontFamily(fam),
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Alignment", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BoardAlignment.entries.forEach { al ->
                        FilterChip(
                            selected = selected.alignment == al,
                            onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(alignment = al) }) },
                            label = { Text(al.label, maxLines = 1) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Weight", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BoardFontWeight.entries.forEach { wt ->
                        FilterChip(
                            selected = selected.fontWeight == wt,
                            onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(fontWeight = wt) }) },
                            label = { Text(wt.label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "Text Size (${selected.fontSizeSp.roundToInt()} pt)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = selected.fontSizeSp,
                    onValueChange = { sz -> onUpdateConfig(config.updateElement(selected.id) { it.copy(fontSizeSp = sz) }) },
                    valueRange = 14f..120f,
                )

                FineTuneHeader(
                    expanded = showFineTune,
                    onToggle = { showFineTune = !showFineTune },
                    testTag = "board_text_finetune_toggle",
                )
                AnimatedVisibility(
                    visible = showFineTune,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(modifier = Modifier.padding(top = 6.dp)) {
                        Text(
                            "Letter Spacing (${String.format(Locale.US, "%.2f", selected.letterSpacingEm)} em)",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                        Slider(
                            value = selected.letterSpacingEm,
                            onValueChange = { ls -> onUpdateConfig(config.updateElement(selected.id) { it.copy(letterSpacingEm = ls) }) },
                            valueRange = -0.06f..0.30f,
                        )
                        Text(
                            "Line Height (${String.format(Locale.US, "%.2f", selected.lineHeightMult)}×)",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                        Slider(
                            value = selected.lineHeightMult,
                            onValueChange = { lh -> onUpdateConfig(config.updateElement(selected.id) { it.copy(lineHeightMult = lh) }) },
                            valueRange = 0.9f..1.85f,
                        )
                        BoardToggleRow(
                            title = "Auto-fit to box",
                            subtitle = "Shrink oversized lines so text never clips on TV",
                            checked = selected.autoFit,
                            onCheckedChange = { af -> onUpdateConfig(config.updateElement(selected.id) { it.copy(autoFit = af) }) },
                        )
                    }
                }
            }
        } else if (selected != null) {
            Text(
                text = "Select a text or timer layer to edit fonts and alignment. Use the Widgets or Style tab to customize ${selected.name}.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoardStyleTab(
    config: BoardConfig,
    onUpdateConfig: (BoardConfig) -> Unit,
    onPickBackgroundImage: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()
    var showBgFineTune by remember { mutableStateOf(false) }
    var showLayerFineTune by remember { mutableStateOf(false) }
    val themeSwatches = remember(config.theme) { config.themeSwatches() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Canvas & Frame
        BoardSectionCard(title = "CANVAS & FIT") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BoardAspectRatio.entries.forEach { ar ->
                    FilterChip(
                        selected = config.aspectRatio == ar,
                        onClick = { onUpdateConfig(config.copy(aspectRatio = ar)) },
                        label = { Text(ar.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BoardDisplayMode.entries.forEach { dm ->
                    FilterChip(
                        selected = config.displayMode == dm,
                        onClick = { onUpdateConfig(config.copy(displayMode = dm)) },
                        label = { Text(dm.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { onUpdateConfig(config.withInvertedColors()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("board_invert_colors_button"),
            ) {
                Text(if (config.invertedColors) "Switch Back to Dark Surface" else "Invert to Light Surface", maxLines = 1)
            }
        }

        // 2. Theme Palette
        BoardSectionCard(title = "COLOR PALETTE") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardTheme.entries.forEach { theme ->
                    val sel = config.theme == theme && !config.invertedColors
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
                            .clickable { onUpdateConfig(config.applyTheme(theme)) }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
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
        }

        // 3. Background & Overlays
        BoardSectionCard(title = "BACKGROUND") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BoardBackgroundType.entries.forEach { bt ->
                    FilterChip(
                        selected = config.background.type == bt,
                        onClick = {
                            if (bt == BoardBackgroundType.IMAGE && config.background.imagePath.isBlank()) {
                                onPickBackgroundImage()
                            } else {
                                onUpdateConfig(config.copy(background = config.background.copy(type = bt)))
                            }
                        },
                        label = { Text(bt.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                OutlinedButton(
                    onClick = onPickBackgroundImage,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("board_pick_bg_image_button"),
                ) {
                    Text(if (config.background.imagePath.isBlank()) "Pick Image" else "Change Image", maxLines = 1)
                }
            }

            if (config.background.type == BoardBackgroundType.IMAGE) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Background Dimming (${(config.background.imageScrimOpacity * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = config.background.imageScrimOpacity,
                    onValueChange = { s -> onUpdateConfig(config.copy(background = config.background.copy(imageScrimOpacity = s))) },
                    valueRange = 0f..0.85f,
                )
            }

            Spacer(Modifier.height(8.dp))
            BoardToggleRow(
                title = "Frosted glass surfaces",
                subtitle = "Soft blur & translucent highlight on cards and pills",
                checked = config.background.glassEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(background = config.background.copy(glassEnabled = it))) },
            )
            Spacer(Modifier.height(6.dp))
            BoardToggleRow(
                title = "LED dot-matrix grid",
                subtitle = "Subtle pixel texture behind headlines",
                checked = config.background.ledGridEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(background = config.background.copy(ledGridEnabled = it))) },
            )
            Spacer(Modifier.height(6.dp))
            BoardToggleRow(
                title = "OLED burn-in guard",
                subtitle = "Gently shifts static layers every minute on TV",
                checked = config.burnInGuard,
                onCheckedChange = { onUpdateConfig(config.copy(burnInGuard = it)) },
                testTag = "board_burnin_guard_switch",
            )

            FineTuneHeader(
                expanded = showBgFineTune,
                onToggle = { showBgFineTune = !showBgFineTune },
                testTag = "board_bg_finetune_toggle",
            )
            AnimatedVisibility(
                visible = showBgFineTune,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        "Film Grain (${(config.background.grainAmount * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    Slider(
                        value = config.background.grainAmount,
                        onValueChange = { g -> onUpdateConfig(config.copy(background = config.background.copy(grainAmount = g))) },
                        valueRange = 0f..1f,
                    )
                }
            }
        }

        // 4. Context-Aware Selected Layer Styling
        if (selected != null) {
            val isShape = selected.kind == BoardElementKind.SHAPE
            val isQr = selected.kind == BoardElementKind.WIDGET && selected.widgetKind == BoardWidgetKind.QR_CODE
            val isStructuredWidget = selected.kind == BoardElementKind.WIDGET && selected.widgetKind in setOf(
                BoardWidgetKind.EMBED_LINK,
                BoardWidgetKind.INFO_CARD,
                BoardWidgetKind.AGENDA,
                BoardWidgetKind.PROGRESS,
            )

            BoardSectionCard(title = "SELECTED LAYER · ${selected.name.uppercase(Locale.US)}") {
                if (!isQr) {
                    Text(
                        text = if (isShape) "Shape Fill & Border Color" else "Text Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        themeSwatches.forEach { hex ->
                            val currentHex = if (isShape) selected.fillColorHex else selected.textColorHex
                            val active = currentHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(parseBoardHex(hex))
                                    .border(
                                        width = if (active) 3.dp else 1.dp,
                                        color = if (active) cs.primary else Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        onUpdateConfig(
                                            config.updateElement(selected.id) { el ->
                                                if (isShape) el.copy(fillColorHex = hex, borderColorHex = hex)
                                                else el.copy(textColorHex = hex)
                                            },
                                        )
                                    },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Text(
                    "Layer Scale (${String.format(Locale.US, "%.2f", selected.scale)}×)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = selected.scale,
                    onValueChange = { sc -> onUpdateConfig(config.updateElement(selected.id) { it.copy(scale = sc) }) },
                    valueRange = 0.5f..2.0f,
                )

                if (!isShape && !isQr && !isStructuredWidget) {
                    BoardToggleRow(
                        title = "Text outline / stroke",
                        subtitle = "High-contrast border for bright photos",
                        checked = selected.outlineEnabled,
                        onCheckedChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(outlineEnabled = v) }) },
                    )
                    Spacer(Modifier.height(4.dp))
                    BoardToggleRow(
                        title = "Drop shadow / glow",
                        subtitle = "Soft separation from background",
                        checked = selected.shadowEnabled,
                        onCheckedChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(shadowEnabled = v) }) },
                    )
                    Spacer(Modifier.height(4.dp))
                    BoardToggleRow(
                        title = "Backdrop pill / box",
                        subtitle = "Translucent card behind this text",
                        checked = selected.pillEnabled,
                        onCheckedChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(pillEnabled = v) }) },
                    )
                }

                if (!isQr) {
                    FineTuneHeader(
                        expanded = showLayerFineTune,
                        onToggle = { showLayerFineTune = !showLayerFineTune },
                        testTag = "board_layer_finetune_toggle",
                    )
                    AnimatedVisibility(
                        visible = showLayerFineTune,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(modifier = Modifier.padding(top = 6.dp)) {
                            Text(
                                "Box Width (${(selected.widthPct * 100).roundToInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                            Slider(
                                value = selected.widthPct,
                                onValueChange = { wp -> onUpdateConfig(config.updateElement(selected.id) { it.copy(widthPct = wp) }) },
                                valueRange = 0.16f..0.96f,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoardMotionTab(
    config: BoardConfig,
    onUpdateConfig: (BoardConfig) -> Unit,
    onReplayIntro: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Section 1: Opening / Entrance Animation
        BoardSectionCard(title = "1 · OPENING ANIMATION", accentTitle = true) {
            Text(
                text = "Plays once when the board opens on screen",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text("Screen Transition", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BoardScreenTransition.entries.forEach { tr ->
                    FilterChip(
                        selected = config.transition == tr,
                        onClick = {
                            onUpdateConfig(config.copy(transition = tr))
                            onReplayIntro()
                        },
                        label = { Text(tr.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (selected != null) {
                Spacer(Modifier.height(8.dp))
                Text("Entrance · ${selected.name}", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BoardOpenAnimation.entries.forEach { open ->
                        FilterChip(
                            selected = selected.openAnimation == open,
                            onClick = {
                                onUpdateConfig(config.updateElement(selected.id) { it.withDualAnimation(open = open) })
                                onReplayIntro()
                            },
                            label = { Text(open.label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }

        // Section 2: Continuous Looping Animation
        BoardSectionCard(title = "2 · LOOPING ANIMATION", accentTitle = true) {
            Text(
                text = "Runs smoothly on loop in the background and on elements",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text("Background Motion", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BoardBgAnimation.entries.forEach { bgAnim ->
                    FilterChip(
                        selected = config.background.loopAnimation == bgAnim,
                        onClick = {
                            onUpdateConfig(
                                config.copy(
                                    background = config.background.copy(
                                        loopAnimation = bgAnim,
                                        glassEnabled = if (bgAnim == BoardBgAnimation.MOVING_BLURS) true else config.background.glassEnabled,
                                    ),
                                ),
                            )
                        },
                        label = { Text(bgAnim.label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("board_bg_anim_${bgAnim.name.lowercase()}"),
                    )
                }
            }

            if (selected != null) {
                Spacer(Modifier.height(8.dp))
                Text("Element Loop · ${selected.name}", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BoardLoopTextAnimation.entries.forEach { loop ->
                        FilterChip(
                            selected = selected.loopTextAnimation == loop,
                            onClick = { onUpdateConfig(config.updateElement(selected.id) { it.withDualAnimation(loop = loop) }) },
                            label = { Text(loop.label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("board_loop_anim_${loop.name.lowercase()}"),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Loop Speed (${String.format(Locale.US, "%.1f", config.background.motionSpeed)}×)",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Slider(
                value = config.background.motionSpeed,
                onValueChange = { sp -> onUpdateConfig(config.copy(background = config.background.copy(motionSpeed = sp))) },
                valueRange = 0.4f..2.2f,
            )

            if (selected != null && selected.loopTextAnimation == BoardLoopTextAnimation.MARQUEE) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                Spacer(Modifier.height(8.dp))
                Text("MARQUEE TICKER", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MarqueeDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = selected.marqueeDirection == dir,
                            onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(marqueeDirection = dir) }) },
                            label = { Text("Scroll ${dir.label}", maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Text(
                    "Scroll Duration (${selected.marqueeSpeedSec.roundToInt()}s — lower is faster)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = selected.marqueeSpeedSec,
                    onValueChange = { s -> onUpdateConfig(config.updateElement(selected.id) { it.copy(marqueeSpeedSec = s) }) },
                    valueRange = 4f..36f,
                )
                Text(
                    "Gap Between Loops (${(selected.marqueeGapPct * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Slider(
                    value = selected.marqueeGapPct,
                    onValueChange = { g -> onUpdateConfig(config.updateElement(selected.id) { it.copy(marqueeGapPct = g) }) },
                    valueRange = 0.08f..0.60f,
                )
            }
        }
    }
}

@Composable
internal fun BoardSectionCard(
    title: String,
    accentTitle: Boolean = false,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = if (accentTitle) cs.primary else cs.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun FineTuneHeader(
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    val cs = MaterialTheme.colorScheme
    Spacer(Modifier.height(6.dp))
    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.28f))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Fine-tune",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = if (expanded) "Collapse fine-tune controls" else "Expand fine-tune controls",
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
