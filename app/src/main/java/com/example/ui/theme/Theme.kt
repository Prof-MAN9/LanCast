package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat

private val LanCastDarkColorScheme = darkColorScheme(
    primary = MdDarkPrimary,
    onPrimary = MdDarkOnPrimary,
    primaryContainer = MdDarkPrimaryContainer,
    onPrimaryContainer = MdDarkOnPrimaryContainer,
    secondary = MdDarkSecondary,
    onSecondary = MdDarkOnSecondary,
    secondaryContainer = MdDarkSecondaryContainer,
    onSecondaryContainer = MdDarkOnSecondaryContainer,
    tertiary = MdDarkTertiary,
    onTertiary = MdDarkOnTertiary,
    tertiaryContainer = MdDarkTertiaryContainer,
    onTertiaryContainer = MdDarkOnTertiaryContainer,
    error = MdDarkError,
    onError = MdDarkOnError,
    errorContainer = MdDarkErrorContainer,
    onErrorContainer = MdDarkOnErrorContainer,
    background = MdDarkBackground,
    onBackground = MdDarkOnBackground,
    surface = MdDarkSurface,
    onSurface = MdDarkOnSurface,
    surfaceVariant = MdDarkSurfaceVariant,
    onSurfaceVariant = MdDarkOnSurfaceVariant,
    outline = MdDarkOutline,
    outlineVariant = MdDarkOutlineVariant,
    surfaceContainerLowest = MdDarkSurfaceContainerLowest,
    surfaceContainerLow = MdDarkSurfaceContainerLow,
    surfaceContainer = MdDarkSurfaceContainer,
    surfaceContainerHigh = MdDarkSurfaceContainerHigh,
    surfaceContainerHighest = MdDarkSurfaceContainerHighest,
)

private val LanCastLightColorScheme = lightColorScheme(
    primary = MdLightPrimary,
    onPrimary = MdLightOnPrimary,
    primaryContainer = MdLightPrimaryContainer,
    onPrimaryContainer = MdLightOnPrimaryContainer,
    secondary = MdLightSecondary,
    onSecondary = MdLightOnSecondary,
    secondaryContainer = MdLightSecondaryContainer,
    onSecondaryContainer = MdLightOnSecondaryContainer,
    tertiary = MdLightTertiary,
    onTertiary = MdLightOnTertiary,
    tertiaryContainer = MdLightTertiaryContainer,
    onTertiaryContainer = MdLightOnTertiaryContainer,
    error = MdLightError,
    onError = MdLightOnError,
    errorContainer = MdLightErrorContainer,
    onErrorContainer = MdLightOnErrorContainer,
    background = MdLightBackground,
    onBackground = MdLightOnBackground,
    surface = MdLightSurface,
    onSurface = MdLightOnSurface,
    surfaceVariant = MdLightSurfaceVariant,
    onSurfaceVariant = MdLightOnSurfaceVariant,
    outline = MdLightOutline,
    outlineVariant = MdLightOutlineVariant,
    surfaceContainerLowest = MdLightSurfaceContainerLowest,
    surfaceContainerLow = MdLightSurfaceContainerLow,
    surfaceContainer = MdLightSurfaceContainer,
    surfaceContainerHigh = MdLightSurfaceContainerHigh,
    surfaceContainerHighest = MdLightSurfaceContainerHighest,
)

// Expressive Material 3 shape ramp — soft, unified rounding across all cards and controls
val LanCastShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LanCastTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            runCatching {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }.getOrElse {
                if (darkTheme) LanCastDarkColorScheme else LanCastLightColorScheme
            }
        }
        darkTheme -> LanCastDarkColorScheme
        else -> LanCastLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LanCastTypography,
        shapes = LanCastShapes,
        content = content,
    )
}

/**
 * Compact serializable snapshot of the active Material You (M3) ColorScheme,
 * sent exclusively to the local LAN `/watch` receiver (never to the public Netlify site).
 */
