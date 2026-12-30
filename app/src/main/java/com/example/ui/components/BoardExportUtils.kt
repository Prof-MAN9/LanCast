package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.BoardAlignment
import com.example.model.BoardBackgroundType
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardFontFamily
import com.example.model.BoardFontWeight
import com.example.model.BoardShapeType
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.server.BoardReceiverAssets
import com.example.ui.theme.BebasNeueFont
import com.example.ui.theme.InterFont
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OutfitFont
import com.example.ui.theme.PacificoFont
import com.example.ui.theme.PlayfairDisplayFont
import com.example.ui.theme.PlusJakartaSansFont
import com.example.ui.theme.SpaceGrotesk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun parseBoardHex(hex: String, fallback: Color = Color(0xFF01E1A4)): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

fun parseBoardHexInt(hex: String, fallback: Int = 0xFF01E1A4.toInt()): Int = runCatching {
    android.graphics.Color.parseColor(hex)
}.getOrDefault(fallback)

fun resolveBoardFontFamily(family: BoardFontFamily): FontFamily = when (family) {
    BoardFontFamily.CLASSIC -> FontFamily.SansSerif
    BoardFontFamily.ROUNDED -> OutfitFont
    BoardFontFamily.DISPLAY -> SpaceGrotesk
    BoardFontFamily.SERIF -> PlayfairDisplayFont
    BoardFontFamily.SCRIPT -> PacificoFont
    BoardFontFamily.POSTER -> BebasNeueFont
    BoardFontFamily.MONO -> JetBrainsMono
    BoardFontFamily.SANS -> PlusJakartaSansFont
}

fun resolveBoardFontWeight(weight: BoardFontWeight): FontWeight = when (weight) {
    BoardFontWeight.REGULAR -> FontWeight.Normal
    BoardFontWeight.MEDIUM -> FontWeight.Medium
    BoardFontWeight.SEMIBOLD -> FontWeight.SemiBold
    BoardFontWeight.BOLD -> FontWeight.Bold
    BoardFontWeight.BLACK -> FontWeight.Black
}

fun formatBoardClockShort(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

fun computeTimerDisplayText(config: BoardConfig, nowMs: Long): String = when (config.timerMode) {
    BoardTimerMode.COUNTDOWN -> formatBoardClockShort(config.countdownDurationSec)
    BoardTimerMode.COUNTDOWN_TO_TIME -> {
        val rem = ((config.computeNextTargetEpochMs(nowMs) - nowMs) / 1000L).toInt().coerceAtLeast(0)
        formatBoardClockShort(rem)
    }
    BoardTimerMode.STOPWATCH -> "00:00"
    BoardTimerMode.CLOCK -> SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nowMs))
    BoardTimerMode.NONE -> ""
}

object BoardExporter {

