package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.model.MarqueeDirection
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
    slideQueue: List<BoardPreset>,
    activeSlideIndex: Int,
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
    onAddSlide: (String, BoardConfig) -> Unit,
    onRemoveSlide: (String) -> Unit,
    onMoveSlide: (Int, Int) -> Unit,
    onPlaySlideAt: (Int) -> Unit,
    onExportPng: () -> Unit,
    onExportHtml: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    // ScrollableTabRow guarantees zero text truncation on even the narrowest phone screen!
    ScrollableTabRow(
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
        BoardEditorTab.PRESETS -> BoardPresetsAndQueueTab(
            config = config,
            builtInPresets = builtInPresets,
            customPresets = customPresets,
            slideQueue = slideQueue,
            activeSlideIndex = activeSlideIndex,
            onLoadConfig = {
                onUpdateConfig(it)
                onReplayIntro()
            },
            onSavePreset = onSavePreset,
            onDuplicatePreset = onDuplicatePreset,
            onDeletePreset = onDeletePreset,
            onCastConfig = onCastConfig,
            onAddSlide = onAddSlide,
            onRemoveSlide = onRemoveSlide,
            onMoveSlide = onMoveSlide,
            onPlaySlideAt = onPlaySlideAt,
            onExportPng = onExportPng,
            onExportHtml = onExportHtml,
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

@Composable
private fun BoardTextTab(
    config: BoardConfig,
    onUpdateConfig: (BoardConfig) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()

    if (selected != null && selected.kind == BoardElementKind.TEXT && selected.id !in setOf("title", "body", "badge", "footer")) {
        OutlinedTextField(
            value = selected.text,
            onValueChange = { txt -> onUpdateConfig(config.updateElement(selected.id) { it.copy(text = txt) }) },
            label = { Text("Selected: ${selected.name}") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("board_selected_text_input"),
        )
        Spacer(Modifier.height(10.dp))
    } else {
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
            placeholder = { Text("Type what you want displayed on the big screen…") },
            minLines = 2,
            maxLines = 4,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("cast_board_body_input"),
        )
        Spacer(Modifier.height(8.dp))
        // Stacked full-width Badge & Footer fields so labels never clip on phone screens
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
                            yPct = 0.23f,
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
            placeholder = { Text("e.g. LanCast Display") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("board_footer_input"),
        )
    }

    if (selected != null && (selected.kind == BoardElementKind.TEXT || selected.kind == BoardElementKind.WIDGET)) {
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        Spacer(Modifier.height(10.dp))
        Text("TYPOGRAPHY · ${selected.name.uppercase()}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            BoardAlignment.entries.forEach { al ->
                FilterChip(
                    selected = selected.alignment == al,
                    onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(alignment = al) }) },
                    label = { Text(al.label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoardFontWeight.entries.forEach { wt ->
                FilterChip(
                    selected = selected.fontWeight == wt,
                    onClick = { onUpdateConfig(config.updateElement(selected.id) { it.copy(fontWeight = wt) }) },
                    label = { Text(wt.label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Font Size (${selected.fontSizeSp.roundToInt()} pt)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = selected.fontSizeSp,
            onValueChange = { sz -> onUpdateConfig(config.updateElement(selected.id) { it.copy(fontSizeSp = sz) }) },
            valueRange = 14f..120f,
        )
        Text("Letter Spacing (${String.format("%.2f", selected.letterSpacingEm)} em)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = selected.letterSpacingEm,
            onValueChange = { ls -> onUpdateConfig(config.updateElement(selected.id) { it.copy(letterSpacingEm = ls) }) },
            valueRange = -0.06f..0.30f,
        )
        Text("Line Height (${String.format("%.2f", selected.lineHeightMult)}×)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = selected.lineHeightMult,
            onValueChange = { lh -> onUpdateConfig(config.updateElement(selected.id) { it.copy(lineHeightMult = lh) }) },
            valueRange = 0.9f..1.85f,
        )
        BoardToggleRow(
            title = "Auto-fit to box",
            subtitle = "Shrink oversized lines automatically so text never clips on TV",
            checked = selected.autoFit,
            onCheckedChange = { af -> onUpdateConfig(config.updateElement(selected.id) { it.copy(autoFit = af) }) },
        )
    }
}

@Composable
private fun BoardStyleTab(
    config: BoardConfig,
    onUpdateConfig: (BoardConfig) -> Unit,
    onPickBackgroundImage: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()

    Text("CANVAS & SAFE MARGIN", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoardAspectRatio.entries.forEach { ar ->
            FilterChip(
                selected = config.aspectRatio == ar,
                onClick = { onUpdateConfig(config.copy(aspectRatio = ar)) },
                label = { Text(ar.label, maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        BoardDisplayMode.entries.forEach { dm ->
            FilterChip(
                selected = config.displayMode == dm,
                onClick = { onUpdateConfig(config.copy(displayMode = dm)) },
                label = { Text(dm.label, maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        OutlinedButton(
            onClick = { onUpdateConfig(config.withInvertedColors()) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("board_invert_colors_button"),
        ) { Text(if (config.invertedColors) "Dark Mode" else "Invert Colors", maxLines = 1) }
    }

    Spacer(Modifier.height(10.dp))
    Text("CLASSIC COLOR PALETTE", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    .border(if (sel) 2.5.dp else 1.dp, if (sel) accent else accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { onUpdateConfig(config.applyTheme(theme)) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("board_theme_${theme.name.lowercase()}"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                        if (sel) Icon(Icons.Filled.Check, contentDescription = null, tint = bg2, modifier = Modifier.size(10.dp))
                    }
                    Text(theme.label, color = parseBoardHex(theme.textHex), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    Text("BACKGROUND MODE & OVERLAYS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        OutlinedButton(onClick = onPickBackgroundImage, modifier = Modifier.heightIn(min = 48.dp).testTag("board_pick_bg_image_button")) {
            Text(if (config.background.imagePath.isBlank()) "Pick Image" else "Change Image", maxLines = 1)
        }
    }

    if (config.background.type == BoardBackgroundType.IMAGE) {
        Text("Background Dimming (${(config.background.imageScrimOpacity * 100).roundToInt()}%)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = config.background.imageScrimOpacity,
            onValueChange = { s -> onUpdateConfig(config.copy(background = config.background.copy(imageScrimOpacity = s))) },
            valueRange = 0f..0.85f,
        )
    }

    BoardToggleRow(
        title = "Frosted glass surfaces",
        subtitle = "Soft blur & translucent highlight on cards and pills",
        checked = config.background.glassEnabled,
        onCheckedChange = { onUpdateConfig(config.copy(background = config.background.copy(glassEnabled = it))) },
    )
    Spacer(Modifier.height(4.dp))
    Text("Subtle Film Grain (${(config.background.grainAmount * 100).roundToInt()}%)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    Slider(
        value = config.background.grainAmount,
        onValueChange = { g -> onUpdateConfig(config.copy(background = config.background.copy(grainAmount = g))) },
        valueRange = 0f..1f,
    )
    BoardToggleRow(
        title = "LED dot-matrix grid",
        subtitle = "Subtle pixel texture behind headlines",
        checked = config.background.ledGridEnabled,
        onCheckedChange = { onUpdateConfig(config.copy(background = config.background.copy(ledGridEnabled = it))) },
    )
    Spacer(Modifier.height(4.dp))
    BoardToggleRow(
        title = "OLED burn-in guard",
        subtitle = "Gently shifts static layers every minute on the TV",
        checked = config.burnInGuard,
        onCheckedChange = { onUpdateConfig(config.copy(burnInGuard = it)) },
        testTag = "board_burnin_guard_switch",
    )

    if (selected != null) {
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        Spacer(Modifier.height(10.dp))
        Text("LAYER STYLE · ${selected.name.uppercase()}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        val swatches = listOf("#ECFFF9", "#FFFFFF", "#01E1A4", "#38BDF8", "#FACC15", "#FF8A4C", "#FF2D55", "#051612")
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            swatches.forEach { hex ->
                val active = selected.textColorHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(parseBoardHex(hex))
                        .border(if (active) 3.dp else 1.dp, if (active) cs.primary else Color.White.copy(alpha = 0.35f), CircleShape)
                        .clickable {
                            onUpdateConfig(config.updateElement(selected.id) { it.copy(textColorHex = hex, fillColorHex = hex) })
                        },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Scale (${String.format("%.2f", selected.scale)}×)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = selected.scale,
            onValueChange = { sc -> onUpdateConfig(config.updateElement(selected.id) { it.copy(scale = sc) }) },
            valueRange = 0.5f..2.0f,
        )
        Text("Box Width (${(selected.widthPct * 100).roundToInt()}%)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Slider(
            value = selected.widthPct,
            onValueChange = { wp -> onUpdateConfig(config.updateElement(selected.id) { it.copy(widthPct = wp) }) },
            valueRange = 0.16f..0.96f,
        )
        BoardToggleRow(
            title = "Text outline / stroke",
            subtitle = "High-contrast border for bright photos & LED walls",
            checked = selected.outlineEnabled,
            onCheckedChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(outlineEnabled = v) }) },
        )
        BoardToggleRow(
            title = "Drop shadow / glow",
            subtitle = "Soft separation from background",
            checked = selected.shadowEnabled,
            onCheckedChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(shadowEnabled = v) }) },
        )
        BoardToggleRow(
            title = "Backdrop pill / box",
            subtitle = "Translucent badge card behind this element",
            checked = selected.pillEnabled,
            onCheckedChange = { v -> onUpdateConfig(config.updateElement(selected.id) { it.copy(pillEnabled = v) }) },
        )
    }
}

@Composable
private fun BoardMotionTab(
    config: BoardConfig,
    onUpdateConfig: (BoardConfig) -> Unit,
    onReplayIntro: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val selected = config.selectedElement()

    // Section 1: Opening / Entrance Animation
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "1 · OPENING ANIMATION",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Plays once when the board opens or switches slides",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text("Screen Transition", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Text(
                    text = "Entrance · ${selected.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }

    Spacer(Modifier.height(12.dp))

    // Section 2: Continuous Looping Background & Text Animation
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "2 · LOOPING ANIMATION",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Runs smoothly on loop in the background and on text",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text("Background Motion", style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Text(
                    text = "Text / Element Loop · ${selected.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                text = "Loop Speed (${String.format("%.1f", config.background.motionSpeed)}×)",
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
                Text("MARQUEE TICKER SETTINGS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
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
                Text("Scroll Duration (${selected.marqueeSpeedSec.roundToInt()}s — lower is faster)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Slider(
                    value = selected.marqueeSpeedSec,
                    onValueChange = { s -> onUpdateConfig(config.updateElement(selected.id) { it.copy(marqueeSpeedSec = s) }) },
                    valueRange = 4f..36f,
                )
                Text("Gap Between Loops (${(selected.marqueeGapPct * 100).roundToInt()}%)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Slider(
                    value = selected.marqueeGapPct,
                    onValueChange = { g -> onUpdateConfig(config.updateElement(selected.id) { it.copy(marqueeGapPct = g) }) },
                    valueRange = 0.08f..0.60f,
                )
            }
        }
    }
}
