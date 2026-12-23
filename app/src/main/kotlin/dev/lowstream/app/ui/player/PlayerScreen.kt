package dev.lowstream.app.ui.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.SubtitleOption
import dev.lowstream.app.model.playableVideos
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.GrayscaleFilter
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.LowstreamSeekBar
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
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
    onChapterClick: (Long) -> Unit,
    onChannelClick: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenAudioPlayer: () -> Unit,
    onCaption: (SubtitleOption?) -> Unit,
    onOpenQueue: () -> Unit,
    onDownload: () -> Unit,
    onToggleSave: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (String) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val video = playback.activeVideo ?: return
    var showSheet by remember(video.id) { mutableStateOf(false) }
    var visible by remember(video.id, isFullscreen) { mutableStateOf(true) }
    val accessibility = LocalAccessibilityManager.current
    var seeking by remember(video.id, isFullscreen) { mutableStateOf(false) }
    LaunchedEffect(visible, playback.isPlaying, isFullscreen, seeking) {
        if (visible && playback.isPlaying && !seeking) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(3500L, containsControls = true) ?: 3500L)
            visible = false
        }
    }
    val controls = !inPip && !showSheet && (visible || !playback.isPlaying || playback.error != null)
    var dragY by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val videoHeightLimit = maxHeight * .58f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isFullscreen) Color.Black else colors.surface),
        ) {
            // 16:9 full-bleed video surface with grayscale title art fallback
            Box(
                modifier = Modifier
                    .then(
                        if (isFullscreen || inPip) Modifier.fillMaxSize()
                        else Modifier.fillMaxWidth().heightIn(max = videoHeightLimit).aspectRatio(16f / 9f),
                    )
                    .background(Color.Black)
                    .pointerInput(isFullscreen) {
                        if (!isFullscreen) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragY > 64.dp.toPx()) onCollapse()
                                    dragY = 0f
                                },
                                onDragCancel = { dragY = 0f },
                                onVerticalDrag = { _, delta -> dragY += delta },
                            )
                        }
                    }
                    .then(if (playback.isPlaying && !inPip) Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = if (controls) "Hide controls" else "Show controls",
                    ) { visible = !controls } else Modifier),
            ) {
                if (player != null && !playback.audioOnly && !playback.isLoading && playback.error == null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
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
                } else {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        colorFilter = GrayscaleFilter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (controls) {
                    Column(Modifier.fillMaxSize().then(if (isFullscreen) Modifier.safeDrawingPadding() else Modifier)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.56f))
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            OverlayButton(IconKind.CHEVRON_DOWN, if (isFullscreen) "Exit fullscreen" else "Minimize",
                                if (isFullscreen) onToggleFullscreen else onCollapse)
                            Row {
                                if (isFullscreen) OverlayButton(IconKind.SETTINGS, "Playback settings") { showSheet = true }
                                OverlayButton(IconKind.QUEUE, "Up next", onOpenQueue)
                                if (!isFullscreen) OverlayButton(IconKind.FULLSCREEN, "Fullscreen", onToggleFullscreen)
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                playback.error != null && isFullscreen -> Text("Retry playback",
                                    color = Color.White, modifier = Modifier.background(Color.Black)
                                        .clickable(role = Role.Button, onClick = onRetry).padding(16.dp))
                                playback.error != null -> Unit
                                playback.isLoading || playback.isBuffering -> Text("Loading…",
                                    color = Color.White, modifier = Modifier.background(Color.Black.copy(alpha = .7f)).padding(8.dp))
                                else -> Box(Modifier.background(Color.Black.copy(alpha = .62f), RoundedCornerShape(50))) {
                                    OverlayButton(if (playback.isPlaying) IconKind.PAUSE else IconKind.PLAY,
                                        if (playback.isPlaying) "Pause" else "Play", onTogglePlay)
                                }
                            }
                        }
                        if (isFullscreen && playback.error == null) {
                            LowstreamSeekBar(playback.positionMs, playback.durationMs, playback.chapters, onSeek,
                                modifier = Modifier.background(colors.surface), onDrag = { seeking = it })
                        }
                    }
                }
            }

            if (isFullscreen || inPip) return@Column

            // Seek bar with inline mono timestamp (mockup 02)
            LowstreamSeekBar(
                positionMs = playback.positionMs,
                durationMs = playback.durationMs,
                chapters = playback.chapters,
                onSeek = onSeek,
                showInlineTime = true,
                modifier = Modifier.padding(top = 2.dp),
            )

            if (playback.error != null) {
                LazyColumn(Modifier.weight(1f)) {
                    item {
                        EmptyState(
                            title = "Playback error",
                            subtitle = playback.error,
                            actionLabel = "Retry",
                            onAction = onRetry,
                        )
                    }
                }
                return@Column
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Video Title
                        Text(
                            text = video.title,
                            color = colors.ink,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            letterSpacing = (-0.02).em,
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
                                    fontWeight = FontWeight.Medium,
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
                                    .clickable(role = Role.Button, onClick = onToggleSubscribe),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (isSubscribed) "Subscribed" else "Subscribe",
                                    color = if (isSubscribed) colors.surface else colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (isSubscribed) colors.ink else colors.surface)
                                        .border(1.dp, colors.ink, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        HairlineRule(Modifier.padding(horizontal = 22.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            if (playback.isOfflineFile || !playback.details?.audioOptions.isNullOrEmpty()) {
                                ActionCell("Audio", onClick = onOpenAudioPlayer)
                            }
                            ActionCell(Formatters.speedLabel(playback.playbackSpeed), onClick = { showSheet = true },
                                description = "Playback settings")
                            if (downloadLabel != null) ActionCell(downloadLabel, onClick = onDownload)
                            ActionCell(if (isSaved) "Saved" else "Save", onClick = onToggleSave)
                        }
                        HairlineRule(Modifier.padding(horizontal = 22.dp))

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
                                    fontWeight = FontWeight.Medium,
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
                    itemsIndexed(playback.chapters) { idx, chapter ->
                        val isActive = idx == playback.activeChapterIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 48.dp)
                                .clickable(role = Role.Button) { onChapterClick(chapter.startMs) }
                                .semantics {
                                    stateDescription = "Chapter ${idx + 1} of ${playback.chapters.size}, ${Formatters.spokenDurationMs(chapter.startMs)}${if (isActive) ", current" else ""}"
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
                } else {
                    // Show description cleanly when there are no chapters
                    item {
                        val desc = playback.details?.description.orEmpty()
                        Column(modifier = Modifier.padding(22.dp)) {
                            Text(
                                text = "Details",
                                color = colors.ink,
                                fontFamily = InterFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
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

                item {
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }

    if (showSheet && !inPip) {
        PlaybackSettingsSheet(
            currentSpeed = playback.playbackSpeed,
            currentQuality = playback.selectedQuality,
            qualities = playback.details?.playableVideos()?.map { it.label }?.distinct().orEmpty(),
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
}

@Composable
private fun OverlayButton(icon: IconKind, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        LowIcon(icon, label, size = 22.dp, tint = Color.White)
    }
}

@Composable
private fun ActionCell(label: String, onClick: () -> Unit, description: String? = null) {
    Box(
        modifier = Modifier
            .sizeIn(minHeight = 48.dp, minWidth = 48.dp)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = LowstreamThemeTokens.colors.ink,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
