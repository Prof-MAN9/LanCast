package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal object BoardCodec {

    fun toJson(cfg: BoardConfig): JSONObject = JSONObject().apply {
        put("schemaVersion", 2)
        put("layout", cfg.layout.name)
        put("situation", cfg.situation.name)
        put("addonKind", cfg.addonKind.name)
        put("embedAsQr", cfg.embedAsQr)
        put("use24Hour", cfg.use24Hour)
        put("dndHasEndTime", cfg.dndHasEndTime)
        put("aspectRatio", cfg.aspectRatio.name)
        put("displayMode", cfg.displayMode.name)
        put("transition", cfg.transition.name)
        put("burnInGuard", cfg.burnInGuard)
        put("invertedColors", cfg.invertedColors)
        put("theme", cfg.theme.name)

        // Top-level convenience fields for lightweight receivers / legacy fallback readers
        put("title", cfg.title)
        put("body", cfg.body)
        put("badge", cfg.badge)
        put("footer", cfg.footer)
        put("bgStart", cfg.background.startHex)
        put("bgEnd", cfg.background.endHex)
        put("accent", cfg.theme.accentHex)
        put("secondaryAccent", cfg.theme.secondaryAccentHex)
        put("textColor", cfg.theme.textHex)
        put("mutedColor", cfg.theme.mutedHex)
        put("animation", cfg.animation.name)
        put("alignment", cfg.alignment.name)
        put("fontSize", cfg.fontSize.name)

        // Background sub-object
        put(
            "background",
            JSONObject().apply {
                val bg = cfg.background
                put("type", bg.type.name)
                put("startHex", bg.startHex)
                put("midHex", bg.midHex)
                put("endHex", bg.endHex)
                put("angleDeg", bg.angleDeg)
                put("grainAmount", bg.grainAmount.toDouble())
                put("ledGridEnabled", bg.ledGridEnabled)
                put("ledGridOpacity", bg.ledGridOpacity.toDouble())
                if (!bg.imageMediaId.isNullOrBlank()) put("imageMediaId", bg.imageMediaId)
                if (bg.imagePath.isNotBlank()) put("imagePath", bg.imagePath)
                if (bg.imageDataUri.isNotBlank()) put("imageDataUri", bg.imageDataUri)
                put("imageScrimOpacity", bg.imageScrimOpacity.toDouble())
                put("loopAnimation", bg.loopAnimation.name)
                put("motionSpeed", bg.motionSpeed.toDouble())
                put("glassEnabled", bg.glassEnabled)
            },
        )

        // Elements array
        put(
            "elements",
            JSONArray().apply {
                cfg.elements.forEach { put(elementToJson(it)) }
            },
        )

        // Timer & clock runtime
        put("timerMode", cfg.timerMode.name)
        put("countdownDurationSec", cfg.countdownDurationSec)
        put("targetTimeHour", cfg.targetTimeHour)
        put("targetTimeMinute", cfg.targetTimeMinute)
        put("targetTimeLabel", cfg.formattedTargetTime())
        put("showProgressBar", cfg.showProgressBar)
        put("timerWarnings", cfg.timerWarnings)
        put("allowOvertime", cfg.allowOvertime)
        put("timerFinishedText", cfg.timerFinishedText)
        put("timerEndEpochMs", cfg.timerEndEpochMs)
        put("timerStartEpochMs", cfg.timerStartEpochMs)
        put("timerRunning", cfg.timerRunning)
        put("timerPausedRemainingSec", cfg.timerPausedRemainingSec)
        put("showClockCorner", cfg.showClockCorner)
        put("zoomScale", cfg.zoomScale.coerceIn(0.5f, 2.5f).toDouble())
    }

    private fun elementToJson(el: BoardElement): JSONObject = JSONObject().apply {
        put("id", el.id)
        put("kind", el.kind.name)
        put("name", el.name)
        put("visible", el.visible)
        put("locked", el.locked)
        put("xPct", el.xPct.toDouble())
        put("yPct", el.yPct.toDouble())
        put("widthPct", el.widthPct.toDouble())
        put("heightPct", el.heightPct.toDouble())
        put("scale", el.scale.toDouble())
        put("text", el.text)
        put("fontFamily", el.fontFamily.name)
        put("fontFamilyCss", el.fontFamily.cssFamily)
        put("fontWeight", el.fontWeight.name)
        put("fontWeightCss", el.fontWeight.cssWeight)
        put("fontSizeSp", el.fontSizeSp.toDouble())
        put("letterSpacingEm", el.letterSpacingEm.toDouble())
        put("lineHeightMult", el.lineHeightMult.toDouble())
        put("alignment", el.alignment.name)
        put("autoFit", el.autoFit)
        put("textColorHex", el.textColorHex)
        put("outlineEnabled", el.outlineEnabled)
        put("outlineColorHex", el.outlineColorHex)
        put("outlineWidthPx", el.outlineWidthPx.toDouble())
        put("shadowEnabled", el.shadowEnabled)
        put("shadowColorHex", el.shadowColorHex)
        put("shadowBlurPx", el.shadowBlurPx.toDouble())
        put("pillEnabled", el.pillEnabled)
        put("pillColorHex", el.pillColorHex)
        put("pillOpacity", el.pillOpacity.toDouble())
        put("pillRadiusDp", el.pillRadiusDp.toDouble())
        if (el.kind == BoardElementKind.SHAPE) {
            put("shapeType", el.shapeType.name)
            put("fillColorHex", el.fillColorHex)
            put("fillOpacity", el.fillOpacity.toDouble())
            put("borderColorHex", el.borderColorHex)
            put("borderWidthPx", el.borderWidthPx.toDouble())
        }
        if (el.kind == BoardElementKind.WIDGET) {
            put("widgetKind", el.widgetKind.name)
            put("showDate", el.showDate)
            put("use24Hour", el.use24Hour)
            put("showSeconds", el.showSeconds)
            if (el.widgetKind == BoardWidgetKind.QR_CODE) {
                put("qrPayload", el.qrPayload)
                put("qrMatrix", el.qrMatrix)
                put("qrSize", el.qrSize)
            }
            if (el.widgetKind == BoardWidgetKind.EMBED_LINK) {
                put("embedUrl", el.embedUrl)
                put("embedLabel", el.embedLabel)
                put("showEmbedChrome", el.showEmbedChrome)
            }
            if (el.widgetKind == BoardWidgetKind.PROGRESS) {
                put("progressPct", el.progressPct.coerceIn(0, 100))
            }
        }
        put("animation", el.animation.name)
        put("openAnimation", el.openAnimation.name)
        put("loopTextAnimation", el.loopTextAnimation.name)
        put("marqueeSpeedSec", el.marqueeSpeedSec.toDouble())
        put("marqueeDirection", el.marqueeDirection.name)
        put("marqueeGapPct", el.marqueeGapPct.toDouble())
    }

    fun fromJson(obj: JSONObject?): BoardConfig {
        if (obj == null) return BoardConfig()
        val version = obj.optInt("schemaVersion", 1)
        val theme = BoardTheme.fromName(obj.optString("theme"))
        val timerMode = BoardTimerMode.fromName(obj.optString("timerMode"))

        val loadedLayout = if (obj.has("layout")) {
            BoardLayout.fromName(obj.optString("layout"))
        } else {
            BoardLayout.CUSTOM
        }
        val loadedSituation = if (obj.has("situation")) {
            BoardSituation.fromName(obj.optString("situation"))
        } else {
            BoardSituation.fromLayout(loadedLayout) ?: BoardSituation.WELCOME
        }
        val loadedUse24Hour = obj.optBoolean("use24Hour", false)

        if (version < 2 || !obj.has("elements")) {
            return BoardConfig.quick(
                badge = obj.optString("badge", ""),
                title = obj.optString("title", "Welcome!"),
                body = obj.optString("body", ""),
                footer = obj.optString("footer", ""),
                theme = theme,
                animation = BoardAnimation.fromName(obj.optString("animation")),
                alignment = BoardAlignment.fromName(obj.optString("alignment")),
                fontSize = BoardFontSize.fromName(obj.optString("fontSize")),
                timerMode = timerMode,
                countdownDurationSec = obj.optInt("countdownDurationSec", 300).coerceIn(10, 86400 * 2),
                targetTimeHour = obj.optInt("targetTimeHour", 18).coerceIn(0, 23),
                targetTimeMinute = obj.optInt("targetTimeMinute", 0).coerceIn(0, 59),
                showProgressBar = obj.optBoolean("showProgressBar", true),
                timerWarnings = obj.optBoolean("timerWarnings", true),
                allowOvertime = obj.optBoolean("allowOvertime", false),
                timerFinishedText = obj.optString("timerFinishedText", "Time's Up!"),
                showClockCorner = obj.optBoolean("showClockCorner", false),
            ).copy(
                layout = loadedLayout,
                situation = loadedSituation,
                addonKind = BoardAddonKind.fromName(obj.optString("addonKind")),
                embedAsQr = obj.optBoolean("embedAsQr", false),
                use24Hour = loadedUse24Hour,
                dndHasEndTime = obj.optBoolean("dndHasEndTime", false),
                timerEndEpochMs = obj.optLong("timerEndEpochMs", 0L),
                timerStartEpochMs = obj.optLong("timerStartEpochMs", 0L),
                timerRunning = obj.optBoolean("timerRunning", false),
                timerPausedRemainingSec = obj.optInt("timerPausedRemainingSec", 0).coerceAtLeast(0),
                zoomScale = obj.optDouble("zoomScale", 1.0).toFloat().coerceIn(0.5f, 2.5f),
            )
        }

        val bgObj = obj.optJSONObject("background")
        val bg = if (bgObj != null) {
            BoardBackgroundConfig(
                type = BoardBackgroundType.fromName(bgObj.optString("type")),
                startHex = bgObj.optString("startHex", theme.bgStartHex),
                midHex = bgObj.optString("midHex", theme.bgMidHex),
                endHex = bgObj.optString("endHex", theme.bgEndHex),
                angleDeg = bgObj.optInt("angleDeg", 145).coerceIn(0, 360),
                grainAmount = bgObj.optDouble("grainAmount", 0.0).toFloat().coerceIn(0f, 1f),
                ledGridEnabled = bgObj.optBoolean("ledGridEnabled", false),
                ledGridOpacity = bgObj.optDouble("ledGridOpacity", 0.22).toFloat().coerceIn(0f, 1f),
                imageMediaId = bgObj.optString("imageMediaId").takeIf { it.isNotBlank() },
                imagePath = bgObj.optString("imagePath", ""),
                imageDataUri = bgObj.optString("imageDataUri", ""),
                imageScrimOpacity = bgObj.optDouble("imageScrimOpacity", 0.45).toFloat().coerceIn(0f, 0.9f),
                loopAnimation = BoardBgAnimation.fromName(bgObj.optString("loopAnimation")),
                motionSpeed = bgObj.optDouble("motionSpeed", 1.0).toFloat().coerceIn(0.4f, 2.2f),
                glassEnabled = bgObj.optBoolean("glassEnabled", false),
            )
        } else {
            BoardBackgroundConfig(
                startHex = theme.bgStartHex,
                midHex = theme.bgMidHex,
                endHex = theme.bgEndHex,
            )
        }

        val elsArr = obj.optJSONArray("elements")
        val elements = buildList {
            if (elsArr != null) {
                for (i in 0 until elsArr.length()) {
                    val eo = elsArr.optJSONObject(i) ?: continue
                    add(elementFromJson(eo))
                }
            }
        }.ifEmpty {
            BoardConfig().elements
        }

        return BoardConfig(
            schemaVersion = 2,
            layout = loadedLayout,
            situation = loadedSituation,
            addonKind = BoardAddonKind.fromName(obj.optString("addonKind")),
            embedAsQr = obj.optBoolean("embedAsQr", false),
            use24Hour = loadedUse24Hour,
            dndHasEndTime = obj.optBoolean("dndHasEndTime", false),
            aspectRatio = BoardAspectRatio.fromName(obj.optString("aspectRatio")),
            displayMode = BoardDisplayMode.fromName(obj.optString("displayMode")),
            transition = BoardScreenTransition.fromName(obj.optString("transition")),
            burnInGuard = obj.optBoolean("burnInGuard", false),
            invertedColors = obj.optBoolean("invertedColors", false),
            theme = theme,
            background = bg,
            elements = elements,
            selectedElementId = elements.firstOrNull { it.id == "title" }?.id ?: elements.first().id,
            timerMode = timerMode,
            countdownDurationSec = obj.optInt("countdownDurationSec", 300).coerceIn(10, 86400 * 2),
            targetTimeHour = obj.optInt("targetTimeHour", 18).coerceIn(0, 23),
            targetTimeMinute = obj.optInt("targetTimeMinute", 0).coerceIn(0, 59),
            showProgressBar = obj.optBoolean("showProgressBar", true),
            timerWarnings = obj.optBoolean("timerWarnings", true),
            allowOvertime = obj.optBoolean("allowOvertime", false),
            timerFinishedText = obj.optString("timerFinishedText", "Starting now"),
            timerEndEpochMs = obj.optLong("timerEndEpochMs", 0L),
            timerStartEpochMs = obj.optLong("timerStartEpochMs", 0L),
            timerRunning = obj.optBoolean("timerRunning", false),
            timerPausedRemainingSec = obj.optInt("timerPausedRemainingSec", 0).coerceAtLeast(0),
            showClockCorner = obj.optBoolean("showClockCorner", false),
            zoomScale = obj.optDouble("zoomScale", 1.0).toFloat().coerceIn(0.5f, 2.5f),
        )
    }

    private fun elementFromJson(o: JSONObject): BoardElement {
        val kind = BoardElementKind.fromName(o.optString("kind"))
        val widgetKind = BoardWidgetKind.fromName(o.optString("widgetKind"))
        val qrPayload = o.optString("qrPayload", "")
        var qrMatrix = o.optString("qrMatrix", "")
        var qrSize = o.optInt("qrSize", 0)
        if (kind == BoardElementKind.WIDGET && widgetKind == BoardWidgetKind.QR_CODE && qrPayload.isNotBlank() && qrMatrix.isBlank()) {
            val (sz, mat) = BoardQrHelper.encodeMatrix(qrPayload)
            qrSize = sz
            qrMatrix = mat
        }
        val legacyAnim = BoardAnimation.fromName(o.optString("animation"))
        val openAnim = if (o.has("openAnimation")) {
            BoardOpenAnimation.fromName(o.optString("openAnimation"))
        } else legacyAnim.toOpenAnimation()
        val loopAnim = if (o.has("loopTextAnimation")) {
            BoardLoopTextAnimation.fromName(o.optString("loopTextAnimation"))
        } else legacyAnim.toLoopTextAnimation()
        return BoardElement(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
            kind = kind,
            name = o.optString("name", "Layer"),
            visible = o.optBoolean("visible", true),
            locked = o.optBoolean("locked", false),
            xPct = o.optDouble("xPct", 0.5).toFloat().coerceIn(0.02f, 0.98f),
            yPct = o.optDouble("yPct", 0.5).toFloat().coerceIn(0.02f, 0.98f),
            widthPct = o.optDouble("widthPct", 0.84).toFloat().coerceIn(0.12f, 1.0f),
            heightPct = o.optDouble("heightPct", 0.16).toFloat().coerceIn(0.02f, 0.95f),
            scale = o.optDouble("scale", 1.0).toFloat().coerceIn(0.4f, 2.5f),
            text = o.optString("text", ""),
            fontFamily = BoardFontFamily.fromName(o.optString("fontFamily")),
            fontWeight = BoardFontWeight.fromName(o.optString("fontWeight")),
            fontSizeSp = o.optDouble("fontSizeSp", 44.0).toFloat().coerceIn(12f, 160f),
            letterSpacingEm = o.optDouble("letterSpacingEm", 0.0).toFloat().coerceIn(-0.08f, 0.4f),
            lineHeightMult = o.optDouble("lineHeightMult", 1.15).toFloat().coerceIn(0.85f, 2.2f),
            alignment = BoardAlignment.fromName(o.optString("alignment")),
            autoFit = o.optBoolean("autoFit", true),
            textColorHex = o.optString("textColorHex", "#ECFFF9"),
            outlineEnabled = o.optBoolean("outlineEnabled", false),
            outlineColorHex = o.optString("outlineColorHex", "#02100D"),
            outlineWidthPx = o.optDouble("outlineWidthPx", 3.0).toFloat().coerceIn(1f, 10f),
            shadowEnabled = o.optBoolean("shadowEnabled", true),
            shadowColorHex = o.optString("shadowColorHex", "#000000"),
            shadowBlurPx = o.optDouble("shadowBlurPx", 18.0).toFloat().coerceIn(0f, 40f),
            pillEnabled = o.optBoolean("pillEnabled", false),
            pillColorHex = o.optString("pillColorHex", "#01E1A4"),
            pillOpacity = o.optDouble("pillOpacity", 0.18).toFloat().coerceIn(0f, 1f),
            pillRadiusDp = o.optDouble("pillRadiusDp", 18.0).toFloat().coerceIn(0f, 99f),
            shapeType = BoardShapeType.fromName(o.optString("shapeType")),
            fillColorHex = o.optString("fillColorHex", "#01E1A4"),
            fillOpacity = o.optDouble("fillOpacity", 0.18).toFloat().coerceIn(0f, 1f),
            borderColorHex = o.optString("borderColorHex", "#01E1A4"),
            borderWidthPx = o.optDouble("borderWidthPx", 2.0).toFloat().coerceIn(0f, 10f),
            widgetKind = widgetKind,
            showDate = o.optBoolean("showDate", true),
            use24Hour = o.optBoolean("use24Hour", false),
            showSeconds = o.optBoolean("showSeconds", false),
            qrPayload = qrPayload,
            qrMatrix = qrMatrix,
            qrSize = qrSize,
            embedUrl = o.optString("embedUrl", ""),
            embedLabel = o.optString("embedLabel", ""),
            showEmbedChrome = o.optBoolean("showEmbedChrome", true),
            progressPct = o.optInt("progressPct", 65).coerceIn(0, 100),
            animation = legacyAnim,
            openAnimation = openAnim,
            loopTextAnimation = loopAnim,
            marqueeSpeedSec = o.optDouble("marqueeSpeedSec", 14.0).toFloat().coerceIn(4f, 45f),
            marqueeDirection = MarqueeDirection.fromName(o.optString("marqueeDirection")),
            marqueeGapPct = o.optDouble("marqueeGapPct", 0.25).toFloat().coerceIn(0.05f, 0.8f),
        )
    }

    fun fromJsonString(raw: String): BoardConfig? = runCatching {
        if (raw.isBlank()) null else fromJson(JSONObject(raw))
    }.getOrNull()

    fun presetToJson(preset: BoardPreset): JSONObject = JSONObject().apply {
        put("id", preset.id)
        put("name", preset.name)
        put("config", preset.config.toJson())
    }

    fun serializePresets(presets: List<BoardPreset>): String {
        val arr = JSONArray()
        presets.filterNot { it.isBuiltIn }.take(24).forEach { arr.put(presetToJson(it)) }
        return arr.toString()
    }

    fun deserializePresets(raw: String): List<BoardPreset> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = o.optString("name").ifBlank { "Custom Board" }
                    val cfg = fromJson(o.optJSONObject("config"))
                    add(BoardPreset(id = id, name = name, config = cfg, isBuiltIn = false))
                }
            }
        }.getOrDefault(emptyList())
    }
}
