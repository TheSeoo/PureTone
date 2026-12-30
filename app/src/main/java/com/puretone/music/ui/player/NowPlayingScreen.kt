package com.puretone.music.ui.player

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.puretone.music.R
import com.puretone.music.audio.ActiveRouteType
import com.puretone.music.audio.SystemOutputSwitcher
import com.puretone.music.data.model.Track
import com.puretone.music.data.prefs.CoverArtStyle
import com.puretone.music.data.prefs.CoverAspectMode
import com.puretone.music.data.prefs.LyricsAlignMode
import com.puretone.music.data.prefs.LyricsSourceMode
import com.puretone.music.data.prefs.PlayerBottomAction
import com.puretone.music.lyrics.LrcLibResponse
import com.puretone.music.lyrics.LyricLine
import com.puretone.music.lyrics.LyricsParser
import com.puretone.music.lyrics.LyricsSource
import com.puretone.music.lyrics.SongSection
import com.puretone.music.lyrics.VoiceTag
import com.puretone.music.lyrics.YouTubeCaptionCandidate
import com.puretone.music.ui.LocalPureToneHaptics
import com.puretone.music.ui.MainViewModel
import com.puretone.music.ui.library.TrackThumbnail
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val DismissSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

/**
 * Forces lyric animations (viewport glide, active-line scale bloom, opacity transitions, inline slide)
 * to run at pure 1.0x timing even if Android's Developer Option Animator Duration Scale is 0x or 0.5x.
 */
private object FixedMotionDurationScale : MotionDurationScale {
    override val scaleFactor: Float = 1f
}

/**
 * Inherits the active Material typography (embedded Gyeol Flex by default) cleanly without
 * clobbering fontFamily or causing synthetic bold distortion.
 */
@Composable
private fun npTextStyle(shadow: Shadow? = null): TextStyle =
    if (shadow != null) LocalTextStyle.current.copy(shadow = shadow) else LocalTextStyle.current

/**
 * Computes sequential 3-dot intro/interlude progress in [0f..1f].
 * - Intro: works for both fast (1.2s) and standard intros before line 0 starts.
 * - Mid-song: ONLY triggers on genuine instrumental interludes (>= 8.5s gap AND >= 3.5s silence
 *   after the current line finishes singing), entering cleanly in the final <= 4.8s before the
 *   next line so currently sung lyrics are never prematurely replaced by dots.
 */
