package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.model.BoardConfig
import com.example.model.BoardFontFamily
import com.example.model.BoardFontWeight
import com.example.model.BoardTimerMode
import com.example.ui.theme.BebasNeueFont
import com.example.ui.theme.InterFont
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OutfitFont
import com.example.ui.theme.PacificoFont
import com.example.ui.theme.PlayfairDisplayFont
import com.example.ui.theme.PlusJakartaSansFont
import com.example.ui.theme.SpaceGrotesk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun parseBoardHex(hex: String?, fallback: Color = Color(0xFF01E1A4)): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(hex.trim())) }.getOrDefault(fallback)
}

internal fun resolveBoardFontFamily(family: BoardFontFamily): FontFamily = when (family) {
    BoardFontFamily.CLASSIC -> InterFont
    BoardFontFamily.SANS -> PlusJakartaSansFont
    BoardFontFamily.ROUNDED -> OutfitFont
    BoardFontFamily.DISPLAY -> SpaceGrotesk
    BoardFontFamily.SERIF -> PlayfairDisplayFont
    BoardFontFamily.SCRIPT -> PacificoFont
    BoardFontFamily.POSTER -> BebasNeueFont
    BoardFontFamily.MONO -> JetBrainsMono
}

internal fun resolveBoardFontWeight(weight: BoardFontWeight): FontWeight = when (weight) {
    BoardFontWeight.REGULAR -> FontWeight.Normal
    BoardFontWeight.MEDIUM -> FontWeight.Medium
    BoardFontWeight.SEMIBOLD -> FontWeight.SemiBold
    BoardFontWeight.BOLD -> FontWeight.Bold
    BoardFontWeight.BLACK -> FontWeight.Black
}

internal fun formatBoardClockShort(totalSec: Int): String {
    val neg = totalSec < 0
    val absSec = kotlin.math.abs(totalSec)
    val h = absSec / 3600
    val m = (absSec % 3600) / 60
    val s = absSec % 60
    val body = if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
    return if (neg) "-$body" else body
}

internal fun computeTimerDisplayText(config: BoardConfig, nowMs: Long): String = when (config.timerMode) {
    BoardTimerMode.COUNTDOWN -> {
        val rem = if (config.timerRunning && config.timerEndEpochMs > 0L) {
            ((config.timerEndEpochMs - nowMs) / 1000L).toInt()
        } else {
            config.countdownDurationSec
        }
        when {
            rem <= 0 && !config.allowOvertime -> config.timerFinishedText.ifBlank { "Time's Up!" }
            else -> formatBoardClockShort(rem)
        }
    }
    BoardTimerMode.COUNTDOWN_TO_TIME -> {
        val targetMs = config.computeNextTargetEpochMs(nowMs)
        val rem = ((targetMs - nowMs) / 1000L).toInt().coerceAtLeast(0)
        formatBoardClockShort(rem)
    }
    BoardTimerMode.STOPWATCH -> {
        val elapsed = if (config.timerRunning && config.timerStartEpochMs > 0L) {
            ((nowMs - config.timerStartEpochMs) / 1000L).toInt().coerceAtLeast(0)
        } else 0
        formatBoardClockShort(elapsed)
    }
    BoardTimerMode.CLOCK -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
    BoardTimerMode.NONE -> ""
}
