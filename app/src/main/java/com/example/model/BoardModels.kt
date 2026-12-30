package com.example.model

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class BoardTheme(
    val label: String,
    val bgStartHex: String,
    val bgMidHex: String,
    val bgEndHex: String,
    val accentHex: String,
    val textHex: String,
    val mutedHex: String,
) {
    EMERALD("Emerald", "#084D3F", "#052B23", "#02100D", "#01E1A4", "#ECFFF9", "#8BE0C8"),
    MIDNIGHT("Midnight", "#11326D", "#091B3D", "#030916", "#38BDF8", "#F0F9FF", "#93C5FD"),
    SUNSET("Sunset", "#6B2014", "#3B1012", "#120407", "#FF8A4C", "#FFF7ED", "#FDBA74"),
    NEON_ROSE("Rose", "#5E123E", "#2F0921", "#10030B", "#FF2D55", "#FFF1F5", "#FDA4AF"),
    AMBER_GOLD("Amber", "#4B3707", "#261B04", "#0D0901", "#FACC15", "#FEFCE8", "#FDE047"),
    MINIMAL_LIGHT("Paper", "#F8FAFC", "#EFF4F8", "#DCE6F0", "#019D75", "#043730", "#475569"),
    ;

    companion object {
        fun fromName(raw: String?): BoardTheme =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EMERALD
    }
}

enum class BoardAspectRatio(val label: String, val ratio: Float) {
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_21_9("21:9", 21f / 9f),
    RATIO_4_3("4:3", 4f / 3f),
    ;

    companion object {
        fun fromName(raw: String?): BoardAspectRatio =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RATIO_16_9
    }
}

enum class BoardDisplayMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    SAFE_MARGIN("TV Safe"),
    ;

    companion object {
        fun fromName(raw: String?): BoardDisplayMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FIT
    }
}

enum class BoardScreenTransition(val label: String) {
    FADE("Fade"),
    SLIDE("Slide"),
    ZOOM("Zoom"),
    NONE("Cut"),
    ;

    companion object {
        fun fromName(raw: String?): BoardScreenTransition =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FADE
    }
}

enum class BoardBackgroundType(val label: String) {
    RADIAL_GRADIENT("Radial"),
    LINEAR_GRADIENT("Linear"),
    SOLID("Solid"),
    IMAGE("Image"),
    ;

    companion object {
        fun fromName(raw: String?): BoardBackgroundType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RADIAL_GRADIENT
    }
}

enum class BoardFontFamily(val label: String, val cssFamily: String) {
    SANS("Sans", "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif"),
    DISPLAY("Display", "'Space Grotesk', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"),
    MONO("Mono", "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace"),
    ;

    companion object {
        fun fromName(raw: String?): BoardFontFamily =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SANS
    }
}

enum class BoardFontWeight(val label: String, val cssWeight: Int) {
    REGULAR("Regular", 400),
    MEDIUM("Medium", 500),
    SEMIBOLD("Semi", 600),
    BOLD("Bold", 700),
    BLACK("Black", 900),
    ;

    companion object {
        fun fromName(raw: String?): BoardFontWeight =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BOLD
    }
}

enum class BoardAnimation(val label: String) {
    NONE("Static"),
    FADE_IN("Fade"),
    SLIDE_UP("Slide"),
    ZOOM_IN("Zoom"),
    PULSE_GLOW("Pulse"),
    TYPEWRITER("Type"),
    MARQUEE("Marquee"),
    ;

    companion object {
        fun fromName(raw: String?): BoardAnimation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FADE_IN
    }
}

enum class MarqueeDirection(val label: String) {
    LEFT("Left"),
    RIGHT("Right"),
    ;

    companion object {
        fun fromName(raw: String?): MarqueeDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEFT
    }
}

enum class BoardAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
    ;

    companion object {
        fun fromName(raw: String?): BoardAlignment =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CENTER
    }
}

