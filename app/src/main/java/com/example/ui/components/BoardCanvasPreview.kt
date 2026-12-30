package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BoardAlignment
import com.example.model.BoardBackgroundType
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardDisplayMode
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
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

    val hasAnyLoopAnim = config.background.loopAnimation != BoardBgAnimation.NONE ||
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
            .border(1.5.dp, accent.copy(alpha = 0.52f), RoundedCornerShape(16.dp))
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

        // 1. Classic Rich Background Layer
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
                muted = muted,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 3. Grain & LED Dot-Matrix Overlays
        if (bg.ledGridEnabled || bg.loopAnimation == BoardBgAnimation.GRID_DRIFT || bg.grainAmount > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (bg.ledGridEnabled || bg.loopAnimation == BoardBgAnimation.GRID_DRIFT) {
                    val step = 7.dp.toPx()
                    val drift = if (bg.loopAnimation == BoardBgAnimation.GRID_DRIFT) (motionPhase * 4f % 1f) * step else 0f
                    val dotColor = Color.White.copy(alpha = (bg.ledGridOpacity * 0.45f).coerceIn(0.06f, 0.45f))
                    var y = -step + drift
                    while (y < size.height + step) {
                        var x = -step + drift
                        while (x < size.width + step) {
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

        // 5. Multi-Element Layers (true centered positioning matching TV receiver!)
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

        // 6. Corner Clock, Display Mode Pill & Progress Bar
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
) {
    val rad = phase * 2f * PI.toFloat()
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (animation) {
            BoardBgAnimation.MOVING_BLURS -> {
                val b1 = Offset(w * (0.22f + 0.14f * cos(rad)), h * (0.24f + 0.12f * sin(rad)))
                val b2 = Offset(w * (0.78f + 0.14f * sin(rad)), h * (0.70f + 0.14f * cos(rad)))
                val b3 = Offset(w * (0.48f + 0.12f * sin(rad + 2.1f)), h * (0.82f - 0.18f * cos(rad + 1.4f)))
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.44f), Color.Transparent), center = b1, radius = w * 0.46f),
                    radius = w * 0.46f,
                    center = b1,
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(muted.copy(alpha = 0.36f), Color.Transparent), center = b2, radius = w * 0.42f),
                    radius = w * 0.42f,
                    center = b2,
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent), center = b3, radius = w * 0.38f),
                    radius = w * 0.38f,
                    center = b3,
                )
            }
            BoardBgAnimation.M3_SHAPES -> {
                val fillA = accent.copy(alpha = 0.22f)
                val fillB = muted.copy(alpha = 0.18f)
                val strokeA = accent.copy(alpha = 0.38f)
                // Pill capsule top-left
                val p1 = Offset(w * 0.14f + sin(rad) * w * 0.03f, h * 0.20f + cos(rad) * h * 0.04f)
                rotate(degrees = -18f + sin(rad) * 14f, pivot = p1) {
                    drawRoundRect(
                        color = fillA,
                        topLeft = Offset(p1.x - w * 0.10f, p1.y - h * 0.07f),
                        size = Size(w * 0.20f, h * 0.14f),
                        cornerRadius = CornerRadius(h * 0.07f, h * 0.07f),
                    )
                    drawRoundRect(
                        color = strokeA,
                        topLeft = Offset(p1.x - w * 0.10f, p1.y - h * 0.07f),
                        size = Size(w * 0.20f, h * 0.14f),
                        cornerRadius = CornerRadius(h * 0.07f, h * 0.07f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
                // Soft squircle top-right
                val p2 = Offset(w * 0.84f - cos(rad) * w * 0.03f, h * 0.26f + sin(rad) * h * 0.04f)
                rotate(degrees = 20f - cos(rad) * 16f, pivot = p2) {
                    drawRoundRect(
                        color = fillB,
                        topLeft = Offset(p2.x - w * 0.08f, p2.y - w * 0.08f),
                        size = Size(w * 0.16f, w * 0.16f),
                        cornerRadius = CornerRadius(w * 0.055f, w * 0.055f),
                    )
                }
                // Circle bottom-right
                drawCircle(
                    color = fillA,
                    radius = w * 0.10f * (1f + 0.06f * sin(rad * 2f)),
                    center = Offset(w * 0.80f + sin(rad * 1.5f) * 8f, h * 0.78f),
                )
                // Diamond rounded square bottom-left
                val p3 = Offset(w * 0.16f, h * 0.74f - sin(rad) * h * 0.04f)
                rotate(degrees = 38f + phase * 180f, pivot = p3) {
                    drawRoundRect(
                        color = fillB,
                        topLeft = Offset(p3.x - w * 0.065f, p3.y - w * 0.065f),
                        size = Size(w * 0.13f, w * 0.13f),
                        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
                    )
                }
            }
            BoardBgAnimation.BOKEH_GLOW -> {
                val pts = listOf(
                    Triple(0.14f, 0.22f, 0.09f),
                    Triple(0.28f, 0.72f, 0.06f),
                    Triple(0.74f, 0.28f, 0.10f),
                    Triple(0.84f, 0.68f, 0.07f),
                    Triple(0.50f, 0.16f, 0.05f),
                    Triple(0.48f, 0.80f, 0.08f),
                )
                pts.forEachIndexed { idx, (px, py, rPct) ->
                    val yOff = sin(rad * 2f + idx * 1.1f) * h * 0.06f
                    val col = if (idx % 2 == 0) accent else muted
                    val a = 0.24f + (sin(rad * 2f + idx) * 0.5f + 0.5f) * 0.24f
                    val c = Offset(w * px, h * py + yOff)
                    val r = w * rPct
                    drawCircle(
                        brush = Brush.radialGradient(listOf(col.copy(alpha = a), Color.Transparent), center = c, radius = r),
                        radius = r,
                        center = c,
                    )
                }
            }
            BoardBgAnimation.PULSE_WAVE -> {
                val center = Offset(w * 0.5f, h * 0.44f)
                listOf(0f, 0.33f, 0.66f).forEach { off ->
                    val t = (phase * 2f + off) % 1f
                    drawCircle(
                        color = accent.copy(alpha = (1f - t) * 0.34f),
                        radius = w * (0.14f + t * 0.65f),
                        center = center,
                        style = Stroke(width = 1.6.dp.toPx()),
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
                BoardShapeType.ROUNDED_RECT -> RoundedCornerShape(12.dp)
            }
            val hDp = if (el.shapeType == BoardShapeType.DIVIDER) 4.dp else (el.heightPct * 180f * el.scale).dp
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
                    .height(hDp.coerceAtLeast(4.dp))
                    .clip(shape)
                    .background(glassBrush)
                    .then(
                        if (el.borderWidthPx > 0f || config.background.glassEnabled) {
                            Modifier.border(
                                width = (if (el.borderWidthPx > 0f) el.borderWidthPx * 0.45f else 1f).dp,
                                color = if (config.background.glassEnabled) Color.White.copy(alpha = 0.34f) else border,
                                shape = shape,
                            )
                        } else Modifier,
                    ),
            )
        }

        BoardElementKind.WIDGET -> when (el.widgetKind) {
            BoardWidgetKind.QR_CODE -> {
                val side = (68f * el.scale).coerceIn(36f, 118f).dp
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
                mutableFloatStateOf(1f)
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
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                } else Modifier,
            ) {
                if (el.outlineEnabled) {
                    Text(
                        text = displayedText,
                        style = baseStyle.copy(
                            color = parseBoardHex(el.outlineColorHex, Color(0xFF02100D)),
                            shadow = null,
                            drawStyle = Stroke(
                                width = (el.outlineWidthPx * 1.15f * scale * 2f).coerceIn(1.5f, 6f),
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
                        if (!isMarquee && el.autoFit && (result.hasVisualOverflow || result.lineCount > 3) && autoFitFactor > 0.45f) {
                            autoFitFactor = (autoFitFactor * 0.86f).coerceAtLeast(0.45f)
                        }
                    },
                )
            }
        }
    }
}
