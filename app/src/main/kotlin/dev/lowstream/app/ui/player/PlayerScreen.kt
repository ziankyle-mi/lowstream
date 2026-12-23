package dev.lowstream.app.ui.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
    player: Player?,
    prefs: AppPrefs,
    isSubscribed: Boolean,
    isSaved: Boolean,
    isDownloaded: Boolean,
    isFullscreen: Boolean,
    onCollapse: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onChapterClick: (Long) -> Unit,
    onChannelClick: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenAudioPlayer: () -> Unit,
    onOpenPlaybackSettings: () -> Unit,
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
    var showSheet by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else colors.surface),
    ) {
        // 16:9 full-bleed video surface with grayscale title art fallback
        Box(
            modifier = Modifier
                .then(
                    if (isFullscreen) Modifier.fillMaxSize()
                    else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                )
                .background(Color.Black)
                .pointerInput(isFullscreen) {
                    if (!isFullscreen) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragY > 140f) onCollapse()
                                dragY = 0f
                            },
                            onDragCancel = { dragY = 0f },
                            onVerticalDrag = { _, delta -> dragY += delta },
                        )
                    }
                }
                .clickable(role = Role.Button, onClick = onTogglePlay),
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

            // Subtle top scrim so white chrome stays legible on bright frames
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                        ),
                    ),
            )

            // Minimalist overlay controls: collapse (top-left), queue & fullscreen (top-right / bottom-right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(role = Role.Button) {
                            if (isFullscreen) onToggleFullscreen() else onCollapse()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.CHEVRON_DOWN, contentDescription = "Minimize player", size = 22.dp, tint = Color.White)
                }
                Row {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable(role = Role.Button, onClick = onOpenQueue),
                        contentAlignment = Alignment.Center,
                    ) {
                        LowIcon(IconKind.QUEUE, contentDescription = "Up next queue", size = 20.dp, tint = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable(role = Role.Button, onClick = onToggleFullscreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        LowIcon(IconKind.FULLSCREEN, contentDescription = "Toggle fullscreen", size = 20.dp, tint = Color.White)
                    }
                }
            }

            if (playback.isLoading || playback.isBuffering) {
                Text(
                    text = if (playback.isOfflineFile) "OPENING FILE…" else "BUFFERING…",
                    color = Color.White,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    letterSpacing = 0.08.em,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            } else if (!playback.isPlaying && playback.error == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(56.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(99.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.PLAY, contentDescription = "Play", size = 24.dp, tint = Color.White)
                }
            }
        }

        if (isFullscreen) return@Column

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
            EmptyState(
                title = "Playback error",
                subtitle = playback.error,
                actionLabel = "Retry",
                onAction = onRetry,
            )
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
                                text = if (isSubscribed) "✓ Subscribed" else "Subscribe",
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

                    // 4-column ActionStrip (mockup 02)
                    HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ActionCell("Audio Only", modifier = Modifier.weight(1f), onClick = onOpenAudioPlayer)
                        VerticalHairline()
                        ActionCell(
                            Formatters.speedLabel(playback.playbackSpeed),
                            modifier = Modifier.weight(1f),
                            onClick = { showSheet = true },
                        )
                        VerticalHairline()
                        ActionCell(
                            if (isDownloaded) "Saved Off" else "Download",
                            modifier = Modifier.weight(1f),
                            onClick = onDownload,
                        )
                        VerticalHairline()
                        ActionCell(
                            if (isSaved) "✓ Saved" else "Save",
                            modifier = Modifier.weight(1f),
                            onClick = onToggleSave,
                        )
                    }
                    HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))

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
                            modifier = Modifier.width(56.dp),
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

    if (showSheet) {
        PlaybackSettingsSheet(
            currentSpeed = playback.playbackSpeed,
            currentQuality = if (playback.audioOnly) "Audio Only" else playback.selectedQuality,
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
private fun ActionCell(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .sizeIn(minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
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

@Composable
private fun VerticalHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(24.dp)
            .background(LowstreamThemeTokens.colors.rule),
    )
}
