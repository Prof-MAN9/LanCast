package com.example

import com.example.model.BoardAddonKind
import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardElement
import com.example.model.BoardElementKind
import com.example.model.BoardEmbedHelper
import com.example.model.BoardFontFamily
import com.example.model.BoardLayout
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
import com.example.model.BoardOverflowHelper
import com.example.model.BoardPreset
import com.example.model.BoardScheduleHelper
import com.example.model.BoardScheduleState
import com.example.model.BoardSituation
import com.example.model.BoardTheme
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.model.BoardWifiQr
import com.example.server.BoardReceiverAssets
import com.example.server.WatchWebAssets
import com.example.ui.theme.LanCastThemePalette
import com.example.ui.theme.resolveMaterialYouSecondaryWaveColor
import java.util.Calendar
import android.content.Context
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BoardStudioTest {

    @Test
    fun builtInShowcasePresets_coverFullPotentialAndAreValid() {
        val presets = BoardPreset.builtInPresets("192.168.1.42", 8080, "123456")
        assertEquals("Expected all 9 clean situations", 9, presets.size)

        val ids = presets.map { it.id }.toSet()
        assertEquals("Preset IDs must be unique", presets.size, ids.size)

        val hexRegex = Regex("^#[0-9A-Fa-f]{6}$")
        presets.forEach { preset ->
            assertTrue("Preset ${preset.id} must have displayable content", preset.config.hasDisplayableContent())
            assertTrue("Preset ${preset.id} must use structured layout", preset.config.layout != BoardLayout.CUSTOM)
            assertEquals("Preset ${preset.id} must not animate background by default", BoardBgAnimation.NONE, preset.config.background.loopAnimation)
            assertTrue("Invalid startHex in ${preset.id}", hexRegex.matches(preset.config.background.startHex))
            assertTrue("Invalid endHex in ${preset.id}", hexRegex.matches(preset.config.background.endHex))
            assertTrue("Invalid accentHex in ${preset.id}", hexRegex.matches(preset.config.theme.accentHex))
            val copy = listOf(preset.config.title, preset.config.body, preset.config.footer).joinToString(" ")
            assertFalse("Preset ${preset.id} must not leak IP on TV", copy.contains("192.168.1.42"))
            assertFalse("Preset ${preset.id} must not leak pairing code on TV", copy.contains("123456"))
            assertFalse("Preset ${preset.id} must not contain setup instructions", copy.contains("Edit network", ignoreCase = true))
        }

        // Verify all key situation capabilities
        assertTrue(presets.any { it.config.layout == BoardLayout.WIFI_SPLIT && it.config.elements.any { el -> el.widgetKind == BoardWidgetKind.QR_CODE && el.qrSize > 0 } })
        assertTrue(presets.any { it.config.layout == BoardLayout.SCHEDULE_TWO_LEVEL && it.config.elements.any { el -> el.widgetKind == BoardWidgetKind.AGENDA } })
        assertTrue(presets.any { it.config.timerMode == BoardTimerMode.COUNTDOWN })
        assertTrue(presets.any { it.config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME })
        assertTrue(presets.any { it.config.layout == BoardLayout.NOW_SERVING && it.config.isNumericServing() })
    }

    @Test
    fun boardCodec_roundTripsDualAnimationsGlassAndQr() {
        val original = BoardConfig.quick(
            badge = "PARTY",
            title = "Snacks Ready!",
            body = "Run to the kitchen.",
            footer = "LanCast",
            openAnimation = BoardOpenAnimation.POP_BOUNCE,
            loopTextAnimation = BoardLoopTextAnimation.JIGGLE,
            bodyLoopAnimation = BoardLoopTextAnimation.RAINBOW,
            bgAnimation = BoardBgAnimation.M3_SHAPES,
            motionSpeed = 1.4f,
            glassCard = true,
            qrPayload = "http://192.168.0.15:8080/watch",
        )

        val json = original.toJsonString()
        val restored = BoardConfig.fromJsonString(json)
        assertNotNull(restored)
        restored!!

        assertEquals(BoardBgAnimation.M3_SHAPES, restored.background.loopAnimation)
        assertEquals(1.4f, restored.background.motionSpeed, 0.01f)
        assertTrue(restored.background.glassEnabled)

        val titleEl = restored.elementById("title")
        assertNotNull(titleEl)
        assertEquals(BoardOpenAnimation.POP_BOUNCE, titleEl!!.openAnimation)
        assertEquals(BoardLoopTextAnimation.JIGGLE, titleEl.loopTextAnimation)

        val bodyEl = restored.elementById("body")
        assertEquals(BoardLoopTextAnimation.RAINBOW, bodyEl!!.loopTextAnimation)

        val qrEl = restored.elements.firstOrNull { it.kind == BoardElementKind.WIDGET && it.widgetKind == BoardWidgetKind.QR_CODE }
        assertNotNull(qrEl)
        assertTrue(qrEl!!.qrSize > 0)
        assertTrue(qrEl.qrMatrix.length == qrEl.qrSize * qrEl.qrSize)
    }

    @Test
    fun boardCodec_upgradesLegacyV1JsonGracefully() {
        val legacy = JSONObject().apply {
            put("title", "Old Board")
            put("body", "Legacy message")
            put("animation", "MARQUEE")
            put("timerMode", "COUNTDOWN")
            put("countdownDurationSec", 180)
        }
        val upgraded = BoardConfig.fromJson(legacy)
        assertEquals(2, upgraded.schemaVersion)
        assertEquals("Old Board", upgraded.title)
        assertEquals(BoardTimerMode.COUNTDOWN, upgraded.timerMode)
        assertEquals(180, upgraded.countdownDurationSec)
        assertEquals(BoardLoopTextAnimation.MARQUEE, upgraded.elementById("body")?.loopTextAnimation)
    }

    @Test
    fun themePalette_helpersAndLocalReceiverHtmlAvoidColorMixAndBundleFonts() {
        assertEquals("rgba(1,225,164,0.30)", LanCastThemePalette.hexToRgba("#01E1A4", 0.30f))
        assertEquals("#808080", LanCastThemePalette.mixHex("#FFFFFF", "#000000", 0.5f))

        val palette = LanCastThemePalette(
            primary = "#7C3AED",
            onPrimary = "#FFFFFF",
            secondary = "#06B6D4",
            background = "#0F0A1A",
            surface = "#1A122B",
            surfaceHigh = "#261B3E",
            text = "#F5F3FF",
            muted = "#C4B5FD",
            isDark = true,
        )

        val homeHtml = WatchWebAssets.buildStudioHomeHtml("192.168.0.10", 8080, "654321", false, palette)
        val watchHtml = WatchWebAssets.buildWatchReceiverHtml(false, palette)
        val favicon = WatchWebAssets.buildFaviconSvg(palette)

        assertFalse("Home HTML must not use color-mix()", homeHtml.contains("color-mix("))
        assertFalse("Watch HTML must not use color-mix()", watchHtml.contains("color-mix("))
        assertTrue("Watch HTML must inject Material You primary", watchHtml.contains("#7C3AED"))
        assertTrue("Watch HTML must load local Space Grotesk font", watchHtml.contains("/fonts/space_grotesk.ttf"))
        assertTrue("Watch HTML must load local Inter font", watchHtml.contains("/fonts/inter.ttf"))
        assertTrue("Watch HTML must load local JetBrains Mono font", watchHtml.contains("/fonts/jetbrains_mono.ttf"))
        assertTrue("Watch HTML must load local Outfit font", watchHtml.contains("/fonts/outfit.ttf"))
        assertTrue("Watch HTML must load local Plus Jakarta Sans font", watchHtml.contains("/fonts/plus_jakarta_sans.ttf"))
        assertTrue("Watch HTML must load local Playfair Display font", watchHtml.contains("/fonts/playfair_display.ttf"))
        assertTrue("Watch HTML must load local Pacifico font", watchHtml.contains("/fonts/pacifico.ttf"))
        assertTrue("Watch HTML must load local Bebas Neue font", watchHtml.contains("/fonts/bebas_neue.ttf"))
        assertFalse("Watch CSS must not clamp static TTF weight ranges", watchHtml.contains("font-weight: 400 900"))
        assertTrue("Favicon SVG must use Material You colors", favicon.contains("#7C3AED") && favicon.contains("#06B6D4"))
        assertTrue("Watch HTML must include board dual animation layer", watchHtml.contains("boardBgAnimLayer"))
    }

    @Test
    fun materialYouWaveColor_neverFallsBackToNearWhiteOrNearBlack() {
        val dynamicDark = darkColorScheme(
            primary = Color(0xFF8CD6B6),
            secondary = Color(0xFFC5CFC9), // washed-out near-white dynamic secondary
            tertiary = Color(0xFF9ACCE2),
            background = Color(0xFF0E1512),
        )
        val darkWave = resolveMaterialYouSecondaryWaveColor(dynamicDark, isDark = true)
        val darkHsl = FloatArray(3)
        ColorUtils.colorToHSL(darkWave.toArgb(), darkHsl)
        assertTrue("Dark wave saturation should be vibrant, was ${darkHsl[1]}", darkHsl[1] >= 0.45f)
        assertTrue("Dark wave lightness should avoid near-white/black, was ${darkHsl[2]}", darkHsl[2] in 0.35f..0.70f)

        val dynamicLight = lightColorScheme(
            primary = Color(0xFF1A6B52),
            secondary = Color(0xFF4B5650), // dark muted charcoal dynamic secondary
            tertiary = Color(0xFF39657B),
            background = Color(0xFFF6FBF7),
        )
        val lightWave = resolveMaterialYouSecondaryWaveColor(dynamicLight, isDark = false)
        val lightHsl = FloatArray(3)
        ColorUtils.colorToHSL(lightWave.toArgb(), lightHsl)
        assertTrue("Light wave saturation should be vibrant, was ${lightHsl[1]}", lightHsl[1] >= 0.45f)
        assertTrue("Light wave lightness should avoid near-black/white, was ${lightHsl[2]}", lightHsl[2] in 0.28f..0.60f)

        val darkPalette = LanCastThemePalette.fromColorScheme(dynamicDark, isDark = true)
        assertFalse("Wave secondary hex must differ from raw washed-out white", darkPalette.secondary.equals("#C5CFC9", ignoreCase = true))
    }

    @Test
    fun builtInPresets_useRichFontsStaticDefaultsAndCleanWifiQr() {
        val presets = BoardPreset.builtInPresets("192.168.1.42", 8080, "123456")
        assertEquals("Expected 9 curated situations", 9, presets.size)

        val usedFonts = presets.flatMap { it.config.elements }.map { it.fontFamily }.toSet()
        assertTrue(
            "Presets should showcase diverse typography across families, got $usedFonts",
            usedFonts.containsAll(
                listOf(
                    BoardFontFamily.CLASSIC,
                    BoardFontFamily.ROUNDED,
                    BoardFontFamily.DISPLAY,
                    BoardFontFamily.POSTER,
                    BoardFontFamily.MONO,
                )
            )
        )

        val wifiPreset = presets.firstOrNull { it.id == "builtin_wifi" }
        assertNotNull("Guest Wi-Fi QR preset must exist", wifiPreset)
        assertEquals(BoardLayout.WIFI_SPLIT, wifiPreset!!.config.layout)
        val qrEl = wifiPreset.config.elements.first { it.widgetKind == BoardWidgetKind.QR_CODE }
        assertTrue("Wi-Fi QR must encode WIFI payload", qrEl.qrPayload.startsWith("WIFI:"))
        assertEquals("Wi-Fi QR must remain static", BoardLoopTextAnimation.NONE, qrEl.loopTextAnimation)
    }

    @Test
    fun boardReceiverAssets_preserveHighContrastBackgroundAnimations() {
        assertFalse("M3 shapes must not double-multiply with opacity: 0.20", BoardReceiverAssets.BOARD_CSS.contains("opacity: 0.20;"))
        assertFalse("LED grid must not wash out with mix-blend-mode: overlay", BoardReceiverAssets.BOARD_CSS.contains("mix-blend-mode: overlay;"))
        assertTrue("Pulse wave CSS must include central core aura", BoardReceiverAssets.BOARD_CSS.contains(".b-pulse-core"))
        val script = BoardReceiverAssets.buildBoardScript("identityUrl")
        assertTrue("Board receiver JS must include resolveContrastPartner", script.contains("resolveContrastPartner"))
    }

    @Test
    fun netlifyAsset_hasDualAnimationEngineAndNoPhoneAutoTheme() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val html = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }
        assertTrue("Netlify asset must include boardBgAnimLayer", html.contains("boardBgAnimLayer"))
        assertTrue("Netlify asset must include jiggle loop animation", html.contains("bLoopJiggle"))
        assertTrue("Netlify asset must include M3 shapes", html.contains("b-m3-shape"))
        assertTrue("Netlify asset must include high-contrast resolveContrastPartner", html.contains("resolveContrastPartner"))
        assertTrue("Netlify asset must include swatch group #sw", html.contains("id=\"sw\""))
        assertTrue("Netlify asset must include mode toggle #theme", html.contains("id=\"theme\""))
        assertTrue("Netlify asset must declare data-theme and data-accent overrides", html.contains("data-theme=\"dark\"") && html.contains("data-accent=\"blue\"") && html.contains("data-accent=\"purple\"") && html.contains("data-accent=\"green\"") && html.contains("data-accent=\"orange\""))
        assertTrue("Netlify asset must support OS dark mode preference", html.contains("prefers-color-scheme: dark"))
        assertTrue("Netlify asset must respect prefers-reduced-motion", html.contains("prefers-reduced-motion: reduce"))
        assertTrue("Netlify asset must define --a and --a2 accent tokens", html.contains("--a:") && html.contains("--a2:"))
        listOf("#0891b2", "#22d3ee", "#7c3aed", "#a78bfa", "#059669", "#34d399", "#ea580c", "#fb923c").forEach { hex ->
            assertTrue("Netlify asset must include accent hex $hex", html.contains(hex))
        }
        assertTrue("Netlify asset must persist theme and accent in localStorage", html.contains("lancast_nf_theme") && html.contains("lancast_nf_accent"))
        assertTrue("Netlify asset must update color-scheme", html.contains("colorScheme"))
        assertFalse("Netlify asset must NOT auto-apply phone Material You theme", html.contains("applyThemePalette"))
    }

    @Test
    fun boardCodec_roundTripsAndClampsZoomScaleAndDefaultsLegacy() {
        val zoomed = BoardConfig(zoomScale = 1.4f)
        val restored = BoardConfig.fromJsonString(zoomed.toJsonString())
        assertNotNull(restored)
        assertEquals(1.4f, restored!!.zoomScale, 0.001f)

        val tooHigh = JSONObject(zoomed.toJsonString()).apply { put("zoomScale", 9.0) }
        assertEquals(2.5f, BoardConfig.fromJson(tooHigh).zoomScale, 0.001f)

        val tooLow = JSONObject(zoomed.toJsonString()).apply { put("zoomScale", 0.1) }
        assertEquals(0.5f, BoardConfig.fromJson(tooLow).zoomScale, 0.001f)

        val legacyMissingZoom = JSONObject().apply {
            put("title", "Legacy")
            put("body", "No zoom field")
        }
        assertEquals(1.0f, BoardConfig.fromJson(legacyMissingZoom).zoomScale, 0.001f)
    }

    @Test
    fun watchReceiver_hudAutoFadesWithHoverPauseAndIncludesZoomControls() {
        val palette = LanCastThemePalette(
            primary = "#01E1A4",
            onPrimary = "#02140F",
            secondary = "#38BDF8",
            background = "#051612",
            surface = "#072921",
            surfaceHigh = "#0B3A2F",
            text = "#ECFFF9",
            muted = "#8BE0C8",
            isDark = true,
        )
        val html = WatchWebAssets.buildWatchReceiverHtml(false, palette)
        assertFalse("HUD must not force inline opacity = 1", html.contains("hud.style.opacity = '1'"))
        assertTrue("HUD gate check must use getComputedStyle", html.contains("getComputedStyle(pinGate)"))
        assertTrue("HUD must guard showHudTemporarily on modeChanged during casting", html.contains("if (modeChanged) showHudTemporarily()"))
        assertTrue("HUD must pause auto-fade while hovering/focusing", html.contains("hudInteracting"))
        assertTrue("HUD focus pause must only trigger on :focus-visible", html.contains(":focus-visible"))
        assertTrue("HUD must release focus on pointer button click so bar fades", html.contains("e.detail > 0"))
        assertTrue("HUD must filter small pointer jitter", html.contains("lastMoveX"))
        assertTrue("HUD must ignore sticky mouseenter from touch", html.contains("lastPointerType === 'touch'"))
        assertTrue("HUD must allow clicks through empty bar space", html.contains("pointer-events: none;"))
        assertFalse("Watch HTML must remove receiver zoom controls per user instruction", html.contains("id=\"zoomOutBtn\"") || html.contains("id=\"zoomInBtn\""))
        assertTrue("Watch HTML must normalize mobile text scaling", html.contains("text-size-adjust: 100%"))
        assertTrue("Watch HTML must include board effective zoom helper", html.contains("getBoardEffectiveZoom"))
        assertTrue("Watch HTML must include refitBoardText on resize", html.contains("refitBoardText()"))
        assertTrue("Board layer wrapper must scale from center", html.contains("transform-origin: center center;"))
    }

    @Test
    fun netlifyReceiver_hudAutoFadesNormalizesTextAndOmitsReceiverZoomControls() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val html = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }
        assertFalse("HUD must not force inline opacity = 1", html.contains("hud.style.opacity = '1'"))
        assertTrue("HUD gate check must use getComputedStyle", html.contains("getComputedStyle(pairGate)"))
        assertTrue("HUD must guard showHudTemporarily on modeChanged during casting", html.contains("if (modeChanged) showHudTemporarily()"))
        assertTrue("HUD must pause auto-fade while hovering/focusing", html.contains("hudInteracting"))
        assertTrue("HUD focus pause must only trigger on :focus-visible", html.contains(":focus-visible"))
        assertTrue("HUD must release focus on pointer button click so bar fades", html.contains("e.detail > 0"))
        assertTrue("HUD must filter small pointer jitter", html.contains("lastMoveX"))
        assertTrue("HUD must ignore sticky mouseenter from touch", html.contains("lastPointerType === 'touch'"))
        assertFalse("Netlify HTML must remove receiver zoom controls per user instruction", html.contains("id=\"zoomOutBtn\"") || html.contains("id=\"zoomInBtn\""))
        assertTrue("Netlify HTML must normalize mobile text scaling", html.contains("text-size-adjust: 100%"))
        assertTrue("Netlify HTML must include board effective zoom helper", html.contains("getBoardEffectiveZoom"))
        assertTrue("Netlify HTML must include refitBoardText on resize", html.contains("refitBoardText()"))
        assertTrue("Netlify HTML must keep board centered on zoom", html.contains("transform-origin: center center;"))
    }

    @Test
    fun wifiQr_roundTripsEscapedCredentialsAndOpenNetwork() {
        val wpaPayload = BoardWifiQr.encodePayload("Cafe;Guest:1", "p@ss\\word", BoardWifiQr.Security.WPA)
        val parsedWpa = BoardWifiQr.parsePayload(wpaPayload)
        assertNotNull(parsedWpa)
        assertEquals("Cafe;Guest:1", parsedWpa!!.first)
        assertEquals("p@ss\\word", parsedWpa.second)
        assertEquals(BoardWifiQr.Security.WPA, parsedWpa.third)

        val openPayload = BoardWifiQr.encodePayload("LobbyOpen", "ignored", BoardWifiQr.Security.OPEN)
        assertFalse("Open Wi-Fi QR must omit password field", openPayload.contains("P:"))
        val parsedOpen = BoardWifiQr.parsePayload(openPayload)
        assertNotNull(parsedOpen)
        assertEquals("LobbyOpen", parsedOpen!!.first)
        assertEquals(BoardWifiQr.Security.OPEN, parsedOpen.third)
    }

    @Test
    fun boardHelpers_splitQrStaticMatchPresetsSafeInvertAndDisableSelection() {
        val base = BoardConfig.quick(title = "Lobby Info", body = "Scan to connect", theme = BoardTheme.MIDNIGHT)
        val split = base.withAddedQrSplit("https://example.com", "Scan Here")
        val titleEl = split.elementById("title")!!
        val qrEl = split.elements.first { it.widgetKind == BoardWidgetKind.QR_CODE }
        assertTrue("Auto-split must shift title left", titleEl.xPct < 0.45f)
        assertTrue("Auto-split must place QR right", qrEl.xPct > 0.65f)
        assertEquals("Added QR must stay static for easy scanning", BoardLoopTextAnimation.NONE, qrEl.loopTextAnimation)

        val presets = BoardPreset.builtInPresets("192.168.1.42", 8080, "123456")
        assertTrue("Guest Wi-Fi preset must exist", presets.any { it.id == "builtin_wifi" })
        presets.forEach { preset ->
            assertTrue("Preset ${preset.id} must match itself", preset.config.matchesPreset(preset))
            preset.config.elements
                .filter { it.widgetKind == BoardWidgetKind.QR_CODE }
                .forEach { el ->
                    assertEquals("QR widget in ${preset.id} must not bob/float", BoardLoopTextAnimation.NONE, el.loopTextAnimation)
                }
        }

        val swatches = base.themeSwatches()
        assertTrue("Swatches must include active theme accent", swatches.contains(BoardTheme.MIDNIGHT.accentHex.uppercase()))
        assertTrue("Swatches must include active theme secondary", swatches.contains(BoardTheme.MIDNIGHT.secondaryAccentHex.uppercase()))

        val noShadow = base.updateElement("title") { it.copy(shadowEnabled = false) }
        val inverted = noShadow.withInvertedColors()
        val backDark = inverted.withInvertedColors()
        assertFalse("Inverting must preserve manual shadowEnabled = false", backDark.elementById("title")!!.shadowEnabled)
        assertEquals("Midnight inverted ink should be neutral slate, not hardcoded emerald", "#0F172A", inverted.elementById("title")!!.textColorHex)

        assertTrue("Board receiver must disable accidental text selection", BoardReceiverAssets.BOARD_CSS.contains("user-select: none;"))
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val netlifyHtml = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }
        val boardSection = netlifyHtml.substringAfter("#castTextBoard {").substringBefore("}")
        assertTrue("Netlify board stage must disable accidental text selection", boardSection.contains("user-select: none;"))
    }

    @Test
    fun embedHelper_normalizesProvidersAndRejectsUnsafeSchemes() {
        val slides = BoardEmbedHelper.toEmbedUrl("https://docs.google.com/presentation/d/abc123_XYZ/edit#slide=id.p")
        assertEquals("https://docs.google.com/presentation/d/abc123_XYZ/embed?start=false&loop=false&delayms=5000", slides)
        assertEquals("GOOGLE SLIDES", BoardEmbedHelper.detectProvider(slides))

        val yt = BoardEmbedHelper.toEmbedUrl("https://youtu.be/dQw4w9WgXcQ")
        assertEquals("https://www.youtube.com/embed/dQw4w9WgXcQ?rel=0&modestbranding=1", yt)
        assertEquals("YOUTUBE", BoardEmbedHelper.detectProvider(yt))

        val vimeo = BoardEmbedHelper.toEmbedUrl("https://vimeo.com/123456789")
        assertEquals("https://player.vimeo.com/video/123456789", vimeo)
        assertEquals("VIMEO", BoardEmbedHelper.detectProvider(vimeo))

        val figma = BoardEmbedHelper.toEmbedUrl("https://www.figma.com/design/abc/Deck")
        assertTrue(figma.startsWith("https://www.figma.com/embed?embed_host=lancast&url="))
        assertEquals("FIGMA", BoardEmbedHelper.detectProvider(figma))

        val oneDrive = BoardEmbedHelper.toEmbedUrl("https://onedrive.live.com/embed?resid=1234&em=2")
        assertEquals("ONEDRIVE", BoardEmbedHelper.detectProvider(oneDrive))

        assertEquals("", BoardEmbedHelper.toEmbedUrl("javascript:alert(1)"))
        assertEquals("", BoardEmbedHelper.toEmbedUrl("data:text/html,<script>alert(1)</script>"))
        assertEquals("", BoardEmbedHelper.toEmbedUrl("file:///etc/passwd"))
        assertEquals("", BoardEmbedHelper.toEmbedUrl("not a url"))
    }

    @Test
    fun boardCodec_andReceivers_supportEmbedInfoAgendaAndProgressWidgets() {
        val base = BoardConfig.quick(title = "Team Sync", theme = BoardTheme.MIDNIGHT)
            .withEmbedPresentation("https://docs.google.com/presentation/d/deck123/edit", "Q4 Roadmap")
        val withExtras = base.copy(
            elements = base.elements + listOf(
                BoardElement(
                    id = "info_1",
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.INFO_CARD,
                    name = "Info Card",
                    text = "ROOM\nConf B\nLevel 3",
                ),
                BoardElement(
                    id = "agenda_1",
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.AGENDA,
                    name = "Agenda",
                    text = "10:00 | Intro\n10:30 | Demo",
                ),
                BoardElement(
                    id = "prog_1",
                    kind = BoardElementKind.WIDGET,
                    widgetKind = BoardWidgetKind.PROGRESS,
                    name = "Progress",
                    text = "Check-In",
                    progressPct = 78,
                ),
            ),
        )

        val restored = BoardConfig.fromJsonString(withExtras.toJsonString())
        assertNotNull(restored)
        restored!!

        val embed = restored.elements.firstOrNull { it.widgetKind == BoardWidgetKind.EMBED_LINK }
        assertNotNull(embed)
        assertEquals("Q4 Roadmap", embed!!.embedLabel)
        assertTrue(embed.embedUrl.contains("/embed?start=false"))
        assertTrue(embed.showEmbedChrome)

        val info = restored.elementById("info_1")
        assertNotNull(info)
        assertEquals(BoardWidgetKind.INFO_CARD, info!!.widgetKind)

        val agenda = restored.elementById("agenda_1")
        assertNotNull(agenda)
        assertEquals(BoardWidgetKind.AGENDA, agenda!!.widgetKind)

        val prog = restored.elementById("prog_1")
        assertNotNull(prog)
        assertEquals(78, prog!!.progressPct)

        val script = BoardReceiverAssets.buildBoardScript("identityUrl")
        assertTrue("Local receiver must render EMBED_LINK", script.contains("wk === 'EMBED_LINK'"))
        assertTrue("Local receiver must sandbox iframes", script.contains("sandbox"))
        assertTrue("Local receiver must render INFO_CARD", script.contains("wk === 'INFO_CARD'"))
        assertTrue("Local receiver must render AGENDA", script.contains("wk === 'AGENDA'"))
        assertTrue("Local receiver must render PROGRESS", script.contains("wk === 'PROGRESS'"))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val netlifyHtml = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }
        assertTrue("Netlify receiver must render EMBED_LINK", netlifyHtml.contains("wk === 'EMBED_LINK'"))
        assertTrue("Netlify receiver must render AGENDA", netlifyHtml.contains("wk === 'AGENDA'"))
        assertTrue("Netlify receiver must render INFO_CARD", netlifyHtml.contains("wk === 'INFO_CARD'"))
        assertTrue("Netlify receiver must render PROGRESS", netlifyHtml.contains("wk === 'PROGRESS'"))
    }

    @Test
    fun boardCodec_persistsStructuredLayoutFieldsAndLoadsLegacyAsCustom() {
        val legacyMissingLayout = JSONObject().apply {
            put("title", "Legacy Sign")
            put("body", "Kept intact")
        }
        val loadedLegacy = BoardConfig.fromJson(legacyMissingLayout)
        assertEquals("Legacy boards without layout must load as CUSTOM", BoardLayout.CUSTOM, loadedLegacy.layout)

        val structured = BoardPreset.forSituation(BoardSituation.DND, BoardTheme.NEON_ROSE, use24Hour = true)
            .withAddon(BoardAddonKind.PHOTO)
            .copy(
                dndHasEndTime = true,
                targetTimeHour = 17,
                targetTimeMinute = 30,
                embedAsQr = true,
                background = BoardPreset.forSituation(BoardSituation.DND).background.copy(
                    imageDataUri = "data:image/jpeg;base64,/9j/4AAQ",
                ),
            )
        val restored = BoardConfig.fromJsonString(structured.toJsonString())
        assertNotNull(restored)
        restored!!
        assertEquals(BoardLayout.DND_MESSAGE, restored.layout)
        assertEquals(BoardSituation.DND, restored.situation)
        assertEquals(BoardAddonKind.PHOTO, restored.addonKind)
        assertTrue(restored.embedAsQr)
        assertTrue(restored.use24Hour)
        assertTrue(restored.dndHasEndTime)
        assertEquals("data:image/jpeg;base64,/9j/4AAQ", restored.background.imageDataUri)
    }

    @Test
    fun targetTime_rollsOverTomorrowAndRespects12And24HourFormat() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = nowCal.timeInMillis

        val earlierToday = BoardConfig(targetTimeHour = 9, targetTimeMinute = 15, use24Hour = false)
        assertEquals("Tomorrow 9:15 AM", earlierToday.formattedTargetTime(nowMs, use24Hour = false))
        assertEquals("Tomorrow 09:15", earlierToday.formattedTargetTime(nowMs, use24Hour = true))

        val laterToday = BoardConfig(targetTimeHour = 18, targetTimeMinute = 5, use24Hour = false)
        assertEquals("6:05 PM", laterToday.formattedTargetTime(nowMs, use24Hour = false))
        assertEquals("18:05", laterToday.formattedTargetTime(nowMs, use24Hour = true))
    }

    @Test
    fun scheduleHelper_evaluatesBeforeActiveAndFinishedFromClock() {
        val rows = BoardScheduleHelper.parseRows(
            "09:30 | Arrival & Coffee\n10:00 | Keynote\n11:00 - 12:00 | Q&A",
        )
        assertEquals(3, rows.size)

        val before = BoardScheduleHelper.evaluateAtMinutes(rows, 9 * 60)
        assertEquals(BoardScheduleState.BEFORE_FIRST, before.state)
        assertEquals("Arrival & Coffee", before.next?.title)

        val duringFirst = BoardScheduleHelper.evaluateAtMinutes(rows, 9 * 60 + 45)
        assertEquals(BoardScheduleState.ACTIVE, duringFirst.state)
        assertEquals("Arrival & Coffee", duringFirst.current?.title)
        assertEquals("Keynote", duringFirst.next?.title)

        val duringLast = BoardScheduleHelper.evaluateAtMinutes(rows, 11 * 60 + 30)
        assertEquals(BoardScheduleState.ACTIVE, duringLast.state)
        assertEquals("Q&A", duringLast.current?.title)
        assertEquals(null, duringLast.next)

        val afterLast = BoardScheduleHelper.evaluateAtMinutes(rows, 12 * 60 + 5)
        assertEquals(BoardScheduleState.FINISHED, afterLast.state)
    }

    @Test
    fun nowServing_andOverflowHelper_behaveAsExpected() {
        val numeric = BoardPreset.forSituation(BoardSituation.NOW_SERVING)
        assertTrue(numeric.isNumericServing())
        assertEquals("43", numeric.withIncrementedServing().title)

        val prefixed = numeric.updateRoleText("title", "A-09") { numeric.elementById("title")!! }
        assertTrue(prefixed.isNumericServing())
        assertEquals("A-10", prefixed.withIncrementedServing().title)

        val named = numeric.updateRoleText("title", "Sarah Connor") { numeric.elementById("title")!! }
        assertFalse(named.isNumericServing())

        val shortOk = BoardOverflowHelper.check(BoardPreset.forSituation(BoardSituation.ANNOUNCEMENT))
        assertFalse(shortOk.isOverflowing)

        val longText = BoardPreset.forSituation(BoardSituation.ANNOUNCEMENT).updateRoleText(
            "body",
            List(180) { "announcement" }.joinToString(" "),
        ) { numeric.elementById("body")!! }
        assertTrue(BoardOverflowHelper.check(longText).isOverflowing)
    }

    @Test
    fun tvAndNetlifyRenderers_supportStructuredLayoutsAndGoogleFonts() {
        val script = BoardReceiverAssets.buildBoardScript("identityUrl")
        listOf(
            "CENTERED_TIMER",
            "TIMER_QR",
            "LARGE_TIME",
            "WIFI_SPLIT",
            "SCHEDULE_TWO_LEVEL",
            "DND_MESSAGE",
            "NOW_SERVING",
            "computeBoardCountdownRem",
            "evaluateBoardSchedule",
        ).forEach { token ->
            assertTrue("TV script missing $token", script.contains(token))
        }
        assertTrue(BoardReceiverAssets.BOARD_CSS.contains(".b-struct-stage"))
        assertTrue(BoardReceiverAssets.BOARD_CSS.contains("64px * var(--b-scale)"))
        assertTrue(BoardReceiverAssets.BOARD_CSS.contains("tabular-nums"))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val netlifyHtml = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }
        assertTrue("Netlify must load Google Fonts", netlifyHtml.contains("fonts.googleapis.com/css2"))
        listOf("Space+Grotesk", "Plus+Jakarta+Sans", "Playfair+Display", "JetBrains+Mono", "Bebas+Neue").forEach { fam ->
            assertTrue("Netlify Google Fonts missing $fam", netlifyHtml.contains(fam))
        }
        assertTrue("Netlify must include structured stage CSS", netlifyHtml.contains(".b-struct-stage"))
        assertTrue("Netlify must evaluate schedules", netlifyHtml.contains("evaluateBoardSchedule"))
    }
}