fun computeInterludeCountdownProgress(
    lines: List<LyricLine>,
    positionMs: Long,
): Pair<Boolean, Float> {
    if (lines.isEmpty()) return false to 0f
    val first = lines.first()
    if (positionMs < first.startMs && first.startMs >= 800L) {
        val windowMs = minOf(first.startMs, 4500L).coerceAtLeast(800L)
        val start = first.startMs - windowMs
        val progress = ((positionMs - start).toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
        return true to progress
    }
    val activeIdx = lines.indexOfLast { it.startMs <= positionMs }
    if (activeIdx in 0 until lines.lastIndex) {
        val cur = lines[activeIdx]
        val next = lines[activeIdx + 1]
        val gap = next.startMs - cur.startMs
        if (gap >= LyricsParser.INTERLUDE_GAP_MS) {
            val singingEndMs = LyricsParser.estimateSingingEndMs(cur, next.startMs)
            val silenceMs = next.startMs - singingEndMs
            if (silenceMs >= 3500L) {
                val windowMs = minOf(silenceMs, 4800L)
                val countdownStartMs = maxOf(singingEndMs, next.startMs - windowMs)
                if (positionMs >= countdownStartMs && positionMs < next.startMs) {
                    val progress = ((positionMs - countdownStartMs).toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
                    return true to progress
                }
            }
        }
    }
    return false to 0f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalPureToneHaptics.current

    val track by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMsFlow = viewModel.positionMs
    val durationMs by viewModel.durationMs.collectAsState()
    val shuffle by viewModel.shuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val spec by viewModel.currentSpec.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()
    val isLoadingLyrics by viewModel.isLoadingLyrics.collectAsState()
    val palette by viewModel.playerPalette.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val activeRoute by viewModel.activeRoute.collectAsState()
    val effectiveBackend by viewModel.effectiveBackend.collectAsState()
    val queue by viewModel.queue.collectAsState()
    val sleepEndMs by viewModel.sleepTimerEndMs.collectAsState()
    val artworkAspect by viewModel.artworkAspectRatio.collectAsState()
    val artworkBitmap by viewModel.currentArtworkBitmap.collectAsState()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val scope = rememberCoroutineScope()

    var showAudioPathSheet by remember { mutableStateOf(false) }
    var showLyricsSourceSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showLrcSearchDialog by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var rightPaneTab by remember { mutableIntStateOf(0) } // 0 = Lyrics, 1 = Queue

    val dismissThresholdPx = with(density) { 88.dp.toPx() }
    val defaultScreenHeightPx = with(density) { 960.dp.toPx() }
    var screenHeightPx = defaultScreenHeightPx

    // Start offscreen below and slide smoothly UP over the live song list on open
    val dismissOffsetY = remember { Animatable(defaultScreenHeightPx) }
    var isDismissing by remember { mutableStateOf(false) }
    var crossedDismissThreshold by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        dismissOffsetY.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        )
    }

    fun applyPullDelta(dy: Float): Float {
        if (isDismissing) return 0f
        val prev = dismissOffsetY.value
        val next = (prev + dy).coerceAtLeast(0f)
        val consumed = next - prev
        if (consumed != 0f) {
            val nowAbove = next >= dismissThresholdPx
            if (nowAbove != crossedDismissThreshold) {
                crossedDismissThreshold = nowAbove
                haptics.tick()
            }
            scope.launch { dismissOffsetY.snapTo(next) }
        }
        return consumed
    }

    fun animateDismissAndClose(velocityY: Float = 0f) {
        if (isDismissing) return
        isDismissing = true
        crossedDismissThreshold = false
        scope.launch {
            val duration = if (velocityY > 1500f) 155 else 240
            dismissOffsetY.animateTo(
                targetValue = screenHeightPx,
                animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
            )
            onDismiss()
        }
    }

    fun finishOrResetDismiss(velocityY: Float = 0f) {
        if (isDismissing) return
        val pulledEnough = dismissOffsetY.value > dismissThresholdPx
        val flickedDown = velocityY > 950f && dismissOffsetY.value > with(density) { 18.dp.toPx() }
        crossedDismissThreshold = false
        if (pulledEnough || flickedDown) {
            animateDismissAndClose(velocityY)
        } else if (dismissOffsetY.value > 0f) {
            scope.launch {
                dismissOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                )
            }
        }
    }

    // System Back triggers the exact same smooth pull-down slide revealing the song list behind!
    BackHandler(enabled = !isDismissing) {
        animateDismissAndClose()
    }

    val dismissDragModifier = Modifier.pointerInput(Unit) {
        val velocityTracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = {
                velocityTracker.resetTracking()
                crossedDismissThreshold = dismissOffsetY.value >= dismissThresholdPx
            },
            onDragEnd = {
                val vy = velocityTracker.calculateVelocity().y
                finishOrResetDismiss(vy)
            },
            onDragCancel = {
                finishOrResetDismiss(0f)
            },
            onVerticalDrag = { change, dragAmount ->
                velocityTracker.addPointerInputChange(change)
                applyPullDelta(dragAmount)
            },
        )
    }

    val openNativeOutput: () -> Unit = {
        haptics.tap()
        if (!SystemOutputSwitcher.open(context)) {
            showAudioPathSheet = true
        }
    }

    val fgPrimary = palette.onBackgroundPrimary
    val fgSecondary = palette.onBackgroundSecondary
    val textShadow = if (!palette.isLightBackground) {
        Shadow(Color.Black.copy(alpha = 0.18f), Offset(0f, 1f), 4f)
    } else null
    val artworkModel: Any? = artworkBitmap ?: track?.albumArtUri

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1000f)
        val outerMaxWidth = maxWidth
        val outerMaxHeight = maxHeight

        // Draw-phase backdrop scrim: zero recompositions during 120Hz open/drag/close gesture
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val reveal = (1f - (dismissOffsetY.value / screenHeightPx)).coerceIn(0f, 1f)
                    drawRect(Color.Black.copy(alpha = 0.48f * reveal))
                },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dy = dismissOffsetY.value
                    translationY = dy
                    val scale = (1f - (dy / 4800f)).coerceIn(0.94f, 1f)
                    scaleX = scale
                    scaleY = scale
                    clip = dy > 0.5f
                    shape = DismissSheetShape
                },
        ) {
            DynamicFluidBackground(
                palette = palette,
                style = settings.backgroundStyle,
                animationSpeed = settings.backgroundAnimationSpeed,
                scrimAlpha = settings.backgroundScrimAlpha,
                isPlaying = isPlaying,
                frameRateMode = settings.frameRateMode,
            )

            val current = track
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.player_nothing_playing),
                            color = fgPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = { animateDismissAndClose() }) {
                            Text(stringResource(R.string.player_go_back), color = fgPrimary)
                        }
                    }
                }
                return@Box
            }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            val isWide = outerMaxWidth >= 600.dp || outerMaxWidth > outerMaxHeight

            if (isWide) {
                val coverSize = minOf(outerMaxHeight * 0.54f, outerMaxWidth * 0.36f, 520.dp).coerceAtLeast(220.dp)
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(dismissDragModifier)
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(fgSecondary.copy(alpha = 0.42f))
                                .clickable { haptics.tap(); animateDismissAndClose() },
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = rightPaneTab == 0,
                                onClick = { haptics.tap(); rightPaneTab = 0 },
                                label = { Text(stringResource(R.string.player_tab_lyrics)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fgPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = fgPrimary,
                                    labelColor = fgSecondary,
                                ),
                                border = null,
                            )
                            FilterChip(
                                selected = rightPaneTab == 1,
                                onClick = { haptics.tap(); rightPaneTab = 1 },
                                label = { Text(stringResource(R.string.player_tab_queue)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fgPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = fgPrimary,
                                    labelColor = fgSecondary,
                                ),
                                border = null,
                            )
                            IconButton(onClick = openNativeOutput) {
                                Icon(routeIcon(activeRoute.type), stringResource(R.string.action_audio_path), tint = fgPrimary)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight()
                                .then(dismissDragModifier)
                                .padding(end = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            StyledAlbumArt(
                                model = artworkModel,
                                style = settings.coverArtStyle,
                                aspectMode = settings.coverAspectMode,
                                aspectRatio = artworkAspect,
                                isPlaying = isPlaying,
                                maxBoxSize = coverSize,
                            )

                            if (settings.showAudioSpecBadge) {
                                spec?.toBadgeString()?.let { badge ->
                                    Spacer(Modifier.height(14.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .border(0.75.dp, fgSecondary.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                            .clickable { haptics.tap(); showAudioPathSheet = true }
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                    ) {
                                        Text(badge, color = fgSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            Spacer(Modifier.height(20.dp))

                            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                                Text(
                                    current.title,
                                    color = fgPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = npTextStyle(textShadow),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    current.artist,
                                    color = fgSecondary,
                                    fontSize = 15.sp,
                                    style = npTextStyle(textShadow),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(14.dp))
                                TransportControlsBlock(
                                    positionMsFlow = positionMsFlow,
                                    durationMs = durationMs,
                                    isPlaying = isPlaying,
                                    shuffle = shuffle,
                                    repeatMode = repeatMode,
                                    sleepTimerActive = sleepEndMs != null,
                                    useExpressiveWavy = settings.useExpressiveSeekbar,
                                    showFloatingLyric = settings.showSeekbarLyricsBubble,
                                    showSongSections = settings.showSongSections,
                                    lyricsLines = lyrics.lines,
                                    lyricsOffsetMs = lyrics.offsetMs,
                                    isSyncedLyrics = lyrics.isSynced,
                                    sections = lyrics.sections,
                                    bottomActions = settings.playerBottomActions,
                                    routeType = activeRoute.type,
                                    fgPrimary = fgPrimary,
                                    fgSecondary = fgSecondary,
                                    onSeek = viewModel::seekTo,
                                    onTogglePlay = viewModel::togglePlayPause,
                                    onPrev = viewModel::skipPrevious,
                                    onNext = viewModel::skipNext,
                                    onToggleShuffle = viewModel::toggleShuffle,
                                    onCycleRepeat = viewModel::cycleRepeatMode,
                                    onOpenSleepTimer = { showSleepDialog = true },
                                    onOpenAudioPath = { showAudioPathSheet = true },
                                    onOpenQueue = { rightPaneTab = 1 },
                                    onOpenMore = { showMoreSheet = true },
                                    onOpenLyrics = { rightPaneTab = 0 },
                                    onOpenLyricsSource = { showLyricsSourceSheet = true },
                                    onOpenSearchLyrics = { showLrcSearchDialog = true },
                                    onOpenNativeOutput = openNativeOutput,
                                    onOpenSettings = {
                                        onDismiss()
                                        onOpenSettings()
                                    },
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .padding(start = 12.dp),
                        ) {
                            if (rightPaneTab == 0) {
                                SyncedLyricsBody(
                                    lines = lyrics.lines,
                                    isSynced = lyrics.isSynced,
                                    isLoading = isLoadingLyrics,
                                    positionMsFlow = positionMsFlow,
                                    lyricsOffsetMs = lyrics.offsetMs,
                                    fontSizeSp = settings.lyricsFontSizeSp,
                                    alignMode = settings.lyricsAlignment,
                                    blurStrength = settings.lyricsBlurStrength,
                                    enableWordSync = settings.enableWordByWordHighlight,
                                    rightAlignDuet = settings.rightAlignDuetVocals,
                                    fgPrimary = fgPrimary,
                                    fgSecondary = fgSecondary,
                                    textShadow = textShadow,
                                    dismissDragModifier = dismissDragModifier,
                                    currentDismissOffset = { dismissOffsetY.value },
                                    onSeek = { targetMs ->
                                        haptics.tap()
                                        viewModel.seekTo((targetMs - lyrics.offsetMs).coerceAtLeast(0L))
                                    },
                                    onOpenSearch = { haptics.tap(); showLrcSearchDialog = true },
                                    onPullDownDelta = ::applyPullDelta,
                                    onPullDownRelease = ::finishOrResetDismiss,
                                )
                            } else {
                                InlineQueueList(
                                    queue = queue,
                                    currentTrackId = current.id,
                                    preserveAspect = settings.coverAspectMode == CoverAspectMode.ORIGINAL_FIT,
                                    fgPrimary = fgPrimary,
                                    fgSecondary = fgSecondary,
                                    currentDismissOffset = { dismissOffsetY.value },
                                    onPullDownDelta = ::applyPullDelta,
                                    onPullDownRelease = ::finishOrResetDismiss,
                                    onSelect = { idx -> haptics.tap(); viewModel.playTracks(queue, idx) },
                                )
                            }
                        }
                    }
                }
            } else {
                val phoneCoverSize = minOf(outerMaxWidth - 56.dp, outerMaxHeight * 0.40f, 360.dp).coerceAtLeast(180.dp)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        CoverPlayerPage(
                            track = current,
                            artworkModel = artworkModel,
                            coverSize = phoneCoverSize,
                            aspectMode = settings.coverAspectMode,
                            aspectRatio = artworkAspect,
                            specBadge = if (settings.showAudioSpecBadge) spec?.toBadgeString() else null,
                            isPlaying = isPlaying,
                            positionMsFlow = positionMsFlow,
                            durationMs = durationMs,
                            shuffle = shuffle,
                            repeatMode = repeatMode,
                            lyricsLines = lyrics.lines,
                            lyricsOffsetMs = lyrics.offsetMs,
                            isSyncedLyrics = lyrics.isSynced,
                            sections = lyrics.sections,
                            useExpressiveWavy = settings.useExpressiveSeekbar,
                            showFloatingLyric = settings.showSeekbarLyricsBubble,
                            showSongSections = settings.showSongSections,
                            showInlineLyrics = settings.showInlineLyricsOnCover,
                            enableWordSync = settings.enableWordByWordHighlight,
                            coverStyle = settings.coverArtStyle,
                            routeType = activeRoute.type,
                            bottomActions = settings.playerBottomActions,
                            sleepTimerActive = sleepEndMs != null,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            textShadow = textShadow,
                            dismissDragModifier = dismissDragModifier,
                            onDismiss = { haptics.tap(); animateDismissAndClose() },
                            onSeek = viewModel::seekTo,
                            onTogglePlay = viewModel::togglePlayPause,
                            onPrev = viewModel::skipPrevious,
                            onNext = viewModel::skipNext,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onOpenLyrics = { haptics.tap(); scope.launch { pagerState.animateScrollToPage(1) } },
                            onOpenLyricsSource = { haptics.tap(); showLyricsSourceSheet = true },
                            onOpenSearchLyrics = { haptics.tap(); showLrcSearchDialog = true },
                            onOpenSettings = {
                                haptics.tap()
                                onDismiss()
                                onOpenSettings()
                            },
                            onOpenNativeOutput = openNativeOutput,
                            onOpenAudioPath = { haptics.tap(); showAudioPathSheet = true },
                            onOpenSleepTimer = { haptics.tap(); showSleepDialog = true },
                            onOpenQueue = { haptics.tap(); showQueueSheet = true },
                            onOpenMore = { haptics.tap(); showMoreSheet = true },
                        )
                    } else {
                        FullscreenLyricsPage(
                            track = current,
                            artworkModel = artworkModel,
                            lines = lyrics.lines,
                            isSynced = lyrics.isSynced,
                            isLoading = isLoadingLyrics,
                            lyricsSourceMode = settings.lyricsSourceMode,
                            source = lyrics.source,
                            positionMsFlow = positionMsFlow,
                            lyricsOffsetMs = lyrics.offsetMs,
                            isPlaying = isPlaying,
                            fontSizeSp = settings.lyricsFontSizeSp,
                            alignMode = settings.lyricsAlignment,
                            blurStrength = settings.lyricsBlurStrength,
                            enableWordSync = settings.enableWordByWordHighlight,
                            rightAlignDuet = settings.rightAlignDuetVocals,
                            routeType = activeRoute.type,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            textShadow = textShadow,
                            dismissDragModifier = dismissDragModifier,
                            currentDismissOffset = { dismissOffsetY.value },
                            onDismiss = { haptics.tap(); animateDismissAndClose() },
                            onSeek = { targetMs ->
                                haptics.tap()
                                viewModel.seekTo((targetMs - lyrics.offsetMs).coerceAtLeast(0L))
                            },
                            onTogglePlay = viewModel::togglePlayPause,
                            onPrev = viewModel::skipPrevious,
                            onNext = viewModel::skipNext,
                            onBackToCover = { haptics.tap(); scope.launch { pagerState.animateScrollToPage(0) } },
                            onOpenLyricsSource = { haptics.tap(); showLyricsSourceSheet = true },
                            onOpenNativeOutput = openNativeOutput,
                            onOpenSearch = { haptics.tap(); showLrcSearchDialog = true },
                            onPullDownDelta = ::applyPullDelta,
                            onPullDownRelease = ::finishOrResetDismiss,
                        )
                    }
                }
            }
        }
    }

    if (showLyricsSourceSheet) {
        ModalBottomSheet(onDismissRequest = { showLyricsSourceSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
                Text(
                    stringResource(R.string.lyrics_source_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
                LyricsSourceMode.entries.forEach { mode ->
                    val selected = settings.lyricsSourceMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tap()
                                viewModel.setLyricsSourceMode(mode)
                                showLyricsSourceSheet = false
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(mode.labelRes),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                stringResource(mode.descriptionRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
                ListActionRow(Icons.Rounded.Search, stringResource(R.string.player_more_search_lrclib)) {
                    showLyricsSourceSheet = false
                    showLrcSearchDialog = true
                }
                ListActionRow(Icons.Rounded.SaveAlt, stringResource(R.string.action_embed_lyrics)) {
                    showLyricsSourceSheet = false
                    viewModel.embedCurrentLyrics()
                }
            }
        }
    }

    if (showAudioPathSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioPathSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            AudioSignalPathSheet(
                track = track,
                spec = spec,
                routeName = activeRoute.deviceName,
                routeType = activeRoute.type,
                effectiveBackend = effectiveBackend,
                useFfmpeg = settings.useFfmpegDecoder,
                bypassOemEffects = settings.bypassOemEffects,
                onOpenAudioSettings = {
                    showAudioPathSheet = false
                    onDismiss()
                    onOpenSettings()
                },
            )
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(
                    stringResource(R.string.player_queue_header, queue.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                LazyColumn(Modifier.height(360.dp)) {
                    itemsIndexed(queue, key = { idx, t -> "${t.id}_$idx" }) { idx, item ->
                        val isCurrent = item.id == track?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tap()
                                    viewModel.playTracks(queue, idx)
                                    showQueueSheet = false
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackThumbnail(
                                track = item,
                                height = 44.dp,
                                preserveAspect = settings.coverAspectMode == CoverAspectMode.ORIGINAL_FIT,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    item.artist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                formatTime(item.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showMoreSheet) {
        val sourceModeLabel = stringResource(settings.lyricsSourceMode.shortLabelRes)
        val activeSourceLabel = if (lyrics.source != LyricsSource.NONE) {
            "$sourceModeLabel · ${stringResource(lyrics.source.labelRes)}"
        } else {
            sourceModeLabel
        }
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
                ListActionRow(
                    Icons.Rounded.Subtitles,
                    stringResource(R.string.player_more_lyrics_source, activeSourceLabel),
                ) {
                    showMoreSheet = false
                    showLyricsSourceSheet = true
                }
                ListActionRow(Icons.Rounded.Search, stringResource(R.string.player_more_search_lrclib)) {
                    showMoreSheet = false
                    showLrcSearchDialog = true
                }
                ListActionRow(Icons.Rounded.SaveAlt, stringResource(R.string.action_embed_lyrics)) {
                    showMoreSheet = false
                    viewModel.embedCurrentLyrics()
                }
                ListActionRow(Icons.Rounded.GraphicEq, stringResource(R.string.player_more_signal_path)) {
                    showMoreSheet = false
                    showAudioPathSheet = true
                }
                ListActionRow(Icons.Rounded.Tune, stringResource(R.string.player_more_open_settings)) {
                    showMoreSheet = false
                    onDismiss()
                    onOpenSettings()
                }
            }
        }
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            active = sleepEndMs != null,
            onSelectMinutes = {
                viewModel.setSleepTimerMinutes(it)
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showLrcSearchDialog && track != null) {
        LrcLibSearchDialog(
            initialQuery = "${track!!.title} ${track!!.artist}",
            onSearchLrcLib = viewModel::searchLrcLib,
            onSearchYouTube = viewModel::searchYouTubeCaptions,
            onSelectLrcLib = { result ->
                viewModel.applyManualLyrics(result)
                showLrcSearchDialog = false
            },
            onSelectYouTube = { candidate ->
                viewModel.applyYouTubeCaption(candidate)
                showLrcSearchDialog = false
            },
            onDismiss = { showLrcSearchDialog = false },
        )
    }
}

@Composable
private fun LyricsSourceChip(
    mode: LyricsSourceMode,
    source: LyricsSource,
    fgPrimary: Color,
    fgSecondary: Color,
    onClick: () -> Unit,
) {
    val label = if (source == LyricsSource.NONE) {
        stringResource(mode.shortLabelRes)
    } else {
        "${stringResource(mode.shortLabelRes)} · ${stringResource(source.labelRes)}"
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .border(0.75.dp, fgSecondary.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .background(fgPrimary.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = fgSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CoverPlayerPage(
    track: Track,
    artworkModel: Any?,
    coverSize: Dp,
    aspectMode: CoverAspectMode,
    aspectRatio: Float,
    specBadge: String?,
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    shuffle: Boolean,
    repeatMode: Int,
    lyricsLines: List<LyricLine>,
    lyricsOffsetMs: Long,
    isSyncedLyrics: Boolean,
    sections: List<SongSection>,
    useExpressiveWavy: Boolean,
    showFloatingLyric: Boolean,
    showSongSections: Boolean,
    showInlineLyrics: Boolean,
    enableWordSync: Boolean,
    coverStyle: CoverArtStyle,
    routeType: ActiveRouteType,
    bottomActions: List<PlayerBottomAction>,
    sleepTimerActive: Boolean,
    fgPrimary: Color,
    fgSecondary: Color,
    textShadow: Shadow?,
    dismissDragModifier: Modifier,
    onDismiss: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLyricsSource: () -> Unit,
    onOpenSearchLyrics: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNativeOutput: () -> Unit,
    onOpenAudioPath: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(dismissDragModifier)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp, bottom = 6.dp)
                .width(40.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(fgSecondary.copy(alpha = 0.42f))
                .clickable(onClick = onDismiss),
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    color = fgPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    style = npTextStyle(textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artist,
                    color = fgSecondary,
                    fontSize = 15.sp,
                    style = npTextStyle(textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenNativeOutput) {
                Icon(routeIcon(routeType), stringResource(R.string.action_audio_path), tint = fgPrimary, modifier = Modifier.size(22.dp))
            }
        }

        Spacer(Modifier.weight(1f))

        StyledAlbumArt(
            model = artworkModel,
            style = coverStyle,
            aspectMode = aspectMode,
            aspectRatio = aspectRatio,
            isPlaying = isPlaying,
            maxBoxSize = coverSize,
        )

        if (!specBadge.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(0.75.dp, fgSecondary.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenAudioPath)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(specBadge, color = fgSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.weight(1f))

        if (showInlineLyrics) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenLyrics,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                InlineTwoLineLyrics(
                    lines = lyricsLines,
                    isSynced = isSyncedLyrics,
                    positionMsFlow = positionMsFlow,
                    lyricsOffsetMs = lyricsOffsetMs,
                    enableWordSync = enableWordSync,
                    fgPrimary = fgPrimary,
                    fgSecondary = fgSecondary,
                    textShadow = textShadow,
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        TransportControlsBlock(
            positionMsFlow = positionMsFlow,
            durationMs = durationMs,
            isPlaying = isPlaying,
            shuffle = shuffle,
            repeatMode = repeatMode,
            sleepTimerActive = sleepTimerActive,
            useExpressiveWavy = useExpressiveWavy,
            showFloatingLyric = showFloatingLyric,
            showSongSections = showSongSections,
            lyricsLines = lyricsLines,
            lyricsOffsetMs = lyricsOffsetMs,
            isSyncedLyrics = isSyncedLyrics,
            sections = sections,
            bottomActions = bottomActions,
            routeType = routeType,
            fgPrimary = fgPrimary,
            fgSecondary = fgSecondary,
            onSeek = onSeek,
            onTogglePlay = onTogglePlay,
            onPrev = onPrev,
            onNext = onNext,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenAudioPath = onOpenAudioPath,
            onOpenQueue = onOpenQueue,
            onOpenMore = onOpenMore,
            onOpenLyrics = onOpenLyrics,
            onOpenLyricsSource = onOpenLyricsSource,
            onOpenSearchLyrics = onOpenSearchLyrics,
            onOpenNativeOutput = onOpenNativeOutput,
            onOpenSettings = onOpenSettings,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TransportControlsBlock(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    shuffle: Boolean,
    repeatMode: Int,
    sleepTimerActive: Boolean,
    useExpressiveWavy: Boolean,
    showFloatingLyric: Boolean,
    showSongSections: Boolean,
    lyricsLines: List<LyricLine>,
    lyricsOffsetMs: Long,
    isSyncedLyrics: Boolean,
    sections: List<SongSection>,
    bottomActions: List<PlayerBottomAction>,
    routeType: ActiveRouteType,
    fgPrimary: Color,
    fgSecondary: Color,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioPath: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLyricsSource: () -> Unit,
    onOpenSearchLyrics: () -> Unit,
    onOpenNativeOutput: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current

    PureToneSeekbar(
        positionMsFlow = positionMsFlow,
        durationMs = durationMs,
        isPlaying = isPlaying,
        useExpressiveWavy = useExpressiveWavy,
        showFloatingLyric = showFloatingLyric,
        showSongSections = showSongSections,
        lyricsLines = lyricsLines,
        lyricsOffsetMs = lyricsOffsetMs,
        isSyncedLyrics = isSyncedLyrics,
        sections = sections,
        fgPrimary = fgPrimary,
        fgSecondary = fgSecondary,
        onSeek = onSeek,
    )

    Spacer(Modifier.height(10.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { haptics.tap(); onPrev() }, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), tint = fgPrimary, modifier = Modifier.size(36.dp))
        }
        IconButton(onClick = { haptics.click(); onTogglePlay() }, modifier = Modifier.size(72.dp)) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                tint = fgPrimary,
                modifier = Modifier.size(52.dp),
            )
        }
        IconButton(onClick = { haptics.tap(); onNext() }, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next), tint = fgPrimary, modifier = Modifier.size(36.dp))
        }
    }

    Spacer(Modifier.height(8.dp))

    val visibleActions = bottomActions.ifEmpty { com.puretone.music.data.prefs.DEFAULT_PLAYER_BOTTOM_ACTIONS }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (visibleActions.size <= 3) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        visibleActions.forEach { action ->
            when (action) {
                PlayerBottomAction.REPEAT_SHUFFLE -> {
                    IconButton(onClick = {
                        haptics.tap()
                        if (repeatMode == Player.REPEAT_MODE_OFF && !shuffle) onToggleShuffle()
                        else if (shuffle) { onToggleShuffle(); onCycleRepeat() }
                        else onCycleRepeat()
                    }) {
                        val icon = when {
                            repeatMode == Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne
                            shuffle -> Icons.Rounded.Shuffle
                            else -> Icons.Rounded.Repeat
                        }
                        val active = shuffle || repeatMode != Player.REPEAT_MODE_OFF
                        Icon(icon, stringResource(R.string.action_repeat_shuffle), tint = if (active) fgPrimary else fgSecondary.copy(alpha = 0.65f))
                    }
                }
                PlayerBottomAction.SLEEP_TIMER -> {
                    IconButton(onClick = { haptics.tap(); onOpenSleepTimer() }) {
                        Icon(Icons.Rounded.Timer, stringResource(R.string.action_sleep_timer), tint = if (sleepTimerActive) fgPrimary else fgSecondary.copy(alpha = 0.72f))
                    }
                }
                PlayerBottomAction.AUDIO_PATH -> {
                    IconButton(onClick = { haptics.tap(); onOpenAudioPath() }) {
                        Icon(Icons.Rounded.GraphicEq, stringResource(R.string.action_audio_path), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.QUEUE -> {
                    IconButton(onClick = { haptics.tap(); onOpenQueue() }) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.action_queue), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.MORE -> {
                    IconButton(onClick = { haptics.tap(); onOpenMore() }) {
                        Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.action_more), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.LYRICS -> {
                    IconButton(onClick = { haptics.tap(); onOpenLyrics() }) {
                        Icon(Icons.Rounded.Lyrics, stringResource(R.string.action_lyrics), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.LYRICS_SOURCE -> {
                    IconButton(onClick = { haptics.tap(); onOpenLyricsSource() }) {
                        Icon(Icons.Rounded.Subtitles, stringResource(R.string.lyrics_source_sheet_title), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.SEARCH_LYRICS -> {
                    IconButton(onClick = { haptics.tap(); onOpenSearchLyrics() }) {
                        Icon(Icons.Rounded.Search, stringResource(R.string.player_more_search_lrclib), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.AUDIO_OUTPUT -> {
                    IconButton(onClick = { onOpenNativeOutput() }) {
                        Icon(routeIcon(routeType), stringResource(R.string.action_output_device), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
                PlayerBottomAction.SETTINGS -> {
                    IconButton(onClick = { haptics.tap(); onOpenSettings() }) {
                        Icon(Icons.Rounded.Tune, stringResource(R.string.action_settings), tint = fgSecondary.copy(alpha = 0.85f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StyledAlbumArt(
    model: Any?,
    style: CoverArtStyle,
    aspectMode: CoverAspectMode,
    aspectRatio: Float,
    isPlaying: Boolean,
    maxBoxSize: Dp,
) {
    val safeRatio = aspectRatio.coerceIn(0.55f, 2.2f)
    val fittedWidth: Dp
    val fittedHeight: Dp
    if (aspectMode == CoverAspectMode.ORIGINAL_FIT && style != CoverArtStyle.VINYL) {
        if (safeRatio >= 1f) {
            fittedWidth = maxBoxSize
            fittedHeight = (maxBoxSize / safeRatio).coerceAtLeast(maxBoxSize * 0.48f)
        } else {
            fittedHeight = maxBoxSize
            fittedWidth = (maxBoxSize * safeRatio).coerceAtLeast(maxBoxSize * 0.48f)
        }
    } else {
        fittedWidth = maxBoxSize
        fittedHeight = maxBoxSize
    }
    val modifier = Modifier.size(width = fittedWidth, height = fittedHeight)
    val scaleMode = if (aspectMode == CoverAspectMode.ORIGINAL_FIT && style != CoverArtStyle.VINYL) {
        ContentScale.Fit
    } else {
        ContentScale.Crop
    }

    when (style) {
        CoverArtStyle.ROUNDED -> {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = scaleMode,
                modifier = modifier
                    .shadow(22.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black.copy(0.45f))
                    .clip(RoundedCornerShape(18.dp)),
            )
        }
        CoverArtStyle.JEWEL_CASE -> {
            Box(
                modifier = modifier
                    .shadow(20.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF18181B))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
            ) {
                Row(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .width(18.dp)
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.28f),
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.White.copy(alpha = 0.14f),
                                    )
                                )
                            )
                    )
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        AsyncImage(model = model, contentDescription = null, contentScale = scaleMode, modifier = Modifier.fillMaxSize())
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent, Color.Black.copy(alpha = 0.12f)),
                                        start = Offset(0f, 0f),
                                        end = Offset(600f, 600f),
                                    )
                                )
                        )
                    }
                }
            }
        }
        CoverArtStyle.VINYL -> {
            val spin = if (isPlaying) {
                val infinite = rememberInfiniteTransition(label = "vinyl")
                val angle by infinite.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Restart),
                    label = "spin",
                )
                angle
            } else 0f
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.95f)
                        .rotate(spin)
                        .shadow(22.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFF121214), Color(0xFF232329), Color(0xFF101012), Color(0xFF1E1E24))
                            )
                        )
                        .border(2.dp, Color.White.copy(alpha = 0.10f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize(0.56f)
                            .clip(CircleShape)
                            .border(3.dp, Color.Black.copy(alpha = 0.55f), CircleShape),
                    )
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0A0A0C))
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                    )
                }
            }
        }
    }
}

/**
 * 2-line cover lyrics preview:
 * - Before line 0 starts (intro): shows sequential 3-dot countdown on row 1 + ACTUAL first lyric on row 2!
 * - During mid-song interlude: shows 3-dot countdown on row 1 + upcoming lyric on row 2!
 * - While singing: active line with word-by-word fill on row 1 + next line on row 2.
 */
@Composable
private fun InlineTwoLineLyrics(
    lines: List<LyricLine>,
    isSynced: Boolean,
    positionMsFlow: StateFlow<Long>,
    lyricsOffsetMs: Long,
    enableWordSync: Boolean,
    fgPrimary: Color,
    fgSecondary: Color,
    textShadow: Shadow?,
) {
    if (lines.isEmpty()) {
        Text(stringResource(R.string.player_inline_no_lyrics), color = fgSecondary.copy(alpha = 0.65f), fontSize = 15.sp)
        return
    }
    if (!isSynced) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                lines.first().text,
                color = fgPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                style = npTextStyle(textShadow),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (lines.size > 1) {
                Text(
                    lines[1].text,
                    color = fgSecondary,
                    fontSize = 15.sp,
                    style = npTextStyle(textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    val positionMsState = positionMsFlow.collectAsState()
    val rawActiveIdx by remember(lines, lyricsOffsetMs) {
        derivedStateOf {
            val pos = (positionMsState.value + lyricsOffsetMs).coerceAtLeast(0L)
            lines.indexOfLast { it.startMs <= pos }
        }
    }
    val inCountdown by remember(lines, lyricsOffsetMs) {
        derivedStateOf {
            val pos = (positionMsState.value + lyricsOffsetMs).coerceAtLeast(0L)
            computeInterludeCountdownProgress(lines, pos).first
        }
    }

    // Scale-independent smooth upward slide + fade when advancing lines on the Cover screen
    val lineSlideY = remember { Animatable(0f) }
    val lineAlpha = remember { Animatable(1f) }
    var prevStateKey by remember(lines) { mutableIntStateOf(Int.MIN_VALUE) }
    val currentStateKey = if (inCountdown) -(rawActiveIdx + 100) else rawActiveIdx

    LaunchedEffect(currentStateKey, lines) {
        if (prevStateKey != Int.MIN_VALUE && prevStateKey != currentStateKey) {
            val movingForward = currentStateKey > prevStateKey || inCountdown
            val startOffset = if (movingForward) 26f else -20f
            lineSlideY.snapTo(startOffset)
            lineAlpha.snapTo(0.18f)
            withContext(FixedMotionDurationScale) {
                launch {
                    lineSlideY.animateTo(
                        0f,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 260f),
                    )
                }
                launch {
                    lineAlpha.animateTo(
                        1f,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
        prevStateKey = currentStateKey
    }

    Column(
        modifier = Modifier.graphicsLayer {
            translationY = lineSlideY.value
            alpha = lineAlpha.value
        },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (inCountdown) {
            LiveInterludeDots(
                lines = lines,
                positionMsFlow = positionMsFlow,
                lyricsOffsetMs = lyricsOffsetMs,
                color = fgPrimary,
            )
            val upcomingIdx = if (rawActiveIdx < 0) 0 else (rawActiveIdx + 1).coerceAtMost(lines.lastIndex)
            Text(
                text = lines[upcomingIdx].text,
                color = fgSecondary.copy(alpha = 0.85f),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                style = npTextStyle(textShadow),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            val activeIdx = rawActiveIdx.coerceAtLeast(0)
            val active = lines[activeIdx]
            if (enableWordSync && active.words.isNotEmpty()) {
                LiveWordKaraokeText(
                    line = active,
                    positionMsFlow = positionMsFlow,
                    lyricsOffsetMs = lyricsOffsetMs,
                    activeColor = fgPrimary,
                    inactiveColor = fgPrimary.copy(alpha = 0.45f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Start,
                    textShadow = textShadow,
                )
            } else {
                Text(
                    text = active.text,
                    color = fgPrimary,
                    fontSize = 18.sp,
                    lineHeight = (18f * 1.28f).sp,
                    fontWeight = FontWeight.Bold,
                    style = npTextStyle(textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            lines.getOrNull(activeIdx + 1)?.let { next ->
                Text(
                    text = next.text,
                    color = fgSecondary.copy(alpha = 0.78f),
                    fontSize = 15.sp,
                    style = npTextStyle(textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FullscreenLyricsPage(
    track: Track,
    artworkModel: Any?,
    lines: List<LyricLine>,
    isSynced: Boolean,
    isLoading: Boolean,
    lyricsSourceMode: LyricsSourceMode,
    source: LyricsSource,
    positionMsFlow: StateFlow<Long>,
    lyricsOffsetMs: Long,
    isPlaying: Boolean,
    fontSizeSp: Float,
    alignMode: LyricsAlignMode,
    blurStrength: Float,
    enableWordSync: Boolean,
    rightAlignDuet: Boolean,
    routeType: ActiveRouteType,
    fgPrimary: Color,
    fgSecondary: Color,
    textShadow: Shadow?,
    dismissDragModifier: Modifier,
    currentDismissOffset: () -> Float,
    onDismiss: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onBackToCover: () -> Unit,
    onOpenLyricsSource: () -> Unit,
    onOpenNativeOutput: () -> Unit,
    onOpenSearch: () -> Unit,
    onPullDownDelta: (Float) -> Float,
    onPullDownRelease: (Float) -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Column(modifier = Modifier.fillMaxSize()) {
        // Top header is draggable downward to dismiss straight from the lyrics screen!
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(dismissDragModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 2.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(fgSecondary.copy(alpha = 0.42f))
                    .clickable(onClick = onDismiss),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBackToCover),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).clickable(onClick = onBackToCover)) {
                    Text(
                        track.title,
                        color = fgPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        style = npTextStyle(textShadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (source == LyricsSource.NONE) track.artist else "${track.artist} · ${stringResource(source.labelRes)}",
                        color = fgSecondary,
                        fontSize = 12.5.sp,
                        style = npTextStyle(textShadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenLyricsSource),
                    )
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Rounded.Search, stringResource(R.string.action_search), tint = fgPrimary)
                }
                IconButton(onClick = onOpenNativeOutput) {
                    Icon(routeIcon(routeType), stringResource(R.string.action_audio_path), tint = fgPrimary)
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            SyncedLyricsBody(
                lines = lines,
                isSynced = isSynced,
                isLoading = isLoading,
                positionMsFlow = positionMsFlow,
                lyricsOffsetMs = lyricsOffsetMs,
                fontSizeSp = fontSizeSp,
                alignMode = alignMode,
                blurStrength = blurStrength,
                enableWordSync = enableWordSync,
                rightAlignDuet = rightAlignDuet,
                fgPrimary = fgPrimary,
                fgSecondary = fgSecondary,
                textShadow = textShadow,
                dismissDragModifier = dismissDragModifier,
                currentDismissOffset = currentDismissOffset,
                onSeek = onSeek,
                onOpenSearch = onOpenSearch,
                onPullDownDelta = onPullDownDelta,
                onPullDownRelease = onPullDownRelease,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(dismissDragModifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { haptics.tap(); onPrev() }) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), tint = fgPrimary) }
                IconButton(onClick = { haptics.click(); onTogglePlay() }) {
                    Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(R.string.action_play_pause), tint = fgPrimary, modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = { haptics.tap(); onNext() }) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next), tint = fgPrimary) }
            }
            IconButton(onClick = onBackToCover) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.action_back_to_cover), tint = fgPrimary)
            }
        }
    }
}

@Composable
private fun SyncedLyricsBody(
    lines: List<LyricLine>,
    isSynced: Boolean,
    isLoading: Boolean,
    positionMsFlow: StateFlow<Long>,
    lyricsOffsetMs: Long,
    fontSizeSp: Float,
    alignMode: LyricsAlignMode,
    blurStrength: Float,
    enableWordSync: Boolean,
    rightAlignDuet: Boolean,
    fgPrimary: Color,
    fgSecondary: Color,
    textShadow: Shadow?,
    dismissDragModifier: Modifier,
    currentDismissOffset: () -> Float,
    onSeek: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onPullDownDelta: (Float) -> Float,
    onPullDownRelease: (Float) -> Unit,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val positionMsState = positionMsFlow.collectAsState()

    // Derived states ensure LazyColumn only recomposes on line transitions (~0.25 Hz), never at 30fps!
    val rawActiveIdx by remember(lines, isSynced, lyricsOffsetMs) {
        derivedStateOf {
            if (!isSynced || lines.isEmpty()) -1
            else {
                val pos = (positionMsState.value + lyricsOffsetMs).coerceAtLeast(0L)
                lines.indexOfLast { it.startMs <= pos }
            }
        }
    }
    val inCountdown by remember(lines, isSynced, lyricsOffsetMs) {
        derivedStateOf {
            if (!isSynced || lines.isEmpty()) false
            else {
                val pos = (positionMsState.value + lyricsOffsetMs).coerceAtLeast(0L)
                computeInterludeCountdownProgress(lines, pos).first
            }
        }
    }

    // Pre-cached immutable BlurEffects for distance tiers 1, 2, and 3+ so HWUI caches blurred
    // GPU textures instead of reallocating 15 offscreen RenderEffects every frame!
    val blurTier1 = remember(blurStrength, density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurStrength > 0f) {
            val px = with(density) { (1.1f * blurStrength).dp.toPx() }
            if (px > 0.2f) BlurEffect(px, px, TileMode.Decal) else null
        } else null
    }
    val blurTier2 = remember(blurStrength, density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurStrength > 0f) {
            val px = with(density) { (2.4f * blurStrength).dp.toPx() }
            if (px > 0.2f) BlurEffect(px, px, TileMode.Decal) else null
        } else null
    }
    val blurTier3 = remember(blurStrength, density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurStrength > 0f) {
            val px = with(density) { (4.0f * blurStrength).dp.toPx() }
            if (px > 0.2f) BlurEffect(px, px, TileMode.Decal) else null
        } else null
    }

    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    var userBrowsingLyrics by remember { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var autoScrollJob by remember { mutableStateOf<Job?>(null) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    val scrollScope = rememberCoroutineScope()

    // Manual browse detection:
    // - Immediately clears blur & cancels any in-flight auto-scroll when user touches/drags
    // - Keeps lyrics crystal-clear unblurred for 3.0s after scroll settles, then smoothly refocuses
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            autoScrollJob?.cancel()
            isAutoScrolling = false
            userBrowsingLyrics = true
        }
    }

    LaunchedEffect(isUserDragging, listState.isScrollInProgress, userBrowsingLyrics) {
        if (!isUserDragging && !listState.isScrollInProgress) {
            if (currentDismissOffset() > 0.5f) {
                onPullDownRelease(0f)
            }
            if (userBrowsingLyrics) {
                delay(3000L)
                userBrowsingLyrics = false
            }
        }
    }

    // Scale-independent smooth spring viewport glide that handles every scenario:
    // normal playback, fast rap lines, manual browse return, large seekbar jumps, track changes, and pull-to-dismiss
    LaunchedEffect(rawActiveIdx, userBrowsingLyrics, lines, isSynced) {
        if (!isSynced || lines.isEmpty() || userBrowsingLyrics || currentDismissOffset() > 0.5f) return@LaunchedEffect

        val hasIntroItem = inCountdown && rawActiveIdx < 0
        val targetListIndex = when {
            hasIntroItem -> 0
            rawActiveIdx < 0 -> 0
            else -> rawActiveIdx
        }

        autoScrollJob?.cancel()
        autoScrollJob = scrollScope.launch {
            isAutoScrolling = true
            try {
                withContext(FixedMotionDurationScale) {
                    val vpHeight = viewportHeightPx.takeIf { it > 0 }
                        ?: listState.layoutInfo.viewportSize.height.coerceAtLeast(1)
                    val desiredTopPx = if (targetListIndex == 0) 0 else (vpHeight * 0.24f).roundToInt()

                    val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetListIndex }
                    if (visible != null) {
                        val delta = (visible.offset - desiredTopPx).toFloat()
                        if (abs(delta) > 2f) {
                            listState.animateScrollBy(
                                value = delta,
                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 165f),
                            )
                        }
                    } else {
                        val itemDist = abs(targetListIndex - listState.firstVisibleItemIndex)
                        if (itemDist <= 10 && listState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
                            val avgStride = listState.layoutInfo.visibleItemsInfo
                                .map { it.size }.average().toFloat().coerceAtLeast(64f) +
                                with(density) { 20.dp.toPx() }
                            val approxDelta = (targetListIndex - listState.firstVisibleItemIndex) * avgStride - desiredTopPx
                            listState.animateScrollBy(
                                value = approxDelta,
                                animationSpec = spring(dampingRatio = 0.90f, stiffness = 180f),
                            )
                            // Fine-settle once the target item enters the viewport
                            val settled = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetListIndex }
                            if (settled != null) {
                                val rem = (settled.offset - desiredTopPx).toFloat()
                                if (abs(rem) > 4f) {
                                    listState.animateScrollBy(
                                        value = rem,
                                        animationSpec = spring(dampingRatio = 0.92f, stiffness = 220f),
                                    )
                                }
                            }
                        } else {
                            // Far seek or brand new track: snap cleanly without awkward multi-page chase
                            listState.scrollToItem(
                                index = targetListIndex,
                                scrollOffset = -desiredTopPx,
                            )
                        }
                    }
                }
            } finally {
                isAutoScrolling = false
            }
        }
    }

    // Intercepts downward drag in onPreScroll BEFORE LazyColumn's Android 12+ stretch overscroll
    // can swallow available.y, so pulling down anywhere when lyrics are at the top dismisses smoothly!
    val nestedDismiss = remember(listState) {
        object : NestedScrollConnection {
            var pulling = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val activeOffset = currentDismissOffset()
                if (pulling || activeOffset > 0.5f) {
                    pulling = true
                    val consumedY = onPullDownDelta(available.y)
                    if (currentDismissOffset() <= 0.5f && available.y < 0f) {
                        pulling = false
                    }
                    return Offset(0f, consumedY)
                }
                if (available.y > 0f && !listState.canScrollBackward) {
                    pulling = true
                    val consumedY = onPullDownDelta(available.y)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !listState.canScrollBackward) {
                    pulling = true
                    val consumedY = onPullDownDelta(available.y)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulling || currentDismissOffset() > 0.5f) {
                    pulling = false
                    onPullDownRelease(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { viewportHeightPx = it.height },
        ) {
            when {
                isLoading -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(dismissDragModifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.player_lyrics_loading), color = fgSecondary, fontSize = 16.sp)
                    }
                }
                lines.isEmpty() -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(dismissDragModifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.player_lyrics_not_found),
                                color = fgPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onOpenSearch) {
                                Text(stringResource(R.string.player_lyrics_search_btn), color = fgPrimary)
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxSize().nestedScroll(nestedDismiss),
                    ) {
                        // Intro 3-dot countdown directly ABOVE the first lyric line (so first lyric is ALWAYS visible!)
                        if (isSynced && inCountdown && rawActiveIdx < 0) {
                            item(key = "intro_dots", contentType = "dots") {
                                Box(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                                    LiveInterludeDots(
                                        lines = lines,
                                        positionMsFlow = positionMsFlow,
                                        lyricsOffsetMs = lyricsOffsetMs,
                                        color = fgPrimary,
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = lines,
                            key = { idx, _ -> idx },
                            contentType = { _, _ -> "lyric_line" },
                        ) { index, line ->
                            val isActive = isSynced && index == rawActiveIdx
                            val isUpcomingFirst = isSynced && rawActiveIdx < 0 && index == 0
                            val distance = if (rawActiveIdx >= 0) abs(index - rawActiveIdx) else index
                            // While manually scrolling/browsing, clear blur on ALL lines so every lyric is crystal-clear!
                            val tierBlur = when {
                                userBrowsingLyrics || !isSynced || isActive || isUpcomingFirst || blurStrength <= 0f -> null
                                distance == 1 -> blurTier1
                                distance == 2 -> blurTier2
                                else -> blurTier3
                            }
                            val targetAlpha = when {
                                !isSynced -> 0.90f
                                isActive -> 1f
                                userBrowsingLyrics -> 0.86f
                                isUpcomingFirst -> 0.78f
                                distance == 1 -> 0.54f
                                distance == 2 -> 0.34f
                                else -> 0.22f
                            }
                            val targetScale = when {
                                !isSynced -> 1f
                                isActive -> 1.035f
                                userBrowsingLyrics -> 1f
                                else -> 0.975f
                            }
                            val isRightDuet = rightAlignDuet && line.voiceTag == VoiceTag.SECONDARY
                            val alignment = when {
                                isRightDuet -> TextAlign.End
                                alignMode == LyricsAlignMode.CENTER -> TextAlign.Center
                                else -> TextAlign.Start
                            }

                            LyricLineRow(
                                line = line,
                                lines = lines,
                                positionMsFlow = positionMsFlow,
                                lyricsOffsetMs = lyricsOffsetMs,
                                isSynced = isSynced,
                                isActive = isActive,
                                showMidInterludeDots = isSynced && inCountdown && rawActiveIdx >= 0 && index == rawActiveIdx + 1,
                                fontSizeSp = fontSizeSp,
                                alignment = alignment,
                                enableWordSync = enableWordSync,
                                targetAlpha = targetAlpha,
                                targetScale = targetScale,
                                tierBlur = tierBlur,
                                fgPrimary = fgPrimary,
                                fgSecondary = fgSecondary,
                                textShadow = textShadow,
                                onTapLine = {
                                    userBrowsingLyrics = false
                                    onSeek(line.startMs)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated lyric row with scale-independent GPU spring transitions (alpha, subtle scale bloom,
 * gentle upward lift on activation, and cached immutable RenderEffect blur).
 */
@Composable
private fun LyricLineRow(
    line: LyricLine,
    lines: List<LyricLine>,
    positionMsFlow: StateFlow<Long>,
    lyricsOffsetMs: Long,
    isSynced: Boolean,
    isActive: Boolean,
    showMidInterludeDots: Boolean,
    fontSizeSp: Float,
    alignment: TextAlign,
    enableWordSync: Boolean,
    targetAlpha: Float,
    targetScale: Float,
    tierBlur: BlurEffect?,
    fgPrimary: Color,
    fgSecondary: Color,
    textShadow: Shadow?,
    onTapLine: () -> Unit,
) {
    val alphaAnim = remember { Animatable(targetAlpha) }
    val scaleAnim = remember { Animatable(targetScale) }
    val liftYAnim = remember { Animatable(0f) }

    LaunchedEffect(targetAlpha) {
        withContext(FixedMotionDurationScale) {
            alphaAnim.animateTo(
                targetAlpha,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            )
        }
    }

    LaunchedEffect(targetScale) {
        withContext(FixedMotionDurationScale) {
            scaleAnim.animateTo(
                targetScale,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
            )
        }
    }

    LaunchedEffect(isActive) {
        if (isActive) {
            liftYAnim.snapTo(12f)
            withContext(FixedMotionDurationScale) {
                liftYAnim.animateTo(
                    0f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 210f),
                )
            }
        } else if (liftYAnim.value != 0f) {
            liftYAnim.snapTo(0f)
        }
    }

    val pivot = when (alignment) {
        TextAlign.End -> TransformOrigin(1f, 0.5f)
        TextAlign.Center -> TransformOrigin(0.5f, 0.5f)
        else -> TransformOrigin(0f, 0.5f)
    }
    val sizeScale = if (line.isBackground) 0.78f else 1f
    val computedSize = (fontSizeSp * sizeScale).sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = alphaAnim.value
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                translationY = liftYAnim.value
                transformOrigin = pivot
                renderEffect = tierBlur
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = isSynced,
                onClick = onTapLine,
            ),
        horizontalAlignment = when (alignment) {
            TextAlign.End -> Alignment.End
            TextAlign.Center -> Alignment.CenterHorizontally
            else -> Alignment.Start
        },
    ) {
        if (showMidInterludeDots) {
            LiveInterludeDots(
                lines = lines,
                positionMsFlow = positionMsFlow,
                lyricsOffsetMs = lyricsOffsetMs,
                color = fgPrimary,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }

        if (isActive && enableWordSync && line.words.isNotEmpty()) {
            LiveWordKaraokeText(
                line = line,
                positionMsFlow = positionMsFlow,
                lyricsOffsetMs = lyricsOffsetMs,
                activeColor = fgPrimary,
                inactiveColor = fgPrimary.copy(alpha = 0.42f),
                fontSize = computedSize,
                fontWeight = FontWeight.Bold,
                textAlign = alignment,
                textShadow = textShadow,
            )
        } else {
            Text(
                text = line.text,
                color = fgPrimary,
                fontSize = computedSize,
                lineHeight = (computedSize.value * 1.28f).sp,
                fontWeight = if (isActive || !isSynced) FontWeight.Bold else FontWeight.SemiBold,
                style = npTextStyle(textShadow),
                textAlign = alignment,
            )
        }
        if (!line.translation.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = line.translation,
                color = fgSecondary,
                fontSize = (fontSizeSp * 0.58f).sp,
                fontWeight = FontWeight.Medium,
                style = npTextStyle(textShadow),
                textAlign = alignment,
            )
        }
    }
}

@Composable
private fun InlineQueueList(
    queue: List<Track>,
    currentTrackId: Long,
    preserveAspect: Boolean,
    fgPrimary: Color,
    fgSecondary: Color,
    currentDismissOffset: () -> Float,
    onPullDownDelta: (Float) -> Float,
    onPullDownRelease: (Float) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val nestedDismiss = remember(listState) {
        object : NestedScrollConnection {
            var pulling = false
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (pulling || currentDismissOffset() > 0.5f) {
                    pulling = true
                    val consumedY = onPullDownDelta(available.y)
                    if (currentDismissOffset() <= 0.5f && available.y < 0f) pulling = false
                    return Offset(0f, consumedY)
                }
                if (available.y > 0f && !listState.canScrollBackward) {
                    pulling = true
                    return Offset(0f, onPullDownDelta(available.y))
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulling || currentDismissOffset() > 0.5f) {
                    pulling = false
                    onPullDownRelease(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = Modifier.fillMaxSize().nestedScroll(nestedDismiss),
    ) {
        itemsIndexed(queue, key = { idx, t -> "${t.id}_$idx" }) { idx, item ->
            val isCurrent = item.id == currentTrackId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) fgPrimary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackThumbnail(
                    track = item,
                    height = 44.dp,
                    preserveAspect = preserveAspect,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        color = fgPrimary,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.artist,
                        color = fgSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(formatTime(item.durationMs), color = fgSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LiveWordKaraokeText(
    line: LyricLine,
    positionMsFlow: StateFlow<Long>,
    lyricsOffsetMs: Long,
    activeColor: Color,
    inactiveColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign = TextAlign.Start,
    textShadow: Shadow? = null,
) {
    val rawPos by positionMsFlow.collectAsState()
    val effectivePos = (rawPos + lyricsOffsetMs).coerceAtLeast(0L)
    WordKaraokeText(
        line = line,
        positionMs = effectivePos,
        enableWordSync = true,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = maxLines,
        textAlign = textAlign,
        textShadow = textShadow,
    )
}

@Composable
private fun LiveInterludeDots(
    lines: List<LyricLine>,
    positionMsFlow: StateFlow<Long>,
    lyricsOffsetMs: Long,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val rawPos by positionMsFlow.collectAsState()
    val effectivePos = (rawPos + lyricsOffsetMs).coerceAtLeast(0L)
    val (_, progress) = computeInterludeCountdownProgress(lines, effectivePos)
    SequentialInterludeDots(progress = progress, color = color, modifier = modifier)
}

@Composable
private fun WordKaraokeText(
    line: LyricLine,
    positionMs: Long,
    enableWordSync: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign = TextAlign.Start,
    textShadow: Shadow? = null,
) {
    if (!enableWordSync || line.words.isEmpty()) {
        Text(
            text = line.text,
            color = activeColor,
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.28f).sp,
            fontWeight = fontWeight,
            style = npTextStyle(textShadow),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
        )
        return
    }

    val annotated = buildAnnotatedString {
        for (word in line.words) {
            val done = positionMs >= word.endMs
            val inProgress = positionMs in word.startMs until word.endMs
            val color = when {
                done -> activeColor
                inProgress -> {
                    val frac = ((positionMs - word.startMs).toFloat() /
                        (word.endMs - word.startMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    androidx.compose.ui.graphics.lerp(inactiveColor, activeColor, frac)
                }
                else -> inactiveColor
            }
            withStyle(SpanStyle(color = color)) {
                append(word.text)
            }
        }
    }
    Text(
        text = annotated,
        fontSize = fontSize,
        lineHeight = (fontSize.value * 1.28f).sp,
        fontWeight = fontWeight,
        style = npTextStyle(textShadow),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
    )
}

/**
 * Sequential 3-dot countdown leading into the first lyric or after an interlude.
 * Dots fill left-to-right (0..0.33, 0.33..0.66, 0.66..1.0) with a soft scale pop.
 */
@Composable
private fun SequentialInterludeDots(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 3) {
            val segStart = i * 0.33f
            val local = ((progress - segStart) / 0.33f).coerceIn(0f, 1f)
            val targetAlpha = 0.28f + 0.72f * local
            val targetScale = if (local > 0.05f && local < 0.95f) 1.12f else if (local >= 0.95f) 1.0f else 0.84f
            val dotAlpha = remember(i) { Animatable(targetAlpha) }
            val dotScale = remember(i) { Animatable(targetScale) }
            LaunchedEffect(targetAlpha, targetScale) {
                withContext(FixedMotionDurationScale) {
                    launch { dotAlpha.animateTo(targetAlpha, tween(140)) }
                    launch { dotScale.animateTo(targetScale, tween(140)) }
                }
            }
            Box(
                Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        scaleX = dotScale.value
                        scaleY = dotScale.value
                        alpha = dotAlpha.value
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun AudioSignalPathSheet(
    track: Track?,
    spec: com.puretone.music.data.model.AudioSpec?,
    routeName: String,
    routeType: ActiveRouteType,
    effectiveBackend: com.puretone.music.data.prefs.AudioOutputBackend,
    useFfmpeg: Boolean,
    bypassOemEffects: Boolean,
    onOpenAudioSettings: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).padding(bottom = 24.dp)) {
        Text(stringResource(R.string.signal_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        SignalStageRow(
            stringResource(R.string.signal_stage_source),
            spec?.toBadgeString() ?: (track?.mimeType ?: stringResource(R.string.signal_stage_source_analyzing)),
        )
        SignalStageRow(
            stringResource(R.string.signal_stage_decoder),
            stringResource(if (useFfmpeg) R.string.signal_decoder_ffmpeg else R.string.signal_decoder_system),
        )
        SignalStageRow(
            stringResource(R.string.signal_stage_engine),
            "${stringResource(effectiveBackend.labelRes)}\n${stringResource(effectiveBackend.descriptionRes)}",
        )
        SignalStageRow(
            stringResource(R.string.signal_stage_device),
            "${stringResource(routeType.labelRes)} · $routeName",
        )
        SignalStageRow(
            stringResource(R.string.signal_stage_dsp),
            stringResource(if (bypassOemEffects) R.string.signal_dsp_bypass_on else R.string.signal_dsp_bypass_off),
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { haptics.tap(); onOpenAudioSettings() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.signal_open_settings))
        }
    }
}

@Composable
private fun SignalStageRow(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ListActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val haptics = LocalPureToneHaptics.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { haptics.tap(); onClick() }.padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SleepTimerDialog(
    active: Boolean,
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    val options = listOf(15, 30, 45, 60, 90)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_timer_title)) },
        text = {
            Column {
                options.forEach { min ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { haptics.tap(); onSelectMinutes(min) }.padding(vertical = 12.dp),
                    ) {
                        Text(stringResource(R.string.sleep_timer_minutes, min), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (active) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { haptics.tap(); onSelectMinutes(null) }.padding(vertical = 12.dp),
                    ) {
                        Text(stringResource(R.string.sleep_timer_cancel), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { haptics.tap(); onDismiss() }) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun LrcLibSearchDialog(
    initialQuery: String,
    onSearchLrcLib: suspend (String) -> List<LrcLibResponse>,
    onSearchYouTube: suspend (String) -> List<YouTubeCaptionCandidate>,
    onSelectLrcLib: (LrcLibResponse) -> Unit,
    onSelectYouTube: (YouTubeCaptionCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf(initialQuery) }
    var lrcResults by remember { mutableStateOf<List<LrcLibResponse>>(emptyList()) }
    var ytResults by remember { mutableStateOf<List<YouTubeCaptionCandidate>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        scope.launch {
            loading = true
            if (tab == 0) {
                lrcResults = onSearchLrcLib(query)
            } else {
                ytResults = onSearchYouTube(query)
            }
            loading = false
        }
    }

    LaunchedEffect(tab) {
        if ((tab == 0 && lrcResults.isEmpty()) || (tab == 1 && ytResults.isEmpty())) {
            runSearch()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lrclib_dialog_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                SecondaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { haptics.tap(); tab = 0 }, text = { Text(stringResource(R.string.lyrics_tab_lrclib)) })
                    Tab(selected = tab == 1, onClick = { haptics.tap(); tab = 1 }, text = { Text(stringResource(R.string.lyrics_tab_youtube)) })
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(if (tab == 0) R.string.lrclib_query_label else R.string.yt_query_label)) },
                    )
                    IconButton(onClick = { haptics.tap(); runSearch() }) {
                        Icon(Icons.Rounded.Search, stringResource(R.string.action_search))
                    }
                }
                if (tab == 1) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.yt_caption_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                when {
                    loading -> Text(stringResource(R.string.lrclib_searching), style = MaterialTheme.typography.bodyMedium)
                    tab == 0 && lrcResults.isEmpty() -> Text(stringResource(R.string.lrclib_no_results), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    tab == 1 && ytResults.isEmpty() -> Text(stringResource(R.string.lrclib_no_results), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    tab == 0 -> {
                        LazyColumn(Modifier.height(260.dp)) {
                            itemsIndexed(lrcResults) { _, item ->
                                val hasSync = !item.syncedLyrics.isNullOrBlank()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { haptics.tap(); onSelectLrcLib(item) }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(item.trackName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${item.artistName} · ${stringResource(if (hasSync) R.string.lrclib_synced else R.string.lrclib_plain)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasSync) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                    else -> {
                        LazyColumn(Modifier.height(260.dp)) {
                            itemsIndexed(ytResults) { _, item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { haptics.tap(); onSelectYouTube(item) }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${item.channel} · ${item.languageName} (${item.languageCode})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { haptics.tap(); onDismiss() }) { Text(stringResource(R.string.action_close)) } },
    )
}

fun routeIcon(routeType: ActiveRouteType) = when (routeType) {
    ActiveRouteType.USB_DAC -> Icons.Rounded.Usb
    ActiveRouteType.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    ActiveRouteType.WIRED -> Icons.Rounded.Headphones
    ActiveRouteType.SPEAKER -> Icons.Rounded.Speaker
}

fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