    private fun fetchBitmapSync(imageUrl: String?): Bitmap? {
        if (imageUrl.isNullOrBlank()) return null
        return runCatching {
            URL(imageUrl).openStream().use { stream ->
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    private fun resolveTypeface(context: Context, family: BoardFontFamily, weight: BoardFontWeight): Typeface {
        val base = when (family) {
            BoardFontFamily.CLASSIC -> Typeface.SANS_SERIF
            BoardFontFamily.ROUNDED -> runCatching { ResourcesCompat.getFont(context, R.font.outfit) }.getOrNull() ?: Typeface.SANS_SERIF
            BoardFontFamily.DISPLAY -> runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull() ?: Typeface.SANS_SERIF
            BoardFontFamily.SERIF -> runCatching { ResourcesCompat.getFont(context, R.font.playfair_display) }.getOrNull() ?: Typeface.SERIF
            BoardFontFamily.SCRIPT -> runCatching { ResourcesCompat.getFont(context, R.font.pacifico) }.getOrNull() ?: Typeface.SERIF
            BoardFontFamily.POSTER -> runCatching { ResourcesCompat.getFont(context, R.font.bebas_neue) }.getOrNull() ?: Typeface.SANS_SERIF
            BoardFontFamily.MONO -> runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull() ?: Typeface.MONOSPACE
            BoardFontFamily.SANS -> runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
                ?: runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull()
                ?: Typeface.SANS_SERIF
        }
        val style = if (weight.cssWeight >= 700) Typeface.BOLD else Typeface.NORMAL
        return Typeface.create(base, style)
    }

    suspend fun exportPng(
        context: Context,
        config: BoardConfig,
        outputUri: Uri,
        bgImageUrl: String? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val w = 1920
            val h = (w / config.aspectRatio.ratio).roundToInt().coerceIn(720, 1600)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val scale = w / 1280f
            val bg = config.background

            // 1. Background
            val sCol = parseBoardHexInt(bg.startHex)
            val mCol = parseBoardHexInt(bg.midHex, sCol)
            val eCol = parseBoardHexInt(bg.endHex)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            when (bg.type) {
                BoardBackgroundType.SOLID -> {
                    bgPaint.color = sCol
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
                }
                BoardBackgroundType.LINEAR_GRADIENT -> {
                    val rad = Math.toRadians(bg.angleDeg.toDouble())
                    val dx = cos(rad).toFloat() * w * 0.5f
                    val dy = sin(rad).toFloat() * h * 0.5f
                    bgPaint.shader = LinearGradient(
                        w * 0.5f - dx, h * 0.5f - dy,
                        w * 0.5f + dx, h * 0.5f + dy,
                        intArrayOf(sCol, mCol, eCol),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
                }
                BoardBackgroundType.IMAGE -> {
                    val imgBmp = fetchBitmapSync(bgImageUrl)
                    if (imgBmp != null) {
                        val imgScale = maxOf(w.toFloat() / imgBmp.width, h.toFloat() / imgBmp.height)
                        val dw = imgBmp.width * imgScale
                        val dh = imgBmp.height * imgScale
                        val dst = RectF((w - dw) * 0.5f, (h - dh) * 0.5f, (w + dw) * 0.5f, (h + dh) * 0.5f)
                        canvas.drawBitmap(imgBmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                        imgBmp.recycle()
                        val scrim = Paint().apply {
                            color = android.graphics.Color.argb((bg.imageScrimOpacity * 255).roundToInt(), 0, 0, 0)
                        }
                        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrim)
                    } else {
                        bgPaint.color = eCol
                        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
                    }
                }
                BoardBackgroundType.RADIAL_GRADIENT -> {
                    bgPaint.shader = RadialGradient(
                        w * 0.5f, h * 0.25f, w * 0.78f,
                        intArrayOf(sCol, mCol, eCol),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
                }
            }

            val accent = parseBoardHexInt(config.theme.accentHex)
            val secondaryAccent = parseBoardHexInt(config.theme.secondaryAccentHex, accent)
            val muted = parseBoardHexInt(config.theme.mutedHex)
            val isLight = config.theme == com.example.model.BoardTheme.MINIMAL_LIGHT && !config.invertedColors || config.invertedColors

            // 1B. Static snapshot of looping background animation art
            drawBgAnimationArtOnCanvas(canvas, w.toFloat(), h.toFloat(), bg.loopAnimation, accent, secondaryAccent, isLight, scale)

            // 2. Crisp Grid & LED Dot-Matrix overlay
            if (bg.ledGridEnabled || bg.loopAnimation == BoardBgAnimation.GRID_DRIFT) {
                val gridBase = if (isLight) accent else accent
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(gridBase, if (isLight) 0.24f else 0.22f)
                    strokeWidth = 1.4f * scale
                }
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(gridBase, if (isLight) 0.56f else 0.52f)
                }
                val step = 34f * scale
                var gx = step * 0.5f
                while (gx < w) {
                    canvas.drawLine(gx, 0f, gx, h.toFloat(), linePaint)
                    gx += step
                }
                var gy = step * 0.5f
                while (gy < h) {
                    canvas.drawLine(0f, gy, w.toFloat(), gy, linePaint)
                    var ix = step * 0.5f
                    while (ix < w) {
                        canvas.drawCircle(ix, gy, 2.1f * scale, dotPaint)
                        ix += step
                    }
                    gy += step
                }
            }

            val nowMs = System.currentTimeMillis()

            // 3. Elements
            config.elements.forEach { el ->
                if (!el.visible) return@forEach
                if (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER && config.timerMode == BoardTimerMode.NONE) {
                    return@forEach
                }
                drawElementOnCanvas(context, canvas, w, h, scale, el, config, nowMs, muted)
            }

            // 4. Corner Clock & Progress Bar
            if (config.showClockCorner && config.timerMode != BoardTimerMode.CLOCK) {
                val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = resolveTypeface(context, BoardFontFamily.MONO, BoardFontWeight.BOLD)
                    textSize = 28f * scale
                    color = muted
                    textAlign = Paint.Align.RIGHT
                }
                val str = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
                canvas.drawText(str, w - 36f * scale, 54f * scale, p)
            }
            if (config.showProgressBar && config.timerMode.isCountdownLike) {
                val track = Paint().apply { color = android.graphics.Color.argb(38, 255, 255, 255) }
                val bar = Paint().apply { color = accent }
                val bh = 10f * scale
                canvas.drawRect(0f, h - bh, w.toFloat(), h.toFloat(), track)
                canvas.drawRect(0f, h - bh, w * 0.72f, h.toFloat(), bar)
            }

            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: error("Could not open PNG output stream.")
            bmp.recycle()
        }
    }

    private fun drawElementOnCanvas(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        scale: Float,
        el: BoardElement,
        config: BoardConfig,
        nowMs: Long,
        muted: Int,
    ) {
        val cx = el.xPct * w
        val cy = el.yPct * h
        val boxW = (el.widthPct * w * el.scale).roundToInt().coerceAtLeast(80)

        when (el.kind) {
            BoardElementKind.SHAPE -> {
                val boxH = el.heightPct * h * el.scale
                val rect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    val base = parseBoardHexInt(el.fillColorHex)
                    color = android.graphics.Color.argb(
                        (el.fillOpacity * 255).roundToInt().coerceIn(0, 255),
                        android.graphics.Color.red(base),
                        android.graphics.Color.green(base),
                        android.graphics.Color.blue(base),
                    )
                }
                val r = when (el.shapeType) {
                    BoardShapeType.PILL, BoardShapeType.DIVIDER -> boxH * 0.5f
                    BoardShapeType.CIRCLE -> minOf(boxW.toFloat(), boxH) * 0.5f
                    BoardShapeType.ROUNDED_RECT -> 20f * scale
                }
                canvas.drawRoundRect(rect, r, r, fillP)
                if (config.background.glassEnabled) {
                    val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            rect.left, rect.top, rect.left, rect.bottom,
                            intArrayOf(android.graphics.Color.argb(66, 255, 255, 255), android.graphics.Color.argb(0, 255, 255, 255)),
                            floatArrayOf(0f, 0.65f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRoundRect(rect, r, r, sheen)
                }
                if (el.borderWidthPx > 0f || config.background.glassEnabled) {
                    val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = (if (el.borderWidthPx > 0f) el.borderWidthPx else 1.5f) * scale
                        color = if (config.background.glassEnabled) {
                            android.graphics.Color.argb(90, 255, 255, 255)
                        } else {
                            parseBoardHexInt(el.borderColorHex)
                        }
                    }
                    canvas.drawRoundRect(rect, r, r, strokeP)
                }
            }

            BoardElementKind.WIDGET -> when (el.widgetKind) {
                BoardWidgetKind.QR_CODE -> {
                    if (el.qrSize <= 0 || el.qrMatrix.isBlank()) return
                    val qSizePx = (240f * scale * el.scale * (el.widthPct / 0.22f).coerceIn(0.6f, 2f)).roundToInt()
                    val pad = 16f * scale
                    val capSpace = if (el.text.isNotBlank()) 32f * scale else 0f
                    val cardRect = RectF(
                        cx - qSizePx * 0.5f - pad,
                        cy - qSizePx * 0.5f - pad,
                        cx + qSizePx * 0.5f + pad,
                        cy + qSizePx * 0.5f + pad + capSpace,
                    )
                    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
                    canvas.drawRoundRect(cardRect, 20f * scale, 20f * scale, cardPaint)
                    val cell = qSizePx.toFloat() / el.qrSize
                    val left = cx - qSizePx * 0.5f
                    val top = cy - qSizePx * 0.5f
                    val dark = Paint().apply { color = android.graphics.Color.rgb(4, 39, 32) }
                    for (ry in 0 until el.qrSize) {
                        for (rx in 0 until el.qrSize) {
                            if (el.qrMatrix.getOrNull(ry * el.qrSize + rx) == '1') {
                                canvas.drawRect(left + rx * cell, top + ry * cell, left + (rx + 1) * cell + 0.5f, top + (ry + 1) * cell + 0.5f, dark)
                            }
                        }
                    }
                    if (el.text.isNotBlank()) {
                        val cp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            typeface = resolveTypeface(context, BoardFontFamily.MONO, BoardFontWeight.BOLD)
                            textSize = 18f * scale
                            color = android.graphics.Color.rgb(4, 55, 48)
                            textAlign = Paint.Align.CENTER
                        }
                        canvas.drawText(el.text, cx, cardRect.bottom - 10f * scale, cp)
                    }
                }
                BoardWidgetKind.CLOCK -> {
                    val fmt = if (el.use24Hour) {
                        if (el.showSeconds) "HH:mm:ss" else "HH:mm"
                    } else {
                        if (el.showSeconds) "h:mm:ss a" else "h:mm a"
                    }
                    val timeTxt = SimpleDateFormat(fmt, Locale.getDefault()).format(Date(nowMs))
                    drawStyledText(context, canvas, cx, cy, boxW, scale, el.copy(text = timeTxt))
                    if (el.showDate) {
                        val dateStr = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs)).uppercase(Locale.US)
                        val dp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            typeface = resolveTypeface(context, BoardFontFamily.MONO, BoardFontWeight.BOLD)
                            textSize = 22f * scale * el.scale
                            color = muted
                            textAlign = Paint.Align.CENTER
                        }
                        canvas.drawText(dateStr, cx, cy + el.fontSizeSp * scale * el.scale * 0.72f, dp)
                    }
                }
                BoardWidgetKind.TIMER -> {
                    val tStr = computeTimerDisplayText(config, nowMs)
                    if (tStr.isNotBlank()) {
                        drawStyledText(context, canvas, cx, cy, boxW, scale, el.copy(text = tStr))
                    }
                }
            }

            BoardElementKind.TEXT -> {
                if (el.text.isNotBlank()) {
                    drawStyledText(context, canvas, cx, cy, boxW, scale, el)
                }
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int = android.graphics.Color.argb(
        (alpha.coerceIn(0f, 1f) * 255).roundToInt(),
        android.graphics.Color.red(color),
        android.graphics.Color.green(color),
        android.graphics.Color.blue(color),
    )

    private fun drawBgAnimationArtOnCanvas(
        canvas: Canvas,
        w: Float,
        h: Float,
        animation: BoardBgAnimation,
        accent: Int,
        secondaryAccent: Int,
        isLight: Boolean,
        scale: Float,
    ) {
        when (animation) {
            BoardBgAnimation.MOVING_BLURS -> {
                val blobs = listOf(
                    Triple(0.22f * w, 0.22f * h, 0.46f * w to withAlpha(accent, if (isLight) 0.42f else 0.56f)),
                    Triple(0.78f * w, 0.66f * h, 0.44f * w to withAlpha(secondaryAccent, if (isLight) 0.36f else 0.52f)),
                    Triple(0.46f * w, 0.80f * h, 0.38f * w to withAlpha(accent, if (isLight) 0.28f else 0.38f)),
                )
                blobs.forEach { (cx, cy, spec) ->
                    val (rad, col) = spec
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(cx, cy, rad, intArrayOf(col, android.graphics.Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                    }
                    canvas.drawCircle(cx, cy, rad, p)
                }
            }
            BoardBgAnimation.M3_SHAPES -> {
                val fillA = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, if (isLight) 0.30f else 0.38f) }
                val fillB = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(secondaryAccent, if (isLight) 0.26f else 0.34f) }
                val strokeA = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3.0f * scale
                    color = withAlpha(accent, 0.82f)
                }
                val strokeB = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3.0f * scale
                    color = withAlpha(secondaryAccent, 0.78f)
                }
                canvas.save()
                canvas.rotate(-18f, 0.14f * w, 0.20f * h)
                val pill = RectF(0.03f * w, 0.12f * h, 0.25f * w, 0.28f * h)
                canvas.drawRoundRect(pill, 0.08f * h, 0.08f * h, fillA)
                canvas.drawRoundRect(pill, 0.08f * h, 0.08f * h, strokeA)
                canvas.restore()

                canvas.save()
                canvas.rotate(20f, 0.84f * w, 0.26f * h)
                val sq = RectF(0.76f * w, 0.26f * h - 0.08f * w, 0.92f * w, 0.26f * h + 0.08f * w)
                canvas.drawRoundRect(sq, 0.055f * w, 0.055f * w, fillB)
                canvas.drawRoundRect(sq, 0.055f * w, 0.055f * w, strokeB)
                canvas.restore()

                canvas.drawCircle(0.80f * w, 0.78f * h, 0.105f * w, fillA)
                canvas.drawCircle(0.80f * w, 0.78f * h, 0.105f * w, strokeA)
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
                    val col = if (idx % 2 == 0) accent else secondaryAccent
                    val cx = px * w
                    val cy = py * h
                    val r = rPct * w
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(cx, cy, r, intArrayOf(withAlpha(col, 0.62f), android.graphics.Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                    }
                    canvas.drawCircle(cx, cy, r, p)
                    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 2.0f * scale
                        color = withAlpha(col, 0.56f)
                    }
                    canvas.drawCircle(cx, cy, r * 0.86f, rim)
                }
            }
            BoardBgAnimation.PULSE_WAVE -> {
                val cx = w * 0.5f
                val cy = h * 0.44f
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, w * 0.36f,
                        intArrayOf(withAlpha(accent, 0.32f), withAlpha(secondaryAccent, 0.14f), android.graphics.Color.TRANSPARENT),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawCircle(cx, cy, w * 0.36f, core)
                listOf(0.20f, 0.34f, 0.48f, 0.64f).forEachIndexed { idx, rPct ->
                    val col = if (idx % 2 == 0) accent else secondaryAccent
                    val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 8f * scale
                        color = withAlpha(col, (0.24f - idx * 0.04f).coerceAtLeast(0.08f))
                    }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 3.2f * scale
                        color = withAlpha(col, (0.72f - idx * 0.12f).coerceAtLeast(0.25f))
                    }
                    canvas.drawCircle(cx, cy, rPct * w, halo)
                    canvas.drawCircle(cx, cy, rPct * w, p)
                }
            }
            else -> Unit
        }
    }

    private fun drawStyledText(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        boxW: Int,
        scale: Float,
        el: BoardElement,
    ) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = resolveTypeface(context, el.fontFamily, el.fontWeight)
            textSize = el.fontSizeSp * scale * el.scale
            letterSpacing = el.letterSpacingEm
            color = parseBoardHexInt(el.textColorHex)
            if (el.shadowEnabled) {
                setShadowLayer(el.shadowBlurPx * scale, 0f, 6f * scale, parseBoardHexInt(el.shadowColorHex))
            }
        }
        val align = when (el.alignment) {
            BoardAlignment.LEFT -> Layout.Alignment.ALIGN_NORMAL
            BoardAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            BoardAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val layout = StaticLayout.Builder.obtain(el.text, 0, el.text.length, tp, boxW)
            .setAlignment(align)
            .setLineSpacing(0f, el.lineHeightMult)
            .build()

        val textW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: boxW.toFloat()
        val textH = layout.height.toFloat()

        if (el.pillEnabled) {
            val padX = 22f * scale
            val padY = 10f * scale
            val baseCol = parseBoardHexInt(el.pillColorHex)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(
                    (el.pillOpacity * 255).roundToInt().coerceIn(0, 255),
                    android.graphics.Color.red(baseCol),
                    android.graphics.Color.green(baseCol),
                    android.graphics.Color.blue(baseCol),
                )
            }
            val r = if (el.pillRadiusDp >= 80f) (textH + padY * 2f) * 0.5f else el.pillRadiusDp * scale
            val rect = RectF(cx - textW * 0.5f - padX, cy - textH * 0.5f - padY, cx + textW * 0.5f + padX, cy + textH * 0.5f + padY)
            canvas.drawRoundRect(rect, r, r, pillPaint)
        }

        canvas.save()
        canvas.translate(cx - boxW * 0.5f, cy - textH * 0.5f)
        if (el.outlineEnabled) {
            val strokePaint = TextPaint(tp).apply {
                style = Paint.Style.STROKE
                strokeWidth = el.outlineWidthPx * 2f * scale
                color = parseBoardHexInt(el.outlineColorHex)
                clearShadowLayer()
            }
            val strokeLayout = StaticLayout.Builder.obtain(el.text, 0, el.text.length, strokePaint, boxW)
                .setAlignment(align)
                .setLineSpacing(0f, el.lineHeightMult)
                .build()
            strokeLayout.draw(canvas)
        }
        layout.draw(canvas)
        canvas.restore()
    }

    suspend fun exportHtml(
        context: Context,
        config: BoardConfig,
        outputUri: Uri,
        bgImageUrl: String? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val exportConfigJson = config.toJson()
            if (config.background.type == BoardBackgroundType.IMAGE && !bgImageUrl.isNullOrBlank()) {
                val bmp = fetchBitmapSync(bgImageUrl)
                if (bmp != null) {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                    bmp.recycle()
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    exportConfigJson.optJSONObject("background")?.put("imageDataUri", "data:image/jpeg;base64,$b64")
                }
            }
            val safeTitle = config.title.ifBlank { "LanCast Board Snapshot" }
                .replace("<", "&lt;").replace(">", "&gt;")
            val safeJson = exportConfigJson.toString().replace("</", "<\\/")
            val html = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeTitle</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    html, body { width: 100%; height: 100%; background: #020806; overflow: hidden; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
    ${BoardReceiverAssets.BOARD_CSS}
  </style>
</head>
<body>
  ${BoardReceiverAssets.BOARD_HTML_MARKUP}
  <script>
    ${BoardReceiverAssets.buildBoardScript("identityUrl")}
    const snapshot = $safeJson;
    renderBoardStudio(snapshot, ${org.json.JSONObject.quote(config.title)}, ${org.json.JSONObject.quote(config.body)});
  </script>
</body>
</html>
            """.trimIndent()
            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                out.write(html.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open HTML output stream.")
        }
    }
}
