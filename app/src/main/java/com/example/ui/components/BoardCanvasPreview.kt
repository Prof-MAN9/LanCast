package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BoardAlignment
import com.example.model.BoardBackgroundType
import com.example.model.BoardConfig
import com.example.model.BoardDisplayMode
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardShapeType
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun BoardCanvasPreview(
    config: BoardConfig,
    bgImageUrl: String?,
    onSelectElement: (String) -> Unit,
    onUpdateConfig: (BoardConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = parseBoardHex(config.theme.accentHex)
    val muted = parseBoardHex(config.theme.mutedHex)
    val density = LocalDensity.current

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val hasClock = config.showClockCorner ||
        config.timerMode != BoardTimerMode.NONE ||
        config.elements.any { it.visible && it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.CLOCK }
    LaunchedEffect(hasClock, config.timerMode) {
        if (hasClock) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    var localBgBmp by remember(bgImageUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(bgImageUrl) {
        localBgBmp = if (bgImageUrl.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching {
                URL(bgImageUrl).openStream().use { s -> BitmapFactory.decodeStream(s) }
            }.getOrNull()
        }
    }

    var snapGuideX by remember { mutableStateOf(false) }
    var snapGuideY by remember { mutableStateOf(false) }
    val latestConfig by rememberUpdatedState(config)

    val cornerClockStr = remember(nowMs / 1000L) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(config.aspectRatio.ratio)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, accent.copy(alpha = 0.48f), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (kotlin.math.abs(zoom - 1f) > 0.004f) {
                        val curCfg = latestConfig
                        val sel = curCfg.selectedElement() ?: return@detectTransformGestures
                        if (sel.locked) return@detectTransformGestures
                        val nextScale = (sel.scale * zoom).coerceIn(0.45f, 2.2f)
                        onUpdateConfig(curCfg.updateElement(sel.id) { it.copy(scale = nextScale) })
                    }
                }
            }
            .testTag("board_canvas_preview"),
    ) {
        val canvasW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val canvasH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val scale = canvasW / 1280f

        // 1. Rich Background Layer
        val bg = config.background
        val sCol = parseBoardHex(bg.startHex, parseBoardHex(config.theme.bgStartHex))
        val mCol = parseBoardHex(bg.midHex, sCol)
        val eCol = parseBoardHex(bg.endHex, parseBoardHex(config.theme.bgEndHex))

        when (bg.type) {
            BoardBackgroundType.SOLID -> {
                Box(Modifier.fillMaxSize().background(sCol))
            }
            BoardBackgroundType.LINEAR_GRADIENT -> {
                val rad = Math.toRadians(bg.angleDeg.toDouble())
                val dx = cos(rad).toFloat() * canvasW * 0.5f
                val dy = sin(rad).toFloat() * canvasH * 0.5f
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(sCol, mCol, eCol),
                                start = Offset(canvasW * 0.5f - dx, canvasH * 0.5f - dy),
                                end = Offset(canvasW * 0.5f + dx, canvasH * 0.5f + dy),
                            ),
                        ),
                )
            }
            BoardBackgroundType.IMAGE -> {
                Box(Modifier.fillMaxSize().background(eCol)) {
                    localBgBmp?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Board background",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = bg.imageScrimOpacity.coerceIn(0f, 0.9f))),
                    )
                }
            }
            BoardBackgroundType.RADIAL_GRADIENT -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(sCol, mCol, eCol),
                                center = Offset(canvasW * 0.5f, canvasH * 0.25f),
                                radius = canvasW * 0.8f,
                            ),
                        ),
                )
            }
        }

        // 2. Grain & LED Dot-Matrix Overlays
        if (bg.ledGridEnabled || bg.grainAmount > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (bg.ledGridEnabled) {
                    val step = 6.dp.toPx()
                    val dotColor = Color.White.copy(alpha = (bg.ledGridOpacity * 0.45f).coerceIn(0.04f, 0.45f))
                    var y = step * 0.5f
                    while (y < size.height) {
                        var x = step * 0.5f
                        while (x < size.width) {
                            drawCircle(dotColor, radius = 0.85.dp.toPx(), center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                if (bg.grainAmount > 0.02f) {
                    val rnd = Random(42)
                    val count = (bg.grainAmount * 360).roundToInt()
                    val alpha = (bg.grainAmount * 0.14f).coerceIn(0.02f, 0.16f)
                    repeat(count) {
                        drawRect(
                            color = if (rnd.nextBoolean()) Color.White.copy(alpha = alpha) else Color.Black.copy(alpha = alpha),
                            topLeft = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height),
                            size = Size(1.3.dp.toPx(), 1.3.dp.toPx()),
                        )
                    }
                }
            }
        }

        // 3. Snap-to-center guides during drag + TV Safe Margin overscan guide
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (config.displayMode == BoardDisplayMode.SAFE_MARGIN) {
                val mx = size.width * 0.05f
                val my = size.height * 0.05f
                drawRect(
                    color = accent.copy(alpha = 0.42f),
                    topLeft = Offset(mx, my),
                    size = Size(size.width - mx * 2f, size.height - my * 2f),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    ),
                )
            }
            if (snapGuideX) {
                drawLine(
                    color = Color(0xFF01E1A4).copy(alpha = 0.85f),
                    start = Offset(size.width * 0.5f, 0f),
                    end = Offset(size.width * 0.5f, size.height),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            if (snapGuideY) {
                drawLine(
                    color = Color(0xFF01E1A4).copy(alpha = 0.85f),
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // 4. Multi-Element Layers (interactive tap + drag + snap)
        val countdownRem = remember(config.timerMode, config.countdownDurationSec, config.targetTimeHour, config.targetTimeMinute, nowMs / 1000L) {
            when (config.timerMode) {
                BoardTimerMode.COUNTDOWN -> config.countdownDurationSec
                BoardTimerMode.COUNTDOWN_TO_TIME -> ((config.computeNextTargetEpochMs(nowMs) - nowMs) / 1000L).toInt().coerceAtLeast(0)
                else -> 0
            }
        }

        config.elements.forEach { el ->
            if (!el.visible) return@forEach
            if (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER && config.timerMode == BoardTimerMode.NONE) {
                return@forEach
            }
            if (el.kind == BoardElementKind.TEXT && el.text.isBlank()) return@forEach

            val selected = el.id == config.selectedElementId
            val boxW = with(density) { (el.widthPct * canvasW * el.scale).toDp() }.coerceAtLeast(36.dp)
            val centerX = el.xPct * canvasW
            val centerY = el.yPct * canvasH

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (centerX - with(density) { boxW.toPx() } * 0.5f).roundToInt(),
                            (centerY - 22.dp.toPx()).roundToInt(),
                        )
                    }
                    .then(
                        if (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.QR_CODE) {
                            Modifier
                        } else {
                            Modifier.width(boxW)
                        },
                    )
                    .then(
                        if (selected) {
                            Modifier.border(
                                1.dp,
                                accent.copy(alpha = 0.78f),
                                RoundedCornerShape(6.dp),
                            )
                        } else Modifier,
                    )
                    .clickable { onSelectElement(el.id) }
                    .pointerInput(el.id, el.locked) {
                        if (el.locked) return@pointerInput
                        detectDragGestures(
                            onDragStart = { onSelectElement(el.id) },
                            onDragEnd = {
                                snapGuideX = false
                                snapGuideY = false
                            },
                            onDragCancel = {
                                snapGuideX = false
                                snapGuideY = false
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            val curCfg = latestConfig
                            val curEl = curCfg.elementById(el.id) ?: return@detectDragGestures
                            var nx = (curEl.xPct + dragAmount.x / canvasW).coerceIn(0.06f, 0.94f)
                            var ny = (curEl.yPct + dragAmount.y / canvasH).coerceIn(0.06f, 0.94f)
                            val snapX = kotlin.math.abs(nx - 0.5f) < 0.025f
                            val snapY = kotlin.math.abs(ny - 0.5f) < 0.025f
                            if (snapX) nx = 0.5f
                            if (snapY) ny = 0.5f
                            snapGuideX = snapX
                            snapGuideY = snapY
                            onUpdateConfig(
                                curCfg.updateElement(el.id) { it.copy(xPct = nx, yPct = ny) },
                            )
                        }
                    }
                    .padding(horizontal = 3.dp, vertical = 2.dp),
                contentAlignment = when (el.alignment) {
                    BoardAlignment.LEFT -> Alignment.CenterStart
                    BoardAlignment.RIGHT -> Alignment.CenterEnd
                    BoardAlignment.CENTER -> Alignment.Center
                },
            ) {
                CanvasElementContent(
                    el = el,
                    config = config,
                    scale = scale,
                    nowMs = nowMs,
                    countdownRem = countdownRem,
                    accent = accent,
                    muted = muted,
                )
            }
        }

        // 5. Corner Clock, Display Mode Pill & Progress Bar
        if (config.showClockCorner && config.timerMode != BoardTimerMode.CLOCK) {
            Text(
                text = cornerClockStr,
                fontFamily = JetBrainsMono,
                fontSize = (24f * scale).coerceAtLeast(8f).sp,
                fontWeight = FontWeight.Bold,
                color = muted,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.45f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
        ) {
            Text(
                text = "${config.aspectRatio.label} · ${config.displayMode.label}",
                fontFamily = JetBrainsMono,
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        if (config.showProgressBar && config.timerMode.isCountdownLike) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .fillMaxHeight()
                        .background(accent),
                )
            }
        }
    }
}

@Composable
private fun CanvasElementContent(
    el: BoardElement,
    config: BoardConfig,
    scale: Float,
    nowMs: Long,
    countdownRem: Int,
    accent: Color,
    muted: Color,
) {
    val textAlign = when (el.alignment) {
        BoardAlignment.LEFT -> TextAlign.Start
        BoardAlignment.RIGHT -> TextAlign.End
        BoardAlignment.CENTER -> TextAlign.Center
    }
    val textCol = parseBoardHex(el.textColorHex, Color.White)

    when (el.kind) {
        BoardElementKind.SHAPE -> {
            val fill = parseBoardHex(el.fillColorHex, accent).copy(alpha = el.fillOpacity.coerceIn(0f, 1f))
            val border = parseBoardHex(el.borderColorHex, accent)
            val shape = when (el.shapeType) {
                BoardShapeType.PILL, BoardShapeType.DIVIDER -> CircleShape
                BoardShapeType.CIRCLE -> CircleShape
                BoardShapeType.ROUNDED_RECT -> RoundedCornerShape(10.dp)
            }
            val hDp = if (el.shapeType == BoardShapeType.DIVIDER) 4.dp else (el.heightPct * 180f * el.scale).dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hDp.coerceAtLeast(4.dp))
                    .clip(shape)
                    .background(fill)
                    .then(
                        if (el.borderWidthPx > 0f) {
                            Modifier.border((el.borderWidthPx * 0.45f).dp, border, shape)
                        } else Modifier,
                    ),
            )
        }

        BoardElementKind.WIDGET -> when (el.widgetKind) {
            BoardWidgetKind.QR_CODE -> {
                val side = (70f * el.scale).coerceIn(36f, 120f).dp
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    shadowElevation = 4.dp,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(6.dp),
                    ) {
                        if (el.qrSize > 0 && el.qrMatrix.isNotBlank()) {
                            Canvas(modifier = Modifier.size(side)) {
                                val cell = size.width / el.qrSize
                                val dark = Color(0xFF042720)
                                for (y in 0 until el.qrSize) {
                                    for (x in 0 until el.qrSize) {
                                        if (el.qrMatrix.getOrNull(y * el.qrSize + x) == '1') {
                                            drawRect(
                                                color = dark,
                                                topLeft = Offset(x * cell, y * cell),
                                                size = Size(cell + 0.5f, cell + 0.5f),
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.size(side).background(Color(0xFFE2E8F0)), contentAlignment = Alignment.Center) {
                                Text("QR", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Color.DarkGray)
                            }
                        }
                        if (el.text.isNotBlank()) {
                            Text(
                                text = el.text,
                                fontFamily = JetBrainsMono,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF043730),
                                maxLines = 1,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
            BoardWidgetKind.CLOCK -> {
                val fmt = if (el.use24Hour) {
                    if (el.showSeconds) "HH:mm:ss" else "HH:mm"
                } else {
                    if (el.showSeconds) "h:mm:ss a" else "h:mm a"
                }
                val timeStr = SimpleDateFormat(fmt, Locale.getDefault()).format(Date(nowMs))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = timeStr,
                        fontFamily = resolveBoardFontFamily(el.fontFamily),
                        fontWeight = resolveBoardFontWeight(el.fontWeight),
                        fontSize = (el.fontSizeSp * scale * el.scale).coerceIn(12f, 44f).sp,
                        color = textCol,
                        textAlign = textAlign,
                        maxLines = 1,
                    )
                    if (el.showDate) {
                        Text(
                            text = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs)).uppercase(Locale.US),
                            fontFamily = JetBrainsMono,
                            fontSize = (18f * scale * el.scale).coerceIn(7f, 14f).sp,
                            fontWeight = FontWeight.Bold,
                            color = muted,
                            maxLines = 1,
                        )
                    }
                }
            }
            BoardWidgetKind.TIMER -> {
                val timerAccent = if (config.timerWarnings && config.timerMode.isCountdownLike) {
                    when {
                        countdownRem <= 15 -> Color(0xFFFF3B30)
                        countdownRem <= 60 -> Color(0xFFFACC15)
                        else -> textCol
                    }
                } else textCol
                val timerStr = computeTimerDisplayText(config, nowMs)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = timerStr,
                        fontFamily = resolveBoardFontFamily(el.fontFamily),
                        fontWeight = resolveBoardFontWeight(el.fontWeight),
                        fontSize = (el.fontSizeSp * scale * el.scale).coerceIn(14f, 46f).sp,
                        color = timerAccent,
                        textAlign = textAlign,
                        maxLines = 1,
                    )
                    if (config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME) {
                        Text(
                            text = "UNTIL ${config.formattedTargetTime(nowMs).uppercase(Locale.US)}",
                            fontFamily = JetBrainsMono,
                            fontSize = (16f * scale).coerceAtLeast(7f).sp,
                            fontWeight = FontWeight.Bold,
                            color = muted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        BoardElementKind.TEXT -> {
            val pillShape = if (el.pillRadiusDp >= 80f) CircleShape else RoundedCornerShape((el.pillRadiusDp * 0.45f).dp)
            var autoFitFactor by remember(el.id, el.text, el.fontSizeSp, el.widthPct, el.scale, el.autoFit) {
                androidx.compose.runtime.mutableFloatStateOf(1f)
            }
            val effectiveRatio = if (el.autoFit) autoFitFactor else 1f
            val baseFontSp = (el.fontSizeSp * scale * el.scale * effectiveRatio).coerceIn(6f, 44f)
            val fontSp = baseFontSp.sp
            val shadowObj = if (el.shadowEnabled) {
                Shadow(
                    color = parseBoardHex(el.shadowColorHex, Color.Black).copy(alpha = 0.72f),
                    offset = Offset(0f, 3f),
                    blurRadius = (el.shadowBlurPx * 0.4f).coerceAtLeast(2f),
                )
            } else null

            val baseStyle = TextStyle(
                fontFamily = resolveBoardFontFamily(el.fontFamily),
                fontWeight = resolveBoardFontWeight(el.fontWeight),
                fontSize = fontSp,
                letterSpacing = (el.fontSizeSp * scale * el.scale * effectiveRatio * el.letterSpacingEm).sp,
                lineHeight = fontSp * el.lineHeightMult.coerceIn(0.9f, 2.0f),
                color = textCol,
                textAlign = textAlign,
                shadow = shadowObj,
            )

            Box(
                modifier = if (el.pillEnabled) {
                    Modifier
                        .clip(pillShape)
                        .background(parseBoardHex(el.pillColorHex, accent).copy(alpha = el.pillOpacity.coerceIn(0f, 1f)))
                        .border(0.75.dp, parseBoardHex(el.pillColorHex, accent).copy(alpha = 0.45f), pillShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                } else Modifier,
            ) {
                if (el.outlineEnabled) {
                    Text(
                        text = el.text,
                        style = baseStyle.copy(
                            color = parseBoardHex(el.outlineColorHex, Color(0xFF02100D)),
                            shadow = null,
                            drawStyle = Stroke(
                                width = (el.outlineWidthPx * 1.15f * scale * 2f).coerceIn(1.5f, 6f),
                                join = StrokeJoin.Round,
                            ),
                        ),
                        maxLines = if (el.autoFit) 6 else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = el.text,
                    style = baseStyle,
                    maxLines = if (el.autoFit) 6 else 4,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (el.autoFit && (result.hasVisualOverflow || result.lineCount > 3) && autoFitFactor > 0.45f) {
                            autoFitFactor = (autoFitFactor * 0.86f).coerceAtLeast(0.45f)
                        }
                    },
                )
            }
        }
    }
}