data class LanCastThemePalette(
    val primary: String,
    val onPrimary: String,
    val secondary: String,
    val background: String,
    val surface: String,
    val surfaceHigh: String,
    val text: String,
    val muted: String,
    val isDark: Boolean,
) {
    fun toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("primary", primary)
        put("onPrimary", onPrimary)
        put("secondary", secondary)
        put("background", background)
        put("surface", surface)
        put("surfaceHigh", surfaceHigh)
        put("text", text)
        put("muted", muted)
        put("isDark", isDark)
    }

    companion object {
        val DEFAULT = LanCastThemePalette(
            primary = "#01E1A4",
            onPrimary = "#02261E",
            secondary = "#019D75",
            background = "#051612",
            surface = "#072921",
            surfaceHigh = "#041B16",
            text = "#ECFFF9",
            muted = "#7DC8B4",
            isDark = true,
        )

        fun fromColorScheme(cs: androidx.compose.material3.ColorScheme, isDark: Boolean): LanCastThemePalette =
            LanCastThemePalette(
                primary = cs.primary.toHexRgb(),
                onPrimary = cs.onPrimary.toHexRgb(),
                secondary = resolveMaterialYouSecondaryWaveColor(cs, isDark).toHexRgb(),
                background = cs.surfaceContainerLowest.toHexRgb(),
                surface = cs.surfaceContainerLow.toHexRgb(),
                surfaceHigh = cs.surfaceContainerHigh.toHexRgb(),
                text = cs.onSurface.toHexRgb(),
                muted = cs.onSurfaceVariant.toHexRgb(),
                isDark = isDark,
            )

        private fun parseRgb(hex: String): Triple<Int, Int, Int>? {
            val raw = hex.trim().removePrefix("#")
            val full = if (raw.length == 3) buildString { raw.forEach { append(it); append(it) } } else raw
            if (full.length != 6) return null
            val n = full.toIntOrNull(16) ?: return null
            return Triple((n shr 16) and 0xFF, (n shr 8) and 0xFF, n and 0xFF)
        }

        fun hexToRgba(hex: String, alpha: Float, fallback: String = "rgba(1,225,164,0.30)"): String {
            val (r, g, b) = parseRgb(hex) ?: return fallback
            val a = alpha.coerceIn(0f, 1f)
            return String.format(java.util.Locale.US, "rgba(%d,%d,%d,%.2f)", r, g, b, a)
        }

        fun mixHex(hexA: String, hexB: String, weightA: Float): String {
            val a = parseRgb(hexA) ?: return hexB
            val b = parseRgb(hexB) ?: return hexA
            val w = weightA.coerceIn(0f, 1f)
            val r = kotlin.math.round(a.first * w + b.first * (1f - w)).toInt().coerceIn(0, 255)
            val g = kotlin.math.round(a.second * w + b.second * (1f - w)).toInt().coerceIn(0, 255)
            val bl = kotlin.math.round(a.third * w + b.third * (1f - w)).toInt().coerceIn(0, 255)
            return String.format(java.util.Locale.US, "#%02X%02X%02X", r, g, bl)
        }
    }
}

/**
 * Derives a vibrant secondary accent color from Material You's `ColorScheme.secondary`.
 * Dynamic Android 12+ schemes derive `secondary` from low-chroma neutral accent (`a2`) which
 * frequently resolves near-white in dark mode or near-black in light mode. Preserving the
 * Material You `secondary` hue while boosting chroma and clamping lightness guarantees crisp,
 * colorful secondary Wi-Fi waves that are never pure white, black, or muddy gray.
 */
fun resolveMaterialYouSecondaryWaveColor(
    cs: androidx.compose.material3.ColorScheme,
    isDark: Boolean = cs.background.luminance() < 0.5f,
): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(cs.secondary.toArgb(), hsl)
    val sat = hsl[1]
    val lum = hsl[2]
    if (sat >= 0.40f && lum in 0.28f..0.68f) {
        return cs.secondary
    }
    if (sat < 0.08f) {
        val altHsl = FloatArray(3)
        ColorUtils.colorToHSL(cs.tertiary.toArgb(), altHsl)
        if (altHsl[1] >= 0.12f) {
            hsl[0] = altHsl[0]
        } else {
            val priHsl = FloatArray(3)
            ColorUtils.colorToHSL(cs.primary.toArgb(), priHsl)
            hsl[0] = (priHsl[0] + 38f) % 360f
        }
    }
    hsl[1] = sat.coerceAtLeast(0.56f).coerceIn(0.56f, 0.86f)
    hsl[2] = if (isDark) lum.coerceIn(0.48f, 0.64f) else lum.coerceIn(0.34f, 0.48f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Color.toHexRgb(): String {
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return String.format(java.util.Locale.US, "#%02X%02X%02X", r, g, b)
}

