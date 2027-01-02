package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import kotlin.math.roundToInt

/**
 * Touch drag pad that sends normalized (0..1) laser pointer coordinates to the TV.
 */
@Composable
fun LaserPointerPad(
    onLaserUpdate: (x: Float, y: Float, active: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var dotPos by remember { mutableStateOf<Offset?>(null) }

    StudioCard(containerColor = cs.surfaceContainerHigh, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Laser Pointer",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
            )
            Text(
                text = "Touch and drag below to move a glowing dot on the TV screen.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cs.surfaceContainerLowest)
                    .border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp))
                    .onSizeChanged { padSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (padSize.width > 0 && padSize.height > 0) {
                                val nx = (down.position.x / padSize.width).coerceIn(0f, 1f)
                                val ny = (down.position.y / padSize.height).coerceIn(0f, 1f)
                                dotPos = Offset(nx, ny)
                                onLaserUpdate(nx, ny, true)
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    dotPos = null
                                    onLaserUpdate(0.5f, 0.5f, false)
                                    break
                                }
                                change.consume()
                                if (padSize.width > 0 && padSize.height > 0) {
                                    val nx = (change.position.x / padSize.width).coerceIn(0f, 1f)
                                    val ny = (change.position.y / padSize.height).coerceIn(0f, 1f)
                                    dotPos = Offset(nx, ny)
                                    onLaserUpdate(nx, ny, true)
                                }
                            }
                        }
                    }
                    .testTag("laser_pointer_pad"),
                contentAlignment = Alignment.Center,
            ) {
                val activeDot = dotPos
                if (activeDot == null) {
                    Text(
                        text = "Touch & drag here",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    x = (activeDot.x * padSize.width).roundToInt() - 16,
                                    y = (activeDot.y * padSize.height).roundToInt() - 16,
                                )
                            }
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(cs.error),
                    )
                }
            }
        }
    }
}
