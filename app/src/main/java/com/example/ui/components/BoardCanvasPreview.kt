package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BoardAddonKind
import com.example.model.BoardAlignment
import com.example.model.BoardBackgroundType
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardDisplayMode
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardEmbedHelper
import com.example.model.BoardLayout
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
import com.example.model.BoardScheduleHelper
import com.example.model.BoardScheduleState
import com.example.model.BoardShapeType
import com.example.model.BoardTheme
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.model.BoardWifiQr
import com.example.model.hasPhoto
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PlusJakartaSansFont
import com.example.ui.theme.SpaceGrotesk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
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
    replayTrigger: Int = 0,
) {
    val cs = MaterialTheme.colorScheme
    val accent = parseBoardHex(config.theme.accentHex)
    val secondaryAccent = parseBoardHex(config.theme.secondaryAccentHex, accent)
    val muted = parseBoardHex(config.theme.mutedHex)
    val isLightBg = (config.theme == com.example.model.BoardTheme.MINIMAL_LIGHT && !config.invertedColors) || config.invertedColors
    val density = LocalDensity.current

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val hasClock = config.showClockCorner ||
        config.addonKind == BoardAddonKind.CLOCK ||
        config.layout == BoardLayout.SCHEDULE_TWO_LEVEL ||
        config.layout == BoardLayout.DND_MESSAGE ||
        config.timerMode != BoardTimerMode.NONE ||
        config.elements.any { it.visible && it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.CLOCK }
    LaunchedEffect(hasClock, config.timerMode, config.layout) {
        if (hasClock) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val isStructLayout = config.layout != BoardLayout.CUSTOM
    val hasAnyLoopAnim = config.background.loopAnimation != BoardBgAnimation.NONE ||
        (!isStructLayout && false) ||
        config.elements.any { it.visible && it.loopTextAnimation != BoardLoopTextAnimation.NONE }
    val motionPhase: Float = if (hasAnyLoopAnim) {
        val infinite = rememberInfiniteTransition(label = "boardMotion")
        val speed = config.background.motionSpeed.coerceIn(0.4f, 2.2f)
        val durationMs = (12000f / speed).roundToInt().coerceIn(4500, 30000)
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "boardPhase",
        )
        p
    } else 0f

    val openProgress = remember { Animatable(1f) }
    LaunchedEffect(replayTrigger) {
        if (replayTrigger > 0) {
            openProgress.snapTo(0f)
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            )
        }
    }
    val openP = openProgress.value

    val bgDataUri = config.background.imageDataUri
    var localBgBmp by remember(bgImageUrl, bgDataUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(bgImageUrl, bgDataUri) {
        localBgBmp = withContext(Dispatchers.IO) {
            if (bgDataUri.startsWith("data:image", ignoreCase = true) && bgDataUri.contains(",")) {
                runCatching {
                    val rawB64 = bgDataUri.substringAfter(",")
                    val bytes = Base64.decode(rawB64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            } else if (!bgImageUrl.isNullOrBlank()) {
                runCatching {
                    URL(bgImageUrl).openStream().use { s -> BitmapFactory.decodeStream(s) }
                }.getOrNull()
            } else {
                null
            }
        }
    }

    var snapGuideX by remember { mutableStateOf(false) }
    var snapGuideY by remember { mutableStateOf(false) }
    val latestConfig by rememberUpdatedState(config)

    val cornerClockStr = remember(nowMs / 1000L, config.use24Hour) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        BoardConfig.formatClockParts(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), config.use24Hour)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(config.aspectRatio.ratio)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, accent.copy(alpha = 0.52f), RoundedCornerShape(16.dp))
            .pointerInput(isStructLayout) {
                if (isStructLayout) return@pointerInput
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
        val boardZoom = config.zoomScale.coerceIn(0.5f, 2.5f)

        // 1. Classic Rich Background Layer
        val bg = config.background
        val sCol = parseBoardHex(bg.startHex, parseBoardHex(config.theme.bgStartHex))
        val mCol = parseBoardHex(bg.midHex, sCol)
        val eCol = parseBoardHex(bg.endHex, parseBoardHex(config.theme.bgEndHex))
        val usesSplitPhoto = isStructLayout &&
            localBgBmp != null &&
            (config.layout == BoardLayout.WELCOME_SPLIT || config.addonKind == BoardAddonKind.PHOTO)

        when {
            bg.type == BoardBackgroundType.SOLID -> {
                Box(Modifier.fillMaxSize().background(sCol))
            }
            bg.type == BoardBackgroundType.LINEAR_GRADIENT -> {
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
            bg.type == BoardBackgroundType.IMAGE && !usesSplitPhoto -> {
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
            else -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(sCol, mCol, eCol),
                                center = Offset(canvasW * 0.5f, canvasH * 0.24f),
                                radius = canvasW * 0.85f,
                            ),
                        ),
                )
            }
        }

        // 2. Looping Background Animation Layer (Type 2A)
        if (bg.loopAnimation != BoardBgAnimation.NONE) {
            BoardBgAnimationCanvas(
                animation = bg.loopAnimation,
                phase = motionPhase,
                accent = accent,
                secondaryAccent = secondaryAccent,
                muted = muted,
                isLightTheme = isLightBg,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 3. Grain & High-Contrast LED Grid / Dot-Matrix Overlays
        if (bg.ledGridEnabled || bg.loopAnimation == BoardBgAnimation.GRID_DRIFT || bg.grainAmount > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (bg.ledGridEnabled || bg.loopAnimation == BoardBgAnimation.GRID_DRIFT) {
                    val step = 12.dp.toPx()
                    val drift = if (bg.loopAnimation == BoardBgAnimation.GRID_DRIFT) (motionPhase * 4f % 1f) * step else 0f
                    val lineCol = accent.copy(alpha = if (isLightBg) 0.24f else 0.22f)
                    val dotCol = accent.copy(alpha = if (isLightBg) 0.62f else 0.56f)
                    var gx = -step + drift
                    while (gx < size.width + step) {
                        drawLine(
                            color = lineCol,
                            start = Offset(gx, 0f),
                            end = Offset(gx, size.height),
                            strokeWidth = 0.75.dp.toPx(),
                        )
                        gx += step
                    }
                    var gy = -step + drift
                    while (gy < size.height + step) {
                        drawLine(
                            color = lineCol,
                            start = Offset(0f, gy),
                            end = Offset(size.width, gy),
                            strokeWidth = 0.75.dp.toPx(),
                        )
                        var ix = -step + drift
                        while (ix < size.width + step) {
                            drawCircle(dotCol, radius = 1.25.dp.toPx(), center = Offset(ix, gy))
                            ix += step
                        }
                        gy += step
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

        // 4. Snap-to-center guides during drag + TV Safe Margin overscan guide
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
                    color = cs.primary.copy(alpha = 0.9f),
                    start = Offset(size.width * 0.5f, 0f),
                    end = Offset(size.width * 0.5f, size.height),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            if (snapGuideY) {
                drawLine(
                    color = cs.primary.copy(alpha = 0.9f),
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // 5. Multi-Element Layers (true centered positioning matching TV receiver + zoom!)
        val countdownRem = remember(config.timerMode, config.countdownDurationSec, config.targetTimeHour, config.targetTimeMinute, nowMs / 1000L) {
            when (config.timerMode) {
                BoardTimerMode.COUNTDOWN -> config.countdownDurationSec
                BoardTimerMode.COUNTDOWN_TO_TIME -> ((config.computeNextTargetEpochMs(nowMs) - nowMs) / 1000L).toInt().coerceAtLeast(0)
                else -> 0
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = boardZoom
                    scaleY = boardZoom
                },
        ) {
            if (isStructLayout) {
                StructuredBoardCanvasPreview(
                    config = config,
                    canvasW = canvasW,
                    canvasH = canvasH,
                    scale = scale,
                    nowMs = nowMs,
                    countdownRem = countdownRem,
                    accent = accent,
                    muted = muted,
                    isLightBg = isLightBg,
                    localBgBmp = localBgBmp,
                    cornerClockStr = cornerClockStr,
                )
            } else {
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
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    val px = (centerX - placeable.width * 0.5f).roundToInt()
                                    val py = (centerY - placeable.height * 0.5f).roundToInt()
                                    placeable.placeRelative(px, py)
                                }
                            }
                            .then(
                                if (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.QR_CODE) {
                                    Modifier
                                } else {
                                    Modifier.width(boxW)
                                },
                            )
                            .graphicsLayer {
                                if (openP < 0.999f) {
                                    applyPreviewOpenTransform(el.openAnimation, openP, density.density)
                                }
                                applyPreviewLoopTransform(el.loopTextAnimation, motionPhase, accent)
                            }
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        1.dp,
                                        accent.copy(alpha = 0.80f),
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
                            motionPhase = motionPhase,
                            openProgress = openP,
                        )
                    }
                }
            }
        }

        // 6. Corner Clock, Display Mode Pill & Progress Bar
        if (!isStructLayout && config.showClockCorner && config.timerMode != BoardTimerMode.CLOCK) {
            Text(
                text = cornerClockStr,
                style = TextStyle(
                    fontFamily = JetBrainsMono,
                    fontSize = with(density) { (28f * scale).coerceAtLeast(6f).toSp() },
                    fontWeight = FontWeight.Bold,
                    color = muted,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        horizontal = with(density) { (36f * scale).toDp() },
                        vertical = with(density) { (28f * scale).toDp() },
                    ),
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
            val totalSec = config.countdownDurationSec.coerceAtLeast(1)
            val progressFraction = if (config.timerRunning && config.timerEndEpochMs > 0L) {
                val remMs = (config.timerEndEpochMs - nowMs).coerceAtLeast(0L)
                (remMs.toFloat() / (totalSec * 1000f)).coerceIn(0f, 1f)
            } else if (config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME) {
                val remSec = countdownRem.coerceAtLeast(0)
                (remSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .fillMaxHeight()
                        .background(accent),
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.GraphicsLayerScope.applyPreviewOpenTransform(
    open: BoardOpenAnimation,
    progress: Float,
    densityPx: Float,
) {
    val p = progress.coerceIn(0f, 1f)
    when (open) {
        BoardOpenAnimation.NONE, BoardOpenAnimation.TYPEWRITER -> Unit
        BoardOpenAnimation.FADE_IN -> alpha *= p
        BoardOpenAnimation.SLIDE_UP -> {
            alpha *= p
            translationY += (1f - p) * 26f
        }
        BoardOpenAnimation.ZOOM_IN -> {
            val s = 0.78f + 0.22f * p
            alpha *= p
            scaleX *= s
            scaleY *= s
        }
        BoardOpenAnimation.POP_BOUNCE -> {
            val bounce = if (p < 0.6f) {
                0.62f + (p / 0.6f) * 0.48f
            } else {
                1.10f - ((p - 0.6f) / 0.4f) * 0.10f
            }
            alpha *= (p * 1.4f).coerceAtMost(1f)
            scaleX *= bounce
            scaleY *= bounce
            translationY += (1f - p) * 14f
        }
        BoardOpenAnimation.WIPE_REVEAL -> {
            alpha *= p
            translationX -= (1f - p) * 22f
        }
        BoardOpenAnimation.FLIP_IN -> {
            alpha *= p
            rotationX = (1f - p) * 68f
            cameraDistance = 12f * densityPx
        }
    }
}

private fun androidx.compose.ui.graphics.GraphicsLayerScope.applyPreviewLoopTransform(
    loop: BoardLoopTextAnimation,
    phase: Float,
    @Suppress("UNUSED_PARAMETER") accent: Color,
) {
    val rad = phase * 2f * PI.toFloat()
    when (loop) {
        BoardLoopTextAnimation.FLOAT -> {
            translationY += sin(rad * 2f) * 5f
        }
        BoardLoopTextAnimation.PULSE_GLOW -> {
            val s = 1f + sin(rad * 3f) * 0.025f
            scaleX *= s
            scaleY *= s
            alpha *= 0.90f + (sin(rad * 3f) * 0.5f + 0.5f) * 0.10f
        }
        BoardLoopTextAnimation.SHIMMER -> {
            alpha *= 0.84f + (sin(rad * 3f) * 0.5f + 0.5f) * 0.16f
        }
        BoardLoopTextAnimation.JIGGLE -> {
            val w = sin(rad * 6f)
            rotationZ = w * 3.2f
            translationY -= kotlin.math.abs(w) * 4.5f
        }
        BoardLoopTextAnimation.MARQUEE -> {
            translationX += (0.5f - ((phase * 2f) % 1f)) * 42f
        }
        BoardLoopTextAnimation.RAINBOW -> {
            alpha *= 0.98f
        }
        BoardLoopTextAnimation.NONE -> Unit
    }
}

@Composable
internal fun BoardBgAnimationCanvas(
    animation: BoardBgAnimation,
    phase: Float,
    accent: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    secondaryAccent: Color = accent,
    isLightTheme: Boolean = false,
) {
    val rad = phase * 2f * PI.toFloat()
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (animation) {
            BoardBgAnimation.MOVING_BLURS -> {
                val a1 = if (isLightTheme) 0.44f else 0.58f
                val a2 = if (isLightTheme) 0.38f else 0.52f
                val a3 = if (isLightTheme) 0.30f else 0.42f
                val b1 = Offset(w * (0.20f + 0.15f * cos(rad)), h * (0.22f + 0.13f * sin(rad)))
                val b2 = Offset(w * (0.80f + 0.14f * sin(rad)), h * (0.68f + 0.14f * cos(rad)))
                val b3 = Offset(w * (0.48f + 0.12f * sin(rad + 2.1f)), h * (0.82f - 0.18f * cos(rad + 1.4f)))
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = a1), Color.Transparent), center = b1, radius = w * 0.48f),
                    radius = w * 0.48f,
                    center = b1,
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(secondaryAccent.copy(alpha = a2), Color.Transparent), center = b2, radius = w * 0.44f),
                    radius = w * 0.44f,
                    center = b2,
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(muted.copy(alpha = a3), Color.Transparent), center = b3, radius = w * 0.38f),
                    radius = w * 0.38f,
                    center = b3,
                )
            }
            BoardBgAnimation.M3_SHAPES -> {
                val fillA = accent.copy(alpha = if (isLightTheme) 0.32f else 0.38f)
                val fillB = secondaryAccent.copy(alpha = if (isLightTheme) 0.28f else 0.34f)
                val strokeA = accent.copy(alpha = if (isLightTheme) 0.85f else 0.82f)
                val strokeB = secondaryAccent.copy(alpha = if (isLightTheme) 0.82f else 0.78f)
                val strokeW = 1.6.dp.toPx()

                // 1. Pill capsule top-left
                val p1 = Offset(w * 0.14f + sin(rad) * w * 0.03f, h * 0.20f + cos(rad) * h * 0.04f)
                rotate(degrees = -18f + sin(rad) * 14f, pivot = p1) {
                    drawRoundRect(
                        color = fillA,
                        topLeft = Offset(p1.x - w * 0.11f, p1.y - h * 0.08f),
                        size = Size(w * 0.22f, h * 0.16f),
                        cornerRadius = CornerRadius(h * 0.08f, h * 0.08f),
                    )
                    drawRoundRect(
                        color = strokeA,
                        topLeft = Offset(p1.x - w * 0.11f, p1.y - h * 0.08f),
                        size = Size(w * 0.22f, h * 0.16f),
                        cornerRadius = CornerRadius(h * 0.08f, h * 0.08f),
                        style = Stroke(width = strokeW),
                    )
                }
                // 2. Soft squircle top-right
                val p2 = Offset(w * 0.84f - cos(rad) * w * 0.03f, h * 0.25f + sin(rad) * h * 0.04f)
                rotate(degrees = 20f - cos(rad) * 16f, pivot = p2) {
                    drawRoundRect(
                        color = fillB,
                        topLeft = Offset(p2.x - w * 0.085f, p2.y - w * 0.085f),
                        size = Size(w * 0.17f, w * 0.17f),
                        cornerRadius = CornerRadius(w * 0.055f, w * 0.055f),
                    )
                    drawRoundRect(
                        color = strokeB,
                        topLeft = Offset(p2.x - w * 0.085f, p2.y - w * 0.085f),
                        size = Size(w * 0.17f, w * 0.17f),
                        cornerRadius = CornerRadius(w * 0.055f, w * 0.055f),
                        style = Stroke(width = strokeW),
                    )
                }
                // 3. Ringed circle bottom-right
                val c3 = Offset(w * 0.80f + sin(rad * 1.5f) * 8f, h * 0.78f)
                val r3 = w * 0.105f * (1f + 0.06f * sin(rad * 2f))
                drawCircle(color = fillA, radius = r3, center = c3)
                drawCircle(color = strokeA, radius = r3, center = c3, style = Stroke(width = strokeW))
                // 4. Diamond rounded square bottom-left
                val p3 = Offset(w * 0.15f, h * 0.74f - sin(rad) * h * 0.04f)
                rotate(degrees = 38f + phase * 180f, pivot = p3) {
                    drawRoundRect(
                        color = fillB,
                        topLeft = Offset(p3.x - w * 0.07f, p3.y - w * 0.07f),
                        size = Size(w * 0.14f, w * 0.14f),
                        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
                    )
                    drawRoundRect(
                        color = strokeB,
                        topLeft = Offset(p3.x - w * 0.07f, p3.y - w * 0.07f),
                        size = Size(w * 0.14f, w * 0.14f),
                        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
                        style = Stroke(width = strokeW),
                    )
                }
                // 5. Small top-center pill node
                val p4 = Offset(w * (0.50f + 0.04f * cos(rad * 2f)), h * 0.10f)
                drawCircle(color = fillB, radius = w * 0.042f, center = p4)
                drawCircle(color = strokeB, radius = w * 0.042f, center = p4, style = Stroke(width = strokeW * 0.85f))
            }
            BoardBgAnimation.BOKEH_GLOW -> {
                val pts = listOf(
                    Triple(0.14f, 0.22f, 0.095f),
                    Triple(0.28f, 0.72f, 0.065f),
                    Triple(0.74f, 0.28f, 0.105f),
                    Triple(0.84f, 0.68f, 0.075f),
                    Triple(0.50f, 0.16f, 0.055f),
                    Triple(0.48f, 0.80f, 0.085f),
                )
                pts.forEachIndexed { idx, (px, py, rPct) ->
                    val yOff = sin(rad * 2f + idx * 1.1f) * h * 0.06f
                    val col = if (idx % 2 == 0) accent else secondaryAccent
                    val a = 0.44f + (sin(rad * 2f + idx) * 0.5f + 0.5f) * 0.30f
                    val c = Offset(w * px, h * py + yOff)
                    val r = w * rPct
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(col.copy(alpha = a), col.copy(alpha = a * 0.45f), Color.Transparent),
                            center = c,
                            radius = r,
                        ),
                        radius = r,
                        center = c,
                    )
                    drawCircle(
                        color = col.copy(alpha = (a * 0.85f).coerceIn(0.35f, 0.82f)),
                        radius = r * 0.88f,
                        center = c,
                        style = Stroke(width = 1.25.dp.toPx()),
                    )
                }
            }
            BoardBgAnimation.PULSE_WAVE -> {
                val center = Offset(w * 0.5f, h * 0.44f)
                val corePulse = 0.26f + 0.12f * (sin(rad * 2f) * 0.5f + 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = corePulse),
                            secondaryAccent.copy(alpha = corePulse * 0.45f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = w * 0.42f,
                    ),
                    radius = w * 0.42f,
                    center = center,
                )
                listOf(0f, 0.25f, 0.50f, 0.75f).forEachIndexed { idx, off ->
                    val t = (phase * 2f + off) % 1f
                    val r = w * (0.12f + t * 0.68f)
                    val alpha = ((1f - t) * 0.82f).coerceIn(0.06f, 0.82f)
                    val col = if (idx % 2 == 0) accent else secondaryAccent
                    drawCircle(
                        color = col.copy(alpha = alpha * 0.28f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 5.5.dp.toPx()),
                    )
                    drawCircle(
                        color = col.copy(alpha = alpha),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.0.dp.toPx()),
                    )
                }
            }
            else -> Unit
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
    motionPhase: Float,
    openProgress: Float = 1f,
) {
    val density = LocalDensity.current
    val vSp: (Float) -> androidx.compose.ui.unit.TextUnit = { v -> with(density) { (v * scale).coerceAtLeast(1f).toSp() } }
    val vDp: (Float) -> androidx.compose.ui.unit.Dp = { v -> with(density) { (v * scale).coerceAtLeast(0f).toDp() } }
    val textAlign = when (el.alignment) {
        BoardAlignment.LEFT -> TextAlign.Start
        BoardAlignment.RIGHT -> TextAlign.End
        BoardAlignment.CENTER -> TextAlign.Center
    }
    val baseTextCol = parseBoardHex(el.textColorHex, Color.White)
    val textCol = if (el.loopTextAnimation == BoardLoopTextAnimation.RAINBOW) {
        val hue = (motionPhase * 360f * 2f) % 360f
        Color.hsv(hue, 0.65f, 1.0f)
    } else baseTextCol

    when (el.kind) {
        BoardElementKind.SHAPE -> {
            val fill = parseBoardHex(el.fillColorHex, accent).copy(alpha = el.fillOpacity.coerceIn(0f, 1f))
            val border = parseBoardHex(el.borderColorHex, accent).copy(alpha = if (config.background.glassEnabled) 0.55f else 1f)
            val shape = when (el.shapeType) {
                BoardShapeType.PILL, BoardShapeType.DIVIDER -> CircleShape
                BoardShapeType.CIRCLE -> CircleShape
                BoardShapeType.ROUNDED_RECT -> RoundedCornerShape(vDp(24f))
            }
            val hDp = if (el.shapeType == BoardShapeType.DIVIDER) vDp(8f) else vDp(720f * el.heightPct * el.scale)
            val glassBrush = if (config.background.glassEnabled) {
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = (el.fillOpacity * 0.5f + 0.14f).coerceIn(0f, 0.55f)),
                        fill,
                    ),
                )
            } else {
                Brush.verticalGradient(listOf(fill, fill))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hDp.coerceAtLeast(2.dp))
                    .clip(shape)
                    .background(glassBrush)
                    .then(
                        if (el.borderWidthPx > 0f || config.background.glassEnabled) {
                            Modifier.border(
                                width = if (el.borderWidthPx > 0f) vDp(el.borderWidthPx).coerceAtLeast(0.75.dp) else 1.dp,
                                color = if (config.background.glassEnabled) Color.White.copy(alpha = 0.34f) else border,
                                shape = shape,
                            )
                        } else Modifier,
                    ),
            )
        }

        BoardElementKind.WIDGET -> when (el.widgetKind) {
            BoardWidgetKind.QR_CODE -> {
                val side = vDp(240f * (el.widthPct / 0.22f) * el.scale).coerceIn(28.dp, 220.dp)
                Surface(
                    shape = RoundedCornerShape(vDp(20f).coerceAtLeast(4.dp)),
                    color = Color.White,
                    shadowElevation = 4.dp,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vDp(14f).coerceAtLeast(3.dp)),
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
                                Text("QR", fontFamily = JetBrainsMono, fontSize = vSp(20f), color = Color.DarkGray)
                            }
                        }
                        if (el.text.isNotBlank()) {
                            Text(
                                text = el.text,
                                fontFamily = JetBrainsMono,
                                fontSize = vSp(18f * el.scale),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF043730),
                                maxLines = 1,
                                modifier = Modifier.padding(top = vDp(10f)),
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
                        style = TextStyle(
                            fontFamily = resolveBoardFontFamily(el.fontFamily),
                            fontWeight = resolveBoardFontWeight(el.fontWeight),
                            fontSize = vSp(el.fontSizeSp * el.scale),
                            lineHeight = vSp(el.fontSizeSp * el.scale * 1.05f),
                            color = textCol,
                            textAlign = textAlign,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                    )
                    if (el.showDate) {
                        Text(
                            text = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs)).uppercase(Locale.US),
                            fontFamily = JetBrainsMono,
                            fontSize = vSp(24f * el.scale),
                            fontWeight = FontWeight.Bold,
                            color = muted,
                            maxLines = 1,
                            modifier = Modifier.padding(top = vDp(6f)),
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
                        style = TextStyle(
                            fontFamily = resolveBoardFontFamily(el.fontFamily),
                            fontWeight = resolveBoardFontWeight(el.fontWeight),
                            fontSize = vSp(el.fontSizeSp * el.scale),
                            lineHeight = vSp(el.fontSizeSp * el.scale * 1.04f),
                            color = timerAccent,
                            textAlign = textAlign,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                    )
                    if (config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME) {
                        Text(
                            text = "UNTIL ${config.formattedTargetTime(nowMs).uppercase(Locale.US)}",
                            fontFamily = JetBrainsMono,
                            fontSize = vSp(22f * el.scale),
                            fontWeight = FontWeight.Bold,
                            color = muted,
                            maxLines = 1,
                            modifier = Modifier.padding(top = vDp(6f)),
                        )
                    }
                }
            }
            BoardWidgetKind.EMBED_LINK -> {
                val safeUrl = remember(el.embedUrl) { BoardEmbedHelper.toEmbedUrl(el.embedUrl) }
                val provider = remember(safeUrl) {
                    if (safeUrl.isBlank()) "EMBED READY" else BoardEmbedHelper.detectProvider(safeUrl)
                }
                val domain = remember(safeUrl) { BoardEmbedHelper.extractDomain(safeUrl) }
                val isLight = config.theme == com.example.model.BoardTheme.MINIMAL_LIGHT || config.invertedColors
                val cardBg = if (isLight) Color.White.copy(alpha = 0.84f) else Color.White.copy(alpha = 0.09f)
                val cardBorder = if (isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.24f)
                val cardH = vDp(720f * el.heightPct * el.scale).coerceAtLeast(68.dp)
                val radius = vDp(20f).coerceAtLeast(8.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardH)
                        .clip(RoundedCornerShape(radius))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(radius)),
                ) {
                    if (el.showEmbedChrome) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isLight) Color.Black.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.28f))
                                .padding(horizontal = vDp(16f).coerceAtLeast(6.dp), vertical = vDp(10f).coerceAtLeast(4.dp)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(vDp(10f).coerceAtLeast(4.dp)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(vDp(10f).coerceAtLeast(4.dp))
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Text(
                                text = el.embedLabel.ifBlank { if (safeUrl.isBlank()) "Live Embed Frame" else provider },
                                fontFamily = resolveBoardFontFamily(el.fontFamily),
                                fontWeight = FontWeight.Bold,
                                fontSize = vSp(17f),
                                color = textCol,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (domain.isNotBlank()) {
                                Text(
                                    text = domain,
                                    fontFamily = JetBrainsMono,
                                    fontSize = vSp(13f),
                                    color = muted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vDp(16f).coerceAtLeast(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(vDp(8f).coerceAtLeast(3.dp)),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = if (isLight) 0.16f else 0.22f),
                            ) {
                                Text(
                                    text = provider,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = vSp(14f),
                                    color = if (isLight) Color(0xFF043730) else accent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(
                                        horizontal = vDp(12f).coerceAtLeast(5.dp),
                                        vertical = vDp(4f).coerceAtLeast(2.dp),
                                    ),
                                )
                            }
                            Text(
                                text = if (safeUrl.isBlank()) {
                                    "Paste a Slides, OneDrive, or web link"
                                } else {
                                    "Live embed active on TV receiver"
                                },
                                fontFamily = resolveBoardFontFamily(el.fontFamily),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = vSp(22f),
                                color = textCol,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (safeUrl.isNotBlank()) {
                                Text(
                                    text = safeUrl,
                                    fontFamily = JetBrainsMono,
                                    fontSize = vSp(13f),
                                    color = muted,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            BoardWidgetKind.INFO_CARD -> {
                val isLight = config.theme == com.example.model.BoardTheme.MINIMAL_LIGHT || config.invertedColors
                val parts = remember(el.text) {
                    val raw = el.text.ifBlank { "LABEL\nKey Info\nShort supporting detail" }
                    val lines = raw.split('\n', '|').map { it.trim() }.filter { it.isNotEmpty() }
                    lines
                }
                val kicker = parts.getOrNull(0).orEmpty()
                val value = parts.getOrNull(1).orEmpty()
                val note = parts.getOrNull(2).orEmpty()
                val radius = vDp(22f).coerceAtLeast(8.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(radius))
                        .background(if (isLight) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.10f))
                        .border(1.dp, if (isLight) Color.Black.copy(alpha = 0.12f) else accent.copy(alpha = 0.35f), RoundedCornerShape(radius))
                        .padding(horizontal = vDp(26f).coerceAtLeast(10.dp), vertical = vDp(20f).coerceAtLeast(8.dp)),
                    horizontalAlignment = when (el.alignment) {
                        BoardAlignment.LEFT -> Alignment.Start
                        BoardAlignment.RIGHT -> Alignment.End
                        BoardAlignment.CENTER -> Alignment.CenterHorizontally
                    },
                    verticalArrangement = Arrangement.spacedBy(vDp(6f).coerceAtLeast(2.dp)),
                ) {
                    if (kicker.isNotBlank()) {
                        Text(
                            text = kicker.uppercase(Locale.US),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = vSp(15f * el.scale),
                            color = if (isLight) Color(0xFF043730) else accent,
                            maxLines = 1,
                        )
                    }
                    if (value.isNotBlank()) {
                        Text(
                            text = value,
                            fontFamily = resolveBoardFontFamily(el.fontFamily),
                            fontWeight = resolveBoardFontWeight(el.fontWeight),
                            fontSize = vSp(el.fontSizeSp * el.scale),
                            color = textCol,
                            textAlign = textAlign,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (note.isNotBlank()) {
                        Text(
                            text = note,
                            fontFamily = resolveBoardFontFamily(el.fontFamily),
                            fontWeight = FontWeight.Medium,
                            fontSize = vSp(19f * el.scale),
                            color = muted,
                            textAlign = textAlign,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            BoardWidgetKind.AGENDA -> {
                val isLight = config.theme == com.example.model.BoardTheme.MINIMAL_LIGHT || config.invertedColors
                val rows = remember(el.text) {
                    el.text.split('\n')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(6)
                        .map { line ->
                            val idx = line.indexOf('|')
                            if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim()
                            else "•" to line
                        }
                }
                val radius = vDp(22f).coerceAtLeast(8.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(radius))
                        .background(if (isLight) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.09f))
                        .border(1.dp, if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.22f), RoundedCornerShape(radius))
                        .padding(horizontal = vDp(26f).coerceAtLeast(10.dp), vertical = vDp(18f).coerceAtLeast(8.dp)),
                    verticalArrangement = Arrangement.spacedBy(vDp(10f).coerceAtLeast(4.dp)),
                ) {
                    rows.forEachIndexed { idx, (time, title) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(vDp(14f).coerceAtLeast(6.dp)),
                        ) {
                            Text(
                                text = time,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = vSp(el.fontSizeSp * 0.85f * el.scale),
                                color = if (isLight) Color(0xFF043730) else accent,
                                maxLines = 1,
                                modifier = Modifier.width(vDp(92f).coerceAtLeast(32.dp)),
                            )
                            Text(
                                text = title,
                                fontFamily = resolveBoardFontFamily(el.fontFamily),
                                fontWeight = resolveBoardFontWeight(el.fontWeight),
                                fontSize = vSp(el.fontSizeSp * el.scale),
                                color = textCol,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (idx < rows.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f)),
                            )
                        }
                    }
                }
            }
            BoardWidgetKind.PROGRESS -> {
                val isLight = config.theme == com.example.model.BoardTheme.MINIMAL_LIGHT || config.invertedColors
                val pct = el.progressPct.coerceIn(0, 100)
                val radius = vDp(20f).coerceAtLeast(8.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(radius))
                        .background(if (isLight) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.09f))
                        .border(1.dp, if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.22f), RoundedCornerShape(radius))
                        .padding(horizontal = vDp(24f).coerceAtLeast(10.dp), vertical = vDp(16f).coerceAtLeast(7.dp)),
                    verticalArrangement = Arrangement.spacedBy(vDp(10f).coerceAtLeast(4.dp)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = el.text.ifBlank { "Progress" },
                            fontFamily = resolveBoardFontFamily(el.fontFamily),
                            fontWeight = FontWeight.Bold,
                            fontSize = vSp(22f * el.scale),
                            color = textCol,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(vDp(12f).coerceAtLeast(4.dp)))
                        Text(
                            text = "$pct%",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Black,
                            fontSize = vSp(22f * el.scale),
                            color = if (isLight) Color(0xFF043730) else accent,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(vDp(16f).coerceAtLeast(6.dp))
                            .clip(CircleShape)
                            .background(if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(pct / 100f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                }
            }
        }

        BoardElementKind.TEXT -> {
            val pillShape = if (el.pillRadiusDp >= 80f) CircleShape else RoundedCornerShape(vDp(el.pillRadiusDp))
            var autoFitFactor by remember(el.id, el.text, el.fontSizeSp, el.widthPct, el.scale, el.autoFit) {
                mutableFloatStateOf(1f)
            }
            val effectiveRatio = if (el.autoFit) autoFitFactor else 1f
            val virtualFontPx = el.fontSizeSp * el.scale * effectiveRatio
            val fontSp = vSp(virtualFontPx)
            val shadowObj = if (el.shadowEnabled) {
                Shadow(
                    color = parseBoardHex(el.shadowColorHex, Color.Black).copy(alpha = 0.72f),
                    offset = Offset(0f, 6f * scale),
                    blurRadius = (el.shadowBlurPx * scale).coerceAtLeast(1f),
                )
            } else null

            val baseStyle = TextStyle(
                fontFamily = resolveBoardFontFamily(el.fontFamily),
                fontWeight = resolveBoardFontWeight(el.fontWeight),
                fontSize = fontSp,
                letterSpacing = with(density) { (virtualFontPx * el.letterSpacingEm * scale).toSp() },
                lineHeight = vSp(virtualFontPx * el.lineHeightMult.coerceIn(0.85f, 2.2f)),
                color = textCol,
                textAlign = textAlign,
                shadow = shadowObj,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            )

            val displayedText = if (el.openAnimation == BoardOpenAnimation.TYPEWRITER && openProgress < 0.999f) {
                val takeCount = (el.text.length * openProgress).roundToInt().coerceIn(1, el.text.length)
                el.text.take(takeCount)
            } else {
                el.text
            }
            val isMarquee = el.loopTextAnimation == BoardLoopTextAnimation.MARQUEE
            val glassPillBorder = if (config.background.glassEnabled) {
                Color.White.copy(alpha = 0.32f)
            } else {
                parseBoardHex(el.pillColorHex, accent).copy(alpha = 0.48f)
            }
            Box(
                modifier = if (el.pillEnabled) {
                    Modifier
                        .clip(pillShape)
                        .background(parseBoardHex(el.pillColorHex, accent).copy(alpha = el.pillOpacity.coerceIn(0f, 1f)))
                        .border(0.85.dp, glassPillBorder, pillShape)
                        .padding(horizontal = vDp(24f * el.scale), vertical = vDp(10f * el.scale))
                } else Modifier,
            ) {
                if (el.outlineEnabled) {
                    Text(
                        text = displayedText,
                        style = baseStyle.copy(
                            color = parseBoardHex(el.outlineColorHex, Color(0xFF02100D)),
                            shadow = null,
                            drawStyle = Stroke(
                                width = (el.outlineWidthPx * 2f * el.scale * scale).coerceAtLeast(1f),
                                join = StrokeJoin.Round,
                            ),
                        ),
                        softWrap = !isMarquee,
                        maxLines = if (isMarquee) 1 else if (el.autoFit) 6 else 4,
                        overflow = if (isMarquee) TextOverflow.Clip else TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = displayedText,
                    style = baseStyle,
                    softWrap = !isMarquee,
                    maxLines = if (isMarquee) 1 else if (el.autoFit) 6 else 4,
                    overflow = if (isMarquee) TextOverflow.Clip else TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!isMarquee && el.autoFit && (result.hasVisualOverflow || result.lineCount > 5) && autoFitFactor > 0.50f) {
                            autoFitFactor = (autoFitFactor * 0.88f).coerceAtLeast(0.50f)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun StructuredBoardCanvasPreview(
    config: BoardConfig,
    canvasW: Float,
    canvasH: Float,
    scale: Float,
    nowMs: Long,
    countdownRem: Int,
    accent: Color,
    muted: Color,
    isLightBg: Boolean,
    localBgBmp: Bitmap?,
    cornerClockStr: String,
) {
    val density = LocalDensity.current
    val vSp: (Float) -> androidx.compose.ui.unit.TextUnit = { v -> with(density) { (v * scale).coerceAtLeast(1f).toSp() } }
    val vDp: (Float) -> androidx.compose.ui.unit.Dp = { v -> with(density) { (v * scale).coerceAtLeast(0f).toDp() } }

    val titleEl = config.elementById("title")
    val bodyEl = config.elementById("body")
    val badgeEl = config.elementById("badge")
    val qrEl = config.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
    val embedEl = config.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.EMBED_LINK }
    val agendaEl = config.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.AGENDA }

    val titleText = config.title.trim()
    val bodyText = config.body.trim()
    val finishedTxt = config.timerFinishedText.trim().ifBlank { "Starting now" }
    val titleFont = resolveBoardFontFamily(titleEl?.fontFamily ?: com.example.model.BoardFontFamily.DISPLAY)
    val bodyFont = resolveBoardFontFamily(bodyEl?.fontFamily ?: com.example.model.BoardFontFamily.SANS)
    val textCol = parseBoardHex(titleEl?.textColorHex ?: config.theme.textHex, Color.White)
    val hasQrMatrix = qrEl != null && qrEl.qrSize > 0 && qrEl.qrMatrix.isNotBlank()

    val safePadPx = (64f * scale).coerceAtLeast(6f)
    val availH = (canvasH - safePadPx * 2f).coerceAtLeast(40f)
    val isFullWebEmbed = config.addonKind == BoardAddonKind.WEB_PAGE && !config.embedAsQr

    if (isFullWebEmbed) {
        val safeUrl = remember(embedEl?.embedUrl) { BoardEmbedHelper.toEmbedUrl(embedEl?.embedUrl.orEmpty()) }
        val provider = remember(safeUrl) { if (safeUrl.isBlank()) "WEB PAGE" else BoardEmbedHelper.detectProvider(safeUrl) }
        val domain = remember(safeUrl) { BoardEmbedHelper.extractDomain(safeUrl) }
        val radius = vDp(20f).coerceAtLeast(6.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(vDp(28f).coerceAtLeast(4.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(radius))
                    .background(if (isLightBg) Color.White.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.09f))
                    .border(1.dp, if (isLightBg) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.24f), RoundedCornerShape(radius))
                    .padding(vDp(20f).coerceAtLeast(6.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = if (isLightBg) 0.16f else 0.22f),
                ) {
                    Text(
                        text = provider,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = vSp(28f),
                        color = if (isLightBg) Color(0xFF043730) else accent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = vDp(16f).coerceAtLeast(6.dp), vertical = vDp(6f).coerceAtLeast(2.dp)),
                    )
                }
                Spacer(Modifier.height(vDp(12f).coerceAtLeast(4.dp)))
                Text(
                    text = if (safeUrl.isBlank()) "Paste a web link" else (embedEl?.embedLabel?.ifBlank { titleText.ifBlank { domain } } ?: domain),
                    fontFamily = titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = vSp(44f),
                    color = textCol,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (safeUrl.isNotBlank()) {
                    Spacer(Modifier.height(vDp(6f).coerceAtLeast(2.dp)))
                    Text(
                        text = domain.ifBlank { safeUrl },
                        fontFamily = JetBrainsMono,
                        fontSize = vSp(26f),
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        return
    }

    val remSec = when (config.timerMode) {
        BoardTimerMode.COUNTDOWN -> if (config.timerRunning && config.timerEndEpochMs > 0L) {
            ((config.timerEndEpochMs - nowMs) / 1000L).toInt()
        } else {
            config.timerPausedRemainingSec.takeIf { config.timerEndEpochMs > 0L } ?: config.countdownDurationSec
        }
        BoardTimerMode.COUNTDOWN_TO_TIME -> ((config.computeNextTargetEpochMs(nowMs) - nowMs) / 1000L).toInt().coerceAtLeast(0)
        else -> 0
    }

    val qaHasLiveQr = config.layout == BoardLayout.TIMER_QR && remSec <= 0 && hasQrMatrix
    val showAddonPhoto = (config.addonKind == BoardAddonKind.PHOTO || config.layout == BoardLayout.WELCOME_SPLIT) && localBgBmp != null
    val showAddonQr = (config.addonKind == BoardAddonKind.QR_CODE && hasQrMatrix) ||
        (config.addonKind == BoardAddonKind.WEB_PAGE && config.embedAsQr && hasQrMatrix)
    val showSplit = qaHasLiveQr ||
        (config.layout == BoardLayout.WIFI_SPLIT && hasQrMatrix) ||
        showAddonPhoto ||
        showAddonQr

    val mainAvailW = ((canvasW - safePadPx * 2f) * if (showSplit) 0.58f else 1.0f).coerceAtLeast(40f)
    val isCentered = !showSplit && config.layout !in setOf(
        BoardLayout.LEFT_ANNOUNCEMENT,
        BoardLayout.WIFI_SPLIT,
        BoardLayout.SCHEDULE_TWO_LEVEL,
    )
    val textAlign = if (isCentered) TextAlign.Center else TextAlign.Start
    val colAlign = if (isCentered) Alignment.CenterHorizontally else Alignment.Start

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(with(density) { safePadPx.toDp() }),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(vDp(32f).coerceAtLeast(6.dp)),
        ) {
            Column(
                modifier = Modifier.weight(if (showSplit) 0.58f else 1f),
                horizontalAlignment = colAlign,
                verticalArrangement = Arrangement.spacedBy(vDp(16f).coerceAtLeast(3.dp), Alignment.CenterVertically),
            ) {
                when (config.layout) {
                    BoardLayout.CENTERED_TIMER -> {
                        val isDone = remSec <= 0 && !config.allowOvertime
                        if (isDone) {
                            StructuredAutoFitText(
                                text = finishedTxt,
                                fontFamily = titleFont,
                                fontWeight = FontWeight.Black,
                                color = textCol,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * if (bodyText.isNotEmpty()) 0.56f else 0.78f,
                                minRefPx = 48f,
                                maxRefPx = 160f,
                                scale = scale,
                                maxLines = 3,
                            )
                        } else {
                            val timerCol = if (config.timerWarnings) {
                                when {
                                    remSec <= 15 -> Color(0xFFFF3B30)
                                    remSec <= 60 -> Color(0xFFFACC15)
                                    else -> accent
                                }
                            } else accent
                            StructuredAutoFitText(
                                text = if (titleText.isNotEmpty()) "$titleText starts in" else "Starting in",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.16f,
                                minRefPx = 32f,
                                maxRefPx = 54f,
                                scale = scale,
                                maxLines = 2,
                                uppercase = true,
                            )
                            StructuredAutoFitText(
                                text = formatBoardClockShort(remSec),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Black,
                                color = timerCol,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * if (bodyText.isNotEmpty()) 0.52f else 0.66f,
                                minRefPx = 100f,
                                maxRefPx = 340f,
                                scale = scale,
                                maxLines = 1,
                            )
                        }
                        if (bodyText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = bodyText,
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                color = muted,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.24f,
                                minRefPx = 32f,
                                maxRefPx = 54f,
                                scale = scale,
                                maxLines = 3,
                            )
                        }
                    }

                    BoardLayout.TIMER_QR -> {
                        val qaLive = remSec <= 0
                        if (qaLive) {
                            StructuredAutoFitText(
                                text = finishedTxt.ifBlank { "Ask your questions" },
                                fontFamily = titleFont,
                                fontWeight = FontWeight.Black,
                                color = textCol,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * if (bodyText.isNotEmpty()) 0.54f else 0.76f,
                                minRefPx = 48f,
                                maxRefPx = 150f,
                                scale = scale,
                                maxLines = 3,
                            )
                        } else {
                            val timerCol = if (config.timerWarnings) {
                                when {
                                    remSec <= 15 -> Color(0xFFFF3B30)
                                    remSec <= 60 -> Color(0xFFFACC15)
                                    else -> accent
                                }
                            } else accent
                            val kicker = if (titleText.isNotEmpty() && !titleText.equals("Q&A", ignoreCase = true)) {
                                "$titleText in"
                            } else "Q&A in"
                            StructuredAutoFitText(
                                text = kicker,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.16f,
                                minRefPx = 32f,
                                maxRefPx = 54f,
                                scale = scale,
                                maxLines = 2,
                                uppercase = true,
                            )
                            StructuredAutoFitText(
                                text = formatBoardClockShort(remSec),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Black,
                                color = timerCol,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * if (bodyText.isNotEmpty()) 0.52f else 0.66f,
                                minRefPx = 100f,
                                maxRefPx = 340f,
                                scale = scale,
                                maxLines = 1,
                            )
                        }
                        if (bodyText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = bodyText,
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                color = muted,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.24f,
                                minRefPx = 32f,
                                maxRefPx = 52f,
                                scale = scale,
                                maxLines = 3,
                            )
                        }
                    }

                    BoardLayout.LARGE_TIME -> {
                        val prefix = titleText.ifBlank { "Back at" }
                        val headStr = "$prefix ${config.formattedTargetTime(nowMs, config.use24Hour)}"
                        StructuredAutoFitText(
                            text = headStr,
                            fontFamily = titleFont,
                            fontWeight = FontWeight.Black,
                            color = textCol,
                            textAlign = textAlign,
                            availW = mainAvailW,
                            maxH = availH * 0.36f,
                            minRefPx = 44f,
                            maxRefPx = 140f,
                            scale = scale,
                            maxLines = 2,
                        )
                        StructuredAutoFitText(
                            text = if (remSec <= 0) finishedTxt else formatBoardClockShort(remSec),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Black,
                            color = accent,
                            textAlign = textAlign,
                            availW = mainAvailW,
                            maxH = availH * if (bodyText.isNotEmpty()) 0.38f else 0.48f,
                            minRefPx = 80f,
                            maxRefPx = 240f,
                            scale = scale,
                            maxLines = 1,
                        )
                        if (bodyText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = bodyText,
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                color = muted,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.22f,
                                minRefPx = 32f,
                                maxRefPx = 52f,
                                scale = scale,
                                maxLines = 3,
                            )
                        }
                    }

                    BoardLayout.WIFI_SPLIT -> {
                        val parsed = qrEl?.qrPayload?.let { BoardWifiQr.parsePayload(it) }
                        val ssid = parsed?.first?.ifBlank { titleText.ifBlank { "Guest Wi-Fi" } } ?: titleText.ifBlank { "Guest Wi-Fi" }
                        val pass = if (parsed != null) {
                            if (parsed.third == BoardWifiQr.Security.OPEN) "Open network" else parsed.second
                        } else bodyText
                        Text(
                            text = "NETWORK",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = vSp(32f),
                            color = accent,
                            maxLines = 1,
                        )
                        StructuredAutoFitText(
                            text = ssid,
                            fontFamily = titleFont,
                            fontWeight = FontWeight.Black,
                            color = textCol,
                            textAlign = TextAlign.Start,
                            availW = mainAvailW,
                            maxH = availH * if (pass.isNotEmpty()) 0.44f else 0.68f,
                            minRefPx = 40f,
                            maxRefPx = 128f,
                            scale = scale,
                            maxLines = 2,
                        )
                        if (pass.isNotEmpty()) {
                            Spacer(Modifier.height(vDp(6f).coerceAtLeast(2.dp)))
                            Text(
                                text = "PASSWORD",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = vSp(32f),
                                color = accent,
                                maxLines = 1,
                            )
                            StructuredAutoFitText(
                                text = pass,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.ExtraBold,
                                color = textCol,
                                textAlign = TextAlign.Start,
                                availW = mainAvailW,
                                maxH = availH * 0.24f,
                                minRefPx = 34f,
                                maxRefPx = 64f,
                                scale = scale,
                                maxLines = 2,
                            )
                        }
                    }

                    BoardLayout.SCHEDULE_TWO_LEVEL -> {
                        val ev = remember(agendaEl?.text, nowMs / 30_000L) {
                            BoardScheduleHelper.evaluate(agendaEl?.text.orEmpty(), nowMs)
                        }
                        when (ev.state) {
                            BoardScheduleState.EMPTY -> {
                                StructuredAutoFitText(
                                    text = titleText.ifBlank { "No schedule items" },
                                    fontFamily = titleFont,
                                    fontWeight = FontWeight.Black,
                                    color = textCol,
                                    textAlign = TextAlign.Start,
                                    availW = mainAvailW,
                                    maxH = availH * 0.60f,
                                    minRefPx = 44f,
                                    maxRefPx = 136f,
                                    scale = scale,
                                    maxLines = 3,
                                )
                            }
                            BoardScheduleState.BEFORE_FIRST -> {
                                val first = ev.next!!
                                Text(
                                    text = if (first.timeText.isNotBlank()) "NEXT · ${first.timeText}" else "NEXT",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = vSp(34f),
                                    color = accent,
                                    maxLines = 1,
                                )
                                StructuredAutoFitText(
                                    text = first.title,
                                    fontFamily = titleFont,
                                    fontWeight = FontWeight.Black,
                                    color = textCol,
                                    textAlign = TextAlign.Start,
                                    availW = mainAvailW,
                                    maxH = availH * 0.56f,
                                    minRefPx = 44f,
                                    maxRefPx = 136f,
                                    scale = scale,
                                    maxLines = 3,
                                )
                            }
                            BoardScheduleState.FINISHED -> {
                                StructuredAutoFitText(
                                    text = "All done for today",
                                    fontFamily = titleFont,
                                    fontWeight = FontWeight.Black,
                                    color = textCol,
                                    textAlign = TextAlign.Start,
                                    availW = mainAvailW,
                                    maxH = availH * 0.58f,
                                    minRefPx = 48f,
                                    maxRefPx = 140f,
                                    scale = scale,
                                    maxLines = 2,
                                )
                            }
                            BoardScheduleState.ACTIVE -> {
                                val cur = ev.current!!
                                Text(
                                    text = if (cur.timeText.isNotBlank()) "NOW · ${cur.timeText}" else "NOW",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = vSp(34f),
                                    color = accent,
                                    maxLines = 1,
                                )
                                StructuredAutoFitText(
                                    text = cur.title,
                                    fontFamily = titleFont,
                                    fontWeight = FontWeight.Black,
                                    color = textCol,
                                    textAlign = TextAlign.Start,
                                    availW = mainAvailW,
                                    maxH = availH * if (ev.next != null) 0.46f else 0.62f,
                                    minRefPx = 44f,
                                    maxRefPx = 136f,
                                    scale = scale,
                                    maxLines = 3,
                                )
                                ev.next?.let { nxt ->
                                    val radius = vDp(20f).coerceAtLeast(6.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(radius))
                                            .background(if (isLightBg) Color.White.copy(alpha = 0.84f) else Color.White.copy(alpha = 0.10f))
                                            .border(1.dp, if (isLightBg) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.22f), RoundedCornerShape(radius))
                                            .padding(horizontal = vDp(24f).coerceAtLeast(8.dp), vertical = vDp(16f).coerceAtLeast(6.dp)),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(vDp(16f).coerceAtLeast(5.dp)),
                                    ) {
                                        Text(
                                            text = "NEXT",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = vSp(32f),
                                            color = accent,
                                            maxLines = 1,
                                        )
                                        if (nxt.timeText.isNotBlank()) {
                                            Text(
                                                text = nxt.timeText,
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = vSp(36f),
                                                color = accent,
                                                maxLines = 1,
                                            )
                                        }
                                        Text(
                                            text = nxt.title,
                                            fontFamily = bodyFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = vSp(38f),
                                            color = textCol,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BoardLayout.DND_MESSAGE -> {
                        StructuredAutoFitText(
                            text = titleText.ifBlank { "Do not disturb" },
                            fontFamily = titleFont,
                            fontWeight = FontWeight.Black,
                            color = textCol,
                            textAlign = textAlign,
                            availW = mainAvailW,
                            maxH = availH * if (config.dndHasEndTime || bodyText.isNotEmpty()) 0.56f else 0.80f,
                            minRefPx = 48f,
                            maxRefPx = 160f,
                            scale = scale,
                            maxLines = 3,
                        )
                        if (config.dndHasEndTime) {
                            StructuredAutoFitText(
                                text = "Until ${config.formattedTargetTime(nowMs, config.use24Hour)}",
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.20f,
                                minRefPx = 34f,
                                maxRefPx = 64f,
                                scale = scale,
                                maxLines = 1,
                            )
                        }
                        if (bodyText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = bodyText,
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                color = muted,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.22f,
                                minRefPx = 32f,
                                maxRefPx = 52f,
                                scale = scale,
                                maxLines = 3,
                            )
                        }
                    }

                    BoardLayout.NOW_SERVING -> {
                        val kicker = badgeEl?.text?.trim().orEmpty().ifBlank { "NOW SERVING" }
                        Text(
                            text = kicker.uppercase(Locale.US),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = vSp(34f),
                            color = accent,
                            maxLines = 1,
                        )
                        val servingVal = titleText.ifBlank { "1" }
                        StructuredAutoFitText(
                            text = servingVal,
                            fontFamily = titleFont,
                            fontWeight = FontWeight.Black,
                            color = textCol,
                            textAlign = textAlign,
                            availW = mainAvailW,
                            maxH = availH * if (bodyText.isNotEmpty()) 0.56f else 0.74f,
                            minRefPx = 48f,
                            maxRefPx = if (servingVal.length <= 6) 280f else 150f,
                            scale = scale,
                            maxLines = if (servingVal.length <= 6) 1 else 2,
                        )
                        if (bodyText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = bodyText,
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                color = muted,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * 0.22f,
                                minRefPx = 32f,
                                maxRefPx = 52f,
                                scale = scale,
                                maxLines = 3,
                            )
                        }
                    }

                    BoardLayout.LEFT_ANNOUNCEMENT, BoardLayout.WELCOME_SPLIT, BoardLayout.CUSTOM -> {
                        if (titleText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = titleText,
                                fontFamily = titleFont,
                                fontWeight = FontWeight.Black,
                                color = textCol,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * if (bodyText.isNotEmpty()) 0.58f else 0.84f,
                                minRefPx = 44f,
                                maxRefPx = 160f,
                                scale = scale,
                                maxLines = 3,
                            )
                        }
                        if (bodyText.isNotEmpty()) {
                            StructuredAutoFitText(
                                text = bodyText,
                                fontFamily = bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                color = muted,
                                textAlign = textAlign,
                                availW = mainAvailW,
                                maxH = availH * if (titleText.isNotEmpty()) 0.32f else 0.80f,
                                minRefPx = 32f,
                                maxRefPx = 56f,
                                scale = scale,
                                maxLines = 4,
                            )
                        }
                    }
                }
            }

            if (showSplit) {
                Box(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showAddonPhoto && localBgBmp != null) {
                        Image(
                            bitmap = localBgBmp.asImageBitmap(),
                            contentDescription = "Board photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(vDp(24f).coerceAtLeast(8.dp)))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(vDp(24f).coerceAtLeast(8.dp))),
                        )
                    } else if (qrEl != null && hasQrMatrix) {
                        val cap = if (config.addonKind == BoardAddonKind.WEB_PAGE && config.embedAsQr) {
                            qrEl.text.trim().ifBlank { embedEl?.embedLabel.orEmpty() }
                        } else {
                            qrEl.text.trim()
                        }
                        val minQrSide = vDp(300f)
                        val maxSideByWidth = with(density) { (canvasW * 0.34f).toDp() }
                        val maxSideByHeight = with(density) { ((availH - (if (cap.isNotEmpty()) 90f * scale else 44f * scale))).toDp() }
                        val side = minOf(maxSideByWidth, maxSideByHeight).coerceAtLeast(minQrSide.coerceAtMost(maxSideByWidth))
                        Surface(
                            shape = RoundedCornerShape(vDp(22f).coerceAtLeast(6.dp)),
                            color = Color.White,
                            shadowElevation = 4.dp,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vDp(16f).coerceAtLeast(4.dp)),
                            ) {
                                Canvas(modifier = Modifier.size(side)) {
                                    val cell = size.width / qrEl.qrSize
                                    val dark = Color(0xFF042720)
                                    for (y in 0 until qrEl.qrSize) {
                                        for (x in 0 until qrEl.qrSize) {
                                            if (qrEl.qrMatrix.getOrNull(y * qrEl.qrSize + x) == '1') {
                                                drawRect(
                                                    color = dark,
                                                    topLeft = Offset(x * cell, y * cell),
                                                    size = Size(cell + 0.5f, cell + 0.5f),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (cap.isNotEmpty()) {
                                    Spacer(Modifier.height(vDp(10f).coerceAtLeast(3.dp)))
                                    Text(
                                        text = cap,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = vSp(32f),
                                        color = Color(0xFF043730),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (config.addonKind == BoardAddonKind.CLOCK) {
            Text(
                text = cornerClockStr,
                style = TextStyle(
                    fontFamily = JetBrainsMono,
                    fontSize = vSp(34f),
                    fontWeight = FontWeight.ExtraBold,
                    color = muted,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

@Composable
private fun StructuredAutoFitText(
    text: String,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    color: Color,
    textAlign: TextAlign,
    availW: Float,
    maxH: Float,
    minRefPx: Float,
    maxRefPx: Float,
    scale: Float,
    maxLines: Int,
    uppercase: Boolean = false,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val display = if (uppercase) text.uppercase(Locale.US) else text
    val fittedPx = remember(display, fontFamily, fontWeight, availW, maxH, minRefPx, maxRefPx, scale, maxLines) {
        val loInit = (minRefPx * scale).coerceAtLeast(6f)
        val hiInit = (maxRefPx * scale).coerceAtLeast(loInit)
        var lo = loInit
        var hi = hiInit
        var best = lo
        val maxWInt = availW.roundToInt().coerceAtLeast(16)
        repeat(10) {
            val mid = (lo + hi) * 0.5f
            val sp = with(density) { mid.toSp() }
            val result = measurer.measure(
                text = display,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontSize = sp,
                    lineHeight = sp * 1.12f,
                ),
                constraints = Constraints(maxWidth = maxWInt),
                maxLines = maxLines,
                overflow = TextOverflow.Clip,
            )
            if (!result.hasVisualOverflow && result.size.height <= maxH + 1f && result.size.width <= availW + 1f) {
                best = mid
                lo = mid
            } else {
                hi = mid
            }
        }
        best
    }
    val sp = with(density) { fittedPx.toSp() }
    Text(
        text = display,
        style = TextStyle(
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontSize = sp,
            lineHeight = sp * 1.12f,
            color = color,
            textAlign = textAlign,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
