package dev.lowstream.app.ui.player

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.playback.PlaybackUiState
import dev.lowstream.app.ui.components.GrayscaleFilter
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.LowstreamSeekBar
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlinx.coroutines.delay

@Composable
fun AudioPlayerScreen(
    playback: PlaybackUiState,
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
    val video = playback.activeVideo ?: return
    var bookmarked by remember(video.id) { mutableStateOf(false) }
    LaunchedEffect(bookmarked) {
        if (bookmarked) {
            delay(1500)
            bookmarked = false
        }
    }
    val nextUp = playback.queue.getOrNull(playback.queue.indexOfFirst { it.id == video.id } + 1)

    BoxWithConstraints(Modifier.fillMaxSize().background(colors.surface)) {
        val available = maxHeight
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = available),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimal header matching ref 03 panel 3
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
                        .clickable(role = Role.Button, onClick = onCollapse),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.CHEVRON_DOWN, contentDescription = if (canReturnToVideo) "Back to video" else "Minimize player", size = 22.dp)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(role = Role.Button) {
                            onBookmark()
                            bookmarked = true
                        }.semantics { liveRegion = LiveRegionMode.Polite },
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.BOOKMARK, contentDescription = if (bookmarked) "Timestamp saved" else "Bookmark this timestamp",
                        size = 20.dp, filled = bookmarked)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(role = Role.Button, onClick = onOpenQueue),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.QUEUE, contentDescription = "Open Up Next", size = 22.dp)
                }
            }

            Spacer(Modifier.weight(0.5f))

            // Square grayscale artwork framed with subtle drafting crop marks
            Box(
                modifier = Modifier
                    .widthIn(max = (available * .38f).coerceIn(128.dp, 360.dp)).fillMaxWidth(0.74f)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 12.dp.toPx()
                    val mark = 18.dp.toPx()
                    val sw = 1.dp.toPx()
                    val c = colors.rule
                    // Extended crop rules on all four corners
                    drawLine(c, Offset(pad, 0f), Offset(pad, size.height), sw)
                    drawLine(c, Offset(size.width - pad, 0f), Offset(size.width - pad, size.height), sw)
                    drawLine(c, Offset(0f, pad), Offset(size.width, pad), sw)
                    drawLine(c, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), sw)
                    // Crisp inner ticks
                    drawLine(colors.muted, Offset(pad - mark / 3, pad), Offset(pad + mark / 3, pad), sw)
                }
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = GrayscaleFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .background(colors.soft),
                )
            }

            Spacer(Modifier.height(28.dp))

            Text(
                text = video.title,
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 25.sp,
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
                playback.error != null -> Text("Playback failed · Retry", color = colors.ink,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onRetry).padding(16.dp))
                playback.isLoading || playback.isBuffering -> Text("Loading…", color = colors.muted)
                else -> {
                    val status = listOfNotNull(
                        if (!playback.isOfflineFile && playback.bitrateKbps > 0) "${playback.bitrateKbps} kbps" else null,
                        downloadLabel,
                    ).joinToString(" · ")
                    if (status.isNotEmpty()) Text(
                        text = status,
                        color = colors.muted, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp,
                        modifier = Modifier.clickable(enabled = downloadLabel != null, role = Role.Button, onClick = onDownload)
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LowstreamSeekBar(
                positionMs = playback.positionMs,
                durationMs = playback.durationMs,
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
                    modifier = Modifier.sizeIn(48.dp, 48.dp).clickable(role = Role.Button, onClick = onSkipBack10),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LowIcon(IconKind.REPLAY_10, contentDescription = "Rewind 10 seconds", size = 20.dp)
                        if (LocalDensity.current.fontScale <= 1.3f) Text("10s", color = colors.ink, fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                    }
                }
                Box(
                    modifier = Modifier.sizeIn(48.dp, 48.dp).clickable(role = Role.Button, onClick = onPrev),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.SKIP_PREV, contentDescription = "Previous", size = 22.dp)
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.ink)
                        .clickable(role = Role.Button, onClick = onTogglePlay),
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
                    modifier = Modifier.sizeIn(48.dp, 48.dp).clickable(role = Role.Button, onClick = onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.SKIP_NEXT, contentDescription = "Next", size = 22.dp)
                }
                Box(
                    modifier = Modifier.sizeIn(48.dp, 48.dp).clickable(role = Role.Button, onClick = onSkipForward10),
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

            HairlineRule()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.soft)
                    .clickable(role = Role.Button, onClick = onOpenQueue)
                    .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 14.dp),
            ) {
                Text(
                    text = "Up Next",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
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
