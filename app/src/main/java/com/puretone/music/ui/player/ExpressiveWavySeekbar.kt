package com.puretone.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.puretone.music.lyrics.LyricLine
import com.puretone.music.lyrics.SectionType
import com.puretone.music.lyrics.SongSection
import com.puretone.music.lyrics.SongSectionDetector
import com.puretone.music.ui.LocalPureToneHaptics
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Custom seekbar optimized for zero per-frame recomposition during normal playback:
 * - Reads live playback position inside Canvas Draw phase (no 30fps layout/recomposition)
 * - Reuses a single Path object for the Material 3 Expressive wave (zero GC churn)
 * - Updates timestamp & section labels at 1 Hz (derivedStateOf on whole seconds)
 * - Inherits active app FontFamily (Gyeol Flex) with tabular digits ("tnum")
 */
@Composable
fun PureToneSeekbar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    useExpressiveWavy: Boolean,
    showFloatingLyric: Boolean,
    showSongSections: Boolean,
    lyricsLines: List<LyricLine>,
    lyricsOffsetMs: Long,
    isSyncedLyrics: Boolean,
    sections: List<SongSection>,
    fgPrimary: Color,
    fgSecondary: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalPureToneHaptics.current
    val positionMsState = positionMsFlow.collectAsState()
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var bubbleWidthPx by remember { mutableFloatStateOf(0f) }

    val safeDuration = durationMs.coerceAtLeast(1L)

    // Smoothly animate wave amplitude (full wave while playing & not dragging; flat when paused/scrubbing)
    val targetAmp = if (useExpressiveWavy && isPlaying && !isDragging) 1f else 0f
    val waveAmpState = animateFloatAsState(targetAmp, tween(360), label = "wave_amp")

    // Frame-synced phase advancing ONLY when playing & wavy mode enabled (read strictly inside Canvas)
    val wavePhaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, useExpressiveWavy, isDragging) {
        if (!useExpressiveWavy || (!isPlaying && waveAmpState.value <= 0.01f)) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            val stop = withFrameNanos { ns ->
                if (lastNs == 0L) {
                    lastNs = ns
                    return@withFrameNanos false
                }
                val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = ns
                wavePhaseState.floatValue = (wavePhaseState.floatValue + dt * 4.2f) % (PI * 2.0).toFloat()
                !isPlaying && waveAmpState.value <= 0.01f
            }
            if (stop) break
        }
    }

    // Recompute timestamp text only once per whole second (or while actively dragging)
    val shownSecond by remember(isDragging, safeDuration) {
        derivedStateOf {
            val ms = if (isDragging) (dragFraction * safeDuration).toLong() else positionMsState.value
            ms / 1000L
        }
    }

    val activeSection by remember(sections, showSongSections, isDragging, safeDuration) {
        derivedStateOf {
            if (!showSongSections || sections.isEmpty()) null
            else {
                val ms = if (isDragging) (dragFraction * safeDuration).toLong() else positionMsState.value
                SongSectionDetector.sectionAt(sections, ms)
            }
        }
    }

    val density = LocalDensity.current
    val wavePath = remember { Path() }
    val tabularStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")

    Column(modifier = modifier.fillMaxWidth()) {
        // Floating lyric bubble appears cleanly ONLY while scrubbing/dragging
        if (isDragging && showFloatingLyric && isSyncedLyrics && lyricsLines.isNotEmpty()) {
            val scrubQueryMs = ((dragFraction * safeDuration).toLong() + lyricsOffsetMs).coerceAtLeast(0L)
            val previewLyric = remember(lyricsLines, scrubQueryMs) {
                lyricsLines.lastOrNull { it.startMs <= scrubQueryMs }?.text
            }
            if (previewLyric != null) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                ) {
                    val maxXPx = with(density) { maxWidth.toPx() }
                    val rawCenterPx = dragFraction * maxXPx
                    val halfBubble = bubbleWidthPx / 2f
                    val clampedX = if (bubbleWidthPx > 0f) {
                        (rawCenterPx - halfBubble).coerceIn(0f, (maxXPx - bubbleWidthPx).coerceAtLeast(0f))
                    } else 0f

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(clampedX.roundToInt(), 0) }
                            .onSizeChanged { bubbleWidthPx = it.width.toFloat() }
                            .widthIn(max = 220.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(fgPrimary.copy(alpha = 0.24f))
                            .border(0.5.dp, fgPrimary.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = previewLyric,
                            color = fgPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Interactive Canvas Seekbar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1).toFloat() }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        haptics.tick()
                        onSeek((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration, sections, showSongSections) {
                    var lastScrubSectionStart = -1L
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            haptics.tick()
                            if (showSongSections && sections.isNotEmpty()) {
                                val ms = (dragFraction * safeDuration).toLong()
                                lastScrubSectionStart = SongSectionDetector.sectionAt(sections, ms)?.startMs ?: -1L
                            }
                        },
                        onDragEnd = {
                            val target = (dragFraction * safeDuration).toLong()
                            isDragging = false
                            haptics.tick()
                            onSeek(target)
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                            if (showSongSections && sections.size > 1) {
                                val ms = (dragFraction * safeDuration).toLong()
                                val secStart = SongSectionDetector.sectionAt(sections, ms)?.startMs ?: -1L
                                if (secStart != lastScrubSectionStart && lastScrubSectionStart >= 0L) {
                                    haptics.tick()
                                }
                                lastScrubSectionStart = secStart
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                val liveFraction = if (isDragging) {
                    dragFraction
                } else {
                    (positionMsState.value.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                }
                val waveAmp = waveAmpState.value
                val wavePhase = wavePhaseState.floatValue

                val centerY = size.height / 2f
                val trackStroke = if (useExpressiveWavy) 3.8.dp.toPx() else (if (isDragging) 4.2.dp else 2.8.dp).toPx()
                val activeEndX = (liveFraction * size.width).coerceIn(0f, size.width)
                val gapPx = if (useExpressiveWavy) 7.dp.toPx() else 0f

                // Inactive track
                val inactiveStart = (activeEndX + gapPx).coerceAtMost(size.width)
                if (inactiveStart < size.width) {
                    drawLine(
                        color = fgSecondary.copy(alpha = 0.28f),
                        start = Offset(inactiveStart, centerY),
                        end = Offset(size.width, centerY),
                        strokeWidth = trackStroke,
                        cap = StrokeCap.Round,
                    )
                }

                // Song section divider ticks along the track:
                // Hide already-passed ticks during normal playback; reveal ALL ticks while actively scrubbing!
                if (showSongSections && sections.size > 1) {
                    for (sec in sections) {
                        if (sec.startMs <= 0L) continue
                        val x = ((sec.startMs.toFloat() / safeDuration.toFloat()) * size.width).coerceIn(4f, size.width - 4f)
                        if (!isDragging && x <= activeEndX + gapPx) continue
                        drawLine(
                            color = fgPrimary.copy(alpha = if (isDragging) 0.55f else 0.42f),
                            start = Offset(x, centerY - 6.dp.toPx()),
                            end = Offset(x, centerY + 6.dp.toPx()),
                            strokeWidth = 1.4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // Active track (M3 Expressive wavy path or sleek straight line)
                val waveEnd = (activeEndX - gapPx).coerceAtLeast(0f)
                if (waveEnd > 0f) {
                    if (useExpressiveWavy && waveAmp > 0.01f) {
                        val ampPx = 3.6.dp.toPx() * waveAmp
                        val wavelengthPx = 28.dp.toPx()
                        wavePath.reset()
                        val step = 3.dp.toPx()
                        var x = 0f
                        var first = true
                        while (x <= waveEnd) {
                            val angle = (x / wavelengthPx) * (PI * 2.0).toFloat() - wavePhase
                            val y = centerY + sin(angle) * ampPx
                            if (first) {
                                wavePath.moveTo(x, y)
                                first = false
                            } else {
                                wavePath.lineTo(x, y)
                            }
                            x += step
                        }
                        if (waveEnd > step) {
                            val endAngle = (waveEnd / wavelengthPx) * (PI * 2.0).toFloat() - wavePhase
                            wavePath.lineTo(waveEnd, centerY + sin(endAngle) * ampPx)
                        }
                        drawPath(
                            path = wavePath,
                            color = fgPrimary,
                            style = Stroke(width = trackStroke, cap = StrokeCap.Round),
                        )
                    } else {
                        drawLine(
                            color = fgPrimary,
                            start = Offset(0f, centerY),
                            end = Offset(if (useExpressiveWavy) waveEnd else activeEndX, centerY),
                            strokeWidth = trackStroke,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // Thumb handle
                if (useExpressiveWavy) {
                    val pillW = (if (isDragging) 5.5.dp else 4.dp).toPx()
                    val pillH = (if (isDragging) 24.dp else 18.dp).toPx()
                    drawRoundRect(
                        color = fgPrimary,
                        topLeft = Offset((activeEndX - pillW / 2f).coerceIn(0f, size.width - pillW), centerY - pillH / 2f),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillW / 2f, pillW / 2f),
                    )
                } else {
                    val r = (if (isDragging) 7.dp else 4.5.dp).toPx()
                    drawCircle(
                        color = fgPrimary,
                        radius = r,
                        center = Offset(activeEndX.coerceIn(r, size.width - r), centerY),
                    )
                }
            }
        }

        // Bottom timestamps + current song section pill (updates cleanly at 1 Hz)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                formatTime(shownSecond * 1000L),
                color = fgSecondary,
                fontSize = 12.sp,
                style = tabularStyle,
            )

            AnimatedVisibility(visible = activeSection != null, enter = fadeIn(), exit = fadeOut()) {
                activeSection?.let { sec ->
                    val name = when (sec.type) {
                        SectionType.VERSE -> stringResource(sec.type.labelRes, sec.index)
                        else -> stringResource(sec.type.labelRes)
                    }
                    Text(
                        text = "$name · ${formatTime(sec.startMs)} – ${formatTime(sec.endMs)}",
                        color = fgPrimary.copy(alpha = 0.85f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        style = tabularStyle,
                    )
                }
            }

            Text(
                formatTime(durationMs),
                color = fgSecondary,
                fontSize = 12.sp,
                style = tabularStyle,
            )
        }
    }
}
