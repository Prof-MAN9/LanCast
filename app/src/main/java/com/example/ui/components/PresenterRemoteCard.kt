package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.slides.ActivePresentationState
import com.example.slides.PresentationControlMode
import com.example.slides.PresentationScreenState
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresenterRemoteCard(
    presentation: ActivePresentationState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToSlide: (Int) -> Unit,
    onToggleBlackout: () -> Unit,
    onToggleWhiteScreen: () -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleAutoAdvance: () -> Unit,
    onCycleAutoAdvanceSec: () -> Unit,
    onSelectControlMode: (PresentationControlMode) -> Unit,
    onEndShow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val thumbListState = rememberLazyListState()

    LaunchedEffect(presentation.currentIndex) {
        if (presentation.currentIndex in presentation.slides.indices) {
            thumbListState.animateScrollToItem(presentation.currentIndex)
        }
    }

    StudioCard(
        borderColor = cs.primary.copy(alpha = 0.45f),
        modifier = modifier.testTag("presenter_remote_card"),
    ) {
        // Header: Title, Provider Badge, End Show
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.primaryContainer,
                    ) {
                        Text(
                            text = presentation.provider.shortLabel.uppercase(),
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (!presentation.isPreparing && presentation.slideCount > 0) {
                        Text(
                            text = "Slide ${presentation.currentIndex + 1} / ${presentation.slideCount}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = presentation.title.ifBlank { stringResource(R.string.presenter_remote_title) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(
                onClick = onEndShow,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = cs.errorContainer,
                    contentColor = cs.onErrorContainer,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("presenter_end_show_button"),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.presenter_end_show), maxLines = 1)
            }
        }

        if (presentation.isPreparing) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                Text(
                    text = presentation.preparingMessage.ifBlank { "Preparing slides…" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            return@StudioCard
        }

        // Slide Progress Bar
        if (presentation.slideCount > 1) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (presentation.currentIndex + 1).toFloat() / presentation.slideCount.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
            )
        }

        // Current Slide Preview
        Spacer(Modifier.height(12.dp))
        val activeSlide = presentation.currentSlide
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    when (presentation.screenState) {
                        PresentationScreenState.BLACKOUT -> cs.scrim
                        PresentationScreenState.WHITE_SCREEN -> cs.surfaceContainerLowest
                        PresentationScreenState.SLIDE -> cs.surfaceContainerHigh
                    },
                )
                .border(1.dp, cs.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when (presentation.screenState) {
                PresentationScreenState.BLACKOUT -> {
                    Text(
                        text = "SCREEN BLACKED OUT",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimary,
                    )
                }
                PresentationScreenState.WHITE_SCREEN -> {
                    Text(
                        text = "WHITE SCREEN ACTIVE",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurfaceVariant,
                    )
                }
                PresentationScreenState.SLIDE -> {
                    if (activeSlide != null) {
                        CachedSlideBitmap(
                            filePath = activeSlide.absoluteImagePath,
                            contentDescription = activeSlide.title,
                            maxWidthPx = 1024,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // Big Ergonomic Prev / Next Controls
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onPrevious,
                enabled = presentation.currentIndex > 0,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .testTag("presenter_prev_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous slide",
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Previous", maxLines = 1, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onNext,
                enabled = presentation.currentIndex < presentation.slides.lastIndex,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .testTag("presenter_next_button"),
            ) {
                Text("Next Slide", maxLines = 1, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next slide",
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Slide Thumbnail Strip
        if (presentation.slides.size > 1) {
            Spacer(Modifier.height(12.dp))
            LazyRow(
                state = thumbListState,
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(presentation.slides, key = { _, s -> "${presentation.deckKey}_${s.index}" }) { idx, slide ->
                    val selected = idx == presentation.currentIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(96.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onJumpToSlide(idx) }
                            .testTag("presenter_thumb_$idx"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) cs.primary else cs.outlineVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .background(cs.surfaceContainerHigh),
                        ) {
                            CachedSlideBitmap(
                                filePath = slide.absoluteImagePath,
                                contentDescription = "Jump to slide ${idx + 1}",
                                maxWidthPx = 320,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Text(
                            text = "${idx + 1}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }

        // Mode Toggle (Slide Images vs Live Embed) when Google Slides / Web Embed URL is available
        if (presentation.canUseEmbedMode) {
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PresentationControlMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = PresentationControlMode.entries.size,
                        ),
                        selected = presentation.controlMode == mode,
                        onClick = { onSelectControlMode(mode) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("presenter_mode_${mode.name.lowercase()}"),
                    ) {
                        Text(mode.label, maxLines = 1)
                    }
                }
            }
        }

        // Screen Controls + Timer + Auto-Advance
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            FilterChip(
                selected = presentation.screenState == PresentationScreenState.BLACKOUT,
                onClick = onToggleBlackout,
                label = { Text(stringResource(R.string.presenter_blackout), maxLines = 1) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("presenter_blackout_chip"),
            )
            FilterChip(
                selected = presentation.screenState == PresentationScreenState.WHITE_SCREEN,
                onClick = onToggleWhiteScreen,
                label = { Text(stringResource(R.string.presenter_white_screen), maxLines = 1) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("presenter_white_chip"),
            )
            FilterChip(
                selected = presentation.autoAdvanceEnabled,
                onClick = onToggleAutoAdvance,
                label = {
                    Text(
                        if (presentation.autoAdvanceEnabled) "Auto ${presentation.autoAdvanceSeconds}s" else "Auto",
                        maxLines = 1,
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("presenter_auto_advance_chip"),
            )
            OutlinedButton(
                onClick = onCycleAutoAdvanceSec,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("presenter_auto_interval_button"),
            ) {
                Text("${presentation.autoAdvanceSeconds}s", fontFamily = JetBrainsMono, maxLines = 1)
            }
        }

        // Presenter Timer Bar
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("ELAPSED", fontFamily = JetBrainsMono, fontSize = 9.sp, color = cs.onSurfaceVariant)
                    Text(
                        text = presentation.formattedElapsed(),
                        fontFamily = JetBrainsMono,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (presentation.timerRunning) cs.primary else cs.onSurface,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(
                        onClick = onToggleTimer,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("presenter_timer_toggle_button"),
                    ) {
                        Text(if (presentation.timerRunning) "Pause" else "Start", maxLines = 1)
                    }
                    IconButton(
                        onClick = onResetTimer,
                        modifier = Modifier.testTag("presenter_timer_reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Reset presenter timer",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Speaker Notes Viewer
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.presenter_speaker_notes).uppercase(),
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                val notes = activeSlide?.speakerNotes.orEmpty()
                Text(
                    text = notes.ifBlank { stringResource(R.string.presenter_no_notes) },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (notes.isNotBlank()) cs.onSurface else cs.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 110.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}

@Composable
private fun CachedSlideBitmap(
    filePath: String,
    contentDescription: String,
    maxWidthPx: Int,
    modifier: Modifier = Modifier,
) {
    val bitmap: Bitmap? by produceState<Bitmap?>(initialValue = null, key1 = filePath, key2 = maxWidthPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.isFile) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > maxWidthPx * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }.getOrNull()
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        }
    }
}
