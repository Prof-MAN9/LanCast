package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.example.ui.theme.resolveMaterialYouSecondaryWaveColor

/**
 * In-app LanCast logo mark drawn with exact `ic_lancast_logo.xml` geometry
 * so it automatically adapts to Material You dynamic colors on every device.
 *
 * Launcher icons and static image resources remain unchanged.
 */
@Composable
fun ThemedLanCastLogo(
    contentDescription: String?,
    modifier: Modifier = Modifier,
    frameColor: Color = MaterialTheme.colorScheme.primary,
    waveColor: Color = resolveMaterialYouSecondaryWaveColor(MaterialTheme.colorScheme),
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier) {
        val sx = size.width / 100f
        val sy = size.height / 100f
        val uniform = minOf(sx, sy)

        withTransform({
            translate(left = (size.width - 100f * uniform) * 0.5f, top = (size.height - 100f * uniform) * 0.5f)
            scale(scaleX = uniform, scaleY = uniform, pivot = Offset.Zero)
            scale(scaleX = 1.22f, scaleY = 1.22f, pivot = Offset(50f, 50f))
        }) {
            // Rounded screen frame
            drawRoundRect(
                color = frameColor,
                topLeft = Offset(16.6f, 23.2f),
                size = Size(66.8f, 53.5f),
                cornerRadius = CornerRadius(11.3f, 11.3f),
                style = Stroke(width = 6.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            // Broadcast dot
            drawCircle(
                color = frameColor,
                radius = 6.6f,
                center = Offset(65f, 41f),
            )
            // Outer broadcast arc: M16.4,49.9 A26.8,26.8 0 0 1 43.2,76.7
            val outerArc = Path().apply {
                arcTo(
                    rect = Rect(left = -10.4f, top = 49.9f, right = 43.2f, bottom = 103.5f),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = true,
                )
            }
            drawPath(
                path = outerArc,
                color = waveColor,
                style = Stroke(width = 6.4f, cap = StrokeCap.Round),
            )
            // Inner broadcast arc: M16.4,63.2 A13.5,13.5 0 0 1 29.9,76.7
            val innerArc = Path().apply {
                arcTo(
                    rect = Rect(left = 2.9f, top = 63.2f, right = 29.9f, bottom = 90.2f),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = true,
                )
            }
            drawPath(
                path = innerArc,
                color = waveColor,
                style = Stroke(width = 6.4f, cap = StrokeCap.Round),
            )
        }
    }
}
