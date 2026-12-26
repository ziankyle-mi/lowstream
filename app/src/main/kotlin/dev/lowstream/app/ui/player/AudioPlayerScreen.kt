package dev.lowstream.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.playback.PlaybackProgress
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.LowstreamSeekBar
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AudioPlayerScreen(
    playback: PlaybackUiState,
    progress: PlaybackProgress,
    onCollapse: () -> Unit,
    canReturnToVideo: Boolean,
    onOpenQueue: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBack10: () -> Unit,
    onSkipForward10: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onBookmark: () -> Unit,
    downloadLabel: String?,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val video = playback.activeVideo ?: return
    var savedAtMs by remember(video.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(savedAtMs) {
        if (savedAtMs != null) {
            delay(1800)
            savedAtMs = null
        }
    }
    val bookmarked = savedAtMs != null
    val nextUp = playback.queue.getOrNull(playback.queue.indexOfFirst { it.id == video.id } + 1)

    val scrollState = rememberScrollState()
    val collapseOffset = remember { Animatable(0f) }
    val collapseThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    var crossedThreshold by remember { mutableStateOf(false) }

    val collapseConnection = remember(scrollState, collapseThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (collapseOffset.value > 0f && available.y < 0f) {
                    val next = (collapseOffset.value + available.y).coerceAtLeast(0f)
                    val consumedY = next - collapseOffset.value
                    if (next < collapseThresholdPx && crossedThreshold) crossedThreshold = false
                    scope.launch { collapseOffset.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f && scrollState.value == 0) {
                    val next = (collapseOffset.value + available.y).coerceIn(0f, collapseThresholdPx * 2.4f)
                    if (next >= collapseThresholdPx && !crossedThreshold) {
                        crossedThreshold = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    scope.launch { collapseOffset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (collapseOffset.value > 0f) {
                    val shouldCollapse = collapseOffset.value >= collapseThresholdPx || available.y > 1400f
                    crossedThreshold = false
                    if (shouldCollapse) {
                        collapseOffset.snapTo(0f)
                        onCollapse()
                    } else {
                        collapseOffset.animateTo(0f, tween(180, easing = LowEase))
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(colors.surface)
            .nestedScroll(collapseConnection)
            .graphicsLayer {
                if (collapseOffset.value > 0f) {
                    translationY = collapseOffset.value
                    alpha = 1f - (collapseOffset.value / (collapseThresholdPx * 4f)).coerceIn(0f, 0.25f)
                }
            },
    ) {
        val available = maxHeight
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState).heightIn(min = available),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimal header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onCollapse),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.CHEVRON_DOWN, contentDescription = if (canReturnToVideo) "Back to video" else "Minimize player", size = 22.dp)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBookmark()
                            savedAtMs = progress.positionMs
                        }.semantics { liveRegion = LiveRegionMode.Polite },
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(
                        IconKind.BOOKMARK,
                        contentDescription = if (bookmarked) "Timestamp saved" else "Bookmark this timestamp",
                        size = 20.dp,
                        filled = bookmarked,
                    )
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onOpenQueue),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.QUEUE, contentDescription = "Open Up Next", size = 22.dp)
                }
            }

            Spacer(Modifier.weight(0.5f))

            // Square artwork in full color; the thumbnail carries the screen
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(max = (available * .38f).coerceIn(128.dp, 360.dp)).fillMaxWidth(0.74f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.soft),
            )

            Spacer(Modifier.height(28.dp))

            Text(
                text = video.title,
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 25.sp,
                letterSpacing = (-0.03).em,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = video.channelName,
                color = colors.muted,
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(14.dp))
            when {
                savedAtMs != null -> Text(
                    text = "Saved at ${Formatters.durationMs(savedAtMs!!)}",
                    color = colors.ink,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                )
                playback.error != null -> {
                    val label = if (playback.canRetry) {
                        "${playback.errorTitle ?: "Playback failed"} · Retry"
                    } else {
                        playback.errorTitle ?: playback.error
                    }
                    Text(
                        text = label,
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .then(
                                if (playback.canRetry) Modifier.tactileClickable(role = Role.Button, onClick = onRetry)
                                else Modifier,
                            )
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                    )
                }
                playback.isLoading || playback.isBuffering -> Text("Buffering…", color = colors.muted)
                else -> {
                    val status = listOfNotNull(
                        if (!playback.isOfflineFile && playback.bitrateKbps > 0) "${playback.bitrateKbps} kbps" else null,
                        downloadLabel,
                    ).joinToString(" · ")
                    if (status.isNotEmpty()) Text(
                        text = status,
                        color = colors.muted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clickable(enabled = downloadLabel != null, role = Role.Button, onClick = onDownload)
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LowstreamSeekBar(
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                chapters = playback.chapters,
                onSeek = onSeek,
                showInlineTime = false,
            )

            Spacer(Modifier.height(18.dp))

            // Transport row: 10s, prev, 64dp play/pause, next, 10s
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.sizeIn(48.dp, 48.dp).tactileClickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipBack10()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LowIcon(IconKind.REPLAY_10, contentDescription = "Rewind 10 seconds", size = 20.dp)
                        if (LocalDensity.current.fontScale <= 1.3f) Text("10s", color = colors.ink, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                    }
                }
                Box(
                    modifier = Modifier.sizeIn(48.dp, 48.dp).tactileClickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrev()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.SKIP_PREV, contentDescription = "Previous", size = 22.dp)
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.ink)
                        .tactileClickable(role = Role.Button, scale = 0.94f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(
                        kind = if (playback.isPlaying) IconKind.PAUSE else IconKind.PLAY,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        size = 24.dp,
                        tint = colors.surface,
                    )
                }
                Box(
                    modifier = Modifier.sizeIn(48.dp, 48.dp).tactileClickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.SKIP_NEXT, contentDescription = "Next", size = 22.dp)
                }
                Box(
                    modifier = Modifier.sizeIn(48.dp, 48.dp).tactileClickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipForward10()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LowIcon(IconKind.FORWARD_10, contentDescription = "Forward 10 seconds", size = 20.dp)
                        if (LocalDensity.current.fontScale <= 1.3f) Text("10s", color = colors.ink, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.weight(0.6f))

            // Up Next peek drawer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.soft)
                    .clickable(role = Role.Button, onClick = onOpenQueue)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "Up Next",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (nextUp != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "01  ${nextUp.title} · ${nextUp.channelName} · ${Formatters.duration(nextUp.durationSec)}",
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
