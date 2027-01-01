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
    val secondaryAccentHex: String,
    val textHex: String,
    val mutedHex: String,
) {
    EMERALD("Emerald", "#084D3F", "#052B23", "#02100D", "#01E1A4", "#38BDF8", "#ECFFF9", "#8BE0C8"),
    MIDNIGHT("Midnight", "#11326D", "#091B3D", "#030916", "#38BDF8", "#A78BFA", "#F0F9FF", "#93C5FD"),
    SUNSET("Sunset", "#6B2014", "#3B1012", "#120407", "#FF8A4C", "#F43F5E", "#FFF7ED", "#FDBA74"),
    NEON_ROSE("Rose", "#5E123E", "#2F0921", "#10030B", "#FF2D55", "#FACC15", "#FFF1F5", "#FDA4AF"),
    AMBER_GOLD("Amber", "#4B3707", "#261B04", "#0D0901", "#FACC15", "#FB7185", "#FEFCE8", "#FDE047"),
    MINIMAL_LIGHT("Paper", "#F8FAFC", "#EFF4F8", "#DCE6F0", "#008764", "#0284C7", "#043730", "#475569"),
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

/**
 * Type 2A: Continuous looping background animation rendered smoothly on phone preview and receiver.
 */
enum class BoardBgAnimation(val label: String) {
    NONE("Static"),
    MOVING_BLURS("Glass Blurs"),
    M3_SHAPES("M3 Shapes"),
    BOKEH_GLOW("Bokeh"),
    GRID_DRIFT("Grid Drift"),
    PULSE_WAVE("Pulse Wave"),
    ;

    companion object {
        fun fromName(raw: String?): BoardBgAnimation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class BoardFontFamily(val label: String, val cssFamily: String) {
    CLASSIC("Classic", "-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif"),
    SANS("Jakarta", "'Plus Jakarta Sans', 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif"),
    ROUNDED("Outfit", "'Outfit', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"),
    DISPLAY("Grotesk", "'Space Grotesk', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"),
    SERIF("Playfair", "'Playfair Display', Georgia, 'Times New Roman', serif"),
    SCRIPT("Pacifico", "'Pacifico', 'Brush Script MT', cursive"),
    POSTER("Bebas", "'Bebas Neue', Impact, 'Arial Narrow', sans-serif"),
    MONO("Mono", "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace"),
    ;

    companion object {
        fun fromName(raw: String?): BoardFontFamily =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLASSIC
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

/**
 * Type 1: Opening / entrance animation played once when a board opens or switches live.
 */
enum class BoardOpenAnimation(val label: String) {
    NONE("Instant"),
    FADE_IN("Fade"),
    SLIDE_UP("Slide Up"),
    ZOOM_IN("Zoom In"),
    POP_BOUNCE("Bounce"),
    WIPE_REVEAL("Wipe"),
    TYPEWRITER("Typewriter"),
    FLIP_IN("Flip In"),
    ;

    companion object {
        fun fromName(raw: String?): BoardOpenAnimation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FADE_IN
    }
}

/**
 * Type 2B: Continuous looping text/element animation after the opening animation finishes.
 */
enum class BoardLoopTextAnimation(val label: String) {
    NONE("Still"),
    FLOAT("Float"),
    PULSE_GLOW("Pulse"),
    SHIMMER("Shimmer"),
    MARQUEE("Marquee"),
    JIGGLE("Jiggle"),
    RAINBOW("Rainbow"),
    ;

    companion object {
        fun fromName(raw: String?): BoardLoopTextAnimation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

/**
 * Legacy combined animation enum kept for backward-compatible JSON / presets.
 */
enum class BoardAnimation(val label: String) {
    NONE("Static"),
    FADE_IN("Fade"),
    SLIDE_UP("Slide"),
    ZOOM_IN("Zoom"),
    PULSE_GLOW("Pulse"),
    TYPEWRITER("Type"),
    MARQUEE("Marquee"),
    ;

    fun toOpenAnimation(): BoardOpenAnimation = when (this) {
        NONE -> BoardOpenAnimation.NONE
        FADE_IN -> BoardOpenAnimation.FADE_IN
        SLIDE_UP -> BoardOpenAnimation.SLIDE_UP
        ZOOM_IN -> BoardOpenAnimation.ZOOM_IN
        PULSE_GLOW -> BoardOpenAnimation.FADE_IN
        TYPEWRITER -> BoardOpenAnimation.TYPEWRITER
        MARQUEE -> BoardOpenAnimation.NONE
    }

    fun toLoopTextAnimation(): BoardLoopTextAnimation = when (this) {
        PULSE_GLOW -> BoardLoopTextAnimation.PULSE_GLOW
        MARQUEE -> BoardLoopTextAnimation.MARQUEE
        else -> BoardLoopTextAnimation.NONE
    }

    companion object {
        fun fromName(raw: String?): BoardAnimation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FADE_IN

        fun fromDual(open: BoardOpenAnimation, loop: BoardLoopTextAnimation): BoardAnimation = when {
            loop == BoardLoopTextAnimation.MARQUEE -> MARQUEE
            loop == BoardLoopTextAnimation.PULSE_GLOW -> PULSE_GLOW
            open == BoardOpenAnimation.NONE -> NONE
            open == BoardOpenAnimation.SLIDE_UP -> SLIDE_UP
            open == BoardOpenAnimation.ZOOM_IN || open == BoardOpenAnimation.POP_BOUNCE -> ZOOM_IN
            open == BoardOpenAnimation.TYPEWRITER -> TYPEWRITER
            else -> FADE_IN
        }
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
    EMBED_LINK("Embed Link"),
    INFO_CARD("Info Card"),
    AGENDA("Agenda"),
    PROGRESS("Progress"),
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
    val loopAnimation: BoardBgAnimation = BoardBgAnimation.NONE,
    val motionSpeed: Float = 1.0f,
    val glassEnabled: Boolean = false,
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
    val fontFamily: BoardFontFamily = BoardFontFamily.CLASSIC,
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
    val embedUrl: String = "",
    val embedLabel: String = "",
    val showEmbedChrome: Boolean = true,
    val progressPct: Int = 65,
    val animation: BoardAnimation = BoardAnimation.FADE_IN,
    val openAnimation: BoardOpenAnimation = BoardOpenAnimation.FADE_IN,
    val loopTextAnimation: BoardLoopTextAnimation = BoardLoopTextAnimation.NONE,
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

    fun withDualAnimation(
        open: BoardOpenAnimation = openAnimation,
        loop: BoardLoopTextAnimation = loopTextAnimation,
    ): BoardElement = copy(
        openAnimation = open,
        loopTextAnimation = loop,
        animation = BoardAnimation.fromDual(open, loop),
    )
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

object BoardEmbedHelper {
    private val BARE_HOST_REGEX = Regex("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(/.*)?$")
    private val SLIDES_ID_REGEX = Regex("docs\\.google\\.com/presentation/d/([A-Za-z0-9_-]+)")
    private val DOCS_ID_REGEX = Regex("docs\\.google\\.com/document/d/([A-Za-z0-9_-]+)")
    private val SHEETS_ID_REGEX = Regex("docs\\.google\\.com/spreadsheets/d/([A-Za-z0-9_-]+)")
    private val YT_WATCH_REGEX = Regex("(?:youtube\\.com/(?:watch\\?.*v=|shorts/|live/)|youtu\\.be/)([A-Za-z0-9_-]{6,})")
    private val VIMEO_REGEX = Regex("vimeo\\.com/(?:video/)?(\\d+)")

    fun isSafeHttpUrl(url: String): Boolean {
        val s = url.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return false
        val lower = s.lowercase(Locale.US)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        return runCatching {
            val u = java.net.URI(s)
            val scheme = u.scheme?.lowercase(Locale.US)
            (scheme == "https" || scheme == "http") && !u.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun toEmbedUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("javascript:") || lower.startsWith("data:") ||
            lower.startsWith("file:") || lower.startsWith("vbscript:") ||
            lower.startsWith("blob:")
        ) {
            return ""
        }
        val candidate = if (!trimmed.contains("://") && BARE_HOST_REGEX.matches(trimmed)) {
            "https://$trimmed"
        } else {
            trimmed
        }
        if (!isSafeHttpUrl(candidate)) return ""
        val normLower = candidate.lowercase(Locale.US)

        if (normLower.contains("docs.google.com/presentation/d/") && !normLower.contains("/embed")) {
            val id = SLIDES_ID_REGEX.find(candidate)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) {
                return "https://docs.google.com/presentation/d/$id/embed?start=false&loop=false&delayms=5000"
            }
        }
        if (normLower.contains("docs.google.com/document/d/") && !normLower.contains("/preview")) {
            val id = DOCS_ID_REGEX.find(candidate)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) {
                return "https://docs.google.com/document/d/$id/preview"
            }
        }
        if (normLower.contains("docs.google.com/spreadsheets/d/") && !normLower.contains("/preview")) {
            val id = SHEETS_ID_REGEX.find(candidate)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) {
                return "https://docs.google.com/spreadsheets/d/$id/preview"
            }
        }
        if ((normLower.contains("youtube.com/") || normLower.contains("youtu.be/")) && !normLower.contains("/embed/")) {
            val id = YT_WATCH_REGEX.find(candidate)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) {
                return "https://www.youtube.com/embed/$id?rel=0&modestbranding=1"
            }
        }
        if (normLower.contains("vimeo.com/") && !normLower.contains("player.vimeo.com/")) {
            val id = VIMEO_REGEX.find(candidate)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) {
                return "https://player.vimeo.com/video/$id"
            }
        }
        if (normLower.contains("figma.com/") && !normLower.contains("figma.com/embed")) {
            val encoded = java.net.URLEncoder.encode(candidate, "UTF-8")
            return "https://www.figma.com/embed?embed_host=lancast&url=$encoded"
        }
        return candidate
    }

    fun detectProvider(url: String): String {
        val lower = url.lowercase(Locale.US)
        return when {
            lower.contains("docs.google.com/presentation") -> "GOOGLE SLIDES"
            lower.contains("docs.google.com/document") -> "GOOGLE DOCS"
            lower.contains("docs.google.com/spreadsheets") -> "GOOGLE SHEETS"
            lower.contains("onedrive.live.com") || lower.contains("1drv.ms") || lower.contains("sharepoint.com") || lower.contains("office.com") -> "ONEDRIVE"
            lower.contains("youtube.com") || lower.contains("youtu.be") -> "YOUTUBE"
            lower.contains("vimeo.com") -> "VIMEO"
            lower.contains("figma.com") -> "FIGMA"
            else -> "WEB EMBED"
        }
    }

    fun extractDomain(url: String): String {
        if (!isSafeHttpUrl(url)) return ""
        return runCatching {
            java.net.URI(url).host?.removePrefix("www.").orEmpty()
        }.getOrDefault("")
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
    val zoomScale: Float = 1f,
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
                yPct = 0.30f,
                widthPct = 0.82f,
                fontFamily = BoardFontFamily.MONO,
                fontWeight = BoardFontWeight.BLACK,
                fontSizeSp = 86f,
                textColorHex = theme.accentHex,
                animation = BoardAnimation.NONE,
                openAnimation = BoardOpenAnimation.ZOOM_IN,
                loopTextAnimation = BoardLoopTextAnimation.NONE,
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

    fun themeSwatches(): List<String> = linkedSetOf(
        theme.accentHex,
        theme.secondaryAccentHex,
        theme.textHex,
        theme.mutedHex,
        "#FFFFFF",
        "#FACC15",
        "#FF8A4C",
        "#FF2D55",
        "#0F172A",
    ).map { it.uppercase(Locale.US) }

    fun matchesPreset(preset: BoardPreset): Boolean {
        val p = preset.config
        if (theme != p.theme || timerMode != p.timerMode) return false
        if (background.loopAnimation != p.background.loopAnimation) return false
        if (title != p.title) return false
        val tEl = elementById("title")
        val pTitle = p.elementById("title")
        if (tEl?.openAnimation != pTitle?.openAnimation) return false
        if (tEl?.loopTextAnimation != pTitle?.loopTextAnimation) return false
        return true
    }

    fun withAddedQrSplit(qrPayload: String, qrCaption: String = "Scan to Join"): BoardConfig {
        val roleIds = setOf("badge", "title", "body", "footer", "timer")
        val existingQr = elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
        val nextElements = elements.map { el ->
            when {
                existingQr != null && el.id == existingQr.id -> el.withQrPayload(qrPayload).copy(
                    text = qrCaption,
                    xPct = 0.78f,
                    yPct = 0.50f,
                    widthPct = 0.24f,
                    visible = true,
                    loopTextAnimation = BoardLoopTextAnimation.NONE,
                )
                el.id in roleIds && el.alignment == BoardAlignment.CENTER -> el.copy(
                    xPct = 0.34f,
                    widthPct = if (el.id == "badge") 0.44f else 0.50f,
                    alignment = BoardAlignment.LEFT,
                )
                else -> el
            }
        }
        return if (existingQr != null) {
            copy(elements = nextElements, selectedElementId = existingQr.id)
        } else {
            val id = "qr_${UUID.randomUUID().toString().take(5)}"
            val qrEl = BoardElement(
                id = id,
                kind = BoardElementKind.WIDGET,
                widgetKind = BoardWidgetKind.QR_CODE,
                name = "QR Code",
                xPct = 0.78f,
                yPct = 0.50f,
                widthPct = 0.24f,
                text = qrCaption,
                textColorHex = theme.textHex,
                pillColorHex = "#FFFFFF",
                animation = BoardAnimation.FADE_IN,
                openAnimation = BoardOpenAnimation.ZOOM_IN,
                loopTextAnimation = BoardLoopTextAnimation.NONE,
            ).withQrPayload(qrPayload)
            copy(elements = nextElements + qrEl, selectedElementId = id)
        }
    }

    fun withEmbedPresentation(rawUrl: String, label: String = ""): BoardConfig {
        val embedUrl = BoardEmbedHelper.toEmbedUrl(rawUrl)
        if (embedUrl.isBlank()) return this
        val provider = BoardEmbedHelper.detectProvider(embedUrl)
        val cleanLabel = label.trim().ifBlank {
            when (provider) {
                "GOOGLE SLIDES" -> "Google Slides Deck"
                "GOOGLE DOCS" -> "Google Doc"
                "GOOGLE SHEETS" -> "Google Sheet"
                "ONEDRIVE" -> "OneDrive Presentation"
                "YOUTUBE" -> "YouTube Video"
                "VIMEO" -> "Vimeo Video"
                "FIGMA" -> "Figma Prototype"
                else -> BoardEmbedHelper.extractDomain(embedUrl).ifBlank { "Live Embed" }
            }
        }
        val existingEmbed = elements.firstOrNull {
            it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.EMBED_LINK
        }
        val updatedElements = elements.map { el ->
            when {
                existingEmbed != null && el.id == existingEmbed.id -> el.copy(
                    visible = true,
                    embedUrl = embedUrl,
                    embedLabel = cleanLabel,
                    xPct = 0.5f,
                    yPct = 0.55f,
                    widthPct = 0.88f,
                    heightPct = 0.72f,
                    loopTextAnimation = BoardLoopTextAnimation.NONE,
                )
                el.id == "title" -> el.copy(
                    text = cleanLabel,
                    visible = true,
                    xPct = 0.5f,
                    yPct = 0.11f,
                    widthPct = 0.76f,
                    fontSizeSp = 34f,
                    alignment = BoardAlignment.CENTER,
                )
                el.id == "badge" || el.id == "body" || el.id == "footer" -> el.copy(visible = false)
                else -> el
            }
        }
        return if (existingEmbed != null) {
            copy(
                elements = updatedElements,
                timerMode = BoardTimerMode.NONE,
                showClockCorner = true,
                selectedElementId = existingEmbed.id,
            )
        } else {
            val id = "embed_${UUID.randomUUID().toString().take(5)}"
            val embedEl = BoardElement(
                id = id,
                kind = BoardElementKind.WIDGET,
                widgetKind = BoardWidgetKind.EMBED_LINK,
                name = "Embed Link",
                visible = true,
                xPct = 0.5f,
                yPct = 0.55f,
                widthPct = 0.88f,
                heightPct = 0.72f,
                textColorHex = theme.textHex,
                embedUrl = embedUrl,
                embedLabel = cleanLabel,
                showEmbedChrome = true,
                openAnimation = BoardOpenAnimation.ZOOM_IN,
                loopTextAnimation = BoardLoopTextAnimation.NONE,
            )
            copy(
                elements = updatedElements + embedEl,
                timerMode = BoardTimerMode.NONE,
                showClockCorner = true,
                selectedElementId = id,
            )
        }
    }

    fun withInvertedColors(): BoardConfig {
        val nextInverted = !invertedColors
        val lightInk = if (theme == BoardTheme.EMERALD) "#043730" else "#0F172A"
        val lightMuted = if (theme == BoardTheme.EMERALD) "#1E4D43" else "#334155"
        val nextBg = if (nextInverted) {
            background.copy(startHex = "#F8FAFC", midHex = "#EEF2F6", endHex = "#DCE6F0")
        } else {
            background.copy(startHex = theme.bgStartHex, midHex = theme.bgMidHex, endHex = theme.bgEndHex)
        }
        val nextElements = elements.map { el ->
            if (el.kind == BoardElementKind.SHAPE) {
                el
            } else if (nextInverted) {
                el.copy(
                    textColorHex = when {
                        el.id == "badge" || (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER) ->
                            if (theme == BoardTheme.MINIMAL_LIGHT) theme.accentHex else lightInk
                        el.id == "body" || el.id == "footer" -> lightMuted
                        else -> lightInk
                    },
                )
            } else {
                el.copy(
                    textColorHex = when {
                        el.id == "badge" || (el.kind == BoardElementKind.WIDGET && el.widgetKind == BoardWidgetKind.TIMER) -> theme.accentHex
                        el.id == "body" || el.id == "footer" -> theme.mutedHex
                        else -> theme.textHex
                    },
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
            openAnimation: BoardOpenAnimation? = null,
            loopTextAnimation: BoardLoopTextAnimation? = null,
            bodyLoopAnimation: BoardLoopTextAnimation? = null,
            bgAnimation: BoardBgAnimation = BoardBgAnimation.NONE,
            motionSpeed: Float = 1.0f,
            glassEnabled: Boolean = false,
            alignment: BoardAlignment = BoardAlignment.CENTER,
            fontSize: BoardFontSize = BoardFontSize.STANDARD,
            badgeFontFamily: BoardFontFamily = BoardFontFamily.MONO,
            titleFontFamily: BoardFontFamily = BoardFontFamily.CLASSIC,
            bodyFontFamily: BoardFontFamily = BoardFontFamily.SANS,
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
            qrCaption: String = "Scan to Join",
            ledGrid: Boolean = false,
            burnInGuard: Boolean = false,
            glassCard: Boolean = false,
            invertedColors: Boolean = false,
        ): BoardConfig {
            val resolvedOpen = openAnimation ?: animation.toOpenAnimation()
            val resolvedTitleLoop = loopTextAnimation ?: if (animation == BoardAnimation.MARQUEE) {
                BoardLoopTextAnimation.NONE
            } else {
                animation.toLoopTextAnimation()
            }
            val resolvedBodyLoop = bodyLoopAnimation ?: animation.toLoopTextAnimation()

            val hasQr = qrPayload.isNotBlank()
            val baseEls = defaultElements(
                badge = badge,
                title = title,
                body = body,
                footer = footer,
                theme = theme,
                animation = animation,
                openAnimation = resolvedOpen,
                titleLoopAnimation = resolvedTitleLoop,
                bodyLoopAnimation = resolvedBodyLoop,
                alignment = alignment,
                fontSize = fontSize,
                badgeFontFamily = badgeFontFamily,
                titleFontFamily = titleFontFamily,
                bodyFontFamily = bodyFontFamily,
                timerMode = timerMode,
                glassEnabled = glassEnabled || glassCard,
                hasSideQr = hasQr && alignment != BoardAlignment.RIGHT,
            ).toMutableList()

            if (glassCard) {
                val hasTimer = timerMode != BoardTimerMode.NONE
                val cardW = if (hasQr) 0.90f else 0.84f
                val cardH = when {
                    hasTimer -> 0.78f
                    body.isNotBlank() && footer.isNotBlank() -> 0.72f
                    body.isNotBlank() -> 0.64f
                    else -> 0.52f
                }
                baseEls.add(
                    0,
                    BoardElement(
                        id = "glass_backdrop",
                        kind = BoardElementKind.SHAPE,
                        shapeType = BoardShapeType.ROUNDED_RECT,
                        name = "Glass Card",
                        visible = true,
                        xPct = 0.5f,
                        yPct = 0.50f,
                        widthPct = cardW,
                        heightPct = cardH,
                        fillColorHex = "#FFFFFF",
                        fillOpacity = if (theme == BoardTheme.MINIMAL_LIGHT) 0.56f else 0.11f,
                        borderColorHex = theme.accentHex,
                        borderWidthPx = 1.6f,
                        openAnimation = BoardOpenAnimation.ZOOM_IN,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
                    ),
                )
            }

            if (hasQr) {
                baseEls.add(
                    BoardElement(
                        id = "qr_join",
                        kind = BoardElementKind.WIDGET,
                        widgetKind = BoardWidgetKind.QR_CODE,
                        name = "QR Code",
                        xPct = if (alignment == BoardAlignment.RIGHT) 0.22f else 0.78f,
                        yPct = 0.50f,
                        widthPct = 0.24f,
                        text = qrCaption,
                        textColorHex = theme.textHex,
                        pillColorHex = "#FFFFFF",
                        animation = BoardAnimation.FADE_IN,
                        openAnimation = BoardOpenAnimation.ZOOM_IN,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
                    ).withQrPayload(qrPayload),
                )
            }

            return BoardConfig(
                theme = theme,
                invertedColors = invertedColors,
                background = BoardBackgroundConfig(
                    type = BoardBackgroundType.RADIAL_GRADIENT,
                    startHex = theme.bgStartHex,
                    midHex = theme.bgMidHex,
                    endHex = theme.bgEndHex,
                    ledGridEnabled = ledGrid,
                    loopAnimation = bgAnimation,
                    motionSpeed = motionSpeed,
                    glassEnabled = glassEnabled || glassCard,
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
            openAnimation: BoardOpenAnimation = animation.toOpenAnimation(),
            titleLoopAnimation: BoardLoopTextAnimation = if (animation == BoardAnimation.MARQUEE) BoardLoopTextAnimation.NONE else animation.toLoopTextAnimation(),
            bodyLoopAnimation: BoardLoopTextAnimation = animation.toLoopTextAnimation(),
            badgeFontFamily: BoardFontFamily = BoardFontFamily.MONO,
            titleFontFamily: BoardFontFamily = BoardFontFamily.CLASSIC,
            bodyFontFamily: BoardFontFamily = BoardFontFamily.SANS,
            glassEnabled: Boolean = false,
            hasSideQr: Boolean = false,
        ): List<BoardElement> {
            val titleSp = when (fontSize) {
                BoardFontSize.COMPACT -> 44f
                BoardFontSize.STANDARD -> 60f
                BoardFontSize.LARGE -> 74f
                BoardFontSize.JUMBO -> 90f
            }
            val bodySp = when (fontSize) {
                BoardFontSize.COMPACT -> 22f
                BoardFontSize.STANDARD -> 29f
                BoardFontSize.LARGE -> 34f
                BoardFontSize.JUMBO -> 40f
            }
            val hasTimer = timerMode != BoardTimerMode.NONE
            val xPos = when {
                hasSideQr -> 0.34f
                alignment == BoardAlignment.LEFT -> 0.36f
                alignment == BoardAlignment.RIGHT -> 0.64f
                else -> 0.5f
            }
            val textWidth = when {
                hasSideQr -> 0.50f
                alignment == BoardAlignment.CENTER -> 0.84f
                else -> 0.56f
            }
            val isLightTheme = theme == BoardTheme.MINIMAL_LIGHT
            val letterSpacing = when (titleFontFamily) {
                BoardFontFamily.POSTER -> 0.04f
                BoardFontFamily.SCRIPT -> 0.01f
                BoardFontFamily.SERIF -> -0.01f
                else -> -0.025f
            }
            return buildList {
                add(
                    BoardElement(
                        id = "badge",
                        kind = BoardElementKind.TEXT,
                        name = "Badge",
                        visible = badge.isNotBlank(),
                        xPct = xPos,
                        yPct = if (hasTimer) 0.14f else 0.21f,
                        widthPct = if (hasSideQr) 0.44f else if (alignment == BoardAlignment.CENTER) 0.54f else 0.46f,
                        text = badge,
                        fontFamily = badgeFontFamily,
                        fontWeight = BoardFontWeight.BLACK,
                        fontSizeSp = 17f,
                        letterSpacingEm = 0.16f,
                        alignment = alignment,
                        textColorHex = theme.accentHex,
                        shadowEnabled = !isLightTheme,
                        pillEnabled = true,
                        pillColorHex = theme.accentHex,
                        pillOpacity = if (glassEnabled) 0.26f else 0.18f,
                        pillRadiusDp = 99f,
                        animation = if (animation == BoardAnimation.MARQUEE) BoardAnimation.FADE_IN else animation,
                        openAnimation = openAnimation,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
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
                            fontSizeSp = if (timerMode == BoardTimerMode.CLOCK) 106f else 90f,
                            alignment = alignment,
                            textColorHex = theme.accentHex,
                            shadowEnabled = !isLightTheme,
                            animation = if (animation == BoardAnimation.PULSE_GLOW) BoardAnimation.PULSE_GLOW else BoardAnimation.NONE,
                            openAnimation = BoardOpenAnimation.ZOOM_IN,
                            loopTextAnimation = if (titleLoopAnimation == BoardLoopTextAnimation.PULSE_GLOW) BoardLoopTextAnimation.PULSE_GLOW else BoardLoopTextAnimation.NONE,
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
                        yPct = if (hasTimer) 0.57f else 0.41f,
                        widthPct = textWidth,
                        text = title,
                        fontFamily = titleFontFamily,
                        fontWeight = BoardFontWeight.BLACK,
                        fontSizeSp = titleSp,
                        letterSpacingEm = letterSpacing,
                        lineHeightMult = 1.06f,
                        alignment = alignment,
                        textColorHex = theme.textHex,
                        shadowEnabled = !isLightTheme,
                        shadowBlurPx = 22f,
                        animation = if (animation == BoardAnimation.MARQUEE) BoardAnimation.FADE_IN else animation,
                        openAnimation = openAnimation,
                        loopTextAnimation = titleLoopAnimation,
                    ),
                )
                add(
                    BoardElement(
                        id = "body",
                        kind = BoardElementKind.TEXT,
                        name = "Message",
                        visible = body.isNotBlank(),
                        xPct = xPos,
                        yPct = if (hasTimer) 0.75f else 0.61f,
                        widthPct = if (bodyLoopAnimation == BoardLoopTextAnimation.MARQUEE) 0.90f else textWidth,
                        text = body,
                        fontFamily = bodyFontFamily,
                        fontWeight = BoardFontWeight.SEMIBOLD,
                        fontSizeSp = bodySp,
                        lineHeightMult = 1.32f,
                        alignment = alignment,
                        textColorHex = theme.mutedHex,
                        shadowEnabled = !isLightTheme,
                        shadowBlurPx = 14f,
                        animation = animation,
                        openAnimation = openAnimation,
                        loopTextAnimation = bodyLoopAnimation,
                    ),
                )
                add(
                    BoardElement(
                        id = "footer",
                        kind = BoardElementKind.TEXT,
                        name = "Footer",
                        visible = footer.isNotBlank(),
                        xPct = xPos,
                        yPct = 0.87f,
                        widthPct = if (hasSideQr) 0.50f else if (alignment == BoardAlignment.CENTER) 0.80f else 0.58f,
                        text = footer,
                        fontFamily = BoardFontFamily.MONO,
                        fontWeight = BoardFontWeight.MEDIUM,
                        fontSizeSp = 18f,
                        letterSpacingEm = 0.04f,
                        alignment = alignment,
                        textColorHex = theme.mutedHex,
                        shadowEnabled = !isLightTheme,
                        animation = BoardAnimation.FADE_IN,
                        openAnimation = BoardOpenAnimation.FADE_IN,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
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
            val agendaBase = BoardConfig.quick(
                badge = "SCHEDULE",
                title = "Today's Agenda",
                body = "",
                footer = "Display $syncCode · $localIp:$serverPort",
                theme = BoardTheme.MIDNIGHT,
                openAnimation = BoardOpenAnimation.FADE_IN,
                loopTextAnimation = BoardLoopTextAnimation.NONE,
                bgAnimation = BoardBgAnimation.MOVING_BLURS,
                motionSpeed = 0.7f,
                glassEnabled = true,
                alignment = BoardAlignment.CENTER,
                fontSize = BoardFontSize.STANDARD,
                titleFontFamily = BoardFontFamily.DISPLAY,
                bodyFontFamily = BoardFontFamily.SANS,
                showClockCorner = true,
            ).let { cfg ->
                val adjusted = cfg.elements.map { el ->
                    when (el.id) {
                        "badge" -> el.copy(yPct = 0.11f)
                        "title" -> el.copy(yPct = 0.21f, fontSizeSp = 46f)
                        "footer" -> el.copy(yPct = 0.90f, visible = true)
                        else -> el
                    }
                }
                val agendaWidget = BoardElement(
                    id = "agenda_main",
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.AGENDA,
                    name = "Agenda",
                    visible = true,
                    xPct = 0.5f,
                    yPct = 0.56f,
                    widthPct = 0.78f,
                    heightPct = 0.48f,
                    text = "10:00 | Welcome & Coffee\n10:15 | Keynote Demo\n11:00 | Open Q&A",
                    fontFamily = BoardFontFamily.SANS,
                    fontWeight = BoardFontWeight.SEMIBOLD,
                    fontSizeSp = 24f,
                    alignment = BoardAlignment.LEFT,
                    textColorHex = BoardTheme.MIDNIGHT.textHex,
                    openAnimation = BoardOpenAnimation.SLIDE_UP,
                    loopTextAnimation = BoardLoopTextAnimation.NONE,
                )
                cfg.copy(elements = adjusted + agendaWidget)
            }

            val embedBase = BoardConfig.quick(
                badge = "PRESENTATION",
                title = "Live Slides",
                body = "",
                footer = "Paste a Google Slides, OneDrive, or YouTube link in Widgets",
                theme = BoardTheme.EMERALD,
                openAnimation = BoardOpenAnimation.FADE_IN,
                loopTextAnimation = BoardLoopTextAnimation.NONE,
                bgAnimation = BoardBgAnimation.NONE,
                glassEnabled = true,
                alignment = BoardAlignment.CENTER,
                fontSize = BoardFontSize.COMPACT,
                titleFontFamily = BoardFontFamily.CLASSIC,
                bodyFontFamily = BoardFontFamily.SANS,
                showClockCorner = true,
            ).let { cfg ->
                val adjusted = cfg.elements.map { el ->
                    when (el.id) {
                        "badge" -> el.copy(visible = false)
                        "title" -> el.copy(yPct = 0.11f, fontSizeSp = 36f)
                        "footer" -> el.copy(yPct = 0.92f, visible = true, fontSizeSp = 15f)
                        else -> el
                    }
                }
                val embedWidget = BoardElement(
                    id = "embed_main",
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.EMBED_LINK,
                    name = "Embed Link",
                    visible = true,
                    xPct = 0.5f,
                    yPct = 0.51f,
                    widthPct = 0.84f,
                    heightPct = 0.64f,
                    textColorHex = BoardTheme.EMERALD.textHex,
                    embedUrl = "",
                    embedLabel = "Slides · OneDrive · Web Deck",
                    showEmbedChrome = true,
                    openAnimation = BoardOpenAnimation.ZOOM_IN,
                    loopTextAnimation = BoardLoopTextAnimation.NONE,
                )
                cfg.copy(elements = adjusted + embedWidget)
            }

            return listOf(
                BoardPreset(
                    id = "builtin_welcome",
                    name = "Lobby Welcome",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "WELCOME",
                        title = "Welcome!",
                        body = "Please check in at the front desk.",
                        footer = "Reception · Floor 2",
                        theme = BoardTheme.EMERALD,
                        openAnimation = BoardOpenAnimation.SLIDE_UP,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
                        bgAnimation = BoardBgAnimation.PULSE_WAVE,
                        motionSpeed = 0.85f,
                        fontSize = BoardFontSize.LARGE,
                        titleFontFamily = BoardFontFamily.CLASSIC,
                        bodyFontFamily = BoardFontFamily.SANS,
                        showClockCorner = true,
                    ),
                ),
                BoardPreset(
                    id = "builtin_wifi",
                    name = "Guest Wi-Fi",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "GUEST WI-FI",
                        title = "Connect to Wi-Fi",
                        body = "Scan the code with your phone camera to join automatically.",
                        footer = "Edit network name & password in Widgets",
                        theme = BoardTheme.MIDNIGHT,
                        openAnimation = BoardOpenAnimation.FADE_IN,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
                        bgAnimation = BoardBgAnimation.MOVING_BLURS,
                        motionSpeed = 0.7f,
                        glassCard = true,
                        alignment = BoardAlignment.LEFT,
                        fontSize = BoardFontSize.STANDARD,
                        titleFontFamily = BoardFontFamily.ROUNDED,
                        bodyFontFamily = BoardFontFamily.SANS,
                        qrPayload = BoardWifiQr.encodePayload("GuestWiFi", "", BoardWifiQr.Security.OPEN),
                        qrCaption = "Scan for Wi-Fi",
                    ),
                ),
                BoardPreset(
                    id = "builtin_break",
                    name = "Break Countdown",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "INTERMISSION",
                        title = "Short Break",
                        body = "We'll resume shortly — grab coffee or stretch.",
                        theme = BoardTheme.SUNSET,
                        openAnimation = BoardOpenAnimation.FADE_IN,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
                        bgAnimation = BoardBgAnimation.MOVING_BLURS,
                        motionSpeed = 0.75f,
                        fontSize = BoardFontSize.LARGE,
                        titleFontFamily = BoardFontFamily.SERIF,
                        bodyFontFamily = BoardFontFamily.SANS,
                        timerMode = BoardTimerMode.COUNTDOWN,
                        countdownDurationSec = 300,
                        showProgressBar = true,
                        timerWarnings = true,
                        timerFinishedText = "We're Back!",
                    ),
                ),
                BoardPreset(
                    id = "builtin_agenda",
                    name = "Event Agenda",
                    isBuiltIn = true,
                    config = agendaBase,
                ),
                BoardPreset(
                    id = "builtin_embed",
                    name = "Live Presentation",
                    isBuiltIn = true,
                    config = embedBase,
                ),
                BoardPreset(
                    id = "builtin_paper",
                    name = "Meeting Room",
                    isBuiltIn = true,
                    config = BoardConfig.quick(
                        badge = "ROOM A",
                        title = "Meeting in Progress",
                        body = "Next open slot begins when the timer ends.",
                        footer = "Please knock softly",
                        theme = BoardTheme.MINIMAL_LIGHT,
                        openAnimation = BoardOpenAnimation.FADE_IN,
                        loopTextAnimation = BoardLoopTextAnimation.NONE,
                        bodyLoopAnimation = BoardLoopTextAnimation.NONE,
                        bgAnimation = BoardBgAnimation.NONE,
                        glassEnabled = true,
                        fontSize = BoardFontSize.STANDARD,
                        titleFontFamily = BoardFontFamily.SERIF,
                        bodyFontFamily = BoardFontFamily.SANS,
                        timerMode = BoardTimerMode.COUNTDOWN_TO_TIME,
                        targetTimeHour = nextHour,
                        targetTimeMinute = 0,
                        showProgressBar = true,
                        timerWarnings = true,
                        timerFinishedText = "Room Available",
                        showClockCorner = true,
                    ),
                ),
            )
        }

        fun serializeList(presets: List<BoardPreset>): String = BoardCodec.serializePresets(presets)
        fun deserializeList(raw: String): List<BoardPreset> = BoardCodec.deserializePresets(raw)
    }
}

object BoardWifiQr {
    enum class Security(val label: String, val code: String) {
        WPA("WPA / WPA2", "WPA"),
        WEP("WEP", "WEP"),
        OPEN("Open", "nopass"),
        ;

        companion object {
            fun fromCode(raw: String?): Security = when (raw?.uppercase(Locale.US)) {
                "WEP" -> WEP
                "NOPASS", "" -> OPEN
                else -> WPA
            }
        }
    }

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') append('\\')
            append(ch)
        }
    }

    private fun unescape(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            if (value[i] == '\\' && i + 1 < value.length) {
                append(value[i + 1])
                i += 2
            } else {
                append(value[i])
                i++
            }
        }
    }

    fun encodePayload(ssid: String, password: String, security: Security): String {
        val cleanSsid = escape(ssid.trim())
        val cleanPass = if (security == Security.OPEN) "" else escape(password)
        return if (security == Security.OPEN) {
            "WIFI:T:nopass;S:$cleanSsid;;"
        } else {
            "WIFI:T:${security.code};S:$cleanSsid;P:$cleanPass;;"
        }
    }

    fun parsePayload(raw: String): Triple<String, String, Security>? {
        if (!raw.startsWith("WIFI:", ignoreCase = true)) return null
        val body = raw.substring(5)
        val tokens = mutableMapOf<String, String>()
        val cur = StringBuilder()
        var escaped = false
        for (ch in body) {
            if (escaped) {
                cur.append('\\').append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == ';') {
                val part = cur.toString()
                val idx = part.indexOf(':')
                if (idx > 0) {
                    tokens[part.substring(0, idx).uppercase(Locale.US)] = unescape(part.substring(idx + 1))
                }
                cur.clear()
            } else {
                cur.append(ch)
            }
        }
        val ssid = tokens["S"].orEmpty()
        val pass = tokens["P"].orEmpty()
        val sec = Security.fromCode(tokens["T"])
        return Triple(ssid, pass, sec)
    }
}
