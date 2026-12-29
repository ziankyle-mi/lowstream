package dev.lowstream.app.ui.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.lowstream.app.data.extractor.CommentsPage
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.AudioOption
import dev.lowstream.app.model.Chapter
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.SubtitleOption
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.model.playableVideos
import dev.lowstream.app.playback.PlaybackProgress
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.LowstreamSeekBar
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    player: Player?,
    prefs: AppPrefs,
    isSubscribed: Boolean,
    isSaved: Boolean,
    downloadLabel: String?,
    inPip: Boolean,
    isFullscreen: Boolean,
    onCollapse: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onChapterClick: (Long) -> Unit,
    onChannelClick: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenAudioPlayer: () -> Unit,
    onCaption: (SubtitleOption?) -> Unit,
    audioTracks: List<AudioOption>,
    onAudioTrack: (AudioOption) -> Unit,
    onOpenQueue: () -> Unit,
    onDownload: () -> Unit,
    onToggleSave: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (String) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onLoadComments: suspend (String) -> CommentsPage,
    notInterestedIds: Set<String> = emptySet(),
    onPlayRelated: (VideoItem) -> Unit,
    onQueueRelated: (VideoItem) -> Unit,
    onMoreRelated: (VideoItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val video = playback.activeVideo ?: return
    val relatedVideos = remember(playback.details?.relatedVideos, video.id, notInterestedIds) {
        playback.details?.relatedVideos.orEmpty()
            .filter { it.id != video.id && it.id !in notInterestedIds }
            .take(12)
    }
    var showSheet by remember(video.id) { mutableStateOf(false) }
    var sheetTab by remember(video.id) { mutableStateOf(PlaybackTab.SPEED) }
    var showComments by remember(video.id) { mutableStateOf(false) }
    var commentsPage by remember(video.id) { mutableStateOf(CommentsPage()) }
    var commentsLoaded by remember(video.id) { mutableStateOf(false) }
    var commentsLoading by remember(video.id) { mutableStateOf(false) }
    var commentsLoadingMore by remember(video.id) { mutableStateOf(false) }
    var commentsFailed by remember(video.id) { mutableStateOf(false) }

    fun loadInitialComments() {
        if (commentsLoading || playback.isOfflineFile) return
        commentsLoading = true
        commentsFailed = false
        scope.launch {
            try {
                commentsPage = onLoadComments(video.url)
                commentsLoaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                commentsFailed = true
            } finally {
                commentsLoading = false
            }
        }
    }

    fun loadMoreComments() {
        val next = commentsPage.next ?: return
        if (commentsLoadingMore) return
        commentsLoadingMore = true
        scope.launch {
            try {
                commentsPage = commentsPage.append(next())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing comments on pagination failure
            } finally {
                commentsLoadingMore = false
            }
        }
    }

    var showDescription by remember(video.id) { mutableStateOf(false) }
    var seekFlash by remember(video.id) { mutableStateOf<String?>(null) }
    var seekFlashToken by remember(video.id) { mutableStateOf(0) }
    var visible by remember(video.id, isFullscreen) { mutableStateOf(true) }
    val accessibility = LocalAccessibilityManager.current
    var seeking by remember(video.id, isFullscreen) { mutableStateOf(false) }
    LaunchedEffect(seekFlashToken) {
        if (seekFlash != null) {
            delay(750L)
            seekFlash = null
        }
    }
    LaunchedEffect(visible, playback.isPlaying, isFullscreen, seeking) {
        if (visible && playback.isPlaying && !seeking) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(3500L, containsControls = true) ?: 3500L)
            visible = false
        }
    }
    val controls = !inPip && !showSheet && (visible || !playback.isPlaying || playback.error != null)
    val collapseOffset = remember { Animatable(0f) }
    val collapseThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    var crossedThreshold by remember { mutableStateOf(false) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (!isFullscreen && !inPip && collapseOffset.value > 0f) {
                    translationY = collapseOffset.value
                    alpha = 1f - (collapseOffset.value / (collapseThresholdPx * 4f)).coerceIn(0f, 0.25f)
                }
            },
    ) {
        val videoHeightLimit = maxHeight * .58f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isFullscreen) Color.Black else colors.surface),
        ) {
            // 16:9 full-bleed video surface with thumbnail fallback
            Box(
                modifier = Modifier
                    .then(
                        if (isFullscreen || inPip) Modifier.fillMaxSize()
                        else Modifier.fillMaxWidth().heightIn(max = videoHeightLimit).aspectRatio(16f / 9f),
                    )
                    .background(Color.Black)
                    .pointerInput(isFullscreen, inPip) {
                        if (!isFullscreen && !inPip) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    val shouldCollapse = collapseOffset.value >= collapseThresholdPx
                                    crossedThreshold = false
                                    if (shouldCollapse) {
                                        scope.launch { collapseOffset.snapTo(0f) }
                                        onCollapse()
                                    } else {
                                        scope.launch { collapseOffset.animateTo(0f, tween(180, easing = LowEase)) }
                                    }
                                },
                                onDragCancel = {
                                    crossedThreshold = false
                                    scope.launch { collapseOffset.animateTo(0f, tween(180, easing = LowEase)) }
                                },
                                onVerticalDrag = { _, delta ->
                                    val next = (collapseOffset.value + delta).coerceIn(0f, collapseThresholdPx * 2.4f)
                                    if (next >= collapseThresholdPx && !crossedThreshold) {
                                        crossedThreshold = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (next < collapseThresholdPx && crossedThreshold) {
                                        crossedThreshold = false
                                    }
                                    scope.launch { collapseOffset.snapTo(next) }
                                },
                            )
                        }
                    }
                    .semantics {
                        if (playback.isPlaying && !inPip) {
                            onClick(label = if (controls) "Hide controls" else "Show controls") {
                                visible = !controls
                                true
                            }
                        }
                    }
                    .pointerInput(isFullscreen, inPip, playback.isPlaying, playback.error) {
                        if (!inPip) {
                            detectTapGestures(
                                onTap = {
                                    if (playback.isPlaying && playback.error == null) {
                                        visible = !visible
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (playback.error == null && !playback.isLoading) {
                                        val forward = offset.x >= size.width / 2f
                                        onSeekBy(if (forward) 10_000L else -10_000L)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        seekFlash = if (forward) "+10s" else "-10s"
                                        seekFlashToken++
                                    }
                                },
                            )
                        }
                    },
            ) {
                // Keep PlayerView mounted across loads so SurfaceView isn't torn down and recreated.
                if (player != null && !playback.audioOnly && playback.error == null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }
                        },
                        onRelease = { it.player = null },
                        onReset = null,
                        update = { view ->
                            if (view.player !== player) view.player = player
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (player == null || playback.audioOnly || playback.error != null || !playback.hasRenderedFirstFrame) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = seekFlash != null && !inPip,
                    modifier = Modifier.align(if (seekFlash == "-10s") Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 36.dp),
                    enter = fadeIn(tween(110, easing = LowEase)),
                    exit = fadeOut(tween(180, easing = LowEase)),
                ) {
                    Text(
                        text = seekFlash.orEmpty(),
                        color = Color.White,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = controls,
                    modifier = Modifier,
                    enter = fadeIn(tween(160, easing = LowEase)),
                    exit = fadeOut(tween(140, easing = LowEase)),
                ) {
                    Column(Modifier.fillMaxSize().then(if (isFullscreen) Modifier.safeDrawingPadding() else Modifier)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.56f))
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            OverlayButton(IconKind.CHEVRON_DOWN, if (isFullscreen) "Exit fullscreen" else "Minimize",
                                if (isFullscreen) onToggleFullscreen else onCollapse)
                            Row {
                                if (isFullscreen) OverlayButton(IconKind.SETTINGS, "Playback settings", onClick = { showSheet = true })
                                OverlayButton(IconKind.QUEUE, "Up next", onOpenQueue)
                                OverlayButton(
                                    icon = if (isFullscreen) IconKind.FULLSCREEN_EXIT else IconKind.FULLSCREEN,
                                    label = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                    onClick = onToggleFullscreen,
                                )
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                playback.error != null && isFullscreen -> Text("Retry playback",
                                    color = Color.White, modifier = Modifier.background(Color.Black)
                                        .tactileClickable(role = Role.Button, onClick = onRetry).padding(16.dp))
                                playback.error != null -> Unit
                                playback.isLoading || playback.isBuffering -> Text("Buffering…",
                                    color = Color.White, modifier = Modifier.background(Color.Black.copy(alpha = .7f)).padding(8.dp))
                                else -> Box(Modifier.background(Color.Black.copy(alpha = .62f), RoundedCornerShape(50))) {
                                    OverlayButton(if (playback.isPlaying) IconKind.PAUSE else IconKind.PLAY,
                                        if (playback.isPlaying) "Pause" else "Play", onTogglePlay, scale = 0.93f)
                                }
                            }
                        }
                        if (playback.error == null) {
                            val qualityLabels = playback.details?.playableVideos()
                                ?.map { it.label }?.distinct().orEmpty()
                            val captionsAvailable = !playback.details?.subtitles.isNullOrEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                QuickControl(
                                    label = Formatters.speedLabel(playback.playbackSpeed),
                                    description = "Playback speed ${Formatters.speedLabel(playback.playbackSpeed)}",
                                    active = playback.playbackSpeed != 1.0f,
                                ) { sheetTab = PlaybackTab.SPEED; showSheet = true }
                                if (captionsAvailable) {
                                    QuickControl(
                                        label = "CC",
                                        description = "Captions, ${playback.caption?.label ?: "off"}",
                                        active = playback.caption != null,
                                    ) { sheetTab = PlaybackTab.CAPTIONS; showSheet = true }
                                }
                                if (qualityLabels.isNotEmpty()) {
                                    QuickControl(
                                        label = playback.selectedQuality,
                                        description = "Quality, ${playback.selectedQuality}",
                                    ) { sheetTab = PlaybackTab.QUALITY; showSheet = true }
                                }
                                if (audioTracks.size > 1) {
                                    QuickControl(
                                        label = "Audio",
                                        description = "Audio track, ${playback.audioTrack?.displayLabel ?: "Original"}",
                                    ) { sheetTab = PlaybackTab.AUDIO; showSheet = true }
                                }
                            }
                        }
                        if (isFullscreen && playback.error == null) {
                            PlayerSeekBarSlot(
                                progressFlow = progressFlow,
                                chapters = playback.chapters,
                                onSeek = onSeek,
                                showInlineTime = false,
                                inkColor = Color(0xFFECEAE3),
                                ruleColor = Color.White.copy(alpha = 0.32f),
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.56f)),
                                onDrag = { seeking = it },
                            )
                        }
                    }
                }
            }

            if (isFullscreen || inPip) return@Column

            // Seek bar with inline mono timestamp (isolated from PlayerScreen so 4Hz ticks never recompose the player)
            PlayerSeekBarSlot(
                progressFlow = progressFlow,
                chapters = playback.chapters,
                onSeek = onSeek,
                showInlineTime = true,
                modifier = Modifier.padding(top = 2.dp),
            )

            if (playback.error != null) {
                LazyColumn(Modifier.weight(1f)) {
                    item(key = "playback_error", contentType = "error") {
                        EmptyState(
                            title = playback.errorTitle ?: "Playback error",
                            subtitle = playback.error,
                            actionLabel = if (playback.canRetry) "Retry" else null,
                            onAction = if (playback.canRetry) onRetry else null,
                        )
                    }
                }
                return@Column
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                item(key = "player_header_${video.id}", contentType = "header") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Video Title
                        Text(
                            text = video.title,
                            color = colors.ink,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            letterSpacing = (-0.03).em,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.height(12.dp))

                        // Channel row with 44dp avatar and Subscribed button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button, onClick = onChannelClick)
                                .padding(horizontal = 22.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ChannelAvatar(name = video.channelName, avatarUrl = video.channelAvatarUrl, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.channelName,
                                    color = colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subCount = playback.details?.subscriberCount ?: -1L
                                val subLine = when {
                                    subCount == 1L -> "1 subscriber"
                                    subCount > 1L -> "${Formatters.countShort(subCount)} subscribers"
                                    playback.isOfflineFile -> "Offline copy"
                                    else -> ""
                                }
                                if (subLine.isNotBlank()) {
                                    Text(subLine, color = colors.muted, fontFamily = InterFontFamily, fontSize = 13.sp)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .sizeIn(minHeight = 48.dp)
                                    .tactileClickable(role = Role.Button, scale = 0.96f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleSubscribe()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (isSubscribed) "Following" else "Follow",
                                    color = if (isSubscribed) colors.muted else colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSubscribed) FontWeight.Normal else FontWeight.SemiBold,
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp)
                                        .drawBehind {
                                            if (!isSubscribed) {
                                                val y = size.height + 4.dp.toPx()
                                                drawLine(colors.ink, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                                            }
                                        },
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (playback.isOfflineFile || !playback.details?.audioOptions.isNullOrEmpty()) {
                                ActionCell("Audio", onClick = onOpenAudioPlayer)
                            }
                            ActionCell(Formatters.speedLabel(playback.playbackSpeed), onClick = { showSheet = true },
                                description = "Playback settings")
                            if (downloadLabel != null) ActionCell(downloadLabel, onClick = onDownload)
                            ActionCell(if (isSaved) "Saved" else "Save", active = isSaved, onClick = onToggleSave)
                        }
                        Spacer(Modifier.height(8.dp))
                        HairlineRule(Modifier.padding(horizontal = 20.dp), alpha = 0.55f)

                        if (!playback.isOfflineFile) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sizeIn(minHeight = 52.dp)
                                    .tactileClickable(scale = 0.99f, role = Role.Button) {
                                        showComments = true
                                        if (!commentsLoaded) loadInitialComments()
                                    }
                                    .padding(horizontal = 22.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Comments",
                                            color = colors.ink,
                                            fontFamily = InterFontFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (commentsPage.totalCount >= 0L) {
                                            Text(
                                                text = Formatters.countShort(commentsPage.totalCount),
                                                color = colors.muted,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                    val preview = commentsPage.items.firstOrNull()?.let { c ->
                                        "${c.author}: ${c.text.replace('\n', ' ')}"
                                    } ?: if (commentsPage.disabled) "Comments are off" else "Read discussion"
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = preview,
                                        color = colors.muted,
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                LowIcon(
                                    kind = IconKind.CHEVRON_RIGHT,
                                    contentDescription = "Open comments",
                                    size = 16.dp,
                                    tint = colors.muted,
                                )
                            }
                            HairlineRule(Modifier.padding(horizontal = 20.dp), alpha = 0.55f)
                        }

                        // Chapters Header
                        if (playback.chapters.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Chapters",
                                    color = colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = String.format(Locale.US, "(%02d)", playback.chapters.size),
                                    color = colors.muted,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }

                if (playback.chapters.isNotEmpty()) {
                    itemsIndexed(
                        playback.chapters,
                        key = { idx, ch -> "ch_${ch.startMs}_$idx" },
                        contentType = { _, _ -> "chapter" },
                    ) { idx, chapter ->
                        ChapterRowSlot(
                            idx = idx,
                            totalChapters = playback.chapters.size,
                            chapter = chapter,
                            progressFlow = progressFlow,
                            onClick = { onChapterClick(chapter.startMs) },
                        )
                    }
                    val desc = playback.details?.description.orEmpty()
                    if (desc.isNotBlank()) {
                        item(key = "player_desc", contentType = "description") {
                            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                HairlineRule(Modifier.padding(horizontal = 22.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sizeIn(minHeight = 48.dp)
                                        .tactileClickable(scale = 0.99f, role = Role.Button) { showDescription = !showDescription }
                                        .padding(horizontal = 22.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Description",
                                        color = colors.ink,
                                        fontFamily = InterFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = if (showDescription) "Hide" else "Show",
                                        color = colors.muted,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp,
                                    )
                                }
                                if (showDescription) {
                                    Text(
                                        text = desc,
                                        color = colors.muted,
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Show description cleanly when there are no chapters
                    item(key = "player_details", contentType = "description") {
                        val desc = playback.details?.description.orEmpty()
                        Column(modifier = Modifier.padding(22.dp)) {
                            Text(
                                text = "Details",
                                color = colors.ink,
                                fontFamily = InterFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = desc.ifBlank { if (playback.isOfflineFile) "Playing downloaded offline copy." else "No chapters for this video." },
                                color = colors.muted,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                maxLines = 12,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (relatedVideos.isNotEmpty()) {
                    item(key = "related_header", contentType = "section_header") {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            HairlineRule(Modifier.padding(horizontal = 20.dp), alpha = 0.55f)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Up Next",
                                    color = colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = String.format(Locale.US, "(%02d)", relatedVideos.size),
                                    color = colors.muted,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    items(
                        relatedVideos,
                        key = { "rel_${it.id}" },
                        contentType = { "video" },
                    ) { related ->
                        VideoRow(
                            video = related,
                            onClick = { onPlayRelated(related) },
                            onQueue = { onQueueRelated(related) },
                            onMore = { onMoreRelated(related) },
                        )
                    }
                }

                item(key = "player_end_pad", contentType = "spacer") {
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }

    if (showSheet && !inPip) {
        val rawQualities = playback.details?.playableVideos()?.map { it.label }?.distinct().orEmpty()
        val sheetQualities = if (rawQualities.isNotEmpty()) (listOf("Auto") + rawQualities).distinct() else emptyList()
        PlaybackSettingsSheet(
            initialTab = sheetTab,
            currentSpeed = playback.playbackSpeed,
            currentQuality = playback.selectedQuality,
            qualities = sheetQualities,
            audioTracks = audioTracks,
            audioTrack = playback.audioTrack,
            onAudioTrack = onAudioTrack,
            captions = playback.details?.subtitles.orEmpty(),
            caption = playback.caption,
            onCaption = onCaption,
            backgroundAudio = prefs.backgroundAudio,
            sponsorBlockEnabled = prefs.sponsorBlockEnabled,
            onDismiss = { showSheet = false },
            onSelectSpeed = onSelectSpeed,
            onSelectQuality = onSelectQuality,
            onBackgroundAudioChange = onBackgroundAudioChange,
            onSponsorBlockChange = onSponsorBlockChange,
        )
    }

    if (showComments && !inPip) {
        CommentsSheet(
            page = commentsPage,
            isLoading = commentsLoading,
            isLoadingMore = commentsLoadingMore,
            failed = commentsFailed,
            onRetry = ::loadInitialComments,
            onLoadMore = ::loadMoreComments,
            onDismiss = { showComments = false },
        )
    }
}

@Composable
private fun PlayerSeekBarSlot(
    progressFlow: StateFlow<PlaybackProgress>,
    chapters: List<Chapter>,
    onSeek: (Long) -> Unit,
    showInlineTime: Boolean,
    modifier: Modifier = Modifier,
    inkColor: Color? = null,
    ruleColor: Color? = null,
    onDrag: (Boolean) -> Unit = {},
) {
    val progress by progressFlow.collectAsStateWithLifecycle()
    val colors = LowstreamThemeTokens.colors
    LowstreamSeekBar(
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        chapters = chapters,
        onSeek = onSeek,
        showInlineTime = showInlineTime,
        inkColor = inkColor ?: colors.ink,
        ruleColor = ruleColor ?: colors.rule,
        modifier = modifier,
        onDrag = onDrag,
    )
}

@Composable
private fun ChapterRowSlot(
    idx: Int,
    totalChapters: Int,
    chapter: Chapter,
    progressFlow: StateFlow<PlaybackProgress>,
    onClick: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val isActive by remember(progressFlow, idx) {
        progressFlow.map { it.activeChapterIndex == idx }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                stateDescription = "Chapter ${idx + 1} of $totalChapters, ${Formatters.spokenDurationMs(chapter.startMs)}${if (isActive) ", current" else ""}"
            }
            .padding(horizontal = 22.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(26.dp)
                .background(if (isActive) colors.ink else Color.Transparent),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = Formatters.durationMs(chapter.startMs),
            color = if (isActive) colors.ink else colors.muted,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 13.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.sizeIn(minWidth = 56.dp).padding(end = 8.dp),
        )
        Text(
            text = chapter.title,
            color = colors.ink,
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun OverlayButton(icon: IconKind, label: String, onClick: () -> Unit, scale: Float = 0.985f) {
    Box(
        Modifier.size(48.dp).tactileClickable(role = Role.Button, scale = scale, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LowIcon(icon, label, size = 22.dp, tint = Color.White)
    }
}

@Composable
private fun QuickControl(
    label: String,
    description: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val ink = if (active) Color.White else Color.White.copy(alpha = 0.72f)
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
            .tactileClickable(role = Role.Button, scale = 0.96f, onClickLabel = description, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = ink,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp,
                maxLines = 1,
            )
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .sizeIn(minWidth = 20.dp, minHeight = 2.dp)
                    .background(if (active) Color.White else Color.Transparent),
            )
        }
    }
}

@Composable
private fun ActionCell(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    description: String? = null,
) {
    val colors = LowstreamThemeTokens.colors
    Box(
        modifier = Modifier
            .sizeIn(minHeight = 48.dp)
            .tactileClickable(role = Role.Button, scale = 0.97f, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = if (active) colors.ink else colors.muted,
            fontFamily = InterFontFamily,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 14.sp,
            textAlign = TextAlign.Start,
            maxLines = 1,
            modifier = Modifier.drawBehind {
                if (active) {
                    val y = size.height + 4.dp.toPx()
                    drawLine(colors.ink, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                }
            },
        )
    }
}
