package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.StreamStatus

/**
 * Minimal Material 3 vector/Canvas casting status graphic anchored by the LanCast brand mark.
 */
@Composable
fun CastStatusGraphic(
    status: StreamStatus,
    isMirroring: Boolean,
    viewerCount: Int,
    offloadEnabled: Boolean,
    transportLabel: String = "MJPEG",
    activeMediaLabel: String = "media",
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isActive = isMirroring || status == StreamStatus.CASTING || status == StreamStatus.RECONNECTING
    val accent = when {
        status == StreamStatus.LIVE -> cs.primary
        status == StreamStatus.CASTING -> cs.tertiary
        status == StreamStatus.RECONNECTING -> cs.secondary
        else -> cs.outline
    }

    val infiniteTransition = rememberInfiniteTransition(label = "castWaves")
    val waveProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waveProgress",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(118.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = this.center
                val baseRadius = size.minDimension * 0.29f
                val maxRadius = size.minDimension * 0.49f

                if (isActive) {
                    val r1 = baseRadius + (maxRadius - baseRadius) * waveProgress
                    val a1 = (1f - waveProgress) * 0.56f
                    drawCircle(
                        color = accent.copy(alpha = a1),
                        radius = r1,
                        center = center,
                        style = Stroke(width = 3.dp.toPx()),
                    )

                    val p2 = (waveProgress + 0.5f) % 1f
                    val r2 = baseRadius + (maxRadius - baseRadius) * p2
                    val a2 = (1f - p2) * 0.42f
                    drawCircle(
                        color = accent.copy(alpha = a2),
                        radius = r2,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        color = cs.primary.copy(alpha = 0.28f),
                        radius = size.minDimension * 0.43f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cs.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_lancast_logo),
                    contentDescription = if (isActive) "LanCast actively broadcasting" else "LanCast ready to cast",
                    modifier = Modifier.size(64.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = when {
                status == StreamStatus.LIVE -> "Casting Screen Live"
                status == StreamStatus.CASTING -> "Casting $activeMediaLabel"
                status == StreamStatus.RECONNECTING -> "Reconnecting Stream…"
                else -> "Ready to Broadcast"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        val subtitle = when {
            status == StreamStatus.LIVE && viewerCount == 0 -> "Waiting for a device to open the URL or sync code"
            status == StreamStatus.LIVE && offloadEnabled -> "$transportLabel active · PC-only upscaling enabled"
            status == StreamStatus.LIVE -> "$viewerCount device${if (viewerCount == 1) "" else "s"} watching · $transportLabel"
            status == StreamStatus.CASTING -> "Playing on target receiver"
            else -> "Share screen, audio, files & boards via $transportLabel"
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}