enum class BoardFontSize(val label: String) {
    COMPACT("Small"),
    STANDARD("Medium"),
    LARGE("Large"),
    JUMBO("Jumbo"),
    ;

    companion object {
        fun fromName(raw: String?): BoardFontSize =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class BoardTimerMode(val label: String) {
    NONE("Off"),
    COUNTDOWN("Duration"),
    COUNTDOWN_TO_TIME("Until Time"),
    STOPWATCH("Stopwatch"),
    CLOCK("Live Clock"),
    ;

    val isCountdownLike: Boolean
        get() = this == COUNTDOWN || this == COUNTDOWN_TO_TIME

    companion object {
        fun fromName(raw: String?): BoardTimerMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class BoardElementKind {
    TEXT,
    SHAPE,
    WIDGET,
    ;

    companion object {
        fun fromName(raw: String?): BoardElementKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

enum class BoardShapeType(val label: String) {
    ROUNDED_RECT("Card"),
    PILL("Pill"),
    CIRCLE("Circle"),
    DIVIDER("Bar"),
    ;

    companion object {
        fun fromName(raw: String?): BoardShapeType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ROUNDED_RECT
    }
}

enum class BoardWidgetKind(val label: String) {
    CLOCK("Clock"),
    TIMER("Timer"),
    QR_CODE("QR Code"),
    ;

    companion object {
        fun fromName(raw: String?): BoardWidgetKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLOCK
    }
}

data class BoardBackgroundConfig(
    val type: BoardBackgroundType = BoardBackgroundType.RADIAL_GRADIENT,
    val startHex: String = BoardTheme.EMERALD.bgStartHex,
    val midHex: String = BoardTheme.EMERALD.bgMidHex,
    val endHex: String = BoardTheme.EMERALD.bgEndHex,
    val angleDeg: Int = 145,
    val grainAmount: Float = 0f,
    val ledGridEnabled: Boolean = false,
    val ledGridOpacity: Float = 0.22f,
    val imageMediaId: String? = null,
    val imagePath: String = "",
    val imageScrimOpacity: Float = 0.45f,
)

data class BoardElement(
    val id: String = UUID.randomUUID().toString().take(8),
    val kind: BoardElementKind = BoardElementKind.TEXT,
    val name: String = "Text",
    val visible: Boolean = true,
    val locked: Boolean = false,
    val xPct: Float = 0.5f,
    val yPct: Float = 0.5f,
    val widthPct: Float = 0.84f,
    val heightPct: Float = 0.16f,
    val scale: Float = 1.0f,
    val text: String = "",
    val fontFamily: BoardFontFamily = BoardFontFamily.DISPLAY,
    val fontWeight: BoardFontWeight = BoardFontWeight.BOLD,
    val fontSizeSp: Float = 44f,
    val letterSpacingEm: Float = 0f,
    val lineHeightMult: Float = 1.15f,
    val alignment: BoardAlignment = BoardAlignment.CENTER,
    val autoFit: Boolean = true,
    val textColorHex: String = "#ECFFF9",
    val outlineEnabled: Boolean = false,
    val outlineColorHex: String = "#02100D",
    val outlineWidthPx: Float = 3f,
    val shadowEnabled: Boolean = true,
    val shadowColorHex: String = "#000000",
    val shadowBlurPx: Float = 18f,
    val pillEnabled: Boolean = false,
    val pillColorHex: String = "#01E1A4",
    val pillOpacity: Float = 0.18f,
    val pillRadiusDp: Float = 18f,
    val shapeType: BoardShapeType = BoardShapeType.ROUNDED_RECT,
    val fillColorHex: String = "#01E1A4",
    val fillOpacity: Float = 0.18f,
    val borderColorHex: String = "#01E1A4",
    val borderWidthPx: Float = 2f,
    val widgetKind: BoardWidgetKind = BoardWidgetKind.CLOCK,
    val showDate: Boolean = true,
    val use24Hour: Boolean = false,
    val showSeconds: Boolean = false,
    val qrPayload: String = "",
    val qrMatrix: String = "",
    val qrSize: Int = 0,
    val animation: BoardAnimation = BoardAnimation.FADE_IN,
    val marqueeSpeedSec: Float = 14f,
    val marqueeDirection: MarqueeDirection = MarqueeDirection.LEFT,
    val marqueeGapPct: Float = 0.25f,
) {
    fun withQrPayload(payload: String): BoardElement {
        val clean = payload.trim()
        if (clean.isEmpty()) return copy(qrPayload = "", qrMatrix = "", qrSize = 0)
        val (size, matrix) = BoardQrHelper.encodeMatrix(clean)
        return copy(qrPayload = clean, qrMatrix = matrix, qrSize = size)
    }
}

object BoardQrHelper {
    private val writer = QRCodeWriter()

    fun encodeMatrix(payload: String): Pair<Int, String> {
        if (payload.isBlank()) return 0 to ""
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            )
            val matrix = writer.encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
            val w = matrix.width
            val sb = StringBuilder(w * w)
            for (y in 0 until w) {
                for (x in 0 until w) {
                    sb.append(if (matrix.get(x, y)) '1' else '0')
                }
            }
            w to sb.toString()
        }.getOrElse { 0 to "" }
    }
}

data class BoardConfig(
    val schemaVersion: Int = 2,
    val aspectRatio: BoardAspectRatio = BoardAspectRatio.RATIO_16_9,
    val displayMode: BoardDisplayMode = BoardDisplayMode.FIT,
    val transition: BoardScreenTransition = BoardScreenTransition.FADE,
    val burnInGuard: Boolean = false,
    val invertedColors: Boolean = false,
    val theme: BoardTheme = BoardTheme.EMERALD,
    val background: BoardBackgroundConfig = BoardBackgroundConfig(),
    val elements: List<BoardElement> = defaultElements(
        badge = "",
        title = "Welcome!",
        body = "Make yourself at home.",
        footer = "",
        theme = BoardTheme.EMERALD,
        animation = BoardAnimation.FADE_IN,
        alignment = BoardAlignment.CENTER,
        fontSize = BoardFontSize.STANDARD,
        timerMode = BoardTimerMode.NONE,
    ),
    val selectedElementId: String = "title",
    val timerMode: BoardTimerMode = BoardTimerMode.NONE,
    val countdownDurationSec: Int = 300,
    val targetTimeHour: Int = 18,
    val targetTimeMinute: Int = 0,
    val showProgressBar: Boolean = true,
    val timerWarnings: Boolean = true,
    val allowOvertime: Boolean = false,
    val timerFinishedText: String = "Time's Up!",
    val timerEndEpochMs: Long = 0L,
    val timerStartEpochMs: Long = 0L,
    val timerRunning: Boolean = false,
    val timerPausedRemainingSec: Int = 0,
    val showClockCorner: Boolean = false,
) {
    // Convenience synchronized accessors for top-level consumers & quick editor
    val badge: String get() = elementById("badge")?.text.orEmpty()
    val title: String get() = elementById("title")?.text.orEmpty()
    val body: String get() = elementById("body")?.text.orEmpty()
    val footer: String get() = elementById("footer")?.text.orEmpty()
    val animation: BoardAnimation get() = elementById("body")?.animation ?: elementById("title")?.animation ?: BoardAnimation.FADE_IN
    val alignment: BoardAlignment get() = elementById("title")?.alignment ?: BoardAlignment.CENTER
    val fontSize: BoardFontSize
        get() {
            val sp = elementById("title")?.fontSizeSp ?: 54f
            return when {
                sp <= 42f -> BoardFontSize.COMPACT
                sp <= 58f -> BoardFontSize.STANDARD
                sp <= 72f -> BoardFontSize.LARGE
                else -> BoardFontSize.JUMBO
            }
        }

    fun elementById(id: String): BoardElement? = elements.firstOrNull { it.id == id }

    fun selectedElement(): BoardElement? =
        elements.firstOrNull { it.id == selectedElementId } ?: elements.firstOrNull()

    fun updateElement(id: String, transform: (BoardElement) -> BoardElement): BoardConfig {
        val next = elements.map { if (it.id == id) transform(it) else it }
        return copy(elements = next)
    }

    fun updateRoleText(id: String, newText: String, defaultFactory: () -> BoardElement): BoardConfig {
        val exists = elements.any { it.id == id }
        val next = if (exists) {
            elements.map { el ->
                if (el.id == id) el.copy(text = newText, visible = newText.isNotBlank() || id == "title")
                else el
            }
        } else {
            elements + defaultFactory().copy(text = newText, visible = newText.isNotBlank())
        }
        return copy(elements = next)
    }

    fun applyTheme(newTheme: BoardTheme): BoardConfig {
        val nextBg = background.copy(
            startHex = newTheme.bgStartHex,
            midHex = newTheme.bgMidHex,
            endHex = newTheme.bgEndHex,
        )
        val nextElements = elements.map { el ->
            when {
                el.id == "badge" -> el.copy(
                    textColorHex = newTheme.accentHex,
                    pillColorHex = newTheme.accentHex,
                    borderColorHex = newTheme.accentHex,
                )
                el.id == "title" -> el.copy(textColorHex = newTheme.textHex)
                el.id == "body" || el.id == "footer" -> el.copy(textColorHex = newTheme.mutedHex)
                el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER ->
                    el.copy(textColorHex = newTheme.accentHex)
                el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.CLOCK ->
                    el.copy(textColorHex = newTheme.textHex)
                el.kind == BoardElementKind.SHAPE ->
                    el.copy(fillColorHex = newTheme.accentHex, borderColorHex = newTheme.accentHex)
                else -> el.copy(textColorHex = newTheme.textHex)
            }
        }
        return copy(theme = newTheme, invertedColors = false, background = nextBg, elements = nextElements)
    }

    fun withTimerMode(mode: BoardTimerMode): BoardConfig {
        val hasTimerEl = elements.any { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.TIMER }
        val nextElements = if (mode != BoardTimerMode.NONE && !hasTimerEl) {
            elements + BoardElement(
                id = "timer",
                kind = BoardElementKind.WIDGET,
                widgetKind = BoardWidgetKind.TIMER,
                name = "Timer",
                xPct = 0.5f,
                yPct = 0.28f,
                widthPct = 0.82f,
                fontFamily = BoardFontFamily.MONO,
                fontWeight = BoardFontWeight.BLACK,
                fontSizeSp = 86f,
                textColorHex = theme.accentHex,
                animation = BoardAnimation.NONE,
            )
        } else {
            elements.map { el ->
                if (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER) {
                    el.copy(visible = mode != BoardTimerMode.NONE)
                } else el
            }
        }
        return copy(timerMode = mode, elements = nextElements)
    }

    fun withInvertedColors(): BoardConfig {
        val nextInverted = !invertedColors
        val nextBg = background.copy(
            startHex = background.endHex,
            endHex = background.startHex,
        ).let { bg ->
            if (nextInverted) {
                bg.copy(startHex = "#F8FAFC", midHex = "#E2E8F0", endHex = "#CBD5E1")
            } else {
                bg.copy(startHex = theme.bgStartHex, midHex = theme.bgMidHex, endHex = theme.bgEndHex)
            }
        }
        val nextElements = elements.map { el ->
            if (nextInverted) {
                el.copy(
                    textColorHex = if (el.id == "badge" || el.widgetKind == BoardWidgetKind.TIMER) "#043730" else "#051612",
                    shadowEnabled = false,
                )
            } else {
                el.copy(
                    textColorHex = when {
                        el.id == "badge" || (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER) -> theme.accentHex
                        el.id == "body" || el.id == "footer" -> theme.mutedHex
                        else -> theme.textHex
                    },
                    shadowEnabled = true,
                )
            }
        }
        return copy(invertedColors = nextInverted, background = nextBg, elements = nextElements)
    }

    fun moveLayer(id: String, delta: Int): BoardConfig {
        val idx = elements.indexOfFirst { it.id == id }
        if (idx == -1) return this
        val target = (idx + delta).coerceIn(0, elements.lastIndex)
        if (target == idx) return this
        val mutable = elements.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(target, item)
        return copy(elements = mutable)
    }

    fun duplicateElement(id: String): BoardConfig {
        val orig = elementById(id) ?: return this
        val cloneId = "el_${UUID.randomUUID().toString().take(6)}"
        val clone = orig.copy(
            id = cloneId,
            name = "${orig.name} Copy",
            xPct = (orig.xPct + 0.04f).coerceIn(0.08f, 0.92f),
            yPct = (orig.yPct + 0.05f).coerceIn(0.08f, 0.92f),
        )
        return copy(elements = elements + clone, selectedElementId = cloneId)
    }

    fun removeElement(id: String): BoardConfig {
        if (elements.size <= 1) return this
        val next = elements.filterNot { it.id == id }
        val nextSel = if (selectedElementId == id) next.lastOrNull()?.id.orEmpty() else selectedElementId
        return copy(elements = next, selectedElementId = nextSel)
    }

    fun computeNextTargetEpochMs(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, targetTimeHour.coerceIn(0, 23))
            set(Calendar.MINUTE, targetTimeMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun formattedTargetTime(nowMs: Long = System.currentTimeMillis()): String {
        val h24 = targetTimeHour.coerceIn(0, 23)
        val m = targetTimeMinute.coerceIn(0, 59)
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        val targetMs = computeNextTargetEpochMs(nowMs)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val tgtCal = Calendar.getInstance().apply { timeInMillis = targetMs }
        val tomorrow = tgtCal.get(Calendar.DAY_OF_YEAR) != nowCal.get(Calendar.DAY_OF_YEAR) ||
            tgtCal.get(Calendar.YEAR) != nowCal.get(Calendar.YEAR)
        val timeStr = String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
        return if (tomorrow) "Tomorrow $timeStr" else timeStr
    }

    fun activateTimers(nowMs: Long = System.currentTimeMillis()): BoardConfig = when (timerMode) {
        BoardTimerMode.COUNTDOWN -> {
            val durSec = countdownDurationSec.coerceAtLeast(10)
            copy(
                timerEndEpochMs = nowMs + durSec * 1000L,
                timerStartEpochMs = nowMs,
                timerRunning = true,
                timerPausedRemainingSec = durSec,
            )
        }
        BoardTimerMode.COUNTDOWN_TO_TIME -> {
            val targetMs = computeNextTargetEpochMs(nowMs)
            val totalSec = ((targetMs - nowMs) / 1000L).toInt().coerceAtLeast(1)
            copy(
                countdownDurationSec = totalSec,
                timerEndEpochMs = targetMs,
                timerStartEpochMs = nowMs,
                timerRunning = true,
                timerPausedRemainingSec = totalSec,
            )
        }
        BoardTimerMode.STOPWATCH -> copy(
            timerStartEpochMs = nowMs,
            timerEndEpochMs = 0L,
            timerRunning = true,
            timerPausedRemainingSec = 0,
        )
        else -> copy(
            timerEndEpochMs = 0L,
            timerStartEpochMs = 0L,
            timerRunning = false,
            timerPausedRemainingSec = 0,
        )
    }

    fun hasDisplayableContent(): Boolean =
        elements.any { it.visible && (it.kind != BoardElementKind.TEXT || it.text.isNotBlank()) } ||
            timerMode != BoardTimerMode.NONE

    fun toJson() = BoardCodec.toJson(this)
    fun toJsonString(): String = toJson().toString()

    companion object {
        fun quick(
            badge: String = "",
            title: String = "Welcome!",
            body: String = "Make yourself at home.",
            footer: String = "",
            theme: BoardTheme = BoardTheme.EMERALD,
            animation: BoardAnimation = BoardAnimation.FADE_IN,
            alignment: BoardAlignment = BoardAlignment.CENTER,
            fontSize: BoardFontSize = BoardFontSize.STANDARD,
            timerMode: BoardTimerMode = BoardTimerMode.NONE,
            countdownDurationSec: Int = 300,
            targetTimeHour: Int = 18,
            targetTimeMinute: Int = 0,
            showProgressBar: Boolean = true,
            timerWarnings: Boolean = true,
            allowOvertime: Boolean = false,
            timerFinishedText: String = "Time's Up!",
            showClockCorner: Boolean = false,
            qrPayload: String = "",
            ledGrid: Boolean = false,
            burnInGuard: Boolean = false,
        ): BoardConfig {
            val baseEls = defaultElements(
                badge = badge,
                title = title,
                body = body,
                footer = footer,
                theme = theme,
                animation = animation,
                alignment = alignment,
                fontSize = fontSize,
                timerMode = timerMode,
            ).toMutableList()
            if (qrPayload.isNotBlank()) {
                baseEls.add(
                    BoardElement(
                        id = "qr_join",
                        kind = BoardElementKind.WIDGET,
                        widgetKind = BoardWidgetKind.QR_CODE,
                        name = "Join QR",
                        xPct = 0.84f,
                        yPct = 0.72f,
                        widthPct = 0.22f,
                        text = "Scan to Join",
                        textColorHex = theme.textHex,
                        pillColorHex = "#FFFFFF",
                        animation = BoardAnimation.FADE_IN,
                    ).withQrPayload(qrPayload),
                )
            }
            return BoardConfig(
                theme = theme,
                background = BoardBackgroundConfig(
                    type = BoardBackgroundType.RADIAL_GRADIENT,
                    startHex = theme.bgStartHex,
                    midHex = theme.bgMidHex,
                    endHex = theme.bgEndHex,
                    ledGridEnabled = ledGrid,
                ),
                elements = baseEls,
                burnInGuard = burnInGuard,
                timerMode = timerMode,
                countdownDurationSec = countdownDurationSec,
                targetTimeHour = targetTimeHour,
                targetTimeMinute = targetTimeMinute,
                showProgressBar = showProgressBar,
                timerWarnings = timerWarnings,
                allowOvertime = allowOvertime,
                timerFinishedText = timerFinishedText,
                showClockCorner = showClockCorner,
            )
        }

        fun defaultElements(
            badge: String,
            title: String,
            body: String,
            footer: String,
            theme: BoardTheme,
            animation: BoardAnimation,
            alignment: BoardAlignment,
            fontSize: BoardFontSize,
            timerMode: BoardTimerMode,
        ): List<BoardElement> {
            val titleSp = when (fontSize) {
                BoardFontSize.COMPACT -> 38f
                BoardFontSize.STANDARD -> 54f
                BoardFontSize.LARGE -> 66f
                BoardFontSize.JUMBO -> 82f
            }
            val bodySp = when (fontSize) {
                BoardFontSize.COMPACT -> 22f
                BoardFontSize.STANDARD -> 28f
                BoardFontSize.LARGE -> 34f
                BoardFontSize.JUMBO -> 40f
            }
            val hasTimer = timerMode != BoardTimerMode.NONE
            val xPos = when (alignment) {
                BoardAlignment.LEFT -> 0.46f
                BoardAlignment.CENTER -> 0.5f
                BoardAlignment.RIGHT -> 0.54f
            }
            return buildList {
                add(
                    BoardElement(
                        id = "badge",
                        kind = BoardElementKind.TEXT,
                        name = "Badge",
                        visible = badge.isNotBlank(),
                        xPct = xPos,
                        yPct = if (hasTimer) 0.14f else 0.22f,
                        widthPct = 0.48f,
                        text = badge,
                        fontFamily = BoardFontFamily.MONO,
                        fontWeight = BoardFontWeight.BLACK,
                        fontSizeSp = 17f,
                        letterSpacingEm = 0.16f,
                        alignment = alignment,
                        textColorHex = theme.accentHex,
                        pillEnabled = true,
                        pillColorHex = theme.accentHex,
                        pillOpacity = 0.18f,
                        pillRadiusDp = 99f,
                        animation = if (animation == BoardAnimation.MARQUEE) BoardAnimation.FADE_IN else animation,
                    ),
                )
                if (hasTimer) {
                    add(
                        BoardElement(
                            id = "timer",
                            kind = BoardElementKind.WIDGET,
                            widgetKind = BoardWidgetKind.TIMER,
                            name = "Timer",
                            visible = true,
                            xPct = xPos,
                            yPct = 0.34f,
                            widthPct = 0.82f,
                            fontFamily = BoardFontFamily.MONO,
                            fontWeight = BoardFontWeight.BLACK,
                            fontSizeSp = if (timerMode == BoardTimerMode.CLOCK) 104f else 88f,
                            alignment = alignment,
                            textColorHex = theme.accentHex,
                            animation = if (animation == BoardAnimation.PULSE_GLOW) BoardAnimation.PULSE_GLOW else BoardAnimation.NONE,
                        ),
                    )
                }
                add(
                    BoardElement(
                        id = "title",
                        kind = BoardElementKind.TEXT,
                        name = "Headline",
                        visible = true,
                        xPct = xPos,
                        yPct = if (hasTimer) 0.58f else 0.44f,
                        widthPct = 0.86f,
                        text = title,
                        fontFamily = BoardFontFamily.DISPLAY,
                        fontWeight = BoardFontWeight.BLACK,
                        fontSizeSp = titleSp,
                        letterSpacingEm = -0.02f,
                        lineHeightMult = 1.08f,
                        alignment = alignment,
                        textColorHex = theme.textHex,
                        animation = if (animation == BoardAnimation.MARQUEE) BoardAnimation.FADE_IN else animation,
                    ),
                )
                add(
                    BoardElement(
                        id = "body",
                        kind = BoardElementKind.TEXT,
                        name = "Message",
                        visible = body.isNotBlank(),
                        xPct = xPos,
                        yPct = if (hasTimer) 0.74f else 0.62f,
                        widthPct = 0.82f,
                        text = body,
                        fontFamily = BoardFontFamily.SANS,
                        fontWeight = BoardFontWeight.SEMIBOLD,
                        fontSizeSp = bodySp,
                        lineHeightMult = 1.32f,
                        alignment = alignment,
                        textColorHex = theme.mutedHex,
                        animation = animation,
                    ),
                )
                add(
                    BoardElement(
                        id = "footer",
                        kind = BoardElementKind.TEXT,
                        name = "Footer",
                        visible = footer.isNotBlank(),
                        xPct = xPos,
                        yPct = 0.88f,
                        widthPct = 0.80f,
                        text = footer,
                        fontFamily = BoardFontFamily.MONO,
                        fontWeight = BoardFontWeight.MEDIUM,
                        fontSizeSp = 18f,
                        alignment = alignment,
                        textColorHex = theme.mutedHex,
                        animation = BoardAnimation.FADE_IN,
                    ),
                )
            }
        }

        fun fromJson(obj: org.json.JSONObject?): BoardConfig = BoardCodec.fromJson(obj)
        fun fromJsonString(raw: String): BoardConfig? = BoardCodec.fromJsonString(raw)
    }
}

data class BoardPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val config: BoardConfig,
    val isBuiltIn: Boolean = false,
) {
    fun toJson() = BoardCodec.presetToJson(this)

    companion object {
        fun builtInPresets(localIp: String, serverPort: Int, syncCode: String): List<BoardPreset> {
            val nextHour = (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1) % 24
            return listOf(
                BoardPreset(
                    id = "builtin_welcome",
                    name = "Welcome",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "WELCOME",
                        title = "Welcome!",
                        body = "Make yourself at home.",
                        footer = "LanCast Display",
                        theme = BoardTheme.EMERALD,
                        animation = BoardAnimation.FADE_IN,
                        fontSize = BoardFontSize.LARGE,
                        showClockCorner = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_until",
                    name = "Until Time",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "TARGET TIME",
                        title = "Session Ends Soon",
                        body = "Wrap up your final notes and questions.",
                        theme = BoardTheme.MIDNIGHT,
                        animation = BoardAnimation.FADE_IN,
                        fontSize = BoardFontSize.LARGE,
                        timerMode = BoardTimerMode.COUNTDOWN_TO_TIME,
                        targetTimeHour = nextHour,
                        targetTimeMinute = 0,
                        showProgressBar = true,
                        timerWarnings = true,
                        timerFinishedText = "Session Complete",
                        showClockCorner = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_stage",
                    name = "Stage Timer",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "ON STAGE",
                        title = "Keynote Speaker",
                        body = "Watch the bar for remaining time.",
                        theme = BoardTheme.EMERALD,
                        animation = BoardAnimation.NONE,
                        fontSize = BoardFontSize.JUMBO,
                        timerMode = BoardTimerMode.COUNTDOWN,
                        countdownDurationSec = 600,
                        showProgressBar = true,
                        timerWarnings = true,
                        allowOvertime = true,
                        timerFinishedText = "Overtime",
                        showClockCorner = true,
                        ledGrid = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_break",
                    name = "5-Min Break",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "BRB",
                        title = "Short Break",
                        body = "Grab a coffee — we'll be right back.",
                        theme = BoardTheme.SUNSET,
                        animation = BoardAnimation.PULSE_GLOW,
                        fontSize = BoardFontSize.LARGE,
                        timerMode = BoardTimerMode.COUNTDOWN,
                        countdownDurationSec = 300,
                        showProgressBar = true,
                        timerWarnings = true,
                        timerFinishedText = "We're Back!",
                    ),
                ),
                BoardPreset(
                    id = "builtin_wifi",
                    name = "Join QR",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "WI-FI SCREEN",
                        title = "Join This Display",
                        body = "Pairing Code: $syncCode\nhttp://$localIp:$serverPort/watch",
                        footer = "Scan QR or open /watch on any screen",
                        theme = BoardTheme.EMERALD,
                        animation = BoardAnimation.FADE_IN,
                        alignment = BoardAlignment.LEFT,
                        fontSize = BoardFontSize.STANDARD,
                        qrPayload = "http://$localIp:$serverPort/watch",
                    ),
                ),
                BoardPreset(
                    id = "builtin_qa",
                    name = "Live Ticker",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "LIVE",
                        title = "Open Q&A Session",
                        body = "Drop a question anytime — live announcements scrolling across the display!",
                        theme = BoardTheme.NEON_ROSE,
                        animation = BoardAnimation.MARQUEE,
                        fontSize = BoardFontSize.LARGE,
                        timerMode = BoardTimerMode.STOPWATCH,
                    ),
                ),
                BoardPreset(
                    id = "builtin_clock",
                    name = "Ambient Clock",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "NOW",
                        title = "",
                        body = "",
                        footer = "Burn-in guard active",
                        theme = BoardTheme.AMBER_GOLD,
                        animation = BoardAnimation.PULSE_GLOW,
                        fontSize = BoardFontSize.JUMBO,
                        timerMode = BoardTimerMode.CLOCK,
                        burnInGuard = true,
                        ledGrid = true,
                    ),
                ),
            )
        }

        fun serializeList(presets: List<BoardPreset>): String = BoardCodec.serializePresets(presets)
        fun deserializeList(raw: String): List<BoardPreset> = BoardCodec.deserializePresets(raw)
    }
}
