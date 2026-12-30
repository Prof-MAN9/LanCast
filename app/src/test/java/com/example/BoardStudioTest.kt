package com.example

import com.example.model.BoardBgAnimation
import com.example.model.BoardConfig
import com.example.model.BoardElementKind
import com.example.model.BoardFontFamily
import com.example.model.BoardLoopTextAnimation
import com.example.model.BoardOpenAnimation
import com.example.model.BoardPreset
import com.example.model.BoardTimerMode
import com.example.model.BoardWidgetKind
import com.example.server.BoardReceiverAssets
import com.example.server.WatchWebAssets
import com.example.ui.theme.LanCastThemePalette
import com.example.ui.theme.resolveMaterialYouSecondaryWaveColor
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
        assertTrue("Expected at least 10 showcase presets", presets.size >= 10)

        val ids = presets.map { it.id }.toSet()
        assertEquals("Preset IDs must be unique", presets.size, ids.size)

        val hexRegex = Regex("^#[0-9A-Fa-f]{6}$")
        presets.forEach { preset ->
            assertTrue("Preset ${preset.id} must have displayable content", preset.config.hasDisplayableContent())
            assertTrue("Invalid startHex in ${preset.id}", hexRegex.matches(preset.config.background.startHex))
            assertTrue("Invalid endHex in ${preset.id}", hexRegex.matches(preset.config.background.endHex))
            assertTrue("Invalid accentHex in ${preset.id}", hexRegex.matches(preset.config.theme.accentHex))
        }

        // Verify showcase variety requested by user
        assertTrue(presets.any { it.config.elements.any { el -> el.widgetKind == BoardWidgetKind.QR_CODE && el.qrSize > 0 } })
        assertTrue(presets.any { it.config.elements.any { el -> el.loopTextAnimation == BoardLoopTextAnimation.JIGGLE } })
        assertTrue(presets.any { it.config.elements.any { el -> el.loopTextAnimation == BoardLoopTextAnimation.MARQUEE } })
        assertTrue(presets.any { it.config.background.loopAnimation == BoardBgAnimation.MOVING_BLURS && it.config.background.glassEnabled })
        assertTrue(presets.any { it.config.background.loopAnimation == BoardBgAnimation.M3_SHAPES })
        assertTrue(presets.any { it.config.background.loopAnimation == BoardBgAnimation.BOKEH_GLOW })
        assertTrue(presets.any { it.config.timerMode == BoardTimerMode.COUNTDOWN })
        assertTrue(presets.any { it.config.timerMode == BoardTimerMode.COUNTDOWN_TO_TIME })
        assertTrue(presets.any { it.config.timerMode == BoardTimerMode.CLOCK })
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
    fun builtInPresets_useRichFontsHighContrastAnimationsAndNonOverlappingJoinQr() {
        val presets = BoardPreset.builtInPresets("192.168.1.42", 8080, "123456")
        assertTrue("Expected 12 showcase presets", presets.size >= 12)

        val usedFonts = presets.flatMap { it.config.elements }.map { it.fontFamily }.toSet()
        assertTrue(
            "Presets should showcase diverse typography across families, got $usedFonts",
            usedFonts.containsAll(
                listOf(
                    BoardFontFamily.CLASSIC,
                    BoardFontFamily.ROUNDED,
                    BoardFontFamily.SERIF,
                    BoardFontFamily.SCRIPT,
                    BoardFontFamily.POSTER,
                    BoardFontFamily.DISPLAY,
                    BoardFontFamily.MONO,
                )
            )
        )
        assertTrue(presets.any { it.config.background.loopAnimation == BoardBgAnimation.PULSE_WAVE })
        assertTrue(presets.any { it.config.background.loopAnimation == BoardBgAnimation.GRID_DRIFT })

        val joinPreset = presets.firstOrNull { it.id == "builtin_wifi" }
        assertNotNull("Join QR preset must exist", joinPreset)
        val titleEl = joinPreset!!.config.elementById("title")!!
        val qrEl = joinPreset.config.elements.first { it.widgetKind == BoardWidgetKind.QR_CODE }
        assertTrue("Join QR title must sit cleanly on left column", titleEl.xPct < 0.45f)
        assertTrue("Join QR widget must sit cleanly on right column", qrEl.xPct > 0.65f)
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
        assertTrue("Netlify asset must include manual color preset button", html.contains("colorPresetBtn"))
        assertFalse("Netlify asset must NOT auto-apply phone Material You theme", html.contains("applyThemePalette"))
    }
}
